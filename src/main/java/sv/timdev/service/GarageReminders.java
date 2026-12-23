package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import sv.timdev.entity.TruckMaintenanceHistory;
import sv.timdev.entity.TruckMaintenanceHistory.GarageDelivery;

/** One notification per send, even when two maintenance types or multiple chats are involved. */
record GarageReminders(LocalDateTime arrivedAt, List<LocalDateTime> times, Map<Integer,String> senders, Map<String,Long> parents) {
    static final ZoneId ZONE = ZoneId.of("Asia/Phnom_Penh");

    static GarageReminders forCycle(Collection<TruckMaintenanceHistory> histories) {
        var timeline = new TreeMap<LocalDateTime,String>();
        var latest = new HashMap<String,GarageDelivery>();
        for (var history : histories) {
            for (var delivery : history.getGarageDeliveries()) {
                if (!Objects.equals(history.getGarageReminderCycle(), delivery.cycle())) continue;
                timeline.put(delivery.sentAt(), delivery.sender());
                latest.merge(delivery.chatId(), delivery, (a,b) -> a.sentAt().isAfter(b.sentAt()) ? a : b);
            }
        }
        var senders = new HashMap<Integer,String>();
        int number = 0;
        for (String sender : timeline.values()) {
            number++;
            if (sender != null) senders.put(number,sender);
        }
        var parents = new HashMap<String,Long>();
        latest.forEach((chat,d) -> parents.put(chat,d.messageId()));
        // Arrival dates predate delivery tracking and do not prove a message was sent.
        var arrival = histories.stream().map(TruckMaintenanceHistory::getGarageArrivedAt)
                .filter(Objects::nonNull).min(LocalDateTime::compareTo).orElse(timeline.isEmpty() ? null : timeline.firstKey());
        return new GarageReminders(arrival,List.copyOf(timeline.keySet()),senders,parents);
    }

    long remaining(int minutes) {
        return TruckArrivals.waitSeconds(times,minutes,LocalDateTime.now(ZONE));
    }

    List<String> lines() {
        return TruckArrivals.reminderHistory(times,senders);
    }
}
