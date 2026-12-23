package sv.timdev.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.repository.*;
import sv.timdev.dto.Status;
import sv.timdev.service.TruckMaintenanceGarageNotificationService.Notice;

@Service @RequiredArgsConstructor
public class CompanyTruckGarageArrivalService {
    private final CompanyTruckRepository big;
    private final CompanySmallTruckRepository small;
    private final TruckMaintenanceHistoryRepository histories;
    private final TruckMaintenanceRepository maintenance;
    private final TruckMaintenanceGarageNotificationService notifications;

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Notice notifyBigArrival(Long id){
        var truckId=big.findGarageArrivalTruckId(id).orElseThrow(this::missing);
        lockMaintenance(truckId);
        var record=big.lockForGarageArrival(id).orElseThrow(this::missing);
        validateTruck(truckId,record.getTruck().getId());
        requirePending(record.getStatus());
        var notice=notifications.notifyArrival(truckId);
        if (record.getGarageArrivedAt() == null && !notice.coolingDown()) {
            record.setGarageArrivedAt(notice.arrivedAt());
            big.saveAndFlush(record);
        }
        return notice;
    }
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Notice notifySmallArrival(Long id){
        var truckId=small.findGarageArrivalTruckId(id).orElseThrow(this::missing);
        lockMaintenance(truckId);
        var record=small.lockForGarageArrival(id).orElseThrow(this::missing);
        validateTruck(truckId,record.getTruck().getId());
        requirePending(record.getStatus());
        var notice=notifications.notifyArrival(truckId);
        if (record.getGarageArrivedAt() == null && !notice.coolingDown()) {
            record.setGarageArrivedAt(notice.arrivedAt());
            small.saveAndFlush(record);
        }
        return notice;
    }
    private void lockMaintenance(Long truckId){
        var ids=histories.findCurrentClosed(truckId).stream().map(r->r.getId()).sorted().toList();
        if(!ids.isEmpty()) maintenance.lockSelected(ids);
    }
    private void validateTruck(Long expected,Long actual){if(!Objects.equals(expected,actual)) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.record_changed");}
    private void requirePending(Status status){if(status!=Status.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.record_changed");}
    private ResponseStatusException missing(){return new ResponseStatusException(HttpStatus.NOT_FOUND,"maintenance.gate.record_missing");}
}
