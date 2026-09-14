package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static sv.timdev.support.DeliveryOrderTestImages.png;

import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;

import sv.timdev.dto.Status;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.entity.Truck;
import sv.timdev.entity.User;
import sv.timdev.listener.AuditListener;
import sv.timdev.repository.*;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:delivery-orders;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.docker.compose.enabled=false",
        "logging.level.root=WARN", "logging.level.org.springframework=WARN", "debug=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = CompanyTruckDeliveryOrderPersistenceTest.PersistenceConfig.class)
@ActiveProfiles("delivery-orders-test")
@org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
class CompanyTruckDeliveryOrderPersistenceTest {
    @Configuration
    @Profile("delivery-orders-test")
    @EntityScan(basePackageClasses = TemporaryCompanySmallTruck.class)
    @EnableJpaRepositories(basePackageClasses = TemporaryCompanySmallTruckRepository.class)
    @Import({CompanyTruckDeliveryOrderService.class, DeliveryOrderAttachmentStorage.class})
    static class PersistenceConfig {
    }

    @org.junit.jupiter.api.io.TempDir static java.nio.file.Path uploadDirectory;
    @org.springframework.test.context.DynamicPropertySource
    static void properties(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("file.upload-dir", () -> uploadDirectory.toString());
        registry.add("spring.servlet.multipart.max-file-size", () -> "1KB");
    }

    @Autowired CompanyTruckDeliveryOrderService service;
    @Autowired DeliveryOrderAttachmentStorage storage;
    @Autowired CompanyTruckRepository bigTrucks;
    @Autowired CompanySmallTruckRepository smallTrucks;
    @Autowired TruckRepository trucks;
    @Autowired UserRepository users;
    @Autowired EntityManager entityManager;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @MockBean AuditLogService audit;
    private Long bigId;
    private Long smallId;
    private User user;

