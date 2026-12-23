package sv.timdev.controller;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.*;
import org.thymeleaf.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import sv.timdev.entity.*;
import sv.timdev.enums.*;
import sv.timdev.service.TruckMaintenanceOperationGate.*;

class TruckMaintenanceOperationViewTest {
    @ParameterizedTest @CsvSource({"false,false","false,true","true,false","true,true"})
    void closedMaintenanceHidesEntryControlsAndShowsNotifyOnBothLayouts(boolean small,boolean desktop){
        for(Locale locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))){
            String blocked=render(small,desktop,true,true,locale);assertTrue(blocked.contains("maintenance-garage-notify"));assertTrue(blocked.contains((small?"/company-small-trucks":"/company-trucks")+"/user-record/1/garage-arrival"));assertFalse(blocked.contains("invoice-verify-check"));assertFalse(blocked.contains("action=DEDUCTED"));assertFalse(blocked.contains("mark-deducted-submit"));
            String clear=render(small,desktop,false,true,locale);assertFalse(clear.contains("maintenance-garage-notify"));assertTrue(clear.contains("maintenance-operation-panel"));assertTrue(clear.contains("action=DEDUCTED"));if(!small)assertTrue(clear.contains("invoice-verify-check"));
            String disabled=render(small,desktop,true,false,locale);assertFalse(disabled.contains("maintenance-operation-panel"));assertTrue(disabled.contains("action=DEDUCTED"));
        }
    }
    @ParameterizedTest @CsvSource({"false,false","false,true","true,false","true,true"})
    void notifiedArrivalIsSavedLabelAndNoMaintenancePanelIsHidden(boolean small,boolean desktop){
        var state=new State(List.of(new TypeStatus(TruckMaintenanceType.ENGINE_OIL_CHANGE,TruckMaintenanceStatus.CLOSED)),true,true,java.time.LocalDateTime.of(2026,10,8,13,29),List.of("01:29:00 PM · អ្នកជូនដំណឹង៖ sambath"),123);
        for(var locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))){
            var html=render(small,desktop,true,true,locale,state);assertTrue(html.contains("2026-10-08 01:29 PM"));assertTrue(html.contains("អ្នកជូនដំណឹង៖ sambath"));assertTrue(html.contains("data-wait=\"123\""));assertTrue(html.contains("disabled=\"disabled\""));assertTrue(html.contains("maintenance-operation-header"));assertTrue(html.contains("maintenance-operation-status is-closed"));
            var empty=render(small,desktop,false,true,locale,new State(List.of(),false));assertFalse(empty.contains("maintenance-operation-panel"));assertFalse(empty.contains("No Closed maintenance"));assertTrue(empty.contains("action=DEDUCTED"));
        }
    }
    @ParameterizedTest @CsvSource({"false,false","false,true","true,false","true,true"})
    void blockedPanelShowsOnlyClosedTypesAsSeparateBadges(boolean small,boolean desktop){
        for(var locale:List.of(Locale.ENGLISH,Locale.forLanguageTag("km"))){
            var mixed=new State(List.of(new TypeStatus(TruckMaintenanceType.GREASING,TruckMaintenanceStatus.OPENED),new TypeStatus(TruckMaintenanceType.ENGINE_OIL_CHANGE,TruckMaintenanceStatus.CLOSED)),true);
            var one=render(small,desktop,true,true,locale,mixed);assertEquals(1,one.split("class=\"maintenance-operation-type\"",-1).length-1);
            var both=new State(List.of(new TypeStatus(TruckMaintenanceType.GREASING,TruckMaintenanceStatus.CLOSED),new TypeStatus(TruckMaintenanceType.ENGINE_OIL_CHANGE,TruckMaintenanceStatus.CLOSED)),true);
            var two=render(small,desktop,true,true,locale,both);assertEquals(2,two.split("class=\"maintenance-operation-type\"",-1).length-1);
        }
    }
    String render(boolean small,boolean desktop,boolean blocked,boolean enabled,Locale locale){return render(small,desktop,blocked,enabled,locale,new State(List.of(new TypeStatus(TruckMaintenanceType.GREASING,blocked?TruckMaintenanceStatus.CLOSED:TruckMaintenanceStatus.OPENED)),blocked));}
    @ParameterizedTest @CsvSource({"false,false","false,true","true,false","true,true"})
    void arrivalLabelReadsCompanyRowRatherThanMaintenanceHistory(boolean small,boolean desktop){
        var historical=java.time.LocalDateTime.of(2026,10,8,12,0);var actual=java.time.LocalDateTime.of(2026,10,8,13,29);var state=new State(List.of(new TypeStatus(TruckMaintenanceType.GREASING,TruckMaintenanceStatus.CLOSED)),true,true,historical,List.of(),0);
        var html=render(small,desktop,true,true,Locale.ENGLISH,state,actual);assertTrue(html.contains("2026-10-08 01:29 PM"));assertFalse(html.contains("2026-10-08 12:00 PM"));
        var empty=render(small,desktop,true,true,Locale.ENGLISH,state,null);assertFalse(empty.contains("2026-10-08 12:00 PM"));assertFalse(empty.contains("maintenance-garage-notify is-notified"));
    }
    String render(boolean small,boolean desktop,boolean blocked,boolean enabled,Locale locale,State state){return render(small,desktop,blocked,enabled,locale,state,state.arrivedAt());}
    String render(boolean small,boolean desktop,boolean blocked,boolean enabled,Locale locale,State state,java.time.LocalDateTime arrival){
        var truck=new Truck();truck.setId(1L);truck.setLicensePlate("GATE-1");var smallRecord=new CompanySmallTruck();smallRecord.setId(1L);smallRecord.setDate(LocalDate.now());smallRecord.setTruck(truck);smallRecord.setLitreQuantity(50D);smallRecord.setTotalOilsChange(50D);
        var big=new CompanyTruck();big.setId(1L);big.setDate(LocalDate.now());big.setTruck(truck);big.setLitreQuantity(50D);big.setTotalOilsChange(50D);big.setMeasurement(sv.timdev.dto.Measurement.MODERATE);
        var invoice=new DestinationInvoice();invoice.setId(2L);invoice.setKhb(1);var destination=new Destination();destination.setInvoice(invoice);destination.setTruck(truck);invoice.setDestination(destination);big.setDestination(destination);
        smallRecord.setGarageArrivedAt(arrival);big.setGarageArrivedAt(arrival);
        var setting=new ApplicationSetting();setting.setShowFatsAndOilMaintenance(false);
        var model=new HashMap<String,Object>();model.put("trucks",List.of(small?smallRecord:big));model.put("fuelLoanBalances",Map.of(1L,sv.timdev.dto.CompanyTruckFuelBalance.from(50D,BigDecimal.TEN,BigDecimal.ZERO)));model.put("truckStatuses",Map.of());model.put("maintenanceGateStatuses",enabled?Map.of(1L,state):Map.of());model.put("setting",setting);model.put("currentPage",0);model.put("pageSizeNumber",20);model.put("requestPathWithParams","/company-trucks/user-record");
        var servlet=new MockServletContext();var request=new MockHttpServletRequest(servlet);var exchange=JakartaServletWebApplication.buildApplication(servlet).buildExchange(request,new MockHttpServletResponse());var context=new WebContext(exchange,locale,model);var resolver=new ClassLoaderTemplateResolver();resolver.setPrefix("templates/");resolver.setSuffix(".html");resolver.setTemplateMode(TemplateMode.HTML);var engine=new SpringTemplateEngine();engine.setTemplateResolver(resolver);engine.setTemplateEngineMessageSource(new sv.timdev.config.WebConfig().messageSource());
        String fragment=desktop?"desktop-view":"mobile-view";return engine.process(new TemplateSpec((small?"company-small-trucks/":"company-trucks/")+(desktop?"user-mark-desktop-view":"user-mark-mobile-component"),Set.of(fragment),TemplateMode.HTML,null),context);
    }
}
