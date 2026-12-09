package com.homeseek.service;

import com.homeseek.exception.ApiException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores listing photos (SRS FR-013) and is the only class that touches the image files, so a cloud store can replace it.
 * ponytail: files go to a local folder (UPLOAD_DIR), which is lost when a host wipes its disk. The SRS names Cloudinary;
 * swap this class for a Cloudinary-backed one (same three methods) when deploying.
 */
@Component
public class PhotoStorage {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern SAFE_NAME = Pattern.compile("^[0-9a-f\\-]{36}\\.(jpg|png)$");

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    public record Stored(String publicId, String url) {}

    private final Path dir;

    public PhotoStorage(@Value("${homeseek.uploads.dir:./uploads}") String dir) {
        this.dir = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.dir);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create the photo folder " + this.dir, e);
        }
    }

    /** Accepts only real JPG or PNG content of at most 5 MB. The file's own bytes decide the type, not its name. */
    public Stored store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a photo to upload");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Each photo must be 5 MB or smaller");
        }
        try {
            byte[] bytes = file.getBytes();
            String ext = extensionOf(bytes);
            if (ext == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only JPG and PNG photos are allowed");
            }
            String name = UUID.randomUUID() + "." + ext;
            Files.write(dir.resolve(name), bytes);
            return new Stored(name, "/api/photos/" + name);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The photo could not be saved. Please try again.");
        }
    }

    private static String extensionOf(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (b.length > 8 && java.util.Arrays.equals(java.util.Arrays.copyOf(b, 8), PNG_SIGNATURE)) {
            return "png";
        }
        return null;
    }

    public void delete(String publicId) {
        path(publicId).ifPresent(p -> {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignored) {
                // an orphaned file is harmless
            }
        });
    }

    /** The file for a stored name, or empty if the name is not one we generated (blocks path tricks like ../). */
    public Optional<Path> path(String publicId) {
        if (publicId == null || !SAFE_NAME.matcher(publicId).matches()) {
            return Optional.empty();
        }
        Path p = dir.resolve(publicId).normalize();
        return p.startsWith(dir) && Files.isRegularFile(p) ? Optional.of(p) : Optional.empty();
    }
}