    @BeforeEach
    void setUp() {
        new AuditListener().init(audit);
        var truck = new Truck(); truck.setLicensePlate("DO-" + java.util.UUID.randomUUID()); trucks.saveAndFlush(truck);
        user = new User(); user.setUsername("do-author-" + java.util.UUID.randomUUID()); users.saveAndFlush(user);
        var big = new sv.timdev.entity.CompanyTruck(); big.setTruck(truck); big.setStatus(Status.DEDUCTED);
        big.setMeasurement(sv.timdev.dto.Measurement.MODERATE);
        big.setDate(LocalDate.of(2026, 9, 14)); big.setTotalOilsChange(50.0); bigId = bigTrucks.saveAndFlush(big).getId();
        var small = new sv.timdev.entity.CompanySmallTruck(); small.setTruck(truck); small.setStatus(Status.DEDUCTED);
        small.setDate(LocalDate.of(2026, 9, 14)); small.setTotalOilsChange(30.0); smallId = smallTrucks.saveAndFlush(small).getId();
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CompanyTruckDeliveryOrderService.ReportType.class)
    void savesNumberWithoutFileAndPreservesReportValues(CompanyTruckDeliveryOrderService.ReportType type) throws Exception {
        service.save(type, id(type), " DO-001 ", null, user);
        var details = details(type);
        assertEquals("DO-001", details.getNumber());
        assertEquals(user.getUsername(), details.getUpdatedBy());
        assertNotNull(details.getUpdatedAt()); assertNull(details.getAttachmentKey());
        assertEquals(Status.DEDUCTED, bigTrucks.findById(bigId).orElseThrow().getStatus());
        assertEquals(Status.DEDUCTED, smallTrucks.findById(smallId).orElseThrow().getStatus());
        assertEquals(50.0, bigTrucks.findById(bigId).orElseThrow().getTotalOilsChange());
        assertEquals(30.0, smallTrucks.findById(smallId).orElseThrow().getTotalOilsChange());
        assertNull(details(type == CompanyTruckDeliveryOrderService.ReportType.BIG
                ? CompanyTruckDeliveryOrderService.ReportType.SMALL : CompanyTruckDeliveryOrderService.ReportType.BIG));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.attachment(type, id(type)));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CompanyTruckDeliveryOrderService.ReportType.class)
    void retainsOptionalFileAndReplacesItOnlyAfterCommit(CompanyTruckDeliveryOrderService.ReportType type) throws Exception {
        service.save(type, id(type), "DO-002", image("../../ដឹកជញ្ជូន.PNG", "original"), user);
        String first = details(type).getAttachmentKey();
        assertEquals("ដឹកជញ្ជូន.PNG", details(type).getAttachmentName());
        assertEquals((long) png("original").length, details(type).getAttachmentSize());
        assertArrayEquals(png("original"), service.attachment(type, id(type)).content());
        service.save(type, id(type), "DO-003", file("", ""), user);
        assertEquals(first, details(type).getAttachmentKey());
        service.save(type, id(type), "DO-004", image("photo.png", "replacement"), user);
        assertNotEquals(first, details(type).getAttachmentKey());
        assertFalse(java.nio.file.Files.exists(uploadDirectory.resolve("delivery-orders").resolve(first)));
        assertArrayEquals(png("replacement"), service.attachment(type, id(type)).content());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CompanyTruckDeliveryOrderService.ReportType.class)
    void rollbackKeepsPreviousAttachmentAndRemovesUncommittedUpload(CompanyTruckDeliveryOrderService.ReportType type) throws Exception {
        service.save(type, id(type), "ORIGINAL", image("old.png", "old"), user);
        String originalKey = details(type).getAttachmentKey();
        var newKey = new java.util.concurrent.atomic.AtomicReference<String>();
        var transaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            try {
                newKey.set(service.save(type, id(type), "REPLACEMENT", image("new.png", "new"), user).getAttachmentKey());
                entityManager.flush();
                throw new IllegalStateException("Abort save");
            } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
        }));
        assertEquals("ORIGINAL", details(type).getNumber());
        assertEquals(originalKey, details(type).getAttachmentKey());
        assertArrayEquals(png("old"), service.attachment(type, id(type)).content());
        assertFalse(java.nio.file.Files.exists(uploadDirectory.resolve("delivery-orders").resolve(newKey.get())));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CompanyTruckDeliveryOrderService.ReportType.class)
    void rejectsInvalidNumbersAndAttachmentsWithoutChangingSavedDetails(CompanyTruckDeliveryOrderService.ReportType type) throws Exception {
        service.save(type, id(type), "UNCHANGED", null, user);
        assertThrows(IllegalArgumentException.class, () -> service.save(type, id(type), " ", null, user));
        assertThrows(IllegalArgumentException.class, () -> service.save(type, id(type), "x".repeat(101), null, user));
        assertThrows(IllegalArgumentException.class, () -> service.save(type, id(type), "NEW", file("empty.png", ""), user));
        assertThrows(IllegalArgumentException.class, () -> service.save(type, id(type), "NEW", file("large.png", "x".repeat(1025)), user));
        assertEquals("UNCHANGED", details(type).getNumber());
        assertNull(details(type).getAttachmentKey());
    }

    @Test
    void rejectsStaleOrMissingReportsAndTraversalKeys() {
        var big = bigTrucks.findById(bigId).orElseThrow(); big.setStatus(Status.PENDING); bigTrucks.saveAndFlush(big);
        var small = smallTrucks.findById(smallId).orElseThrow(); small.setStatus(Status.PENDING); smallTrucks.saveAndFlush(small);
        for (var type : CompanyTruckDeliveryOrderService.ReportType.values()) {
            var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> service.save(type, id(type), "DO-1", null, user));
            assertEquals(409, error.getStatusCode().value());
            assertThrows(org.springframework.web.server.ResponseStatusException.class,
                    () -> service.save(type, Long.MAX_VALUE, "DO-1", null, user));
        }
        assertThrows(IllegalArgumentException.class, () -> storage.read("../../application.properties"));
    }

    @Test
    void inputStreamFailureDoesNotReplaceExistingAttachment() throws Exception {
        var type = CompanyTruckDeliveryOrderService.ReportType.BIG;
        service.save(type, bigId, "EXISTING", image("old.png", "old"), user);
        String previous = details(type).getAttachmentKey();
        var broken = org.mockito.Mockito.mock(org.springframework.web.multipart.MultipartFile.class);
        org.mockito.Mockito.when(broken.getSize()).thenReturn(10L);
        org.mockito.Mockito.when(broken.getOriginalFilename()).thenReturn("broken.png");
        org.mockito.Mockito.when(broken.getInputStream()).thenThrow(new java.io.IOException("Upload interrupted"));
        assertThrows(java.io.IOException.class, () -> service.save(type, bigId, "NEW", broken, user));
        assertEquals("EXISTING", details(type).getNumber());
        assertEquals(previous, details(type).getAttachmentKey());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(CompanyTruckDeliveryOrderService.ReportType.class)
    void invalidImageDoesNotReplaceSavedImageOrLeaveFiles(CompanyTruckDeliveryOrderService.ReportType type) throws Exception {
        service.save(type, id(type), "EXISTING", image("old.png", "old"), user);
        String previous = details(type).getAttachmentKey();
        long filesBefore;
        try (var files = java.nio.file.Files.list(uploadDirectory.resolve("delivery-orders"))) { filesBefore = files.count(); }
        for (String name : List.of("fake.png", "fake.jpg", "fake.webp", "document.pdf", "script.svg", "photo.png.html", "png")) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.save(type, id(type), "NEW", file(name, "<html>not an image</html>"), user));
        }
        assertThrows(IllegalArgumentException.class, () -> service.save(type, id(type), "NEW", image("wrong.jpg", "png-content"), user));
        assertEquals("EXISTING", details(type).getNumber());
        assertEquals(previous, details(type).getAttachmentKey());
        assertArrayEquals(png("old"), service.attachment(type, id(type)).content());
        try (var files = java.nio.file.Files.list(uploadDirectory.resolve("delivery-orders"))) { assertEquals(filesBefore, files.count()); }
    }

    private org.springframework.mock.web.MockMultipartFile image(String name, String seed) throws java.io.IOException {
        return new org.springframework.mock.web.MockMultipartFile("attachment", name, "image/png", png(seed));
    }

    private org.springframework.mock.web.MockMultipartFile file(String name, String content) {
        return new org.springframework.mock.web.MockMultipartFile("attachment", name, "application/octet-stream", content.getBytes());
    }
    private Long id(CompanyTruckDeliveryOrderService.ReportType type) {
        return type == CompanyTruckDeliveryOrderService.ReportType.BIG ? bigId : smallId;
    }
    private sv.timdev.entity.DeliveryOrderDetails details(CompanyTruckDeliveryOrderService.ReportType type) {
        return type == CompanyTruckDeliveryOrderService.ReportType.BIG
                ? bigTrucks.findById(bigId).orElseThrow().getDeliveryOrder()
                : smallTrucks.findById(smallId).orElseThrow().getDeliveryOrder();
    }
}
