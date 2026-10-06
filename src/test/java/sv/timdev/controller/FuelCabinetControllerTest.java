package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.dto.*;
import sv.timdev.entity.*;
import sv.timdev.service.*;

class FuelCabinetControllerTest {
    FuelCabinetService cabinets;FuelShiftSetupService setup;FuelShiftService shifts;FuelShiftPhotoService photos;MockMvc mvc;User admin;
    @BeforeEach void init() {
        cabinets=mock(FuelCabinetService.class);setup=mock(FuelShiftSetupService.class);shifts=mock(FuelShiftService.class);photos=mock(FuelShiftPhotoService.class);admin=new User();admin.setId(7L);
        var principal=new CustomUserDetails(admin);SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,"",List.of()));
        var messages=new sv.timdev.config.WebConfig().messageSource();
        mvc=MockMvcBuilders.standaloneSetup(new AdminFuelCabinetController(cabinets,messages),new AdminFuelShiftController(setup,shifts,mock(FuelShiftExportService.class),messages,cabinets),new FuelCabinetImageController(cabinets,shifts,photos))
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    }
    @AfterEach void cleanup(){SecurityContextHolder.clearContext();}
    @Test void createAcceptsNameAndImageAndKeepsNameOnValidationFailure() throws Exception {
        var file=new MockMultipartFile("image","cabinet.png","image/png",new byte[]{1,2});
        mvc.perform(multipart("/admin/fuel-shifts/cabinets").file(file).param("name","North yard"))
            .andExpect(redirectedUrl("/admin/fuel-shifts/cabinets")).andExpect(flash().attributeExists("success"));
        verify(cabinets).save(isNull(),eq("North yard"),any(),eq(false),same(admin));
        when(cabinets.save(any(),any(),any(),anyBoolean(),any())).thenThrow(new IllegalArgumentException("Invalid image"));
        mvc.perform(multipart("/admin/fuel-shifts/cabinets").file(file).param("name","North yard"))
            .andExpect(flash().attribute("draftName","North yard")).andExpect(flash().attribute("error","Invalid image"));
    }
    @Test void bulkPostBindsDifferentCabinetsAndUncheckedPhotoPermissionsPerUser() throws Exception {
        mvc.perform(post("/admin/fuel-shifts/setup").param("rows[0].userId","7").param("rows[0].cabinetNos","1","3").param("rows[0].allowPhotos","true").param("rows[1].userId","8"))
            .andExpect(redirectedUrl("/admin/fuel-shifts/setup")).andExpect(flash().attributeExists("success"));
        verify(setup).updateAll(argThat(f -> f.getRows().size()==2 && f.getRows().get(0).getCabinetNos().equals(List.of(1,3)) && f.getRows().get(0).isAllowPhotos() && f.getRows().get(1).getCabinetNos().isEmpty() && !f.getRows().get(1).isAllowPhotos()),same(admin));
    }
    @Test void adminReportDeleteUsesPostAndReturnsFeedback() throws Exception {
        mvc.perform(get("/admin/fuel-shifts/19/delete")).andExpect(status().isMethodNotAllowed());
        mvc.perform(post("/admin/fuel-shifts/19/delete")).andExpect(redirectedUrl("/admin/fuel-shifts/reports")).andExpect(flash().attributeExists("success"));
        verify(shifts).delete(19L,admin);
        doThrow(new IllegalArgumentException("Already deleted")).when(shifts).delete(19L,admin);
        mvc.perform(post("/admin/fuel-shifts/19/delete")).andExpect(flash().attribute("error","Already deleted"));
    }
    @Test void unassignedUserCannotReadCabinetImage() throws Exception {
        when(shifts.assignedCabinets(admin)).thenReturn(List.of(1));
        mvc.perform(get("/fuel-shifts/cabinets/3/image")).andExpect(status().isForbidden());verifyNoInteractions(photos);
        var cabinet=new FuelCabinet();cabinet.setId(1);cabinet.setImageKey("key");cabinet.setImageName("photo.png");when(cabinets.find(1)).thenReturn(cabinet);when(photos.read("key")).thenReturn(new byte[]{1});
        mvc.perform(get("/fuel-shifts/cabinets/1/image")).andExpect(status().isOk()).andExpect(content().contentType("image/png")).andExpect(header().string("Cache-Control","no-store"));
    }
}
