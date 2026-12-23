package sv.timdev.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Repository;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.DuplicateTrip;

/** Database-side grouping; paginate whole groups, never split their member rows.
 *  Modes: 1 same date + full route, 2 same date + first 3 segments, 3 any date + first 3 segments, 4 same date (any route). */
@Repository
public class DuplicateDataRepository {
    private final EntityManager em;
    public DuplicateDataRepository(EntityManager em) { this.em = em; }

    public enum Fleet {
        BIG("company_trucks", CompanyTruck.class),
        SMALL("company_small_trucks", CompanySmallTruck.class);

        final String table;
        final Class<? extends DuplicateTrip> entity;
        Fleet(String table, Class<? extends DuplicateTrip> entity) {
            this.table = table;
            this.entity = entity;
        }
    }

    public record Filter(int mode, LocalDate start, LocalDate end, String query, String status, String checkStatus, String clearStatus, String licensePlate, Fleet fleet) {
        public Filter(int mode, LocalDate start, LocalDate end, String query, String status,
                      String checkStatus, String clearStatus, String licensePlate) {
            this(mode, start, end, query, status, checkStatus, clearStatus, licensePlate, Fleet.BIG);
        }
    }
    public record Key(Long truckId, LocalDate date, String route) {}
    public record Result(List<Key> keys, long totalGroups, long totalRecords) {}
    private record Scope(String sql, Map<String, Object> parameters) {}

    private String route(int mode) {
        return mode == 1 ? "TRIM(c.total_destination)" : "TRIM(SUBSTRING_INDEX(TRIM(c.total_destination), ' - ', 3))";
    }
    private String columns(int mode) { return mode == 4 ? "c.truck_id, c.date" : "c.truck_id, " + route(mode) + (mode == 3 ? "" : ", c.date"); }

    private Scope scope(Filter f) {
        StringBuilder sql = new StringBuilder("c.truck_id IS NOT NULL AND c.date IS NOT NULL");
        Map<String, Object> params = new LinkedHashMap<>();
        if (f.mode() != 4) sql.append(" AND TRIM(COALESCE(c.total_destination,'')) <> ''");
        if (f.mode() == 2 || f.mode() == 3) sql.append(" AND c.total_destination LIKE '% - % - %'");
        if (f.start() != null) { sql.append(" AND c.date >= :start"); params.put("start", f.start()); }
        if (f.end() != null) { sql.append(" AND c.date <= :end"); params.put("end", f.end()); }
        if (f.query() != null && !f.query().isBlank()) {
            sql.append(" AND (LOWER(c.total_destination) LIKE :search OR c.truck_id IN (SELECT id FROM trucks WHERE LOWER(license_plate) LIKE :search))");
            params.put("search", "%" + f.query().trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (f.licensePlate() != null && !f.licensePlate().isBlank()) {
            sql.append(" AND c.truck_id IN (SELECT id FROM trucks WHERE LOWER(license_plate) LIKE :plate)");
            params.put("plate", "%" + f.licensePlate().trim().toLowerCase(Locale.ROOT) + "%");
        }
        if (!"ALL".equals(f.status())) { sql.append(" AND c.status = :status"); params.put("status", f.status()); }
        if (!"ALL".equals(f.checkStatus())) { sql.append(" AND COALESCE(c.check_status,'PENDING') = :checked"); params.put("checked", f.checkStatus()); }
        if (!"ALL".equals(f.clearStatus())) { sql.append(" AND COALESCE(c.clear_status,'PENDING') = :cleared"); params.put("cleared", f.clearStatus()); }
        return new Scope(sql.toString(), params);
    }
    private Query bind(Query query, Map<String, Object> params) { params.forEach(query::setParameter); return query; }

    public Result groups(Filter f, int page, int size) {
        Scope s = scope(f);
        String grouped = " FROM " + f.fleet().table + " c WHERE " + s.sql() + " GROUP BY " + columns(f.mode()) + " HAVING COUNT(*) > 1";
        Object[] totals = (Object[]) bind(em.createNativeQuery("SELECT COUNT(*), COALESCE(SUM(member_count),0) FROM (SELECT COUNT(*) AS member_count" + grouped + ") duplicate_groups"), s.parameters()).getSingleResult();
        long total = ((Number) totals[0]).longValue();
        @SuppressWarnings("unchecked") List<Object[]> rows = bind(em.createNativeQuery("SELECT c.truck_id, " + (f.mode() == 4 ? "CAST(NULL AS CHAR)" : route(f.mode())) + ", " + (f.mode() == 3 ? "CAST(NULL AS DATE)" : "c.date") + grouped + " ORDER BY MAX(c.id) DESC"), s.parameters())
                .setFirstResult(Math.multiplyExact(page, size)).setMaxResults(size).getResultList();
        var keys = rows.stream().map(row -> new Key(((Number) row[0]).longValue(), date(row[2]), (String) row[1])).toList();
        return new Result(keys, total, ((Number) totals[1]).longValue());
    }

    @SuppressWarnings("unchecked")
    public List<DuplicateTrip> members(Filter f, Key key) {
        Scope s = scope(f); Map<String, Object> params = new LinkedHashMap<>(s.parameters());
        String where = " AND c.truck_id = :truck";
        params.put("truck", key.truckId());
        if (f.mode() != 4) { where += " AND " + route(f.mode()) + " = :route"; params.put("route", key.route()); }
        if (f.mode() != 3) { where += " AND c.date = :groupDate"; params.put("groupDate", key.date()); }
        return bind(em.createNativeQuery("SELECT c.* FROM " + f.fleet().table + " c WHERE " + s.sql() + where + " ORDER BY c.date DESC, c.id DESC", f.fleet().entity), params).getResultList();
    }

    /** Recheck under the truck lock; never allow clearing the last remaining member. */
    public boolean hasPeer(DuplicateTrip record, int mode, Fleet fleet) {
        if (record.getTruck() == null || record.getDate() == null) return false;
        String sql = "SELECT COUNT(*) FROM " + fleet.table + " c WHERE c.id <> :id AND c.truck_id = :truck AND COALESCE(c.clear_status,'PENDING') = 'PENDING'";
        if (mode != 4) {
            if (record.getTotalDestination() == null || record.getTotalDestination().isBlank()) return false;
            sql += " AND " + route(mode) + " = " + route(mode).replace("c.total_destination", ":destination");
        }
        if (mode != 3) sql += " AND c.date = :date";
        if (mode == 2 || mode == 3) {
            sql += " AND :destination LIKE '% - % - %' AND c.total_destination LIKE '% - % - %'";
        }
        Query q = em.createNativeQuery(sql).setParameter("id", record.getId()).setParameter("truck", record.getTruck().getId());
        if (mode != 4) q.setParameter("destination", record.getTotalDestination());
        if (mode != 3) q.setParameter("date", record.getDate());
        return ((Number) q.getSingleResult()).longValue() > 0;
    }
    private static LocalDate date(Object value) {
        if (value == null) return null;
        if (value instanceof LocalDate local) return local;
        if (value instanceof java.sql.Date sql) return sql.toLocalDate();
        if (value instanceof java.sql.Timestamp timestamp) return timestamp.toLocalDateTime().toLocalDate();
        return LocalDate.parse(value.toString());
    }
}
