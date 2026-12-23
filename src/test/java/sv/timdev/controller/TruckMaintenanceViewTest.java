package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.expression.DefaultWebSecurityExpressionHandler;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.thymeleaf.TemplateSpec;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.spring6.naming.SpringContextVariableNames;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.entity.Permission;
import sv.timdev.entity.User;
import sv.timdev.enums.MenuPermission;
import sv.timdev.enums.RoleType;

class TruckMaintenanceViewTest {
    @org.junit.jupiter.api.Test void arrivalWorkflowIncludesSharedRemoteDialog() {
        String html = render("truck-arrivals","content",new HashMap<>());
        assertTrue(html.contains("id=\"truck-record-details-dialog\""));
        assertTrue(html.contains("id=\"truck-details-body\""));
        assertTrue(html.contains("/js/truck-record-details.js"));
        assertTrue(html.contains("/js/truck-arrivals.js"));
        assertEquals(2,html.split("flatpickr-input",-1).length-1);
        for (String label : List.of("Today","Yesterday","Last 7 Days","This Month","Clear Filters"))
            assertTrue(html.contains(label));
    }
 @org.junit.jupiter.api.Test void settingsUsesOneSubmitForAllToggles(){
  for(var locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))){var model=new HashMap<String,Object>();model.put("applicationSetting",new sv.timdev.entity.ApplicationSetting());model.put("duplicateFieldOptions",sv.timdev.enums.TruckMaintenanceDuplicateField.values());model.put("testLocale",locale);String html=render("settings/index","content",model);assertEquals(9,html.split("name=\"duplicateFields\"",-1).length-1);assertEquals(1,html.split("<form ",-1).length-1);assertEquals(1,html.split("type=\"submit\"",-1).length-1);assertTrue(html.contains("action=\"/settings\""));for(String field:List.of("fuelDistanceSync","fuelTripSync","arrivalAutoReply","showFatsAndOilMaintenance","allowTruckMaintenanceStatus","requireFuelCabinetSetup","requireFuelShift"))assertTrue(html.contains("name=\""+field+"\""));}
 }
 @org.junit.jupiter.api.Test void desktopTableAndMobileCardsRenderForUserAndAdmin() throws Exception {
  var r=new sv.timdev.entity.TruckMaintenance();r.setId(1L);var truck=new sv.timdev.entity.Truck();truck.setId(10L);truck.setLicensePlate("3F-1488");r.setTruck(truck);r.setRequestDate(java.time.LocalDate.of(2026,8,28));r.setIntervalKm(new java.math.BigDecimal("4000"));r.setCurrentKm(new java.math.BigDecimal("44695"));r.setLastChangeKm(new java.math.BigDecimal("31652"));r.setNextRange(new java.math.BigDecimal("35652"));r.setDepartment("រថយន្តផ្នែកការរ៉ាស់ព្រៃស");
  for(boolean admin:List.of(false,true)) {
   var model=new HashMap<String,Object>();model.put("records",new org.springframework.data.domain.PageImpl<>(List.of(r)));model.put("admin",admin);model.put("openingPage",false);model.put("canChangeStatus",false);model.put("q","");model.put("status",null);
   String html=render("truck-maintenance/index","content",model);assertTrue(html.contains("3F-1488"));assertTrue(html.contains("class=\"maintenance-table"));assertTrue(html.contains("js-select-all"));assertFalse(html.contains("selection-toolbar"));assertTrue(html.contains("data-export-selected"));assertEquals(admin,html.contains("data-delete-selected"));assertTrue(html.indexOf("data-export-selected") < html.indexOf("</header>"));assertTrue(html.contains("class=\"card-summary\""));assertEquals(admin,html.contains("class=\"card-details-toggle\" aria-expanded=\"false\""));assertEquals(admin,html.contains("class=\"card-details-content\""));assertTrue(html.contains("<details class=\"filter-panel\" open"));assertTrue(html.contains("mobile-records record-grid"));assertFalse(html.contains("No records are skipped or saved from a rejected file"));assertEquals(admin,html.contains("data-maintenance-import"));assertFalse(html.contains("class=\"js-maintenance-import\""));assertTrue(html.contains("-9,043.00"));assertFalse(html.contains("-9,043.000"));assertFalse(html.contains("Past service range"));assertFalse(html.contains("table-history"));assertFalse(html.contains("id=\"maintenance-infinite\""));assertEquals(admin,html.contains("js-maintenance-status"));assertEquals(admin,html.contains(">Edit</span>"));
   if(!admin){model.put("canChangeStatus",true);String actionable=render("truck-maintenance/index","content",model);assertTrue(actionable.contains("js-maintenance-status"));assertTrue(actionable.contains("fas fa-exchange-alt"));model.put("testLocale",Locale.forLanguageTag("km"));String localized=render("truck-maintenance/index","content",model);assertFalse(localized.contains(">Change Status</span>"));model.remove("testLocale");assertFalse(actionable.contains("open-page-link"));model.put("canChangeStatus",false);}
   java.nio.file.Files.writeString(java.nio.file.Path.of("/tmp/maintenance-preview-"+admin+".html"),html);
   model.put("testLocale",Locale.forLanguageTag("km"));String khmer=render("truck-maintenance/index","content",model);for(String label:admin ? List.of("បាញ់ខ្លាញ់","ប្រភេទនៃការថែទាំ","គីឡូដែលកំណត់","គីឡូបច្ចុប្បន្ន","ថ្ងៃ បាញ់ខ្លាញ់/ប្ដូរប្រេង","គីឡូ បាញ់ខ្លាញ់/ប្ដូរប្រេង","គីឡូបន្ទាប់","គីឡូនៅសល់/ខ្វះ","ផ្នែកការរ៉ាស់") : List.of("បាញ់ខ្លាញ់","ប្រភេទនៃការថែទាំ","គីឡូនៅសល់/ខ្វះ","ផ្នែកការរ៉ាស់"))assertTrue(khmer.contains(label),label);
   r.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.ENGINE_OIL_CHANGE);assertTrue(render("truck-maintenance/index","content",model).contains("ប្តូរប្រេងម៉ាស៊ីន"));r.setMaintenanceType(sv.timdev.enums.TruckMaintenanceType.GREASING);model.remove("testLocale");
  }
  r.setStatus(sv.timdev.enums.TruckMaintenanceStatus.OPENED);var model=new HashMap<String,Object>();model.put("records",new org.springframework.data.domain.PageImpl<>(List.of(r)));model.put("admin",false);model.put("openingPage",false);model.put("canChangeStatus",false);model.put("q","");model.put("status",null);assertFalse(render("truck-maintenance/index","content",model).contains("js-maintenance-status"));
 }
 @org.junit.jupiter.api.Test void adminUserListRendersEveryRoleAndActionsWithoutStatusFormatter(){
  var users=new ArrayList<User>();for(var role:RoleType.values()){var u=new User();u.setId((long)users.size()+1);u.setUsername("account-"+role.name());u.setFirstName("Test");u.setLastName(role.name());u.setRole(role);u.setActive(true);users.add(u);}
  String html=render("admin/users/list","content",new HashMap<>(Map.of("users",users)));for(var u:users){assertTrue(html.contains(u.getUsername()));assertTrue(html.contains("/admin/users/edit/"+u.getId()));}assertTrue(html.contains("Deactivate"));
 }
 @org.junit.jupiter.api.Test void remoteImportModalRendersDropAreaAndAjaxFormInBothLocales(){
  for(var locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))){var model=new HashMap<String,Object>();model.put("testLocale",locale);String html=render("truck-maintenance/import-modal","form",model);assertTrue(html.contains("id=\"maintenance-import-form\""));assertTrue(html.contains("action=\"/truck-maintenance/import/ajax\""));assertTrue(html.contains("data-import-drop"));assertTrue(html.contains("data-import-pick"));assertTrue(html.contains("accept=\".xlsx,.xls\""));assertTrue(html.contains("/truck-maintenance/template"));assertTrue(html.contains("5 MB"));assertFalse(html.contains("??maintenance.import"));}
 }
 @org.junit.jupiter.api.Test void manualFormRendersDatesAndDecimalFields(){var model=new HashMap<String,Object>();model.put("record",new sv.timdev.entity.TruckMaintenance());var truck=new sv.timdev.entity.Truck();truck.setId(10L);truck.setLicensePlate("3F-1488");model.put("trucks",List.of(truck));String html=render("truck-maintenance/form","content",model);assertTrue(html.contains("name=\"requestDate\""));assertTrue(html.contains("maintenance-date flatpickr-input"));assertFalse(html.contains("type=\"date\""));assertTrue(html.contains("step=\"0.001\""));assertTrue(html.contains("name=\"truckId\""));assertFalse(html.contains("name=\"licensePlate\""));}
 @org.junit.jupiter.api.Test void maintenanceDepartmentOffersBothRequestedOptionsAndKeepsLegacyValue(){
  var record=new sv.timdev.entity.TruckMaintenance();record.setDepartment("រថយន្តផ្នែកការរ៉ាស់បាគូ");
  var model=new HashMap<String,Object>();model.put("record",record);model.put("trucks",List.of());
  String html=render("truck-maintenance/form","content",model);
  assertTrue(html.contains("value=\"រថយន្តផ្នែកការរ៉ាស់ព្រៃស\""));assertTrue(html.contains("value=\"រថយន្តផ្នែកការរ៉ាស់បាគូ\" selected=\"selected\""));
  record.setDepartment("Legacy department");assertTrue(render("truck-maintenance/form","content",model).contains("value=\"Legacy department\" selected=\"selected\""));
 }
 @org.junit.jupiter.api.Test void truckFormRendersOptionalModelAndYearAndModelDialog(){
  var dto=new sv.timdev.dto.TruckRequestDTO();dto.setModelId(7L);dto.setYear(2001);
  var option=new sv.timdev.entity.TruckModel();option.setId(7L);option.setName("HYUNDAI");
  var model=new HashMap<String,Object>();model.put("truck",dto);model.put("truckModels",List.of(option));model.put("sizes",sv.timdev.enums.TruckSize.values());
  String html=render("trucks/form","content",model);
  assertTrue(html.contains("value=\"7\" selected=\"selected\">HYUNDAI"));assertTrue(html.contains("name=\"year\" value=\"2001\""));assertTrue(html.contains("truck-model-dialog"));assertTrue(html.contains("/js/truck-model-dialog.js"));
 }
 @org.junit.jupiter.api.Test void consolidatedMenuIsAvailableForEachMaintenancePermission(){
  for(String grant:List.of("TRUCK_MAINTENANCE_ACCESS","TRUCK_MAINTENANCE_CHANGE_STATUS","TRUCK_MAINTENANCE_OPENED_ACCESS","ROLE_ADMIN")) {
   SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester",null,List.of(new SimpleGrantedAuthority(grant))));
   try {String html=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/truck-maintenance")));assertEquals(grant.equals("ROLE_ADMIN") || grant.equals("TRUCK_MAINTENANCE_ACCESS"),html.contains("href=\"/truck-maintenance\""));assertEquals(grant.equals("TRUCK_MAINTENANCE_CHANGE_STATUS"),html.contains("href=\"/truck-maintenance/change-status\""));assertEquals(grant.equals("TRUCK_MAINTENANCE_OPENED_ACCESS"),html.contains("href=\"/truck-maintenance/open-requests\""));}finally{SecurityContextHolder.clearContext();}
  }
 }
 @org.junit.jupiter.api.Test void openedListShowsChangeDetailsAndIndependentMenu(){
  var r=new sv.timdev.entity.TruckMaintenance();r.setId(1L);var t=new sv.timdev.entity.Truck();t.setLicensePlate("OPENED-1");r.setTruck(t);r.setStatus(sv.timdev.enums.TruckMaintenanceStatus.OPENED);r.setOpenedDate(java.time.LocalDate.of(2026,10,8));r.setChangedAt(java.time.LocalDateTime.of(2026,10,8,12,30));r.setOpeningReason("Check brakes");r.setNextRange(java.math.BigDecimal.ZERO);r.setCurrentKm(java.math.BigDecimal.ZERO);r.setLastChangeKm(java.math.BigDecimal.ZERO);r.setIntervalKm(java.math.BigDecimal.ONE);r.setRequestDate(java.time.LocalDate.of(2026,10,8));
  var model=new HashMap<String,Object>();model.put("records",new org.springframework.data.domain.PageImpl<>(List.of(r)));model.put("openedPage",true);model.put("openingPage",false);model.put("admin",false);model.put("canChangeStatus",false);model.put("canViewOpened",true);
  String html=render("truck-maintenance/index","content",model);assertFalse(html.contains("Opening date"));assertTrue(html.contains("user-maintenance-table"));assertFalse(html.contains("card-details-content"));assertFalse(html.contains("placeholder=\"Search model\""));assertFalse(html.contains("Opened records only"));assertFalse(html.contains("2026-10-08 12:30"));assertFalse(html.contains("Check brakes"));assertTrue(html.contains("js-maintenance-details"));assertTrue(html.contains("View Changed"));assertTrue(html.contains("view-changed"));assertFalse(html.contains("js-maintenance-status"));
  model.put("admin",true);String adminHtml=render("truck-maintenance/index","content",model);assertTrue(adminHtml.contains("View Changed"));assertTrue(adminHtml.contains("js-maintenance-status"));model.put("admin",false);
  SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("tester",null,List.of(new SimpleGrantedAuthority("ROLE_USER"),new SimpleGrantedAuthority("TRUCK_MAINTENANCE_OPENED_ACCESS"))));
  try {String sidebar=render("partials/sidebar","sidebar",new HashMap<>(Map.of("isDesktop",true,"requestURI","/truck-maintenance/open-requests")));assertTrue(sidebar.contains("href=\"/truck-maintenance/open-requests\""));assertFalse(sidebar.contains("href=\"/truck-maintenance/change-status\""));}finally{SecurityContextHolder.clearContext();}
 }
 @org.junit.jupiter.api.Test void maintenanceModalsRenderKhmerLabelsAndActions(){
  var r=new sv.timdev.entity.TruckMaintenance();r.setId(1L);var truck=new sv.timdev.entity.Truck();truck.setLicensePlate("KH-1");r.setTruck(truck);var model=new HashMap<String,Object>();model.put("record",r);model.put("admin",false);model.put("testLocale",Locale.forLanguageTag("km"));
  String html=render("truck-maintenance/status-modal","form",model);
  assertTrue(html.contains("\u179a\u1790\u1799\u1793\u17d2\u178f"));
  assertTrue(html.contains("\u1794\u17b6\u1793\u1794\u17b7\u1791"));
  assertTrue(html.contains("\u1780\u17b6\u179b\u1794\u179a\u17b7\u1785\u17d2\u1786\u17c1\u1791\u1794\u17be\u1780\u179f\u17c6\u178e\u17be"));
  assertTrue(html.contains("\u1798\u17bc\u179b\u17a0\u17c1\u178f\u17bb"));
  assertTrue(html.contains("\u179f\u17bc\u1798\u1794\u1789\u17d2\u1787\u17b6\u1780\u17cb\u1798\u17bc\u179b\u17a0\u17c1\u178f\u17bb\u1793\u17c3\u1780\u17b6\u179a\u1794\u17be\u1780\u179f\u17c6\u178e\u17be\u1790\u17c2\u1791\u17b6\u17c6\u1793\u17c1\u17c7\u17d4"));
  assertTrue(html.contains("\u17a2\u17d2\u1793\u1780\u17a2\u17b6\u1785\u1794\u17be\u1780\u179f\u17c6\u178e\u17be\u178a\u17c2\u179b\u1794\u17b6\u1793\u1794\u17b7\u1791\u1793\u17c1\u17c7\u1794\u17b6\u1793\u178f\u17c2\u1798\u17d2\u178f\u1784\u1794\u17c9\u17bb\u178e\u17d2\u178e\u17c4\u17c7\u17d4 \u17a2\u17d2\u1793\u1780\u1798\u17b7\u1793\u17a2\u17b6\u1785\u178f\u17d2\u179a\u17a1\u1794\u17cb\u179f\u17d2\u1790\u17b6\u1793\u1797\u17b6\u1796\u179c\u17b7\u1789\u1794\u17b6\u1793\u1791\u17c1\u17d4"));
  assertTrue(html.contains("\u1794\u17c4\u17c7\u1794\u1784\u17cb"));
  assertTrue(html.contains("\u1794\u1789\u17d2\u1787\u17bc\u1793\u1780\u17b6\u179a\u1795\u17d2\u179b\u17b6\u179f\u17cb\u1794\u17d2\u178f\u17bc\u179a\u179f\u17d2\u1790\u17b6\u1793\u1797\u17b6\u1796"));
  assertTrue(html.contains("\u1780\u17c6\u1796\u17bb\u1784\u1794\u1789\u17d2\u1787\u17bc\u1793\u2026"));
  assertFalse(html.contains("Explain why this maintenance request is being opened."));assertTrue(html.contains("name=\"status\" value=\"OPENED\""));
  model.put("admin",true);r.setOpenedDate(java.time.LocalDate.of(2026,10,8));html=render("truck-maintenance/status-modal","form",model);
  assertTrue(html.contains("\u1796\u17d0\u178f\u17cc\u1798\u17b6\u1793\u179b\u1798\u17d2\u17a2\u17b7\u178f\u1793\u17c3\u1780\u17b6\u179a\u1790\u17c2\u1791\u17b6\u17c6"));
  assertTrue(html.contains("\u179f\u17d2\u1790\u17b6\u1793\u1797\u17b6\u1796\u1790\u17d2\u1798\u17b8"));
  assertTrue(html.contains("\u1796\u17d0\u178f\u17cc\u1798\u17b6\u1793\u179b\u1798\u17d2\u17a2\u17b7\u178f\u1793\u17c3\u1780\u17b6\u179a\u1795\u17d2\u179b\u17b6\u179f\u17cb\u1794\u17d2\u178f\u17bc\u179a\u179f\u17d2\u1790\u17b6\u1793\u1797\u17b6\u1796"));
  assertTrue(html.contains("\u1794\u17be\u1780\u178a\u17c4\u1799"));
  assertTrue(html.contains("\u1798\u17b7\u1793\u1794\u17b6\u1793\u1780\u178f\u17cb\u178f\u17d2\u179a\u17b6"));
  String details=render("truck-maintenance/opening-details","details",model);assertTrue(details.contains("\u179a\u17bd\u1785\u179a\u17b6\u179b\u17cb"));
 }
 @org.junit.jupiter.api.Test void remoteModalUsesAjaxEndpointAndRestrictsUserToOpened(){
  var r=new sv.timdev.entity.TruckMaintenance();r.setId(1L);var truck=new sv.timdev.entity.Truck();truck.setId(10L);truck.setLicensePlate("MODAL-1");r.setTruck(truck);
  var model=new HashMap<String,Object>();model.put("record",r);model.put("admin",false);
  String html=render("truck-maintenance/status-modal","form",model);assertTrue(html.contains("action=\"/truck-maintenance/1/status/ajax\""));assertTrue(html.contains("name=\"status\" value=\"OPENED\""));assertFalse(html.contains("value=\"CLOSED\""));assertTrue(html.contains("Submitting…"));assertTrue(html.contains("fas fa-times"));assertTrue(html.contains("fas fa-check"));assertTrue(html.contains("name=\"reason\""));assertTrue(html.contains("name=\"date\""));
  r.setOpenedDate(java.time.LocalDate.of(2026,10,8));r.setChangedAt(java.time.LocalDateTime.of(2026,10,8,12,30));r.setOpeningReason("Inspection needed");
  String details=render("truck-maintenance/opening-details","details",model);assertTrue(details.contains("Inspection needed"));assertTrue(details.contains("2026-10-08 12:30"));assertFalse(details.contains("<form"));
  model.put("admin",true);r.setStatus(sv.timdev.enums.TruckMaintenanceStatus.OPENED);html=render("truck-maintenance/status-modal","form",model);assertTrue(html.contains("value=\"CLOSED\" selected=\"selected\""));assertTrue(html.contains("Inspection needed"));assertTrue(html.contains("maintenance-full-details"));assertTrue(html.contains("Last change KM"));
 }
    @org.junit.jupiter.api.Test
    void distancePreviewOnlyOffersEligibleTripsWhenActive() {
        var model = new HashMap<String,Object>();
        model.put("from", java.time.LocalDate.of(2026,1,1));
        model.put("to", java.time.LocalDate.of(2026,1,9));
        model.put("fleet", "BOTH");
        model.put("active", true);
        model.put("rows", List.of(new sv.timdev.service.FuelDistanceBackfill.Summary(
                "Small trucks", 2, 1, 0, 1, new java.math.BigDecimal("53.33"))));
        model.put("eligible", 1);
        String html = render("settings/distance-sync","content",model);
        assertTrue(html.contains("Sync 1 trip"));
        assertTrue(html.contains("53.33"));
        assertTrue(html.contains("value=\"2026-01-09\""));
        model.put("active", false);
        assertFalse(render("settings/distance-sync","content",model).contains("method=\"post\""));
        model.put("active", true);
        model.put("eligible", 0);
        assertTrue(render("settings/distance-sync","content",model).contains("No new trips"));
    }

    @org.junit.jupiter.api.Test
    void distanceStatusOffersRetryOnlyForFailedSyncs() {
        var record = new sv.timdev.entity.CompanyTruck();
        record.setId(17L);
        record.setStatus(sv.timdev.dto.Status.DEDUCTED);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        var model = new HashMap<String,Object>();
        model.put("record",record);
        for (var state : sv.timdev.service.FuelDistanceSync.State.values()) {
            model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(Map.of(17L,state), true,false));
            String html = render("partials/truck-distance-sync","status",model);
            boolean retry = state == sv.timdev.service.FuelDistanceSync.State.FAILED;
            assertEquals(!retry, html.contains("distance-sync-badge"));
            assertEquals(retry, html.contains(">Retry<"));
            if (!retry) assertTrue(html.contains(state.label));
        }
        model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(
                Map.of(17L,sv.timdev.service.FuelDistanceSync.State.FAILED),false,false));
        assertTrue(render("partials/truck-distance-sync","status",model).contains(">Failed<"));
        model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(
                Map.of(17L,sv.timdev.service.FuelDistanceSync.State.FAILED),true,false));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "viewer", null, List.of(new SimpleGrantedAuthority("COMPANY_TRUCK_VIEW"))));
        assertFalse(render("partials/truck-distance-sync","status",model).contains(">Retry<"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "editor", null, List.of(new SimpleGrantedAuthority("COMPANY_TRUCK_UPDATE"))));
        assertTrue(render("partials/truck-distance-sync","status",model).contains(">Retry<"));
        record.setStatus(sv.timdev.dto.Status.PENDING);
        model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(
                Map.of(17L,sv.timdev.service.FuelDistanceSync.State.FAILED),false,true));
        assertTrue(render("partials/truck-distance-sync","status",model).contains(">Retry<"));
        model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(
                Map.of(17L,sv.timdev.service.FuelDistanceSync.State.SYNCED),false,true));
        assertTrue(render("partials/truck-distance-sync","status",model).contains(">Synced<"));
        model.put("distanceSync",new sv.timdev.service.FuelDistanceSync.PageStatus(Map.of(),true,false));
        String pending = render("partials/truck-distance-sync","status",model);
        assertTrue(pending.contains(">Not synced<"));
        assertFalse(pending.contains(">Retry<"));
        assertFalse(pending.contains(">None<"));
    }

    @org.junit.jupiter.api.Test
    void distanceTelegramFormsAndLog() {
        var previous = SecurityContextHolder.getContext();
        SecurityContextHolder.setContext(SecurityContextHolder.createEmptyContext());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "tester", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            checkDistanceTelegramFormsAndLog();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    private void checkDistanceTelegramFormsAndLog() {
        var setting = new sv.timdev.entity.TelegramSetting();
        setting.setId(99L);
        setting.setNotificationType(sv.timdev.enums.TelegramNotificationType.TRUCK_DISTANCE_SYNC);
        setting.setMessageLanguage(sv.timdev.entity.TelegramSetting.Language.EN);
        setting.setMessageTemplateEn("Hello {plate}");
        for (var name : List.of("create", "edit")) {
            var html = render("telegram-settings/" + name, "content",
                    Map.of("setting",setting,"replySteps",sv.timdev.service.TruckReplyMessage.Step.values()));
            for (String step : List.of("destination","fuel","deduction"))
                for (String lang : List.of("En","Km"))
                    assertTrue(html.contains("name=\""+step+"Template"+lang+"\""));
            assertTrue(html.contains("TRUCK_DISTANCE_SYNC"));
            assertTrue(html.contains("Hello {plate}"));
            assertTrue(html.contains("messageTemplateKm"));
            assertTrue(html.contains("telegram-distance.js"));
            assertTrue(html.contains("name=\"distanceReminderEnabled\""));
            assertTrue(html.contains("name=\"distanceReminderKm\""));
            assertTrue(html.contains("name=\"distanceReminderEn\""));
            assertTrue(html.contains("maintenance-reply-preview"));
        }
        var issues = new org.springframework.data.domain.PageImpl<>(List.of(
                new sv.timdev.entity.DistanceSyncLog("SMALL-24","ABC","Truck not found"),
                new sv.timdev.entity.DistanceSyncLog("BIG-55","ABC","Telegram error")));
        var log = render("telegram-settings/distance-log", "content", Map.of("issues", issues));
        assertTrue(log.contains("/company-small-trucks/24/details"));
        assertTrue(log.contains("/company-trucks/55/details"));
        assertTrue(log.contains("Truck not found"));
    }

    private String render(String template, String fragment, Map<String, Object> model) {
        if(template.equals("truck-maintenance/index")) {
            if(!model.containsKey("filters")) {var filters=new sv.timdev.dto.TruckMaintenanceFilter();filters.setQ((String)model.getOrDefault("q",""));filters.setStatus((sv.timdev.enums.TruckMaintenanceStatus)model.get("status"));model.put("filters",filters);}
            model.putIfAbsent("pageNumbers",List.of(0));model.putIfAbsent("openedPage",false);model.putIfAbsent("canViewOpened",false);
        }
        var servlet = new MockServletContext();
        var application = new StaticWebApplicationContext(); application.setServletContext(servlet);
        application.getBeanFactory().registerSingleton("webSecurityExpressionHandler", new DefaultWebSecurityExpressionHandler());
        application.refresh(); servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, application);
        var request = new MockHttpServletRequest(servlet); request.setRequestURI("/admin/users/create");
        request.setUserPrincipal(SecurityContextHolder.getContext().getAuthentication());
        var response = new MockHttpServletResponse();
        var exchange = JakartaServletWebApplication.buildApplication(servlet).buildExchange(request, response);
        var context = new WebContext(exchange, (Locale)model.getOrDefault("testLocale",Locale.ENGLISH), model);
        var requestContext = new RequestContext(request, response, servlet, model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT, requestContext);
        context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(requestContext, request));
        var resolver = new ClassLoaderTemplateResolver(); resolver.setPrefix("templates/"); resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var engine = new SpringTemplateEngine(); engine.setTemplateResolver(resolver); engine.addDialect(new SpringSecurityDialect());engine.setTemplateEngineMessageSource(new sv.timdev.config.WebConfig().messageSource());
        try {
            String html=engine.process(new TemplateSpec(template, Set.of(fragment), TemplateMode.HTML, null), context);
            if(template.equals("truck-maintenance/index") && model.containsKey("records")) html+=engine.process(new TemplateSpec("truck-maintenance/records",Set.of("records"),TemplateMode.HTML,null),context);
            return html;
        }
        finally { application.close(); }
    }
}
