package sv.timdev.service;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestTemplate;
import org.slf4j.LoggerFactory;
import sv.timdev.repository.*;
import sv.timdev.enums.TelegramNotificationType;
@Service @RequiredArgsConstructor
public class TruckMaintenanceTelegramNotifier {
 private final TelegramSettingRepository settings;
 private final TruckMaintenanceRepository records;
 private final RestTemplate rest;
 @TransactionalEventListener @Transactional(propagation=Propagation.REQUIRES_NEW)
 public void opened(TruckMaintenanceService.Opened event) {
  var record=records.lockById(event.id()).orElse(null); if(record==null) return;
  for(var setting:settings.findByIsActiveTrue()) {
   if(setting.getNotificationType()!=TelegramNotificationType.TRUCK_MAINTENANCE || setting.getChatId()==null || setting.getChatId().isBlank()) continue;
   Map<String,Object> body=new HashMap<>();body.put("chat_id",setting.getChatId());
   body.put("text","Truck maintenance request opened\nVehicle: "+event.plate()+"\nMaintenance type: "+record.getMaintenanceType().getDisplayName()+"\nDate: "+event.date()+"\nReason: "+event.reason()+"\nOpened by: "+event.actor());
   if(Objects.equals(record.getTelegramSettingId(),setting.getId()) && Objects.equals(record.getTelegramChatId(),setting.getChatId()) && record.getTelegramMessageId()!=null) {
    body.put("reply_parameters",Map.of("message_id",record.getTelegramMessageId(),"allow_sending_without_reply",true));
   }
   try {
    Map<?,?> response=rest.postForObject("https://api.telegram.org/bot"+setting.getBotToken()+"/sendMessage",body,Map.class);
    if(response!=null && Boolean.TRUE.equals(response.get("ok")) && response.get("result") instanceof Map<?,?> result && result.get("message_id") instanceof Number id) {
     record.setTelegramSettingId(setting.getId());record.setTelegramChatId(setting.getChatId());record.setTelegramMessageId(id.intValue());records.save(record);
    } else LoggerFactory.getLogger(getClass()).warn("Truck maintenance Telegram notification was not accepted for record {}",event.id());
   } catch(Exception e) { LoggerFactory.getLogger(getClass()).warn("Truck maintenance Telegram notification failed for record {}",event.id()); }
  }
 }
}
