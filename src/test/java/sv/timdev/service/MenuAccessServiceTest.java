package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
class MenuAccessServiceTest {
    final MenuAccessService menus=new MenuAccessService();
    org.springframework.security.core.Authentication auth(String... grants) { return new UsernamePasswordAuthenticationToken("account","",Arrays.stream(grants).map(SimpleGrantedAuthority::new).toList()); }
    @Test void roleAloneNeverGrantsAnyMenuOrDirectModuleAccess() {
        for(String role:List.of("ROLE_ADMIN","ROLE_MANAGER","ROLE_USER")) {
            var account=auth(role);assertTrue(menus.groups(account).isEmpty());
            for(String path:List.of("/admin/users","/admin/permissions","/company-trucks","/settings","/temporary/company-trucks","/truck-maintenance","/fuel-loans")) assertFalse(menus.allowed(account,path),role+path);
            assertTrue(menus.allowed(account,"/account"));assertTrue(menus.allowed(account,"/account/avatar"));
        }
    }
    @Test void samePermissionGrantsSameMenuAndDirectAccessForEveryRole() {
        for(String role:List.of("ROLE_ADMIN","ROLE_MANAGER","ROLE_USER")) {
            var account=auth(role,"TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS","USER_VIEW");
            var urls=menus.groups(account).values().stream().flatMap(Collection::stream).map(MenuAccessService.Item::url).toList();
            assertEquals(List.of("/temporary/company-small-trucks","/admin/users"),urls);
            urls.forEach(path -> assertTrue(menus.allowed(account,path)));assertFalse(menus.allowed(account,"/admin/permissions"));assertFalse(menus.allowed(account,"/temporary/company-trucks"));
        }
    }
    @Test void removedMaintenanceLinksAreHiddenWithoutRemovingRoutePermissions() {
        var account=auth("TRUCK_MAINTENANCE_MANAGE","TRUCK_MAINTENANCE_CHANGE_STATUS","TRUCK_MAINTENANCE_OPENED_ACCESS");
        var urls=menus.groups(account).values().stream().flatMap(Collection::stream).map(MenuAccessService.Item::url).toList();
        assertFalse(urls.contains("/truck-maintenance/change-status"));assertFalse(urls.contains("/truck-maintenance/open-requests"));
        assertTrue(urls.contains("/truck-maintenance"));assertTrue(menus.allowed(account,"/truck-maintenance/change-status"));assertTrue(menus.allowed(account,"/truck-maintenance/open-requests"));
    }
    @Test void specificPathsDoNotInheritUnrelatedParentPermissions() {
        assertFalse(menus.allowed(auth("COMPANY_TRUCK_CREATE"),"/company-trucks/user-record"));
        assertTrue(menus.allowed(auth("COMPANY_TRUCK_VIEW"),"/company-trucks/user-record/report"));
        assertFalse(menus.allowed(auth("USER_VIEW"),"/admin/users-other"));
        assertFalse(menus.allowed(auth("DESTINATION_VIEW"),"/destinations/u/report"));
        assertTrue(menus.allowed(auth("DESTINATION_REPORTS"),"/destinations/u/report"));
        assertTrue(menus.allowed(auth("TRUCK_MAINTENANCE_CHANGE_STATUS"),"/truck-maintenance/ajax"));
        assertFalse(menus.allowed(auth("TRUCK_MAINTENANCE_CHANGE_STATUS"),"/truck-maintenance/new"));
    }
    @Test void dataEntryUsersCanUpdateFuelQuantityFromUserRecordPages() {
        var entry=auth("COMPANY_TRUCK_VIEW","FUEL_REQUEST_VIEW","SUB_TRUCK_Fill");
        assertTrue(menus.allowed(entry,"/fuel-requests/user-record"));assertTrue(menus.allowed(entry,"/fuel-requests/update-fuel-quantity"));
        assertTrue(menus.allowed(entry,"/sub-trucks/user-record"));assertTrue(menus.allowed(entry,"/sub-trucks/update-fuel-quantity"));
        assertFalse(menus.allowed(entry,"/fuel-requests"));assertFalse(menus.allowed(entry,"/fuel-requests/delete/1"));assertFalse(menus.allowed(entry,"/sub-trucks/delete/1"));
        assertFalse(menus.allowed(auth("COMPANY_TRUCK_VIEW"),"/fuel-requests/update-fuel-quantity"));
    }
}
