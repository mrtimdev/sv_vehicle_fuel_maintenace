package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
class AccountAvatarStorageTest {
    @TempDir java.nio.file.Path directory;
    @Test void validatesAndResizesPhotoWithSeparatePerUserFiles() throws Exception {
        var storage=new AccountAvatarStorage(directory.toString());var image=new BufferedImage(500,300,BufferedImage.TYPE_INT_RGB);var data=new ByteArrayOutputStream();ImageIO.write(image,"png",data);
        storage.save(7L,new MockMultipartFile("avatar","../../photo.png","image/png",data.toByteArray()));
        assertTrue(storage.exists(7L));assertFalse(storage.exists(8L));var saved=ImageIO.read(new java.io.ByteArrayInputStream(storage.read(7L)));assertEquals(192,saved.getWidth());assertEquals(192,saved.getHeight());storage.remove(7L);assertFalse(storage.exists(7L));
    }
    @Test void acceptsLowResolutionImagesAndCompressesNoisyPhotos() throws Exception {
        var storage=new AccountAvatarStorage(directory.toString());var random=new java.util.Random(7);
        var photo=new BufferedImage(500,500,BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<500;x++) for(int y=0;y<500;y++) photo.setRGB(x,y,random.nextInt());
        var source=new ByteArrayOutputStream();ImageIO.write(photo,"png",source);
        storage.save(7L,new MockMultipartFile("avatar","photo.png","image/png",source.toByteArray()));
        var jpeg=storage.read(7L);assertEquals(255,jpeg[0]&255);assertEquals(216,jpeg[1]&255);assertTrue(jpeg.length<source.size()/10);
        var tiny=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB),"png",tiny);
        storage.save(7L,new MockMultipartFile("avatar","tiny.png","image/png",tiny.toByteArray()));
        var saved=ImageIO.read(new java.io.ByteArrayInputStream(storage.read(7L)));assertEquals(8,saved.getWidth());assertEquals(8,saved.getHeight());assertTrue((saved.getRGB(0,0)&0xffffff)>0xf0f0f0);
    }
    @Test void existingPngAvatarsRemainReadableAndAreReplacedOnUpload() throws Exception {
        var storage=new AccountAvatarStorage(directory.toString());var folder=directory.resolve("account-avatars");java.nio.file.Files.createDirectories(folder);
        var image=new BufferedImage(16,16,BufferedImage.TYPE_INT_RGB);ImageIO.write(image,"png",folder.resolve("7.png").toFile());
        assertTrue(storage.exists(7L));assertNotNull(ImageIO.read(new java.io.ByteArrayInputStream(storage.read(7L))));
        var source=new ByteArrayOutputStream();ImageIO.write(image,"png",source);storage.save(7L,new MockMultipartFile("avatar","photo.png","image/png",source.toByteArray()));
        assertFalse(java.nio.file.Files.exists(folder.resolve("7.png")));assertTrue(java.nio.file.Files.exists(folder.resolve("7.jpg")));
    }
    @Test void rejectsActiveContentAndOversizedUploads() {
        var storage=new AccountAvatarStorage(directory.toString());
        assertThrows(IllegalArgumentException.class,()->storage.save(7L,new MockMultipartFile("avatar","photo.png","image/png","<svg onload='alert(1)'/>".getBytes())));
        assertThrows(IllegalArgumentException.class,()->storage.save(7L,new MockMultipartFile("avatar","photo.png","image/png",new byte[1024*1024+1])));assertFalse(storage.exists(7L));
    }
}
