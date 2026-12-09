/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

package com.gitb.reports;

import com.gitb.core.AnyContent;
import com.gitb.core.ValueEmbeddingEnumeration;
import com.gitb.reports.dto.tar.ContextItem;
import com.gitb.tr.TAR;
import com.gitb.tr.TestResultType;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import javax.xml.datatype.DatatypeFactory;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class InlineContentRendererTest {

    @TempDir
    Path tempDirectory;

    private static byte[] image(int width, int height, String format) throws IOException {
        var image = new BufferedImage(width, height, "jpg".equals(format) ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.BLUE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.YELLOW);
        g.fillOval(width / 4, height / 4, width / 2, height / 2);
        g.dispose();
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, format, out));
        return out.toByteArray();
    }

    private static AnyContent base64Content(byte[] bytes, String metadata) {
        var content = new AnyContent();
        content.setName("Upload");
        content.setEmbeddingMethod(ValueEmbeddingEnumeration.BASE_64);
        content.setValue("data:application/octet-stream;base64," + Base64.getEncoder().encodeToString(bytes));
        content.setMetadata(metadata);
        return content;
    }

    private static AnyContent stringContent(String value, String metadata) {
        var content = new AnyContent();
        content.setName("Text");
        content.setEmbeddingMethod(ValueEmbeddingEnumeration.STRING);
        content.setValue(value);
        content.setMetadata(metadata);
        return content;
    }

    private static ContextItem render(AnyContent content, ReportSpecs specs) {
        var tokens = new HashMap<String, String>();
        tokens.put("reportInline", "true");
        if (content.getMetadata() != null) {
            for (var token : content.getMetadata().split(";")) {
                var pair = token.split("=");
                tokens.put(pair[0], pair[1]);
            }
        }
        return InlineContentRenderer.render(content, tokens, null, false, specs);
    }

    private ReportSpecs specs() {
        return ReportSpecs.build().withTempFolder(tempDirectory.resolve("report-temp"));
    }

    private static Path file(ContextItem item) {
        return Path.of(URI.create(item.getImageUri()));
    }

    private long temporaryFileCount() throws IOException {
        var folder = tempDirectory.resolve("report-temp");
        if (!Files.exists(folder)) {
            return 0;
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.count();
        }
    }

    @Test
    void smallImageIsDisplayedAtItsSize() throws IOException {
        var item = render(base64Content(image(120, 60, "png"), "reportInline=true"), specs());
        assertNotNull(item);
        assertTrue(Files.isRegularFile(file(item)));
        assertTrue(item.getImageUri().endsWith(".png"));
        assertEquals(120, item.getImageWidth());
        assertEquals(60, item.getImageHeight());
    }

    @Test
    void jpegAndGifAreSupported() throws IOException {
        var jpeg = render(base64Content(image(100, 100, "jpg"), "reportInline=true"), specs());
        assertNotNull(jpeg);
        assertTrue(jpeg.getImageUri().endsWith(".jpg"));
        assertNotNull(ImageIO.read(file(jpeg).toFile()));
        var gif = render(base64Content(image(100, 100, "gif"), "reportInline=true"), specs());
        assertNotNull(gif);
        assertTrue(gif.getImageUri().endsWith(".png"));
    }

    @Test
    void authorBoundsReduceTheDisplaySizeKeepingTheAspectRatio() throws IOException {
        var item = render(base64Content(image(400, 200, "png"), "reportInlineMaxWidth=100;reportInlineMaxHeight=500"), specs());
        assertEquals(100, item.getImageWidth());
        assertEquals(50, item.getImageHeight());
        item = render(base64Content(image(400, 200, "png"), "reportInlineMaxHeight=40"), specs());
        assertEquals(80, item.getImageWidth());
        assertEquals(40, item.getImageHeight());
    }

    @Test
    void platformMaximumAlwaysApplies() throws IOException {
        // Large image and no bounds.
        var item = render(base64Content(image(3000, 2000, "png"), "reportInline=true"), specs());
        assertTrue(item.getImageWidth() <= InlineContentRenderer.MAX_DISPLAY_WIDTH);
        assertTrue(item.getImageHeight() <= InlineContentRenderer.MAX_DISPLAY_HEIGHT);
        // Author bounds above the maximum are ignored.
        item = render(base64Content(image(3000, 2000, "png"), "reportInlineMaxWidth=5000;reportInlineMaxHeight=5000"), specs());
        assertTrue(item.getImageWidth() <= InlineContentRenderer.MAX_DISPLAY_WIDTH);
        assertTrue(item.getImageHeight() <= InlineContentRenderer.MAX_DISPLAY_HEIGHT);
        // The prepared image is also reduced (not the original).
        var decoded = ImageIO.read(file(item).toFile());
        assertTrue(decoded.getWidth() <= 2 * InlineContentRenderer.MAX_DISPLAY_WIDTH);
    }

    @Test
    void imagesWithTooManyPixelsAreRejectedBeforeDecoding() throws IOException {
        // 1-bit image (small in memory and compressed) with more pixels than allowed.
        var image = new BufferedImage(20000, 2100, BufferedImage.TYPE_BYTE_BINARY);
        var out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        assertNull(render(base64Content(out.toByteArray(), "reportInline=true"), specs()));
        assertEquals(0, temporaryFileCount());
    }

    @Test
    void svgAndCorruptImagesAreNotDisplayed() throws IOException {
        var svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\"><rect width=\"10\" height=\"10\"/></svg>";
        assertNull(render(base64Content(svg.getBytes(StandardCharsets.UTF_8), "reportInline=true"), specs()));
        var content = base64Content(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10}, "reportInline=true");
        content.setMimeType("image/png");
        assertNull(render(content, specs()));
        // Random binary content.
        assertNull(render(base64Content(new byte[] {0, 1, 2, 3, 4, 5, (byte) 200, (byte) 201}, "reportInline=true"), specs()));
    }

    @Test
    void imagesAreNotDisplayedWithoutATemporaryFolder() throws IOException {
        assertNull(render(base64Content(image(50, 50, "png"), "reportInline=true"), ReportSpecs.build()));
    }

    @Test
    void textIsDisplayedWithinLimits() {
        var lines = new StringBuilder();
        for (int i = 1; i <= 200; i++) {
            lines.append("Line ").append(i).append('\n');
        }
        var content = stringContent(lines.toString(), null);
        var item = render(content, specs());
        assertNotNull(item);
        assertTrue(item.isPreformatted());
        assertTrue(item.getValue().startsWith("Line 1\nLine 2\n"));
        assertTrue(item.getValue().contains("Line 50"));
        assertFalse(item.getValue().contains("Line 51"));
        assertTrue(item.getValue().endsWith("[...]"));
        // Author limit.
        content.setMetadata("reportInlineMaxLines=3");
        item = render(content, specs());
        assertEquals("Line 1\nLine 2\nLine 3\n[...]", item.getValue());
        // Limit above the maximum (all 200 lines fit).
        content.setMetadata("reportInlineMaxLines=100000");
        item = render(content, specs());
        assertTrue(item.getValue().contains("Line 200"));
        assertFalse(item.getValue().endsWith("[...]"));
        // One more line does not.
        content.setValue(lines + "Line 201\n");
        item = render(content, specs());
        assertFalse(item.getValue().contains("Line 201"));
        assertTrue(item.getValue().endsWith("[...]"));
    }

    @Test
    void longLinesCountAsTheRowsTheyWrapTo() {
        // A single line of 10000 characters wraps to 84 rows, over the default.
        var content = stringContent("x".repeat(10_000), null);
        var item = render(content, specs());
        int columns = InlineContentRenderer.DEFAULT_ROWS * InlineContentRenderer.ROW_COLUMNS;
        assertEquals("x".repeat(columns) + "\n[...]", item.getValue());
        // Rows are shared by lines.
        content.setValue("a".repeat(130) + "\n" + "b".repeat(130) + "\n" + "c");
        content.setMetadata("reportInlineMaxLines=5");
        item = render(content, specs());
        assertEquals("a".repeat(130) + "\n" + "b".repeat(130) + "\nc", item.getValue());
        content.setMetadata("reportInlineMaxLines=3");
        item = render(content, specs());
        assertEquals("a".repeat(130) + "\n" + "b".repeat(InlineContentRenderer.ROW_COLUMNS) + "\n[...]", item.getValue());
        // A tab counts as several columns.
        content.setValue("\tx".repeat(30));
        content.setMetadata("reportInlineMaxLines=1");
        item = render(content, specs());
        // 13 pairs take 117 of the 120 columns of the row.
        assertEquals("\tx".repeat(13) + "\n[...]", item.getValue());
    }

    @Test
    void uploadedTextAndReferencedContentAreDisplayed() throws IOException {
        var text = "a\r\nb\r\nc";
        var item = render(base64Content(text.getBytes(StandardCharsets.UTF_8), null), specs());
        assertEquals("a\nb\nc", item.getValue());
        // A pointer to content stored elsewhere.
        var pointer = new AnyContent();
        pointer.setName("Pointer");
        pointer.setEmbeddingMethod(ValueEmbeddingEnumeration.BASE_64);
        pointer.setValue("___[[some-id]]___");
        var stored = Files.write(tempDirectory.resolve("some-id"), image(50, 50, "png"));
        var specs = specs().withFileReferenceResolver(reference -> "___[[some-id]]___".equals(reference) ? stored : null);
        var imageItem = render(pointer, specs);
        assertNotNull(imageItem);
        assertEquals(50, imageItem.getImageWidth());
        // The stored file is never modified or deleted.
        specs.deleteTemporaryFiles();
        assertTrue(Files.exists(stored));
        assertEquals(0, temporaryFileCount());
        // Without a resolver or with an unknown reference the regular rendering applies.
        assertNull(render(pointer, specs()));
        pointer.setValue("___[[other]]___");
        assertNull(render(pointer, specs));
    }

    @Test
    void byteOrderMarkIsNotPartOfTheText() {
        var content = new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', 'b', '\n', 'c'};
        var item = render(base64Content(content, null), specs());
        assertEquals("ab\nc", item.getValue());
    }

    @Test
    void onlyTheBeginningOfLargeTextIsRead() throws IOException {
        var large = new StringBuilder();
        for (int i = 1; i <= 100_000; i++) {
            large.append("Line ").append(i).append(" with some text\n");
        }
        var stored = Files.writeString(tempDirectory.resolve("large-text"), large);
        assertTrue(Files.size(stored) > 1_000_000);
        var pointer = stringContent("___[[large]]___", "reportInlineMaxLines=100000");
        var item = render(pointer, specs().withFileReferenceResolver(reference -> stored));
        assertNotNull(item);
        assertTrue(item.getValue().startsWith("Line 1 with some text\nLine 2 with some text\n"));
        assertTrue(item.getValue().endsWith("[...]"));
        assertTrue(item.getValue().length() <= InlineContentRenderer.MAX_CHARS + 10);
    }

    @Test
    void sanitizedHtmlIsDisplayedInFull() {
        var html = "<p>" + "x".repeat(3000) + "</p>";
        var content = stringContent(html, null);
        content.setMimeType("text/html");
        var item = InlineContentRenderer.render(content, Map.of("reportInline", "true", "sanitized", "true"), null, true, specs());
        assertNotNull(item);
        assertEquals(html, item.getValue());
        assertTrue(item.isSkipEscape());
        // Too long to include.
        content.setValue("<p>" + "x".repeat(InlineContentRenderer.MAX_CHARS) + "</p>");
        assertNull(InlineContentRenderer.render(content, Map.of("reportInline", "true", "sanitized", "true"), null, true, specs()));
    }

    @Test
    void pdfContainsInlineImageOnlyWhenRequestedAndLeavesNoFiles() throws Exception {
        var withInline = generatePdf("reportInline=true;reportInlineMaxWidth=200");
        var without = generatePdf(null);
        assertEquals(1, countImages(withInline));
        assertEquals(0, countImages(without));
        // The prepared image and the intermediate files were deleted.
        assertEquals(0, temporaryFileCount());
    }

    private Path generatePdf(String metadata) throws Exception {
        var tar = new TAR();
        tar.setDate(DatatypeFactory.newInstance().newXMLGregorianCalendar(new GregorianCalendar()));
        tar.setResult(TestResultType.SUCCESS);
        tar.setContext(new AnyContent());
        var upload = base64Content(image(800, 600, "png"), metadata);
        upload.setName("Screenshot");
        tar.getContext().getItem().add(upload);
        var text = stringContent("First line\nSecond line", metadata == null ? null : "reportInline=true");
        text.setName("Notes");
        tar.getContext().getItem().add(text);
        var path = Path.of(tempDirectory.toString(), "report-" + (metadata == null ? "without" : "with") + ".pdf");
        // The specs are used both to prepare the items and to write the report.
        var specs = specs().withTranslator((key, params) -> key).withContextItems(true);
        var report = ReportGenerator.getInstance().fromTestStepReportType(tar, "Step", specs);
        assertNotNull(report);
        try (var out = Files.newOutputStream(path)) {
            ReportGenerator.getInstance().writeTestStepReport(tar, "Step", out, specs);
        }
        assertTrue(Files.size(path) > 0);
        return path;
    }

    private int countImages(Path pdf) throws IOException {
        // Only the status icons are other images (SVG): count raster images.
        int count = 0;
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            for (var page : document.getPages()) {
                var resources = page.getResources();
                for (COSName name : resources.getXObjectNames()) {
                    PDXObject xObject = resources.getXObject(name);
                    if (xObject instanceof PDImageXObject image && image.getWidth() > 100) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

}
