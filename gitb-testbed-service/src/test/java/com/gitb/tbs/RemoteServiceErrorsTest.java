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

import com.gitb.tr.BAR;
import com.gitb.tr.TAR;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static com.gitb.tbs.TdlTestHelper.*;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Errors returned by REST test services are added to the step report and the test session log, as SOAP faults are.
 */
class RemoteServiceErrorsTest extends BaseIntegrationTest {

    @BeforeAll
    static void stubAll() {
        for (var testCase : List.of("rse-verify", "rse-process", "rse-process-transaction", "rse-soap-auth")) {
            stubTdl(testCase, "tdl/rse/" + testCase + ".xml");
        }
    }

    @Test
    void validationErrorFromJsonMessage() throws Exception {
        stubModuleDefinition("/rse-v1");
        stubError("/rse-v1/validate", 500, "application/json", "{\"message\":\"Unknown validation type [nope].\",\"timestamp\":\"2026-01-01T00:00:00\"}");
        assertStepError("rse-verify", "/rse-v1", "Unknown validation type [nope].");
    }

    @Test
    void validationModuleDefinitionError() throws Exception {
        stubError("/rse-v2/getModuleDefinition", 401, "application/json", "{\"message\":\"Authentication failed\"}");
        assertStepError("rse-verify", "/rse-v2", "Authentication failed");
    }

    @Test
    void processingErrorFromProblemDetail() throws Exception {
        stubModuleDefinition("/rse-p1");
        stubError("/rse-p1/process", 400, "application/problem+json", "{\"title\":\"Bad Request\",\"status\":400,\"detail\":\"The operation is not supported.\"}");
        assertStepError("rse-process", "/rse-p1", "The operation is not supported.");
    }

    @Test
    void processingTransactionError() throws Exception {
        stubModuleDefinition("/rse-p2");
        stubError("/rse-p2/beginTransaction", 503, "application/json", "{\"error\":{\"message\":\"No more transactions can be started.\"}}");
        // Transaction steps are not presented, so (as for SOAP) the error is only found in the log.
        var result = run("rse-process-transaction", null, List.of(serviceUrl("/rse-p2")));
        result.assertFailed();
        assertLogged(result, "No more transactions can be started.");
    }

    @Test
    void messagingSendErrorFromPlainText() throws Exception {
        stubModuleDefinition("/rse-m1");
        stubFor(post(urlPathEqualTo("/rse-m1/initiate")).willReturn(okJson("{}")));
        stubFor(post(urlPathEqualTo("/rse-m1/finalize")).willReturn(aResponse().withStatus(204)));
        stubError("/rse-m1/send", 500, "text/plain; charset=UTF-8", "The recipient could not be reached.\n");
        stubMessagingTestCase("rse-send-1", "/rse-m1");
        var result = run("rse-send-1");
        result.assertFailed();
        assertReported(result, "The recipient could not be reached.");
        assertLogged(result, "The recipient could not be reached.");
    }

    @Test
    void messagingInitiateError() throws Exception {
        stubModuleDefinition("/rse-m2");
        stubError("/rse-m2/initiate", 500, "application/json", "{\"message\":\"The messaging session could not be created.\"}");
        stubMessagingTestCase("rse-send-2", "/rse-m2");
        var result = configureOnly("rse-send-2", List.of());
        assertEquals("The messaging session could not be created.", result.getErrorDescription());
    }

    @Test
    void errorFromSpringDefaultBody() throws Exception {
        stubModuleDefinition("/rse-v3");
        stubError("/rse-v3/validate", 500, "application/json", "{\"status\":500,\"error\":\"Internal Server Error\",\"path\":\"/validate\"}");
        assertStepError("rse-verify", "/rse-v3", "Internal Server Error");
    }

    @Test
    void statusCodeIsReportedForHtmlBody() throws Exception {
        stubModuleDefinition("/rse-v4");
        stubError("/rse-v4/validate", 502, "text/html", "<html><body>Bad gateway</body></html>");
        assertStepError("rse-verify", "/rse-v4", "Remote service returned non-success status code: 502");
    }

    @Test
    void statusCodeIsReportedForEmptyBody() throws Exception {
        stubModuleDefinition("/rse-v5");
        stubFor(post(urlPathEqualTo("/rse-v5/validate")).willReturn(aResponse().withStatus(500)));
        assertStepError("rse-verify", "/rse-v5", "Remote service returned non-success status code: 500");
    }

