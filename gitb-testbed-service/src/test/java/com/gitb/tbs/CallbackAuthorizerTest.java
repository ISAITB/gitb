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

import com.gitb.engine.CallbackAuthorizer;
import com.gitb.engine.SessionManager;
import com.gitb.engine.testcase.TestCaseContext;
import com.gitb.tdl.HandlerApiType;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Tests for the authorisation of test service callbacks, in particular the transitional "API keys are optional" mode
 * in which a provided API key is always verified but a missing one is accepted.
 */
class CallbackAuthorizerTest {

    private static final String SESSION_ID = "session1";
    private static final String VALID_KEY = "valid-key";
    private static final String INVALID_KEY = "invalid-key";

    private MockedStatic<SessionManager> sessionManagerStatic;
    private TestCaseContext context;

    @BeforeEach
    void setUp() {
        var sessionManager = mock(SessionManager.class);
        context = mock(TestCaseContext.class);
        when(sessionManager.hasActiveSessions()).thenReturn(true);
        when(sessionManager.getContext(SESSION_ID)).thenReturn(context);
        when(sessionManager.isApiKeyExpectedForAnyTestSession(anyString())).thenAnswer(i -> VALID_KEY.equals(i.getArgument(0)));
        when(context.isApiKeyExpectedForTestSession(anyString())).thenAnswer(i -> VALID_KEY.equals(i.getArgument(0)));
        when(context.markCallbackWithoutApiKey(Mockito.any())).thenReturn(true);
        sessionManagerStatic = Mockito.mockStatic(SessionManager.class);
        sessionManagerStatic.when(SessionManager::getInstance).thenReturn(sessionManager);
    }

    @AfterEach
    void tearDown() {
        sessionManagerStatic.close();
        CallbackAuthorizer.getInstance().updateSettings(true, true, false, false);
    }

    private HttpServletRequest request(String apiKey) {
        var request = mock(HttpServletRequest.class);
        when(request.getHeader("ITB-API-KEY")).thenReturn(apiKey);
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");
        return request;
    }

    private void checkBoth(String apiKey) {
        var request = request(apiKey);
        CallbackAuthorizer.getInstance().checkRequestAccepted(HandlerApiType.REST, request);
        CallbackAuthorizer.getInstance().checkApiKeyAccepted(SESSION_ID, request);
    }

    @Test
    void apiKeysDisabledAcceptsAnything() {
        CallbackAuthorizer.getInstance().updateSettings(true, true, false, false);
        assertDoesNotThrow(() -> checkBoth(null));
        assertDoesNotThrow(() -> checkBoth(INVALID_KEY));
    }

    @Test
    void apiKeysRequiredRejectsMissingAndInvalidKeys() {
        CallbackAuthorizer.getInstance().updateSettings(true, true, true, false);
        assertDoesNotThrow(() -> checkBoth(VALID_KEY));
        assertThrows(CallbackAuthorizer.CallbackAuthorizationException.class, () -> checkBoth(null));
        assertThrows(CallbackAuthorizer.CallbackAuthorizationException.class, () -> checkBoth(INVALID_KEY));
    }

    @Test
    void apiKeysOptionalAcceptsMissingKeyButVerifiesProvidedKey() {
        CallbackAuthorizer.getInstance().updateSettings(true, true, true, true);
        assertDoesNotThrow(() -> checkBoth(VALID_KEY));
        assertDoesNotThrow(() -> checkBoth(null));
        // A provided key is verified in full at both levels.
        assertThrows(CallbackAuthorizer.CallbackAuthorizationException.class, () -> CallbackAuthorizer.getInstance().checkRequestAccepted(HandlerApiType.REST, request(INVALID_KEY)));
        assertThrows(CallbackAuthorizer.CallbackAuthorizationException.class, () -> CallbackAuthorizer.getInstance().checkApiKeyAccepted(SESSION_ID, request(INVALID_KEY)));
    }

    @Test
    void apiKeysOptionalHasNoEffectWhenApiKeysDisabled() {
        CallbackAuthorizer.getInstance().updateSettings(true, true, false, true);
        assertDoesNotThrow(() -> checkBoth(null));
        assertFalse(CallbackAuthorizer.getInstance().areCallbackApiKeysOptional(), "Optional mode must not be effective if API keys are disabled.");
    }
}
