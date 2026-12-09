package ua.fictionallibrary.digital_lib.filestorage;

import org.springframework.beans.factory.annotation.Value;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

@Component
public class FileValidator {
    static final double TOLERANCE = 0.1;

    @Value("${app.analysis.max-file-size}")
    private DataSize maxCoverSize;

    public void validatePdf(MultipartFile file) {
        if (file.isEmpty())
            throw new InvalidUploadException("File is empty");

        try (InputStream is = file.getInputStream()) {
            byte[] header = new byte[5];
            if (is.read(header) != 5 || !"%PDF-".equals(new String(header, StandardCharsets.US_ASCII)))
                throw new InvalidUploadException("File is not a valid PDF");
        }
        catch (IOException _) {
            throw new InvalidUploadException("An error occurred while trying to upload file");
        }

        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            if (document.getNumberOfPages() == 0)
                throw new InvalidUploadException("Document has 0 pages");
        }
        catch (IOException _) {
            throw new InvalidUploadException("File is corrupted");
        }
    }

    /** Checks format and size only: any aspect ratio is accepted (e.g. a photo of a cover for analysis). */
    public String validateCoverImage(MultipartFile file) {
        return readCover(file, false).contentType();
    }

    /** Validates a cover to store with a book; one that isn't 2:3 is center-cropped to 2:3. */
    public CoverImage prepareCover(MultipartFile file) {
        return readCover(file, true);
    }

    private CoverImage readCover(MultipartFile file, boolean cropTo2x3) {
        if (file == null || file.isEmpty())
            throw new InvalidUploadException("Cover image is required");

        if (file.getSize() > maxCoverSize.toBytes()) {
            throw new InvalidUploadException(
                    "Cover image exceeds maximum size of " + maxCoverSize.toMegabytes() + "MB"
            );
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(file.getInputStream())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext())
                throw new InvalidUploadException("Image is not valid");
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                String format = reader.getFormatName().toLowerCase();
                if (!format.equals("jpeg") && !format.equals("png") && !format.equals("webp"))
                    throw new InvalidUploadException("Cover format must be JPEG, PNG or WEBP.");
                String contentType = switch (format) {
                    case "png" -> "image/png";
                    case "webp" -> "image/webp";
                    default -> "image/jpeg";
                };

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!cropTo2x3 || Math.abs(width * 3.0 - height * 2.0) / (height * 2.0) <= TOLERANCE)
                    return new CoverImage(cropTo2x3 ? file.getBytes() : null, contentType);
                return cropTo2x3(reader.read(0), format);
            }
            finally {
                reader.dispose();
            }
        }
        catch (IOException _) {
            throw new InvalidUploadException("An error occurred while trying to upload file");
        }
    }

    private static CoverImage cropTo2x3(BufferedImage image, String format) throws IOException {
        int width = image.getWidth();
        int height = image.getHeight();
        // keep the full height of a too-wide image (or the full width of a too-tall one), cut evenly from both sides
        int cropWidth = Math.max(1, Math.min(width, (int) Math.round(height * 2.0 / 3.0)));
        int cropHeight = Math.max(1, Math.min(height, (int) Math.round(width * 3.0 / 2.0)));
        BufferedImage cropped = image.getSubimage((width - cropWidth) / 2, (height - cropHeight) / 2, cropWidth, cropHeight);

        // no WebP writer is installed (TwelveMonkeys only reads it), so a cropped WebP is stored as lossless PNG
        String outFormat = format.equals("jpeg") ? "jpeg" : "png";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(cropped, outFormat, out))
            throw new InvalidUploadException("Image is not valid");
        return new CoverImage(out.toByteArray(), outFormat.equals("jpeg") ? "image/jpeg" : "image/png");
    }
}
