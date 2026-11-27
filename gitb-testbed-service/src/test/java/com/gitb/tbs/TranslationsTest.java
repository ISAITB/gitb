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

import com.gitb.engine.TestCaseManager;
import com.gitb.tpl.TestStep;
import com.gitb.tpl.VerifyStep;
import com.gitb.utils.TranslationBundles;
import org.apache.commons.codec.net.URLCodec;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.gitb.tbs.TdlTestHelper.*;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the translation bundles (TDL "translations" element) and the session locale. The test resource repository
 * (gitb-ui) is simulated by WireMock stubs of the reserved resource paths, returning the texts already resolved for the
 * requested locale.
 */
class TranslationsTest extends BaseIntegrationTest {

    private static final URLCodec CODEC = new URLCodec();
    private static final String SUITE_BUNDLE = "i18n/suite.properties";
    private static final String TEST_CASE_BUNDLE = "i18n/tc.properties";
    private static final String SCRIPTLET_BUNDLE = "i18n/sc.properties";
    private static final String SHARED_BUNDLE = "i18n/shared.properties";

    @BeforeAll
    static void stubAll() throws Exception {
        stubTdl("i18n-plain", "tdl/i18n/i18n-plain.xml");
        stubTdl("i18n-layers", "tdl/i18n/i18n-layers.xml");
        stubTdl("i18n-scriptlets", "tdl/i18n/i18n-scriptlets.xml");
        stubTdl("i18n-presentation", "tdl/i18n/i18n-presentation.xml");
        stubTdl("i18n-nested", "tdl/i18n/i18n-nested.xml");
        stubTdl("i18n-template", "tdl/i18n/i18n-template.xml");
        stubTdl("i18n-artifact", "tdl/i18n/i18n-artifact.xml", false);
        // Artifact imports: the base file is requested as is, the localised variants through the reserved path.
        stubResource("i18n-artifact", "docs/greeting.txt", "Base greeting (not used)");
        stubResource("i18n-artifact", TranslationBundles.RESERVED_LOCALISED + "-/docs/greeting.txt", "Hello");
        stubResource("i18n-artifact", TranslationBundles.RESERVED_LOCALISED + "fr/docs/greeting.txt", "Bonjour");
        stubResource("i18n-artifact", TranslationBundles.RESERVED_LOCALISED + "fr_BE/docs/greeting.txt", "Bonjour (BE)");
        stubResource("i18n-artifact", "docs/fixed.txt", "Fixed");
        stubResource("i18n-artifact", TranslationBundles.RESERVED_LOCALISED + "fr/docs/fixed.txt", "Fixed fr (must not be used)");
        stubTdl("i18n-receive-desc", "tdl/i18n/i18n-receive-desc.xml");
        stubTdl("i18n-actors", "tdl/i18n/i18n-actors.xml");
        stubTdl("i18n-param-default", "tdl/i18n/i18n-param-default.xml");
        // The repository tells whether the test suite has suite-level bundles (these use the same definition as "i18n-layers").
        stubTdl("i18n-flag-false", "tdl/i18n/i18n-layers.xml", false);
        stubTdl("i18n-flag-true", "tdl/i18n/i18n-layers.xml", true);
        stubTdl("i18n-flag-false-presentation", "tdl/i18n/i18n-presentation.xml", false);
        // A test case without any translations (and a suite without bundles) that calls scriptlets declaring their own.
        stubTdl("i18n-scriptlet-only", "tdl/i18n/i18n-scriptlet-only.xml", false);
        for (String testCaseId : List.of("i18n-layers", "i18n-scriptlets", "i18n-presentation", "i18n-nested", "i18n-template", "i18n-receive-desc", "i18n-actors", "i18n-param-default", "i18n-flag-false", "i18n-flag-true", "i18n-flag-false-presentation", "i18n-scriptlet-only")) {
            // The test suite of the test case (declaring a suite-level bundle).
            stubResource(testCaseId, TranslationBundles.RESERVED_TEST_SUITE, testSuiteDefinition("main-suite", SUITE_BUNDLE));
            stubBundle(testCaseId, SUITE_BUNDLE, null, Map.of("greeting", "Hello suite", "suite.only", "Suite only"));
            stubBundle(testCaseId, SUITE_BUNDLE, "fr", Map.of("greeting", "Bonjour suite", "suite.only", "Suite seulement"));
            // Test case and scriptlet level bundles.
            stubBundle(testCaseId, TEST_CASE_BUNDLE, null, Map.of("greeting", "Hello test case", "doc", "<p>Inline doc</p>", "welcome", "Welcome ${name}!", "receive.desc", "Receive the call"));
            stubBundle(testCaseId, TEST_CASE_BUNDLE, "fr", Map.of("greeting", "Bonjour test case éè", "doc", "<p>Doc en ligne</p>", "welcome", "Bienvenue ${name} !", "receive.desc", "Recevoir l'appel"));
            stubBundle(testCaseId, SCRIPTLET_BUNDLE, null, Map.of("greeting", "Hello scriptlet"));
            stubBundle(testCaseId, SCRIPTLET_BUNDLE, "fr", Map.of("greeting", "Bonjour scriptlet"));
            // Localised file.
            stubResource(testCaseId, TranslationBundles.RESERVED_LOCALISED + "-/docs/step.html", "<p>Base doc</p>");
            stubResource(testCaseId, TranslationBundles.RESERVED_LOCALISED + "fr/docs/step.html", "<p>Doc fr</p>");
        }
        // A scriptlet from another test suite, declaring its own bundle (found in that suite).
        String sharedKey = "shared-suite|i18n-scriptlets";
        stubBundle(sharedKey, SHARED_BUNDLE, null, Map.of("shared.greeting", "Shared hello"));
        stubBundle(sharedKey, SHARED_BUNDLE, "fr", Map.of("shared.greeting", "Shared bonjour"));
        stubResource(sharedKey, "shared/sc.xml", classpathContent("tdl/i18n/i18n-shared-scriptlet.xml"));
        // The same scriptlet of another test suite, as called from the test case without translations.
        String sharedKeyOfScriptletOnly = "shared-suite|i18n-scriptlet-only";
        stubBundle(sharedKeyOfScriptletOnly, SHARED_BUNDLE, null, Map.of("shared.greeting", "Shared hello"));
        stubBundle(sharedKeyOfScriptletOnly, SHARED_BUNDLE, "fr", Map.of("shared.greeting", "Shared bonjour"));
        stubResource(sharedKeyOfScriptletOnly, "shared/sc.xml", classpathContent("tdl/i18n/i18n-shared-scriptlet.xml"));
    }

