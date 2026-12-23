package sv.timdev.service;

import java.time.*;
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
    public record Notice(LocalDateTime arrivedAt, boolean partial, List<String> history,
                         long waitSeconds, boolean coolingDown) {
        public Notice(LocalDateTime arrivedAt, boolean partial) {
            this(arrivedAt, partial, List.of(), 0, false);
        }
    }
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
        var before = GarageReminders.forCycle(current);
        int minutes = settings.arrivalReminderMinutes();
        long remaining = before.remaining(minutes);
        if (remaining > 0) return new Notice(before.arrivedAt(), false, before.lines(), remaining, true);
        var targets=telegram.findByIsActiveTrue().stream().filter(t->t.getNotificationType()==TelegramNotificationType.TRUCK_MAINTENANCE && t.getChatId()!=null && !t.getChatId().isBlank()).toList();
        if(targets.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"maintenance.gate.no_target");
        String types = current.stream().map(h -> switch (h.getMaintenanceType()) {
            case GREASING -> "បាញ់ខ្លាញ់";
            case ENGINE_OIL_CHANGE -> "ប្ដូរប្រេងម៉ាស៊ីន";
        }).distinct().collect(Collectors.joining(" / "));
        var now = LocalDateTime.now(GarageReminders.ZONE).withNano(0);
        var arrival = before.arrivedAt() == null ? now : before.arrivedAt();
        String actor = resolveNotifiedBy();
        var receipts = new HashMap<String, Long>();
        for (var target : targets) {
            String chat = target.getChatId();
            var message = GarageMessage.render(target, current.get(0).getTruck().getLicensePlate(),
                    types, arrival, now, actor, before.times().size() + 1);
            var body = new HashMap<String, Object>();
            body.put("chat_id", chat);
            body.put("text", message.text());
            if (!message.entities().isEmpty()) body.put("entities", message.entities());
            Long parent = before.parents().get(chat);
            if (parent != null) {
                body.put("reply_parameters", Map.of("message_id", parent, "allow_sending_without_reply", false));
            }
            try {
                var response = rest.postForObject("https://api.telegram.org/bot" + target.getBotToken() + "/sendMessage", body, Map.class);
                if (response != null && Boolean.TRUE.equals(response.get("ok"))
                        && response.get("result") instanceof Map<?,?> result
                        && result.get("message_id") instanceof Number id && id.longValue() > 0) {
                    receipts.put(chat, id.longValue());
                    Object replyId = result.get("reply_to_message") instanceof Map<?,?> reply
                            ? reply.get("message_id") : null;
                    org.slf4j.LoggerFactory.getLogger(getClass()).info(
                            "Garage Telegram receipt truck={} message={} replyTo={} textMatches={}",
                            truckId, id, replyId, message.text().equals(result.get("text")));
                }
            } catch (org.springframework.web.client.RestClientException ex) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn("Garage arrival notification failed for truck {}", truckId);
            }
        }
        if (receipts.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"maintenance.gate.failed");
        for (var history : current) {
            if (history.getGarageArrivedAt() == null) history.setGarageArrivedAt(now);
            receipts.forEach((chat,id) -> history.getGarageDeliveries().add(
                    new sv.timdev.entity.TruckMaintenanceHistory.GarageDelivery(now, actor, chat, id, history.getGarageReminderCycle())));
        }
        histories.saveAll(current);
        histories.flush();
        var after = GarageReminders.forCycle(current);
        return new Notice(arrival, receipts.size() < targets.size(), after.lines(), after.remaining(minutes), false);
    }

    private String resolveNotifiedBy() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return null;
        String name = auth.getName();
        return (name != null && !name.isBlank() && !"anonymousUser".equals(name)) ? name : null;
    }
}
