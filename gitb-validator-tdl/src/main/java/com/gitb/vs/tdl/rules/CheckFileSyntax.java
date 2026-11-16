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

package com.gitb.vs.tdl.rules;

import com.gitb.utils.XMLUtils;
import com.gitb.vs.tdl.Context;
import com.gitb.vs.tdl.ErrorCode;
import com.gitb.vs.tdl.ValidationReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.stream.XMLStreamException;
import javax.xml.transform.stream.StreamSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class CheckFileSyntax extends AbstractCheck {

    private static final Logger LOG = LoggerFactory.getLogger(CheckFileSyntax.class);

    @Override
    public void doCheck(Context context, ValidationReport report) {
        ErrorHandler handler = new ErrorHandler(report, context);
        // The identifiers come from the root elements, read when the files were scanned (the schema makes them mandatory).
        Map<Path, String> testSuites = new LinkedHashMap<>();
        context.getTestSuitePaths().forEach((id, paths) -> paths.forEach(path -> testSuites.put(path, id)));
        Map<Path, String> testCases = new LinkedHashMap<>();
        context.getTestCasePaths().forEach((id, paths) -> paths.forEach(path -> testCases.put(path, id)));
        checkFileSyntax(context, handler, testSuites, ResourceType.TEST_SUITE);
        checkFileSyntax(context, handler, testCases, ResourceType.TEST_CASE);
        checkFileSyntax(context, handler, context.getScriptletIds(), ResourceType.SCRIPTLET);
    }

    private void checkFileSyntax(Context context, ErrorHandler handler, Map<Path, String> idsByPath, ResourceType resourceType) {
        for (Map.Entry<Path, String> entry : idsByPath.entrySet()) {
            handler.setCurrentPath(entry.getKey(), resourceType);
            if (isValid(context, handler, entry.getKey())) {
                if (resourceType == ResourceType.TEST_CASE) {
                    context.addValidTestCaseId(entry.getValue());
                } else if (resourceType == ResourceType.SCRIPTLET) {
                    context.addValidScriptletId(entry.getValue());
                }
            }
        }
    }

    /**
     * Validate a file against the TDL schema, reporting the findings (in the report's language) through the handler.
     *
     * @return true if the file is valid (warnings are accepted); false if the first error stopped the check.
     */
    private boolean isValid(Context context, ErrorHandler handler, Path path) {
        try (InputStream is = Files.newInputStream(path)) {
            XMLUtils.validateAgainstSchema(new StreamSource(is), context.getTDLSchema(), handler, null, handler.getReport().getLocale());
            return true;
        } catch (SAXException e) {
            // The handler already reported the finding and stopped the validation.
            return false;
        } catch (XMLStreamException e) {
            LOG.warn("Unexpected error while checking file syntax", e);
            return false;
        } catch (IOException e) {
            throw new IllegalStateException("Error while looking up test suite resource", e);
        }
    }

    static class ErrorHandler implements org.xml.sax.ErrorHandler {

        private final ValidationReport report;
        private final Context context;
        private Path currentPath;
        private ErrorCode errorCodeToUse;

        ErrorHandler(ValidationReport report, Context context) {
            this.report = report;
            this.context = context;
        }

        ValidationReport getReport() {
            return report;
        }

        void setCurrentPath(Path currentPath, ResourceType resourceType) {
            this.currentPath = currentPath;
            switch (resourceType) {
                case TEST_SUITE -> errorCodeToUse = ErrorCode.INVALID_TEST_SUITE_SYNTAX;
                case TEST_CASE -> errorCodeToUse = ErrorCode.INVALID_TEST_CASE_SYNTAX;
                case SCRIPTLET -> errorCodeToUse = ErrorCode.INVALID_SCRIPTLET_SYNTAX;
                default -> throw new IllegalStateException("Unknown resource type [" + resourceType + "]");
            }
        }

        private void addItem(SAXParseException exception) {
            report.addItem(errorCodeToUse, context.getTestSuiteRootPath().relativize(currentPath).toString(), exception.getMessage());
        }

        @Override
        public void warning(SAXParseException exception) {
            // Report and continue.
            addItem(exception);
        }

        @Override
        public void error(SAXParseException exception) throws SAXParseException {
            // Report and stop processing the file.
            addItem(exception);
            throw exception;
        }

        @Override
        public void fatalError(SAXParseException exception) throws SAXParseException {
            addItem(exception);
            throw exception;
        }
    }

    enum ResourceType {
        TEST_SUITE, TEST_CASE, SCRIPTLET
    }
}