    @Test
    void noTranslationsDeclared() throws Exception {
        // No suite definition is available (not found) and nothing is declared: no impact.
        var result = run("i18n-plain").assertSuccess();
        assertEquals(List.of("plain", ""), logs(result));
    }

    @Test
    void noTranslationsDeclaredWithLocale() throws Exception {
        var result = runWithLocale("i18n-plain", "fr").assertSuccess();
        assertEquals(List.of("plain", "fr"), logs(result));
    }

    @Test
    void suiteAndTestCaseLayersWithoutLocale() throws Exception {
        var result = run("i18n-layers").assertSuccess();
        // The test case's bundle extends the suite's one, key by key. A key that exists nowhere is shown as itself.
        assertEquals(List.of("Hello test case", "Suite only", "missing", ""), logs(result));
    }

    @Test
    void suiteAndTestCaseLayersWithLocale() throws Exception {
        var result = runWithLocale("i18n-layers", "fr").assertSuccess();
        assertEquals(List.of("Bonjour test case éè", "Suite seulement", "missing", "fr"), logs(result));
    }

    @Test
    void testSuiteIsNotLookedUpWhenTheRepositoryReportsNoSuiteBundles() throws Exception {
        var result = run("i18n-flag-false").assertSuccess();
        // The suite-level bundle (stubbed and declared) is ignored: its keys are shown as themselves.
        assertEquals(List.of("Hello test case", "suite.only", "missing", ""), logs(result));
        assertEquals(0, requestCount("/resources/i18n-flag-false/_gitb%2Ftestsuite"));
    }

    @Test
    void testSuiteIsLookedUpWhenTheRepositoryReportsSuiteBundles() throws Exception {
        var result = run("i18n-flag-true").assertSuccess();
        assertEquals(List.of("Hello test case", "Suite only", "missing", ""), logs(result));
        assertTrue(requestCount("/resources/i18n-flag-true/_gitb%2Ftestsuite") > 0);
    }

    @Test
    void testSuiteIsLookedUpWhenTheRepositoryDoesNotSayAnything() throws Exception {
        // No header (an older repository): the stubs of "i18n-layers" send none.
        run("i18n-layers").assertSuccess();
        assertTrue(requestCount("/resources/i18n-layers/_gitb%2Ftestsuite") > 0);
    }

