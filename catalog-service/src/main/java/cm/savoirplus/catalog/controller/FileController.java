package cm.savoirplus.catalog.controller;

import cm.savoirplus.catalog.service.FileStorageService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.core.io.ResourceRegion;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Envoi de fichiers (vidéo + miniature) et lecture en streaming.
 *
 * Le GET supporte les requêtes HTTP Range (multipart/partial) — essentiel pour
 * les lecteurs vidéo HTML5. L'en-tête Accept-Ranges est toujours exposé.
 */
@RestController
@RequestMapping("/catalog/fichiers")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "type", defaultValue = "video") String type) {
        String path = fileStorageService.store(file, type);
        return Map.of("path", path);
    }

    @GetMapping(value = "/{folder}/{filename:[^/]+}", produces = MediaType.ALL_VALUE)
    public ResponseEntity<?> serve(
            @PathVariable String folder,
            @PathVariable String filename,
            @RequestHeader(value = "Range", required = false) String rangeHeader) throws IOException {

        Path path = fileStorageService.resolve(folder + "/" + filename);
        if (!Files.exists(path)) {
            return ResponseEntity.notFound().build();
        }

        long fileSize = Files.size(path);
        String contentType = guessContentType(filename);

        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentDispositionFormData("inline", filename);
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");

        // --- Lecture complète ---
        if (rangeHeader == null) {
            headers.setContentLength(fileSize);
            return new ResponseEntity<>(new ResourceRegion(path, 0, fileSize), headers, HttpStatus.OK);
        }

        // --- Requête Range ---
        long start = 0;
        long end = fileSize - 1;
        boolean hasRange = false;
        try {
            String range = rangeHeader.trim();
            if (range.toLowerCase().startsWith("bytes=") && !range.contains(",")) {
                String spec = range.substring(6).trim();
                int sep = spec.indexOf('-');
                if (sep > 0) {
                    String startStr = spec.substring(0, sep).trim();
                    String endStr = spec.substring(sep + 1).trim();
                    if (startStr.isEmpty()) {
                        // suffixe : les N derniers octets
                        long suffix = Long.parseLong(endStr);
                        start = Math.max(0, fileSize - suffix);
                        end = fileSize - 1;
                    } else {
                        start = Long.parseLong(startStr);
                        end = endStr.isEmpty() ? fileSize - 1 : Long.parseLong(endStr);
                        end = Math.min(end, fileSize - 1);
                    }
                    hasRange = true;
                }
            }
        } catch (NumberFormatException ex) {
            hasRange = false;
        }

        if (!hasRange || start > end) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + fileSize)
                    .build();
        }

        long contentLength = end - start + 1;
        headers.setContentLength(contentLength);
        headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + fileSize);

        return new ResponseEntity<>(new ResourceRegion(path, start, contentLength), headers, HttpStatus.PARTIAL_CONTENT);
    }

    private String guessContentType(String filename) {
        String lower = filename.toLowerCase();
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        if (lower.endsWith(".avi")) return "video/x-msvideo";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        return "application/octet-stream";
    }
}
