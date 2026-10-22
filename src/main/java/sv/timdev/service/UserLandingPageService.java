package sv.timdev.service;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import sv.timdev.dto.CustomUserDetails;

/** Keeps login, the site root, and an already-authenticated login visit consistent. */
@Service
@RequiredArgsConstructor
public class UserLandingPageService {
    private final ApplicationSettingService settings;
    private final FuelShiftService shifts;

    private boolean has(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream().anyMatch(grant -> grant.getAuthority().equals(authority));
    }

    public String forAuthentication(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication instanceof AnonymousAuthenticationToken)
            return "/auth/login";
        if (has(authentication, "DASHBOARD_VIEW")) return "/dashboard/maintenance";
        if (has(authentication, "COMPANY_TRUCK_VIEW")) {
            var setting = settings.getSetting();
            if (setting.isRequireFuelCabinetSetup() && authentication.getPrincipal() instanceof CustomUserDetails principal
                    && shifts.assignedCabinets(principal.getUser()).isEmpty())
                return "/fuel-shifts?setupRequired=true&returnTo=/company-trucks/user-record";
            if (setting.isRequireFuelShift()) {
                if (authentication.getPrincipal() instanceof CustomUserDetails principal
                        && shifts.assignedCabinets(principal.getUser()).isEmpty()) return "/company-trucks/user-record";
                var active = authentication.getPrincipal() instanceof CustomUserDetails principal
                        ? shifts.activeForUser(principal.getUser()) : java.util.Optional.<sv.timdev.entity.FuelShift>empty();
                if (!(authentication.getPrincipal() instanceof CustomUserDetails principal)
                        || active.isEmpty() || !shifts.canOperate(active.get(), principal.getUser())) {
                    return "/fuel-shifts?required=true&returnTo=/company-trucks/user-record";
                }
            }
            return "/company-trucks/user-record";
        }
        Map<String, String> destinations = new LinkedHashMap<>();
        destinations.put("DESTINATION_VIEW", "/destinations/u");
        destinations.put("SUB_TRUCK_Fill", "/sub-trucks/user-record");
        destinations.put("FUEL_REQUEST_VIEW", "/fuel-requests/user-record");
        destinations.put("FUEL_REQUEST_USER_RECORD", "/fuel-requests");
        destinations.put("SUB_TRUCK_CREATE", "/sub-trucks");
        destinations.put("BIG_AND_SMALL_TRUCK_REPORTS", "/company-trucks/main/reports");
        destinations.put("TRUCK_MAINTENANCE_CHANGE_STATUS", "/truck-maintenance/change-status");
        destinations.put("TRUCK_MAINTENANCE_OPENED_ACCESS", "/truck-maintenance/open-requests");
        destinations.put("TRUCK_MAINTENANCE_MANAGE", "/truck-maintenance");
        destinations.put("TRUCK_MAINTENANCE_ACCESS", "/truck-maintenance");
        destinations.put("TRUCK_REVISION_ACCESS", "/truck-revisions");
        destinations.put("TEMPORARY_COMPANY_TRUCK_ACCESS", "/temporary/company-trucks");
        destinations.put("TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS", "/temporary/company-small-trucks");
        destinations.put("DESTINATION_SETTINGS", "/destination-settings");
        for (var destination : destinations.entrySet()) {
            if (has(authentication, destination.getKey())) return destination.getValue();
        }
        var groups=new MenuAccessService().groups(authentication);
        return groups.values().stream().flatMap(java.util.Collection::stream).findFirst().map(MenuAccessService.Item::url).orElse("/auth/no-access");
    }
}
