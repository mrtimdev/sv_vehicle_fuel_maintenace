package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.controller.DriverAppBlockingApiController;
import sv.timdev.controller.DriverAppBlockingController;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import sv.timdev.entity.TelegramSetting;
import sv.timdev.entity.Truck;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.enums.TelegramNotificationType;
import sv.timdev.repository.*;

@DataJpaTest(showSql=false, properties={
    "spring.datasource.url=jdbc:h2:mem:driver-blocking;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false", "logging.level.root=ERROR", "debug=false"
})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes=DriverAppBlockingPersistenceTest.Config.class)
class DriverAppBlockingPersistenceTest {
    @Configuration @EntityScan(basePackageClasses=Truck.class)
    @EnableJpaRepositories(basePackageClasses=DriverAppBlockingRepository.class)
    @Import({DriverAppBlockingService.class, DriverAppBlockingNotificationService.class})
    static class Config {}
    @Autowired DriverAppBlockingService service;
    @Autowired DriverAppBlockingRepository records;
    @Autowired DriverAppStatusHistoryRepository history;
    @Autowired TruckRepository trucks;
    @Autowired TelegramSettingRepository settings;
    @MockitoBean RestTemplate rest;
    @Autowired jakarta.persistence.EntityManager em;

    @Test void sendsOneTelegramPerCommittedFormAndApiWrite() throws Exception {
        new sv.timdev.listener.AuditListener().init(mock(AuditLogService.class));
        var truck = new Truck();
        truck.setLicensePlate("ALERT-TEST");
        trucks.saveAndFlush(truck);
        var setting = new TelegramSetting();
        setting.setBotName("driver-test");
        setting.setBotToken("test-token");
        setting.setChatId("123");
        setting.setNotificationType(TelegramNotificationType.DRIVER_APP_BLOCKING);
        settings.save(setting);
        when(rest.postForObject(anyString(), any(), eq(Map.class))).thenReturn(Map.of("ok", true));
        var api = new DriverAppBlockingApiController(records, service);
        ReflectionTestUtils.setField(api, "expectedApiKey", "test-key");
        var web = new DriverAppBlockingController(records, history, trucks, service);
        var mvc = MockMvcBuilders.standaloneSetup(web, api).build();
        String base = "/api/v1/all/driver-app-blocking";

        var date = LocalDate.of(2026, 12, 2);
        mvc.perform(post("/driver-app-blocking/create/ajax").param("truckId", truck.getId().toString())
                        .param("date", date.toString()).param("reason", "Missing GPS")
                        .principal(new UsernamePasswordAuthenticationToken("operator", "")))
                .andExpect(status().isOk());
        var record = records.findByTruck_Id(truck.getId()).orElseThrow();
        verifyNoInteractions(rest);
        TestTransaction.flagForCommit();
        TestTransaction.end();
        verifyAlert("🔒 *Truck blocked in DriverApp*", "🚚 *Truck:* `ALERT-TEST`", "📅 *Block date:* 2 Dec 2026",
                "📊 *Status:* BLOCK", "📝 *Reason:*\nMissing GPS", "👤 *Blocked by:* operator");

        String form = "/driver-app-blocking/" + record.getId();
        mvc.perform(post(form + "/edit").param("version", record.getVersion().toString())
                        .param("date", "2026-12-03").param("reason", "Check [GPS]!")
                        .principal(new UsernamePasswordAuthenticationToken("web_editor", "")))
                .andExpect(status().isOk());
        verifyAlert("✏️ *DriverApp record edited*", "3 Dec 2026", "Check \\[GPS\\]\\!", "*Edited by:* web\\_editor");
        mvc.perform(post(form + "/status").param("version", String.valueOf(record.getVersion() + 1))
                        .param("status", "OPENED").param("reason", "GPS restored")
                        .principal(new UsernamePasswordAuthenticationToken("reviewer", "")))
                .andExpect(status().isOk());
        verifyAlert("🔓 *Truck reopened in DriverApp*", "~BLOCK~ \\-\\> OPENED", "GPS restored", "*Changed by:* reviewer");

        TestTransaction.start();
        service.applyBlockByLicensePlate("ALERT-TEST", date, "Rolled back", null);
        TestTransaction.flagForRollback();
        TestTransaction.end();
        verifyNoMoreInteractions(rest);

        String block = """
                {"licensePlate":"ALERT-TEST","date":"2026-12-02","reason":"GPS offline again"}
                """;
        mvc.perform(post(base + "/block").header("x-api-key", "test-key").contentType(MediaType.APPLICATION_JSON).content(block))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("BLOCKED"));
        verifyAlert("~OPENED~ \\-\\> BLOCK", "GPS offline again", "*Changed by:* API");
        mvc.perform(post(base + "/block").header("x-api-key", "test-key").contentType(MediaType.APPLICATION_JSON).content(block))
                .andExpect(status().isConflict());

