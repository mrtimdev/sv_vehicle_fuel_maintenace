package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import sv.timdev.entity.*;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.TelegramSettingRepository;
import sv.timdev.service.*;

class TruckArrivalSettingsTest {
    @Test void ajaxCreateEditAndRejectIncorrectTemplatesWithoutChangingDistanceBot() throws Exception {
        var repository = mock(TelegramSettingRepository.class);
        var distance = new TelegramSetting();
        distance.setNotificationType(TelegramNotificationType.TRUCK_DISTANCE_SYNC);
        when(repository.findByIsActiveTrue()).thenReturn(List.of(distance));
        when(repository.save(any())).thenAnswer(invocation -> {
            TelegramSetting item = invocation.getArgument(0);
            item.setId(8L);
            return item;
        });
        var service = new TelegramSettingService();
        ReflectionTestUtils.setField(service,"repository",repository);
        var controller = new TelegramSettingController();
        ReflectionTestUtils.setField(controller,"telegramSettingService",service);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var create = post("/telegram-settings/store").header("X-Requested-With","XMLHttpRequest")
                .param("notificationType","TRUCK_NO_PENDING").param("botToken","123:TEST")
                .param("botName","Arrivals").param("chatId","-1").param("isActive","true")
                .param("messageTemplateKm","{heading} {arrivalTime}");
        mvc.perform(create).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(8));
        assertTrue(distance.getIsActive());
        var saved = new TelegramSetting();
        when(repository.findById(8L)).thenReturn(Optional.of(saved));
        var edit = post("/telegram-settings/update/8").header("X-Requested-With","XMLHttpRequest")
                .param("notificationType","TRUCK_NO_PENDING").param("botToken","123:TEST")
                .param("botName","Arrivals").param("chatId","-1").param("messageLanguage","EN")
                .param("messageTemplateEn","Welcome {plate} at {arrivalTime} #{reminderNumber} by {sender}")
                .param("destinationTemplateKm","គោលដៅ {destination}").param("destinationTemplateEn","Route {destination}")
                .param("fuelTemplateKm","ប្រេង {url}").param("fuelTemplateEn","Ready {recordId}")
                .param("deductionTemplateKm","សរុប {totalHours}").param("deductionTemplateEn","Done {totalHours} {url}");
        mvc.perform(edit).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(8));
        assertEquals("Welcome {plate} at {arrivalTime} #{reminderNumber} by {sender}",saved.getMessageTemplateEn());
        assertEquals(TelegramNotificationType.TRUCK_NO_PENDING,saved.getNotificationType());
        assertEquals("គោលដៅ {destination}",saved.getDestinationTemplateKm());
        assertEquals("Route {destination}",saved.getDestinationTemplateEn());
        assertEquals("ប្រេង {url}",saved.getFuelTemplateKm());
        assertEquals("Ready {recordId}",saved.getFuelTemplateEn());
        assertEquals("សរុប {totalHours}",saved.getDeductionTemplateKm());
        assertEquals("Done {totalHours} {url}",saved.getDeductionTemplateEn());
        for (var field : List.of("destinationTemplateKm","fuelTemplateEn","deductionTemplateKm"))
            mvc.perform(post("/telegram-settings/update/8").header("X-Requested-With","XMLHttpRequest")
                    .param("notificationType","TRUCK_NO_PENDING").param("botToken","123:TEST")
                    .param("botName","Arrivals").param("chatId","-1").param(field,"{url} {url}"))
                    .andExpect(status().isBadRequest());
        assertEquals("Ready {recordId}",saved.getFuelTemplateEn());
        mvc.perform(edit.param("messageTemplateKm","{url}")).andExpect(status().isBadRequest());
        verify(repository,never()).save(distance);
        var sender = new TruckArrivalTelegram(repository,RestClient.builder(),new sv.timdev.service.TruckQuickLinks(""),"http://localhost:8084");
        var result = sender.send(new TruckNoFuleRecored(),java.time.LocalDateTime.now(),"operator");
        assertNull(result.messageId());
        assertTrue(result.message().contains("សូមបើកបូត"));
    }

    @Test void arrivalRoutesRequireFuelViewPermission() {
        var access = new MenuAccessService();
        var viewer = new UsernamePasswordAuthenticationToken("operator","",List.of(new SimpleGrantedAuthority("COMPANY_TRUCK_VIEW")));
        var other = new UsernamePasswordAuthenticationToken("other","",List.of(new SimpleGrantedAuthority("DASHBOARD_VIEW")));
        for (var path : List.of("/truck-arrivals","/truck-arrivals/notify","/truck-arrivals/history","/truck-arrivals/activity","/company-trucks/8/details","/company-small-trucks/8/details")) {
            assertTrue(access.allowed(viewer,path));
            assertFalse(access.allowed(other,path));
        }
    }
}
