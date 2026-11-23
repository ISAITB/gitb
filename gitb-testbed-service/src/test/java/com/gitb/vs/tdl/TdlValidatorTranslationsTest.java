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

package com.gitb.vs.tdl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests of the TDL validator's support for translation bundles ($TXT references) and of the localisation of its reports.
 * <p>
 * Each test starts from a valid localised test suite (see {@link #validSuite()}) that is changed to provoke one finding,
 * so that every finding has a positive control (the valid suite).
 */
class TdlValidatorTranslationsTest {

    @TempDir
    Path tempDir;

    // ------------------------------------------------------------------------------------------------------------
    // Fixture.

    private static final String TEST_SUITE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <testsuite id="s1" xmlns="http://www.gitb.com/tdl/v1/" xmlns:gitb="http://www.gitb.com/core/v1/">
                <metadata>
                    <gitb:name>$TXT{suite.name}</gitb:name>
                    <gitb:version>1.0</gitb:version>
                </metadata>
                <translations>
                    <bundle name="TXT">i18n/suite.properties</bundle>
                </translations>
                <actors>
                    <gitb:actor id="A" default="true">
                        <gitb:name>Actor</gitb:name>
                    </gitb:actor>
                </actors>
                <testcase id="tc1"/>
            </testsuite>
            """;

    private static final String TEST_CASE = """
            <?xml version="1.0" encoding="UTF-8"?>
            <testcase id="tc1" xmlns="http://www.gitb.com/tdl/v1/" xmlns:gitb="http://www.gitb.com/core/v1/">
                <metadata>
                    <gitb:name>$TXT{tc.name}</gitb:name>
                    <gitb:type>CONFORMANCE</gitb:type>
                    <gitb:version>1.0</gitb:version>
                    <gitb:description>$TXT{tc.desc}</gitb:description>
                    %s
                </metadata>
                <translations>
                    %s
                </translations>
                <actors>
                    <gitb:actor id="A" role="SUT"/>
                </actors>
                %s
                <steps>
                    <group desc="$TXT{tc.log}">
                        <log>$TXT{tc.log}</log>
                    </group>
                    %s
                </steps>
            </testcase>
            """;

    private static final String DEFAULT_TC_BUNDLES = "<bundle name=\"TXT\">i18n/tc1.properties</bundle>";

    private static String testCase(String documentation, String bundles, String variables, String extraSteps) {
        return TEST_CASE.formatted(documentation, bundles, variables, extraSteps);
    }

    private Map<String, String> validSuite() {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("testSuite.xml", TEST_SUITE);
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "", ""));
        files.put("i18n/suite.properties", "suite.name=Suite\nshared.key=Shared\n");
        files.put("i18n/suite_fr.properties", "suite.name=Suite fr\nshared.key=Partagé\n");
        files.put("i18n/tc1.properties", "tc.name=Test case\ntc.desc=Description\ntc.log=Log\n");
        files.put("i18n/tc1_fr.properties", "tc.name=Cas de test\ntc.desc=Description fr\ntc.log=Journal\n");
        return files;
    }

    private static byte[] zip(Map<String, String> files) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var file: files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private ValidationReport validate(Map<String, String> files, Locale locale) throws IOException {
        var config = new ExternalConfiguration();
        config.setAcceptedMimeTypes(Set.of("application/zip"));
        config.setDataTypes(Set.of("string", "object", "number", "boolean", "binary", "schema", "map", "list"));
        config.setContainerDataTypes(Set.of("map", "list"));
        config.setContainedDataTypes(Set.of("string", "object", "number", "boolean", "binary", "schema"));
        if (locale != null) {
            config.setLocale(locale);
        }
        var content = zip(files);
        InputStreamSource source = () -> (InputStream) new ByteArrayInputStream(content);
        return new Validator(tempDir.toString(), config).validate(source);
    }

    private ValidationReport validate(Map<String, String> files) throws IOException {
        return validate(files, null);
    }

    private static List<String> codes(ValidationReport report) {
        return report.getItems().stream().map(ValidationReport.ValidationReportItem::getCode).toList();
    }

    private static ValidationReport.ValidationReportItem item(ValidationReport report, String code) {
        return report.getItems().stream().filter(i -> i.getCode().equals(code)).findFirst().orElseThrow(() -> new AssertionError("No finding " + code + " in " + describe(report)));
    }

    private static String describe(ValidationReport report) {
        return report.getItems().stream().map(i -> i.getLevel() + " " + i.getDescription() + " @" + i.getLocation()).toList().toString();
    }

    // ------------------------------------------------------------------------------------------------------------
    // Valid usage (positive controls).

    @Test
    void localisedSuiteHasNoFindings() throws IOException {
        var report = validate(validSuite());
        assertTrue(report.getItems().isEmpty(), describe(report));
    }

    @Test
    void referencesInStepsAndAttributesAreAccepted() throws IOException {
        // $TXT in a step expression and in desc (TDL-040 and TDL-108 would otherwise be reported).
        var report = validate(validSuite());
        assertFalse(codes(report).contains("TDL-040"), describe(report));
        assertFalse(codes(report).contains("TDL-108"), describe(report));
    }

    @Test
    void constantReferenceToOtherNameIsStillReported() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "", "<group desc=\"$OTHER{tc.log}\"><log>'x'</log></group>"));
        var report = validate(files);
        assertTrue(codes(report).contains("TDL-108"), describe(report));
    }

    // ------------------------------------------------------------------------------------------------------------
    // Bundle declarations.

    @Test
    void missingBundleFileIsAnError() throws IOException {
        var files = validSuite();
        files.remove("i18n/tc1.properties");
        files.remove("i18n/tc1_fr.properties");
        var report = validate(files);
        var finding = item(report, "TDL-150");
        assertEquals(ErrorLevel.ERROR, finding.getLevel());
        assertTrue(finding.getDescription().contains("i18n/tc1.properties"), finding.getDescription());
    }

    @Test
    void reservedBundleNameIsAnError() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", "<bundle name=\"TXT\">i18n/tc1.properties</bundle><bundle name=\"SESSION\">i18n/tc1.properties</bundle>", "", ""));
        var report = validate(files);
        assertEquals(ErrorLevel.ERROR, item(report, "TDL-152").getLevel());
    }

    @Test
    void bundleNameClashingWithVariableIsAnError() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "<variables><var name=\"TXT\" type=\"string\"/></variables>", ""));
        var report = validate(files);
        assertEquals(ErrorLevel.ERROR, item(report, "TDL-153").getLevel());
    }

    @Test
    void bundleFromOtherTestSuiteIsOnlyReportedAsInformation() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES + "<bundle name=\"EXT\" from=\"other\">i18n/ext.properties</bundle>", "", "<log>$EXT{any.key}</log>"));
        var report = validate(files);
        assertEquals(ErrorLevel.INFO, item(report, "TDL-154").getLevel());
        assertFalse(codes(report).contains("TDL-150"), describe(report));
        // The key cannot be checked.
        assertFalse(codes(report).contains("TDL-155"), describe(report));
    }

    @Test
    void referencesInActorAndRoleNamesAreChecked() throws IOException {
        var files = validSuite();
        // Positive control: existing keys in an actor name and in the engine, user and administrator names.
        files.put("i18n/tc1.properties", "tc.name=Test case\ntc.desc=Description\ntc.log=Log\nactor.name=Actor\nrole.name=Role\n");
        files.put("i18n/tc1_fr.properties", "tc.name=Cas de test\ntc.desc=Description fr\ntc.log=Journal\nactor.name=Acteur\nrole.name=Rôle\n");
        var valid = testCase("", DEFAULT_TC_BUNDLES, "", "")
                .replace("<gitb:actor id=\"A\" role=\"SUT\"/>", "<gitb:actor id=\"A\" name=\"$TXT{actor.name}\" role=\"SUT\"/>")
                .replace("<actors>", "<actors engineName=\"$TXT{role.name}\" userName=\"$TXT{role.name}\" adminName=\"$TXT{role.name}\">");
        files.put("testCases/tc1.xml", valid);
        assertFalse(codes(validate(files)).contains("TDL-155"), describe(validate(files)));
        // A missing key in each of the four places.
        files.put("testCases/tc1.xml", valid.replace("$TXT{actor.name}", "$TXT{missing.actor}").replace("engineName=\"$TXT{role.name}\"", "engineName=\"$TXT{missing.engine}\"")
                .replace("userName=\"$TXT{role.name}\"", "userName=\"$TXT{missing.user}\"").replace("adminName=\"$TXT{role.name}\"", "adminName=\"$TXT{missing.admin}\""));
        var report = validate(files);
        var descriptions = report.getItems().stream().filter(i -> i.getCode().equals("TDL-155")).map(ValidationReport.ValidationReportItem::getDescription).toList();
        assertEquals(4, descriptions.size(), describe(report));
        for (var key: List.of("missing.actor", "missing.engine", "missing.user", "missing.admin")) {
            assertTrue(descriptions.stream().anyMatch(d -> d.contains(key)), key + " in " + descriptions);
        }
    }

    @Test
    void keysThatCannotBeReferencedAreReported() throws IOException {
        var files = validSuite();
        files.put("i18n/tc1.properties", "tc.name=Test case\ntc.desc=Description\ntc.log=Log\nbad\\ key=x\n");
        files.put("i18n/tc1_fr.properties", "tc.name=Cas de test\ntc.desc=Description fr\ntc.log=Journal\nbad\\ key=x\n");
        var report = validate(files);
        assertEquals(ErrorLevel.WARNING, item(report, "TDL-158").getLevel());
    }

    @Test
    void keysMissingInLanguageVariantAreReported() throws IOException {
        var files = validSuite();
        files.put("i18n/tc1_fr.properties", "tc.name=Cas de test\ntc.desc=Description fr\n");
        var report = validate(files);
        var finding = item(report, "TDL-156");
        assertEquals(ErrorLevel.WARNING, finding.getLevel());
        assertTrue(finding.getDescription().contains("tc.log"), finding.getDescription());
        assertTrue(finding.getDescription().contains("tc1_fr.properties"), finding.getDescription());
    }

    // ------------------------------------------------------------------------------------------------------------
    // Key usage.

    @Test
    void keyDefinedOnlyInOuterBundleIsNotReported() throws IOException {
        // "shared.key" is not in tc1.properties but is in suite.properties: the normal inheritance, used several times.
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "", "<log>$TXT{shared.key}</log><log>$TXT{shared.key}</log>"));
        var report = validate(files);
        assertTrue(report.getItems().isEmpty(), describe(report));
    }

    @Test
    void suiteWithoutBundlesIsCheckedAsBefore() throws IOException {
        // No <translations> anywhere: $TXT is an undefined variable and a constant reference is an error, as before.
        var files = validSuite();
        files.put("testSuite.xml", TEST_SUITE.replace("$TXT{suite.name}", "Suite").replace("<translations>\n        <bundle name=\"TXT\">i18n/suite.properties</bundle>\n    </translations>", ""));
        files.put("testCases/tc1.xml", testCase("", "", "", "").replace("$TXT{tc.name}", "Test case").replace("$TXT{tc.desc}", "Description")
                .replace("<translations>", "").replace("</translations>", ""));
        var report = validate(files);
        assertTrue(codes(report).contains("TDL-040"), describe(report));
        assertTrue(codes(report).contains("TDL-108"), describe(report));
        assertTrue(codes(report).stream().noneMatch(c -> {
            int number = Integer.parseInt(c.substring(4));
            return number >= 150 && number <= 158;
        }), describe(report));
    }

    @Test
    void keyDefinedNowhereIsWarnedInSteps() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "", "<log>$TXT{no.such.key}</log>"));
        var report = validate(files);
        var finding = item(report, "TDL-155");
        assertEquals(ErrorLevel.WARNING, finding.getLevel());
        assertTrue(finding.getDescription().contains("no.such.key"), finding.getDescription());
    }

    @Test
    void keyDefinedNowhereIsWarnedInMetadata() throws IOException {
        var files = validSuite();
        files.put("testSuite.xml", TEST_SUITE.replace("$TXT{suite.name}", "$TXT{no.such.suite.key}"));
        var report = validate(files);
        assertEquals(ErrorLevel.WARNING, item(report, "TDL-155").getLevel());
    }

    // ------------------------------------------------------------------------------------------------------------
    // Localised documentation.

    @Test
    void localisedDocumentationNeedsVariantsForLanguagesInBundles() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("<gitb:documentation import=\"docs/tc1.html\" localised=\"true\"/>", DEFAULT_TC_BUNDLES, "", ""));
        files.put("docs/tc1.html", "<p>Doc</p>");
        var report = validate(files);
        var finding = item(report, "TDL-157");
        assertEquals(ErrorLevel.WARNING, finding.getLevel());
        assertTrue(finding.getDescription().contains("[fr]"), finding.getDescription());
        // Control: with the variant there is no finding.
        files.put("docs/tc1_fr.html", "<p>Doc fr</p>");
        assertFalse(codes(validate(files)).contains("TDL-157"));
    }

    // ------------------------------------------------------------------------------------------------------------
    // Localised artifact imports.

    private static final String LOCALISED_IMPORT = "<imports><artifact name=\"a\" type=\"string\" localised=\"true\">docs/a.txt</artifact></imports>";

    private static String testCaseWithImports(String imports) {
        // The imports come right after the metadata (before the translations).
        return testCase("", DEFAULT_TC_BUNDLES, "", "").replace("</metadata>", "</metadata>\n" + imports);
    }

    @Test
    void localisedArtifactImportNeedsVariantsForLanguagesInBundles() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCaseWithImports(LOCALISED_IMPORT));
        files.put("docs/a.txt", "A");
        var report = validate(files);
        var finding = item(report, "TDL-159");
        assertEquals(ErrorLevel.WARNING, finding.getLevel());
        assertTrue(finding.getDescription().contains("[fr]"), finding.getDescription());
        assertTrue(finding.getDescription().contains("[docs/a.txt]"), finding.getDescription());
        // Control: with the variant there is no finding.
        files.put("docs/a_fr.txt", "A fr");
        assertFalse(codes(validate(files)).contains("TDL-159"));
    }

    @Test
    void artifactImportThatIsNotLocalisedNeedsNoVariants() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCaseWithImports(LOCALISED_IMPORT.replace(" localised=\"true\"", "")));
        files.put("docs/a.txt", "A");
        assertFalse(codes(validate(files)).contains("TDL-159"));
    }

    // ------------------------------------------------------------------------------------------------------------
    // Language of the report.

    @Test
    void reportIsInEnglishWithoutLocale() throws IOException {
        var files = validSuite();
        files.remove("i18n/tc1.properties");
        files.remove("i18n/tc1_fr.properties");
        var report = validate(files);
        assertTrue(item(report, "TDL-150").getDescription().startsWith("[TDL-150] Test case [tc1] declares translation bundle"), describe(report));
    }

    @Test
    void reportIsTranslatedAndMissingKeysFallBackToEnglish() throws IOException {
        // The test language "zz" only translates a few texts (see tdl-messages_zz.properties in the test resources).
        var files = validSuite();
        files.remove("i18n/tc1.properties");
        files.remove("i18n/tc1_fr.properties");
        var report = validate(files, Locale.forLanguageTag("zz"));
        assertEquals("[TDL-150] ZZ Cas de test|tc1|TXT|i18n/tc1.properties", item(report, "TDL-150").getDescription(), describe(report));
    }

    @Test
    void textsWithoutTranslationFallBackToEnglish() throws IOException {
        var files = validSuite();
        files.put("testSuite.xml", TEST_SUITE.replace("<testcase id=\"tc1\"/>", "<testcase id=\"tc1\"/><testcase id=\"tc2\"/>"));
        var report = validate(files, Locale.forLanguageTag("zz"));
        // TDL-009 is not translated in the test language.
        assertTrue(item(report, "TDL-009").getDescription().startsWith("[TDL-009] The test suite references a test case using an undefined ID [tc2]"), describe(report));
    }

    @Test
    void schemaErrorsAreReportedInTheLanguageOfTheReport() throws IOException {
        var files = validSuite();
        files.put("testCases/tc1.xml", testCase("", DEFAULT_TC_BUNDLES, "", "<unknownStep/>"));
        var english = validate(files).getItems().stream().filter(i -> i.getCode().equals("TDL-007")).findFirst().orElseThrow();
        var french = validate(files, Locale.FRENCH).getItems().stream().filter(i -> i.getCode().equals("TDL-007")).findFirst().orElseThrow();
        assertNotEquals(english.getDescription(), french.getDescription());
        assertTrue(english.getDescription().contains("Invalid content"), english.getDescription());
        assertFalse(french.getDescription().contains("Invalid content"), french.getDescription());
    }

    @Test
    void everyCodeHasAMessageThatFormats() {
        for (var code: ErrorCode.values()) {
            var text = ErrorCode.text(Locale.ENGLISH, code.name());
            assertNotEquals(code.name(), text, "Missing text for " + code.name());
            var args = new String[]{"a0", "a1", "a2", "a3", "a4", "a5", "a6", "a7"};
            var message = code.getMessage(Locale.ENGLISH, args);
            assertTrue(message.startsWith("[" + code.getCode() + "] "), message);
            assertFalse(message.contains("{"), "Unreplaced placeholder in " + message);
            assertFalse(message.contains("''"), "Unescaped quote in " + message);
        }
    }

}
