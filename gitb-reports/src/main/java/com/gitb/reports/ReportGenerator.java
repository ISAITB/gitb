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
import com.gitb.reports.dto.ConformanceOverview;
import com.gitb.reports.dto.ConformanceStatementDocumentation;
import com.gitb.reports.dto.ConformanceStatementOverview;
import com.gitb.reports.dto.TestCaseOverview;
import com.gitb.reports.dto.tar.ContextItem;
import com.gitb.reports.dto.tar.Report;
import com.gitb.reports.dto.tar.ReportItem;
import com.gitb.reports.extensions.EscapeHtml;
import com.gitb.reports.extensions.NoWrapPrinter;
import com.gitb.reports.extensions.PrintResult;
import com.gitb.reports.extensions.TestCoverageBlock;
import com.gitb.reports.extensions.Translate;
import com.gitb.tbs.TestStepStatus;
import com.gitb.tr.*;
import com.openhtmltopdf.extend.FSCacheEx;
import com.openhtmltopdf.extend.FSCacheValue;
import com.openhtmltopdf.extend.impl.FSDefaultCacheStore;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.slf4j.Slf4jLogger;
import com.openhtmltopdf.svgsupport.BatikSVGDrawer;
import com.openhtmltopdf.swing.NaiveUserAgent;
import com.openhtmltopdf.util.XRLog;
import freemarker.cache.ClassTemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;
import freemarker.template.TemplateMethodModelEx;
import jakarta.xml.bind.*;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.transform.stream.StreamSource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class ReportGenerator {

    static {
        // Use SLF4J logging.
        XRLog.setLoggerImpl(new Slf4jLogger());
    }

    private static final Logger LOG = LoggerFactory.getLogger(ReportGenerator.class);
    private static final ReportGenerator INSTANCE = new ReportGenerator();
    private static final String PAGE_BREAK_PLACEHOLDER = "$PAGE_BREAK";
    private static final String REPORT_MESSAGE_SELECTOR = "div.report-message";
    private final JAXBContext jaxbContext;
    private final Map<String, Template> templateCache;
    private final Map<String, TemplateMethodModelEx> extensionFunctions;
    private final FSCacheEx<String, FSCacheValue> fontCache = new FSDefaultCacheStore();

    private ReportGenerator() {
        templateCache = new ConcurrentHashMap<>();
        try {
            jaxbContext = JAXBContext.newInstance(
                    TAR.class,
                    TestCaseOverviewReportType.class,
                    TestCaseReportType.class,
                    TestStepStatus.class,
                    ConformanceStatementDocumentationReportType.class);
        } catch (JAXBException e) {
            throw new IllegalStateException("Error initialising report generator", e);
        }
        extensionFunctions = Map.of(
            "escape", new EscapeHtml(),
            "trim", new NoWrapPrinter(),
            "coverageBlock", new TestCoverageBlock()
        );
    }

    public static ReportGenerator getInstance() {
        return INSTANCE;
    }

    private Template getTemplate(String reportPath) {
        return templateCache.computeIfAbsent(reportPath, path -> {
            var configuration = new Configuration(Configuration.VERSION_2_3_32);
            configuration.setTemplateLoader(new ClassTemplateLoader(ReportGenerator.class, "/"));
            Template template;
            try {
                template = configuration.getTemplate(path);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to load report template ["+path+"]", e);
            }
            return template;
        });
    }

    private boolean hasPageBreakPlaceholder(Boolean includeMessage, String message) {
        return Boolean.TRUE.equals(includeMessage) && message != null && message.contains(PAGE_BREAK_PLACEHOLDER);
    }

    /**
     * Resolves "$PAGE_BREAK" placeholder tokens found within the custom report message block(s) (marked with the
     * "report-message" CSS class in the certificate templates) into CSS page breaks:
     * - If an element follows the placeholder (within the message), "page-break-before: always;" is applied to it.
     * - If the placeholder is trailing (nothing follows it within the message), "page-break-after: always;" is
     *   applied to the message container itself, so that the report content following the message starts on a new page.
     * The placeholder text (and its surrounding whitespace) is removed in all cases.
     */
    private void processPageBreaks(Document doc) {
        for (Element container : doc.select(REPORT_MESSAGE_SELECTOR)) {
            processPageBreaksInContainer(container);
        }
    }

    private void processPageBreaksInContainer(Element container) {
        TextNode targetNode;
        while ((targetNode = findTextNodeWithPlaceholder(container)) != null) {
            Element anchor = (parentOf(targetNode) instanceof Element parentElement) ? parentElement : container;
            String updatedText = targetNode.getWholeText().replaceAll("\\s*\\Q"+PAGE_BREAK_PLACEHOLDER+"\\E\\s*", " ").trim();
            if (updatedText.isEmpty()) {
                targetNode.remove();
            } else {
                targetNode.text(updatedText);
            }
            // Determine the next element to break before, scoped to the message container's own content.
            Element nextElement = findNextElementWithin(anchor, container);
            if (anchor != container && isEffectivelyEmpty(anchor)) {
                // The placeholder was on its own line/block - drop the now-empty wrapper.
                anchor.remove();
            }
            if (nextElement != null) {
                addPageBreakStyle(nextElement, "page-break-before");
            } else if (!isEffectivelyEmpty(container)) {
                addPageBreakStyle(container, "page-break-after");
            }
        }
    }

    private TextNode findTextNodeWithPlaceholder(Element root) {
        for (var child : root.childNodes()) {
            if (child instanceof TextNode textNode) {
                if (textNode.getWholeText().contains(PAGE_BREAK_PLACEHOLDER)) {
                    return textNode;
                }
            } else if (child instanceof Element childElement) {
                TextNode found = findTextNodeWithPlaceholder(childElement);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private Element findNextElementWithin(Element anchor, Element container) {
        Element current = anchor;
        while (current != null && current != container) {
            Element sibling = current.nextElementSibling();
            if (sibling != null) {
                return sibling;
            }
            current = (parentOf(current) instanceof Element parentElement) ? parentElement : null;
        }
        return null;
    }

    /**
     * Equivalent to node.parent(), but resolved through the base org.jsoup.nodes.Node#parent() (which always
     * returns Node) rather than through the Element/LeafNode-level overrides that (depending on the jsoup version)
     * covariantly narrow the return type to Element. Binding to those overrides at compile time can otherwise
     * produce a NoSuchMethodError if the runtime classpath resolves an older jsoup jar without the narrower override.
     */
    private org.jsoup.nodes.Node parentOf(org.jsoup.nodes.Node node) {
        return node.parent();
    }

    private boolean isEffectivelyEmpty(Element element) {
        return element.text().trim().isEmpty() && element.children().isEmpty();
    }

    private void addPageBreakStyle(Element element, String property) {
        String existingStyle = element.attr("style").trim();
        if (existingStyle.contains(property)) {
            return;
        }
        StringBuilder styleBuilder = new StringBuilder(existingStyle);
        if (!styleBuilder.isEmpty() && styleBuilder.charAt(styleBuilder.length() - 1) != ';') {
            styleBuilder.append(';');
        }
        if (!styleBuilder.isEmpty()) {
            styleBuilder.append(' ');
        }
        styleBuilder.append(property).append(": always;");
        element.attr("style", styleBuilder.toString());
    }

    private void loadFonts(PdfRendererBuilder builder) {
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSans.ttf"), "FreeSans", 400, BaseRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSansBold.ttf"), "FreeSans", 700, BaseRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSansOblique.ttf"), "FreeSans", 400, BaseRendererBuilder.FontStyle.ITALIC, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSansOblique.ttf"), "FreeSans", 400, BaseRendererBuilder.FontStyle.OBLIQUE, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSansBoldOblique.ttf"), "FreeSans", 700, BaseRendererBuilder.FontStyle.ITALIC, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeSans/FreeSansBoldOblique.ttf"), "FreeSans", 700, BaseRendererBuilder.FontStyle.OBLIQUE, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMono.ttf"), "FreeMono", 400, BaseRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMonoBold.ttf"), "FreeMono", 700, BaseRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMonoOblique.ttf"), "FreeMono", 400, BaseRendererBuilder.FontStyle.ITALIC, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMonoOblique.ttf"), "FreeMono", 400, BaseRendererBuilder.FontStyle.OBLIQUE, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMonoBoldOblique.ttf"), "FreeMono", 700, BaseRendererBuilder.FontStyle.ITALIC, true);
        builder.useFont(() -> Thread.currentThread().getContextClassLoader().getResourceAsStream("fonts/FreeMono/FreeMonoBoldOblique.ttf"), "FreeMono", 700, BaseRendererBuilder.FontStyle.OBLIQUE, true);
    }

    public void writeClasspathReport(String reportPath, Map<String, Object> parameters, OutputStream outputStream, ReportSpecs specs) {
        writeClasspathReport(reportPath, parameters, outputStream, specs, false);
    }

    private void writeClasspathReport(String reportPath, Map<String, Object> parameters, OutputStream outputStream, ReportSpecs specs, boolean applyPageBreaks) {
        ReportSpecs specsToUse = Objects.requireNonNullElseGet(specs, ReportSpecs::build);
        // Add custom extension functions.
        parameters = Objects.requireNonNullElse(parameters, new HashMap<>());
        parameters.putAll(extensionFunctions);
        // Add the functions that depend on the report's language.
        parameters.put("t", new Translate(specsToUse.getTranslator()));
        parameters.put("tRaw", new Translate(specsToUse.getTranslator(), false));
        parameters.put("printResult", new PrintResult(specsToUse.getTranslator()));
        // Generate HTML report.
        File tempHtmlFile = null;
        String tempHtmlString = null;
        try {
            if (specsToUse.getTempFolderPath() == null) {
                try (var writer = new StringWriter()) {
                    getTemplate(reportPath).process(parameters, writer);
                    writer.flush();
                    tempHtmlString = writer.toString();
                }
                if (LOG.isDebugEnabled()) {
                    LOG.debug("### Report HTML - START ###\n\n{}\n\n### Report HTML - END ###", tempHtmlString);
                }
            } else {
                Files.createDirectories(specsToUse.getTempFolderPath());
                tempHtmlFile = Path.of(specsToUse.getTempFolderPath().toString(), UUID.randomUUID().toString()).toFile();
                try (var writer = new FileWriter(tempHtmlFile, StandardCharsets.UTF_8)) {
                    getTemplate(reportPath).process(parameters, writer);
                    writer.flush();
                }
            }
            // Convert to PDF.
            var builder = new PdfRendererBuilder();
            builder.useSVGDrawer(new BatikSVGDrawer());
            builder.useCacheStore(PdfRendererBuilder.CacheStore.PDF_FONT_METRICS, fontCache);
            loadFonts(builder);
            builder.useUriResolver(new NaiveUserAgent.DefaultUriResolver() {
                @Override
                public String resolveURI(String baseUri, String uri) {
                    if (uri.startsWith("classpath:")) {
                        // A predefined image.
                        return Objects.requireNonNull(Thread.currentThread().getContextClassLoader().getResource(Strings.CS.removeStart(uri, "classpath:"))).toString();
                    } else if (specsToUse.getResourceResolver() != null) {
                        // Check if this is a community-specific resource.
                        String resolvedResource = specsToUse.getResourceResolver().apply(uri);
                        if (resolvedResource != null) {
                            return resolvedResource;
                        }
                        // Not a community resource: let the default resolver try. It returns null (which the renderer
                        // handles by skipping the resource) if the URI cannot be resolved, so null must not be rejected here.
                        return super.resolveURI(baseUri, uri);
                    }
                    return super.resolveURI(baseUri, uri);
                }
            });

            var doc = (tempHtmlFile != null)
                    ? Jsoup.parse(tempHtmlFile, StandardCharsets.UTF_8.name())
                    : Jsoup.parse(tempHtmlString);
            if (applyPageBreaks) {
                processPageBreaks(doc);
            }
            builder.withW3cDocument(new W3CDom().fromJsoup(doc), "reports");

            builder.toStream(outputStream);
            builder.run();
        } catch (IOException | TemplateException e) {
            throw new IllegalStateException("Error while generating report for template ["+reportPath+"]", e);
        } finally {
            if (tempHtmlFile != null) {
                FileUtils.deleteQuietly(tempHtmlFile);
            }
            // The files prepared for the report (e.g. images displayed inline) are no longer needed.
            specsToUse.deleteTemporaryFiles();
        }
    }

    public void writeTestStepStatusReport(InputStream inputStream, String title, OutputStream outputStream, ReportSpecs specs) {
        try {
            Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();
            JAXBElement<TestStepStatus> stepStatus = unmarshaller.unmarshal(new StreamSource(inputStream), TestStepStatus.class);
            writeTestStepStatusReport(stepStatus.getValue(), title, outputStream, specs);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeTestStepStatusXmlReport(InputStream inputStream, OutputStream outputStream, boolean addContext) {
        writeTestStepStatusXmlReport(inputStream, outputStream, addContext, null);
    }

    /**
     * Write the XML report of a test step.
     *
     * @param language The language of the report's content (recorded as the xml:lang attribute of the report). Ignored if null.
     */
    public void writeTestStepStatusXmlReport(InputStream inputStream, OutputStream outputStream, boolean addContext, String language) {
        try {
            Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();
            JAXBElement<TestStepStatus> stepStatus = unmarshaller.unmarshal(new StreamSource(inputStream), TestStepStatus.class);
            if (!addContext && stepStatus.getValue().getReport() instanceof TAR tarReport) {
                tarReport.setContext(null);
            }
            if (language != null && stepStatus.getValue().getReport() != null) {
                stepStatus.getValue().getReport().setLang(language);
            }
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            marshaller.marshal(new ObjectFactory().createTestStepReport(stepStatus.getValue().getReport()), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeTestStepStatusXmlReport(TAR report, OutputStream outputStream, boolean addContext) {
        writeTestStepStatusXmlReport(report, outputStream, addContext, null);
    }

    /**
     * Write the XML report of a test step.
     *
     * @param language The language of the report's content (recorded as the xml:lang attribute of the report). Ignored if null.
     */
    public void writeTestStepStatusXmlReport(TAR report, OutputStream outputStream, boolean addContext, String language) {
        try {
            if (!addContext) {
                report.setContext(null);
            }
            if (language != null) {
                report.setLang(language);
            }
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            marshaller.marshal(new ObjectFactory().createTestStepReport(report), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeTestStepStatusReport(TestStepStatus statusReport, String title, OutputStream outputStream, ReportSpecs specs) {
        if (statusReport.getReport() instanceof TAR) {
            writeTARReport((TAR)statusReport.getReport(), title, outputStream, specs);
        }
    }

    public void writeTARReport(TAR reportType, String title, OutputStream outputStream, ReportSpecs specs) {
        writeTestStepReport(reportType, title, outputStream, specs);
    }

    public void writeTARReport(InputStream inputStream, String title, OutputStream outputStream, ReportSpecs specs) {
        try {
            Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();
            JAXBElement<TAR> tar = unmarshaller.unmarshal(new StreamSource(inputStream), TAR.class);
            writeTARReport(tar.getValue(), title, outputStream, specs);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeTestStepReport(TestStepReportType reportType, String title, OutputStream outputStream, ReportSpecs specs) {
        try {
            Report report = fromTestStepReportType(reportType, title, specs);
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("title", report.getTitle());
            parameters.put("reportDate", report.getReportDate());
            parameters.put("reportResult", report.getReportResult());
            parameters.put("errorCount", report.getErrorCount());
            parameters.put("warningCount", report.getWarningCount());
            parameters.put("messageCount", report.getMessageCount());
            if (report.getReportItems() != null && !report.getReportItems().isEmpty()) {
                parameters.put("reportItems", report.getReportItems());
            }
            if (report.getContextItems() != null && !report.getContextItems().isEmpty()) {
                parameters.put("contextItems", report.getContextItems());
            }
            writeClasspathReport("reports/TAR.ftl", parameters, outputStream, specs);
        } catch (Exception e) {
            throw new IllegalStateException("Error while creating test step report", e);
        }
    }

    public <T extends TestStepReportType> Report fromTestStepStatus(InputStream inStream, String title, ReportSpecs specs) {
        try {
            Unmarshaller unmarshaller = jaxbContext.createUnmarshaller();
            JAXBElement<TestStepStatus> testStepStatus = unmarshaller.unmarshal(new StreamSource(inStream), TestStepStatus.class);
            return fromTestStepReportType(testStepStatus.getValue().getReport(), title, specs);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String text(ReportSpecs specs, String key) {
        return Translate.translate(specs.getTranslator(), key, Map.of());
    }

    private String contextValueAsString(String value, ReportSpecs specs) {
        if (Strings.CS.startsWith(value, "___[[") && Strings.CS.endsWith(value, "]]___")) {
            // This is a pointer to a large file.
            value = text(specs, "report.common.fileContent");
        }
        return value;
    }

    private boolean isResolvedFileReference(String value) {
        // A value already resolved to a display-friendly file reference (e.g. "[1_1.pdf]") by the caller
        // (see the test session data export in gitb-ui), rather than genuine base64 content. Valid base64
        // never contains '[' or ']', so this is an unambiguous, cheap check to make before any decode attempt.
        return Strings.CS.startsWith(value, "[") && Strings.CS.endsWith(value, "]");
    }

    private ContextItem toContextItem(AnyContent content, ReportSpecs specs) {
        ContextItem item = null;
        if (content != null && content.isForDisplay()) {
            if (content.getItem().isEmpty()) {
                Map<String,String> metadata = Optional.ofNullable(content.getMetadata())
                        .map(tokens -> StringUtils.split(tokens, ';'))
                        .map(tokens -> Arrays.stream(tokens)
                                .map(token -> StringUtils.split(token, '='))
                                .collect(Collectors.toMap(pair -> pair[0].trim(), pair -> pair[1].trim())))
                        .orElse(null);
                String value = null;
                boolean isEscapedHtml = isEscapedHtml(content, metadata);
                if (metadata != null && "true".equals(metadata.get(PropertyConstants.REPORT_METADATA_REPORT_INLINE)) && StringUtils.isNotBlank(content.getValue())) {
                    // The test author asked for the content to be displayed inline (if this is not possible the regular rendering applies).
                    var inlineItem = InlineContentRenderer.render(content, metadata, metadata.get(PropertyConstants.REPORT_METADATA_LEVEL), isEscapedHtml, specs);
                    if (inlineItem != null) {
                        return inlineItem;
                    }
                }
                if (StringUtils.isNotBlank(content.getValue())) {
                    if (content.getEmbeddingMethod() == ValueEmbeddingEnumeration.URI) {
                        value = "["+content.getValue()+"]";
                    } else if (content.getEmbeddingMethod() == ValueEmbeddingEnumeration.BASE_64) {
                        if (isResolvedFileReference(content.getValue())) {
                            value = content.getValue();
                        } else if (content.getMimeType() != null && specs.getMimeTypesToConvertToStrings().contains(content.getMimeType())) {
                            value = contextValueAsString(new String(Base64.getDecoder().decode(content.getValue())), specs);
                        } else {
                            value = text(specs, "report.common.fileContent");
                        }
                    } else {
                        value = contextValueAsString(content.getValue(), specs);
                    }
                    if (truncationNeeded(value, specs)) {
                        if (isEscapedHtml) {
                            value = text(specs, "report.common.htmlContent");
                        } else {
                            value = truncate(value, specs);
                        }
                    }
                }
                String level = metadata != null ? metadata.get(PropertyConstants.REPORT_METADATA_LEVEL) : null;
                item = new ContextItem(StringUtils.defaultString(content.getName()), value, level, isEscapedHtml);
            } else {
                var children = content.getItem().stream()
                        .filter(AnyContent::isForDisplay)
                        .map((childItem) -> toContextItem(childItem, specs))
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList());
                if (!children.isEmpty()) {
                    item = new ContextItem(StringUtils.defaultString(content.getName()), children);
                }

            }
        }
        return item;
    }

    private boolean isEscapedHtml(AnyContent content, Map<String, String> metadata) {
        return content.getMimeType() != null && metadata != null
                && Objects.equals(metadata.get(PropertyConstants.REPORT_METADATA_SANITIZED), "true")
                && content.getMimeType().startsWith("text/html");
    }

    private boolean truncationNeeded(String value, ReportSpecs specs) {
        return specs.getContextItemTruncateLimit() > 0 && value.length() > specs.getContextItemTruncateLimit();
    }

    private String truncate(String value, ReportSpecs specs) {
        var truncatedValue = StringUtils.truncate(value, specs.getContextItemTruncateLimit());
        if (value.length() > truncatedValue.length()) {
            truncatedValue += " [...]";
        }
        return truncatedValue;
    }

    private void addContextItems(TAR report, List<ContextItem> items, ReportSpecs specs) {
        var contextItem = toContextItem(report.getContext(), specs);
        if (contextItem != null && contextItem.getItems() != null) {
            items.addAll(contextItem.getItems());
        }
    }

    public <T extends TestStepReportType> Report fromTestStepReportType(T reportType, String title, ReportSpecs specs) {
        specs = Objects.requireNonNullElseGet(specs, ReportSpecs::build);
        Report report = new Report();
        if (reportType.getDate() != null) {
            report.setReportDate(specs.getDateTimeFormatter().format(reportType.getDate().toGregorianCalendar().toInstant()));
        }
        report.setReportResult(reportType.getResult().value());
        report.setTitle(title != null ? title : text(specs, "report.step.defaultTitle"));
        if (reportType instanceof TAR tarReport) {
            if (specs.isIncludeContextItems()) {
                addContextItems(tarReport, report.getContextItems(), specs);
            }
            if (tarReport.getReports() != null && tarReport.getReports().getInfoOrWarningOrError() != null) {
                int errors = 0;
                int warnings = 0;
                int messages = 0;
                for (JAXBElement<TestAssertionReportType> element : tarReport.getReports().getInfoOrWarningOrError()) {
                    if (element.getValue() instanceof BAR tarItem) {
                        ReportItem reportItem = new ReportItem();
                        reportItem.setLevel(element.getName().getLocalPart());
                        if ("error".equalsIgnoreCase(reportItem.getLevel())) {
                            errors += 1;
                        } else if ("warning".equalsIgnoreCase(reportItem.getLevel())) {
                            warnings += 1;
                        } else {
                            messages += 1;
                        }
                        reportItem.setDescription(StringUtils.defaultIfBlank(tarItem.getDescription(), "-"));
                        reportItem.setTest(StringUtils.trimToNull(tarItem.getTest()));
                        reportItem.setLocation(StringUtils.trimToNull(tarItem.getLocation()));
                        report.getReportItems().add(reportItem);
                    }
                }
                report.setErrorCount(errors);
                report.setWarningCount(warnings);
                report.setMessageCount(messages);
            }
        }
        if (report.getReportItems().isEmpty()) {
            report.setReportItems(null);
        }
        if (report.getContextItems().isEmpty()) {
            report.setContextItems(null);
        }
        return report;
    }

    public void writeConformanceOverviewReport(ConformanceOverview overview, OutputStream outputStream, ReportSpecs specs) {
        if (overview.getReportDate() == null) {
            overview.setReportDate(specs.getDateTimeFormatter().format(Instant.now()));
        }
        try {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("data", overview);
            writeClasspathReport("reports/ConformanceOverview.ftl", parameters, outputStream, specs, hasPageBreakPlaceholder(overview.getIncludeMessage(), overview.getMessage()));
        } catch (Exception e) {
            throw new IllegalStateException("Unexpected error while generating report", e);
        }
    }

    public void writeConformanceStatementOverviewReport(ConformanceStatementOverview overview, OutputStream outputStream, ReportSpecs specs) {
        if (overview.getReportDate() == null) {
            overview.setReportDate(specs.getDateTimeFormatter().format(Instant.now()));
        }
        try {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("data", overview);
            writeClasspathReport("reports/ConformanceStatementOverview.ftl", parameters, outputStream, specs, hasPageBreakPlaceholder(overview.getIncludeMessage(), overview.getMessage()));
        } catch (Exception e) {
            throw new IllegalStateException("Unexpected error while generating report", e);
        }
    }

    public void writeConformanceStatementDocumentationReport(ConformanceStatementDocumentation data, OutputStream outputStream, ReportSpecs specs) {
        if (data.getReportDate() == null) {
            data.setReportDate(specs.getDateTimeFormatter().format(Instant.now()));
        }
        if (data.getIncludeTestCaseDocumentation()) {
            // Force the includeTestCaseDocumentation flag is no test suite has documentation (to avoid an empty heading).
            boolean hasAnyTestCaseDocumentation = false;
            if (data.getTestSuites() != null) {
                hasAnyTestCaseDocumentation = data.getTestSuites().stream()
                        .filter(ts -> ts.getTestCases() != null)
                        .flatMap(ts -> ts.getTestCases().stream())
                        .anyMatch(tc -> tc.getDocumentation() != null && !tc.getDocumentation().isBlank());
            }
            if (!hasAnyTestCaseDocumentation) data.setIncludeTestCaseDocumentation(false);
        }
        if (data.getIncludeTestSuiteDocumentation()) {
            // Force the includeTestSuiteDocumentation flag is no test suite has documentation (to avoid an empty heading).
            boolean hasAnyTestSuiteDocumentation = false;
            if (data.getTestSuites() != null) {
                hasAnyTestSuiteDocumentation = data.getTestSuites().stream()
                        .anyMatch(ts -> ts.getDocumentation() != null && !ts.getDocumentation().isBlank());
            }
            if (!hasAnyTestSuiteDocumentation) data.setIncludeTestSuiteDocumentation(false);
        }
        try {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("data", data);
            writeClasspathReport("reports/ConformanceStatementDocumentation.ftl", parameters, outputStream, specs);
        } catch (Exception e) {
            throw new IllegalStateException("Unexpected error while generating report", e);
        }
    }

    public void writeConformanceStatementDocumentationXmlReport(ConformanceStatementDocumentationReportType report, OutputStream outputStream) {
        try {
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            marshaller.marshal(new ObjectFactory().createConformanceStatementDocumentationReport(report), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void emptyTestStepContext(TestCaseOverviewReportType testCaseOverview) {
        if (testCaseOverview != null && testCaseOverview.getSteps() != null) {
            for (TestCaseStepReportType step: testCaseOverview.getSteps().getStep()) {
                if (step.getReport() instanceof TAR) {
                    ((TAR) step.getReport()).setContext(null);
                }
            }
        }
    }

    public void writeTestCaseOverviewXmlReport(TestCaseOverviewReportType testCaseOverview, OutputStream outputStream) {
        writeTestCaseOverviewXmlReport(testCaseOverview, outputStream, false);
    }

    public void writeTestCaseOverviewXmlReport(TestCaseOverviewReportType testCaseOverview, OutputStream outputStream, boolean keepStepContexts) {
        try {
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            if (!keepStepContexts) {
                emptyTestStepContext(testCaseOverview);
            }
            marshaller.marshal(new ObjectFactory().createTestCaseOverviewReport(testCaseOverview), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeConformanceStatementXmlReport(ConformanceStatementReportType report, OutputStream outputStream) {
        try {
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            if (report.getStatement() != null && report.getStatement().getTestDetails() != null && report.getStatement().getTestDetails().getTestCase() != null) {
                for (TestCaseOverviewReportType testCaseOverview: report.getStatement().getTestDetails().getTestCase()) {
                    emptyTestStepContext(testCaseOverview);
                }
            }
            marshaller.marshal(new ObjectFactory().createConformanceStatementReport(report), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeConformanceOverviewXmlReport(ConformanceOverviewReportType report, OutputStream outputStream) {
        try {
            Marshaller marshaller = jaxbContext.createMarshaller();
            marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, Boolean.TRUE);
            marshaller.marshal(new ObjectFactory().createConformanceOverviewReport(report), outputStream);
        } catch(Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeHtmlReport(String documentation, String title, OutputStream outputStream, ReportSpecs specs) {
        try {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("title", title);
            parameters.put("documentation", documentation);
            writeClasspathReport("reports/HtmlReport.ftl", parameters, outputStream, specs);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public void writeTestCaseOverviewReport(TestCaseOverview testCaseOverview, OutputStream outputStream, ReportSpecs specs) {
        try {
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("title", testCaseOverview.getTitle());
            parameters.put("organisation", testCaseOverview.getOrganisation());
            parameters.put("system", testCaseOverview.getSystem());
            parameters.put("testDomain", testCaseOverview.getTestDomain());
            parameters.put("testSpecification", testCaseOverview.getTestSpecification());
            parameters.put("testActor", testCaseOverview.getTestActor());
            parameters.put("reportResult", testCaseOverview.getReportResult());
            if (testCaseOverview.getOutputMessages() != null && !testCaseOverview.getOutputMessages().isEmpty()) {
                parameters.put("outputMessages", testCaseOverview.getOutputMessages());
            }
            parameters.put("startTime", testCaseOverview.getStartTime());
            parameters.put("endTime", testCaseOverview.getEndTime());
            parameters.put("sessionId", testCaseOverview.getSessionId());
            parameters.put("testName", testCaseOverview.getTestName());
            parameters.put("testDescription", testCaseOverview.getTestDescription());
            parameters.put("specReference", testCaseOverview.getSpecReference());
            parameters.put("specDescription", testCaseOverview.getSpecDescription());
            parameters.put("specLink", testCaseOverview.getSpecLink());
            if (specs.isIncludeTestSteps()) {
                parameters.put("steps", testCaseOverview.getSteps());
            }
            parameters.put("labelDomain", testCaseOverview.getLabelDomain());
            parameters.put("labelSpecification", testCaseOverview.getLabelSpecification());
            parameters.put("labelActor", testCaseOverview.getLabelActor());
            parameters.put("labelOrganisation", testCaseOverview.getLabelOrganisation());
            parameters.put("labelSystem", testCaseOverview.getLabelSystem());
            if (specs.isIncludeDocumentation()) {
                parameters.put("documentation", testCaseOverview.getDocumentation());
            }
            if (specs.isIncludeLogs()) {
                parameters.put("logMessages", testCaseOverview.getLogMessages());
            }
            parameters.put("userComment", testCaseOverview.getUserComment());
            parameters.put("adminComment", testCaseOverview.getAdminComment());
            parameters.put("flag", testCaseOverview.getFlag());
            writeClasspathReport("reports/TestCaseOverview.ftl", parameters, outputStream, specs);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

}
