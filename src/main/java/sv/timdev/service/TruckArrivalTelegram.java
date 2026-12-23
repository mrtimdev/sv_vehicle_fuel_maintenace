package sv.timdev.service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.HashMap;
import sv.timdev.entity.TelegramSetting;
import org.springframework.stereotype.Service;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import sv.timdev.entity.TruckNoFuleRecored;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.TelegramSettingRepository;

@Service
public class TruckArrivalTelegram {
    private final TelegramSettingRepository settings;
    private final RestClient telegram;
    private final TruckQuickLinks links;
    private final String publicUrl;

    public TruckArrivalTelegram(TelegramSettingRepository settings, RestClient.Builder builder,
                                TruckQuickLinks links, @org.springframework.beans.factory.annotation.Value("${fuel.public-url}") String publicUrl) {
        this.links = links;
        this.publicUrl = TruckQuickLinks.publicBase(publicUrl);
        this.settings = settings;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2500);
        factory.setReadTimeout(6000);
        telegram = builder.requestFactory(factory).baseUrl("https://api.telegram.org").build();
    }

    public record Delivery(Long messageId, String message) {}

    public Delivery send(TruckNoFuleRecored arrival, LocalDateTime now, String sender) {
        var target = settings.findByIsActiveTrue().stream()
                .filter(s -> s.getNotificationType() == TelegramNotificationType.TRUCK_NO_PENDING)
                .findFirst().orElse(null);
        if (target == null) return new Delivery(null, "បានរក្សាទុក។ សូមបើកបូតជូនដំណឹងឡានមកដល់។");
        // Before chaining, only the first Telegram message ID was stored.
        Long parent = arrival.getLatestReminderMessageId();
        if (parent == null) parent = arrival.getTelegramMessageId();
        if (arrival.getNotifiedAt() != null && (parent == null || !target.getChatId().equals(arrival.getTelegramChatId())))
            return new Delivery(null,"រកមិនឃើញសារដើមក្នុងក្រុមនេះ។ សូមពិនិត្យ Telegram។");
        try {
            Long id = post(target,TruckArrivalMessage.render(target,arrival,now,sender),parent);
            if (id != null) {
                if (arrival.getNotifiedAt() == null) arrival.setTelegramChatId(target.getChatId());
                return new Delivery(id,"ផ្ញើបានជោគជ័យ។");
            }
        } catch (IllegalArgumentException invalidTemplate) {
            return new Delivery(null,"សូមពិនិត្យគំរូសារ។");
        }
        return new Delivery(null, "សូមពិនិត្យ Telegram មុនផ្ញើម្ដងទៀត។");
    }

    Long reply(TruckNoFuleRecored arrival, TruckReplyMessage.Step step,
               TruckArrivals.Stop stop, TruckArrivals.Trip trip, LocalDateTime now) {
        if (arrival.getTelegramChatId() == null || arrival.getTelegramMessageId() == null) return null;
        var target = settings.findByIsActiveTrue().stream()
                .filter(s -> s.getNotificationType() == TelegramNotificationType.TRUCK_NO_PENDING
                        && arrival.getTelegramChatId().equals(s.getChatId()))
                .findFirst().orElse(null);
        if (target == null) return null;
        String url = trip == null || !links.configured() ? null :
                publicUrl + links.path("SMALL".equals(trip.source()),trip.id());
        String text = TruckReplyMessage.render(target,arrival,step,stop,trip,url,now);
        return post(target,text,arrival.getTelegramMessageId());
    }

    private Long post(TelegramSetting target, String text, Long parent) {
        var body = new HashMap<String,Object>();
        body.put("chat_id",target.getChatId());
        body.put("text",text);
        body.put("disable_web_page_preview",true);
        body.put("parse_mode","HTML");
        if (parent != null) body.put("reply_parameters",Map.of("message_id",parent,"allow_sending_without_reply",false));
        try {
            var result = telegram.post().uri(uri -> uri.pathSegment("bot" + target.getBotToken(), "sendMessage").build())
                    .body(body).retrieve().body(com.fasterxml.jackson.databind.JsonNode.class);
            if (result != null && result.path("ok").asBoolean() && result.path("result").path("message_id").isNumber())
                return result.path("result").path("message_id").asLong();
        } catch (RuntimeException ex) {
            // Telegram embeds the bot token in the request URL. Never surface exception text.
        }
        return null;
    }
}
