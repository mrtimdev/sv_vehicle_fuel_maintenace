package sv.timdev.support;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

public final class DeliveryOrderTestImages {
    private DeliveryOrderTestImages() {}

    public static byte[] png(String seed) throws IOException { return image("png", seed); }

    public static byte[] image(String format, String seed) throws IOException {
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, seed.hashCode());
        var bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, bytes)) throw new IOException("No image writer for " + format);
        return bytes.toByteArray();
    }
}
