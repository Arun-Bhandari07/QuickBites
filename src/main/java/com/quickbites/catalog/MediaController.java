package com.quickbites.catalog;

import com.cloudinary.Cloudinary;
import com.quickbites.shared.BadRequestException;
import com.quickbites.shared.Conflict;
import com.quickbites.shared.ProviderUnavailable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
class MediaController {
    private final Cloudinary storage;
    MediaController(@Value("${quickbites.cloudinary}") String connection) {
        storage = connection.isBlank() ? null : new Cloudinary(connection);
    }

    record Image(String url) {}

    @PostMapping(value="/api/v1/admin/menu-images",consumes="multipart/form-data")
    @PreAuthorize("hasAuthority('FOOD_UPDATE')") @ResponseStatus(HttpStatus.CREATED)
    public Image upload(@RequestPart("image") MultipartFile file, @RequestHeader("Idempotency-Key") UUID key) {
        if (storage == null) throw new Conflict("MEDIA_DISABLED", "Image storage is unavailable.");
        byte[] pixels = sanitize(file);
        try {
            var result = storage.uploader().upload(pixels, Map.of("resource_type", "image", "timeout", 5000,
                    "public_id", "quickbites/menu/" + key,"overwrite",false));
            return new Image((String) result.get("secure_url"));
        } catch (IOException | RuntimeException error) {
            throw new ProviderUnavailable();
        }
    }

    // No original filenames, arbitrary URLs or embedded metadata cross the storage boundary.
    private byte[] sanitize(MultipartFile file) {
        try (var input = new MemoryCacheImageInputStream(file.getInputStream())) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new BadRequestException("Unsupported image.");
            var reader = readers.next();
            try {
                reader.setInput(input,true,true);
                String format = reader.getFormatName();
                if (!(format.equalsIgnoreCase("png") || format.equalsIgnoreCase("jpeg"))
                        || (long) reader.getWidth(0) * reader.getHeight(0) > 4_000_000)
                    throw new BadRequestException("Use PNG or JPEG up to four megapixels.");
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(reader.read(0),format,output)) throw new BadRequestException("Invalid image.");
                return output.toByteArray();
            } finally { reader.dispose(); }
        } catch (IOException error) { throw new BadRequestException("Invalid image."); }
    }
}
