package ua.fictionallibrary.digital_lib.filestorage;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;
import ua.fictionallibrary.digital_lib.integration.TestFiles;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileValidatorTest {

    private final FileValidator validator = new FileValidator();

    @BeforeEach
    void injectMaxCoverSize() {
        ReflectionTestUtils.setField(validator, "maxCoverSize", DataSize.ofMegabytes(5));
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "upload", "application/octet-stream", content);
    }

    private static byte[] image(int width, int height, String format) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private static void assertRejected(String message, Runnable call) {
        assertThatThrownBy(call::run).isInstanceOf(InvalidUploadException.class).hasMessage(message);
    }

    @Test
    void validPdfPasses() {
        assertThatCode(() -> validator.validatePdf(file(TestFiles.samplePdf()))).doesNotThrowAnyException();
    }

    @Test
    void emptyPdfRejected() {
        assertRejected("File is empty", () -> validator.validatePdf(file(new byte[0])));
    }

    @Test
    void nonPdfHeaderRejected() {
        assertRejected("File is not a valid PDF",
                () -> validator.validatePdf(file("hello world".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    void tooShortForHeaderRejected() {
        assertRejected("File is not a valid PDF",
                () -> validator.validatePdf(file("%PD".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    void pdfHeaderWithGarbageRejectedAsCorrupted() {
        assertRejected("File is corrupted",
                () -> validator.validatePdf(file("%PDF-1.7 garbage".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    void pdfWithoutPagesRejected() throws IOException {
        byte[] empty;
        try (var doc = new PDDocument(); var out = new ByteArrayOutputStream()) {
            doc.save(out);
            empty = out.toByteArray();
        }
        byte[] content = empty;
        assertRejected("Document has 0 pages", () -> validator.validatePdf(file(content)));
    }

    @Test
    void pngCoverReturnsPngType() throws IOException {
        assertThat(validator.validateCoverImage(file(image(200, 300, "png")))).isEqualTo("image/png");
    }

    @Test
    void jpegCoverReturnsJpegType() throws IOException {
        assertThat(validator.validateCoverImage(file(image(400, 600, "jpg")))).isEqualTo("image/jpeg");
    }

    @Test
    void exactRatioCoverAccepted() throws IOException {
        assertThat(validator.validateCoverImage(file(image(200, 300, "png")))).isEqualTo("image/png");
    }

    @ParameterizedTest
    @CsvSource({"300, 300", "300, 200", "100, 300"})
    void grosslyWrongRatioRejected(int width, int height) throws IOException {
        byte[] content = image(width, height, "png");
        assertRejected("Cover must have a 2:3 aspect ratio", () -> validator.validateCoverImage(file(content)));
    }

    @Test
    void widthWithinConfiguredToleranceAccepted() throws IOException {
        int height = 300;
        double idealWidth = height * 2.0 / 3.0;
        int width = (int) Math.floor(idealWidth * (1 + FileValidator.TOLERANCE));
        assertThat(validator.validateCoverImage(file(image(width, height, "png")))).isEqualTo("image/png");
    }

    @Test
    void widthBeyondConfiguredToleranceRejected() throws IOException {
        int height = 300;
        double idealWidth = height * 2.0 / 3.0;
        int width = (int) Math.ceil(idealWidth * (1 + FileValidator.TOLERANCE)) + 2; // clear of rounding noise
        byte[] content = image(width, height, "png");
        assertRejected("Cover must have a 2:3 aspect ratio", () -> validator.validateCoverImage(file(content)));
    }

    @Test
    void gifCoverRejected() throws IOException {
        byte[] content = image(200, 300, "gif");
        assertRejected("Cover format must be JPEG, PNG or WEBP.", () -> validator.validateCoverImage(file(content)));
    }

    @Test
    void nonImageCoverRejected() {
        assertRejected("Image is not valid",
                () -> validator.validateCoverImage(file("not an image".getBytes(StandardCharsets.US_ASCII))));
    }

    @Test
    void missingCoverRejected() {
        assertRejected("Cover image is required", () -> validator.validateCoverImage(null));
        assertRejected("Cover image is required", () -> validator.validateCoverImage(file(new byte[0])));
    }

    @Test
    void coverOverMaxSizeRejectedBeforeDecoding() {
        ReflectionTestUtils.setField(validator, "maxCoverSize", DataSize.ofBytes(10));
        assertRejected("Cover image exceeds maximum size of 0MB",
                () -> validator.validateCoverImage(file(new byte[11])));
    }
}
