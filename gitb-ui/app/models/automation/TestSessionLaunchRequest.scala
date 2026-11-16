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

package models.automation

case class TestSessionLaunchRequest(
  organisation: String,
  system: Option[String],
  actor: Option[String],
  testSuite: List[String],
  testCase: List[String],
  inputMapping: List[InputMapping],
  forceSequentialExecution: Boolean,
  waitForCompletion: Boolean,
  maximumWaitTime: Option[Long],
  executionDelay: Option[Long],
  // The requested language of the sessions (resolved to an available language by the controller).
  locale: Option[String]
) {}
