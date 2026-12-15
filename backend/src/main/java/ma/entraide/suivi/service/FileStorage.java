package ma.entraide.suivi.service;

import ma.entraide.suivi.config.AppProperties;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.UUID;

/** Attachments on disk (APP_FILES_DIR). The stored name is a random id: the uploaded file name is never used as a path. */
@Component
public class FileStorage {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    private final Path root;

    public FileStorage(AppProperties props) {
        String dir = props.filesDir() == null || props.filesDir().isBlank() ? "./data/files" : props.filesDir();
        this.root = Paths.get(dir).toAbsolutePath().normalize();
    }

    public record Stored(String storageName, String contentType, long size) {}

    /** Saves a PDF, JPEG or PNG after checking its real content (magic bytes), not only the declared type. */
    public Stored save(MultipartFile f) {
        if (f == null || f.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_EMPTY");
        if (f.getSize() > MAX_BYTES) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE");
        try (InputStream in = f.getInputStream()) {
            byte[] head = in.readNBytes(8);
            String type = sniff(head);
            if (type == null) throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TYPE");
            String name = LocalDate.now().toString().substring(0, 7) + "/" + UUID.randomUUID();
            Path target = resolve(name);
            Files.createDirectories(target.getParent());
            try (var out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                out.write(head);
                long n = head.length + in.transferTo(out);
                return new Stored(name, type, n);
            }
        } catch (IOException e) {
            throw new IllegalStateException("File storage error", e);
        }
    }

    public Path resolve(String storageName) {
        Path p = root.resolve(storageName).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Invalid storage name");
        return p;
    }

    private static String sniff(byte[] h) {
        if (h.length >= 5 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F' && h[4] == '-') return "application/pdf";
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G' && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) return "image/png";
        return null;
    }
}
