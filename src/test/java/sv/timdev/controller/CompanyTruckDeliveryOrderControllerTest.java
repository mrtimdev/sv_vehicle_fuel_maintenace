package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static sv.timdev.support.DeliveryOrderTestImages.png;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.DeliveryOrderDetails;
import sv.timdev.entity.User;
import sv.timdev.service.CompanyTruckDeliveryOrderService;
import sv.timdev.service.CompanyTruckDeliveryOrderService.ReportType;

class CompanyTruckDeliveryOrderControllerTest {
    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean CompanyTruckDeliveryOrderService service() { return mock(CompanyTruckDeliveryOrderService.class); }
        @Bean CompanyTruckDeliveryOrderController controller(CompanyTruckDeliveryOrderService service) {
            return new CompanyTruckDeliveryOrderController(service);
        }
    }
    private AnnotationConfigApplicationContext context;
    private CompanyTruckDeliveryOrderService service;
    private MockMvc mvc;
    private User user;

    @BeforeEach
    void setUp() {
        context = new AnnotationConfigApplicationContext(Config.class);
        service = context.getBean(CompanyTruckDeliveryOrderService.class);
        user = new User(); user.setId(1L); user.setUsername("report-user");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(user), null, List.of(new SimpleGrantedAuthority("COMPANY_TRUCK_VIEW"))));
        mvc = MockMvcBuilders.standaloneSetup(context.getBean(CompanyTruckDeliveryOrderController.class))
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }

    @AfterEach void tearDown() { SecurityContextHolder.clearContext(); context.close(); }

    @ParameterizedTest
    @ValueSource(strings = {"company-trucks", "company-small-trucks"})
    void savesWithAndWithoutOneFileForTheCorrectReportType(String module) throws Exception {
        var type = module.equals("company-trucks") ? ReportType.BIG : ReportType.SMALL;
        var details = new DeliveryOrderDetails(); details.setNumber("DO-123");
        when(service.save(eq(type), eq(7L), eq("DO-123"), any(), same(user))).thenReturn(details);
        String url = "/" + module + "/user-record/report/7/delivery-order";
        mvc.perform(multipart(url).param("doNumber", "DO-123")).andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value("DO-123"));
        verify(service).save(type, 7L, "DO-123", null, user);
        var file = new MockMultipartFile("attachment", "proof.png", "image/png", png("proof"));
        mvc.perform(multipart(url).file(file).param("doNumber", "DO-123")).andExpect(status().isOk());
        verify(service).save(eq(type), eq(7L), eq("DO-123"), argThat(upload -> upload != null && upload.getOriginalFilename().equals("proof.png")), same(user));
    }

    @Test
    void rejectsMultipleAttachmentsAndReportsValidationErrors() throws Exception {
        var file = new MockMultipartFile("attachment", "proof.png", "image/png", png("proof"));
        String url = "/company-trucks/user-record/report/7/delivery-order";
        mvc.perform(multipart(url).file(file).file(file).param("doNumber", "DO-1"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Please attach only one file"));
        verifyNoInteractions(service);
        when(service.save(any(), anyLong(), anyString(), any(), any()))
                .thenThrow(new IllegalArgumentException("DO number is required"));
        mvc.perform(multipart(url).param("doNumber", " "))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("DO number is required"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"company-trucks", "company-small-trucks"})
    void downloadsAsAnAttachmentWithoutBrowserExecutionOrCaching(String module) throws Exception {
        var type = module.equals("company-trucks") ? ReportType.BIG : ReportType.SMALL;
        when(service.attachment(type, 7L)).thenReturn(new CompanyTruckDeliveryOrderService.Attachment("proof.html", "file".getBytes()));
        mvc.perform(get("/" + module + "/user-record/report/7/delivery-order/attachment"))
                .andExpect(status().isOk()).andExpect(content().contentType("application/octet-stream"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andExpect(content().bytes("file".getBytes()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"company-trucks", "company-small-trucks"})
    void servesOnlyImagesInlineForTheCorrectReportType(String module) throws Exception {
        var type = module.equals("company-trucks") ? ReportType.BIG : ReportType.SMALL;
        String url = "/" + module + "/user-record/report/7/delivery-order/image";
        byte[] image = png("proof");
        when(service.attachment(type, 7L)).thenReturn(new CompanyTruckDeliveryOrderService.Attachment("proof.PNG", image));
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline;")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(image));
        for (String name : List.of("old.html", "old.pdf", "old.svg", "fake.png")) {
            when(service.attachment(type, 7L)).thenReturn(new CompanyTruckDeliveryOrderService.Attachment(name, "not an image".getBytes()));
            mvc.perform(get(url)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void rejectsUsersWithoutReportPermission() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CustomUserDetails(user), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        var controller = context.getBean(CompanyTruckDeliveryOrderController.class);
        var request = new MockHttpServletRequest(); request.setRequestURI("/company-trucks/user-record/report/7/delivery-order");
        assertThrows(AccessDeniedException.class, () -> controller.save(7L, "DO-1", null, new CustomUserDetails(user), request));
        assertThrows(AccessDeniedException.class, () -> controller.attachment(7L, request));
        assertThrows(AccessDeniedException.class, () -> controller.image(7L, request));
        verifyNoInteractions(service);
    }
}
