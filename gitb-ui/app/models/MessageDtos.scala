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

/** A recipient descriptor. If userIds is not empty the message is addressed only to these users of the described
 * organisation(s), otherwise to all their users. */
case class MessageTarget(targetType: Short, communityId: Option[Long], organisationId: Option[Long], userIds: List[Long] = Nil)

/** A user that may be individually addressed, within the organisation described by a recipient target of type targetType. */
case class MessageRecipientUser(id: Long,
                                // Not set if the current user may not see it.
                                name: Option[String], targetType: Short, organisationId: Long, organisationName: String,
                                // The username (or SSO email), set only for users that the current user may list.
                                identifier: Option[String])

/** The name of a message's recipient: the organisation or role, and the user for a personal delivery. */
case class MessageRecipientName(name: String, userName: Option[String])

case class ReceivedMessageListItem(id: Long, subject: Option[String], bodyPreview: Option[String],
                                   senderName: String, date: Timestamp, important: Boolean, read: Boolean,
                                   parentMessageId: Option[Long], personal: Boolean, canReply: Boolean)

case class SentMessageListItem(id: Long, subject: Option[String], bodyPreview: Option[String],
                               recipientName: String, recipientCount: Int, date: Timestamp, important: Boolean,
                               parentMessageId: Option[Long])

case class ReceivedMessageDetail(id: Long, subject: Option[String], body: Option[String],
                                 senderName: String, senderUserName: Option[String], date: Timestamp, important: Boolean,
                                 parentMessageId: Option[Long], personal: Boolean, canReply: Boolean)

case class SentMessageDetail(id: Long, subject: Option[String], body: Option[String],
                             recipientCount: Int, singleRecipient: Option[MessageRecipientName],
                             date: Timestamp, important: Boolean, parentMessageId: Option[Long])

case class MessageChainItem(id: Long, subject: Option[String], body: Option[String], date: Timestamp, important: Boolean,
                            senderName: String, senderUserName: Option[String], canReply: Boolean)

case class ReplyTargetInfo(targetType: Option[Short], communityId: Option[Long], communityName: Option[String],
                           organisationId: Option[Long], organisationName: Option[String],
                           // The sending user, set only if the replying user may address them individually.
                           senderUserId: Option[Long] = None, senderUserName: Option[String] = None)
