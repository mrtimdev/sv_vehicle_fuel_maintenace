package sv.timdev.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.enums.*;
import sv.timdev.repository.*;

@Service @RequiredArgsConstructor
public class TruckMaintenanceOperationGate {
    private final ApplicationSettingService settings;
    private final TruckMaintenanceHistoryRepository histories;
    private final TruckRepository trucks;
    private final org.springframework.context.MessageSource messages;
    public String blockedMessage(){return messages.getMessage("maintenance.gate.blocked",null,org.springframework.context.i18n.LocaleContextHolder.getLocale());}
    public record TypeStatus(TruckMaintenanceType type,TruckMaintenanceStatus status) {}
    public record State(List<TypeStatus> types,boolean blocked,boolean notified,java.time.LocalDateTime arrivedAt,
                        List<String> garageHistory, long garageWait) {
        public State(List<TypeStatus> types,boolean blocked){this(types,blocked,false,null,List.of(),0);}
    }

    @Transactional(readOnly=true)
    public Map<Long,State> statuses(Collection<Long> ids){
        if(ids.isEmpty() || !settings.allowTruckMaintenanceStatus()) return Map.of();
        var grouped=new LinkedHashMap<Long,EnumMap<TruckMaintenanceType,sv.timdev.entity.TruckMaintenanceHistory>>();
        for(var h:histories.findForTruckStatuses(ids)) {
            if(!h.isActive() && h.getTruckMaintenance().getStatus()!=TruckMaintenanceStatus.OPENED) continue;
            var types=grouped.computeIfAbsent(h.getTruck().getId(),id->new EnumMap<>(TruckMaintenanceType.class));
            var previous=types.get(h.getMaintenanceType());
            if(previous==null || (!previous.isActive() && h.isActive())) types.put(h.getMaintenanceType(),h);
        }
        var result=new HashMap<Long,State>();
        int minutes = settings.arrivalReminderMinutes();
        for(Long id:ids){
            var types=grouped.getOrDefault(id,new EnumMap<>(TruckMaintenanceType.class));
            boolean blocked=types.values().stream().anyMatch(h->h.isActive() && h.getTruckMaintenance().getStatus()==TruckMaintenanceStatus.CLOSED);
            // Inactive legacy Closed entries are history, not current blockers.
            var display=types.values().stream().filter(h->h.isActive() || h.getTruckMaintenance().getStatus()==TruckMaintenanceStatus.OPENED)
                .map(h->new TypeStatus(h.getMaintenanceType(),h.getTruckMaintenance().getStatus())).toList();
            var closed=types.values().stream().filter(h->h.isActive() && h.getTruckMaintenance().getStatus()==TruckMaintenanceStatus.CLOSED).toList();
            boolean notified=!closed.isEmpty() && closed.stream().allMatch(h->h.getGarageArrivedAt()!=null);
            var arrivedAt=types.values().stream().map(h->h.getGarageArrivedAt()).filter(Objects::nonNull).max(java.time.LocalDateTime::compareTo).orElse(null);
            if (!display.isEmpty()) {
                var reminders = GarageReminders.forCycle(blocked ? closed : types.values());
                if (closed.stream().anyMatch(h -> h.getGarageReminderCycle() != null)) {
                    notified = !reminders.times().isEmpty();
                }
                result.put(id,new State(display,blocked,notified,arrivedAt,reminders.lines(),reminders.remaining(minutes)));
            }
        }
        return result;
    }

    @Transactional
    public boolean blockedForOperation(Long truckId){
        if(truckId==null || !settings.allowTruckMaintenanceStatus()) return false;
        trucks.lockForMaintenance(List.of(truckId));return !histories.findCurrentClosed(truckId).isEmpty();
    }
    @Transactional
    public void requireAvailable(Long truckId){
        if(blockedForOperation(truckId)) throw new ResponseStatusException(HttpStatus.CONFLICT,blockedMessage());
    }
}
