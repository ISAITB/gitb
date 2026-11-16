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

package com.gitb.engine.repository;

import com.gitb.core.ErrorCode;
import com.gitb.core.ErrorInfo;
import com.gitb.engine.TestEngineConfiguration;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.utils.ErrorUtils;
import com.gitb.repository.ITestCaseRepository;
import com.gitb.repository.TestCaseDefinition;
import com.gitb.tdl.Scriptlet;
import com.gitb.tdl.TestCase;
import com.gitb.tdl.TestSuite;
import com.gitb.utils.HmacUtils;
import com.gitb.utils.TranslationBundles;
import com.gitb.utils.XMLUtils;
import org.apache.commons.codec.EncoderException;
import org.apache.commons.codec.net.URLCodec;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.transform.stream.StreamSource;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

/**
 * Created by serbay on 10/20/14.
 */
public class RemoteTestCaseRepository implements ITestCaseRepository {

	private static final Logger logger = LoggerFactory.getLogger(RemoteTestCaseRepository.class);

	@Override
	public String getName() {
		return "remote-repository";
	}

	@Override
	public TestCaseDefinition getTestCase(String testCaseId) {
		return getTestCaseResource(testCaseId);
	}

	@Override
	public Scriptlet getScriptlet(String from, String testCaseId, String scriptletPath) {
		return getXMLTestResource(from, testCaseId, Scriptlet.class, scriptletPath);
	}

	@Override
	public InputStream getTestArtifact(String from, String testCaseId, String artifactPath) {
		try {
			return getTestResource(toLocationKey(from, testCaseId), artifactPath);
		} catch (Exception e) {
			throw new GITBEngineInternalError("Unable to look up artifact at path [%s] from %s".formatted(artifactPath, (from == null)?"current test suite":"test suite [%s]".formatted(from)), e);
		}
	}

	@Override
	public TestSuite getTestSuite(String from, String testCaseId) {
		try (InputStream inputStream = getTestResource(toLocationKey(from, testCaseId), TranslationBundles.RESERVED_TEST_SUITE)) {
			return XMLUtils.unmarshal(TestSuite.class, new StreamSource(inputStream));
		} catch (GITBEngineInternalError e) {
			if (isNotFound(e)) {
				// Not available (e.g. a repository that does not provide test suite definitions).
				logger.debug("No test suite definition available for test case [{}] from {}", testCaseId, StringUtils.defaultIfBlank(from, "current test suite"));
				return null;
			}
			throw e;
		} catch (Exception e) {
			throw new GITBEngineInternalError(toErrorInfo(e, "Unexpected error while looking up test suite definition%s: %s".formatted((from == null)?"":" of test suite [%s]".formatted(from), rootMessage(e))), e);
		}
	}

	@Override
	public Map<String, String> getTranslations(String from, String testCaseId, String bundlePath, String locale) {
		var path = TranslationBundles.RESERVED_TRANSLATIONS + localeSegment(locale) + "/" + bundlePath;
		try (InputStream inputStream = getTestResource(toLocationKey(from, testCaseId), path)) {
			return TranslationBundles.parse(inputStream.readAllBytes());
		} catch (Exception e) {
			var message = "Unable to load translation bundle [%s]%s: %s".formatted(bundlePath, (from == null)?"":" from test suite [%s]".formatted(from), rootMessage(e));
			throw new GITBEngineInternalError(toErrorInfo(e, message), e);
		}
	}

	@Override
	public InputStream getLocalisedArtifact(String from, String testCaseId, String path, String locale) {
		try {
			return getTestResource(toLocationKey(from, testCaseId), TranslationBundles.RESERVED_LOCALISED + localeSegment(locale) + "/" + path);
		} catch (Exception e) {
			throw new GITBEngineInternalError("Unable to look up localised artifact at path [%s] from %s".formatted(path, (from == null)?"current test suite":"test suite [%s]".formatted(from)), e);
		}
	}

	private String localeSegment(String locale) {
		var normalised = TranslationBundles.normaliseLocale(locale);
		return (normalised == null)?TranslationBundles.NO_LOCALE:normalised;
	}

	private boolean isNotFound(GITBEngineInternalError error) {
		return error.getErrorInfo() != null && error.getErrorInfo().getErrorCode() == ErrorCode.ARTIFACT_NOT_FOUND;
	}

	@Override
	public String healthCheck(String message) throws Exception {
		try (InputStream stream = retrieveRemoteTestResource(message, TestEngineConfiguration.REPOSITORY_HEALTHCHECK_URL)) {
			return new String(stream.readAllBytes());
		}
	}

	private String toLocationKey(String from, String testCaseId) {
		String locationKey = testCaseId;
		if (from != null) {
			locationKey = from + "|" + testCaseId;
		}
		return locationKey;
	}

