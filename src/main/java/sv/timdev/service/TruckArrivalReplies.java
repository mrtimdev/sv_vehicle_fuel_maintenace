package sv.timdev.service;

import static sv.timdev.service.TruckReplyMessage.Step.*;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import sv.timdev.entity.ApplicationSetting;
import sv.timdev.listener.TruckActivityListener.Change;
import sv.timdev.repository.ApplicationSettingRepository;
import sv.timdev.repository.TruckArrivalRepository;

@Service
@RequiredArgsConstructor
public class TruckArrivalReplies {
    private final ApplicationSettingRepository settings;
    private final TruckArrivalRepository arrivals;
    private final TruckArrivals workflow;
    private final TruckArrivalTelegram telegram;

    // Only committed milestones can trigger a reply. Serialize receipts for concurrent imports and edits.
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onChange(Change change) {
        if (!settings.findFirstByOrderByIdAsc().map(ApplicationSetting::isArrivalAutoReply).orElse(false)) return;
        var a = arrivals.findFirstByTruck_IdOrderByIdDesc(change.truckId()).orElse(null);
        if (a == null || a.getTelegramMessageId() == null || a.getTelegramChatId() == null
                || a.getDeductionReplyId() != null) return;

        var now = LocalDateTime.now();
        var trip = workflow.currentTrip(a,now);
        if ("DESTINATION".equals(change.source())) {
            if (a.getDestinationReplyId() != null) return;
            var stop = workflow.destination(a,trip,now);
            if (stop == null || !stop.id().equals(change.recordId())) return;
            a.setDestinationReplyId(telegram.reply(a,DESTINATION,stop,null,now));
            return;
        }
        if (trip == null || !trip.source().equals(change.source()) || !trip.id().equals(change.recordId())) return;
        if (change.added() && a.getFuelReplyId() == null)
            a.setFuelReplyId(telegram.reply(a,FUEL,null,trip,now));
        if (trip.deductedAt() != null)
            a.setDeductionReplyId(telegram.reply(a,DEDUCTION,null,trip,now));
    }
}
