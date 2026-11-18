package sv.timdev.service;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.*;

@Service @RequiredArgsConstructor
public class TruckMaintenanceGarageNotificationService {
    private final ApplicationSettingService settings;
    private final TruckMaintenanceHistoryRepository histories;
    private final TelegramSettingRepository telegram;
    private final RestTemplate rest;
    private final TruckMaintenanceRepository maintenance;
    public record Notice(java.time.LocalDateTime arrivedAt,boolean partial) {}
    @org.springframework.transaction.annotation.Transactional

    public Notice notifyArrival(Long truckId){
        if(!settings.allowTruckMaintenanceStatus()) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.disabled");
        var candidates=histories.findCurrentClosed(truckId);
        if(candidates.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.stale");
        var records=maintenance.lockSelected(candidates.stream().map(r->r.getId()).sorted().toList());
        var current=new ArrayList<sv.timdev.entity.TruckMaintenanceHistory>();
        for(var record:records){
            var history=histories.lockByTruckMaintenanceId(record.getId()).orElse(null);
            if(history!=null && history.isActive() && record.getStatus()==sv.timdev.enums.TruckMaintenanceStatus.CLOSED) current.add(history);
        }
        if(current.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.stale");
        var pending=current.stream().filter(h->h.getGarageArrivedAt()==null).toList();
        if(pending.isEmpty()) return new Notice(current.stream().map(h->h.getGarageArrivedAt()).max(java.time.LocalDateTime::compareTo).orElseThrow(),false);
        var targets=telegram.findByIsActiveTrue().stream().filter(t->t.getNotificationType()==TelegramNotificationType.TRUCK_MAINTENANCE && t.getChatId()!=null && !t.getChatId().isBlank()).toList();
        if(targets.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.no_target");
        String types=pending.stream().map(h->h.getMaintenanceType().getDisplayName()).distinct().collect(Collectors.joining(" / "));
        var arrivedAt=LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh"));
        String time=arrivedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a",Locale.ENGLISH));
        String actor=resolveNotifiedBy();
        String text="This Truck is on "+types+" maintenance, arrived at Garage "+time+"\nTruck: "+pending.get(0).getTruck().getLicensePlate()+(actor!=null?"\nNotified by: "+actor:"");
        int sent=0;
        for(var target:targets){
            try {
                var response=rest.postForObject("https://api.telegram.org/bot"+target.getBotToken()+"/sendMessage",Map.of("chat_id",target.getChatId(),"text",text),Map.class);
                if(response!=null && Boolean.TRUE.equals(response.get("ok"))) sent++;
            } catch(Exception ex){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Garage arrival notification failed for truck {}",truckId);}
        }
        if(sent==0) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"maintenance.gate.failed");
        // Any acknowledged delivery consumes this cycle's notification, avoiding resend to successful destinations.
        pending.forEach(h->h.setGarageArrivedAt(arrivedAt));histories.saveAll(pending);histories.flush();
        return new Notice(arrivedAt,sent<targets.size());
    }

    private String resolveNotifiedBy() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        String name = auth.getName();
        return (name != null && !name.isBlank() && !"anonymousUser".equals(name)) ? name : null;
    }
}
