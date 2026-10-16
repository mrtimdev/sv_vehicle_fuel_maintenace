package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import sv.timdev.config.FuelShiftAccessConfig;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.*;
import sv.timdev.service.*;

class FuelShiftAccessTest {
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }
    @Test void settingGatesBothPagesAndAllowsCurrentOperatorOnly() throws Exception {
        var shifts=mock(FuelShiftService.class); var settings=mock(ApplicationSettingService.class);
        var registry=mock(InterceptorRegistry.class); var registration=mock(InterceptorRegistration.class);
        var capture=org.mockito.ArgumentCaptor.forClass(HandlerInterceptor.class);
        when(registry.addInterceptor(capture.capture())).thenReturn(registration);
        new FuelShiftAccessConfig(shifts,settings).addInterceptors(registry);
        verify(registration).addPathPatterns("/company-trucks/user-record","/company-small-trucks/user-record");
        var interceptor=capture.getValue();
        var setting=new ApplicationSetting(); when(settings.getSetting()).thenReturn(setting);
        var user=new User(); user.setId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CustomUserDetails(user),"",List.of()));
        for (String route : List.of("/company-trucks/user-record","/company-small-trucks/user-record")) {
            var request=new MockHttpServletRequest(); request.setRequestURI(route);
            assertTrue(interceptor.preHandle(request,new MockHttpServletResponse(),new Object()));
            setting.setRequireFuelShift(true);when(shifts.assignedCabinets(user)).thenReturn(List.of(1,2));
            var response=new MockHttpServletResponse();
            assertFalse(interceptor.preHandle(request,response,new Object()));
            assertTrue(response.getRedirectedUrl().startsWith("/fuel-shifts?required=true"));
            var shift=new FuelShift();
            when(shifts.canOperate(shift,user)).thenReturn(false);
            assertFalse(interceptor.preHandle(request,new MockHttpServletResponse(),new Object()));
            when(shifts.activeForUser(user)).thenReturn(Optional.of(shift));
            when(shifts.canOperate(shift,user)).thenReturn(true);
            assertTrue(interceptor.preHandle(request,new MockHttpServletResponse(),new Object()));
            reset(shifts); setting.setRequireFuelShift(false);
        }
    }
    @Test void cabinetSetupAndOpenShiftSettingsAreIndependentOnBothPages() throws Exception {
        var shifts=mock(FuelShiftService.class);var settings=mock(ApplicationSettingService.class);
        var registry=mock(InterceptorRegistry.class);var registration=mock(InterceptorRegistration.class);
        var capture=org.mockito.ArgumentCaptor.forClass(HandlerInterceptor.class);
        when(registry.addInterceptor(capture.capture())).thenReturn(registration);
        new FuelShiftAccessConfig(shifts,settings).addInterceptors(registry);
        var user=new User();user.setId(7L);var shift=new FuelShift();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new CustomUserDetails(user),"",List.of()));
        var setting=new ApplicationSetting();when(settings.getSetting()).thenReturn(setting);
        when(shifts.canOperate(shift,user)).thenReturn(true);
        for(String path:List.of("/company-trucks/user-record","/company-small-trucks/user-record"))
            for(boolean setupRequired:List.of(false,true)) for(boolean shiftRequired:List.of(false,true))
                for(boolean assigned:List.of(false,true)) for(boolean active:List.of(false,true)) {
                    user.setRole(sv.timdev.enums.RoleType.USER);
                    setting.setRequireFuelCabinetSetup(setupRequired);setting.setRequireFuelShift(shiftRequired);
                    when(shifts.assignedCabinets(user)).thenReturn(assigned?List.of(1):List.of());
                    when(shifts.activeForUser(user)).thenReturn(active?Optional.of(shift):Optional.empty());
                    var request=new MockHttpServletRequest();request.setContextPath("/app");request.setRequestURI("/app"+path);
                    var response=new MockHttpServletResponse();
                    boolean allowed=(!setupRequired||assigned)&&(!shiftRequired||!assigned||active);
                    assertEquals(allowed,capture.getValue().preHandle(request,response,new Object()));
                    if(!allowed) assertTrue(response.getRedirectedUrl().startsWith("/app/fuel-shifts?"+(setupRequired&&!assigned?"setupRequired":"required")+"=true&returnTo="));
                    user.setRole(sv.timdev.enums.RoleType.ADMIN);
                    assertEquals(!assigned || !shiftRequired || active,
                            capture.getValue().preHandle(request, new MockHttpServletResponse(), new Object()));
                }
    }
    @Test void directSmallTruckDeductionCannotBypassShiftGate() {
        var shifts=mock(FuelShiftService.class); var service=mock(CompanySmallTruckService.class);
        var controller=new CompanySmallTruckController(shifts,mock(FuelLoanService.class),service,null,null,null,null,null,org.mockito.Mockito.mock(sv.timdev.service.TruckMaintenanceOperationGate.class));
        var record=new CompanySmallTruck();var truck=new sv.timdev.entity.Truck();truck.setId(1L);record.setTruck(truck); record.setDate(java.time.LocalDate.now()); record.setId(1L);
        var user=new User(); var principal=new CustomUserDetails(user);
        when(service.findById(1L)).thenReturn(Optional.of(record));
        when(shifts.operationShift(user)).thenThrow(new IllegalArgumentException("Open your Fuel Shift"));
        var redirect=new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        assertTrue(controller.changeOilStatus(1L,"DEDUCTED","/company-small-trucks/user-record",null,null,null,null,redirect,principal).startsWith("redirect:/fuel-shifts"));
        assertEquals(sv.timdev.dto.Status.PENDING,record.getStatus());
        verify(service,never()).saveTruck(any());
    }
}
