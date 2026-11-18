package sv.timdev.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.TruckMonitoringPageResponse;
import sv.timdev.dto.TruckMonitoringStatusDTO;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.enums.TruckMaintenanceType;
import sv.timdev.service.TruckMaintenanceService;

class TruckMonitoringApiControllerTest {

    private final TruckMaintenanceService service = org.mockito.Mockito.mock(TruckMaintenanceService.class);
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        TruckMonitoringApiController controller = new TruckMonitoringApiController(service);
        ReflectionTestUtils.setField(controller, "expectedApiKey", "TIMDEV19962026");
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private TruckMonitoringStatusDTO sampleDto(Long id, String plate, String dept, TruckMaintenanceType type,
            TruckMaintenanceStatus status, LocalDate requestDate) {
        return new TruckMonitoringStatusDTO(
                id,
                100L + id,
                plate,
                "FUSO-2020",
                2020,
                dept,
                type.name(),
                type.getDisplayName(),
                requestDate,
                new BigDecimal("5000.000"),
                new BigDecimal("120000.000"),
                LocalDate.of(2026, 9, 1),
                new BigDecimal("115000.000"),
                new BigDecimal("120000.000"),
                BigDecimal.ZERO,
                status.name(),
                status == TruckMaintenanceStatus.OPENED ? "Scheduled regular maintenance" : null,
                status == TruckMaintenanceStatus.OPENED ? requestDate : null,
                LocalDateTime.of(2026, 10, 30, 8, 30),
                LocalDateTime.of(2026, 10, 30, 8, 0),
                "admin",
                status == TruckMaintenanceStatus.OPENED ? "supervisor" : null,
                status == TruckMaintenanceStatus.OPENED ? LocalDateTime.of(2026, 10, 30, 9, 0) : null);
    }

    @Test
    void missingApiKeyHeaderReturns401Unauthorized() throws Exception {
        mvc.perform(get("/api/v1/all/truck-statuses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid or missing x-api-key header."));

        verifyNoInteractions(service);
    }

    @Test
    void wrongApiKeyHeaderReturns401Unauthorized() throws Exception {
        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "WRONG_KEY"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Invalid or missing x-api-key header."));

        verifyNoInteractions(service);
    }

    @Test
    void validApiKeyWithDefaultParamsReturns200AndPageResponse() throws Exception {
        var item = sampleDto(1L, "3D-0122", "Operations", TruckMaintenanceType.GREASING,
                TruckMaintenanceStatus.CLOSED, LocalDate.of(2026, 10, 30));
        var pageResponse = new TruckMonitoringPageResponse<>(
                true,
                List.of(item),
                0,
                20,
                1L,
                1,
                true,
                true,
                false,
                1,
                "licensePlate",
                "asc");

        when(service.getMonitoringStatuses(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq("licensePlate"), eq("asc"), eq(0), eq(20)))
                .thenReturn(pageResponse);

        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.sortBy").value("licensePlate"))
                .andExpect(jsonPath("$.direction").value("asc"))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].licensePlate").value("3D-0122"))
                .andExpect(jsonPath("$.content[0].department").value("Operations"))
                .andExpect(jsonPath("$.content[0].maintenanceType").value("GREASING"))
                .andExpect(jsonPath("$.content[0].status").value("CLOSED"));

        verify(service).getMonitoringStatuses(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                eq("licensePlate"), eq("asc"), eq(0), eq(20));
    }

    @Test
    void filtersAndSortingAreForwardedCorrectly() throws Exception {
        var item = sampleDto(2L, "3A-5555", "Logistics", TruckMaintenanceType.ENGINE_OIL_CHANGE,
                TruckMaintenanceStatus.OPENED, LocalDate.of(2026, 10, 29));
        var pageResponse = new TruckMonitoringPageResponse<>(
                true,
                List.of(item),
                1,
                10,
                15L,
                2,
                false,
                true,
                false,
                1,
                "department",
                "desc");

        when(service.getMonitoringStatuses(
                eq(LocalDate.of(2026, 10, 29)),
                isNull(),
                isNull(),
                eq("Logistics"),
                eq(TruckMaintenanceType.ENGINE_OIL_CHANGE),
                eq(TruckMaintenanceStatus.OPENED),
                eq("3A-5555"),
                eq("department"),
                eq("desc"),
                eq(1),
                eq(10)))
                .thenReturn(pageResponse);

        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026")
                .param("page", "1")
                .param("size", "10")
                .param("sortBy", "department")
                .param("direction", "desc")
                .param("requestedDate", "2026-10-29")
                .param("department", "Logistics")
                .param("maintenanceType", "ENGINE_OIL_CHANGE")
                .param("status", "OPENED")
                .param("licensePlate", "3A-5555"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.sortBy").value("department"))
                .andExpect(jsonPath("$.direction").value("desc"))
                .andExpect(jsonPath("$.content[0].licensePlate").value("3A-5555"))
                .andExpect(jsonPath("$.content[0].garageArrivedAt").value("2026-10-30T09:00:00"));

        verify(service).getMonitoringStatuses(
                eq(LocalDate.of(2026, 10, 29)),
                isNull(),
                isNull(),
                eq("Logistics"),
                eq(TruckMaintenanceType.ENGINE_OIL_CHANGE),
                eq(TruckMaintenanceStatus.OPENED),
                eq("3A-5555"),
                eq("department"),
                eq("desc"),
                eq(1),
                eq(10));
    }

    @Test
    void dateRangeFilterSupported() throws Exception {
        var pageResponse = new TruckMonitoringPageResponse<TruckMonitoringStatusDTO>(
                true, List.of(), 0, 20, 0, 0, true, true, true, 0, "requestDate", "asc");

        when(service.getMonitoringStatuses(
                isNull(),
                eq(LocalDate.of(2026, 10, 1)),
                eq(LocalDate.of(2026, 10, 31)),
                isNull(),
                isNull(),
                isNull(),
                isNull(),
                eq("requestDate"),
                eq("asc"),
                eq(0),
                eq(20)))
                .thenReturn(pageResponse);

        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026")
                .param("startDate", "2026-10-01")
                .param("endDate", "2026-10-31")
                .param("sortBy", "requestDate")
                .param("direction", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empty").value(true));
    }

    @Test
    void startDateAfterEndDateReturns400BadRequest() throws Exception {
        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026")
                .param("startDate", "2026-10-31")
                .param("endDate", "2026-10-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Start date must not be after end date."));

        verifyNoInteractions(service);
    }

    @Test
    void invalidMaintenanceTypeReturns400BadRequest() throws Exception {
        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026")
                .param("maintenanceType", "BRAKES"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid maintenance type: BRAKES. Allowed values: GREASING, ENGINE_OIL_CHANGE."));

        verifyNoInteractions(service);
    }

    @Test
    void invalidStatusReturns400BadRequest() throws Exception {
        mvc.perform(get("/api/v1/all/truck-statuses")
                .header("x-api-key", "TIMDEV19962026")
                .param("status", "IN_PROGRESS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid status: IN_PROGRESS. Allowed values: CLOSED, OPENED."));

        verifyNoInteractions(service);
    }
}
