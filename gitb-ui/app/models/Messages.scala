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

case class Messages(id: Long, subject: Option[String], body: Option[String], bodyText: Option[String],
                    createdAt: Timestamp, deletedBySenderAt: Option[Timestamp],
                    parentMessageId: Option[Long], threadId: Long,
                    senderId: Option[Long], senderNameSnapshot: String,
                    senderUserId: Option[Long], senderUserNameSnapshot: Option[String], important: Boolean, senderType: Short,
                    singleRecipientType: Option[Short], singleRecipientNameSnapshot: Option[String], recipientCount: Int,
                    singleRecipientUserNameSnapshot: Option[String])
