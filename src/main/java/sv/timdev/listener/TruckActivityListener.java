package sv.timdev.listener;

import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.ApplicationEventPublisher;
import sv.timdev.dto.Status;
import sv.timdev.service.FuelTripSync;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Objects;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.*;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import sv.timdev.entity.*;

/** Observe actual writes (including cascades and batch operations) in their own source transaction. */
@Component
public class TruckActivityListener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {
    public record Change(Long truckId, String source, Long recordId, boolean added) {}
    private final ApplicationEventPublisher events;

    public TruckActivityListener(EntityManagerFactory factory, ApplicationEventPublisher events) {
        this.events = events;
        var registry = factory.unwrap(SessionFactoryImplementor.class).getServiceRegistry()
                .getService(EventListenerRegistry.class);
        registry.appendListeners(EventType.POST_INSERT, this);
        registry.appendListeners(EventType.POST_UPDATE, this);
        registry.appendListeners(EventType.POST_DELETE, this);
    }

    @Override public boolean requiresPostCommitHandling(EntityPersister persister) { return false; }
    @Override public void onPostInsert(PostInsertEvent e) {
        record(e.getSession(),e.getEntity(),e.getId(),"ADD",null);
    }
    @Override public void onPostDelete(PostDeleteEvent e) {
        record(e.getSession(),e.getEntity(),e.getId(),"DELETE",null);
    }
    @Override public void onPostUpdate(PostUpdateEvent e) {
        if (!tracked(e.getEntity())) return;
        var names = Arrays.asList(e.getPersister().getPropertyNames());
        var old = e.getOldState();
        Truck previous = old == null ? null : (Truck)old[names.indexOf("truck")];
        record(e.getSession(),e.getEntity(),e.getId(),"EDIT",previous);
        var current = e.getState();
        if (!(e.getEntity() instanceof Destination) && (old == null ||
                java.util.stream.Stream.of("truck", "date", "totalKm", "totalOilsChange", "totalDestination",
                        "destination", "measurement", "average", "litreQuantity", "otherOils", "note", "clearStatus")
                        .mapToInt(names::indexOf).anyMatch(i -> i >= 0 && !Objects.equals(old[i], current[i])))) {
            events.publishEvent(new FuelTripSync.Change(e.getEntity() instanceof CompanySmallTruck, (Long)e.getId(), previous == null ? null : previous.getId()));
        }
        boolean moved = old != null && !Objects.equals(previous,current[names.indexOf("truck")]);
        boolean deducted = current[names.indexOf("status")] == Status.DEDUCTED
                && (old == null || old[names.indexOf("status")] != Status.DEDUCTED);
        if (moved || deducted) {
            Truck truck = (Truck)current[names.indexOf("truck")];
            if (truck != null) events.publishEvent(new Change(truck.getId(),source(e.getEntity()),(Long)e.getId(),moved));
        }
    }

    private String source(Object entity) {
        return entity instanceof Destination ? "DESTINATION" : entity instanceof CompanyTruck ? "BIG" : "SMALL";
    }

    private boolean tracked(Object entity) {
        return entity instanceof CompanyTruck || entity instanceof CompanySmallTruck || entity instanceof Destination;
    }

    private void record(EventSource session, Object entity, Object id, String action, Truck previous) {
        String description;
        Truck truck;
        Object status;
        boolean imported;
        if (entity instanceof CompanyTruck r) {
            truck=r.getTruck(); imported=r.fromImport();
            description=r.getTotalDestination(); status=r.getStatus();
        } else if (entity instanceof CompanySmallTruck r) {
            truck=r.getTruck(); imported=r.fromImport();
            description=r.getTotalDestination(); status=r.getStatus();
        } else if (entity instanceof Destination d) {
            truck=d.getTruck(); imported=d.fromImport();
            description=d.getName(); status=d.getStatus();
        } else return;

        String source = source(entity);
        Long truckId = truck == null ? null : truck.getId();
        Long oldId = previous == null || Objects.equals(previous.getId(),truckId) ? null : previous.getId();
        var auth = SecurityContextHolder.getContext().getAuthentication();
        String actor = auth == null ? "system" : auth.getName();
        // No nested ORM flush. The same connection rolls the event back if the write fails.
        session.doWork(connection -> {
            try (var sql = connection.prepareStatement("""
                insert into truck_activity(source_type,record_id,truck_id,previous_truck_id,plate,previous_plate,
                                           event_time,event_action,actor,description,status)
                values (?,?,?,?, (select license_plate from trucks where id=?),
                                 (select license_plate from trucks where id=?),?,?,?,?,?)
                """)) {
                sql.setString(1,source);
                sql.setObject(2,id);
                sql.setObject(3,truckId);
                sql.setObject(4,oldId);
                sql.setObject(5,truckId);
                sql.setObject(6,oldId);
                sql.setTimestamp(7,Timestamp.valueOf(LocalDateTime.now()));
                sql.setString(8,imported && action.equals("ADD") ? "IMPORT" : action);
                sql.setString(9,actor);
                sql.setString(10,description);
                sql.setString(11,status == null ? null : status.toString());
                sql.executeUpdate();
            }
        });
        if (!(entity instanceof Destination) && !action.equals("EDIT"))
            events.publishEvent(new FuelTripSync.Change(entity instanceof CompanySmallTruck, (Long)id, truckId));
        if (truckId != null && action.equals("ADD"))
            events.publishEvent(new Change(truckId,source,(Long)id,true));
    }
}