    @Test
    void presentationDoesNotLookUpTheTestSuiteWhenTheRepositoryReportsNoSuiteBundles() {
        var presentation = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-flag-false-presentation", List.of());
        assertEquals(0, requestCount("/resources/i18n-flag-false-presentation/_gitb%2Ftestsuite"));
        assertEquals("Hello test case", assertInstanceOf(VerifyStep.class, presentation.getSteps().getSteps().get(0)).getDesc());
    }

    @Test
    void scriptletsWithTranslationsWorkUnderATestCaseWithoutAny() throws Exception {
        var result = run("i18n-scriptlet-only").assertSuccess();
        assertEquals(List.of(
                "start",
                "Hello scriptlet", "missing.key", // Scriptlet of the test case: its own bundle, a missing key is shown as itself.
                "Shared hello", "greeting", // Scriptlet of another suite: its own bundle and nothing to fall back to.
                "" // Back in the test case (no locale).
        ), logs(result));
        // Neither the test case nor the scriptlets need the definition of the test suite.
        assertEquals(0, requestCount("/resources/i18n-scriptlet-only/_gitb%2Ftestsuite"));
        assertEquals(0, requestCount("/resources/shared-suite%7Ci18n-scriptlet-only/_gitb%2Ftestsuite"));
    }

    @Test
    void scriptletsWithTranslationsWorkUnderATestCaseWithoutAnyWithLocale() throws Exception {
        var result = runWithLocale("i18n-scriptlet-only", "fr").assertSuccess();
        assertEquals(List.of("start", "Bonjour scriptlet", "missing.key", "Shared bonjour", "greeting", "fr"), logs(result));
    }

    @Test
    void presentationOfScriptletsWithTranslationsUnderATestCaseWithoutAny() {
        var presentation = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-scriptlet-only", configurationsWithLocale("fr"));
        List<TestStep> steps = presentation.getSteps().getSteps();
        assertEquals(1, steps.size());
        // The test case declares nothing but the scriptlet resolves its own bundle.
        assertEquals("Bonjour scriptlet", assertInstanceOf(VerifyStep.class, steps.get(0)).getDesc());
        assertEquals(0, requestCount("/resources/i18n-scriptlet-only/_gitb%2Ftestsuite"));
    }

    @Test
    void scriptletsUseTheirOwnAndTheirTestSuitesTranslations() throws Exception {
        var result = run("i18n-scriptlets").assertSuccess();
        assertEquals(List.of(
                "Hello suite", // Test case (suite level bundle only).
                "Hello scriptlet", "Suite only", // Internal scriptlet: owning suite's bundle overridden by its own.
                "Shared hello", "Hello suite", // Scriptlet of another suite: its own bundle, falling back to the caller's for other keys.
                "Hello suite" // Back to the test case.
        ), logs(result));
        // The test suite of such a scriptlet is never looked up: scriptlets declare their own bundles.
        assertEquals(0, requestCount("/resources/shared-suite%7Ci18n-scriptlets/_gitb%2Ftestsuite"));
    }

    @Test
    void scriptletsUseTheirOwnAndTheirTestSuitesTranslationsWithLocale() throws Exception {
        var result = runWithLocale("i18n-scriptlets", "fr").assertSuccess();
        assertEquals(List.of("Bonjour suite", "Bonjour scriptlet", "Suite seulement", "Shared bonjour", "Bonjour suite", "Bonjour suite"), logs(result));
    }

    @Test
    void presentationResolvesTranslationsAtAllLevels() {
        var presentation = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-presentation", configurationsWithLocale("fr"));
        List<TestStep> steps = presentation.getSteps().getSteps();
        assertEquals(5, steps.size());
        // Top level step: description and inline documentation from the bundle.
        var first = assertInstanceOf(VerifyStep.class, steps.get(0));
        assertEquals("Bonjour test case éè", first.getDesc());
        assertEquals("<p>Doc en ligne</p>", first.getDocumentation());
        // Localised documentation import.
        var second = assertInstanceOf(VerifyStep.class, steps.get(1));
        assertEquals("<p>Doc fr</p>", second.getDocumentation());
        // Only full-value references are resolved.
        assertEquals("Plain: $TXT{greeting}", assertInstanceOf(VerifyStep.class, steps.get(2)).getDesc());
        // Step of a scriptlet.
        assertEquals("Bonjour scriptlet", assertInstanceOf(VerifyStep.class, steps.get(3)).getDesc());
        // A key that does not exist is shown as itself.
        assertEquals("missing.key", assertInstanceOf(VerifyStep.class, steps.get(4)).getDesc());
    }

