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

package com.gitb.repository;

import com.gitb.tdl.Scriptlet;
import com.gitb.tdl.TestSuite;

import java.io.InputStream;
import java.util.Map;

/**
 * Created by serbay on 9/10/14.
 */
public interface ITestCaseRepository {
	String getName();

	/**
	 * Get the definition of a test case.
	 *
	 * @param testCaseId The test case's ID.
	 * @return The definition or null if it was not found.
	 */
	TestCaseDefinition getTestCase(String testCaseId);
	Scriptlet getScriptlet(String from, String testCaseId, String scriptletPath);
	InputStream getTestArtifact(String from, String testCaseId, String artifactPath);

	/**
	 * Get the definition of a test suite.
	 *
	 * @param from The identifier of the test suite (null for the one of the test case).
	 * @param testCaseId The test case through which the lookup is made.
	 * @return The definition or null if it is not available (e.g. not supported by the repository).
	 */
	TestSuite getTestSuite(String from, String testCaseId);

	/**
	 * Get the texts of a translation bundle resolved for a locale (the bundle's base file overlaid with the language
	 * variants).
	 *
	 * @param from The identifier of the test suite holding the bundle (null for the one of the test case).
	 * @param testCaseId The test case through which the lookup is made.
	 * @param bundlePath The path of the bundle's base file.
	 * @param locale The locale (null to only consider the base file).
	 * @return The texts.
	 */
	Map<String, String> getTranslations(String from, String testCaseId, String bundlePath, String locale);

	/**
	 * Get the variant of a file that best matches a locale (the base file if no variant exists).
	 *
	 * @param from The identifier of the test suite holding the file (null for the one of the test case).
	 * @param testCaseId The test case through which the lookup is made.
	 * @param path The path of the base file.
	 * @param locale The locale (null to get the base file).
	 * @return The file's content.
	 */
	InputStream getLocalisedArtifact(String from, String testCaseId, String path, String locale);

	String healthCheck(String message) throws Exception;
}
