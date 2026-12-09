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

import com.gitb.PropertyConstants;
import com.gitb.core.AnyContent;
import com.gitb.core.ValueEmbeddingEnumeration;
import com.gitb.reports.dto.tar.ContextItem;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.FileImageInputStream;
import javax.imageio.stream.FileImageOutputStream;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CoderResult;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Prepares the content of a report context item for display inline in a PDF report, when the test author asked for it
 * (metadata token {@link PropertyConstants#REPORT_METADATA_REPORT_INLINE}). Content is user-provided and therefore never
 * trusted:
 * <ul>
 *     <li>Images are recognised from their bytes (never from a declared MIME type), only PNG, JPEG and GIF are accepted
 *     (never SVG), their dimensions are checked from the header before decoding, and they are always decoded (reading
 *     from the stored file, with sub-sampling) and re-encoded as a smaller image in a temporary file, so that only a
 *     plain raster image we produced reaches the PDF renderer.</li>
 *     <li>The display size is always within platform maximum bounds. Bounds provided by the test author can only reduce it.</li>
 *     <li>Text is accepted only if it is valid text. Only its beginning is read, and it is limited in displayed rows.</li>
 * </ul>
 * Whenever the content cannot or must not be displayed, null is returned and the regular rendering applies (this never
 * fails the report).
 */
class InlineContentRenderer {

    private static final Logger LOG = LoggerFactory.getLogger(InlineContentRenderer.class);

    // The Unicode byte order mark (U+FEFF), with which text files may start.
    private static final char BYTE_ORDER_MARK = (char) 0xFEFF;

    // Maximum size of the file of an image to consider.
    static final int MAX_SOURCE_BYTES = 10 * 1024 * 1024;
    // Maximum number of pixels of a source image (checked from its header before decoding).
    static final long MAX_SOURCE_PIXELS = 40_000_000L;
    // Maximum display size (CSS pixels): within the content area of a landscape A4 page, leaving room for the surrounding blocks.
    static final int MAX_DISPLAY_WIDTH = 900;
    static final int MAX_DISPLAY_HEIGHT = 560;
    // The number of characters per displayed row (the report's monospaced font of 12px, within the page's width). Longer lines wrap.
    static final int ROW_COLUMNS = 120;
    // The number of columns a tab is considered to take.
    static final int TAB_COLUMNS = 8;
    // The number of rows of text displayed by default, and at most (a page holds around 40 rows).
    static final int DEFAULT_ROWS = 50;
    static final int MAX_ROWS = 200;
    // The maximum number of characters of text to display, and the number of bytes to read to obtain them.
    static final int MAX_CHARS = 20_000;
    static final int MAX_TEXT_BYTES = MAX_CHARS * 4;
    private static final String TRUNCATION_MARKER = "[...]";
    private static final Set<String> SUPPORTED_IMAGE_FORMATS = Set.of("png", "jpeg", "gif");

    /**
     * The content to display: a file (large values are stored by the calling application) or, for values still embedded in
     * the report (small), its bytes.
     */
    private record Source(Path file, byte[] bytes) {

        long size() throws IOException {
            return file != null ? Files.size(file) : bytes.length;
        }

        ImageInputStream openImage() throws IOException {
            // Not ImageIO.createImageInputStream that may use a cache file in the system's temporary folder.
            return file != null ? new FileImageInputStream(file.toFile()) : new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));
        }

        /**
         * @return The beginning of the content (at most the given number of bytes).
         */
        byte[] readBeginning(int limit) throws IOException {
            if (file != null) {
                try (InputStream in = Files.newInputStream(file)) {
                    return in.readNBytes(limit);
                }
            } else {
                return bytes.length > limit ? java.util.Arrays.copyOf(bytes, limit) : bytes;
            }
        }
    }

    private record RenderedImage(Path file, int width, int height) {}

    private InlineContentRenderer() {}

    static ContextItem render(AnyContent content, Map<String, String> metadata, String level, boolean sanitizedHtml, ReportSpecs specs) {
        String name = StringUtils.defaultString(content.getName());
        try {
            Source source = resolveSource(content, specs);
            if (source == null || source.size() == 0) {
                return null;
            }
            if (!sanitizedHtml && source.size() <= MAX_SOURCE_BYTES) {
                var image = renderImage(source, intValue(metadata, PropertyConstants.REPORT_METADATA_REPORT_INLINE_MAX_WIDTH), intValue(metadata, PropertyConstants.REPORT_METADATA_REPORT_INLINE_MAX_HEIGHT), specs);
                if (image != null) {
                    return ContextItem.image(name, level, image.file().toUri().toString(), image.width(), image.height());
                }
            }
            var text = renderText(source, content.getEncoding(), sanitizedHtml, intValue(metadata, PropertyConstants.REPORT_METADATA_REPORT_INLINE_MAX_LINES));
            if (text != null) {
                return ContextItem.text(name, text, level, sanitizedHtml, !sanitizedHtml);
            }
        } catch (Exception | OutOfMemoryError e) {
            LOG.warn("Unable to display content [{}] inline in the report: {}", name, e.toString());
        }
        return null;
    }

    private static Integer intValue(Map<String, String> metadata, String key) {
        if (metadata != null && metadata.get(key) != null) {
            try {
                int value = Integer.parseInt(metadata.get(key));
                if (value > 0) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // Ignore.
            }
        }
        return null;
    }

    private static Source resolveSource(AnyContent content, ReportSpecs specs) {
        String value = content.getValue();
        if (StringUtils.isBlank(value) || content.getEmbeddingMethod() == ValueEmbeddingEnumeration.URI) {
            return null;
        }
        if (isReference(value)) {
            if (specs.getFileReferenceResolver() == null) {
                return null;
            }
            Path file = specs.getFileReferenceResolver().resolve(value);
            return (file != null && Files.isRegularFile(file)) ? new Source(file, null) : null;
        }
        if (content.getEmbeddingMethod() == ValueEmbeddingEnumeration.BASE_64) {
            String base64 = value;
            if (base64.startsWith("data:")) {
                int index = base64.indexOf("base64,");
                if (index < 0) {
                    return null;
                }
                base64 = base64.substring(index + "base64,".length());
            }
            if ((long) base64.length() * 3 / 4 > MAX_SOURCE_BYTES) {
                return null;
            }
            return new Source(null, Base64.getMimeDecoder().decode(base64));
        } else {
            if (value.length() > MAX_TEXT_BYTES) {
                value = value.substring(0, MAX_TEXT_BYTES);
            }
            return new Source(null, value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static boolean isReference(String value) {
        return (value.startsWith("___[[") && value.endsWith("]]___")) || (value.startsWith("[") && value.endsWith("]"));
    }

    private static RenderedImage renderImage(Source source, Integer authorMaxWidth, Integer authorMaxHeight, ReportSpecs specs) throws IOException {
        if (specs.getTempFolderPath() == null) {
            // The prepared image needs to be stored.
            return null;
        }
        try (ImageInputStream input = source.openImage()) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase();
                if (!SUPPORTED_IMAGE_FORMATS.contains(format)) {
                    return null;
                }
                reader.setInput(input, true, true);
                int sourceWidth = reader.getWidth(0);
                int sourceHeight = reader.getHeight(0);
                if (sourceWidth <= 0 || sourceHeight <= 0 || (long) sourceWidth * sourceHeight > MAX_SOURCE_PIXELS) {
                    LOG.warn("Not displaying inline an image of {}x{} pixels (over the limit)", sourceWidth, sourceHeight);
                    return null;
                }
                // The display size: the platform maximum, reduced (never increased) by the author's bounds.
                int maxWidth = authorMaxWidth == null ? MAX_DISPLAY_WIDTH : Math.min(authorMaxWidth, MAX_DISPLAY_WIDTH);
                int maxHeight = authorMaxHeight == null ? MAX_DISPLAY_HEIGHT : Math.min(authorMaxHeight, MAX_DISPLAY_HEIGHT);
                double scale = Math.min(1.0, Math.min((double) maxWidth / sourceWidth, (double) maxHeight / sourceHeight));
                int displayWidth = Math.max(1, (int) Math.round(sourceWidth * scale));
                int displayHeight = Math.max(1, (int) Math.round(sourceHeight * scale));
                // Decode at up to twice the display size (sub-sampling while reading keeps memory use low).
                int subsampling = Math.max(1, Math.min(sourceWidth / (2 * displayWidth), sourceHeight / (2 * displayHeight)));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(subsampling, subsampling, 0, 0);
                BufferedImage decoded = reader.read(0, param);
                boolean jpeg = "jpeg".equals(format);
                int targetWidth = Math.min(decoded.getWidth(), Math.max(1, displayWidth * 2));
                int targetHeight = Math.min(decoded.getHeight(), Math.max(1, displayHeight * 2));
                BufferedImage target = new BufferedImage(targetWidth, targetHeight, jpeg ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = target.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                    if (jpeg) {
                        g.setColor(Color.WHITE);
                        g.fillRect(0, 0, targetWidth, targetHeight);
                    }
                    g.drawImage(decoded, 0, 0, targetWidth, targetHeight, null);
                } finally {
                    g.dispose();
                }
                Path file = specs.createTemporaryFile(jpeg ? ".jpg" : ".png");
                write(target, jpeg, file);
                return new RenderedImage(file, displayWidth, displayHeight);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void write(BufferedImage image, boolean jpeg, Path file) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName(jpeg ? "jpeg" : "png").next();
        try (var output = new FileImageOutputStream(file.toFile())) {
            writer.setOutput(output);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (jpeg) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.85f);
            }
            writer.write(null, new IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
    }

    private static String decode(byte[] bytes, Charset charset, boolean complete) {
        var decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        var in = ByteBuffer.wrap(bytes);
        var out = CharBuffer.allocate(bytes.length + 1);
        // When only the beginning of the content was read, its end may cut a character: this is not an error.
        CoderResult result = decoder.decode(in, out, complete);
        if (result.isError()) {
            return null;
        }
        if (complete) {
            result = decoder.flush(out);
            if (result.isError()) {
                return null;
            }
        }
        out.flip();
        return out.toString();
    }

    private static String renderText(Source source, String encoding, boolean html, Integer authorMaxRows) throws IOException {
        Charset charset = StandardCharsets.UTF_8;
        if (StringUtils.isNotBlank(encoding)) {
            try {
                charset = Charset.forName(encoding.trim());
            } catch (Exception e) {
                // Use UTF-8.
            }
        }
        boolean truncated = source.size() > MAX_TEXT_BYTES;
        String text = decode(source.readBeginning(MAX_TEXT_BYTES), charset, !truncated);
        if (text == null) {
            return null;
        }
        // The UTF-8 decoder keeps a byte order mark at the start of the content: it is not part of the text.
        if (!text.isEmpty() && text.charAt(0) == BYTE_ORDER_MARK) {
            text = text.substring(1);
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') {
                // Binary content.
                return null;
            }
        }
        if (looksLikeSvg(text)) {
            return null;
        }
        if (html) {
            // Markup cannot be cut safely: it is either displayed in full or not at all.
            return (truncated || text.length() > MAX_CHARS) ? null : text;
        }
        if (text.length() > MAX_CHARS) {
            int end = MAX_CHARS;
            if (Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            text = text.substring(0, end);
            truncated = true;
        }
        int maxRows = authorMaxRows == null ? DEFAULT_ROWS : Math.min(authorMaxRows, MAX_ROWS);
        List<String> lines = new ArrayList<>();
        int rows = 0;
        for (String line : (Iterable<String>) text.lines()::iterator) {
            int columns = columnsOf(line, Integer.MAX_VALUE);
            int lineRows = Math.max(1, (columns + ROW_COLUMNS - 1) / ROW_COLUMNS);
            if (rows + lineRows <= maxRows) {
                lines.add(line);
                rows += lineRows;
            } else {
                int remainingRows = maxRows - rows;
                if (remainingRows > 0) {
                    // Keep the part of the line that fits in the remaining rows.
                    lines.add(line.substring(0, charsWithin(line, remainingRows * ROW_COLUMNS)));
                }
                truncated = true;
                break;
            }
        }
        if (truncated) {
            lines.add(TRUNCATION_MARKER);
        }
        return String.join("\n", lines);
    }

    /**
     * @return The number of columns taken by the line, up to the given limit.
     */
    private static int columnsOf(String line, int limit) {
        int columns = 0;
        for (int i = 0; i < line.length() && columns < limit; i++) {
            columns += line.charAt(i) == '\t' ? TAB_COLUMNS : 1;
        }
        return columns;
    }

    /**
     * @return The number of leading characters of the line that fit in the given number of columns.
     */
    private static int charsWithin(String line, int columns) {
        int used = 0;
        int i = 0;
        while (i < line.length()) {
            int width = line.charAt(i) == '\t' ? TAB_COLUMNS : 1;
            if (used + width > columns) {
                break;
            }
            used += width;
            i++;
        }
        if (i > 0 && i < line.length() && Character.isHighSurrogate(line.charAt(i - 1))) {
            i--;
        }
        return i;
    }

    private static boolean looksLikeSvg(String text) {
        String start = text.substring(0, Math.min(text.length(), 2048)).toLowerCase();
        return start.contains("<svg");
    }

}
