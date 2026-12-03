package sv.timdev.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.entity.DriverAppBlocking;
import sv.timdev.entity.Truck;
import sv.timdev.enums.DriverAppStatus;
import sv.timdev.repository.DriverAppBlockingRepository;
import sv.timdev.service.DriverAppBlockingService;

class DriverAppBlockingApiControllerTest {
    private DriverAppBlockingRepository records;
    private DriverAppBlockingService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        records = mock(DriverAppBlockingRepository.class);
        service = mock(DriverAppBlockingService.class);
        var controller = new DriverAppBlockingApiController(records, service);
        ReflectionTestUtils.setField(controller, "expectedApiKey", "TEST_KEY");
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void rejectsMissingOrInvalidApiKey() throws Exception {
        mvc.perform(get("/api/v1/all/driver-app-blocking"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/all/driver-app-blocking").header("x-api-key", "WRONG"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/all/driver-app-blocking/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"3E-4081\",\"reason\":\"Test\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/all/driver-app-blocking/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/all/driver-app-blocking/1/status").header("x-api-key", "WRONG")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidStatusAndReportsMissingEditTarget() throws Exception {
        String base = "/api/v1/all/driver-app-blocking/1";
        mvc.perform(put(base + "/status").header("x-api-key", "TEST_KEY").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":1,\"reason\":\"test\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
        when(service.edit(1L, 0L, LocalDate.of(2026, 12, 2), "Updated", "API"))
                .thenThrow(new NoSuchElementException("Record not found."));
        mvc.perform(put(base).header("x-api-key", "TEST_KEY").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"date\":\"2026-12-02\",\"reason\":\"Updated\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @SuppressWarnings("unchecked")
    void listsPaginatedRecordsWithFiltersAndValidatesBadParams() throws Exception {
        var truck = new Truck(); truck.setId(4L); truck.setLicensePlate("3E-4081");
        var record = new DriverAppBlocking();
        record.setId(1L); record.setVersion(0L); record.setTruck(truck);
        record.setDate(LocalDate.of(2026, 11, 18)); record.setReason("No GPS");
        record.setDriverAppStatus(DriverAppStatus.BLOCKED);
        record.setCreatedAt(LocalDateTime.of(2026, 11, 18, 10, 0));
        record.setUpdatedAt(record.getCreatedAt());

        when(records.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record)));

        mvc.perform(get("/api/v1/all/driver-app-blocking")
                        .header("x-api-key", "TEST_KEY")
                        .param("q", "3E-4081")
                        .param("status", "BLOCKED")
                        .param("startDate", "2026-11-01")
                        .param("endDate", "2026-11-30")
                        .param("page", "0")
                        .param("size", "25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].licensePlate").value("3E-4081"))
                .andExpect(jsonPath("$.content[0].status").value("BLOCKED"));

        mvc.perform(get("/api/v1/all/driver-app-blocking")
                        .header("truck-status.api-key", "TEST_KEY")
                        .param("status", "INVALID"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/all/driver-app-blocking")
                        .header("x-api-key", "TEST_KEY")
                        .param("startDate", "2026-11-20")
                        .param("endDate", "2026-11-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void appliesBlockByLicensePlateAndMapsErrors() throws Exception {
        var truck = new Truck(); truck.setId(4L); truck.setLicensePlate("3E-4081");
        var record = new DriverAppBlocking();
        record.setId(1L); record.setVersion(0L); record.setTruck(truck);
        record.setDate(LocalDate.of(2026, 11, 18)); record.setReason("No GPS");
        record.setDriverAppStatus(DriverAppStatus.BLOCKED);
        record.setCreatedAt(LocalDateTime.of(2026, 11, 18, 10, 0));
        record.setUpdatedAt(record.getCreatedAt());

        when(service.applyBlockByLicensePlate("3E-4081", LocalDate.of(2026, 11, 18), "No GPS", "external-sync"))
                .thenReturn(new DriverAppBlockingService.ApplyBlockResult(record, true));

        mvc.perform(post("/api/v1/all/driver-app-blocking/block")
                        .header("x-api-key", "TEST_KEY")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"3E-4081\",\"date\":\"2026-11-18\",\"reason\":\"No GPS\",\"actor\":\"external-sync\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.licensePlate").value("3E-4081"))
                .andExpect(jsonPath("$.data.status").value("BLOCKED"));

        when(service.applyBlockByLicensePlate("UNKNOWN", null, "No GPS", null))
                .thenThrow(new NoSuchElementException("Truck not found: UNKNOWN"));
        mvc.perform(post("/api/v1/all/driver-app-blocking/block")
                        .header("x-api-key", "TEST_KEY")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"UNKNOWN\",\"reason\":\"No GPS\"}"))
                .andExpect(status().isNotFound());

        when(service.applyBlockByLicensePlate("3E-4081", null, "No GPS", null))
                .thenThrow(new IllegalStateException("This truck is already blocked in DriverApp."));
        mvc.perform(post("/api/v1/all/driver-app-blocking/block")
                        .header("x-api-key", "TEST_KEY")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licensePlate\":\"3E-4081\",\"reason\":\"No GPS\"}"))
                .andExpect(status().isConflict());
    }
}
