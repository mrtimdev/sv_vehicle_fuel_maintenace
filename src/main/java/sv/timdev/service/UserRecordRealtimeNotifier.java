package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sv.timdev.entity.Truck;

@Slf4j
@Service
public class UserRecordRealtimeNotifier {
    public static final String TOPIC = "/topic/truck-status-updates";

    private SimpMessagingTemplate messagingTemplate;

    public record TruckStatusEvent(
            String type,
            String action,
            Long truckId,
            String licensePlate,
            String status,
            String timestamp
    ) {}

    @Autowired(required = false)
    public void setMessagingTemplate(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publish(String type, String action, Truck truck, String status) {
        if (messagingTemplate == null) return;
        var event = new TruckStatusEvent(
                type,
                action,
                truck != null ? truck.getId() : null,
                truck != null ? truck.getLicensePlate() : null,
                status,
                LocalDateTime.now(ZoneId.of("Asia/Phnom_Penh")).toString()
        );
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
    }

    private void send(TruckStatusEvent event) {
        try {
            messagingTemplate.convertAndSend(TOPIC, event);
        } catch (Exception ex) {
            log.warn("Failed to publish WebSocket truck status event: {}", ex.getMessage());
        }
    }
}
