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
import java.io.ByteArrayInputStream;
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
    void exactRatioCoverIsStoredUnchanged() throws IOException {
        byte[] content = image(200, 300, "png");
        CoverImage cover = validator.prepareCover(file(content));
        assertThat(cover.data()).isEqualTo(content);
        assertThat(cover.contentType()).isEqualTo("image/png");
    }

    @ParameterizedTest
    @CsvSource({"300, 300", "300, 200", "100, 300"})
    void anyRatioPassesValidationForAnalysis(int width, int height) throws IOException {
        assertThat(validator.validateCoverImage(file(image(width, height, "png")))).isEqualTo("image/png");
    }

    @ParameterizedTest
    @CsvSource({
            "300, 300, 200, 300", // too wide: full height kept
            "300, 200, 133, 200",
            "100, 300, 100, 150", // too tall: full width kept
    })
    void wrongRatioIsCroppedTo2x3(int width, int height, int expectedWidth, int expectedHeight) throws IOException {
        CoverImage cover = validator.prepareCover(file(image(width, height, "png")));

        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(cover.data()));
        assertThat(stored.getWidth()).isEqualTo(expectedWidth);
        assertThat(stored.getHeight()).isEqualTo(expectedHeight);
        assertThat(cover.contentType()).isEqualTo("image/png");
    }

    @Test
    void cropKeepsTheCentre() throws IOException {
        // 300x300: left and right 50px red, the 200px middle blue -> the cropped 200x300 cover is all blue
        BufferedImage source = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 300; x++)
            for (int y = 0; y < 300; y++)
                source.setRGB(x, y, x < 50 || x >= 250 ? 0xFF0000 : 0x0000FF);
        var out = new ByteArrayOutputStream();
        ImageIO.write(source, "png", out);

        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(validator.prepareCover(file(out.toByteArray())).data()));

        assertThat(stored.getRGB(0, 0) & 0xFFFFFF).isEqualTo(0x0000FF);
        assertThat(stored.getRGB(199, 299) & 0xFFFFFF).isEqualTo(0x0000FF);
    }

    @Test
    void croppedJpegStaysJpeg() throws IOException {
        CoverImage cover = validator.prepareCover(file(image(600, 600, "jpg")));
        assertThat(cover.contentType()).isEqualTo("image/jpeg");
        assertThat(ImageIO.read(new ByteArrayInputStream(cover.data())).getWidth()).isEqualTo(400);
    }

    @Test
    void widthWithinConfiguredToleranceIsNotCropped() throws IOException {
        int height = 300;
        double idealWidth = height * 2.0 / 3.0;
        int width = (int) Math.floor(idealWidth * (1 + FileValidator.TOLERANCE));
        byte[] content = image(width, height, "png");
        assertThat(validator.prepareCover(file(content)).data()).isEqualTo(content);
    }

    @Test
    void widthBeyondConfiguredToleranceIsCropped() throws IOException {
        int height = 300;
        double idealWidth = height * 2.0 / 3.0;
        int width = (int) Math.ceil(idealWidth * (1 + FileValidator.TOLERANCE)) + 2; // clear of rounding noise
        CoverImage cover = validator.prepareCover(file(image(width, height, "png")));
        assertThat(ImageIO.read(new ByteArrayInputStream(cover.data())).getWidth()).isEqualTo(200);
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