    @Test
    void defaultValuesOfScriptletParametersAreTranslated() throws Exception {
        var result = runWithLocale("i18n-param-default", "fr").assertSuccess();
        // The default values use the scriptlet's translations, a provided value those of the caller. Only full-value references are resolved.
        assertEquals(List.of("Bonjour scriptlet", "Plain: $TXT{greeting}", "Bonjour test case éè", "Plain: $TXT{greeting}"), logs(result));
    }

    @Test
    void presentationResolvesDefaultValuesOfScriptletParameters() {
        var presentation = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-param-default", configurationsWithLocale("fr"));
        List<TestStep> steps = presentation.getSteps().getSteps();
        assertEquals(2, steps.size());
        assertEquals("Bonjour scriptlet", assertInstanceOf(VerifyStep.class, steps.get(0)).getDesc());
        assertEquals("Bonjour test case éè", assertInstanceOf(VerifyStep.class, steps.get(1)).getDesc());
    }

    @Test
    void bundlesAreInheritedThroughNestedScriptlets() throws Exception {
        var result = run("i18n-nested").assertSuccess();
        assertEquals(List.of(
                "Hello scriptlet", "Hello test case", // Outer scriptlet: its own I18N bundle, and the test case's TXT.
                "Hello scriptlet", "Suite only", // Inner scriptlet (nothing declared): inherits I18N from its caller and TXT from the test suite.
                "Hello scriptlet", "Suite only", "nope", // Scriptlet extending TXT: own texts, falling back to the inherited bundle, then the key.
                "Hello test case", // Back in the outer scriptlet: the extension did not leak.
                "Hello test case" // Back in the test case.
        ), logs(result));
    }

    @Test
    void translatedTextsCanContainPlaceholders() throws Exception {
        assertEquals(List.of("Welcome World!"), logs(run("i18n-template").assertSuccess()));
        assertEquals(List.of("Bienvenue World !"), logs(runWithLocale("i18n-template", "fr").assertSuccess()));
    }

    @Test
    void presentationResolvesActorAndRoleNames() {
        // Names of the test case's actors and of the engine, user and administrator roles accept full-value references.
        var fr = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-actors", configurationsWithLocale("fr"));
        var base = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-actors", List.of());
        var frActors = fr.getActors();
        assertEquals("Bonjour test case éè", frActors.getActor().get(0).getName());
        assertEquals("Plain actor", frActors.getActor().get(1).getName());
        assertEquals("Bonjour test case éè", frActors.getEngineName());
        assertEquals("Suite seulement", frActors.getUserName());
        assertEquals("Plain administrator", frActors.getAdminName());
        // The shared definition is not altered by the resolution (another language and a repeated one still work).
        var baseActors = base.getActors();
        assertEquals("Hello test case", baseActors.getActor().get(0).getName());
        assertEquals("Hello test case", baseActors.getEngineName());
        assertEquals("Suite only", baseActors.getUserName());
        assertEquals("SUT", baseActors.getActor().get(0).getId());
        assertEquals("Bonjour test case éè", TestCaseManager.getTestCasePresentationByTestCaseId("i18n-actors", configurationsWithLocale("fr")).getActors().getActor().get(0).getName());
    }

    @Test
    void outputMessagesSupportTemplates() throws Exception {
        assertEquals("Welcome World!", outputMessage(run("i18n-actors").assertSuccess()));
        assertEquals("Bienvenue World !", outputMessage(runWithLocale("i18n-actors", "fr").assertSuccess()));
    }

    private static String outputMessage(TestRunResult result) {
        return ((com.gitb.tr.TAR) result.status().getReport()).getContext().getItem().get(0).getValue();
    }

    @Test
    void localisedArtifactImportUsesTheVariantOfTheSessionLanguage() throws Exception {
        // Without a locale the base file is looked up (through the localised path), a non-localised import is never varied.
        assertEquals(List.of("Hello", "Fixed"), logs(run("i18n-artifact").assertSuccess()));
        assertEquals(List.of("Bonjour", "Fixed"), logs(runWithLocale("i18n-artifact", "fr").assertSuccess()));
        assertEquals(List.of("Bonjour (BE)", "Fixed"), logs(runWithLocale("i18n-artifact", "fr-BE").assertSuccess()));
    }

