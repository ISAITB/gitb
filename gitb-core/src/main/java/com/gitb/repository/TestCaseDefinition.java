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

import com.gitb.tdl.TestCase;

/**
 * A test case's definition as provided by the test case repository.
 *
 * @param testCase The test case.
 * @param suiteTranslations Whether the test case's test suite declares suite-level translation bundles: true or false if
 *                          the repository knows this, null if it does not (in which case the test suite's definition
 *                          needs to be looked up to find out).
 */
public record TestCaseDefinition(TestCase testCase, Boolean suiteTranslations) {
}
