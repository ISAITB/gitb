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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

public class ReportSpecs {

    private Function<String, String> resourceResolver;
    private boolean includeContextItems = true;
    private boolean includeLogs = true;
    private boolean includeDocumentation = true;
    private boolean includeTestSteps = true;
    private int contextItemTruncateLimit = 1000;
    private final Set<String> mimeTypesToConvertToStrings = new HashSet<>();
    private Path tempFolderPath;
    // The timezone to use for dates rendered onto reports. Defaults to the platform (JVM/host) timezone, matching
    // the behaviour to apply when the calling application (e.g. gitb-ui) does not have a configured override.
    private ZoneId zoneId = ZoneId.systemDefault();
    // The date/time format pattern to use for dates rendered onto reports. Defaults to the built-in pattern
    // below, matching the behaviour to apply when the calling application (e.g. gitb-ui) does not have a
    // configured override.
    private String dateTimeFormat = "dd/MM/yyyy HH:mm:ss";
    // Cached, zone-applied formatter matching zoneId/dateTimeFormat above. Lazily (re)built by
    // getDateTimeFormatter() whenever either is set, so repeat report-date formatting calls do not
    // re-parse the pattern each time. DateTimeFormatter is immutable/thread-safe, so caching is safe.
    private DateTimeFormatter dateTimeFormatter;
    // The function that translates the texts of the report (key and parameters to text). The report templates only
    // refer to translation keys, so a translator is needed to present any text. Without one, keys are shown as they are.
    private BiFunction<String, Map<String, Object>, String> translator;

    // Resolves references to content stored outside the report context (needed to display content inline).
    private FileReferenceResolver fileReferenceResolver;
    // The temporary files created while preparing content for the report (e.g. images displayed inline).
    private final List<Path> temporaryFiles = Collections.synchronizedList(new ArrayList<>());

    private ReportSpecs() {}

    /**
     * Creates a new (empty) file in the temporary folder, to be deleted once the report is written (see deleteTemporaryFiles).
     *
     * @return The file, or null if no temporary folder is configured.
     */
    public Path createTemporaryFile(String suffix) throws IOException {
        if (tempFolderPath == null) {
            return null;
        }
        Files.createDirectories(tempFolderPath);
        Path file = Files.createFile(tempFolderPath.resolve(UUID.randomUUID() + suffix));
        temporaryFiles.add(file);
        return file;
    }

    /**
     * Deletes the files created by createTemporaryFile.
     */
    public void deleteTemporaryFiles() {
        synchronized (temporaryFiles) {
            for (Path file : temporaryFiles) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException e) {
                    // The folder is also cleaned up by the calling application.
                }
            }
            temporaryFiles.clear();
        }
    }

    public ReportSpecs withFileReferenceResolver(FileReferenceResolver resolver) {
        this.fileReferenceResolver = resolver;
        return this;
    }

    public FileReferenceResolver getFileReferenceResolver() {
        return fileReferenceResolver;
    }

    public static ReportSpecs build() {
        return new ReportSpecs();
    }

    public ReportSpecs withTempFolder(Path tempFolderPath) {
        this.tempFolderPath = tempFolderPath;
        return this;
    }

    public ReportSpecs withResourceResolver(Function<String, String> resolver) {
        this.resourceResolver = resolver;
        return this;
    }

    public ReportSpecs withContextItems(boolean include) {
        this.includeContextItems = include;
        return this;
    }

    public ReportSpecs withTestSteps(boolean include) {
        this.includeTestSteps = include;
        return this;
    }

    public ReportSpecs withDocumentation(boolean include) {
        this.includeDocumentation = include;
        return this;
    }

    public ReportSpecs withLogs(boolean include) {
        this.includeLogs = include;
        return this;
    }

    public ReportSpecs withContextItemTruncateLimit(int limit) {
        this.contextItemTruncateLimit = limit;
        return this;
    }

    public ReportSpecs withMimeTypesToConvertToStrings(Collection<String> mimeTypes) {
        mimeTypesToConvertToStrings.addAll(mimeTypes);
        return this;
    }

    public ReportSpecs withZone(ZoneId zoneId) {
        this.zoneId = zoneId;
        this.dateTimeFormatter = null;
        return this;
    }

    public ReportSpecs withDateTimeFormat(String dateTimeFormat) {
        this.dateTimeFormat = dateTimeFormat;
        this.dateTimeFormatter = null;
        return this;
    }

    public ReportSpecs withTranslator(BiFunction<String, Map<String, Object>, String> translator) {
        this.translator = translator;
        return this;
    }

    public BiFunction<String, Map<String, Object>, String> getTranslator() {
        return translator;
    }

    public Function<String, String> getResourceResolver() {
        return resourceResolver;
    }

    public boolean isIncludeContextItems() {
        return includeContextItems;
    }

    public boolean isIncludeLogs() {
        return includeLogs;
    }

    public int getContextItemTruncateLimit() {
        return contextItemTruncateLimit;
    }

    public Set<String> getMimeTypesToConvertToStrings() {
        return mimeTypesToConvertToStrings;
    }

    public boolean isIncludeDocumentation() {
        return includeDocumentation;
    }

    public boolean isIncludeTestSteps() {
        return includeTestSteps;
    }

    public Path getTempFolderPath() {
        return tempFolderPath;
    }

    public ZoneId getZone() {
        return zoneId;
    }

    public String getDateTimeFormat() {
        return dateTimeFormat;
    }

    /**
     * A cached DateTimeFormatter for dateTimeFormat/zoneId, (re)built lazily whenever either changes.
     */
    public DateTimeFormatter getDateTimeFormatter() {
        if (dateTimeFormatter == null) {
            dateTimeFormatter = DateTimeFormatter.ofPattern(dateTimeFormat).withZone(zoneId);
        }
        return dateTimeFormatter;
    }
}
