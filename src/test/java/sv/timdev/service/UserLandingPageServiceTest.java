package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.*;
import sv.timdev.enums.RoleType;

class UserLandingPageServiceTest {
    ApplicationSettingService settings;
    FuelShiftService shifts;
    UserLandingPageService landing;
    ApplicationSetting setting;
    @BeforeEach void setup() {
        settings=mock(ApplicationSettingService.class);shifts=mock(FuelShiftService.class);
        landing=new UserLandingPageService(settings,shifts);
        when(shifts.assignedCabinets(any())).thenReturn(List.of(1,2));
        setting=new ApplicationSetting();lenient().when(settings.getSetting()).thenReturn(setting);
    }
    Authentication account(RoleType role,String... permissions) {
        User user=new User();user.setId(7L);user.setUsername("sayren");user.setRole(role);
        Set<Permission> granted=new HashSet<>();
        for(String name:permissions){var permission=new Permission();permission.setName(name);granted.add(permission);}
        user.setPermissions(granted);
        var principal=new CustomUserDetails(user);
        return new UsernamePasswordAuthenticationToken(principal,"",principal.getAuthorities());
    }
    @Test void sayrenPermissionsLandAtShiftGateWhenRequired() {
        setting.setRequireFuelShift(true);
        assertEquals("/fuel-shifts?required=true&returnTo=/company-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"COMPANY_TRUCK_VIEW","FUEL_REQUEST_VIEW","SUB_TRUCK_Fill")));
    }
    @Test void companyPermissionLandsAtUserRecordsWhenShiftRequirementIsOff() {
        assertEquals("/company-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"COMPANY_TRUCK_VIEW")));
    }
    @Test void ownedActiveShiftAllowsUserRecordsAndAnotherOperatorsShiftDoesNot() {
        setting.setRequireFuelShift(true);
        var auth=account(RoleType.USER,"COMPANY_TRUCK_VIEW");var shift=new FuelShift();
        when(shifts.activeForUser(any())).thenReturn(Optional.of(shift));
        var user=((CustomUserDetails)auth.getPrincipal()).getUser();
        when(shifts.canOperate(shift,user)).thenReturn(true);
        assertEquals("/company-trucks/user-record",landing.forAuthentication(auth));
        when(shifts.activeForUser(user)).thenReturn(Optional.empty());
        assertTrue(landing.forAuthentication(auth).startsWith("/fuel-shifts?required=true"));
    }
    @Test void landingUsesPermissionsRatherThanRoles() {
        assertEquals("/auth/no-access",landing.forAuthentication(account(RoleType.ADMIN)));
        assertEquals("/dashboard/maintenance",landing.forAuthentication(account(RoleType.USER,"DASHBOARD_VIEW")));
        assertEquals("/auth/no-access",landing.forAuthentication(account(RoleType.MANAGER)));
        assertEquals("/fuel-loans",landing.forAuthentication(account(RoleType.USER,"FUEL_LOAN_MANAGE")));
    }
    @Test void otherUsersLandAtTheirOwnPermittedModule() {
        assertEquals("/destinations/u",landing.forAuthentication(account(RoleType.USER,"DESTINATION_VIEW")));
        assertEquals("/sub-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"SUB_TRUCK_Fill")));
        assertEquals("/fuel-requests/user-record",landing.forAuthentication(account(RoleType.USER,"FUEL_REQUEST_VIEW")));
        assertEquals("/fuel-requests",landing.forAuthentication(account(RoleType.USER,"FUEL_REQUEST_USER_RECORD")));
    }
    @Test void maintenanceChangePermissionAloneLandsAtOpeningWorkflow() {
        assertEquals("/truck-maintenance/change-status",landing.forAuthentication(account(RoleType.USER,"TRUCK_MAINTENANCE_CHANGE_STATUS")));
        assertEquals("/truck-maintenance",landing.forAuthentication(account(RoleType.USER,"TRUCK_MAINTENANCE_ACCESS")));
        assertEquals("/truck-maintenance/open-requests",landing.forAuthentication(account(RoleType.USER,"TRUCK_MAINTENANCE_OPENED_ACCESS")));
        assertEquals("/truck-maintenance/change-status",landing.forAuthentication(account(RoleType.USER,"TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_CHANGE_STATUS")));
    }
    @Test void anonymousAndPermissionlessUsersNeverLandAtAdminDashboard() {
        assertEquals("/auth/login",landing.forAuthentication(null));
        assertEquals("/auth/login",landing.forAuthentication(new AnonymousAuthenticationToken("key","anonymous",List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS")))));
        assertEquals("/auth/no-access",landing.forAuthentication(account(RoleType.USER)));
    }
    @Test void cabinetSetupRequiredSendsUnassignedUsersToSetupNoticeEvenWithoutShiftRequirement() {
        setting.setRequireFuelCabinetSetup(true);when(shifts.assignedCabinets(any())).thenReturn(List.of());
        assertEquals("/fuel-shifts?setupRequired=true&returnTo=/company-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"COMPANY_TRUCK_VIEW")));
        when(shifts.assignedCabinets(any())).thenReturn(List.of(1));
        assertEquals("/company-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"COMPANY_TRUCK_VIEW")));
    }
    @Test void zeroCabinetsExemptUserFromShiftGate() {
        setting.setRequireFuelShift(true);when(shifts.assignedCabinets(any())).thenReturn(List.of());
        assertEquals("/company-trucks/user-record",landing.forAuthentication(account(RoleType.USER,"COMPANY_TRUCK_VIEW")));
    }

}
