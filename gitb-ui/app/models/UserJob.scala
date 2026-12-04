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
 * A job triggered by a user from the UI and executed in the background (see managers.UserJobManager).
 *
 * @param jobType The job's type (models.Enums.UserJobType).
 * @param status The job's status (models.Enums.UserJobStatus).
 * @param resultName The name under which the result file is downloaded (for jobs producing a file).
 * @param resultContentType The content type of the result (if there is a result body).
 * @param resultStatus The HTTP status with which the result is returned (that of the error response for failed jobs).
 */
case class UserJob(id: String,
                   userId: Long,
                   jobType: Short,
                   status: Short,
                   createdAt: Timestamp,
                   completedAt: Option[Timestamp],
                   resultName: Option[String],
                   resultContentType: Option[String],
                   resultStatus: Option[Short])
