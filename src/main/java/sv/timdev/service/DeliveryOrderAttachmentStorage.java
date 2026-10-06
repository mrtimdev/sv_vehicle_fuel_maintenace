package sv.timdev.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import sv.timdev.util.DeliveryOrderImage;

@Service
public class DeliveryOrderAttachmentStorage {
    private static final Logger log = LoggerFactory.getLogger(DeliveryOrderAttachmentStorage.class);
    private final Path directory;
    private final long maxFileSize;

    public DeliveryOrderAttachmentStorage(@Value("${file.upload-dir:uploads/}") String uploadDirectory,
            @Value("${spring.servlet.multipart.max-file-size:5MB}") String maxFileSize) {
        this.directory = Path.of(uploadDirectory).toAbsolutePath().normalize().resolve("delivery-orders");
        this.maxFileSize = DataSize.parse(maxFileSize).toBytes();
    }

    public record StoredFile(String key, String name, long size) {
    }

    public long maxFileSize() {
        return maxFileSize;
    }

    public StoredFile store(MultipartFile file) throws IOException {
        if (file.getSize() > maxFileSize)
            throw new IllegalArgumentException("The attachment exceeds the upload limit");
        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank())
            filename = "attachment";
        filename = filename.replace('\\', '/');
        filename = filename.substring(filename.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").trim();
        if (filename.isBlank())
            filename = "attachment";
        if (filename.length() > 255)
            throw new IllegalArgumentException("Attachment filename must not exceed 255 characters");
        if (DeliveryOrderImage.mediaType(filename) == null)
            throw new IllegalArgumentException(DeliveryOrderImage.ALLOWED_MESSAGE);
        String key = UUID.randomUUID().toString();
        Files.createDirectories(directory);
        Path destination = path(key);
        try (var input = file.getInputStream()) {
            long copied = Files.copy(input, destination);
            if (copied > maxFileSize)
                throw new IllegalArgumentException("The attachment exceeds the upload limit");
            DeliveryOrderImage.validate(filename, Files.readAllBytes(destination));
            return new StoredFile(key, filename, copied);
        } catch (IOException | RuntimeException ex) {
            delete(key);
            throw ex;
        }
    }

    public byte[] read(String key) throws IOException {
        Path file = path(key);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw new java.nio.file.NoSuchFileException(key);
        return Files.readAllBytes(file);
    }

    public void delete(String key) {
        if (key == null)
            return;
        try {
            Files.deleteIfExists(path(key));
        } catch (IOException ex) {
            log.warn("Unable to remove delivery order attachment {}", key, ex);
        }
    }

    private Path path(String key) {
        if (key == null || !key.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Invalid attachment key");
        }
        return directory.resolve(key);
    }
}
