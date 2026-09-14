package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static sv.timdev.support.DeliveryOrderTestImages.image;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import sv.timdev.util.DeliveryOrderImage;

class DeliveryOrderAttachmentStorageTest {
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"jpg", "jpeg", "png", "gif", "bmp", "webp"})
    void storesSupportedImagesRegardlessOfBrowserMimeType(String extension) throws Exception {
        byte[] content = extension.equals("webp") ? Base64.getDecoder().decode(
                "UklGRjgAAABXRUJQVlA4ICwAAACQAQCdASoCAAIAAgA0JaACdLoAA5gA/vmTb/+QH/+QH/+QH/8gP+IXeyAwAA==")
                : image(extension, "test");
        var storage = new DeliveryOrderAttachmentStorage(directory.toString(), "5MB");
        var saved = storage.store(new MockMultipartFile("attachment", "C:\\photos\\do." + extension.toUpperCase(),
                "application/octet-stream", content));
        assertEquals("do." + extension.toUpperCase(), saved.name());
        assertArrayEquals(content, storage.read(saved.key()));
        assertEquals(content.length, saved.size());
        assertTrue(DeliveryOrderImage.validate(saved.name(), storage.read(saved.key())).startsWith("image/"));
    }

    @Test
    void rejectsWebpWithInvalidContainerLength() {
        byte[] content = Base64.getDecoder().decode(
                "UklGRjgAAABXRUJQVlA4ICwAAACQAQCdASoCAAIAAgA0JaACdLoAA5gA/vmTb/+QH/+QH/+QH/8gP+IXeyAwAA==");
        content[4] = 0;
        var storage = new DeliveryOrderAttachmentStorage(directory.toString(), "5MB");
        assertThrows(IllegalArgumentException.class, () -> storage.store(
                new MockMultipartFile("attachment", "invalid.webp", "image/webp", content)));
    }
}