    @Test
    void receiveStepDescriptionIsResolvedInTheHandlersLog() throws Exception {
        // The messaging handler logs the description of the step it waits for: it must be the text in the session's language.
        var handlerLogger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(com.gitb.engine.messaging.handlers.layer.application.http.HttpMessagingHandlerV2.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        handlerLogger.addAppender(appender);
        try {
            // The receive step times out (it is an error): only the log of the handler matters here.
            run("i18n-receive-desc", java.util.UUID.randomUUID().toString(), List.of(), "fr");
            run("i18n-receive-desc", java.util.UUID.randomUUID().toString());
            var messages = appender.list.stream().map(ch.qos.logback.classic.spi.ILoggingEvent::getFormattedMessage).filter(m -> m.startsWith("Waiting to receive")).toList();
            assertEquals(2, messages.size());
            assertTrue(messages.get(0).endsWith(" for step [Recevoir l'appel]"), messages.get(0));
            assertTrue(messages.get(1).endsWith(" for step [Receive the call]"), messages.get(1));
        } finally {
            handlerLogger.detachAppender(appender);
        }
    }

    @Test
    void presentationWithoutLocaleUsesBaseTexts() {
        var presentation = TestCaseManager.getTestCasePresentationByTestCaseId("i18n-presentation", List.of());
        List<TestStep> steps = presentation.getSteps().getSteps();
        var first = assertInstanceOf(VerifyStep.class, steps.get(0));
        assertEquals("Hello test case", first.getDesc());
        assertEquals("<p>Inline doc</p>", first.getDocumentation());
        assertEquals("<p>Base doc</p>", assertInstanceOf(VerifyStep.class, steps.get(1)).getDocumentation());
        assertEquals("Hello scriptlet", assertInstanceOf(VerifyStep.class, steps.get(3)).getDesc());
    }

    @Test
    void localeIsCommunicatedToRemoteServices() throws Exception {
        stubTdl("i18n-service", "tdl/i18n/i18n-service.xml");
        stubFor(get(urlPathEqualTo("/i18n-svc/getModuleDefinition")).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody("{\"module\":{\"id\":\"stub\"}}")));
        stubFor(post(urlPathEqualTo("/i18n-svc/validate")).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody("{\"report\":{\"result\":\"SUCCESS\"}}")));
        var serviceUrl = stringInput("svcUrl", "http://localhost:" + wireMockPort() + "/i18n-svc");
        // With a locale.
        run("i18n-service", null, List.of(serviceUrl), "fr").assertSuccess();
        assertEquals(1, requestCount(postRequestedFor(urlPathEqualTo("/i18n-svc/validate")).withHeader("Gitb-Locale", equalTo("fr"))));
        assertEquals(0, requestCount(postRequestedFor(urlPathEqualTo("/i18n-svc/validate")).withoutHeader("Gitb-Locale")));
        // Without a locale (header not sent).
        run("i18n-service", null, List.of(serviceUrl), null).assertSuccess();
        assertEquals(1, requestCount(postRequestedFor(urlPathEqualTo("/i18n-svc/validate")).withHeader("Gitb-Locale", equalTo("fr"))));
        assertEquals(1, requestCount(postRequestedFor(urlPathEqualTo("/i18n-svc/validate")).withoutHeader("Gitb-Locale")));
    }

    @Test
    void bundleFilesUseTheJavaNamingConvention() {
        assertEquals(List.of("fr", "fr_BE"), TranslationBundles.localeChain("fr-BE"));
        assertEquals(List.of("fr"), TranslationBundles.localeChain("fr"));
        assertEquals(List.of(), TranslationBundles.localeChain("-"));
        assertEquals(List.of(), TranslationBundles.localeChain(null));
        assertEquals("i18n/messages_fr_BE.properties", TranslationBundles.variantPath("i18n/messages.properties", "fr_BE"));
        assertEquals("dir.x/messages_fr", TranslationBundles.variantPath("dir.x/messages", "fr"));
        assertEquals(List.of("docs/a_fr_BE.html", "docs/a_fr.html", "docs/a.html"), TranslationBundles.localisedPaths("docs/a.html", "fr-BE"));
    }

    @Test
    void languagesAreFoundFromVariantFileNames() {
        var siblings = List.of("m.properties", "m_fr.properties", "m_el.properties", "m_fr_BE.properties", "other_de.properties", "m_.properties", "m_xyz1.properties", "m_de.txt");
        assertEquals(List.of("el", "fr"), TranslationBundles.languages("i18n/m.properties", siblings));
        assertEquals(List.of("de"), TranslationBundles.languages("m.txt", siblings));
        assertEquals(List.of("fr"), TranslationBundles.languages("m", List.of("m", "m_fr", "m_fr_BE")));
    }

    @Test
    void onlyFullValueReferencesAreParsed() {
        var reference = TranslationBundles.parseReference(" $TXT{a.b-c_1} ").orElseThrow();
        assertEquals("TXT", reference.name());
        assertEquals("a.b-c_1", reference.key());
        assertTrue(TranslationBundles.parseReference("Hello $TXT{a}").isEmpty());
        assertTrue(TranslationBundles.parseReference("$TXT{a} world").isEmpty());
        assertTrue(TranslationBundles.parseReference("$TXT{}").isEmpty());
        assertTrue(TranslationBundles.parseReference("$TXT").isEmpty());
        assertTrue(TranslationBundles.parseReference(null).isEmpty());
    }

    @Test
    void bundleTextsAreOverlaidByLocale() throws Exception {
        var files = Map.of(
                "m.properties", "a=base a\nb=base b\n",
                "m_fr.properties", "b=fr b\nc=fr c\n",
                "m_fr_BE.properties", "c=be c\n"
        );
        var texts = TranslationBundles.load("m.properties", "fr-BE", path -> java.util.Optional.ofNullable(files.get(path)).map(content -> content.getBytes(StandardCharsets.UTF_8))).orElseThrow();
        assertEquals(Map.of("a", "base a", "b", "fr b", "c", "be c"), texts);
        var roundTrip = TranslationBundles.parse(TranslationBundles.serialise(Map.of("k", "é = : \\ line\nbreak")));
        assertEquals("é = : \\ line\nbreak", roundTrip.get("k"));
    }

    /**
     * The messages of the session's log steps (without timestamps and session lifecycle messages).
     */
    private static List<String> logs(TestRunResult result) {
        return result.logMessages().stream()
                .map(message -> message.replaceFirst("^\\[[^\\]]*\\] \\w+\\s+- ", "").replaceAll("\\R$", ""))
                .filter(message -> !isLifecycleMessage(message))
                .toList();
    }

    /**
     * The session start/finish messages of the engine, in any of the languages used by these tests.
     */
    private static boolean isLifecycleMessage(String message) {
        for (var locale : List.of(java.util.Locale.ENGLISH, java.util.Locale.FRENCH)) {
            var finished = com.gitb.engine.utils.EngineTexts.text(locale, "log.session.finished", "");
            if (message.equals(com.gitb.engine.utils.EngineTexts.text(locale, "log.session.starting"))
                    || message.startsWith(finished.substring(0, finished.indexOf('[')))) {
                return true;
            }
        }
        return false;
    }

    private static String testSuiteDefinition(String id, String bundlePath) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <testsuite id="%s" xmlns="http://www.gitb.com/tdl/v1/">
                    <metadata>
                        <name>%s</name>
                        <version>1.0</version>
                    </metadata>
                    <translations>
                        <bundle name="TXT">%s</bundle>
                    </translations>
                </testsuite>
                """.formatted(id, id, bundlePath);
    }

    private static void stubBundle(String locationKey, String bundlePath, String locale, Map<String, String> texts) {
        var content = new String(TranslationBundles.serialise(new LinkedHashMap<>(texts)), StandardCharsets.UTF_8);
        stubResource(locationKey, TranslationBundles.RESERVED_TRANSLATIONS + ((locale == null) ? TranslationBundles.NO_LOCALE : locale) + "/" + bundlePath, content);
    }

    private static void stubResource(String locationKey, String resourcePath, String body) {
        try {
            stubFor(get(urlPathEqualTo("/resources/" + CODEC.encode(locationKey) + "/" + CODEC.encode(resourcePath)))
                    .willReturn(aResponse().withHeader("Content-Type", "text/plain; charset=UTF-8").withBody(body.getBytes(StandardCharsets.UTF_8))));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String classpathContent(String resource) throws Exception {
        try (var stream = TranslationsTest.class.getClassLoader().getResourceAsStream(resource)) {
            return new String(java.util.Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

}