    @Test
    void statusCodeIsReportedForUnusableJsonBody() throws Exception {
        stubModuleDefinition("/rse-v6");
        stubError("/rse-v6/validate", 500, "application/json", "{\"message\": \"\", \"code\": 12}");
        assertStepError("rse-verify", "/rse-v6", "Remote service returned non-success status code: 500");
    }

    @Test
    void statusCodeIsReportedForInvalidJsonBody() throws Exception {
        stubModuleDefinition("/rse-v7");
        stubError("/rse-v7/validate", 500, "application/json", "{not json");
        assertStepError("rse-verify", "/rse-v7", "Remote service returned non-success status code: 500");
    }

    @Test
    void longMessagesAreTruncated() throws Exception {
        stubModuleDefinition("/rse-v8");
        stubError("/rse-v8/validate", 500, "text/plain", "a".repeat(20000));
        assertStepError("rse-verify", "/rse-v8", "a".repeat(10000) + "...");
    }

    @Test
    void rejectedWsdlCredentialsResultInASingleRequest() throws Exception {
        stubFor(any(urlPathEqualTo("/rse-s1/service")).willReturn(aResponse().withStatus(401).withHeader("WWW-Authenticate", "Basic realm=\"test\"")));
        assertStepError("rse-soap-auth", "/rse-s1/service?wsdl",
                "Unable to retrieve the WSDL of the test service using the configured basic authentication credentials (HTTP status 401)");
        assertEquals(1, requestCount(anyRequestedFor(urlPathEqualTo("/rse-s1/service"))));
    }

    private static void stubModuleDefinition(String servicePath) {
        stubFor(get(urlPathEqualTo(servicePath + "/getModuleDefinition")).willReturn(okJson("{\"module\":{\"id\":\"stub\"}}")));
    }

    private static void stubError(String path, int status, String contentType, String body) {
        var mapping = path.endsWith("/getModuleDefinition") ? get(urlPathEqualTo(path)) : post(urlPathEqualTo(path));
        stubFor(mapping.willReturn(aResponse().withStatus(status).withHeader("Content-Type", contentType).withBody(body)));
    }

    private static com.gitb.core.AnyContent serviceUrl(String servicePath) {
        return stringInput("svcUrl", "http://localhost:" + wireMockPort() + servicePath);
    }

    private static void assertStepError(String testCaseId, String servicePath, String expectedMessage) throws Exception {
        var result = run(testCaseId, null, List.of(serviceUrl(servicePath)));
        result.assertFailed();
        assertReported(result, expectedMessage);
        assertLogged(result, expectedMessage);
    }

    /**
     * The handlers of messaging steps are resolved when the session is configured (before inputs are applied), so the
     * service's address is set in the test case definition.
     */
    private static void stubMessagingTestCase(String testCaseId, String servicePath) throws IOException {
        try (var stream = Objects.requireNonNull(RemoteServiceErrorsTest.class.getClassLoader().getResourceAsStream("tdl/rse/rse-send.xml"))) {
            var definition = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("{{TEST_CASE_ID}}", testCaseId)
                    .replace("{{SERVICE_URL}}", "http://localhost:" + wireMockPort() + servicePath);
            stubFor(get(urlPathEqualTo("/tests/" + testCaseId + "/definition"))
                    .willReturn(aResponse().withHeader("Content-Type", "application/xml; charset=UTF-8").withBody(definition)));
        }
    }

    /** The step's report contains exactly the service's message. */
    private static void assertReported(TestRunResult result, String expectedMessage) {
        var errors = result.allStatuses().stream()
                .map(TestStepStatus::getReport)
                .filter(report -> report instanceof TAR tar && tar.getReports() != null)
                .flatMap(report -> ((TAR) report).getReports().getInfoOrWarningOrError().stream())
                .map(item -> item.getValue() instanceof BAR bar ? bar.getDescription() : null)
                .filter(Objects::nonNull)
                .toList();
        assertTrue(errors.contains(expectedMessage), () -> "Reported errors: " + errors);
    }

    /** As is the case for SOAP faults, the message is also added to the test session log. */
    private static void assertLogged(TestRunResult result, String expectedMessage) {
        var log = String.join("\n", result.logMessages());
        assertTrue(log.contains("[RemoteService]: " + expectedMessage), log);
    }

}
