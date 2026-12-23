package sv.timdev.service;

import jakarta.persistence.EntityManager;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import sv.timdev.entity.Truck;
import sv.timdev.entity.TruckActivity;
import sv.timdev.entity.TruckNoFuleRecored;
import sv.timdev.enums.TruckSize;
import sv.timdev.repository.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TruckArrivals {
    private final EntityManager db;
    private final TruckRepository trucks;
    private final TruckArrivalRepository arrivals;
    private final TruckMaintenanceOperationGate maintenance;
    private final TruckArrivalTelegram telegram;
    private final org.springframework.data.domain.AuditorAware<sv.timdev.entity.User> operator;
    private final ApplicationSettingRepository settings;

    private int reminderMinutes() {
        return settings.findFirstByOrderByIdAsc()
                .map(s -> Math.max(1, s.getArrivalReminderMinutes())).orElse(5);
    }

    static long waitSeconds(List<LocalDateTime> times, int minutes, LocalDateTime now) {
        if (times.isEmpty()) return 0;
        var until = times.get(times.size()-1).plusMinutes(minutes);
        return Math.max(0, Duration.between(now, until).plusNanos(999_999_999).getSeconds());
    }
    private static final ZoneId ZONE = ZoneId.of("Asia/Phnom_Penh");

    // Legacy 3.5T and 5T trucks can have size BIG or NULL.
    private static final String SMALL = "(upper(trim(t.sizeOfTruck)) in ('3.5T','5T','SMALL') or t.size = sv.timdev.enums.TruckSize.SMALL)";
    private static String fuel(TruckSize fleet) {
        return fleet == TruckSize.BIG ? "CompanyTruck" : "CompanySmallTruck";
    }
    private static String eligible(TruckSize fleet) {
        return " from Truck t where " + (fleet == TruckSize.SMALL ? SMALL :
                "(coalesce(upper(trim(t.sizeOfTruck)),'') not in ('3.5T','5T','SMALL') and (t.size is null or t.size <> sv.timdev.enums.TruckSize.SMALL))")
                + " and not exists (select 1 from " + fuel(fleet) + " r where r.truck=t and r.status=sv.timdev.dto.Status.PENDING"
                + " and r.clearStatus=sv.timdev.enums.ClearStatus.PENDING)";
    }

    public record LastFuel(Long truckId, Long id, LocalDate date, String destination, Double km, Double litres, LocalDateTime deductedAt) {}
    private static final DateTimeFormatter REMINDER_TIME =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a", Locale.ENGLISH);

    static List<String> reminderHistory(List<LocalDateTime> times, Map<Integer,String> senders) {
        var lines = new ArrayList<String>(times.size());
        for (int i = 0; i < times.size(); i++) {
            lines.add(REMINDER_TIME.format(times.get(i)) + " · អ្នកជូនដំណឹង៖ "
                    + senders.getOrDefault(i + 1, "មិនមានទិន្នន័យ"));
        }
        return lines;
    }

    public record Card(Long id, String plate, LastFuel last, TruckMaintenanceOperationGate.State maintenance,
                       Long arrivalId, LocalDateTime arrivedAt, String heading, boolean sent, List<LocalDateTime> notifications, long waitSeconds, List<String> reminderHistory) {}

    private Map<Long,LastFuel> latest(List<Long> ids, TruckSize fleet) {
        if (ids.isEmpty()) return Map.of();
        var query = """
                select r.truck.id,r.id,r.date,r.totalDestination,r.totalKm,r.litreQuantity,r.deductedAt
                from %1$s r where r.truck.id in :ids and r.status=sv.timdev.dto.Status.DEDUCTED
                and r.id = (select x.id from %1$s x where x.truck=r.truck and x.status=sv.timdev.dto.Status.DEDUCTED
                            order by x.deductedAt desc nulls last,x.id desc limit 1)
                """.formatted(fuel(fleet));
        Map<Long,LastFuel> result = new HashMap<>();
        db.createQuery(query,LastFuel.class).setParameter("ids",ids).getResultList()
                .forEach(row -> result.put(row.truckId(),row));
        return result;
    }

    private Map<Long,TruckNoFuleRecored> outstanding(List<Long> ids, TruckSize fleet) {
        if (ids.isEmpty()) return Map.of();
        var query = """
                select a from TruckNoFuleRecored a where a.truck.id in :ids and a.fleet=:fleet
                and not exists (select 1 from CompanyTruck r where r.truck=a.truck and r.createdAt >= a.createdAt)
                and not exists (select 1 from CompanySmallTruck r where r.truck=a.truck and r.createdAt >= a.createdAt)
                order by a.id desc
                """;
        Map<Long,TruckNoFuleRecored> result = new HashMap<>();
        db.createQuery(query,TruckNoFuleRecored.class).setParameter("ids",ids).setParameter("fleet",fleet)
                .getResultList().forEach(row -> result.putIfAbsent(row.getTruck().getId(),row));
        return result;
    }

    public void candidates(Model model, TruckSize fleet, String query, int page, int size, boolean all) {
        String term = query == null ? "" : query.strip().toUpperCase(Locale.ROOT);
        String where = eligible(fleet) + " and locate(:term, upper(t.licensePlate)) > 0";
        long count = db.createQuery("select count(t)" + where,Long.class).setParameter("term",term).getSingleResult();
        var matches = db.createQuery("select t" + where + " order by t.licensePlate",Truck.class)
                .setParameter("term",term);
        if (!all) matches.setFirstResult(page * size).setMaxResults(size);
        var list = matches.getResultList();
        var ids = list.stream().map(Truck::getId).toList();
        var statuses = maintenance.statuses(ids);
        var recent = latest(ids,fleet);
        var open = outstanding(ids,fleet);
        int minutes = reminderMinutes();
        var now = LocalDateTime.now(ZONE);
        var cards = list.stream().map(truck -> {
            var active = open.get(truck.getId());
            List<LocalDateTime> times = active == null ? List.of() : active.notificationTimes();
            return new Card(truck.getId(),truck.getLicensePlate(),recent.get(truck.getId()),statuses.get(truck.getId()),
                    active == null ? null : active.getId(), active == null ? null : active.getArrivedAt(),
                    active == null ? "លេខរថយន្ត៖ " + truck.getLicensePlate() : active.getHeading(),
                    !times.isEmpty(),times,waitSeconds(times,minutes,now),
                    active == null ? List.of() : reminderHistory(times,active.getNotificationSenders()));
        }).toList();
        model.addAttribute("arrivalCards",cards);
        model.addAttribute("arrivalFleet",fleet.name());
        model.addAttribute("arrivalCount",count);
        model.addAttribute("totalPages",all ? 1 : (int)Math.ceil((double)count / size));
    }

    public record Trip(Long visitId, LocalDateTime arrival, Long id, LocalDateTime createdAt, LocalDateTime deductedAt, Long destinationId,
                       String destinationName, LocalDateTime destinationAt, String source) {}
    public record Stop(Long id, String name, LocalDateTime createdAt) {}
    public record Journey(Long id, String plate, TruckSize fleet, LocalDateTime arrival, String creator,
                          LocalDateTime logged, LocalDateTime notified, Stop destination, Trip trip,
                          Timing timing, List<TruckActivity> activity, List<LocalDateTime> notifications,
                          Map<Integer,String> notificationSenders) {}

    // Keep seconds until presentation so rounding never accumulates across stages.
    public record Timing(Long destination, Long fuel, Long deduction, Long total, boolean invalid, boolean closed) {
        private static Long seconds(LocalDateTime from, LocalDateTime to) {
            return from == null || to == null || to.isBefore(from) ? null : Duration.between(from.withNano(0),to.withNano(0)).getSeconds();
        }

        static Timing calculate(LocalDateTime start, LocalDateTime stop, LocalDateTime fuel,
                                LocalDateTime end, LocalDateTime until, boolean closed) {
            boolean usable = stop != null && !stop.isBefore(start) && (fuel == null || !stop.isAfter(fuel));
            boolean invalid = end != null && (fuel == null || end.isBefore(fuel));
            return new Timing(usable || (stop == null && fuel == null) ? seconds(start,stop == null ? until : stop) : null,
                    fuel == null && !usable ? null : seconds(usable ? stop : start,fuel == null ? until : fuel),
                    seconds(fuel,end == null ? until : end),
                    invalid ? null : seconds(start,end == null ? until : end),invalid,closed);
        }
    }

    public record Totals(long completed, long seconds) {}
    public record Overview(Page<Journey> rows, Totals totals) {}

    // Each visit has at most one first record per source. Never reuse the next visit's row.
    private Map<Long,Trip> firstTrips(String plate, TruckSize fleet, LocalDateTime now, Long visit, ArrivalDates dates) {
        var trips = new HashMap<Long,Trip>();
        var order = Comparator.comparing(Trip::createdAt).thenComparing(Trip::id).thenComparing(Trip::source);
        for (TruckSize source : TruckSize.values()) {
            String query = """
                select a.id,a.arrivedAt,r.id,r.createdAt,
                       case when r.status=sv.timdev.dto.Status.DEDUCTED then r.deductedAt else null end,
                       d.id,d.name,d.createdAt,'%2$s'
                from TruckNoFuleRecored a join %1$s r on r.id=(
                    select x.id from %1$s x where x.truck=a.truck and x.createdAt >= a.createdAt
                    order by x.createdAt,x.id limit 1)
                left join r.destination d
                where (:fleet is null or a.fleet=:fleet) and locate(upper(:plate),upper(a.truck.licensePlate))>0
                and (:start is null or a.arrivedAt >= :start) and (:end is null or a.arrivedAt < :end)
                and (:visit is null or a.id=:visit) and r.createdAt < :now and not exists (select 1 from TruckNoFuleRecored n
                    where n.truck=a.truck and n.id>a.id and n.createdAt<=r.createdAt)
                """.formatted(fuel(source),source.name());
            db.createQuery(query,Trip.class).setParameter("fleet",fleet).setParameter("plate",plate)
                    .setParameter("start",dates.start()).setParameter("end",dates.end())
                    .setParameter("now",now).setParameter("visit",visit).getResultList()
                    .forEach(t -> trips.merge(t.visitId(),t,java.util.function.BinaryOperator.minBy(order)));
        }
        return trips;
    }

    Trip currentTrip(TruckNoFuleRecored arrival, LocalDateTime now) {
        return firstTrips("",null,now,arrival.getId(),ArrivalDates.ALL).get(arrival.getId());
    }

    Stop destination(TruckNoFuleRecored arrival, Trip trip, LocalDateTime until) {
        if (trip != null && trip.destinationId() != null)
            return new Stop(trip.destinationId(),trip.destinationName(),trip.destinationAt());
        return db.createQuery("""
                select d.id,d.name,d.createdAt from Destination d
                where d.truck.id=:truck and d.createdAt >= :start and d.createdAt <= :end and d.createdAt < :until
                order by d.createdAt,d.id
                """,Stop.class).setParameter("truck",arrival.getTruck().getId())
                .setParameter("start",arrival.getArrivedAt()).setParameter("until",until)
                .setParameter("end",trip == null ? until : trip.createdAt())
                .setMaxResults(1).getResultStream().findFirst().orElse(null);
    }

    public Page<Journey> history(String plate, TruckSize fleet, int page) {
        return overview(plate,fleet,page).rows();
    }

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(0,page), switch (size) {
            case 10, 20, 50, 100 -> size;
            default -> 10;
        });
    }

    public Overview overview(String plate, TruckSize fleet, int page) {
        return overview(plate,fleet,page,10);
    }

    public Overview overview(String plate, TruckSize fleet, int page, int size) {
        return overview(plate,fleet,page,size,ArrivalDates.ALL);
    }

    public Overview overview(String plate, TruckSize fleet, int page, int size, ArrivalDates dates) {
        return overview(plate,fleet,pageRequest(page,size),dates);
    }

    public List<List<String>> filteredRows(boolean activity, String plate, TruckSize fleet, String source, String action) {
        return filteredRows(activity,plate,fleet,source,action,ArrivalDates.ALL);
    }

    public List<List<String>> filteredRows(boolean activity, String plate, TruckSize fleet, String source, String action, ArrivalDates dates) {
        if (activity) return activityRows(plate,source,action,Pageable.unpaged(),dates).stream()
                .map(TruckArrivalWorkbook::event).toList();
        return overview(plate,fleet,Pageable.unpaged(),dates).rows().stream()
                .map(TruckArrivalWorkbook::visit).toList();
    }

    private Overview overview(String plate, TruckSize fleet, Pageable request, ArrivalDates dates) {
        LocalDateTime now = LocalDateTime.now();
        var trips = firstTrips(plate.strip(),fleet,now,null,dates);
        var finished = trips.values().stream().filter(t -> t.deductedAt()!=null && !t.deductedAt().isBefore(t.createdAt()))
                .mapToLong(t -> Timing.seconds(t.arrival(),t.deductedAt())).summaryStatistics();
        var rows = arrivals.history(plate.strip(),fleet,dates.start(),dates.end(),request).map(a -> {
            Long truck = a.getTruck().getId();
            var next = db.createQuery("""
                    select min(n.createdAt) from TruckNoFuleRecored n where n.truck.id=:truck and n.id>:id
                    """,LocalDateTime.class).setParameter("truck",truck).setParameter("id",a.getId()).getSingleResult();
            var until = next == null ? now : next;
            Trip trip = trips.get(a.getId());
            Stop stop = destination(a,trip,until);
            var timing = Timing.calculate(a.getArrivedAt(),stop == null ? null : stop.createdAt(),
                    trip == null ? null : trip.createdAt(),trip == null ? null : trip.deductedAt(),until,next != null);
            List<TruckActivity> events = request.isUnpaged() ? List.of() : db.createQuery("""
                    select e from TruckActivity e where (e.truckId=:truck or e.previousTruckId=:truck)
                    and e.time >= :start and e.time < :until order by e.time,e.id
                    """,TruckActivity.class).setParameter("truck",truck).setParameter("start",a.getCreatedAt())
                    .setParameter("until",until).getResultList();
            return new Journey(a.getId(),a.getTruck().getLicensePlate(),a.getFleet(),a.getArrivedAt(),
                    a.getCreatedBy().getUsername(),a.getCreatedAt(),a.getNotifiedAt(),stop,trip,timing,events,a.notificationTimes(),
                    Map.copyOf(a.getNotificationSenders()));
        });
        return new Overview(rows,new Totals(finished.getCount(),finished.getSum()));
    }

    public Page<TruckActivity> activity(String plate, String source, String action, int page) {
        return activity(plate,source,action,page,10);
    }

    public Page<TruckActivity> activity(String plate, String source, String action, int page, int size) {
        return activity(plate,source,action,page,size,ArrivalDates.ALL);
    }

    public Page<TruckActivity> activity(String plate, String source, String action, int page, int size, ArrivalDates dates) {
        var request = pageRequest(page,size);
        var rows = activityRows(plate,source,action,request,dates);
        var count = db.createQuery("select count(e) " + ACTIVITY_FILTER,Long.class)
                .setParameter("start",dates.start()).setParameter("end",dates.end())
                .setParameter("source",source).setParameter("action",action).setParameter("plate",plate.strip()).getSingleResult();
        return new PageImpl<>(rows,request,count);
    }

    private static final String ACTIVITY_FILTER = """
                from TruckActivity e where (:start is null or e.time >= :start) and (:end is null or e.time < :end)
                and (:source='' or e.source=:source) and (:action='' or e.action=:action)
                and (:plate='' or locate(upper(:plate),upper(e.plate))>0 or locate(upper(:plate),upper(e.previousPlate))>0)
                """;

    private List<TruckActivity> activityRows(String plate, String source, String action, Pageable request, ArrivalDates dates) {
        var query = db.createQuery("select e " + ACTIVITY_FILTER + " order by e.id desc",TruckActivity.class)
                .setParameter("start",dates.start()).setParameter("end",dates.end())
                .setParameter("source",source).setParameter("action",action).setParameter("plate",plate.strip());
        if (request.isPaged()) query.setFirstResult(Math.toIntExact(request.getOffset())).setMaxResults(request.getPageSize());
        return query.getResultList();
    }

    public record SelectedRow(Long id, List<String> cells) {}

    public List<List<String>> selectedRows(boolean activity, List<SelectedRow> rows, ArrivalDates dates) {
        if (dates.equals(ArrivalDates.ALL) || rows.isEmpty()) return rows.stream().map(SelectedRow::cells).toList();
        // Check timestamps independently of the formatted Excel text, keeping the selected snapshot.
        String entity = activity ? "TruckActivity" : "TruckNoFuleRecored";
        String field = activity ? "e.time" : "e.arrivedAt";
        var ids = new HashSet<>(db.createQuery("select e.id from " + entity + " e where e.id in :ids"
                + " and (:start is null or " + field + " >= :start) and (:end is null or " + field + " < :end)",Long.class)
                .setParameter("ids",rows.stream().map(SelectedRow::id).toList())
                .setParameter("start",dates.start()).setParameter("end",dates.end()).getResultList());
        return rows.stream().filter(row -> ids.contains(row.id())).map(SelectedRow::cells).toList();
    }

    public record Report(long truckId, TruckSize fleet, String heading, LocalDateTime arrivedAt, Long retryId) {}
    public record Result(long id, boolean sent, String message, LocalDateTime arrival,
                         List<LocalDateTime> notifications, long waitSeconds, List<String> reminderHistory) {}

    @Transactional
    public Result report(Report request) {
        if (request.fleet() == null) throw new IllegalArgumentException("សូមជ្រើសប្រភេទឡាន។");
        var truck = trucks.lockForMaintenance(List.of(request.truckId())).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("រកមិនឃើញឡាន។"));
        if (db.createQuery("select count(t)" + eligible(request.fleet()) + " and t.id=:id",Long.class)
                .setParameter("id",truck.getId()).getSingleResult() == 0)
            throw new IllegalArgumentException("ប្រភេទឡានមិនត្រូវ ឬមានជើងមិនទាន់កាត់ប្រេង។ សូមផ្ទុកឡើងវិញ។");
        var a = outstanding(List.of(truck.getId()),request.fleet()).get(truck.getId());
        var now = LocalDateTime.now(ZONE);
        boolean existing = a != null;
        if (!existing) {
            if (request.retryId() != null) throw new IllegalArgumentException("ជើងនេះមានទិន្នន័យប្រេងហើយ។");
            var time = request.arrivedAt() == null ? now : request.arrivedAt();
            if (time.isAfter(now.plusSeconds(5))) throw new IllegalArgumentException("ម៉ោងមកដល់មិនអាចលើសម៉ោងបច្ចុប្បន្ន។");
            if (request.heading() == null || request.heading().isBlank() || request.heading().length() > 240
                    || !request.heading().contains(truck.getLicensePlate()))
                throw new IllegalArgumentException("សូមបញ្ចូលលេខឡានក្នុងចំណងជើង (អតិបរមា ២៤០ តួ)។");
            a = new TruckNoFuleRecored();
            a.setTruck(truck);
            a.setFleet(request.fleet());
            a.setArrivedAt(time);
            a.setHeading(request.heading().strip());
            arrivals.saveAndFlush(a);
        }
        int minutes = reminderMinutes();
        var times = a.notificationTimes();
        long remaining = waitSeconds(times,minutes,now);
        // Repeated initial submissions cannot turn into reminders.
        if ((existing && !a.getId().equals(request.retryId())) || remaining > 0) {
            return new Result(a.getId(),!times.isEmpty(),remaining > 0 ? "សូមរង់ចាំ។" : "សូមផ្ទុកឡើងវិញ។",
                    a.getArrivedAt(),times,remaining,reminderHistory(times,a.getNotificationSenders()));
        }
        String sender = operator.getCurrentAuditor().map(sv.timdev.entity.User::getUsername)
                .filter(name -> !name.isBlank())
                .orElseThrow(() -> new IllegalArgumentException("សូមចូលប្រើម្ដងទៀត។"));
        var result = telegram.send(a,now,sender);
        boolean sent = result.messageId() != null;
        if (sent) {
            var confirmed = LocalDateTime.now(ZONE);
            a.getNotificationSenders().put(times.size() + 1, sender);
            if (times.isEmpty()) {
                a.setTelegramMessageId(result.messageId());
                a.setNotifiedAt(confirmed);
            } else {
                a.setLatestReminderMessageId(result.messageId());
                a.getReminderTimes().add(confirmed);
            }
        }
        times = a.notificationTimes();
        return new Result(a.getId(),sent,result.message(),a.getArrivedAt(),times,
                waitSeconds(times,minutes,LocalDateTime.now(ZONE)),reminderHistory(times,a.getNotificationSenders()));
    }
}
