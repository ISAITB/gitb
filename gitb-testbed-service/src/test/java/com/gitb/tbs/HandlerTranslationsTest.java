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

package com.gitb.tbs;

import com.gitb.core.AnyContent;
import com.gitb.engine.TestCaseManager;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.tpl.DecisionStep;
import com.gitb.tpl.FlowStep;
import com.gitb.tpl.GroupStep;
import com.gitb.tpl.LoopStep;
import com.gitb.tr.BAR;
import com.gitb.tr.TAR;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static com.gitb.tbs.TdlTestHelper.assertFailed;
import static com.gitb.tbs.TdlTestHelper.binaryInput;
import static com.gitb.tbs.TdlTestHelper.configurationsWithLocale;
import static com.gitb.tbs.TdlTestHelper.run;
import static com.gitb.tbs.TdlTestHelper.runWithLocale;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The reports of the built-in handlers follow the language of the test session (the session's locale).
 */
class HandlerTranslationsTest extends BaseIntegrationTest {

    @BeforeAll
    static void stubAll() {
        for (String id : new String[]{"val-json-invalid", "val-xml-invalid", "val-i18n-schematron", "val-i18n-shacl", "val-pdf-unparseable",
                "val-pdf-encrypted-no-password", "val-pdf-core-header-strict", "val-pdf-core-content-strict", "val-pdf-core-pages-strict",
                "val-i18n-xsd-unexpected", "val-i18n-xsd-nil", "val-string-fail", "val-number-fail", "val-i18n-regexp", "val-xpath-partial-fail"}) {
            stubTdl(id, "tdl/val/" + id + ".xml");
        }
        stubTdl("i18n-titles", "tdl/i18n/i18n-titles.xml");
    }

    private static TAR report(TestRunResult result) {
        return result.allStatuses().stream()
                .filter(status -> status.getReport() instanceof TAR)
                .map(status -> (TAR) status.getReport())
                .filter(tar -> tar.getReports() != null)
                .max(Comparator.comparingInt(tar -> tar.getReports().getInfoOrWarningOrError().size()))
                .orElseThrow(() -> new AssertionError("No report with findings found among captured statuses"));
    }

    private static List<BAR> findings(TestRunResult result) {
        return report(result).getReports().getInfoOrWarningOrError().stream().map(element -> (BAR) element.getValue()).toList();
    }

    private static List<AnyContent> pdfInput(String fixtureFileName) {
        String resourcePath = "pdf/" + fixtureFileName;
        try (InputStream is = HandlerTranslationsTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IllegalArgumentException("Classpath resource not found: " + resourcePath);
            }
            return List.of(binaryInput("content", is.readAllBytes()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static TestRunResult runPdf(String testCaseId, String fixtureFileName, String locale) throws Exception {
        return run(testCaseId, null, fixtureFileName == null ? List.of() : pdfInput(fixtureFileName), locale);
    }

    private static String english(String key) {
        return EngineTexts.text(Locale.ENGLISH, key);
    }

    private static String firstDescription(String testCaseId, String locale) throws Exception {
        var result = runWithLocale(testCaseId, locale);
        assertFailed(result);
        var findings = findings(result);
        assertFalse(findings.isEmpty());
        return findings.getFirst().getDescription();
    }

    @Test
    void jsonMessagesFollowSessionLanguage() throws Exception {
        var english = firstDescription("val-json-invalid", null);
        var french = firstDescription("val-json-invalid", "fr");
        assertNotEquals(english, french);
        // The explicit English locale gives the same result as the absence of a locale.
        assertEquals(english, firstDescription("val-json-invalid", "en"));
        // A language without a bundle uses the English one.
        assertEquals(english, firstDescription("val-json-invalid", "xx"));
    }

    @Test
    void xsdMessagesFollowSessionLanguage() throws Exception {
        var english = firstDescription("val-xml-invalid", null);
        var french = firstDescription("val-xml-invalid", "fr");
        assertNotEquals(english, french);
        // Apostrophes of the translation are real apostrophes (not double quotes) and the element name is quoted.
        assertEquals("cvc-elt.1.a : Déclaration de l'élément \"wrong\" introuvable.", french);
        assertEquals(english, firstDescription("val-xml-invalid", "en"));
    }

    private static List<String> descriptions(String testCaseId, String locale) throws Exception {
        var result = runWithLocale(testCaseId, locale);
        assertFailed(result);
        return findings(result).stream().map(BAR::getDescription).toList();
    }

    private static void assertContainsMessage(List<String> descriptions, String keyPrefix, String... fragments) {
        var message = descriptions.stream().filter(description -> description.startsWith(keyPrefix)).findFirst()
                .orElseThrow(() -> new AssertionError("No message for " + keyPrefix + " in " + descriptions));
        for (var fragment : fragments) {
            assertTrue(message.contains(fragment), "[" + fragment + "] not found in: " + message);
        }
        // Escaping defects of the translations show up as doubled apostrophes, unreplaced arguments or stray braces.
        assertFalse(message.contains("''") || message.contains("{0}") || message.contains("{1}") || message.contains("{\""), message);
    }

    /**
     * Messages whose translations were repaired (apostrophes written as '' and literal braces as '{'x'}'): the real
     * apostrophe and the braces must be shown.
     */
    @Test
    void repairedXsdTranslationsAreShownCorrectly() throws Exception {
        // Apostrophe and quoted literal braces (cvc-elt.3.1 reports the '{nillable}' property of the element).
        assertContainsMessage(descriptions("val-i18n-xsd-nil", "fr"), "cvc-elt.3.1", "L'attribut", "dans l'élément \"root\"", "{nillable}");
        assertContainsMessage(descriptions("val-i18n-xsd-nil", "lt"), "cvc-elt.3.1", "elemente \"root\"", "{nillable}");
        assertContainsMessage(descriptions("val-i18n-xsd-nil", "mt"), "cvc-elt.3.1", "m'għandux jidher", "ta' \"root\"", "{nillable}");
        assertContainsMessage(descriptions("val-i18n-xsd-nil", "ro"), "cvc-elt.3.1", "elementul \"root\"", "{nillable}");
        // Apostrophes and a closing quote that was not a straight quote in Romanian (cvc-complex-type.2.4.a).
        assertContainsMessage(descriptions("val-i18n-xsd-unexpected", "fr"), "cvc-complex-type.2.4.a", "à partir de l'élément \"b\"", "L'une des valeurs");
        assertContainsMessage(descriptions("val-i18n-xsd-unexpected", "mt"), "cvc-complex-type.2.4.a", "bl-element \"b\"");
        assertContainsMessage(descriptions("val-i18n-xsd-unexpected", "ro"), "cvc-complex-type.2.4.a", "elementul \"b\". Este de așteptat unul dintre \"");
        // English is unchanged.
        assertContainsMessage(descriptions("val-i18n-xsd-nil", null), "cvc-elt.3.1", "{nillable}");
        assertContainsMessage(descriptions("val-i18n-xsd-unexpected", null), "cvc-complex-type.2.4.a", "starting with element 'b'");
    }

    @Test
    void schematronUsesDiagnosticOfSessionLanguage() throws Exception {
        assertEquals("La facture doit avoir un total", firstDescription("val-i18n-schematron", "fr"));
        // Only the language is matched (not the region).
        assertEquals("La facture doit avoir un total", firstDescription("val-i18n-schematron", "fr-BE"));
        assertEquals("Το τιμολόγιο πρέπει να έχει σύνολο", firstDescription("val-i18n-schematron", "el"));
        // No diagnostic for the language, or no language: the text of the assertion.
        assertEquals("Invoice must have a total element", firstDescription("val-i18n-schematron", "de"));
        assertEquals("Invoice must have a total element", firstDescription("val-i18n-schematron", null));
    }

    @Test
    void shaclUsesResultMessageOfSessionLanguage() throws Exception {
        assertEquals("Le nom est obligatoire", firstDescription("val-i18n-shacl", "fr"));
        assertEquals("Name ist erforderlich", firstDescription("val-i18n-shacl", "de"));
        assertEquals("Name is required", firstDescription("val-i18n-shacl", "en"));
        // No message for the language (nor an untagged one): the English one. The statements of a model have no
        // reliable order, so "the first one found" must never be what decides.
        assertEquals("Name is required", firstDescription("val-i18n-shacl", "el"));
    }

    @Test
    void shaclLabelsAndPdfTextsStayEnglishWithoutLocale() throws Exception {
        var result = runWithLocale("val-i18n-shacl", null);
        var finding = findings(result).getFirst();
        assertTrue(finding.getLocation().startsWith("[Focus node]"), finding.getLocation());
        var pdf = runWithLocale("val-pdf-unparseable", null);
        assertFailed(pdf);
        assertTrue(findings(pdf).getFirst().getDescription().startsWith("The content could not be parsed as a PDF document."));
    }

    @Test
    void pdfUnparseableFollowsSessionLanguage() throws Exception {
        // "zz" is a test-only language (see engine-messages_zz.properties in the test resources).
        var translated = runPdf("val-pdf-unparseable", null, "zz");
        assertFailed(translated);
        assertEquals("[zz] PDF", report(translated).getName());
        var description = findings(translated).getFirst().getDescription();
        assertTrue(description.startsWith("[zz] unparseable <") && description.endsWith(">"), description);
        // Same session without a language, or with one that has no bundle: English.
        for (var locale : new String[]{null, "en", "xx"}) {
            var result = runPdf("val-pdf-unparseable", null, locale);
            assertFailed(result);
            assertEquals("PDF validation", report(result).getName());
            assertTrue(findings(result).getFirst().getDescription().startsWith(english("pdf.rule.CORE-UNPARSEABLE") + " ("), String.valueOf(locale));
        }
    }

    @Test
    void pdfEncryptedFollowsSessionLanguage() throws Exception {
        var translated = runPdf("val-pdf-encrypted-no-password", "encrypted.pdf", "zz");
        assertFailed(translated);
        assertEquals("[zz] encrypted", findings(translated).getFirst().getDescription());
        var english = runPdf("val-pdf-encrypted-no-password", "encrypted.pdf", null);
        assertFailed(english);
        assertEquals(english("pdf.rule.CORE-ENCRYPTED"), findings(english).getFirst().getDescription());
    }

    @Test
    void pdfHeaderFollowsSessionLanguage() throws Exception {
        var translated = runPdf("val-pdf-core-header-strict", "bad-header-version.pdf", "zz");
        assertFailed(translated);
        var description = findings(translated).getFirst().getDescription();
        assertTrue(description.startsWith("[zz] header <version "), description);
        var english = runPdf("val-pdf-core-header-strict", "bad-header-version.pdf", null);
        assertFailed(english);
        assertTrue(findings(english).getFirst().getDescription().startsWith(english("pdf.rule.CORE-HEADER") + " (reported version: "));
    }

    @Test
    void pdfMessagesLoggedByThePdfLibraryAreNotTranslated() throws Exception {
        // The findings of the content/xref/object rules carry the message logged by PDFBox, which is shown as is,
        // whatever the language (only the report name is translated).
        var translated = runPdf("val-pdf-core-content-strict", "bad-content.pdf", "zz");
        assertFailed(translated);
        var english = runPdf("val-pdf-core-content-strict", "bad-content.pdf", null);
        assertFailed(english);
        assertEquals("[zz] PDF", report(translated).getName());
        assertEquals(findings(english).stream().map(BAR::getDescription).toList(), findings(translated).stream().map(BAR::getDescription).toList());
    }

    @Test
    void pdfTextMissingInLanguageFallsBackToEnglish() throws Exception {
        // The test-only "zz" bundle has no text for CORE-PAGES: the English one is used, while the report name is translated.
        var result = runPdf("val-pdf-core-pages-strict", "zero-pages.pdf", "zz");
        assertFailed(result);
        assertEquals("[zz] PDF", report(result).getName());
        assertEquals(english("pdf.rule.CORE-PAGES"), findings(result).getFirst().getDescription());
    }

    private static List<String> reportNames(String testCaseId, String locale) throws Exception {
        var result = runWithLocale(testCaseId, locale);
        assertFailed(result);
        return result.allStatuses().stream()
                .filter(status -> status.getReport() instanceof TAR)
                .map(status -> ((TAR) status.getReport()).getName())
                .filter(name -> name != null && !name.isBlank())
                .distinct()
                .toList();
    }

    /**
     * The names of the reports of all built-in validators follow the session language (the "zz" texts are the English ones
     * prefixed with "[zz] ").
     */
    @Test
    void reportNamesFollowSessionLanguage() throws Exception {
        for (var testCaseId : List.of("val-json-invalid", "val-xml-invalid", "val-i18n-xsd-nil", "val-string-fail", "val-number-fail", "val-i18n-regexp", "val-xpath-partial-fail")) {
            var english = reportNames(testCaseId, null);
            assertFalse(english.isEmpty(), testCaseId);
            assertEquals(english.stream().map(name -> "[zz] " + name).toList(), reportNames(testCaseId, "zz"), testCaseId);
            // The explicit English locale gives the same result as the absence of a locale.
            assertEquals(english, reportNames(testCaseId, "en"), testCaseId);
        }
    }

    /**
     * Container steps without a title show the name of their type, in the language of the session (a provided title is
     * never replaced and English presents the defaults of the TDL schema).
     */
    @Test
    void defaultTitlesOfContainerStepsFollowSessionLanguage() {
        for (var locale : new String[]{null, "zz"}) {
            var prefix = locale == null ? "" : "[zz] ";
            var steps = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-titles", configurationsWithLocale(locale)).getSteps().getSteps();
            var flows = steps.stream().filter(FlowStep.class::isInstance).map(step -> ((FlowStep) step).getTitle()).toList();
            assertEquals(List.of(prefix + "flow", "My flow"), flows);
            assertEquals(List.of(prefix + "decision"), steps.stream().filter(DecisionStep.class::isInstance).map(step -> ((DecisionStep) step).getTitle()).toList());
            assertEquals(List.of(prefix + "loop", prefix + "loop", prefix + "loop"), steps.stream().filter(LoopStep.class::isInstance).map(step -> ((LoopStep) step).getTitle()).toList());
            assertEquals(List.of(prefix + "group"), steps.stream().filter(GroupStep.class::isInstance).map(step -> ((GroupStep) step).getTitle()).toList());
        }
    }

    @Test
    void engineTexts() {
        assertEquals("User interaction", EngineTexts.text(Locale.ENGLISH, "interaction.defaultTitle"));
        // Unknown languages use the English texts, whatever the language of the JVM.
        assertEquals("User interaction", EngineTexts.text(Locale.forLanguageTag("xx"), "interaction.defaultTitle"));
        assertEquals("User interaction", EngineTexts.text((Locale) null, "interaction.defaultTitle"));
        // A missing key is shown as is.
        assertEquals("no.such.key", EngineTexts.text(Locale.ENGLISH, "no.such.key"));
        assertEquals("fallback", EngineTexts.textOrDefault(Locale.ENGLISH, "no.such.key", "fallback"));
        assertEquals("Missing UNA Field", EngineTexts.text(Locale.ENGLISH, "edi.missingField", "UNA"));
        assertEquals("Rule [R] failed 3 times; only the first 2 findings are reported.", EngineTexts.text(Locale.ENGLISH, "pdf.ruleFailedTimes", "R", "3", "2"));
        assertEquals(Locale.ENGLISH, EngineTexts.locale((String) null));
        assertEquals(Locale.ENGLISH, EngineTexts.locale("unknown-session"));
    }

}
