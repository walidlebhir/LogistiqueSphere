package org.saas.logisphere.document.service;

import org.saas.logisphere.shared.domain.DomainException;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Locale;

/** Decode and re-encode only bounded JPEG/PNG images; strips EXIF and arbitrary attached bytes. */
final class PickupProofImage {
    static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final long MAX_PIXELS = 12_000_000L;

    private PickupProofImage() {}

    static Validated validate(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw invalid();
        }
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!format.equals("png") && !format.equals("jpeg") && !format.equals("jpg")) throw invalid();
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > MAX_PIXELS) throw invalid();
                var image = reader.read(0);
                var output = new ByteArrayOutputStream();
                String canonical = format.equals("png") ? "png" : "jpeg";
                if (!ImageIO.write(image, canonical, output) || output.size() > MAX_BYTES) throw invalid();
                return new Validated("image/" + canonical, output.toByteArray());
            } finally {
                reader.dispose();
            }
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static DomainException invalid() {
        return new DomainException("INVALID_PICKUP_PROOF", "Image JPEG/PNG valide, 5 Mio maximum");
    }

    record Validated(String contentType, byte[] bytes) {}
}
