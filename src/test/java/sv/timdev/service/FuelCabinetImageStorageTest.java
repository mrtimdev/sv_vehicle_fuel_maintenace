package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.*;
import sv.timdev.entity.*;
import sv.timdev.repository.*;

class FuelCabinetImageStorageTest {
    @TempDir Path directory;
    FuelShiftPhotoService photos;FuelCabinetService service;FuelCabinet cabinet;String originalKey;MockMultipartFile file;
    @BeforeEach void setup() throws Exception {
        var messages=new sv.timdev.config.WebConfig().messageSource();
        photos=new FuelShiftPhotoService(new DeliveryOrderAttachmentStorage(directory.toString(),"5MB"),messages);
        var bytes=new ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(10,10,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",bytes);
        file=new MockMultipartFile("image","cabinet.png","image/png",bytes.toByteArray());
        TransactionSynchronizationManager.initSynchronization();
        originalKey=photos.storeReference(file).key();
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);TransactionSynchronizationManager.clearSynchronization();TransactionSynchronizationManager.initSynchronization();
        cabinet=new FuelCabinet();cabinet.setId(3);cabinet.setName("North");cabinet.setImageKey(originalKey);cabinet.setImageName("old.png");
        var repository=mock(FuelCabinetRepository.class);when(repository.findById(3)).thenReturn(Optional.of(cabinet));
        var stations=mock(FuelShiftStationRepository.class);when(stations.lockStation()).thenReturn(Optional.of(new FuelShiftStation()));
        var leases=mock(FuelShiftCabinetLeaseRepository.class);when(leases.existsById(3)).thenReturn(true);
        service=new FuelCabinetService(repository,stations,leases,photos,mock(AuditLogService.class),messages);
    }
    @AfterEach void cleanup(){TransactionSynchronizationManager.clearSynchronization();}
    @Test void replacementRemovesOldFileOnlyAfterCommit() throws Exception {
        service.save(3,"North",file,false,new User());String replacement=cabinet.getImageKey();
        assertNotEquals(originalKey,replacement);assertTrue(photos.read(originalKey).length>0);
        TransactionSynchronizationUtils.triggerAfterCommit();TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        assertThrows(NoSuchFileException.class,()->photos.read(originalKey));assertTrue(photos.read(replacement).length>0);
    }
    @Test void failedReplacementKeepsOriginalAndRemovesNewUpload() throws Exception {
        service.save(3,"North",file,false,new User());String replacement=cabinet.getImageKey();
        TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertTrue(photos.read(originalKey).length>0);assertThrows(NoSuchFileException.class,()->photos.read(replacement));
    }
}
