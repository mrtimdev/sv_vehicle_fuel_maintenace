package sv.timdev.service;

import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.DriverAppBlockingRepository;

@Service
@RequiredArgsConstructor
public class DriverAppBlockingOperationGate {
    private final DriverAppBlockingRepository blockings;
    private final MessageSource messages;

    public record State(DriverAppStatus status, LocalDate date, String reason, boolean blocked) {}

    public String blockedMessage() {
        return messages.getMessage("driverapp.gate.blocked", null, LocaleContextHolder.getLocale());
    }

    @Transactional(readOnly = true)
    public Map<Long, State> statuses(Collection<Long> truckIds) {
        if (truckIds == null || truckIds.isEmpty()) return Map.of();
        var result = new HashMap<Long, State>();
        for (var record : blockings.findByTruck_IdIn(truckIds)) {
            boolean blocked = record.getDriverAppStatus() == DriverAppStatus.BLOCKED;
            result.put(record.getTruck().getId(), new State(record.getDriverAppStatus(), record.getDate(), record.getReason(), blocked));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public boolean blockedForOperation(Long truckId) {
        if (truckId == null) return false;
        return blockings.findByTruck_Id(truckId)
                .map(record -> record.getDriverAppStatus() == DriverAppStatus.BLOCKED)
                .orElse(false);
    }

    @Transactional(readOnly = true)
    public void requireAvailable(Long truckId) {
        if (blockedForOperation(truckId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, blockedMessage());
        }
    }
}
