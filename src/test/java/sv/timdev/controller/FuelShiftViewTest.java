package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.thymeleaf.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.*;
import org.thymeleaf.spring6.naming.SpringContextVariableNames;
import org.thymeleaf.spring6.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.dto.FuelShiftRequest;
import sv.timdev.entity.*;
import sv.timdev.enums.FuelShiftStatus;

class FuelShiftViewTest {
    private FuelShift shift(FuelShiftStatus status) {
        var shift=new FuelShift(); shift.setId(1L); shift.setShiftNo("FS-20261005-001"); shift.setStatus(status);
        var user=new User(); user.setUsername("operator"); shift.setOperator(user); shift.setOpenedAt(LocalDateTime.now());
        for(int i=0;i<4;i++) { var meter=new FuelShiftMeter();meter.setId((long)i+1); meter.setCabinetNo(i/2+1); meter.setMeterNo(i%2+1); meter.setStartReading(new BigDecimal("100.000")); if(status!=FuelShiftStatus.OPEN){meter.setCurrentReading(new BigDecimal("110.000"));meter.setUsage(BigDecimal.TEN);} shift.getMeters().add(meter); }
        if(status!=FuelShiftStatus.OPEN){shift.setClosedAt(LocalDateTime.now());shift.setClosedBy(user);shift.setCabinet1Total(new BigDecimal("20"));shift.setCabinet2Total(new BigDecimal("20"));shift.setGrandTotal(new BigDecimal("40"));}
        return shift;
    }
    private Map<String,Object> model() {
        var model=new HashMap<String,Object>(); var form=new FuelShiftRequest(); form.setReadings(new ArrayList<>(Collections.nCopies(4,new BigDecimal("100.000"))));
        var catalog=new LinkedHashMap<Integer,FuelCabinet>();
        for(int i=1;i<=2;i++){var cabinet=new FuelCabinet();cabinet.setId(i);cabinet.setName("Cabinet "+i);catalog.put(i,cabinet);}
        model.put("cabinetCatalog",catalog);model.put("cabinets",new ArrayList<>(catalog.values()));
        model.put("assignedCabinets",List.of(1,2));model.put("openingMeters",List.of(new sv.timdev.dto.FuelShiftMeterStart(1,1,null,null),new sv.timdev.dto.FuelShiftMeterStart(1,2,null,null),new sv.timdev.dto.FuelShiftMeterStart(2,1,null,null),new sv.timdev.dto.FuelShiftMeterStart(2,2,null,null)));
        model.put("busyCabinets",List.of());model.put("activeShifts",List.of());model.put("canOpen",true);model.put("allowPhotos",true);model.put("maxPhotoBytes",5242880L);model.put("admin",false);
        model.put("cabinetSetupRequired",false);model.put("canViewHistory",true);
        model.put("shiftForm",form); model.put("returnTo","/company-small-trucks/user-record");model.put("required",true);model.put("supervisor",false);model.put("canOperate",true);return model;
    }
    @Test void openingCarryForwardAndActiveDashboardRender() {
        var model=model(); String first=render("index",model);assertTrue(first.contains("Open new shift"));
        var previous=shift(FuelShiftStatus.CLOSED);model.put("openingMeters",List.of(new sv.timdev.dto.FuelShiftMeterStart(1,1,BigDecimal.TEN,previous.getShiftNo()),new sv.timdev.dto.FuelShiftMeterStart(1,2,BigDecimal.TEN,previous.getShiftNo())));
        String carried=render("index",model);assertTrue(carried.contains("readonly"));assertTrue(carried.contains(previous.getShiftNo()));
        model.put("activeShift",shift(FuelShiftStatus.OPEN));String active=render("index",model);assertTrue(active.contains("Continue fuel operations"));assertFalse(active.contains("Open new shift"));
    }
    @Test void closeFormAndImmutableClosedDetailsRender() {
        var model=model();model.put("shift",shift(FuelShiftStatus.OPEN));String open=render("details",model);assertTrue(open.contains("Close shift"));assertTrue(open.contains("current-reading"));assertTrue(open.contains("fuel-shift.js"));
        model.put("shift",shift(FuelShiftStatus.CLOSED));model.put("supervisor",true);String closed=render("details",model);assertTrue(closed.contains("Verify shift"));assertFalse(closed.contains("current-reading"));assertTrue(closed.contains("40.000"));
    }
    @Test void cabinetSetupNoticeBlocksContinueAndDeletedDetailsAreReadOnly() {
        var values=model();values.put("assignedCabinets",List.of());values.put("cabinetSetupRequired",true);values.put("canViewHistory",false);
        var html=render("index",values);assertTrue(html.contains("Cabinet setup is required"));assertFalse(html.contains("Continue fuel operations"));assertFalse(html.contains("href=\"/fuel-shifts/history\""));
        values.put("cabinetSetupRequired",false);assertTrue(render("index",values).contains("Continue fuel operations"));
        for(var status:List.of(FuelShiftStatus.OPEN,FuelShiftStatus.CLOSED)) {
            var shift=shift(status);shift.setDeletedAt(LocalDateTime.now());values.put("shift",shift);values.put("supervisor",true);
            html=render("details",values);assertTrue(html.contains("This shift was deleted"));assertFalse(html.contains("current-reading"));assertFalse(html.contains("Verify shift"));assertFalse(html.contains("Close shift"));
        }
    }
    @Test void historyRendersUsageAndDetailsLinks() {
        var model=model();model.put("history",new org.springframework.data.domain.PageImpl<>(List.of(shift(FuelShiftStatus.CLOSED))));String html=render("history",model);assertTrue(html.contains("40.000"));assertTrue(html.contains("/fuel-shifts/1"));assertFalse(html.contains("/admin/fuel-shifts/1/delete"));
    }
    @Test void allFuelShiftScreensRenderInKhmerAndEnglish() {
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("km"))) {
            var source=new sv.timdev.config.WebConfig().messageSource();
            var values=model();
            String opening=render("index",values,locale);
            assertTrue(opening.contains(source.getMessage("fuel_shift.open_new",null,locale)));
            assertTrue(opening.contains("Cabinet 1"));
            assertFalse(opening.contains("??fuel_shift"));
            values.put("shift",shift(FuelShiftStatus.OPEN));
            String details=render("details",values,locale);
            assertTrue(details.contains(source.getMessage("fuel_shift.close",null,locale)));
            assertTrue(details.contains(source.getMessage("fuel_shift.error.current_lower",null,locale)));
            assertFalse(details.contains("??fuel_shift"));
            values.put("history",new org.springframework.data.domain.PageImpl<>(List.of(shift(FuelShiftStatus.CLOSED))));
            String history=render("history",values,locale);
            assertTrue(history.contains(source.getMessage("fuel_shift.status.CLOSED",null,locale)));
            assertTrue(history.contains(source.getMessage("fuel_shift.page",new Object[]{1,1},locale)));
            assertFalse(history.contains("??"));
        }
    }

    @Test void adminDetailReportRendersReadOnlyTotalsAndMetersInBothLanguages() {
        for (Locale locale : List.of(Locale.ENGLISH, Locale.forLanguageTag("km"))) {
            for (var status : List.of(FuelShiftStatus.OPEN, FuelShiftStatus.CLOSED)) {
                var values = model(); var shift = shift(status);
                var rows = List.of(new sv.timdev.dto.FuelShiftDetailReport.Row(11L, java.time.LocalDate.of(2026,10,6), "TEST-123", sv.timdev.dto.Status.PENDING, new BigDecimal("100"), new BigDecimal("30"), new BigDecimal("70")));
                var report = new sv.timdev.dto.FuelShiftDetailReport(shift, sv.timdev.dto.FuelShiftDetailReport.Group.from(rows), sv.timdev.dto.FuelShiftDetailReport.Group.from(List.of()));
                values.put("shift", shift); values.put("report", report);
                String html = render("admin-details", values, locale);
                assertFalse(html.contains("??")); assertTrue(html.contains("TEST-123"));
                assertTrue(html.contains("70.000")); assertTrue(html.contains("30.000"));
                assertTrue(html.contains("href=\"/admin/fuel-shifts/reports\""));
                assertFalse(html.contains("current-reading")); assertFalse(html.contains("/close\""));
                assertEquals(status == FuelShiftStatus.CLOSED, html.contains("/admin/fuel-shifts/reports/1/verify"));
            }
        }
    }

    @Test void adminSetupAndReportsRenderWithPhotosInBothLanguages() {
        for(Locale locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))) {
            var values=model();var shift=shift(FuelShiftStatus.CLOSED);shift.getOperator().setId(7L);shift.getOperator().setFuelCabinetNos(Set.of(2));shift.getOperator().setFuelShiftSetupConfirmed(true);
            shift.getMeters().get(0).setOpeningPhotoKey("photo");shift.getMeters().get(1).setClosingPhotoKey("photo2");
            values.put("users",List.of(shift.getOperator()));
            var setup=new sv.timdev.dto.FuelShiftSetupRequest();var row=new sv.timdev.dto.FuelShiftSetupRequest.Row();row.setUserId(7L);row.setCabinetNos(List.of(2));setup.getRows().add(row);
            values.put("setupForm",setup);values.put("setupUsers",List.of(sv.timdev.dto.FuelShiftUserSelection.from(shift.getOperator()),new sv.timdev.dto.FuelShiftUserSelection(8L,"second-operator",List.of(1),true),new sv.timdev.dto.FuelShiftUserSelection(9L,"unassigned-operator",List.of(),false)));values.put("userNames",Map.of(7L,"operator"));values.put("emptyRow",new sv.timdev.dto.FuelShiftSetupRequest.Row());
            String setupPage=render("setup",values,locale);
            assertFalse(setupPage.contains("??"));
            assertTrue(setupPage.contains("data-edit-user=\"7\""));
            assertTrue(setupPage.contains("data-edit-user=\"8\""));
            assertFalse(setupPage.contains("data-edit-user=\"9\""));
            assertTrue(setupPage.contains("value=\"9\">unassigned-operator</option>"));
            String cabinetPage=render("cabinets",values,locale);assertFalse(cabinetPage.contains("??"));assertTrue(cabinetPage.contains("name=\"image\""));
            values.put("history",new org.springframework.data.domain.PageImpl<>(List.of(shift)));values.put("statuses",FuelShiftStatus.values());
            String report=render("reports",values,locale);assertFalse(report.contains("??"));assertTrue(report.contains("href=\"/admin/fuel-shifts/reports/1\""));assertFalse(report.contains("href=\"/fuel-shifts/1\""));
            assertTrue(report.contains("/admin/fuel-shifts/1/delete"));assertTrue(report.contains("data-confirm"));
            assertTrue(report.contains("/fuel-shifts/1/meters/1/photo/opening"));
            assertTrue(report.contains("/fuel-shifts/1/meters/2/photo/closing"));
        }
    }
    private String render(String template, Map<String,Object> model) {
        return render(template, model, Locale.ENGLISH);
    }
    private String render(String template, Map<String,Object> model, Locale locale) {
        var servlet=new MockServletContext();var app=new StaticWebApplicationContext();app.setServletContext(servlet);app.refresh();servlet.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE,app);
        var request=new MockHttpServletRequest(servlet);request.setRequestURI("/fuel-shifts");request.addPreferredLocale(locale);var response=new MockHttpServletResponse();
        var context=new WebContext(JakartaServletWebApplication.buildApplication(servlet).buildExchange(request,response),locale,model);
        var requestContext=new RequestContext(request,response,servlet,model);
        context.setVariable(SpringContextVariableNames.SPRING_REQUEST_CONTEXT,requestContext);context.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT,new SpringWebMvcThymeleafRequestContext(requestContext,request));
        var resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");var engine=new SpringTemplateEngine();engine.setTemplateResolver(resolver);engine.setTemplateEngineMessageSource(new sv.timdev.config.WebConfig().messageSource());
        try { String html=engine.process(new TemplateSpec("fuel-shifts/"+template,Set.of("content"),TemplateMode.HTML,null),context);
            if(System.getProperty("fuel.shift.preview")!=null) {
                try {
                    var directory=java.nio.file.Path.of(System.getProperty("fuel.shift.preview"));java.nio.file.Files.createDirectories(directory);
                    String page="<!doctype html><html lang='"+locale.getLanguage()+"'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'><base href='http://localhost:8084/'><link rel='stylesheet' href='/css/main.css'><link rel='stylesheet' href='https://cdnjs.cloudflare.com/ajax/libs/select2/4.0.13/css/select2.min.css'><script src='https://code.jquery.com/jquery-3.7.1.js'></script><script src='https://cdnjs.cloudflare.com/ajax/libs/select2/4.0.13/js/select2.min.js'></script><link rel='stylesheet' href='https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.0.0-beta3/css/all.min.css'><link rel='stylesheet' href='https://fonts.googleapis.com/css2?family=Battambang:wght@400;700&display=swap'><style>body{margin:0;background:#f4f7fb;font-family:Battambang,sans-serif}.preview-banner{padding:16px;background:#17335c;color:white;font-size:13px;margin-bottom:20px}</style></head><body><div class='preview-banner'>Fuel Shift · UI preview · Sample data</div>"+html.replace("onsubmit=\"return confirm(this.dataset.confirm)\"", "").replace("<form ","<form onsubmit=\"return false\" ")+"</body></html>";
                    java.nio.file.Files.writeString(directory.resolve(template+"-"+locale.getLanguage()+".html"),page);
                } catch(java.io.IOException e){throw new IllegalStateException(e);}
            }
            return html; } finally { app.close(); }
    }
}