        String path = base + "/" + record.getId();
        long version = records.findById(record.getId()).orElseThrow().getVersion();
        String update = """
                {"version":%d,"date":"2026-12-04","reason":"ពិនិត្យ *GPS*","actor":"remote_editor"}
                """.formatted(version);
        mvc.perform(put(path).header("truck-status.api-key", "test-key").contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(version + 1))
                .andExpect(jsonPath("$.data.reason").value("ពិនិត្យ *GPS*"));
        verifyAlert("✏️ *DriverApp record edited*", "4 Dec 2026", "ពិនិត្យ \\*GPS\\*", "*Edited by:* remote\\_editor");
        mvc.perform(put(path).header("x-api-key", "test-key").contentType(MediaType.APPLICATION_JSON).content(update))
                .andExpect(status().isConflict());

        String change = """
                {"version":%d,"status":"OPENED","reason":"Cleared by dispatch"}
                """.formatted(version + 1);
        mvc.perform(put(path + "/status").header("x-api-key", "test-key").contentType(MediaType.APPLICATION_JSON).content(change))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("OPENED"))
                .andExpect(jsonPath("$.data.version").value(version + 2));
        verifyAlert("~BLOCK~ \\-\\> OPENED", "Cleared by dispatch", "*Changed by:* API");

        var secondTruck = new Truck();
        secondTruck.setLicensePlate("API-TEST");
        trucks.saveAndFlush(secondTruck);
        mvc.perform(post(base + "/block").header("x-api-key", "test-key").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"API-TEST\",\"reason\":\"Inspection pending\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("BLOCKED"));
        verifyAlert("🔒 *Truck blocked in DriverApp*", "`API-TEST`", "Inspection pending", "*Blocked by:* API");
        verifyNoMoreInteractions(rest);
    }

    private void verifyAlert(String... fragments) {
        verify(rest).postForObject(eq("https://api.telegram.org/bottest-token/sendMessage"), argThat((Map<?, ?> body) ->
                "123".equals(body.get("chat_id")) && "MarkdownV2".equals(body.get("parse_mode"))
                        && !body.get("text").toString().contains("Block source")
                        && java.util.Arrays.stream(fragments).allMatch(body.get("text").toString()::contains)), eq(Map.class));
    }

    @Test void savesVersionedTransitionsAndOrderedAuditTrail() {
        new sv.timdev.listener.AuditListener().init(org.mockito.Mockito.mock(AuditLogService.class));
        var truck=new Truck();truck.setLicensePlate("DRIVER-TEST");trucks.saveAndFlush(truck);
        var record=service.create(LocalDate.of(2026,11,18),truck.getId(),"Initial block","creator");
        Long id=record.getId();Long initialVersion=record.getVersion();
        service.changeStatus(id,initialVersion,DriverAppStatus.OPENED,"Documents approved","reviewer");
        records.flush();em.clear();
        var updated=records.findById(id).orElseThrow();
        assertEquals(DriverAppStatus.OPENED,updated.getDriverAppStatus());assertTrue(updated.getVersion()>initialVersion);
        service.changeStatus(id,updated.getVersion(),DriverAppStatus.BLOCKED,"Documents expired","operator");
        records.flush();em.clear();
        assertEquals(DriverAppStatus.BLOCKED,records.findById(id).orElseThrow().getDriverAppStatus());
        var events=history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25));
        assertEquals(3,events.getTotalElements());
        assertEquals("Documents expired",events.getContent().get(0).getReason());
        assertEquals(DriverAppStatus.OPENED,events.getContent().get(0).getFromStatus());
        assertEquals("reviewer",events.getContent().get(1).getChangedBy());
        assertNull(events.getContent().get(2).getFromStatus());
        assertTrue(records.existsByTruckId(truck.getId()));
        var current = records.findById(id).orElseThrow();
        service.edit(id, current.getVersion(), LocalDate.of(2026,11,19), "Corrected date", "editor");
        records.flush();em.clear();
        current = records.findById(id).orElseThrow();
        assertEquals(LocalDate.of(2026,11,19), current.getDate());
        assertEquals(3, history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25)).getTotalElements());
        service.delete(id, current.getVersion());
        records.flush();em.clear();
        assertFalse(records.existsById(id));
        assertEquals(0, history.findByBlockingIdOrderByIdDesc(id,PageRequest.of(0,25)).getTotalElements());
        assertTrue(trucks.existsById(truck.getId()));
    }
}
