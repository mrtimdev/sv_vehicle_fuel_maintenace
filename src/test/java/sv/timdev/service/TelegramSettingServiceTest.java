package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.TelegramSettingRepository;

class TelegramSettingServiceTest {
    @Test
    void enforcesUniqueBotNameOnlyAndAllowsSharedBotToken() {
        var repo = mock(TelegramSettingRepository.class);
        var service = new TelegramSettingService();
        ReflectionTestUtils.setField(service, "repository", repo);

        when(repo.findByIsActiveTrue()).thenReturn(List.of());
        when(repo.save(any(TelegramSetting.class))).thenAnswer(inv -> inv.getArgument(0));

        var first = new TelegramSetting();
        first.setBotName("Main Bot");
        first.setBotToken("123:ABC");
        first.setChatId("-1001");
        first.setNotificationType(TelegramNotificationType.GENERAL);
        when(repo.existsByBotNameIgnoreCase("Main Bot")).thenReturn(false);
        when(repo.existsByChatIdAndNotificationType("-1001", TelegramNotificationType.GENERAL)).thenReturn(false);
        assertEquals("Main Bot", service.saveSetting(first).getBotName());

        var second = new TelegramSetting();
        second.setBotName("DriverApp Bot");
        second.setBotToken("123:ABC");
        second.setChatId("-1001");
        second.setNotificationType(TelegramNotificationType.DRIVER_APP_BLOCKING);
        when(repo.existsByBotNameIgnoreCase("DriverApp Bot")).thenReturn(false);
        when(repo.existsByChatIdAndNotificationType("-1001", TelegramNotificationType.DRIVER_APP_BLOCKING)).thenReturn(false);
        assertEquals("123:ABC", service.saveSetting(second).getBotToken());

        verify(repo).existsByChatIdAndNotificationType("-1001", TelegramNotificationType.DRIVER_APP_BLOCKING);
        var dupChat = new TelegramSetting();
        dupChat.setBotName("Another Bot");
        dupChat.setBotToken("555:DEF");
        dupChat.setChatId(" -1001 ");
        when(repo.existsByBotNameIgnoreCase("Another Bot")).thenReturn(false);
        when(repo.existsByChatIdAndNotificationType("-1001", TelegramNotificationType.GENERAL)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.saveSetting(dupChat));

        var blankChat = new TelegramSetting();
        blankChat.setBotName("Optional Chat Bot");
        blankChat.setBotToken("123:ABC");
        blankChat.setChatId("   ");
        when(repo.existsByBotNameIgnoreCase("Optional Chat Bot")).thenReturn(false);
        assertNull(service.saveSetting(blankChat).getChatId());

        var dup = new TelegramSetting();
        dup.setBotName("  main bot ");
        dup.setBotToken("999:XYZ");
        when(repo.existsByBotNameIgnoreCase("main bot")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.saveSetting(dup));

        first.setId(1L);
        when(repo.findById(1L)).thenReturn(Optional.of(first));
        when(repo.existsByBotNameIgnoreCaseAndIdNot("Main Bot", 1L)).thenReturn(false);
        when(repo.existsByChatIdAndNotificationTypeAndIdNot("-1001", TelegramNotificationType.GENERAL, 1L)).thenReturn(false);
        assertEquals("Main Bot", service.updateSetting(1L, first).getBotName());

        var renameToDup = new TelegramSetting();
        renameToDup.setBotName("DriverApp Bot");
        renameToDup.setBotToken("123:ABC");
        renameToDup.setChatId("-1001");
        when(repo.existsByBotNameIgnoreCaseAndIdNot("DriverApp Bot", 1L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.updateSetting(1L, renameToDup));
    }

    @Test
    void indexTemplateRendersSettingRowWithoutThymeleafErrors() {
        var setting = new TelegramSetting();
        setting.setId(1L);
        setting.setBotName("DriverApp Bot");
        setting.setBotToken("123:ABC");
        setting.setChatId("-1001");
        setting.setIsActive(null);
        setting.setIsVerified(null);
        setting.setNotificationType(TelegramNotificationType.DRIVER_APP_BLOCKING);
        setting.setCreatedAt(java.time.LocalDateTime.of(2026, 11, 18, 12, 0));

        var servlet = new org.springframework.mock.web.MockServletContext();
        var request = new org.springframework.mock.web.MockHttpServletRequest(servlet);
        var exchange = org.thymeleaf.web.servlet.JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new org.springframework.mock.web.MockHttpServletResponse());
        var model = new java.util.HashMap<String, Object>();
        model.put("settings", List.of(setting));
        model.put("verifiedCount", 0L);
        model.put("notVerifiedCount", 1L);
        model.put("activedCount", 1L);
        var context = new org.thymeleaf.context.WebContext(exchange, java.util.Locale.ENGLISH, model);
        var resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(org.thymeleaf.templatemode.TemplateMode.HTML);
        var engine = new org.thymeleaf.spring6.SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        String html = engine.process(new org.thymeleaf.TemplateSpec("telegram-settings/index",
                java.util.Set.of("content"), org.thymeleaf.templatemode.TemplateMode.HTML, null), context);
        assertTrue(html.contains("DriverApp Bot"));
        assertTrue(html.contains("DRIVER_APP_BLOCKING"));
    }
}
