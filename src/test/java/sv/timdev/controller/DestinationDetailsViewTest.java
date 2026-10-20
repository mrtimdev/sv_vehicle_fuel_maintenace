package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import sv.timdev.entity.Destination;
import sv.timdev.entity.Truck;
import sv.timdev.dto.Status;
import java.time.LocalDate;

class DestinationDetailsViewTest {
    @Test void detailsRenderFallbacksAndEscapeRecordContent() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var item = new Destination();
        var truck = new Truck();
        truck.setLicensePlate("3H-1234");
        item.setTruck(truck);
        var creator = new sv.timdev.entity.User();
        creator.setFirstName("Say");
        creator.setLastName("Ren");
        creator.setUsername("sayren");
        item.setCreatedBy(creator);
        item.setDate(LocalDate.of(2026,10,20));
        item.setStatus(Status.PENDING);
        item.setName("Port");
        item.setCode("D-01");
        item.setNote("<script>alert(1)</script>");
        var context = new Context();
        context.setVariable("item", item);
        String html = engine.process("destinations/details", context);
        assertTrue(html.contains("3H-1234"));
        assertTrue(html.contains("Port"));
        assertTrue(html.contains("&lt;script&gt;"));
        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("Total invoices"));
        assertTrue(html.contains("Say Ren"));
        assertTrue(html.contains("@sayren"));
        assertTrue(html.contains("destination-status-pending"));
    }
}
