package sv.timdev.service;

import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AccountAvatarStorage {
    private final Path directory;
    public AccountAvatarStorage(@Value("${file.upload-dir:uploads/}") String directory) { this.directory=Path.of(directory).toAbsolutePath().normalize().resolve("account-avatars"); }
    private Path path(Long userId,String extension) { if(userId==null || userId<=0) throw new IllegalArgumentException("Invalid account.");return directory.resolve(userId+extension); }
    private Path existing(Long id) throws IOException {
        if(Files.isRegularFile(path(id,".jpg"),LinkOption.NOFOLLOW_LINKS)) return path(id,".jpg");
        if(Files.isRegularFile(path(id,".png"),LinkOption.NOFOLLOW_LINKS)) return path(id,".png");
        throw new NoSuchFileException("Avatar not found.");
    }
    public boolean exists(Long id) { return Files.isRegularFile(path(id,".jpg"),LinkOption.NOFOLLOW_LINKS) || Files.isRegularFile(path(id,".png"),LinkOption.NOFOLLOW_LINKS); }
    public byte[] read(Long id) throws IOException { return Files.readAllBytes(existing(id)); }
    public void remove(Long id) throws IOException { Files.deleteIfExists(path(id,".jpg"));Files.deleteIfExists(path(id,".png")); }
    public void save(Long id,MultipartFile upload) throws IOException {
        if(upload.isEmpty() || upload.getSize()>1024*1024) throw new IllegalArgumentException("Choose a PNG or JPEG image up to 1 MB.");
        try(var input=ImageIO.createImageInputStream(upload.getInputStream())) {
            var readers=ImageIO.getImageReaders(input);
            if(!readers.hasNext()) throw new IllegalArgumentException("Choose a valid PNG or JPEG image.");
            var reader=readers.next();
            try {
                String format=reader.getFormatName();
                if(!format.equalsIgnoreCase("png") && !format.equalsIgnoreCase("jpeg")) throw new IllegalArgumentException("Choose a PNG or JPEG image.");
                reader.setInput(input);
                int width=reader.getWidth(0),height=reader.getHeight(0);
                if(width<1 || height<1 || (long)width*height>16000000L) throw new IllegalArgumentException("The image dimensions are too large.");
                var source=reader.read(0);int side=Math.min(width,height);int size=Math.min(side,192);
                var thumbnail=new java.awt.image.BufferedImage(size,size,java.awt.image.BufferedImage.TYPE_INT_RGB);
                var graphics=thumbnail.createGraphics();try { graphics.setColor(java.awt.Color.WHITE);graphics.fillRect(0,0,size,size);graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);graphics.drawImage(source,0,0,size,size,(width-side)/2,(height-side)/2,(width+side)/2,(height+side)/2,null); } finally { graphics.dispose(); }
                Files.createDirectories(directory);var temporary=Files.createTempFile(directory,"avatar-",".tmp");
                try {
                    var writer=ImageIO.getImageWritersByFormatName("jpeg").next();
                    try(var output=ImageIO.createImageOutputStream(temporary.toFile())) {
                        writer.setOutput(output);var options=writer.getDefaultWriteParam();
                        options.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);options.setCompressionQuality(0.65f);
                        writer.write(null,new javax.imageio.IIOImage(thumbnail,null,null),options);
                    } finally { writer.dispose(); }
                    Files.move(temporary,path(id,".jpg"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
                    Files.deleteIfExists(path(id,".png"));
                } finally { Files.deleteIfExists(temporary); }
            } finally { reader.dispose(); }
        }
    }
}
