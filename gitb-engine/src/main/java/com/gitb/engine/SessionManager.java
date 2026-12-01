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

package com.gitb.engine;

import com.gitb.engine.testcase.TestCaseContext;
import com.gitb.tdl.TestCase;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Created by serbay on 9/12/14.
 */
public class SessionManager {
    private static final Logger logger = LoggerFactory.getLogger(SessionManager.class);
	private static SessionManager instance;

	// All executing TestCase Contexts; sessionId -> testcase context map
	private final Map<String, TestCaseContext> contexts;
	private final Map<String, String> messagingSessionToTestSessionMap;
	private final Map<String, String> processingSessionToTestSessionMap;

	private SessionManager() {
		contexts = new ConcurrentHashMap<>();
		messagingSessionToTestSessionMap = new ConcurrentHashMap<>();
		processingSessionToTestSessionMap = new ConcurrentHashMap<>();
        logger.info("SessionManager has been initialized...");
		try {
			var sessionDataRoot = Path.of(TestEngineConfiguration.TEMP_STORAGE_LOCATION);
			if (Files.exists(sessionDataRoot)) {
				FileUtils.cleanDirectory(sessionDataRoot.toFile());
			}
		} catch (IOException e) {
			throw new IllegalStateException("Unable to clean temporary session storage", e);
		}
	}

	public synchronized static SessionManager getInstance() {
		if(instance == null)  {
			instance = new SessionManager();
		}
		return instance;
	}

	public boolean exists(String sessionId) {
		return contexts.containsKey(sessionId);
	}

	public boolean notExists(String sessionId) {
		return !exists(sessionId);
	}

    /**
     * Create a new testcase execution session
     */
	public String newSession(String testCaseId, String sessionIdToAssign) {
		String sessionId = sessionIdToAssign;
		if (sessionId == null || sessionId.isBlank()) {
			// Create a random UUID as the session id
			sessionId = UUID.randomUUID().toString();
		} else if (exists(sessionId)) {
			sessionId = UUID.randomUUID().toString();
            logger.warn("Ignoring requested session ID [{}] as it already exists. Using [{}] instead.", sessionIdToAssign, sessionId);
		}
		//Load the tdl:TestCase definition
        var testCaseDefinition = TestCaseManager.getTestCaseDescription(testCaseId);
        TestCase testCase = testCaseDefinition.testCase();
		// We need to maintain the TDL identifier as this is sent to remote services as metadata
		var testCaseIdentifier = testCase.getId();
        // Ensure we replace the text ID with the internal fully unique ID
		testCase.setId(testCaseId);
        //Create the test case context
		TestCaseContext testCaseContext = new TestCaseContext(testCase, testCaseIdentifier, sessionId);
		testCaseContext.setSuiteTranslations(testCaseDefinition.suiteTranslations());
        //Put the context into the map
		contexts.put(sessionId, testCaseContext);
        //Return the session id
		return sessionId;
	}

	/**
	 * Soft-copies the test case context for the source session id to the destination session id
	 * @param srcSessionId source session id
	 */
	public String duplicateSession(String srcSessionId) {
		String dstSessionId = UUID.randomUUID().toString();

		TestCaseContext testCaseContext = contexts.get(srcSessionId);
		contexts.put(dstSessionId, testCaseContext);

		return dstSessionId;
	}

	public void endSession(String sessionId) {
		TestCaseContext testCaseContext = contexts.get(sessionId);
		try {
			if (testCaseContext != null) {
				testCaseContext.destroy();
			}
		} finally {
			// The session must not remain registered, even if releasing its resources failed.
			contexts.remove(sessionId);
		}
	}

	public void destroy() {
		Collection<String> sessionIds = contexts.keySet();
		for (String sessionId : sessionIds) {
			endSession(sessionId);
		}
	}

    /**
     * Returns the TestCaseContext object for the given test execution session
     */
	public TestCaseContext getContext(String sessionId) {
		return contexts.get(sessionId);
	}

	public String getTestSessionForMessagingSession(String messagingSessionId) {
		return messagingSessionToTestSessionMap.get(messagingSessionId);
	}

	public String getTestSessionForProcessingSession(String processingSessionId) {
		if (processingSessionToTestSessionMap.containsKey(processingSessionId)) {
			return processingSessionToTestSessionMap.get(processingSessionId);
		} else if (exists(processingSessionId)) {
			// The processing session ID for a non-transactional process step is the test session ID itself.
			return processingSessionId;
		}
		return null;
	}

	public void removeMessagingSession(String messagingSessionId) {
		messagingSessionToTestSessionMap.remove(messagingSessionId);
	}

	public void removeProcessingSession(String processingSessionId) {
		processingSessionToTestSessionMap.remove(processingSessionId);
	}

	public void mapMessagingSessionToTestSession(String messagingSessionId, String testSessionId) {
		messagingSessionToTestSessionMap.put(messagingSessionId, testSessionId);
	}

	public void mapProcessingSessionToTestSession(String processingSessionId, String testSessionId) {
		processingSessionToTestSessionMap.put(processingSessionId, testSessionId);
	}

	public boolean isApiKeyExpectedForAnyTestSession(String apiKey) {
		return contexts.values().stream().anyMatch(ctx -> ctx.isApiKeyExpectedForTestSession(apiKey));
	}

	public boolean hasActiveSessions() {
		return !contexts.isEmpty();
	}

	/**
	 * Checks whether any currently active test session is configured for the given system API key (i.e. the SUT
	 * system under test uses this API key). Used to eagerly drop incoming asynchronous calls (e.g. HTTP/SOAP
	 * callbacks) that could never be matched to any parked test step.
	 *
	 * @param systemApiKey The system API key to check for.
	 * @return {@code true} if at least one active session is configured with this system API key.
	 */
	public boolean hasActiveSessionForSystem(String systemApiKey) {
		return hasActiveSessionForSystem(systemApiKey, null);
	}

	/**
	 * As {@link #hasActiveSessionForSystem(String)} but ignoring the session identified by {@code excludingSessionId}
	 * (if any). Used when a session is in the process of ending but may not yet have been removed from {@link #contexts}.
	 *
	 * @param systemApiKey The system API key to check for.
	 * @param excludingSessionId A session ID to disregard when checking, or {@code null} to consider all sessions.
	 * @return {@code true} if at least one other active session is configured with this system API key.
	 */
	public boolean hasActiveSessionForSystem(String systemApiKey, String excludingSessionId) {
		if (systemApiKey == null) {
			return false;
		}
		return contexts.entrySet().stream()
				.anyMatch(entry -> !entry.getKey().equals(excludingSessionId) && systemApiKey.equals(entry.getValue().getSystemApiKey()));
	}

}
