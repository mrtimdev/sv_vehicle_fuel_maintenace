package sv.timdev.service;

import java.util.*;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/** One permission catalog for sidebar links, landing pages and direct URL authorization. */
@Service("menuAccess")
public class MenuAccessService {
    public record Item(String group,String label,String url,String icon,List<String> permissions) {
        public String messageKey() { return switch(url) {
            case "/destinations", "/destinations/u" -> "destinations";
            case "/company-trucks", "/temporary/company-trucks" -> "company_trucks";
            case "/company-small-trucks", "/temporary/company-small-trucks" -> "company_small_trucks";
            case "/sub-trucks" -> "sub_trucks";
            case "/fuel-requests" -> "fuel_requests";
            case "/destination-settings" -> "destination-settings";
            case "/averages" -> "averages";
            case "/telegram-settings" -> "telegram_bot_settings";
            case "/admin/users" -> "users";
            default -> null;
        }; }
    }
    private static Item item(String group,String label,String url,String icon,String... permissions) { return new Item(group,label,url,icon,List.of(permissions)); }
    private static final List<Item> ITEMS=List.of(
        item("Dashboard","Dashboard charts","/dashboard/maintenance","fa-chart-pie","DASHBOARD_VIEW"),
        item("Transactions","Destinations","/destinations","fa-exchange-alt","DESTINATION_CREATE","DESTINATION_UPDATE","DESTINATION_DELETE"),
        item("Transactions","Company Big Trucks","/company-trucks","fa-truck","COMPANY_TRUCK_CREATE","COMPANY_TRUCK_UPDATE","COMPANY_TRUCK_DELETE"),
        item("Transactions","Company Small Trucks","/company-small-trucks","fa-truck-pickup","COMPANY_TRUCK_CREATE","COMPANY_TRUCK_UPDATE","COMPANY_TRUCK_DELETE"),
        item("Transactions","Truck deduction status","/company-trucks/deduction/status","fa-clipboard-check","COMPANY_TRUCK_STATUS_VIEW"),
        item("Transactions","Fuel loans","/fuel-loans","fa-gas-pump","FUEL_LOAN_MANAGE"),
        item("Transactions","Sub trucks","/sub-trucks","fa-sitemap","SUB_TRUCK_CREATE","SUB_TRUCK_UPDATE","SUB_TRUCK_DELETE"),
        item("Transactions","Fuel requests","/fuel-requests","fa-random","FUEL_REQUEST_USER_RECORD","FUEL_REQUEST_CREATE","FUEL_REQUEST_UPDATE","FUEL_REQUEST_DELETE"),
        item("Transactions","Duplicate Data","/duplicate-data","fa-copy","DUPLICATE_DATA_ACCESS"),
        item("Transactions","Truck revisions","/truck-revisions","fa-code-branch","TRUCK_REVISION_ACCESS"),
        item("Maintenance","DriverApp Blocking Status","/driver-app-blocking","fa-user-lock","DRIVER_APP_BLOCKING_MANAGE"),
        item("Maintenance","Truck Maintenance Status","/truck-maintenance","fa-oil-can","TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_MANAGE"),
        item("Maintenance","Change Maintenance Status","/truck-maintenance/change-status","fa-unlock","TRUCK_MAINTENANCE_CHANGE_STATUS","TRUCK_MAINTENANCE_MANAGE"),
        item("Maintenance","Opened Maintenance Requests","/truck-maintenance/open-requests","fa-history","TRUCK_MAINTENANCE_OPENED_ACCESS","TRUCK_MAINTENANCE_MANAGE"),
        item("Data entry","Destinations","/destinations/u","fa-map-marker-alt","DESTINATION_VIEW"),
        item("Data entry","Big truck fuel deduction","/company-trucks/user-record","fa-gas-pump","COMPANY_TRUCK_VIEW"),
        item("Data entry","Small truck fuel deduction","/company-small-trucks/user-record","fa-gas-pump","COMPANY_TRUCK_VIEW"),
        item("Data entry","Truck arrival workflow","/truck-arrivals","fa-route","COMPANY_TRUCK_VIEW"),
        item("Data entry","Sub truck fuel entry","/sub-trucks/user-record","fa-fill-drip","SUB_TRUCK_Fill"),
        item("Data entry","Fuel request entry","/fuel-requests/user-record","fa-gas-pump","FUEL_REQUEST_VIEW"),
        item("Temporary","Company Big Trucks","/temporary/company-trucks","fa-truck","TEMPORARY_COMPANY_TRUCK_ACCESS"),
        item("Temporary","Company Small Trucks","/temporary/company-small-trucks","fa-truck-pickup","TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS"),
        item("Fuel shift control","Fuel Shift Reports","/fuel-shifts/history","fa-history","COMPANY_TRUCK_VIEW"),
        item("Fuel shift control","Fuel shift setup","/admin/fuel-shifts/setup","fa-user-clock","FUEL_SHIFT_MANAGE"),
        item("Fuel shift control","Fuel shift reports","/admin/fuel-shifts/reports","fa-clipboard-list","FUEL_SHIFT_MANAGE"),
        item("Fuel shift control","Fuel cabinets","/admin/fuel-shifts/cabinets","fa-gas-pump","FUEL_SHIFT_MANAGE"),
        item("Reports","Full Destinations Report","/destinations/u/report","fa-table","DESTINATION_REPORTS"),
        item("Reports","Destinations report","/destinations/user-report","fa-exchange-alt","DESTINATION_VIEW"),
        item("Reports","Big truck fuel report","/company-trucks/user-record/report","fa-truck","COMPANY_TRUCK_VIEW"),
        item("Reports","Small truck fuel report","/company-small-trucks/user-record/report","fa-truck-pickup","COMPANY_TRUCK_VIEW"),
        item("Reports","Sub truck fuel report","/sub-trucks/user-record/report","fa-sitemap","SUB_TRUCK_Fill"),
        item("Reports","Fuel request report","/fuel-requests/user-record/report","fa-random","FUEL_REQUEST_VIEW"),
        item("Reports","Fuel request KM report","/fuel-requests/user/fill-km/report","fa-road","FUEL_REQUEST_USER_RECORD"),
        item("Reports","Big/Small Trucks Reports","/company-trucks/main/reports","fa-table","BIG_AND_SMALL_TRUCK_REPORTS"),
        item("Reports","Sub Trucks Reports","/sub-trucks/reports","fa-sitemap","SUB_TRUCK_REPORTS"),
        item("Reports","Fuel Requests Reports","/fuel-requests/reports","fa-random","FUEL_REQUEST_REPORTS"),
        item("Settings","Application settings","/settings","fa-cog","SETTING_VIEW","SETTING_UPDATE"),
        item("Settings","Trucks","/admin/trucks","fa-truck","TRUCK_MANAGE"),
        item("Settings","Destination settings","/destination-settings","fa-map-signs","DESTINATION_SETTINGS"),
        item("Settings","Averages","/averages","fa-chart-line","AVERAGE_MANAGE"),
        item("Settings","Session management","/admin/sessions","fa-user-clock","SESSION_MANAGE"),
        item("Settings","Telegram bot settings","/telegram-settings","fa-paper-plane","TELEGRAM_MANAGE"),
        item("Users","Users","/admin/users","fa-users","USER_VIEW"),
        item("Users","Permissions","/admin/permissions","fa-shield-alt","PERMISSION_MANAGE")
    );
    public boolean has(Authentication auth,String... permissions) {
        if(auth==null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return false;
        return auth.getAuthorities().stream().anyMatch(a -> Arrays.asList(permissions).contains(a.getAuthority()));
    }
    public Map<String,List<Item>> groups(Authentication auth) { return groups(auth,true); }
    public Map<String,List<Item>> groups(Authentication auth,boolean fuelShiftReady) {
        Map<String,List<Item>> groups=new LinkedHashMap<>();
        ITEMS.stream().filter(item -> !Set.of("/truck-maintenance/change-status","/truck-maintenance/open-requests","/company-trucks/deduction/status").contains(item.url()))
            .filter(item -> !item.url().equals("/fuel-shifts/history") || fuelShiftReady).filter(item -> has(auth,item.permissions().toArray(String[]::new))).forEach(item -> groups.computeIfAbsent(item.group(),key->new ArrayList<>()).add(item));return groups;
    }
    public String activeUrl(Authentication auth,String path) {
        return ITEMS.stream().filter(item -> prefix(path,item.url()) && has(auth,item.permissions().toArray(String[]::new)))
            .max(Comparator.comparingInt(item -> item.url().length())).map(Item::url).orElse("");
    }
    private boolean prefix(String path,String prefix) { return path.equals(prefix) || path.startsWith(prefix+"/"); }
    public boolean allowed(Authentication auth,String path) {
        if(auth==null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) return false;
        if(prefix(path,"/account") || path.equals("/admin/users/profile") || path.equals("/auth/no-access")) return true;
        if(path.equals("/dashboard")) return has(auth,"DASHBOARD_VIEW");
        if(prefix(path,"/admin/dashboard")) return has(auth,"DASHBOARD_VIEW");
        if(prefix(path,"/admin/truck-models") || prefix(path,"/truck-groups") || prefix(path,"/truck-distances")) return has(auth,"TRUCK_MANAGE");
        if(prefix(path,"/admin/fuel-shifts")) return has(auth,"FUEL_SHIFT_MANAGE");
        if(prefix(path,"/fuel-shifts")) return has(auth,"COMPANY_TRUCK_VIEW","FUEL_SHIFT_MANAGE");
        if(prefix(path,"/destinations/u/report")) return has(auth,"DESTINATION_REPORTS");
        if(prefix(path,"/company-trucks/deduction/status")) return has(auth,"COMPANY_TRUCK_STATUS_VIEW");
        if(path.matches("/company(-small)?-trucks/(status/update|ajax/status|ajax/pending|ajax/clear/[^/]+|[^/]+/clear)")) return has(auth,"COMPANY_TRUCK_VIEW","COMPANY_TRUCK_STATUS_UPDATE");
        if(path.matches("/company(-small)?-trucks/[^/]+/details")) return has(auth,"COMPANY_TRUCK_VIEW","COMPANY_TRUCK_CREATE","COMPANY_TRUCK_UPDATE","COMPANY_TRUCK_DELETE");
        if(prefix(path,"/truck-maintenance/ajax") || prefix(path,"/truck-maintenance/export") || path.matches("/truck-maintenance/[^/]+/(status|status/ajax|status-modal|opening-details)")) return has(auth,"TRUCK_MAINTENANCE_MANAGE","TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_CHANGE_STATUS","TRUCK_MAINTENANCE_OPENED_ACCESS");
        // Fuel quantity updates are submitted from the data-entry user-record pages.
        if(path.equals("/fuel-requests/update-fuel-quantity")) return has(auth,"FUEL_REQUEST_VIEW","FUEL_REQUEST_USER_RECORD","FUEL_REQUEST_CREATE","FUEL_REQUEST_UPDATE","FUEL_REQUEST_DELETE");
        if(path.equals("/sub-trucks/update-fuel-quantity")) return has(auth,"SUB_TRUCK_Fill","SUB_TRUCK_CREATE","SUB_TRUCK_UPDATE","SUB_TRUCK_DELETE");
        if(prefix(path,"/truck-maintenance/garage"))return has(auth,"TRUCK_MAINTENANCE_CHANGE_STATUS","TRUCK_MAINTENANCE_MANAGE");
        var item=ITEMS.stream().filter(candidate -> prefix(path,candidate.url())).max(Comparator.comparingInt(candidate -> candidate.url().length()));
        if(item.isPresent()) return has(auth,item.get().permissions().toArray(String[]::new));
        // Authentication remains required for auxiliary endpoints; their action guards still apply.
        return !path.startsWith("/admin/");
    }
}
