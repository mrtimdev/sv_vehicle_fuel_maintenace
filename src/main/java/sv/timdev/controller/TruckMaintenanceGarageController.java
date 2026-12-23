package sv.timdev.controller;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import sv.timdev.service.CompanyTruckGarageArrivalService;

@RestController @RequiredArgsConstructor
public class TruckMaintenanceGarageController {
    private final CompanyTruckGarageArrivalService arrivals;
    private final org.springframework.context.MessageSource messages;
    @PostMapping("/company-trucks/user-record/{id}/garage-arrival")
    @PreAuthorize("hasAuthority('COMPANY_TRUCK_VIEW')")
    public Map<String,Object> notifyBigArrival(@PathVariable Long id,java.util.Locale locale){return response(arrivals.notifyBigArrival(id),locale);}
    @PostMapping("/company-small-trucks/user-record/{id}/garage-arrival")
    @PreAuthorize("hasAuthority('COMPANY_TRUCK_VIEW')")
    public Map<String,Object> notifySmallArrival(@PathVariable Long id,java.util.Locale locale){return response(arrivals.notifySmallArrival(id),locale);}
    private Map<String,Object> response(sv.timdev.service.TruckMaintenanceGarageNotificationService.Notice notice,java.util.Locale locale){
        var formatted=notice.arrivedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a",java.util.Locale.ENGLISH));
        return Map.of("history", notice.history(), "waitSeconds", notice.waitSeconds(), "coolingDown", notice.coolingDown(),
                "message",messages.getMessage(notice.coolingDown()?"maintenance.gate.wait":notice.partial()?"maintenance.gate.partial":"maintenance.gate.sent",null,locale),"notified",true,"arrival",messages.getMessage("maintenance.gate.arrived",new Object[]{formatted},locale));
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public org.springframework.http.ResponseEntity<?> error(org.springframework.web.server.ResponseStatusException failure,java.util.Locale locale){
        return org.springframework.http.ResponseEntity.status(failure.getStatusCode()).body(Map.of("message",messages.getMessage(failure.getReason(),null,failure.getReason(),locale)));
    }
}
