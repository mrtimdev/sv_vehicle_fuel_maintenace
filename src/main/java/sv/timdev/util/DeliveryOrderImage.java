package sv.timdev.util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class DeliveryOrderImage {
    public static final String ALLOWED_MESSAGE = "Please choose a JPG, JPEG, PNG, GIF, WebP, or BMP image";

    private DeliveryOrderImage() {}

    public static String mediaType(String filename) {
        if (filename == null) return null;
        if (filename.lastIndexOf('.') <= 0) return null;
        String extension = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "bmp" -> "image/bmp";
            default -> null;
        };
    }

    public static String validate(String filename, byte[] content) {
        String type = mediaType(filename);
        if (type == null) throw new IllegalArgumentException(ALLOWED_MESSAGE);
        // ImageIO has no built-in WebP reader. Check its RIFF container and image chunk.
        if (type.equals("image/webp")) {
            if (content.length >= 20 && matches(content, 0, "RIFF") && matches(content, 8, "WEBP")
                    && (matches(content, 12, "VP8 ") || matches(content, 12, "VP8L") || matches(content, 12, "VP8X"))) {
                long length = Integer.toUnsignedLong(java.nio.ByteBuffer.wrap(content, 4, 4)
                        .order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt());
                if (length == content.length - 8L) return type;
            }
        } else {
            try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(content))) {
                var readers = ImageIO.getImageReaders(input);
                if (readers.hasNext()) {
                    var reader = readers.next();
                    try {
                        reader.setInput(input);
                        String detected = mediaType("image." + reader.getFormatName());
                        if (type.equals(detected) && reader.getWidth(0) > 0 && reader.getHeight(0) > 0) return type;
                    } finally { reader.dispose(); }
                }
            } catch (IOException | RuntimeException ex) {
                throw new IllegalArgumentException("The file must be a valid image matching its extension", ex);
            }
        }
        throw new IllegalArgumentException("The file must be a valid image matching its extension");
    }

    private static boolean matches(byte[] bytes, int offset, String text) {
        for (int i = 0; i < text.length(); i++) if (bytes[offset + i] != text.charAt(i)) return false;
        return true;
    }
}
