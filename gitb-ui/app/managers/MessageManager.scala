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

package managers

import actors.BulkTaskActor
import actors.events.messaging.CreateMessageUnreadStatus
import exceptions.{ErrorCodes, InvalidRequestException}
import managers.MessageManager.{Delivery, MessageSenderVisibility, MessagingRights, OrganisationSelection, ViewerUserContext}
import models.Enums.{MessagePeerType, MessageTargetType, UserRole}
import models._
import org.apache.pekko.actor.ActorSystem
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import config.Configurations
import utils.{HtmlUtil, TimeUtil}

import javax.inject.{Inject, Singleton}
import scala.annotation.tailrec
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}

object MessageManager {

  case class MessageSenderVisibility(allowOrganisationSenderNames: Boolean, allowAdminSenderNames: Boolean)
  case class ViewerUserContext(orgId: Long, isTestBedAdmin: Boolean, isCommunityAdmin: Boolean)

  /** A user's role and the settings of their community that determine what they can do with internal messages. */
  private case class MessagingRights(userId: Long, role: Short, organisationId: Long, communityId: Long,
                                     allowMessages: Boolean, allowOrganisationMessages: Boolean, allowUserManagement: Boolean,
                                     allowAdminSenderNames: Boolean, allowOrganisationSenderNames: Boolean) {

    def isTestBedAdmin: Boolean = role == UserRole.SystemAdmin.id
    def isCommunityAdmin: Boolean = role == UserRole.CommunityAdmin.id
    def isOrganisationUser: Boolean = !isTestBedAdmin && !isCommunityAdmin

    /** Whether the user can list the users of their organisation (as in the organisation's users tab). */
    def managesColleagues: Boolean = role == UserRole.VendorAdmin.id && allowUserManagement

    /** Whether the names of colleagues (as senders or recipients) are presented to the user. */
    def seesColleagueNames: Boolean = managesColleagues || allowOrganisationSenderNames

    /** Whether the user can reply to the message: not if it is a colleague's and sending within the organisation is disabled. */
    def canReplyTo(message: Messages): Boolean = {
      !isOrganisationUser || allowOrganisationMessages || !message.senderId.contains(organisationId) || message.senderUserId.contains(userId)
    }

  }

  private case class Delivery(organisationId: Long, userId: Option[Long], userName: Option[String])

  /** The organisations selected by a recipient target that doesn't name one. Criteria that are not set match any organisation. */
  private case class OrganisationSelection(communityId: Option[Long] = None, administrators: Option[Boolean] = None, excludedId: Option[Long] = None) {

    def matches(organisationId: Long, organisationCommunityId: Long, administrator: Boolean): Boolean = {
      communityId.forall(_ == organisationCommunityId) && administrators.forall(_ == administrator) && !excludedId.contains(organisationId)
    }

  }
}

/**
 * Manages the internal (organisation-to-organisation) messaging feature: messages and their per-
 * recipient delivery/read state ("My messages" screen). See MessageService for the REST endpoints and
 * AuthorizationManager for the send-time recipient authorisation.
 */