	private <T> T getXMLTestResource(String from, String testCaseId, Class<? extends T> clazz, String resourcePath) {
		try (InputStream inputStream = getTestResource(toLocationKey(from, testCaseId), resourcePath)) {
			if (inputStream != null) {
				return XMLUtils.unmarshal(clazz, new StreamSource(inputStream));
			} else {
				return null;
			}
		} catch (Exception e) {
            logger.error("Failed to look up resource path [{}] for test case [{}] from test suite [{}]", resourcePath, testCaseId, StringUtils.defaultString(from));
			var message = "Unexpected error while looking up resource [%s]%s: %s".formatted(resourcePath, (from == null)?"":" from test suite [%s]".formatted(from), rootMessage(e));
			throw new GITBEngineInternalError(toErrorInfo(e, message), e);
		}
	}

	private String rootMessage(Throwable error) {
		String message = null;
		if (error instanceof GITBEngineInternalError) {
			message = error.getMessage();
		}
		Throwable current = error;
		while (message == null && current != null) {
			message = current.getMessage();
			current = current.getCause();
		}
		if (message == null) {
			message = (error == null)?"":error.getClass().getSimpleName();
		}
		return message;
	}

	private ErrorInfo toErrorInfo(Throwable cause, String message) {
		var code = ErrorCode.INTERNAL_ERROR;
		if (cause instanceof GITBEngineInternalError internalError && internalError.getErrorInfo() != null && internalError.getErrorInfo().getErrorCode() != null) {
			code = internalError.getErrorInfo().getErrorCode();
		}
		return ErrorUtils.errorInfo(code, message);
	}

	private TestCaseDefinition getTestCaseResource(String testCaseId) {
		URLCodec codec = new URLCodec();
        String uri;
        try {
            uri = TestEngineConfiguration.TEST_CASE_REPOSITORY_URL.replace(":" + TestEngineConfiguration.TEST_ID_PARAMETER, codec.encode(testCaseId));
        } catch (EncoderException e) {
            throw new GITBEngineInternalError("Error encoding test case identifier", e);
        }
        try {
			var response = retrieveRemoteResponse(testCaseId, uri);
			try (InputStream inputStream = new ByteArrayInputStream(response.body())) {
				// A missing header (e.g. an older repository) means that we don't know and need to look at the test suite.
				var suiteTranslations = response.headers().firstValue(TranslationBundles.SUITE_TRANSLATIONS_HEADER).map(Boolean::valueOf).orElse(null);
				return new TestCaseDefinition(XMLUtils.unmarshal(TestCase.class, new StreamSource(inputStream)), suiteTranslations);
			}
		} catch (Exception e) {
			throw new GITBEngineInternalError(toErrorInfo(e, "Unexpected error while looking up test case definition: %s".formatted(rootMessage(e))), e);
		}
	}

	private InputStream getTestResource(String locationKey, String path) throws IOException, EncoderException {
		URLCodec codec = new URLCodec();
		String uri = TestEngineConfiguration.TEST_RESOURCE_REPOSITORY_URL
				.replace(":" + TestEngineConfiguration.TEST_ID_PARAMETER, codec.encode(locationKey))
				.replace(":" + TestEngineConfiguration.RESOURCE_ID_PARAMETER, codec.encode(path));

		return retrieveRemoteTestResource(locationKey, uri);
	}

	private InputStream retrieveRemoteTestResource(String resourceId, String uri) throws IOException {
		return new ByteArrayInputStream(retrieveRemoteResponse(resourceId, uri).body());
	}

	private HttpResponse<byte[]> retrieveRemoteResponse(String resourceId, String uri) throws IOException {
		logger.debug("Requesting test resource definition [{}]", uri);
		HmacUtils.TokenData tokenData = HmacUtils.getTokenData(resourceId);
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(uri))
				.header(HmacUtils.HMAC_HEADER_TOKEN, tokenData.getTokenValue())
				.header(HmacUtils.HMAC_HEADER_TIMESTAMP, tokenData.getTokenTimestamp())
				.GET()
				.build();
		try (HttpClient httpClient = HttpClient.newHttpClient()) {
			HttpResponse<byte[]> httpResponse = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
			if (httpResponse.statusCode() == 200) {
				return httpResponse;
			} else if (httpResponse.statusCode() == 404) {
				throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.ARTIFACT_NOT_FOUND, "Resource not found (HTTP status 404)"));
			} else {
				throw new GITBEngineInternalError("Unexpected response returned while looking up resource: %s".formatted(httpResponse.statusCode()));
			}
		} catch (GITBEngineInternalError e) {
			throw e;
		} catch (Exception e) {
			logger.debug("Resource lookup retrieval failure", e);
			throw new GITBEngineInternalError("Resource lookup retrieval failure", e);
		}

	}
}
