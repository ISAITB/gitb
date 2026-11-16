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

package models

import java.sql.Timestamp

/**
 * Show the result of conformance test for a specific test case for a vendor
 */
case class TestResult(
                       sessionId: String,
                       systemId:Option[Long],
                       system:Option[String],
                       organizationId:Option[Long],
                       organization:Option[String],
                       communityId:Option[Long],
                       community:Option[String],
                       testCaseId:Option[Long],
                       testCase:Option[String],
                       testSuiteId:Option[Long],
                       testSuite:Option[String],
                       actorId:Option[Long],
                       actor:Option[String],
                       specificationId:Option[Long],
                       specification:Option[String],
                       domainId:Option[Long],
                       domain:Option[String],
                       result:String,
                       startTime:Timestamp,
                       endTime:Option[Timestamp],
                       outputMessage: Option[String],
                       flagId: Option[Long],
                       // Reference to the recorded translations of the names above (see TestResultTexts); None if there are none.
                       textsId: Option[Long],
                       // The language of the session (None for sessions recorded before this was tracked, i.e. the default language).
                       locale: Option[String]
)

/**
 * A shared, immutable set of translations recorded for the names cached in a test session. The text is a JSON object
 * of the form {language: {field: text}}, with fields as defined in managers.TestResultTextsManager. The last used time
 * is that of the last session created with the set or of the last time it was found to be still referenced.
 */
case class TestResultTexts(id: Long, hash: String, texts: String, lastUsed: Timestamp)