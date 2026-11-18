package sv.timdev.repository;

import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Repository;
import sv.timdev.dto.DestinationUserReportRow;
import sv.timdev.dto.Status;

@Repository
public class DestinationUserReportRepository {
    private final EntityManager em;
    public DestinationUserReportRepository(EntityManager em) { this.em = em; }
    public record Filter(String query, LocalDate startDate, LocalDate endDate, String sortBy, String order) {}
    public record Result(List<DestinationUserReportRow> records, long totalElements, int page, int size, int totalPages) {}
    private static final Map<String,String> SORTS = Map.of("date","d.date","id","d.id","distance","coalesce(s.distance,d.distance)","code","coalesce(s.code,d.code)","name","coalesce(s.name,d.name)");
    public Result find(Filter filter, int page, int size) {
        String from = " from Destination d left join d.truck t left join d.setting s left join d.invoice i left join d.createdBy cb where d.status in :statuses";
        Map<String,Object> params = new HashMap<>(); params.put("statuses",List.of(Status.PENDING,Status.COMPLETED));
        if (filter.startDate()!=null) { from += " and d.date >= :start"; params.put("start",filter.startDate()); }
        if (filter.endDate()!=null) { from += " and d.date <= :end"; params.put("end",filter.endDate()); }
        if (filter.query()!=null && !filter.query().isBlank()) {
            from += " and (lower(coalesce(s.name,d.name)) like :query escape '!' or lower(coalesce(s.code,d.code)) like :query escape '!' or lower(t.licensePlate) like :query escape '!')";
            params.put("query","%"+filter.query().trim().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%");
        }
        var count = em.createQuery("select count(d.id)"+from,Long.class); params.forEach(count::setParameter);
        long total = count.getSingleResult();
        String select = "select new sv.timdev.dto.DestinationUserReportRow(d.id,d.date,t.licensePlate,coalesce(s.distance,d.distance),d.status,coalesce(s.code,d.code),coalesce(s.name,d.name),i.khb,i.generalCargo,i.blSoNo,i.eirOut,i.eirIn,i.deliveryNote,i.receipt,i.other,i.total,d.note,d.createdAt,concat(coalesce(cb.firstName,''),' ',coalesce(cb.lastName,'')))";
        String order = " order by "+SORTS.get(filter.sortBy())+" "+filter.order()+", d.id "+filter.order();
        var query = em.createQuery(select+from+order,DestinationUserReportRow.class); params.forEach(query::setParameter);
        return new Result(query.setFirstResult(Math.multiplyExact(page,size)).setMaxResults(size).getResultList(),total,page,size,(int)Math.ceil(total/(double)size));
    }
}
