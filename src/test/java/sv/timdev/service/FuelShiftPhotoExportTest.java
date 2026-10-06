package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import javax.imageio.ImageIO;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.*;
import sv.timdev.entity.*;
import sv.timdev.enums.FuelShiftStatus;

class FuelShiftPhotoExportTest {
    @TempDir Path directory;
    FuelShiftPhotoService photos;
    byte[] png;
    @BeforeEach void setup() throws Exception {
        photos=new FuelShiftPhotoService(new DeliveryOrderAttachmentStorage(directory.toString(),"5MB"),new sv.timdev.config.WebConfig().messageSource());
        var buffer=new ByteArrayOutputStream();ImageIO.write(new java.awt.image.BufferedImage(20,10,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",buffer);png=buffer.toByteArray();
        TransactionSynchronizationManager.initSynchronization();
    }
    @AfterEach void cleanup(){TransactionSynchronizationManager.clearSynchronization();}
    MockMultipartFile file(String name,byte[] contents){return new MockMultipartFile("photos[1]",name,"image/png",contents);}
    @Test void optionalSparsePhotosPersistAndRollbackRemovesOnlyNewFiles() throws Exception {
        var meters=List.of(new FuelShiftMeter(),new FuelShiftMeter());
        photos.attach(meters,List.of(),true,false);
        assertThrows(IllegalArgumentException.class,()->photos.attach(meters,List.of(file("a.png",png)),true,false));
        photos.attach(meters,Arrays.asList(null,file("a.png",png)),true,true);
        assertNull(meters.get(0).getOpeningPhotoKey());String key=meters.get(1).getOpeningPhotoKey();assertArrayEquals(png,photos.read(key));
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertThrows(NoSuchFileException.class,()->photos.read(key));
    }
    @Test void rejectsInvalidAndOversizedPhotosWithoutLeavingStoredFiles() throws Exception {
        var meters=List.of(new FuelShiftMeter(),new FuelShiftMeter());
        assertThrows(IllegalArgumentException.class,()->photos.attach(meters,List.of(file("a.png",png),file("bad.png",new byte[]{1,2})),true,true));
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        try(var files=Files.list(directory.resolve("delivery-orders"))){assertEquals(0,files.count());}
        assertThrows(IllegalArgumentException.class,()->photos.attach(meters,List.of(file("photo.heic",png)),true,true));
        assertThrows(IllegalArgumentException.class,()->photos.attach(meters,List.of(file("huge.png",new byte[5*1024*1024+1])),true,true));
    }
    @Test void excelEmbedsOpeningAndClosingImagesAndPreservesPreciseReadings() throws Exception {
        var meter=new FuelShiftMeter();meter.setCabinetNo(2);meter.setMeterNo(1);meter.setStartReading(new BigDecimal("9999999999999999.999"));meter.setCurrentReading(meter.getStartReading());meter.setUsage(BigDecimal.ZERO);
        photos.attach(List.of(meter),List.of(file("open.png",png)),true,true);photos.attach(List.of(meter),List.of(file("close.png",png)),false,true);
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        var shift=new FuelShift();shift.setShiftNo("FS-TEST");shift.setStatus(FuelShiftStatus.CLOSED);shift.setOpenedAt(LocalDateTime.now());shift.setClosedAt(LocalDateTime.now());shift.setGrandTotal(BigDecimal.ZERO);shift.getMeters().add(meter);
        var user=new User();user.setUsername("operator");shift.setOperator(user);
        var export=new FuelShiftExportService(photos,new sv.timdev.config.WebConfig().messageSource());
        try(var workbook=new XSSFWorkbook(new ByteArrayInputStream(export.workbook(List.of(shift))))) {
            assertEquals(2,workbook.getNumberOfSheets());assertEquals(2,workbook.getAllPictures().size());
            var sheet=workbook.getSheet("Meters and photos");
            assertEquals(2,sheet.getDrawingPatriarch().getShapes().size());
            assertEquals("9999999999999999.999",sheet.getRow(1).getCell(4).getStringCellValue());
            assertTrue(sheet.getRow(1).getCell(2).getStringCellValue().endsWith("2"));
            assertEquals(0,sheet.getRow(1).getCell(6).getNumericCellValue());
        }
    }
}