@Singleton
class MessageManager @Inject() (dbConfigProvider: DatabaseConfigProvider, actorSystem: ActorSystem, i18nManager: I18nManager)
                                (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  /** Cap applied to the body preview shown in the message listing, to keep list payloads bounded. */
  private val PreviewMaxLength = 300
  private val Logger = LoggerFactory.getLogger(classOf[MessageManager])

  private def previewText(bodyText: Option[String]): Option[String] = {
    bodyText.map { text =>
      if (text.length > PreviewMaxLength) text.take(PreviewMaxLength) + "…" else text
    }
  }

  /**
   * The kind of organisation `org` is, from a messaging point of view - captured once at send time.
   */
  private def peerType(isAdminOrganisation: Boolean, orgCommunityId: Long): Short = {
    if (!isAdminOrganisation) MessagePeerType.Organisation.id.toShort
    else if (orgCommunityId == Constants.DefaultCommunityId) MessagePeerType.TestBedAdmin.id.toShort
    else MessagePeerType.CommunityAdmin.id.toShort
  }

  /**
   * The frozen snapshot text recorded for an organisation at send time, by its peer type.
   */
  private def peerNameSnapshot(peerType: Short, orgFullName: String, communityFullName: String): String = {
    val name = MessagePeerType(peerType) match {
      case MessagePeerType.Organisation => orgFullName
      case MessagePeerType.CommunityAdmin => communityFullName
      case MessagePeerType.TestBedAdmin => "Test Bed administrator"
    }
    if (name.length > 254) name.take(254) else name
  }

  /**
   * Viewer-facing organisation/community display name for a sender or recipient.
   */
  private def resolvePeerDisplayName(peerType: Short, nameSnapshot: String, viewerIsTestBedAdmin: Boolean, language: String): String = {
    MessagePeerType(peerType) match {
      case MessagePeerType.CommunityAdmin =>
        if (viewerIsTestBedAdmin) i18nManager.text(language, "messages.peer.communityAdminNamed", Map("name" -> nameSnapshot)) else i18nManager.text(language, "messages.peer.communityAdmin")
      case MessagePeerType.TestBedAdmin => i18nManager.text(language, "messages.peer.testBedAdmin")
      case MessagePeerType.Organisation => nameSnapshot
    }
  }

  /**
   * Whether a message sender user's name should be revealed to the requesting viewer.
   */
  private def resolveSenderUserName(senderType: Short, senderUserNameSnapshot: Option[String],
                                     viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean,
                                    senderVisibility: MessageSenderVisibility): Option[String] = {
    senderUserNameSnapshot.filter(_.nonEmpty).flatMap { name =>
      if (viewerIsTestBedAdmin) {
        // See all users' names
        Some(name)
      } else if (viewerIsCommunityAdmin) {
        // See all users' names except the Test Bed admin's
        if (senderType == MessagePeerType.TestBedAdmin.id.toShort) None else Some(name)
      } else {
        // Depends on community permissions, however Test Bed admin is always hidden.
        MessagePeerType(senderType) match {
          case MessagePeerType.Organisation => if (senderVisibility.allowOrganisationSenderNames) Some(name) else None
          case MessagePeerType.CommunityAdmin => if (senderVisibility.allowAdminSenderNames) Some(name) else None
          case MessagePeerType.TestBedAdmin => None
        }
      }
    }
  }

  /**
   * Viewer-facing name of a message recipient. For personal deliveries this includes the user's name, if the viewer
   * is allowed to see it (following the rules applicable to sender names).
   */
  private def resolveRecipientName(recipientType: Short, nameSnapshot: String, userNameSnapshot: Option[String],
                                   viewer: ViewerUserContext, visibility: MessageSenderVisibility, language: String): MessageRecipientName = {
    MessageRecipientName(
      resolvePeerDisplayName(recipientType, nameSnapshot, viewer.isTestBedAdmin, language),
      resolveSenderUserName(recipientType, userNameSnapshot, viewer.isTestBedAdmin, viewer.isCommunityAdmin, visibility)
    )
  }

  /** Whether the delivery is one that the user can see: one for all users of their organisation, or one for them. */
  private def isDeliveredToUser(recipient: PersistenceSchema.MessageRecipientsTable, userId: Long): Rep[Boolean] = {
    !recipient.personal || recipient.recipientUserId.map(_ === userId).getOrElse(false)
  }

  private def loadMessagingRights(userId: Long): DBIO[MessagingRights] = {
    PersistenceSchema.users
      .join(PersistenceSchema.organizations).on(_.organization === _.id)
      .join(PersistenceSchema.communities).on(_._2.community === _.id)
      .filter(_._1._1.id === userId)
      .map(x => (x._1._1.role, x._1._2.id, x._2.id, x._2.allowInternalMessages, x._2.allowOrganisationMessages, x._2.allowUserManagement,
        x._2.allowAdminSenderNames, x._2.allowOrganisationSenderNames))
      .result
      .headOption
      .map {
        case Some(x) => MessagingRights(userId, x._1, x._2, x._3, x._4, x._5, x._6, x._7, x._8)
        case None => throw new IllegalArgumentException("User not found")
      }
  }

  /**
   * The kinds of recipient targets for which the given user may list users to address individually.
   */
  private def listableTargetTypes(rights: MessagingRights): Set[Short] = {
    val types = if (rights.isTestBedAdmin) {
      Set(MessageTargetType.CommunityAdmin, MessageTargetType.TestBedAdmin, MessageTargetType.Organisation)
    } else if (rights.isCommunityAdmin) {
      Set(MessageTargetType.CommunityAdmin, MessageTargetType.Organisation)
    } else if (rights.managesColleagues && rights.allowMessages && rights.allowOrganisationMessages) {
      Set(MessageTargetType.OwnOrganisation)
    } else {
      Set.empty[MessageTargetType.Value]
    }
    types.map(_.id.toShort)
  }

  private def findMessage(messageId: Option[Long]): DBIO[Option[Messages]] = {
    messageId match {
      case Some(id) => PersistenceSchema.messages.filter(_.id === id).result.headOption
      case None => DBIO.successful(None)
    }
  }

  /** The other user that sent the message being replied to, who can always be addressed individually. */
  private def replySender(rights: MessagingRights, parent: Option[Messages]): Option[Long] = {
    parent.flatMap(_.senderUserId).filter(_ != rights.userId)
  }

  /**
   * Whether the sender may use the provided targets for their new message (or reply), considering the settings applicable
   * to messages within organisations and to individual users. Individual users need to belong to the target's
   * organisation, and either be listable by the sender or be the sender of the message being replied to.
   */
  def areRecipientsAllowed(senderUserId: Long, targets: List[MessageTarget], parentMessageId: Option[Long]): Future[Boolean] = {
    val userTargets = targets.filter(_.userIds.nonEmpty)
    DB.run(
      for {
        rights <- loadMessagingRights(senderUserId)
        parent <- findMessage(parentMessageId)
        targetOrganisations <- resolveTargetOrganisations(rights.organisationId, rights.communityId, userTargets)
        userOrganisations <- loadUserOrganisations(userTargets.flatMap(_.userIds).toSet)
      } yield {
        val usersAddressable = userTargets.forall { target =>
          listableTargetTypes(rights).contains(target.targetType) || replySender(rights, parent).exists(x => target.userIds.toSet == Set(x))
        }
        val usersBelong = targetOrganisations.forall { case (target, orgIds) =>
          target.userIds.forall(userId => userOrganisations.get(userId).exists(orgIds.contains))
        }
        val organisationTargetAllowed = !rights.isOrganisationUser || rights.allowOrganisationMessages ||
          !targets.exists(_.targetType == MessageTargetType.OwnOrganisation.id.toShort)
        organisationTargetAllowed && parent.forall(rights.canReplyTo) && usersAddressable && usersBelong
      }
    )
  }

  /**
   * The users that the sender can individually address given the selected recipient targets. Users of organisations
   * that are also addressed as a whole through a broadcast target are not included. For targets whose users can't be
   * listed, only the sender of the message being replied to is returned.
   */
  def getRecipientUsers(senderUserId: Long, targets: List[MessageTarget], parentMessageId: Option[Long]): Future[List[MessageRecipientUser]] = {
    DB.run(
      for {
        rights <- loadMessagingRights(senderUserId)
        parent <- findMessage(parentMessageId)
        broadcastOrgIds <- resolveTargets(rights.organisationId, rights.communityId, targets.filter(t => isBroadcast(t.targetType)))
        users <- getTargetUsers(rights, parent, targets.filterNot(t => isBroadcast(t.targetType)), broadcastOrgIds)
      } yield users
    )
  }

  /** The users of the provided targets that the user can address individually, loaded together for all targets. */
  private def getTargetUsers(rights: MessagingRights, parent: Option[Messages], targets: List[MessageTarget], excludedOrgIds: Set[Long]): DBIO[List[MessageRecipientUser]] = {
    val listableTypes = listableTargetTypes(rights)
    val sender = replySender(rights, parent)
    // Targets whose users can't be listed only provide the sender of the message being replied to.
    val applicableTargets = targets.filter(t => listableTypes.contains(t.targetType) || sender.isDefined)
    val onlyUser = if (applicableTargets.exists(t => listableTypes.contains(t.targetType))) None else sender
    for {
      targetOrganisations <- resolveTargetOrganisations(rights.organisationId, rights.communityId, applicableTargets)
      orgIds <- excludeOrganisationsWithoutMessages(targetOrganisations.flatMap(_._2).toSet -- excludedOrgIds)
      users <- if (orgIds.isEmpty) DBIO.successful(Seq.empty) else {
        PersistenceSchema.users
          .join(PersistenceSchema.organizations).on(_.organization === _.id)
          .filter(_._2.id inSet orgIds)
          .filter(_._1.id =!= rights.userId)
          .filterOpt(onlyUser)(_._1.id === _)
          .filterIf(Configurations.DEMOS_ENABLED)(_._1.id =!= Configurations.DEMOS_ACCOUNT)
          .map(x => (x._1.id, x._1.name, x._2.id, x._2.fullname, x._1.email, x._1.ssoEmail))
          .result
      }
    } yield {
      targetOrganisations.flatMap { case (target, targetOrgIds) =>
        val listable = listableTypes.contains(target.targetType)
        users
          .filter { case (id, _, orgId, _, _, _) => targetOrgIds.contains(orgId) && (listable || sender.contains(id)) }
          .map { case (id, name, orgId, orgName, email, ssoEmail) =>
            if (listable) {
              val identifier = if (Configurations.AUTHENTICATION_SSO_ENABLED) ssoEmail.getOrElse(email) else email
              MessageRecipientUser(id, Some(name), target.targetType, orgId, orgName, Some(identifier))
            } else {
              val visibleName = parent.flatMap(p => resolveSenderUserName(p.senderType, Some(name), rights.isTestBedAdmin, rights.isCommunityAdmin, senderVisibility(rights)))
              MessageRecipientUser(id, visibleName, target.targetType, orgId, orgName, None)
            }
          }
      }.distinctBy(_.id)
    }
  }

  /** The organisation of each of the provided users (users that don't exist are not included). */
  private def loadUserOrganisations(userIds: Set[Long]): DBIO[Map[Long, Long]] = {
    if (userIds.isEmpty) {
      DBIO.successful(Map.empty)
    } else {
      PersistenceSchema.users.filter(_.id inSet userIds).map(x => (x.id, x.organization)).result.map(_.toMap)
    }
  }

  private def isBroadcast(targetType: Short): Boolean = {
    MessageTargetType.apply(targetType) match {
      case MessageTargetType.AllCommunityMembers | MessageTargetType.AllCommunityAdmins | MessageTargetType.AllOrganisations |
           MessageTargetType.AllUsers | MessageTargetType.AllCommunityUsers => true
      case _ => false
    }
  }

  /**
   * The deliveries that a message with the provided targets consists of. An organisation that is addressed as a whole
   * does not additionally receive deliveries for its individual users.
   */
  private def resolveDeliveries(senderOrgId: Long, senderCommunityId: Long, targets: List[MessageTarget]): DBIO[List[Delivery]] = {
    val (userTargets, organisationTargets) = targets.partition(_.userIds.nonEmpty)
    for {
      organisationIds <- resolveTargets(senderOrgId, senderCommunityId, organisationTargets).flatMap(excludeOrganisationsWithoutMessages)
      targetOrganisations <- resolveTargetOrganisations(senderOrgId, senderCommunityId, userTargets)
      // Organisations addressed as a whole (or not accepting messages) receive no deliveries for individual users.
      userOrgIds <- excludeOrganisationsWithoutMessages(targetOrganisations.flatMap(_._2).toSet -- organisationIds)
      users <- if (userOrgIds.isEmpty) DBIO.successful(Seq.empty) else {
        PersistenceSchema.users
          .filter(_.id inSet userTargets.flatMap(_.userIds).toSet)
          .filter(_.organization inSet userOrgIds)
          .map(x => (x.organization, x.id, x.name))
          .result
      }
    } yield {
      // Each user must be of the organisation of a target that refers to them.
      val targetedUsers = users.filter { case (orgId, userId, _) =>
        targetOrganisations.exists { case (target, orgIds) => orgIds.contains(orgId) && target.userIds.contains(userId) }
      }
      organisationIds.toList.map(Delivery(_, None, None)) ++
        targetedUsers.map(x => Delivery(x._1, Some(x._2), Some(x._3.take(254))))
    }
  }

  private def senderVisibility(rights: MessagingRights): MessageSenderVisibility = {
    MessageSenderVisibility(rights.seesColleagueNames, rights.allowAdminSenderNames)
  }

  /**
   * Which sender names are presented to an organisation user (what administrators see does not depend on settings).
   */
  private def loadSenderNamePermissions(userId: Long, viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean, needed: Boolean): DBIO[MessageSenderVisibility] = {
    if (!needed || viewerIsTestBedAdmin || viewerIsCommunityAdmin) {
      DBIO.successful(MessageSenderVisibility(allowOrganisationSenderNames = false, allowAdminSenderNames = false))
    } else {
      loadMessagingRights(userId).map(senderVisibility)
    }
  }

  /**
   * The organisations of a recipient target: either directly the ones it names, or else how to select them.
   */
  private def organisationsOfTarget(senderOrgId: Long, senderCommunityId: Long, target: MessageTarget): Either[Set[Long], OrganisationSelection] = {
    MessageTargetType.apply(target.targetType) match {
      case MessageTargetType.OwnOrganisation => Left(Set(senderOrgId))
      case MessageTargetType.Organisation => Left(target.organisationId.toSet)
      case MessageTargetType.CommunityAdmin => Right(OrganisationSelection(communityId = Some(target.communityId.getOrElse(senderCommunityId)), administrators = Some(true)))
      case MessageTargetType.TestBedAdmin => Right(OrganisationSelection(communityId = Some(Constants.DefaultCommunityId), administrators = Some(true)))
      case MessageTargetType.AllCommunityMembers => Right(OrganisationSelection(communityId = Some(target.communityId.getOrElse(senderCommunityId)), administrators = Some(false)))
      case MessageTargetType.AllCommunityAdmins => Right(OrganisationSelection(administrators = Some(true), excludedId = Some(Constants.DefaultCommunityId)))
      case MessageTargetType.AllOrganisations => Right(OrganisationSelection(administrators = Some(false)))
      case MessageTargetType.AllUsers => Right(OrganisationSelection())
      case MessageTargetType.AllCommunityUsers => target.communityId.map(id => Right(OrganisationSelection(communityId = Some(id)))).getOrElse(Left(Set.empty))
    }
  }

  /** The organisations described by each of the provided targets, loaded with (at most) one query for all of them. */
  private def resolveTargetOrganisations(senderOrgId: Long, senderCommunityId: Long, targets: List[MessageTarget]): DBIO[List[(MessageTarget, Set[Long])]] = {
    val targetOrganisations = targets.map(target => target -> organisationsOfTarget(senderOrgId, senderCommunityId, target))
    val selections = targetOrganisations.flatMap(_._2.toOption)
    val organisations: DBIO[Seq[(Long, Long, Boolean)]] = if (selections.isEmpty) {
      DBIO.successful(Seq.empty)
    } else {
      // Limit the query with the criteria that all selections have.
      val communityIds = Some(selections.flatMap(_.communityId)).filter(_.size == selections.size)
      val administrators = selections.head.administrators.filter(x => selections.forall(_.administrators.contains(x)))
      PersistenceSchema.organizations
        .filterOpt(communityIds)((o, ids) => o.community inSet ids)
        .filterOpt(administrators)(_.adminOrganization === _)
        .map(o => (o.id, o.community, o.adminOrganization))
        .result
    }
    organisations.map { rows =>
      targetOrganisations.map {
        case (target, Left(organisationIds)) => target -> organisationIds
        case (target, Right(selection)) => target -> rows.filter(x => selection.matches(x._1, x._2, x._3)).map(_._1).toSet
      }
    }
  }

  /**
   * Resolves recipient descriptors to a set of organisation ids.
   */
  private def resolveTargets(senderOrgId: Long, senderCommunityId: Long, targets: List[MessageTarget]): DBIO[Set[Long]] = {
    resolveTargetOrganisations(senderOrgId, senderCommunityId, targets).map(_.flatMap(_._2).toSet)
  }

  /**
   * Removes from the provided organisation ids the (non-administrator) organisations of communities whose organisation
   * users are not allowed to use internal messages. This applies to the recipients of new messages, including all
   * broadcast targets (e.g. all organisations, all users), but not to the search of existing messages.
   */
  private def excludeOrganisationsWithoutMessages(orgIds: Set[Long]): DBIO[Set[Long]] = {
    if (orgIds.isEmpty) {
      DBIO.successful(orgIds)
    } else {
      PersistenceSchema.organizations
        .join(PersistenceSchema.communities).on(_.community === _.id)
        .filter(_._1.id inSet orgIds)
        .filter(_._1.adminOrganization === false)
        .filter(_._2.allowInternalMessages === false)
        .map(_._1.id)
        .result
        .map(excluded => orgIds -- excluded)
    }
  }

  /**
   * Checks whether any of the provided (explicitly targeted) organisations or communities are such that internal messages
   * are disabled for their organisation users. Administrator organisations are never considered as disabled.
   */
  def isMessagingDisabledForAnyTarget(organisationIds: Set[Long], communityIds: Set[Long]): Future[Boolean] = {
    if (organisationIds.isEmpty && communityIds.isEmpty) {
      Future.successful(false)
    } else {
      DB.run(
        for {
          disabledOrganisations <- if (organisationIds.isEmpty) DBIO.successful(0) else {
            PersistenceSchema.organizations
              .join(PersistenceSchema.communities).on(_.community === _.id)
              .filter(_._1.id inSet organisationIds)
              .filter(_._1.adminOrganization === false)
              .filter(_._2.allowInternalMessages === false)
              .length
              .result
          }
          disabledCommunities <- if (communityIds.isEmpty) DBIO.successful(0) else {
            PersistenceSchema.communities
              .filter(_.id inSet communityIds)
              .filter(_.allowInternalMessages === false)
              .length
              .result
          }
        } yield disabledOrganisations > 0 || disabledCommunities > 0
      )
    }
  }

  private def prepareBody(rawBody: Option[String]): (Option[String], Option[String]) = {
    val sanitizedBody = rawBody.map(HtmlUtil.sanitizeMinimalEditorContent).filter(_.nonEmpty)
    val bodyText = sanitizedBody.map(HtmlUtil.toPlainText).filter(_.nonEmpty)
    (sanitizedBody, bodyText)
  }

  def createMessage(senderUserId: Long, subject: Option[String], rawBody: Option[String], important: Boolean, targets: List[MessageTarget]): Future[Long] = {
    val (sanitizedBody, bodyText) = prepareBody(rawBody)
    DB.run(createMessageInternal(senderUserId, subject.filter(_.nonEmpty), sanitizedBody, bodyText, important, Left(targets), None).transactionally)
      .map { messageId => dispatchUnreadStatusCreation(messageId, senderUserId); messageId }
  }

  def createMessageReply(senderUserId: Long, parentMessageId: Long, subject: Option[String], rawBody: Option[String], important: Boolean, targets: List[MessageTarget]): Future[Long] = {
    val (sanitizedBody, bodyText) = prepareBody(rawBody)
    DB.run(
      (for {
        messageId <- createMessageInternal(senderUserId, subject.filter(_.nonEmpty), sanitizedBody, bodyText, important, Left(targets), Some(parentMessageId))
      } yield messageId).transactionally
    ).map { messageId => dispatchUnreadStatusCreation(messageId, senderUserId); messageId }
  }

  /**
   * Fire-and-forget dispatch to BulkTaskActor, called only once the message and its recipient rows have
   * actually been committed (never from inside the DBIO transaction itself) - see createUnreadStatusRows
   * for what runs on the other end.
   */
  private def dispatchUnreadStatusCreation(messageId: Long, senderUserId: Long): Unit = {
    actorSystem.actorSelection(s"/user/${BulkTaskActor.actorName}") ! CreateMessageUnreadStatus(messageId, senderUserId)
  }

  private[managers] def createMessageInternal(senderUserId: Long, subject: Option[String], body: Option[String], bodyText: Option[String], important: Boolean, targetsOrRecipients: Either[List[MessageTarget], Set[Long]], parentMessageId: Option[Long]): DBIO[Long] = {
    val now = TimeUtil.getCurrentTimestamp()
    for {
      (senderOrgId, senderCommunityId, senderCommunityFullName, senderOrgIsAdmin, senderOrgFullName, senderUserName) <- PersistenceSchema.users
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .join(PersistenceSchema.communities).on(_._2.community === _.id)
        .filter(_._1._1.id === senderUserId)
        .map(x => (x._1._2.id, x._1._2.community, x._2.fullname, x._1._2.adminOrganization, x._1._2.fullname, x._1._1.name))
        .result
        .head
      deliveries <- targetsOrRecipients match {
        case Left(targets) => resolveDeliveries(senderOrgId, senderCommunityId, targets)
        case Right(ids) => DBIO.successful(ids.toList.map(Delivery(_, None, None)))
      }
      // The type and name of each recipient organisation.
      recipientOrganisations <- PersistenceSchema.organizations
        .join(PersistenceSchema.communities).on(_.community === _.id)
        .filter(_._1.id inSet deliveries.map(_.organisationId).toSet)
        .map(x => (x._1.id, x._1.adminOrganization, x._1.fullname, x._2.id, x._2.fullname))
        .result
        .map { result =>
          // Recipients may be filtered out if they belong to communities that don't allow internal messages.
          if (result.isEmpty) throw InvalidRequestException(ErrorCodes.INVALID_PARAM, I18nMessage("error.message.noRecipients"))
          result.map { case (orgId, isAdmin, orgFullName, communityId, communityName) =>
            val recipientType = peerType(isAdmin, communityId)
            orgId -> (recipientType, peerNameSnapshot(recipientType, orgFullName, communityName))
          }.toMap
        }
      parentThreadId <- parentMessageId match {
        case Some(pid) => PersistenceSchema.messages.filter(_.id === pid).map(_.threadId).result.headOption
        case None => DBIO.successful(None)
      }
      messageId <- {
        val senderType = peerType(senderOrgIsAdmin, senderCommunityId)
        val senderName = peerNameSnapshot(senderType, senderOrgFullName, senderCommunityFullName)
        val recipientCount = deliveries.size
        val singleDelivery = if (recipientCount == 1) deliveries.headOption else None
        val singleRecipient = singleDelivery.map(x => recipientOrganisations(x.organisationId))
        PersistenceSchema.insertMessage += Messages(0L, subject, body, bodyText, now, None, parentMessageId, parentThreadId.getOrElse(0L), Some(senderOrgId), senderName, Some(senderUserId), Some(senderUserName).filter(_.nonEmpty), important, senderType, singleRecipient.map(_._1), singleRecipient.map(_._2), recipientCount, singleDelivery.flatMap(_.userName))
      }
      _ <- if (parentThreadId.isEmpty) PersistenceSchema.messages.filter(_.id === messageId).map(_.threadId).update(messageId) else DBIO.successful(())
      _ <- {
        val recipientRows = deliveries.map { delivery =>
          val (recipientType, recipientName) = recipientOrganisations(delivery.organisationId)
          MessageRecipients(0L, messageId, Some(delivery.organisationId), recipientName, now, None, recipientType, delivery.userId.isDefined, delivery.userId, delivery.userName)
        }
        if (recipientRows.isEmpty) DBIO.successful(()) else PersistenceSchema.messageRecipients ++= recipientRows
      }
    } yield messageId
  }

  /**
   * Fans out a MessageUnreadStatus row for every user of every recipient organisation of `messageId`,
   * except `excludeUserId` (the sender).
   */
  def createUnreadStatusRows(messageId: Long, excludeUserId: Long): Future[(Option[String], Set[Long])] = {
    DB.run(
      (for {
        subject <- PersistenceSchema.messages.filter(_.id === messageId).map(_.subject).result.headOption.map(_.flatten)
        recipientRows <- PersistenceSchema.messageRecipients.filter(_.messageId === messageId).map(r => (r.id, r.recipientId, r.personal, r.recipientUserId)).result
        userIds <- insertUnreadStatusRows(recipientRows, excludeUserId)
      } yield (subject, userIds)).transactionally
    )
  }

  private def insertUnreadStatusRows(recipientRows: Seq[(Long, Option[Long], Boolean, Option[Long])], excludeUserId: Long): DBIO[Set[Long]] = {
    val recipientOrgIds = recipientRows.flatMap(_._2).toSet
    if (recipientOrgIds.isEmpty) {
      DBIO.successful(Set.empty[Long])
    } else {
      PersistenceSchema.users
        .filter(_.organization inSet recipientOrgIds)
        .map(u => (u.id, u.organization))
        .result
        .flatMap { recipientUsers =>
          val unreadRows = recipientRows.flatMap {
            case (recipientRowId, Some(recipientOrgId), personal, targetUserId) =>
              recipientUsers
                .filter { case (recipientUserId, recipientUserOrgId) =>
                  recipientUserOrgId == recipientOrgId && recipientUserId != excludeUserId && (!personal || targetUserId.contains(recipientUserId))
                }
                .map { case (recipientUserId, _) =>
                  MessageUnreadStatus(recipientRowId, recipientUserId)
                }
            case (_, None, _, _) =>
              Seq.empty
          }
          Logger.debug("Sent message to {} user(s) in {} organisation(s)", unreadRows.size, recipientOrgIds.size)
          val insert = if (unreadRows.isEmpty) DBIO.successful(()) else PersistenceSchema.messageUnreadStatus ++= unreadRows
          insert.map(_ => unreadRows.map(_.userId).toSet)
        }
    }
  }

  private def orgIdAndIsTestBedAdminForUser(userId: Long): DBIO[ViewerUserContext] = {
    PersistenceSchema.users
      .filter(_.id === userId)
      .map(x => (x.organization, x.role))
      .result
      .headOption
      .map { result =>
        if (result.isEmpty) throw new IllegalArgumentException("User not found")
        ViewerUserContext(result.get._1, result.get._2 == UserRole.SystemAdmin.id, result.get._2 == UserRole.CommunityAdmin.id)
      }
  }

  def getReceivedMessages(userId: Long, page: Long, limit: Long, filterText: Option[String], showRead: Boolean, showUnread: Boolean,
                          showPersonal: Boolean, showOrganisation: Boolean, showImportant: Boolean, deliveredAfter: Option[String], deliveredBefore: Option[String],
                          sortColumn: Option[String], sortOrder: Option[String], peerTargets: List[MessageTarget], language: String): Future[SearchResult[ReceivedMessageListItem]] = {
    val tokens = filterText.map(_.toLowerCase.split("\\s+").filter(_.nonEmpty).toList).getOrElse(Nil)
    val likePattern = if (tokens.nonEmpty) Some(tokens.mkString("%", "%", "%")) else None
    val timestampAfter = deliveredAfter.map(TimeUtil.parseTimestamp)
    val timestampBefore = deliveredBefore.map(TimeUtil.parseTimestamp)
    DB.run(
      for {
        userContext <- orgIdAndIsTestBedAdminForUser(userId)
        rights <- loadMessagingRights(userId)
        peerOrgIdsOpt <- resolvePeerOrgIds(userContext.orgId, peerTargets)
        results <- {
          val queryBuilder = (forCount: Boolean) => {
            var q = PersistenceSchema.messageRecipients
              .join(PersistenceSchema.messages).on(_.messageId === _.id)
              .joinLeft(PersistenceSchema.messageUnreadStatus.filter(_.userId === userId)).on(_._1.id === _.recipientId)
              .filter(_._1._1.recipientId === userContext.orgId)
              .filter(_._1._1.deletedByRecipientAt.isEmpty)
              .filter(row => isDeliveredToUser(row._1._1, userId))
              .filterIf(showPersonal != showOrganisation)(_._1._1.personal === showPersonal)
              .filterOpt(likePattern)((row, p) => row._1._2.subject.getOrElse("").toLowerCase.like(p) || row._1._2.bodyText.getOrElse("").toLowerCase.like(p))
              .filterOpt(timestampAfter)((row, d) => row._1._1.deliveredAt >= d)
              .filterOpt(timestampBefore)((row, d) => row._1._1.deliveredAt <= d)
              .filterOpt(peerOrgIdsOpt)((row, ids) => row._1._2.senderId inSet ids)
            if (showRead != showUnread) {
              q = if (showUnread) q.filter(_._2.isDefined) else q.filter(_._2.isEmpty)
            }
            if (showImportant) {
              q = q.filter(_._1._2.important === true)
            }
            if (!forCount) {
              q = sortColumn match {
                case Some("date") => if (sortOrder.contains("asc")) q.sortBy(_._1._1.deliveredAt.asc) else q.sortBy(_._1._1.deliveredAt.desc)
                case Some("peer") => if (sortOrder.contains("asc")) q.sortBy(_._1._2.senderNameSnapshot.asc) else q.sortBy(_._1._2.senderNameSnapshot.desc)
                case _ => q
              }
            }
            q
          }
          for {
            rows <- queryBuilder(false).drop((page - 1) * limit).take(limit).result
            count <- queryBuilder(true).size.result
          } yield {
            val items = rows.map { case ((r, m), unreadOpt) =>
              val senderName = resolvePeerDisplayName(m.senderType, m.senderNameSnapshot, userContext.isTestBedAdmin, language)
              ReceivedMessageListItem(m.id, m.subject, previewText(m.bodyText), senderName, r.deliveredAt, m.important, unreadOpt.isEmpty, m.parentMessageId, r.personal, rights.canReplyTo(m))
            }
            SearchResult(items, count)
          }
        }
      } yield results
    )
  }

  /**
   * Whether userId has any unread received message - used only for the post-login notification/menu badge.
   */
  def hasUnreadMessages(userId: Long): Future[Boolean] = {
    DB.run(PersistenceSchema.messageUnreadStatus.filter(_.userId === userId).exists.result)
  }

  /**
   * Resolves the optional "sender/recipient" search filter's descriptors to a concrete organisation id
   * set - None means "no filter applied".
   */
  private def resolvePeerOrgIds(orgId: Long, peerTargets: List[MessageTarget]): DBIO[Option[Set[Long]]] = {
    if (peerTargets.isEmpty) {
      DBIO.successful(None)
    } else {
      for {
        senderOrg <- PersistenceSchema.organizations.filter(_.id === orgId).result.head
        ids <- resolveTargets(orgId, senderOrg.community, peerTargets)
      } yield Some(ids)
    }
  }

  def getSentMessages(userId: Long, page: Long, limit: Long, filterText: Option[String], showImportant: Boolean, createdAfter: Option[String],
                      createdBefore: Option[String], sortColumn: Option[String], sortOrder: Option[String], peerTargets: List[MessageTarget], language: String): Future[SearchResult[SentMessageListItem]] = {
    val tokens = filterText.map(_.toLowerCase.split("\\s+").filter(_.nonEmpty).toList).getOrElse(Nil)
    val likePattern = if (tokens.nonEmpty) Some(tokens.mkString("%", "%", "%")) else None
    val timestampAfter = createdAfter.map(TimeUtil.parseTimestamp)
    val timestampBefore = createdBefore.map(TimeUtil.parseTimestamp)
    DB.run(
      for {
        userContext <- orgIdAndIsTestBedAdminForUser(userId)
        // Get peer organisation IDs to filter with if needed.
        peerOrgIdsOpt <- resolvePeerOrgIds(userContext.orgId, peerTargets)
        // Get the matching messages.
        results <- {
          val queryBuilder = (forCount: Boolean) => {
            var q = PersistenceSchema.messages
              .filter(_.senderUserId === userId)
              .filter(_.deletedBySenderAt.isEmpty)
              .filterOpt(likePattern)((m, p) => m.subject.getOrElse("").toLowerCase.like(p) || m.bodyText.getOrElse("").toLowerCase.like(p))
              .filterOpt(timestampAfter)((m, d) => m.createdAt >= d)
              .filterOpt(timestampBefore)((m, d) => m.createdAt <= d)
            if (showImportant) {
              q = q.filter(_.important === true)
            }
            q = peerOrgIdsOpt match {
              case Some(ids) =>
                q.join(PersistenceSchema.messageRecipients).on(_.id === _.messageId)
                  .filter(_._2.recipientId inSet ids)
                  .map(_._1)
                  .distinct
              case None => q
            }
            if (!forCount) {
              q = sortColumn match {
                case Some("date") => if (sortOrder.contains("asc")) q.sortBy(_.createdAt.asc) else q.sortBy(_.createdAt.desc)
                case Some("peer") => if (sortOrder.contains("asc")) q.sortBy(_.singleRecipientNameSnapshot.asc) else q.sortBy(_.singleRecipientNameSnapshot.desc)
                case _ => q
              }
            }
            q
          }
          for {
            results <- queryBuilder(false).drop((page - 1) * limit).take(limit).result
              .map(_.map { m =>
                val displayName = m.singleRecipientType match {
                  case Some(t) => resolvePeerDisplayName(t, m.singleRecipientNameSnapshot.getOrElse(""), userContext.isTestBedAdmin, language)
                  case None => ""
                }
                SentMessageListItem(m.id, m.subject, previewText(m.bodyText), displayName, m.recipientCount, m.createdAt, m.important, m.parentMessageId)
              })
            resultCount <- queryBuilder(true).size.result
          } yield SearchResult(results, resultCount)
        }
      } yield results
    )
  }

  def canAccessReceivedMessage(messageId: Long, recipientOrgId: Long, userId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.messageRecipients
        .filter(_.messageId === messageId)
        .filter(_.recipientId === recipientOrgId)
        .filter(isDeliveredToUser(_, userId))
        .exists
        .result
    )
  }

  def canAccessSentMessage(messageId: Long, senderUserId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.messages
        .filter(_.id === messageId)
        .filter(_.senderUserId === senderUserId)
        .exists
        .result
    )
  }

  def getReceivedMessageWithChain(messageId: Long, viewerId: Long, viewerOrganisationId: Long, viewerIsCommunityAdmin: Boolean, viewerIsTestBedAdmin: Boolean, language: String): Future[Option[(ReceivedMessageDetail, List[MessageChainItem])]] = {
    DB.run(
      (for {
        messageRecipientData <- PersistenceSchema.messageRecipients
          .join(PersistenceSchema.messages).on(_.messageId === _.id)
          .filter(_._1.messageId === messageId)
          .filter(_._1.recipientId === viewerOrganisationId)
          .filter(_._1.deletedByRecipientAt.isEmpty)
          .filter(row => isDeliveredToUser(row._1, viewerId))
          .result.headOption
        _ <- messageRecipientData match {
          case Some((r, _)) => PersistenceSchema.messageUnreadStatus.filter(_.recipientId === r.id).filter(_.userId === viewerId).delete
          case None => DBIO.successful(())
        }
        rights <- loadMessagingRights(viewerId)
        allowFlags <- loadSenderNamePermissions(viewerId, viewerIsTestBedAdmin, viewerIsCommunityAdmin, needed = messageRecipientData.isDefined)
        messageChain <- messageRecipientData match {
          case Some((_, m)) => getMessageChainInternal(m, viewerOrganisationId, viewerId, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language)
          case None => DBIO.successful(List())
        }
      } yield messageRecipientData.map { case (r, m) =>
        val senderName = resolvePeerDisplayName(m.senderType, m.senderNameSnapshot, viewerIsTestBedAdmin, language)
        val senderUserName = resolveSenderUserName(m.senderType, m.senderUserNameSnapshot, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags)
        (ReceivedMessageDetail(m.id, m.subject, m.body, senderName, senderUserName, r.deliveredAt, m.important, m.parentMessageId, r.personal, rights.canReplyTo(m)), messageChain)
      }).transactionally
    )
  }

  def getSentMessageWithChain(messageId: Long, viewerId: Long, viewerOrganisationId: Long, viewerIsCommunityAdmin: Boolean, viewerIsTestBedAdmin: Boolean, language: String): Future[Option[(SentMessageDetail, List[MessageChainItem])]] = {
    DB.run(
      for {
        msgOpt <- PersistenceSchema.messages
          .filter(_.id === messageId)
          .filter(_.senderUserId === viewerId)
          .filter(_.deletedBySenderAt.isEmpty)
          .result.headOption
        allowFlags <- loadSenderNamePermissions(viewerId, viewerIsTestBedAdmin, viewerIsCommunityAdmin, needed = msgOpt.isDefined)
        recipientData <- msgOpt match {
          case Some(_) =>
            PersistenceSchema.messageRecipients
              .filter(_.messageId === messageId)
              .map(r => (r.recipientType, r.recipientNameSnapshot, r.recipientUserNameSnapshot))
              .result
              .flatMap { recipientList =>
                val recipientCount = recipientList.size
                if (recipientCount == 1) {
                  val (recipientType, recipientName, recipientUserName) = recipientList.head
                  val viewer = ViewerUserContext(viewerOrganisationId, viewerIsTestBedAdmin, viewerIsCommunityAdmin)
                  DBIO.successful((recipientCount, Some(resolveRecipientName(recipientType, recipientName, recipientUserName, viewer, allowFlags, language))))
                } else {
                  DBIO.successful((recipientCount, None))
                }
              }
          case None => DBIO.successful((0, None))
        }
        messageChain <- msgOpt match {
          case Some(m) => getMessageChainInternal(m, viewerOrganisationId, viewerId, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language)
          case None => DBIO.successful(List())
        }
      } yield {
        msgOpt match {
          case Some(m) =>
            val (recipientCount, singleRecipient) = recipientData
            Some(SentMessageDetail(m.id, m.subject, m.body, recipientCount, singleRecipient, m.createdAt, m.important, m.parentMessageId), messageChain)
          case None => None
        }
      }
    )
  }

  /**
   * Whether the user has ever been a party to `messageId` - as its sender or as a recipient - regardless of
   * whether either side has since deleted it from their own listing. Deletion is display-only (it only
   * affects the table listing), so this is intentionally not filtered by `deletedBySenderAt` /
   * `deletedByRecipientAt` - used to gate chain visibility, reply-target resolution, and replying itself.
   */
  private def hasMessageAccess(messageId: Long, orgId: Long, userId: Long): DBIO[Boolean] = {
    PersistenceSchema.messages.filter(_.id === messageId).filter(_.senderUserId === userId).exists.result.flatMap { isSender =>
      if (isSender) {
        DBIO.successful(true)
      } else {
        PersistenceSchema.messageRecipients.filter(_.messageId === messageId).filter(_.recipientId === orgId).filter(isDeliveredToUser(_, userId)).exists.result
      }
    }
  }

  private def toMessageChainItem(message: Messages, canReply: Boolean, viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean, allowFlags: MessageSenderVisibility, language: String): MessageChainItem = {
    val senderName = resolvePeerDisplayName(message.senderType, message.senderNameSnapshot, viewerIsTestBedAdmin, language)
    val senderUserName = resolveSenderUserName(message.senderType, message.senderUserNameSnapshot, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags)
    MessageChainItem(message.id, message.subject, message.body, message.createdAt, message.important, senderName, senderUserName, canReply)
  }

  @tailrec
  private def walkMessageChain(nextMessageId: Option[Long], messagesById: Map[Long, Messages], accessibleIds: Set[Long],
                               viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean,
                               allowFlags: MessageSenderVisibility, language: String, chain: ListBuffer[MessageChainItem]): Unit = {
    nextMessageId match {
      case Some(messageId) =>
        messagesById.get(messageId) match {
          case Some(m) =>
            chain.addOne(toMessageChainItem(m, accessibleIds.contains(m.id), viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language))
            walkMessageChain(m.parentMessageId, messagesById, accessibleIds, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language, chain)
          case None => // Nothing to do.
        }
      case None => // Nothing to do
    }
  }

  def getMessageChain(anchorId: Long, viewerId: Long, viewerUserId: Long, viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean, language: String): Future[List[MessageChainItem]] = {
    DB.run(
      for {
        message <- PersistenceSchema.messages.filter(_.id === anchorId).result.headOption
        allowFlags <- loadSenderNamePermissions(viewerUserId, viewerIsTestBedAdmin = viewerIsTestBedAdmin, viewerIsCommunityAdmin = viewerIsCommunityAdmin, needed = message.isDefined)
        rights <- loadMessagingRights(viewerUserId)
        messageChain <- if (message.isDefined) {
          getMessageChainInternal(message.get, viewerId, viewerUserId, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language)
        } else DBIO.successful(List())
      } yield {
        messageChain.prepended(toMessageChainItem(message.get, rights.canReplyTo(message.get), viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language))
      }
    )
  }

  /**
   * The chain of ancestor messages leading up to (and including) `anchor`, oldest first - used both to
   * show "earlier messages" below a reply's body in the compose modal (anchor = the message being
   * replied to) and to show them above a reply's own content in the message detail panel (anchor = that
   * message's parentMessageId).
   */
  def getMessageChainInternal(anchor: Messages, viewerId: Long, viewerUserId: Long, viewerIsTestBedAdmin: Boolean, viewerIsCommunityAdmin: Boolean, allowFlags: MessageSenderVisibility, language: String): DBIO[List[MessageChainItem]] = {
    for {
      rights <- loadMessagingRights(viewerUserId)
      messagesInChain <- PersistenceSchema.messages
        .filter(_.threadId === anchor.threadId)
        .filter(_.createdAt <= anchor.createdAt)
        .filter(_.id =!= anchor.id)
        .result
      // The messages of the chain delivered to the viewer, which (along with the ones they sent) can be replied to.
      deliveredIds <- PersistenceSchema.messageRecipients
        .filter(_.messageId inSet messagesInChain.map(_.id))
        .filter(_.recipientId === viewerId)
        .filter(isDeliveredToUser(_, viewerUserId))
        .map(_.messageId)
        .result
    } yield {
      val messagesById = messagesInChain.map(m => m.id -> m).toMap
      val accessibleIds = (deliveredIds.toSet ++ messagesInChain.filter(_.senderUserId.contains(viewerUserId)).map(_.id))
        .filter(id => rights.canReplyTo(messagesById(id)))
      val orderedMessages = ListBuffer[MessageChainItem]()
      walkMessageChain(anchor.parentMessageId, messagesById, accessibleIds, viewerIsTestBedAdmin, viewerIsCommunityAdmin, allowFlags, language, orderedMessages)
      orderedMessages.toList
    }
  }

  private def buildReplyTargetInfo(targetOrg: Organizations, replierOrgId: Long, replierIsAdmin: Boolean, replierCommunityId: Long, organisationMessagesAllowed: Boolean): DBIO[Option[ReplyTargetInfo]] = {
    val replierIsTestBedAdmin = replierIsAdmin && replierCommunityId == Constants.DefaultCommunityId
    val replierIsCommunityAdmin = replierIsAdmin && !replierIsTestBedAdmin
    if (targetOrg.id == replierOrgId) {
      // Self-reply: your own organisation's self-referential admin target.
      if (replierIsTestBedAdmin) DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.TestBedAdmin.id.toShort), None, None, None, None)))
      else if (replierIsCommunityAdmin) DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.CommunityAdmin.id.toShort), None, None, None, None)))
      else if (organisationMessagesAllowed) DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.OwnOrganisation.id.toShort), None, None, None, None)))
      else DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.CommunityAdmin.id.toShort), None, None, None, None)))
    } else if (targetOrg.adminOrganization && targetOrg.community == Constants.DefaultCommunityId) {
      // Sender is the Test Bed admin org.
      if (replierIsTestBedAdmin || replierIsCommunityAdmin) {
        DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.TestBedAdmin.id.toShort), None, None, None, None)))
      } else {
        // Organisation user: policy exception - default to their own community's admin, not the Test Bed admin.
        DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.CommunityAdmin.id.toShort), None, None, None, None)))
      }
    } else if (targetOrg.adminOrganization) {
      // Sender is a real community's admin org (not the replier's own - handled above).
      if (replierIsTestBedAdmin) {
        PersistenceSchema.communities.filter(_.id === targetOrg.community).result.headOption.map { communityOpt =>
          Some(ReplyTargetInfo(Some(MessageTargetType.CommunityAdmin.id.toShort), Some(targetOrg.community), communityOpt.map(_.fullname), None, None))
        }
      } else {
        // Organisation user (necessarily a member of that same community).
        DBIO.successful(Some(ReplyTargetInfo(Some(MessageTargetType.CommunityAdmin.id.toShort), None, None, None, None)))
      }
    } else {
      // Sender is a plain organisation - only reachable when the replier is that community's admin, or the Test Bed admin.
      val communityIdOpt = if (replierIsTestBedAdmin) Some(targetOrg.community) else None
      PersistenceSchema.communities.filter(_.id === targetOrg.community).result.headOption.map { communityOpt =>
        Some(ReplyTargetInfo(Some(MessageTargetType.Organisation.id.toShort), communityIdOpt, if (replierIsTestBedAdmin) communityOpt.map(_.fullname) else None, Some(targetOrg.id), Some(targetOrg.fullname)))
      }
    }
  }

  def resolveReplyTarget(userId: Long, parentMessageId: Long): Future[Option[ReplyTargetInfo]] = {
    DB.run(
      for {
        replierOrgId <- PersistenceSchema.users
          .filter(_.id === userId)
          .map(_.organization)
          .result
          .headOption
          .map {
            case Some(orgId) => orgId
            case None => throw new IllegalArgumentException("User not found")
          }
        hasAccess <- hasMessageAccess(parentMessageId, replierOrgId, userId)
        parentOpt <- if (hasAccess) PersistenceSchema.messages.filter(_.id === parentMessageId).result.headOption else DBIO.successful(None: Option[Messages])
        targetOrgOpt <- parentOpt.flatMap(_.senderId) match {
          case Some(id) => PersistenceSchema.organizations.filter(_.id === id).result.headOption
          case None => DBIO.successful(None: Option[Organizations])
        }
        replierOrgOpt <- PersistenceSchema.organizations.filter(_.id === replierOrgId).result.headOption
        rights <- loadMessagingRights(userId)
        result <- (targetOrgOpt, replierOrgOpt) match {
          case (Some(targetOrg), Some(replierOrg)) => buildReplyTargetInfo(targetOrg, replierOrgId, replierOrg.adminOrganization, replierOrg.community, rights.allowOrganisationMessages)
            .flatMap(addReplySenderUser(_, parentOpt, rights))
          case _ => DBIO.successful(None: Option[ReplyTargetInfo])
        }
      } yield result
    )
  }

  /** Adds the sending user to the reply's default target, if addressed through it. Their name is included only if visible. */
  private def addReplySenderUser(info: Option[ReplyTargetInfo], parent: Option[Messages], rights: MessagingRights): DBIO[Option[ReplyTargetInfo]] = {
    (info, replySender(rights, parent)) match {
      case (Some(target), Some(senderId)) if target.targetType.isDefined =>
        for {
          senderUser <- resolveTargets(rights.organisationId, rights.communityId, List(MessageTarget(target.targetType.get, target.communityId, target.organisationId))).flatMap { orgIds =>
            PersistenceSchema.users.filter(_.id === senderId).filter(_.organization inSet orgIds).map(_.name).result.headOption
          }
        } yield Some(senderUser.map { name =>
          val visibleName = resolveSenderUserName(parent.get.senderType, Some(name), rights.isTestBedAdmin, rights.isCommunityAdmin, senderVisibility(rights))
          target.copy(senderUserId = Some(senderId), senderUserName = visibleName)
        }.getOrElse(target))
      case _ => DBIO.successful(info)
    }
  }

  def getMessageRecipientNames(userId: Long, messageId: Long, language: String): Future[List[MessageRecipientName]] = {
    DB.run(
      for {
        userContext <- orgIdAndIsTestBedAdminForUser(userId)
        owns <- PersistenceSchema.messages.filter(_.id === messageId).filter(_.senderUserId === userId).exists.result
        visibility <- loadSenderNamePermissions(userId, userContext.isTestBedAdmin, userContext.isCommunityAdmin, needed = owns)
        result <- {
          if (owns) {
            PersistenceSchema.messageRecipients
              .filter(_.messageId === messageId)
              .map(r => (r.recipientType, r.recipientNameSnapshot, r.recipientUserNameSnapshot))
              .result
              .map { recipients =>
              recipients.map { case (recipientType, snapshot, userSnapshot) => resolveRecipientName(recipientType, snapshot, userSnapshot, userContext, visibility, language) }
                .sortBy(x => (x.name, x.userName)).toList
            }
          } else {
            DBIO.successful(Nil)
          }
        }
      } yield result
    )
  }

  /**
   * Marking read deletes the user's unread rows for the affected recipient deliveries; marking unread
   * (re-)inserts them, skipping any recipient delivery that is already unread for this user to respect
   * MessageUnreadStatus's primary key.
   */
  def markReceivedMessagesRead(ids: List[Long], read: Boolean, userId: Long): Future[Unit] = {
    DB.run(
      (for {
        orgId <- PersistenceSchema.users.filter(_.id === userId).map(_.organization).result.head
        recipientRowIds <- PersistenceSchema.messageRecipients.filter(_.messageId inSet ids).filter(_.recipientId === orgId).filter(isDeliveredToUser(_, userId)).map(_.id).result
        _ <- if (recipientRowIds.isEmpty) {
          DBIO.successful(())
        } else if (read) {
          PersistenceSchema.messageUnreadStatus.filter(_.userId === userId).filter(_.recipientId inSet recipientRowIds).delete
        } else {
          PersistenceSchema.messageUnreadStatus.filter(_.userId === userId).filter(_.recipientId inSet recipientRowIds).map(_.recipientId).result.flatMap { alreadyUnread =>
            val alreadyUnreadIds = alreadyUnread.toSet
            val toInsert = recipientRowIds.filterNot(alreadyUnreadIds.contains).map(recipientRowId => MessageUnreadStatus(recipientRowId, userId))
            if (toInsert.isEmpty) DBIO.successful(()) else PersistenceSchema.messageUnreadStatus ++= toInsert
          }
        }
      } yield ()).transactionally
    )
  }

  /**
   * Deleting a delivery made to the whole organisation is organisation-wide, so the unread rows for every user of the
   * recipient organisation are cleared along with it - otherwise a message nobody in the organisation can open any
   * more would keep flagging the unread badge. Deleting a personal delivery only affects the addressed user.
   */
  def deleteReceivedMessages(ids: List[Long], userId: Long): Future[Unit] = {
    DB.run(
      (for {
        orgId <- PersistenceSchema.users.filter(_.id === userId).map(_.organization).result.head
        recipientRowIds <- PersistenceSchema.messageRecipients.filter(_.messageId inSet ids).filter(_.recipientId === orgId).filter(isDeliveredToUser(_, userId)).map(_.id).result
        _ <- PersistenceSchema.messageRecipients
          .filter(_.id inSet recipientRowIds)
          .map(_.deletedByRecipientAt)
          .update(Some(TimeUtil.getCurrentTimestamp()))
        _ <- if (recipientRowIds.isEmpty) DBIO.successful(()) else PersistenceSchema.messageUnreadStatus.filter(_.recipientId inSet recipientRowIds).delete
      } yield ()).transactionally
    )
  }

  def deleteSentMessages(ids: List[Long], userId: Long): Future[Unit] = {
    DB.run(
      PersistenceSchema.messages
        .filter(_.id inSet ids)
        .filter(_.senderUserId === userId)
        .map(_.deletedBySenderAt)
        .update(Some(TimeUtil.getCurrentTimestamp()))
    ).map(_ => ())
  }

  /**
   * Called when an organisation is deleted. Must run before the organisation row itself is deleted.
   */
  private[managers] def clearOrganisationReferences(orgId: Long): DBIO[_] = {
    for {
      _ <- PersistenceSchema.messages.filter(_.senderId === orgId).map(_.senderId).update(None)
      _ <- PersistenceSchema.messageRecipients.filter(_.recipientId === orgId).map(_.recipientId).update(None)
    } yield ()
  }

  /**
   * Called when one or more users are (hard-)deleted.
   */
  private[managers] def clearUserReferences(userIds: Seq[Long]): DBIO[_] = {
    if (userIds.isEmpty) {
      DBIO.successful(())
    } else {
      for {
        _ <- PersistenceSchema.messages.filter(_.senderUserId inSet userIds).map(m => (m.senderUserId, m.senderUserNameSnapshot)).update((None, None))
        _ <- PersistenceSchema.messageUnreadStatus.filter(_.userId inSet userIds).delete
        singleRecipientMessageIds <- PersistenceSchema.messageRecipients.filter(_.recipientUserId inSet userIds).map(_.messageId).result
        _ <- PersistenceSchema.messages.filter(_.id inSet singleRecipientMessageIds).map(_.singleRecipientUserNameSnapshot).update(None)
        // The deliveries remain marked as personal, so that they don't become visible to the whole organisation.
        _ <- PersistenceSchema.messageRecipients.filter(_.recipientUserId inSet userIds).map(m => (m.recipientUserId, m.recipientUserNameSnapshot)).update((None, None))
      } yield ()
    }
  }

}
