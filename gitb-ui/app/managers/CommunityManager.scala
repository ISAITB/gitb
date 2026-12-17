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

import config.Configurations
import controllers.dto.ParameterInfo
import exceptions.{AutomationApiException, ErrorCodes}
import managers.translations.AllowedValueTranslations
import managers.translations.Translations.{EntityTranslations, FieldTranslations}
import managers.triggers.TriggerHelper
import models.Enums.OverviewLevelType.OverviewLevelType
import models.Enums._
import models._
import models.automation._
import org.apache.commons.lang3.StringUtils
import persistence.db._
import play.api.db.slick.DatabaseConfigProvider
import play.api.libs.json.JsObject
import utils.{CryptoUtil, HtmlUtil, JsonUtil, MimeUtil, RepositoryUtils}

import java.util
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.language.postfixOps

@Singleton
class CommunityManager @Inject() (repositoryUtils: RepositoryUtils,
                                  communityResourceManager: CommunityResourceManager,
                                  triggerHelper: TriggerHelper,
                                  testFlagManager: TestFlagManager,
                                  testResultManager: TestResultManager,
                                  organizationManager: OrganizationManager,
                                  customContentManager: CustomContentManager,
                                  conformanceManager: ConformanceManager,
                                  accountManager: AccountManager,
                                  domainParameterManager: DomainParameterManager,
                                  userPreferenceManager: UserPreferenceManager,
                                  automationApiHelper: AutomationApiHelper,
                                  dataTranslationManager: DataTranslationManager,
                                  dbConfigProvider: DatabaseConfigProvider)
                                 (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  def getCommunityTags(id: Long): Future[Option[String]] = {
    DB.run {
      PersistenceSchema.communities.filter(_.id === id).map(_.tags).result.headOption
    }.map(_.flatten)
  }

  def existsOrganisationWithSameUserEmail(communityId: Long, email: String): Future[Boolean] = {
    DB.run(PersistenceSchema.users
      .join(PersistenceSchema.organizations).on(_.organization === _.id)
      .filter(_._2.community === communityId)
      .filter(_._1.ssoEmail.toLowerCase === email.toLowerCase)
      .exists
      .result
    )
  }

  def existsOrganisationWithSameUserEmailDomain(communityId: Long, email: String): Future[Boolean] = {
    DB.run(PersistenceSchema.users
      .join(PersistenceSchema.organizations).on(_.organization === _.id)
      .filter(_._2.community === communityId)
      .filter(_._1.ssoEmail.isDefined)
      .map(x => x._1.ssoEmail)
      .distinct
      .result
      .map(_.toSet)
    ).map { existingUsers =>
      val newUserEmailDomain = StringUtils.substringAfter(email.toLowerCase, "@")
      existingUsers.exists { existingUserEmail =>
        existingUserEmail.exists { email =>
          val userEmailDomain = StringUtils.substringAfter(email.toLowerCase, "@")
          newUserEmailDomain.equals(userEmailDomain)
        }
      }
    }
  }

  def selfRegister(organisation: Organizations, organisationAdmin: Users, templateId: Option[Long], actualUserInfo: Option[ActualUserInfo],
                   customPropertyValues: Option[List[OrganisationParameterValues]], customPropertyFiles: Option[Map[Long, FileInfo]], requireMandatoryPropertyValues: Boolean): Future[Long] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction: DBIO[(Long, OrganisationCreationDbInfo)] = for {
      // Process organisation data
      organisationInfo <- {
        if (organisation.id == 0L) {
          // New organisation
          for {
            // Save organisation
            newOrganisationInfo <- organizationManager.createOrganizationWithRelatedData(organisation, templateId, None, None, TestSetupCopyOptions.All, checkApiKeyUniqueness = false, setDefaultPropertyValues = false, onSuccessCalls)
            // Save custom organisation property values
            _ <- {
              if (customPropertyValues.isDefined && customPropertyFiles.isDefined) {
                organizationManager.saveOrganisationParameterValues(newOrganisationInfo.organisationId, organisation.community, isAdmin = false, isSelfRegistration = true, customPropertyValues.get, customPropertyFiles.get, requireMandatoryPropertyValues, onSuccessCalls)
              } else {
                DBIO.successful(())
              }
            }
            // Apply property defaults.
            _ <- organizationManager.applyDefaultPropertyValues(newOrganisationInfo.organisationId, organisation.community)
          } yield newOrganisationInfo
        } else {
          // Existing organisation
          DBIO.successful(new OrganisationCreationDbInfo(organisation.id, None))
        }
      }
      // Save admin user account
      userId <- PersistenceSchema.insertUser += organisationAdmin.withOrganizationId(organisationInfo.organisationId)
      // Initialise the user preferences.
      _ <- userPreferenceManager.initialiseUserPreferences(organisation.community, userId)
      // Link current session user with created admin user account
      _ <-
        if (actualUserInfo.isDefined) {
          accountManager.linkAccountInternal(userId, actualUserInfo.get)
        } else {
          DBIO.successful(())
        }
    } yield (userId, organisationInfo)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map { ids =>
      if (organisation.id == 0L) {
        // Only fire triggers if we created a new organisation
        triggerHelper.triggersFor(organisation.community, ids._2)
      }
      ids._1
    }
  }

  /**
    * Gets all communities with given ids or all if none specified
    */
  def getCommunities(ids: Option[List[Long]], skipDefault: Boolean, language: Option[String] = None): Future[List[Communities]] = {
    var q = ids match {
      case Some(idList) =>
        PersistenceSchema.communities.filter(_.id inSet idList)
      case None =>
        PersistenceSchema.communities
    }
    if (skipDefault) {
      q = q.filter(_.id =!= Constants.DefaultCommunityId)
    }
    DB.run(
      q.sortBy(_.shortname.asc)
        .result
        .map(_.toList)
    ).flatMap(dataTranslationManager.translateCommunities(_, language))
  }

  def searchCommunities(page: Long, limit: Long, filter: Option[String]): Future[SearchResult[CommunityLimited]] = {
    val queryBuilder = (forCount: Boolean) => {
      val baseQuery = PersistenceSchema.communities
        .filter(_.id =!= Constants.DefaultCommunityId)
        .filterOpt(filter)((table, filterValue) => {
          val filterValueToUse = toLowercaseLikeParameter(filterValue)
          table.shortname.toLowerCase.like(filterValueToUse) || table.fullname.toLowerCase.like(filterValueToUse)
        })
      if (!forCount) {
        baseQuery.map(x => (x.id, x.shortname, x.fullname, x.tags))
          .sortBy(_._2.asc)
      } else {
        baseQuery
      }
    }
    DB.run(
      for {
        results <- queryBuilder(false).drop((page - 1) * limit).take(limit).result.map { results =>
          results.map { r =>
            val result = r.asInstanceOf[(Long, String, String, Option[String])]
            CommunityLimited(result._1, result._2, result._3, result._4)
          }
        }
        resultCount <- queryBuilder(true).size.result
      } yield SearchResult(results, resultCount)
    )
  }

  def getSelfRegistrationOptions(language: Option[String] = None): Future[List[SelfRegOption]] = {
    val action = for {
      // Load self registration-enabled communities and domains
      communities <- PersistenceSchema.communities
        .joinLeft(PersistenceSchema.domains).on(_.domain === _.id)
        .filter(x => x._1.selfRegType === SelfRegistrationType.PublicListing.id.toShort || x._1.selfRegType === SelfRegistrationType.PublicListingWithToken.id.toShort)
        .sortBy(_._1.shortname.asc)
        .result
      // Load the community IDs for which default organisations are enabled
      communitiesWithDefaultOrganisations <- PersistenceSchema.organizations
        .filter(_.selfRegDefault === true)
        .map(_.community)
        .result
        .map(x => x.toSet)
      communityIds <- DBIO.successful(communities.map(_._1.id))
      // Load templates
      templates <- PersistenceSchema.organizations
        .filter(_.community inSet communityIds)
        .filter(_.template === true)
        .sortBy(_.templateName)
        .result
        .map { results =>
          val templateMap = mutable.HashMap[Long, ListBuffer[SelfRegTemplate]]()
          results.foreach { result =>
            val buffer = if (templateMap.contains(result.community)) {
              templateMap(result.community)
            } else {
              val templateBuffer = new ListBuffer[SelfRegTemplate]
              templateMap += (result.community -> templateBuffer)
              templateBuffer
            }
            buffer += new SelfRegTemplate(result.id, result.templateName.get)
          }
          templateMap.view.mapValues(_.toList).toMap
        }
      // Load labels
      labels <- PersistenceSchema.communityLabels
        .filter(_.community inSet communityIds)
        .result
        .map { results =>
          val labelMap = mutable.HashMap[Long, ListBuffer[CommunityLabels]]()
          results.foreach { result =>
            val buffer = if (labelMap.contains(result.community)) {
              labelMap(result.community)
            } else {
              val labelBuffer = new ListBuffer[CommunityLabels]
              labelMap += (result.community -> labelBuffer)
              labelBuffer
            }
            buffer += result
          }
          labelMap.view.mapValues(_.toList).toMap
        }
      // Load organisation parameters
      orgParameters <- PersistenceSchema.organisationParameters
        .filter(_.community inSet communityIds)
        .filter(_.inSelfRegistration === true)
        .sortBy(x => (x.displayOrder.asc, x.name.asc))
        .result
        .map { results =>
          val paramMap = mutable.HashMap[Long, ListBuffer[OrganisationParameters]]()
          results.foreach { result =>
            val buffer = if (paramMap.contains(result.community)) {
              paramMap(result.community)
            } else {
              val paramBuffer = new ListBuffer[OrganisationParameters]
              paramMap += (result.community -> paramBuffer)
              paramBuffer
            }
            buffer += result
          }
          paramMap.view.mapValues(_.toList).toMap
        }
    } yield (communities, templates, labels, orgParameters, communitiesWithDefaultOrganisations)
    DB.run(action).flatMap { results =>
      // The texts are presented in the requested language (the sort order is the one of the language).
      for {
        communityTexts <- dataTranslationManager.communityTexts(results._1.map(_._1.id), language)
        domainTexts <- dataTranslationManager.domainTexts(results._1.flatMap(_._2.map(_.id)), None, language)
        templateNames <- dataTranslationManager.fieldTexts(DataTranslationManager.EntityOrganisationTemplate, results._2.values.flatten.map(_.id), DataTranslationManager.FieldTemplateName, language)
        parameterTranslations <- dataTranslationManager.translateOrganisationParameters(results._4.values.flatten, language)
      } yield {
        val collator = language.map(x => java.text.Collator.getInstance(java.util.Locale.forLanguageTag(x)))
        val buffer = new ListBuffer[SelfRegOption]
        results._1.foreach { community =>
          val hasDefaultOrganisation = results._5.contains(community._1.id)
          if (!community._1.selfRegJoinExisting || hasDefaultOrganisation || community._1.selfRegAllowOrganisationTokens) {
            // In other cases we have a community forcing to join existing organisations but no way to do so (no default organisation and no organisation tokens)
            val texts = communityTexts.get(community._1.id)
            val templates = results._2.get(community._1.id).map { list =>
              val translated = list.map(template => new SelfRegTemplate(template.id, templateNames.getOrElse(template.id, template.name)))
              collator.map(c => translated.sortWith((a, b) => c.compare(a.name, b.name) < 0)).getOrElse(translated)
            }
            buffer += new SelfRegOption(
              community._1.id,
              texts.flatMap(_.shortName).getOrElse(community._1.shortname),
              selfRegDescriptionToUse(texts.flatMap(_.description).orElse(community._1.description), community._2, community._2.flatMap(domain => domainTexts.get(domain.id)).flatMap(_.description)),
              texts.flatMap(_.selfRegTokenHelpText).orElse(community._1.selfRegTokenHelpText),
              community._1.selfRegType,
              templates, // Templates
              results._3.getOrElse(community._1.id, List()), // Labels
              results._4.getOrElse(community._1.id, List()).map(parameter => parameterTranslations.getOrElse(parameter.id, parameter)), // Organisation parameters (translated)
              community._1.selfRegForceTemplateSelection,
              community._1.selfRegForceRequiredProperties,
              community._1.selfRegAllowOrganisationTokens,
              community._1.selfRegJoinExisting,
              hasDefaultOrganisation // Whether a default organisation is defined
            )
          }
        }
        collator.map(c => buffer.toList.sortWith((a, b) => c.compare(a.communityName, b.communityName) < 0)).getOrElse(buffer.toList)
      }
    }
  }

  private def selfRegDescriptionToUse(communityDescription: Option[String], communityDomain: Option[Domain], translatedDomainDescription: Option[String]): Option[String] = {
    if (communityDescription.isDefined) {
      communityDescription
    } else {
      if (communityDomain.isDefined) {
        translatedDomainDescription.orElse(communityDomain.get.description)
      } else {
        None
      }
    }
  }

  def getById(id: Long): Future[Option[Communities]] = {
    DB.run(getByIdInternal(id))
  }

  def getByApiKey(apiKey: String): Future[Option[Communities]] = {
    DB.run(PersistenceSchema.communities.filter(_.apiKey === apiKey).result.headOption)
  }

  private def getByIdInternal(id: Long) = {
    PersistenceSchema.communities.filter(_.id === id).result.headOption
  }

  def getCommunityDomain(communityId: Long): Future[Option[Long]] = {
    DB.run(
      PersistenceSchema.communities
        .filter(_.id === communityId)
        .map(_.domain)
        .result
        .headOption
    ).map(_.flatten)
  }

  /**
    * Gets the user community information for login
    */
  def getCommunityInfoForLogin(userId: Long): Future[CommunityInfoForLogin] = {
    DB.run {
      for {
        // Community and domain
        communityAndRole <- PersistenceSchema.users
          .join(PersistenceSchema.organizations).on(_.organization === _.id)
          .join(PersistenceSchema.communities).on(_._2.community === _.id)
          .joinLeft(PersistenceSchema.domains).on(_._2.domain === _.id)
          .filter(_._1._1._1.id === userId)
          .map(x => (x._2, x._1._2, x._1._1._1.role))
          .result
          .head
          .map(result => (new Community(result._2, result._1, None), result._3))
        community = communityAndRole._1
        role = communityAndRole._2
        // Labels
        labels <- getCommunityLabelsInternal(community.id).map(_.toList)
        // Report settings
        statementDocumentationReportEnabled <- PersistenceSchema.conformanceStatementDocumentationReportSettings
          .filter(_.community === community.id)
          .map(_.enabled)
          .result
          .headOption
          .map(_.getOrElse(false))
        // Flags
        flags <- PersistenceSchema.testFlags.filter(_.community === community.id).sortBy(x => (x.displayOrder.asc, x.name.asc)).result.map(_.toList)
      } yield (community, labels, statementDocumentationReportEnabled, flags, role)
    }.map { case (community, labels, statementDocumentationReportEnabled, flags, role) =>
      val isAdmin = role == models.Enums.UserRole.CommunityAdmin.id.toShort
      (community, labels, statementDocumentationReportEnabled, flags, isAdmin)
    }.flatMap { case (community, labels, statementDocumentationReportEnabled, flags, isAdmin) =>
      for {
        translations <- getCommunityNameTranslations(community.id)
        flagTranslations <- testFlagManager.getTranslations(flags)
      } yield CommunityInfoForLogin(community, labels, statementDocumentationReportEnabled, flags, isAdmin, translations, flagTranslations)
    }
  }

  def getUserCommunityId(userId: Long): Future[Long] = {
    DB.run(getUserCommunityIdInternal(userId)).map(_.get)
  }

  def getUserCommunityIdInternal(userId: Long): DBIO[Option[Long]] = {
    PersistenceSchema.users
      .join(PersistenceSchema.organizations).on(_.organization === _.id)
      .filter(_._1.id === userId)
      .map(_._2.community)
      .result
      .headOption
  }

  /**
    * Creates new community
    */
  def createCommunity(community: Communities, userPreferences: UserPreferenceDefaults, translations: FieldTranslations = Map.empty): Future[(Long, Long)] = {
    DB.run((for {
      result <- createCommunityInternal(community, Some(userPreferences))
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, result._1.toString, translations)
    } yield result).transactionally).flatMap { result =>
      (if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(result._1.toString)) else Future.successful(())).map(_ => result)
    }
  }

  /**
   * The translations of a community to present to its users (short and full name), by field and language. Nothing is
   * returned if translations are not enabled (see `DataTranslationManager.getAll`).
   */
  def getCommunityNameTranslations(communityId: Long): Future[FieldTranslations] = {
    dataTranslationManager.getAll(DataTranslationManager.EntityCommunity, communityId.toString).map { translations =>
      translations.view.filterKeys(field => field == DataTranslationManager.FieldShortName || field == DataTranslationManager.FieldFullName).toMap
    }
  }

  def createCommunityThroughAutomationApi(input: CreateCommunityRequest): Future[String] = {
    val action = for {
      apiKeyToUse <- {
        for {
          generateApiKey <- if (input.apiKey.isEmpty) {
            DBIO.successful(true)
          } else {
            PersistenceSchema.communities.filter(_.apiKey === input.apiKey.get).exists.result
          }
          apiKeyToUse <- if (generateApiKey) {
            DBIO.successful(CryptoUtil.generateApiKey())
          } else {
            DBIO.successful(input.apiKey.get)
          }
        } yield apiKeyToUse
      }
      domainId <- {
        if (input.domainApiKey.isEmpty) {
          DBIO.successful(None)
        } else {
          for {
            domainId <- automationApiHelper.getDomainIdByDomainApiKey(input.domainApiKey.get)
          } yield Some(domainId)
        }
      }
      communityInfo <- {
        createCommunityInternal(Communities(0L, input.shortName, input.fullName, input.supportEmail,
          SelfRegistrationType.NotSupported.id.toShort, None, None, selfRegNotification = false,
          interactionNotification = input.interactionNotifications.getOrElse(false), input.description, SelfRegistrationRestriction.NoRestriction.id.toShort,
          selfRegForceTemplateSelection = false, selfRegForceRequiredProperties = false, selfRegAllowOrganisationTokens = false, selfRegAllowOrganisationTokenManagement = false,
          selfRegForceOrganisationTokenInput = false, selfRegJoinExisting = false, selfRegJoinAsAdmin = true,
          allowCertificateDownload = false, allowCertificateDownloadAnyStatus = false, allowStatementManagement = true, allowSystemManagement = true, allowPostTestOrganisationUpdates = true,
          allowPostTestSystemUpdates = true, allowPostTestStatementUpdates = true,
          allowAutomationApi = true, allowCommunityView = false, allowUserManagement = true, allowXmlReports = true, allowObsoleteSessionDeletion = true,
          allowAdminSenderNames = false, allowOrganisationSenderNames = false, allowInternalMessages = true, allowSessionComments = true,
          apiKeyToUse, None, None, domainId, CommunityLanguages.serialise(input.languages.getOrElse(Nil)),
          allowOrganisationMessages = true
        ), None)
      }
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, communityInfo._1.toString, input.translations)
    } yield (apiKeyToUse, communityInfo._1)
    DB.run(action.transactionally).flatMap { result =>
      (if (input.translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(result._2.toString)) else Future.successful(())).map(_ => result._1)
    }
  }

  def createCommunityInternal(community: Communities, userPreferences: Option[UserPreferenceDefaults]): DBIO[(Long, Long)] = {
    createCommunityInternal(community, checkApiKeyUniqueness = false, userPreferences)
  }

  def createCommunityInternal(community: Communities, checkApiKeyUniqueness: Boolean, userPreferences: Option[UserPreferenceDefaults]): DBIO[(Long, Long)] = {
    for {
      replaceApiKey <- if (checkApiKeyUniqueness) {
        PersistenceSchema.communities.filter(_.apiKey === community.apiKey).exists.result
      } else {
        DBIO.successful(false)
      }
      communityId <- {
        val communityToUse = if (replaceApiKey) community.withApiKey(CryptoUtil.generateApiKey()) else community
        PersistenceSchema.insertCommunity += communityToUse
      }
      adminOrganisationId <- {
        organizationManager.createOrganizationInTrans(Organizations(0L, Constants.AdminOrganizationName, Constants.AdminOrganizationName, OrganizationType.Vendor.id.toShort, adminOrganization = true, None, None, None, template = false, None, None, None, selfRegDefault = false, communityId))
      }
      // Add default user preferences
      _ <- PersistenceSchema.userPreferenceDefaults += userPreferences.map(_.copy(community = communityId)).getOrElse(UserPreferenceDefaults.createDefault(communityId))
    } yield (communityId, adminOrganisationId)
  }

  /**
    * Gets community with specified id
    */
  def getCommunityById(communityId: Long, withDefaultOrganisation: Boolean, withDefaultUserPreferences: Boolean): Future[Community] = {
    DB.run(
      for {
        c <- PersistenceSchema.communities.filter(_.id === communityId).result.head
        d <- PersistenceSchema.domains.filter(_.id === c.domain).result.headOption
        o <- {
          if (c.selfRegType != Enums.SelfRegistrationType.NotSupported.id && withDefaultOrganisation) {
            PersistenceSchema.organizations
              .filter(_.community === communityId)
              .filter(_.selfRegDefault === true)
              .result
              .headOption
          } else {
            DBIO.successful(None)
          }
        }
        p <- {
          if (withDefaultUserPreferences) {
            PersistenceSchema.userPreferenceDefaults
              .filter(_.community === communityId)
              .result
              .headOption
          } else {
            DBIO.successful(None)
          }
        }
      } yield new Community(c, d, o, p)
    )
  }

  def checkCommunityAllowsAutomationApi(communityId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.communities.filter(_.id === communityId).map(_.allowAutomationApi).result.headOption
    ).map(_.getOrElse(false))
  }

  private def updateCommunityDomainDependencies(community: Communities, domainId: Option[Long], onSuccess: mutable.ListBuffer[() => _]): DBIO[_] = {
    val actions = new ListBuffer[DBIO[_]]()
    if (community.domain.isDefined && domainId.isDefined && community.domain.get != domainId.get) {
      // New domain doesn't match previous domain. Remove conformance statements for previous domain.
      actions += conformanceManager.deleteConformanceStatementsForDomainAndCommunity(community.domain.get, community.id, onSuccess)
      // Remove also any trigger data that referred to domain parameters.
      actions += triggerHelper.deleteTriggerDataOfCommunityAndDomain(community.id, community.domain.get)
    } else if (community.domain.isEmpty && domainId.isDefined) {
      // Domain set for community that was not previously linked to a domain. Remove statements for other domains.
      val action = for {
        systemActors <- {
          // Get the conformance statement information to delete (system and actor IDs).
          PersistenceSchema.systemImplementsActors
            .join(PersistenceSchema.systems).on(_.systemId === _.id)
            .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
            .join(PersistenceSchema.actors).on(_._1._1.actorId === _.id)
            .filter(_._1._2.community === community.id)
            .filter(_._2.domain =!= domainId.get)
            .map(x => (x._1._1._1.actorId, x._1._1._1.systemId))
            .result
            .map(_.toList)
        }
        systemAndActorIds <- {
          // Put IDs in sets for easier processing (no need for deletion per each match).
          val actorIds = new util.HashSet[Long]
          val systemIds = new util.HashSet[Long]
          systemActors.foreach { systemActorPair =>
            actorIds.add(systemActorPair._1)
            systemIds.add(systemActorPair._2)
          }
          import scala.jdk.CollectionConverters._
          DBIO.successful((actorIds.asScala.toSet, systemIds.asScala.toSet))
        }
        _ <- {
          // Delete conformance statement data for collected IDs.
          for {
            _ <- PersistenceSchema.systemImplementsActors.filter(_.systemId inSet systemAndActorIds._2).filter(_.actorId inSet systemAndActorIds._1).delete
            _ <- PersistenceSchema.conformanceResults.filter(_.sut inSet systemAndActorIds._2).filter(_.actor inSet systemAndActorIds._1).delete
          } yield ()
        }
      } yield ()
      actions += action
    }
    toDBIO(actions)
  }

  private[managers] def updateCommunityDomain(community: Communities, domainId: Option[Long], onSuccess: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      _ <- updateCommunityDomainDependencies(community, domainId, onSuccess)
      _ <- {
        val qs = for {c <- PersistenceSchema.communities if c.id === community.id} yield c.domain
        qs.update(domainId)
      }
    } yield ()
  }

  private[managers] def updateCommunityInternal(community: Communities, shortName: String, fullName: String, supportEmail: Option[String],
                                                selfRegType: Short, selfRegToken: Option[String], selfRegTokenHelpText: Option[String], selfRegNotification: Boolean, interactionNotification: Boolean,
                                                description: Option[String], selfRegRestriction: Short, selfRegForceTemplateSelection: Boolean, selfRegForceRequiredProperties: Boolean,
                                                selfRegAllowOrganisationTokens: Boolean, selfRegAllowOrganisationTokenManagement: Boolean, selfRegForceOrganisationTokenInput: Boolean,
                                                selfRegJoinExisting: Boolean, selfRegJoinAsAdmin: Boolean, allowCertificateDownload: Boolean, allowCertificateDownloadAnyStatus: Boolean, allowStatementManagement: Boolean, allowSystemManagement: Boolean,
                                                allowPostTestOrganisationUpdates: Boolean, allowPostTestSystemUpdates: Boolean, allowPostTestStatementUpdates: Boolean, allowAutomationApi: Option[Boolean], allowCommunityView: Boolean, allowUserManagement: Boolean, allowXmlReports: Boolean, allowObsoleteSessionDeletion: Boolean,
                                                allowAdminSenderNames: Boolean, allowOrganisationSenderNames: Boolean, allowInternalMessages: Boolean, allowSessionComments: Boolean,
                                                apiKey: Option[String], domainId: Option[Long], checkApiKeyUniqueness: Boolean, userPreferences: Option[UserPreferenceDefaults], overrideExistingUserPreferences: Boolean, tags: Option[String], languages: Option[String],
                                                allowOrganisationMessages: Boolean, onSuccess: mutable.ListBuffer[() => _]) = {
    for {
      // Update short name.
      _ <- {
        if (shortName.nonEmpty && community.shortname != shortName) {
          for {
            _ <- PersistenceSchema.communities.filter(_.id === community.id).map(_.shortname).update(shortName)
            _ <- testResultManager.updateForUpdatedCommunity(community.id, shortName)
          } yield ()
        } else {
          DBIO.successful(())
        }
      }
      // Update full name.
      _ <- {
        if (fullName.nonEmpty && community.fullname != fullName) {
          PersistenceSchema.communities.filter(_.id === community.id).map(_.fullname).update(fullName)
        } else {
          DBIO.successful(())
        }
      }
      // Handle domain update.
      _ <- updateCommunityDomainDependencies(community, domainId, onSuccess)
      // Update core properties.
      _ <- PersistenceSchema.communities
        .filter(_.id === community.id)
        .map(c => (
          c.supportEmail, c.domain, c.description, c.allowCertificateDownload, c.allowCertificateDownloadAnyStatus, c.allowStatementManagement, c.allowSystemManagement,
          c.allowPostTestOrganisationUpdates, c.allowPostTestSystemUpdates, c.allowPostTestStatementUpdates, c.allowCommunityView,
          c.allowUserManagement, c.allowXmlReports, c.allowObsoleteSessionDeletion, c.allowAdminSenderNames, c.allowOrganisationSenderNames, c.allowInternalMessages, c.allowSessionComments, c.allowOrganisationMessages, c.interactionNotification, c.tags, c.languages
        ))
        .update(supportEmail, domainId, description, allowCertificateDownload, allowCertificateDownloadAnyStatus, allowStatementManagement, allowSystemManagement,
          allowPostTestOrganisationUpdates, allowPostTestSystemUpdates, allowPostTestStatementUpdates, allowCommunityView,
          allowUserManagement, allowXmlReports, allowObsoleteSessionDeletion, allowAdminSenderNames, allowOrganisationSenderNames, allowInternalMessages, allowSessionComments, allowOrganisationMessages, interactionNotification, tags,
          languages // Stored as provided: callers filter user input, but languages recorded by an import are kept.
        )
      // Update user preferences.
      _ <- {
        if (userPreferences.isDefined) {
          userPreferenceManager.updateUserPreferenceDefaults(community.id, userPreferences.get, overrideExistingUserPreferences)
        } else {
          DBIO.successful(())
        }
      }
      // Update self-registration properties.
      _ <- {
        if (Configurations.REGISTRATION_ENABLED) {
          PersistenceSchema.communities
            .filter(_.id === community.id)
            .map(c => (
              c.selfRegType, c.selfRegToken, c.selfRegTokenHelpText, c.selfRegNotification,
              c.selfRegRestriction, c.selfRegForceTemplateSelection, c.selfRegForceRequiredProperties,
              c.selfRegAllowOrganisationTokens, c.selfRegAllowOrganisationTokenManagement, c.selfRegForceOrganisationTokenInput, c.selfRegJoinExisting, c.selfRegJoinAsAdmin,
            ))
            .update(selfRegType, selfRegToken, selfRegTokenHelpText, selfRegNotification,
              selfRegRestriction, selfRegForceTemplateSelection, selfRegForceRequiredProperties,
              selfRegAllowOrganisationTokens, selfRegAllowOrganisationTokens && selfRegAllowOrganisationTokenManagement, selfRegAllowOrganisationTokens && selfRegForceOrganisationTokenInput,
              selfRegJoinExisting, selfRegJoinAsAdmin
            )
        } else {
          DBIO.successful(())
        }
      }
      // Update REST-API properties.
      _ <- {
        if (Configurations.AUTOMATION_API_ENABLED) {
          PersistenceSchema.communities.filter(_.id === community.id)
            .map(c => c.allowAutomationApi)
            .update(allowAutomationApi.getOrElse(community.allowAutomationApi))
        } else {
          DBIO.successful(())
        }
      }
      // API key update.
      replaceApiKey <- {
        if (apiKey.isDefined && checkApiKeyUniqueness) {
          PersistenceSchema.communities.filter(_.apiKey === apiKey.get).filter(_.id =!= community.id).exists.result
        } else {
          DBIO.successful(false)
        }
      }
      _ <- {
        if (apiKey.isDefined) {
          val apiKeyToUse = if (replaceApiKey) CryptoUtil.generateApiKey() else apiKey.get
          PersistenceSchema.communities.filter(_.id === community.id).map(_.apiKey).update(apiKeyToUse)
        } else {
          DBIO.successful(())
        }
      }
    } yield ()
  }

  def updateCommunityThroughAutomationApi(updateRequest: UpdateCommunityRequest, allowDomainChange: Boolean): Future[Unit] = {
    val onSuccess = ListBuffer[() => _]()
    val action = for {
      community <- {
        for {
          community <- PersistenceSchema.communities
            .filter(_.apiKey === updateRequest.communityApiKey)
            .result
            .headOption
          _ <- {
            if (community.isEmpty) {
              throw AutomationApiException(ErrorCodes.API_COMMUNITY_NOT_FOUND, "No community found for the provided API key")
            } else {
              DBIO.successful(())
            }
          }
        } yield community.get
      }
      domainIdToUse <- {
        if (updateRequest.domainApiKey.isDefined) {
          // We have a domain API key specified.
          if (updateRequest.domainApiKey.get.isEmpty && community.domain.isEmpty) {
            // No change for the domain (no domain is defined).
            DBIO.successful(None)
          } else if (updateRequest.domainApiKey.get.isEmpty && community.domain.isDefined ||
                     updateRequest.domainApiKey.get.isDefined && community.domain.isEmpty) {
            // We are setting or removing the community's domain. We can only do this when authenticating with the master API key.
            if (allowDomainChange) {
              if (updateRequest.domainApiKey.get.isDefined) {
                for {
                  domainId <- automationApiHelper.getDomainIdByDomainApiKey(updateRequest.domainApiKey.get.get)
                } yield Some(domainId)
              } else {
                DBIO.successful(None)
              }
            } else {
              throw AutomationApiException(ErrorCodes.API_COMMUNITY_DOMAIN_CHANGE_NOT_ALLOWED, "You are not allowed to change the community's domain when using a community API key for the authorisation header")
            }
          } else {
            // Both API keys are defined.
            for {
              newDomainId <- automationApiHelper.getDomainIdByDomainApiKey(updateRequest.domainApiKey.get.get)
              _ <- {
                if (newDomainId != community.domain.get) {
                  if (allowDomainChange) {
                    DBIO.successful(())
                  } else {
                    throw AutomationApiException(ErrorCodes.API_COMMUNITY_DOMAIN_CHANGE_NOT_ALLOWED, "You are not allowed to change the community's domain when using a community API key for the authorisation header")
                  }
                } else {
                  DBIO.successful(())
                }
              }
            } yield Some(newDomainId)
          }
        } else {
          // No change requested for the community's domain.
          DBIO.successful(community.domain)
        }
      }
      _ <- {
        updateCommunityInternal(community,
          updateRequest.shortName.getOrElse(community.shortname),
          updateRequest.fullName.getOrElse(community.fullname),
          updateRequest.supportEmail.getOrElse(community.supportEmail),
          community.selfRegType, community.selfRegToken, community.selfRegTokenHelpText, community.selfRegNotification,
          updateRequest.interactionNotifications.getOrElse(community.interactionNotification),
          updateRequest.description.getOrElse(community.description),
          community.selfRegRestriction, community.selfRegForceTemplateSelection, community.selfRegForceRequiredProperties,
          community.selfRegAllowOrganisationTokens, community.selfRegAllowOrganisationTokenManagement, community.selfRegForceOrganisationTokenInput,
          community.selfRegJoinExisting, community.selfRegJoinAsAdmin,
          community.allowCertificateDownload, community.allowCertificateDownloadAnyStatus, community.allowStatementManagement, community.allowSystemManagement,
          community.allowPostTestOrganisationUpdates, community.allowPostTestSystemUpdates, community.allowPostTestStatementUpdates,
          Some(community.allowAutomationApi), community.allowCommunityView, community.allowUserManagement, community.allowXmlReports, community.allowObsoleteSessionDeletion,
          community.allowAdminSenderNames, community.allowOrganisationSenderNames, community.allowInternalMessages, community.allowSessionComments, None, domainIdToUse,
          checkApiKeyUniqueness = false, None, overrideExistingUserPreferences = false, community.tags,
          updateRequest.languages.map(x => CommunityLanguages.serialise(x)).getOrElse(community.languages),
          community.allowOrganisationMessages, onSuccess
        )
      }
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, community.id.toString, updateRequest.translations)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccess), None, action).transactionally).flatMap { _ =>
      if (updateRequest.translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityCommunity, None) else Future.successful(())
    }
  }

  /**
    * Update community
    */
  def updateCommunity(communityId: Long, shortName: String, fullName: String, supportEmail: Option[String],
                      selfRegType: Short, selfRegToken: Option[String], selfRegTokenHelpText: Option[String],
                      selfRegNotification: Boolean, interactionNotification: Boolean, description: Option[String], selfRegRestriction: Short,
                      selfRegForceTemplateSelection: Boolean, selfRegForceRequiredProperties: Boolean,
                      selfRegAllowOrganisationTokens: Boolean, selfRegAllowOrganisationTokenManagement: Boolean,
                      selfRegForceOrganisationTokenInput: Boolean, selfRegJoinExisting: Boolean, selfRegJoinAsAdmin: Boolean,
                      allowCertificateDownload: Boolean, allowCertificateDownloadAnyStatus: Boolean, allowStatementManagement: Boolean, allowSystemManagement: Boolean,
                      allowPostTestOrganisationUpdates: Boolean, allowPostTestSystemUpdates: Boolean,
                      allowPostTestStatementUpdates: Boolean, allowAutomationApi: Option[Boolean], allowCommunityView: Boolean, allowUserManagement: Boolean, allowXmlReports: Boolean, allowObsoleteSessionDeletion: Boolean,
                      allowAdminSenderNames: Boolean, allowOrganisationSenderNames: Boolean, allowInternalMessages: Boolean, allowSessionComments: Boolean,
                      domainId: Option[Long], selfRegDefaultOrganisation: Option[Long], userPreferences: Option[UserPreferenceDefaults], overrideExistingUserPreferences: Boolean,
                      tags: Option[String], languages: List[String], allowOrganisationMessages: Boolean,
                      translations: FieldTranslations = Map.empty): Future[JsObject] = {

    val onSuccess = ListBuffer[() => _]()
    val dbAction = for {
      community <- PersistenceSchema.communities.filter(_.id === communityId).result.headOption
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, communityId.toString, translations)
      _ <- {
        if (community.isDefined) {
          updateCommunityInternal(
            community.get, shortName, fullName, supportEmail, selfRegType, selfRegToken, selfRegTokenHelpText,
            selfRegNotification, interactionNotification, description, selfRegRestriction, selfRegForceTemplateSelection, selfRegForceRequiredProperties,
            selfRegAllowOrganisationTokens, selfRegAllowOrganisationTokenManagement, selfRegForceOrganisationTokenInput, selfRegJoinExisting, selfRegJoinAsAdmin,
            allowCertificateDownload, allowCertificateDownloadAnyStatus, allowStatementManagement, allowSystemManagement,
            allowPostTestOrganisationUpdates, allowPostTestSystemUpdates, allowPostTestStatementUpdates, allowAutomationApi, allowCommunityView, allowUserManagement, allowXmlReports, allowObsoleteSessionDeletion,
            allowAdminSenderNames, allowOrganisationSenderNames, allowInternalMessages, allowSessionComments,
            None, domainId, checkApiKeyUniqueness = false, userPreferences, overrideExistingUserPreferences, tags, CommunityLanguages.serialise(languages),
            allowOrganisationMessages, onSuccess
          )
        } else {
          throw new IllegalArgumentException("Community with ID '" + communityId + "' not found")
        }
      }
      // Update the default self registration organisation. First remove the previous one (if defined).
      _ <- PersistenceSchema.organizations
        .filter(_.community === communityId)
        .filter(_.selfRegDefault === true)
        .map(_.selfRegDefault)
        .update(false)
      // If a default self registration is set then persist it.
      _ <- {
        if (selfRegDefaultOrganisation.isDefined) {
          PersistenceSchema.organizations
            .filter(_.community === communityId)
            .filter(_.adminOrganization === false)
            .filter(_.id === selfRegDefaultOrganisation.get)
            .map(_.selfRegDefault)
            .update(true)
        } else {
          DBIO.successful(())
        }
      }
      // The changes to the community's information visible to its users, to be pushed to them.
      changes <- {
        val updated = community.get.copy(
          shortname = if (shortName.nonEmpty) shortName else community.get.shortname,
          fullname = if (fullName.nonEmpty) fullName else community.get.fullname,
          allowCertificateDownload = allowCertificateDownload,
          allowCertificateDownloadAnyStatus = allowCertificateDownloadAnyStatus,
          allowStatementManagement = allowStatementManagement,
          allowSystemManagement = allowSystemManagement,
          allowPostTestOrganisationUpdates = allowPostTestOrganisationUpdates,
          allowPostTestSystemUpdates = allowPostTestSystemUpdates,
          allowPostTestStatementUpdates = allowPostTestStatementUpdates,
          allowAutomationApi = if (Configurations.AUTOMATION_API_ENABLED) allowAutomationApi.getOrElse(community.get.allowAutomationApi) else community.get.allowAutomationApi,
          allowCommunityView = allowCommunityView,
          allowUserManagement = allowUserManagement,
          allowXmlReports = allowXmlReports,
          allowObsoleteSessionDeletion = allowObsoleteSessionDeletion,
          allowAdminSenderNames = allowAdminSenderNames,
          allowOrganisationSenderNames = allowOrganisationSenderNames,
          allowInternalMessages = allowInternalMessages,
          allowSessionComments = allowSessionComments,
          allowOrganisationMessages = allowOrganisationMessages,
          selfRegAllowOrganisationTokens = if (Configurations.REGISTRATION_ENABLED) selfRegAllowOrganisationTokens else community.get.selfRegAllowOrganisationTokens,
          selfRegAllowOrganisationTokenManagement = if (Configurations.REGISTRATION_ENABLED) selfRegAllowOrganisationTokens && selfRegAllowOrganisationTokenManagement else community.get.selfRegAllowOrganisationTokenManagement,
          domain = domainId,
          languages = CommunityLanguages.serialise(languages)
        )
        for {
          domain <- {
            if (domainId.isDefined && domainId != community.get.domain) {
              PersistenceSchema.domains.filter(_.id === domainId.get).result.headOption
            } else {
              DBIO.successful(None)
            }
          }
        } yield JsonUtil.jsCommunityChanges(community.get, updated, domain)
      }
    } yield changes
    DB.run(dbActionFinalisation(Some(onSuccess), None, dbAction).transactionally).flatMap { changes =>
      if (translations.nonEmpty) {
        // The complete set of translated names is pushed (clients present the one of their language).
        for {
          _ <- dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(communityId.toString))
          names <- getCommunityNameTranslations(communityId)
        } yield changes + ("translations" -> JsonUtil.jsDataTranslations(names))
      } else {
        Future.successful(changes)
      }
    }
  }

  /**
    * Deletes the community with specified id
    */
  def deleteCommunity(communityId: Long): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = deleteCommunityInternal(communityId, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
  }

  def deleteCommunityThroughAutomationApi(communityApiKey: String): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityApiKey)
      _ <- deleteCommunityInternal(communityId, onSuccessCalls)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  def deleteCommunityInternal(communityId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      _ <- conformanceManager.deleteConformanceSnapshotsOfCommunity(communityId, onSuccessCalls)
      _ <- organizationManager.deleteOrganizationByCommunity(communityId, onSuccessCalls)
      _ <- customContentManager.deleteCustomContentByCommunity(communityId)
      _ <- triggerHelper.deleteTriggersByCommunity(communityId)
      _ <- testFlagManager.deleteTestFlagsByCommunity(communityId)
      _ <- testResultManager.updateForDeletedCommunity(communityId)
      _ <- deleteConformanceCertificateSettings(communityId)
      _ <- deleteConformanceOverviewCertificateSettings(communityId)
      _ <- deleteConformanceStatementDocumentationReportSettings(communityId)
      _ <- deleteOrganisationParametersByCommunity(communityId, onSuccessCalls)
      _ <- deleteSystemParametersByCommunity(communityId, onSuccessCalls)
      _ <- deletePropertyDocumentationByCommunity(communityId)
      _ <- communityResourceManager.deleteResourcesOfCommunity(communityId, onSuccessCalls)
      _ <- deleteCommunityKeystoreInternal(communityId)
      _ <- deleteCommunityReportStylesheets(communityId, onSuccessCalls)
      _ <- PersistenceSchema.communityReportSettings.filter(_.community === communityId).delete
      _ <- PersistenceSchema.communityLabels.filter(_.community === communityId).delete
      _ <- PersistenceSchema.userPreferenceDefaults.filter(_.community === communityId).delete
      _ <- PersistenceSchema.communities.filter(_.id === communityId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityCommunity, List(communityId.toString))
    } yield ()
  }

  private def deleteCommunityReportStylesheets(communityId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheets(communityId))
    DBIO.successful(())
  }

  /**
   * Record the translations of a new property definition (the translations are given as received from clients: the
   * labels of allowed values are identified by edit fields; labels of values that are not allowed are not recorded).
   */
  private def createParameterTranslationsAction(entityType: String, parameterId: Long, allowedValues: Option[String], translations: FieldTranslations): DBIO[_] = {
    if (translations.isEmpty) {
      DBIO.successful(())
    } else {
      for {
        _ <- dataTranslationManager.replaceAction(entityType, parameterId.toString, AllowedValueTranslations.toStored(translations))
        _ <- dataTranslationManager.pruneAllowedValueLabelsAction(entityType, parameterId.toString, AllowedValueTranslations.parseAllowedValues(allowedValues).map(_.key))
      } yield ()
    }
  }

  /**
   * Record the translations of an updated property definition and remove the label translations of values that are not
   * allowed (any more), whatever the origin of the update.
   */
  private def updateParameterTranslationsAction(entityType: String, parameterId: Long, allowedValues: Option[String], translations: FieldTranslations, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      _ <- dataTranslationManager.replaceAction(entityType, parameterId.toString, AllowedValueTranslations.toStored(translations))
      prunedCount <- dataTranslationManager.pruneAllowedValueLabelsAction(entityType, parameterId.toString, AllowedValueTranslations.parseAllowedValues(allowedValues).map(_.key))
      _ <- {
        if (translations.nonEmpty || prunedCount > 0) {
          onSuccessCalls += (() => dataTranslationManager.changed(entityType, Some(parameterId.toString)))
        }
        DBIO.successful(())
      }
    } yield ()
  }

  private def parameterTranslationsChanged(entityType: String, parameterId: Long, translations: FieldTranslations): Future[Unit] = {
    if (translations.nonEmpty) dataTranslationManager.changed(entityType, Some(parameterId.toString)) else Future.successful(())
  }

  def createOrganisationParameterInternal(parameter: OrganisationParameters, translations: FieldTranslations = Map.empty): DBIO[Long] = {
    for {
      parameterId <- PersistenceSchema.organisationParameters.returning(PersistenceSchema.organisationParameters.map(_.id)) += parameter
      _ <- createParameterTranslationsAction(DataTranslationManager.EntityOrganisationParameter, parameterId, parameter.allowedValues, translations)
    } yield parameterId
  }

  def createOrganisationParameter(parameter: OrganisationParameters, translations: FieldTranslations = Map.empty): Future[Long] = {
    DB.run(createOrganisationParameterInternal(parameter, translations).transactionally).flatMap { parameterId =>
      parameterTranslationsChanged(DataTranslationManager.EntityOrganisationParameter, parameterId, translations).map(_ => parameterId)
    }
  }

  private def setOrganisationParameterPrerequisitesForKey(communityId: Long, key: String, newKey: Option[String]): DBIO[_] = {
    if (newKey.isDefined) {
      val q = for {p <- PersistenceSchema.organisationParameters.filter(_.community === communityId).filter(_.dependsOn === key)} yield p.dependsOn
      q.update(newKey)
    } else {
      val q = for {p <- PersistenceSchema.organisationParameters.filter(_.community === communityId).filter(_.dependsOn === key)} yield (p.dependsOn, p.dependsOnValue)
      q.update(None, None)
    }
  }

  private def setSystemParameterPrerequisitesForKey(communityId: Long, key: String, newKey: Option[String]): DBIO[_] = {
    if (newKey.isDefined) {
      val q = for {p <- PersistenceSchema.systemParameters.filter(_.community === communityId).filter(_.dependsOn === key)} yield p.dependsOn
      q.update(newKey)
    } else {
      val q = for {p <- PersistenceSchema.systemParameters.filter(_.community === communityId).filter(_.dependsOn === key)} yield (p.dependsOn, p.dependsOnValue)
      q.update(None, None)
    }
  }

  def updateOrganisationParameterInternal(parameter: OrganisationParameters, updateDisplayOrder: Boolean, onSuccessCalls: mutable.ListBuffer[() => _], translations: FieldTranslations = Map.empty): DBIO[_] = {
    for {
      existingParameter <- PersistenceSchema.organisationParameters.filter(_.id === parameter.id).map(x => (x.community, x.testKey, x.kind)).result.head
      _ <- {
        if (!existingParameter._2.equals(parameter.testKey)) {
          // Update the dependsOn of other properties.
          setOrganisationParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, Some(parameter.testKey))
        } else if (PropertyKind.isSimpleLike(existingParameter._3) && !PropertyKind.isSimpleLike(parameter.kind)) {
          // Remove the dependsOn of other properties.
          setOrganisationParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, None)
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        if (existingParameter._3 != parameter.kind) {
          if (PropertyKind.valuesPreservedOnChange(existingParameter._3, parameter.kind)) {
            // Both the previous and new kind are text-based - keep the values, sanitising them if now rich text.
            sanitiseOrganisationParameterValuesIfRichText(parameter.id, parameter.kind)
          } else {
            // Remove previous values.
            onSuccessCalls += (() => repositoryUtils.deleteOrganisationPropertiesFolder(parameter.id))
            PersistenceSchema.organisationParameterValues.filter(_.parameter === parameter.id).delete
          }
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        // Don't update display order here.
        val q = for {p <- PersistenceSchema.organisationParameters if p.id === parameter.id} yield (p.description, p.use, p.kind, p.name, p.testKey, p.adminOnly, p.notForTests, p.inExports, p.inSelfRegistration, p.hidden, p.allowedValues, p.dependsOn, p.dependsOnValue, p.defaultValue)
        q.update(parameter.description, parameter.use, parameter.kind, parameter.name, parameter.testKey, parameter.adminOnly, parameter.notForTests, parameter.inExports, parameter.inSelfRegistration, parameter.hidden, parameter.allowedValues, parameter.dependsOn, parameter.dependsOnValue, parameter.defaultValue)
      }
      _ <- {
        if (updateDisplayOrder) {
          PersistenceSchema.organisationParameters.filter(_.id === parameter.id).map(_.displayOrder).update(parameter.displayOrder)
        } else {
          DBIO.successful(())
        }
      }
      _ <- updateParameterTranslationsAction(DataTranslationManager.EntityOrganisationParameter, parameter.id, parameter.allowedValues, translations, onSuccessCalls)
    } yield ()
  }

  /**
   * When an organisation property's kind changes between text kinds, the values already recorded for it are kept
   * as-is - unless the new kind is RICH_TEXT, in which case they are sanitised (they may so far contain raw,
   * unsanitised text if coming from e.g. a CODE or MULTILINE_TEXT kind).
   */
  private def sanitiseOrganisationParameterValuesIfRichText(parameterId: Long, newKind: String): DBIO[_] = {
    if (newKind == PropertyKind.RICH_TEXT) {
      for {
        existingValues <- PersistenceSchema.organisationParameterValues.filter(_.parameter === parameterId).result
        _ <- toDBIO(existingValues.map { existingValue =>
          PersistenceSchema.organisationParameterValues
            .filter(_.parameter === parameterId)
            .filter(_.organisation === existingValue.organisation)
            .map(_.value)
            .update(HtmlUtil.sanitizeMinimalEditorContent(existingValue.value))
        })
      } yield ()
    } else {
      DBIO.successful(())
    }
  }

  def updateOrganisationParameter(parameter: OrganisationParameters, translations: FieldTranslations = Map.empty): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, updateOrganisationParameterInternal(parameter, updateDisplayOrder = false, onSuccessCalls, translations)).transactionally).map(_ => ())
  }

  def updateOrganisationParameterDefinitionThroughAutomationApi(communityKey: String, input: CustomPropertyInfo): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      // Load communityID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityKey)
      // Ensure property exists.
      property <- checkOrganisationParameterExistence(communityId, input.key, expectedToExist = true, None)
      // If this depends on another property check that it exists.
      dependency <- checkDependedOrganisationParameterExistence(communityId, input.dependsOn.flatten, property.map(_.id))
      // Proceed with update.
      _ <- {
        val kind = automationApiHelper.propertyKind(input.kind, property.get.kind)
        val dependsOnStatus = automationApiHelper.propertyDependsOnStatus(input, dependency.flatMap(_.allowedValues))
        val allowedValues = if (PropertyKind.isSimpleLike(kind)) {
          input.allowedValues.map(x => automationApiHelper.propertyAllowedValuesText(x)).getOrElse(property.get.allowedValues)
        } else {
          None
        }
        updateOrganisationParameterInternal(OrganisationParameters(
          property.get.id,
          input.name.getOrElse(property.get.name),
          input.key,
          input.description.getOrElse(property.get.description),
          automationApiHelper.propertyUseText(input.required, property.get.use),
          kind,
          !input.editableByUsers.getOrElse(!property.get.adminOnly),
          !input.inTests.getOrElse(!property.get.notForTests),
          PropertyKind.isSimpleLike(kind) && input.inExports.getOrElse(property.get.inExports),
          input.inSelfRegistration.getOrElse(property.get.inSelfRegistration),
          input.hidden.getOrElse(property.get.hidden),
          allowedValues,
          input.displayOrder.getOrElse(property.get.displayOrder),
          dependsOnStatus._1.getOrElse(property.get.dependsOn),
          dependsOnStatus._2.getOrElse(property.get.dependsOnValue),
          if (PropertyKind.isSimpleLike(kind)) {
            automationApiHelper.propertyDefaultValue(
              input.defaultValue.getOrElse(property.get.defaultValue),
              input.allowedValues.getOrElse(property.get.allowedValues.map(x => JsonUtil.parseJsAllowedPropertyValues(x))),
              kind
            )
          } else {
            None
          },
          communityId
        ), updateDisplayOrder = true, onSuccessCalls, input.translations)
      }
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction.transactionally))
  }

  def updateSystemParameterDefinitionThroughAutomationApi(communityKey: String, input: CustomPropertyInfo): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      // Load communityID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityKey)
      // Ensure property exists.
      property <- checkSystemParameterExistence(communityId, input.key, expectedToExist = true, None)
      // If this depends on another property check that it exists.
      dependency <- checkDependedSystemParameterExistence(communityId, input.dependsOn.flatten, property.map(_.id))
      // Proceed with update.
      _ <- {
        val kind = automationApiHelper.propertyKind(input.kind, property.get.kind)
        val dependsOnStatus = automationApiHelper.propertyDependsOnStatus(input, dependency.flatMap(_.allowedValues))
        val allowedValues = if (PropertyKind.isSimpleLike(kind)) {
          input.allowedValues.map(x => automationApiHelper.propertyAllowedValuesText(x)).getOrElse(property.get.allowedValues)
        } else {
          None
        }
        updateSystemParameterInternal(SystemParameters(
          property.get.id,
          input.name.getOrElse(property.get.name),
          input.key,
          input.description.getOrElse(property.get.description),
          automationApiHelper.propertyUseText(input.required, property.get.use),
          kind,
          !input.editableByUsers.getOrElse(!property.get.adminOnly),
          !input.inTests.getOrElse(!property.get.notForTests),
          PropertyKind.isSimpleLike(kind) && input.inExports.getOrElse(property.get.inExports),
          input.hidden.getOrElse(property.get.hidden),
          allowedValues,
          input.displayOrder.getOrElse(property.get.displayOrder),
          dependsOnStatus._1.getOrElse(property.get.dependsOn),
          dependsOnStatus._2.getOrElse(property.get.dependsOnValue),
          if (PropertyKind.isSimpleLike(kind)) {
            automationApiHelper.propertyDefaultValue(
              input.defaultValue.getOrElse(property.get.defaultValue),
              input.allowedValues.getOrElse(property.get.allowedValues.map(x => JsonUtil.parseJsAllowedPropertyValues(x))),
              kind
            )
          } else {
            None
          },
          communityId
        ), updateDisplayOrder = true, onSuccessCalls, input.translations)
      }
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction.transactionally))
  }

  private def checkDependedOrganisationParameterExistence(communityId: Long, dependsOn: Option[String], propertyIdToIgnore: Option[Long]): DBIO[Option[OrganisationParameters]] = {
    if (dependsOn.isEmpty) {
      DBIO.successful(None)
    } else {
      for {
        property <- checkOrganisationParameterExistence(communityId, dependsOn.get, expectedToExist = true, propertyIdToIgnore)
        _ <- {
          if (!PropertyKind.isSimpleLike(property.get.kind)) {
            throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Property [%s] upon which this property depends on must be of simple type".formatted(dependsOn.get))
          } else {
            DBIO.successful(())
          }
        }
      } yield property
    }
  }

  private def checkDependedSystemParameterExistence(communityId: Long, dependsOn: Option[String], propertyIdToIgnore: Option[Long]): DBIO[Option[SystemParameters]] = {
    if (dependsOn.isEmpty) {
      DBIO.successful(None)
    } else {
      for {
        property <- checkSystemParameterExistence(communityId, dependsOn.get, expectedToExist = true, propertyIdToIgnore)
        _ <- {
          if (!PropertyKind.isSimpleLike(property.get.kind)) {
            throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Property [%s] upon which this property depends on must be of simple type".formatted(dependsOn.get))
          } else {
            DBIO.successful(())
          }
        }
      } yield property
    }
  }

  def deleteOrganisationParameterWrapper(parameterId: Long): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = deleteOrganisationParameter(parameterId, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
  }

  def deleteOrganisationParameterDefinitionThroughAutomationApi(communityKey: String, propertyKey: String): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      // Load community ID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityKey)
      // Ensure the property exists.
      property <- checkOrganisationParameterExistence(communityId, propertyKey, expectedToExist = true, None)
      // Delete property
      _ <- {
        deleteOrganisationParameter(property.get.id, onSuccessCalls)
      }
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally)
  }

  def deleteSystemParameterDefinitionThroughAutomationApi(communityKey: String, propertyApiKey: String): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      // Load community ID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityKey)
      // Ensure the property exists.
      property <- checkSystemParameterExistence(communityId, propertyApiKey, expectedToExist = true, None)
      // Delete property
      _ <- {
        deleteSystemParameter(property.get.id, onSuccessCalls)
      }
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally)
  }

  def deleteOrganisationParameter(parameterId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    onSuccessCalls += (() => repositoryUtils.deleteOrganisationPropertiesFolder(parameterId))
    for {
      _ <- triggerHelper.deleteTriggerDataByDataType(parameterId, TriggerDataType.OrganisationParameter)
      _ <- PersistenceSchema.organisationParameterValues.filter(_.parameter === parameterId).delete
      existingParameter <- PersistenceSchema.organisationParameters.filter(_.id === parameterId).map(x => (x.community, x.testKey, x.kind)).result.head
      _ <- {
        if (PropertyKind.isSimpleLike(existingParameter._3)) {
          setOrganisationParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, None)
        } else {
          DBIO.successful(())
        }
      }
      _ <- PersistenceSchema.organisationParameters.filter(_.id === parameterId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityOrganisationParameter, List(parameterId.toString))
      _ <- {
        onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityOrganisationParameter, Some(parameterId.toString)))
        DBIO.successful(())
      }
    } yield ()
  }

  private def deleteOrganisationParametersByCommunity(communityId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    // The values and files are already deleted as part of the organisation deletes
    for {
      ids <- PersistenceSchema.organisationParameters.filter(_.community === communityId).map(_.id).result
      _ <- PersistenceSchema.organisationParameters.filter(_.community === communityId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityOrganisationParameter, ids.map(_.toString))
      _ <- {
        if (ids.nonEmpty) onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityOrganisationParameter, None))
        DBIO.successful(())
      }
    } yield ()
  }

  def orderOrganisationParameters(communityId: Long, orderedIds: List[Long]): Future[Unit] = {
    val dbActions = ListBuffer[DBIO[_]]()
    var counter = 0
    orderedIds.foreach { id =>
      counter += 1
      val q = for { p <- PersistenceSchema.organisationParameters.filter(_.community === communityId).filter(_.id === id) } yield p.displayOrder
      dbActions += q.update(counter.toShort)
    }
    DB.run(toDBIO(dbActions).transactionally).map(_ => ())
  }

  def orderSystemParameters(communityId: Long, orderedIds: List[Long]): Future[Unit] = {
    val dbActions = ListBuffer[DBIO[_]]()
    var counter = 0
    orderedIds.foreach { id =>
      counter += 1
      val q = for { p <- PersistenceSchema.systemParameters.filter(_.community === communityId).filter(_.id === id) } yield p.displayOrder
      dbActions += q.update(counter.toShort)
    }
    DB.run(toDBIO(dbActions).transactionally).map(_ => ())
  }

  def createSystemParameterInternal(parameter: SystemParameters, translations: FieldTranslations = Map.empty): DBIO[Long] = {
    for {
      parameterId <- PersistenceSchema.systemParameters.returning(PersistenceSchema.systemParameters.map(_.id)) += parameter
      _ <- createParameterTranslationsAction(DataTranslationManager.EntitySystemParameter, parameterId, parameter.allowedValues, translations)
    } yield parameterId
  }

  def createSystemParameter(parameter: SystemParameters, translations: FieldTranslations = Map.empty): Future[Long] = {
    DB.run(createSystemParameterInternal(parameter, translations).transactionally).flatMap { parameterId =>
      parameterTranslationsChanged(DataTranslationManager.EntitySystemParameter, parameterId, translations).map(_ => parameterId)
    }
  }

  def updateSystemParameterInternal(parameter: SystemParameters, updateDisplayOrder: Boolean, onSuccessCalls: mutable.ListBuffer[() => _], translations: FieldTranslations = Map.empty): DBIO[_] = {
    for {
      existingParameter <- PersistenceSchema.systemParameters.filter(_.id === parameter.id).map(x => (x.community, x.testKey, x.kind)).result.head
      _ <- {
        if (!existingParameter._2.equals(parameter.testKey)) {
          // Update the dependsOn of other properties.
          setSystemParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, Some(parameter.testKey))
        } else if (PropertyKind.isSimpleLike(existingParameter._3) && !PropertyKind.isSimpleLike(parameter.kind)) {
          // Remove the dependsOn of other properties.
          setSystemParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, None)
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        if (existingParameter._3 != parameter.kind) {
          if (PropertyKind.valuesPreservedOnChange(existingParameter._3, parameter.kind)) {
            // Both the previous and new kind are text-based - keep the values, sanitising them if now rich text.
            sanitiseSystemParameterValuesIfRichText(parameter.id, parameter.kind)
          } else {
            // Remove previous values.
            onSuccessCalls += (() => repositoryUtils.deleteSystemPropertiesFolder(parameter.id))
            PersistenceSchema.systemParameterValues.filter(_.parameter === parameter.id).delete
          }
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        // Don't update display order here.
        val q = for {p <- PersistenceSchema.systemParameters if p.id === parameter.id} yield (p.description, p.use, p.kind, p.name, p.testKey, p.adminOnly, p.notForTests, p.inExports, p.hidden, p.allowedValues, p.dependsOn, p.dependsOnValue, p.defaultValue)
        q.update(parameter.description, parameter.use, parameter.kind, parameter.name, parameter.testKey, parameter.adminOnly, parameter.notForTests, parameter.inExports, parameter.hidden, parameter.allowedValues, parameter.dependsOn, parameter.dependsOnValue, parameter.defaultValue)
      }
      _ <- {
        if (updateDisplayOrder) {
          PersistenceSchema.systemParameters.filter(_.id === parameter.id).map(_.displayOrder).update(parameter.displayOrder)
        } else {
          DBIO.successful(())
        }
      }
      _ <- updateParameterTranslationsAction(DataTranslationManager.EntitySystemParameter, parameter.id, parameter.allowedValues, translations, onSuccessCalls)
    } yield ()
  }

  /**
   * When a system property's kind changes between text kinds, the values already recorded for it are kept
   * as-is - unless the new kind is RICH_TEXT, in which case they are sanitised (they may so far contain raw,
   * unsanitised text if coming from e.g. a CODE or MULTILINE_TEXT kind).
   */
  private def sanitiseSystemParameterValuesIfRichText(parameterId: Long, newKind: String): DBIO[_] = {
    if (newKind == PropertyKind.RICH_TEXT) {
      for {
        existingValues <- PersistenceSchema.systemParameterValues.filter(_.parameter === parameterId).result
        _ <- toDBIO(existingValues.map { existingValue =>
          PersistenceSchema.systemParameterValues
            .filter(_.parameter === parameterId)
            .filter(_.system === existingValue.system)
            .map(_.value)
            .update(HtmlUtil.sanitizeMinimalEditorContent(existingValue.value))
        })
      } yield ()
    } else {
      DBIO.successful(())
    }
  }

  def updateSystemParameter(parameter: SystemParameters, translations: FieldTranslations = Map.empty): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, updateSystemParameterInternal(parameter, updateDisplayOrder = false, onSuccessCalls, translations)).transactionally).map(_ => ())
  }

  def deleteSystemParameterWrapper(parameterId: Long): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = deleteSystemParameter(parameterId, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
  }

  def deleteSystemParameter(parameterId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    onSuccessCalls += (() => repositoryUtils.deleteSystemPropertiesFolder(parameterId))
    for {
      _ <- triggerHelper.deleteTriggerDataByDataType(parameterId, TriggerDataType.SystemParameter)
      _ <- PersistenceSchema.systemParameterValues.filter(_.parameter === parameterId).delete
      existingParameter <- PersistenceSchema.systemParameters.filter(_.id === parameterId).map(x => (x.community, x.testKey, x.kind)).result.head
      _ <- {
        if (PropertyKind.isSimpleLike(existingParameter._3)) {
          setSystemParameterPrerequisitesForKey(existingParameter._1, existingParameter._2, None)
        } else {
          DBIO.successful(())
        }
      }
      _ <- PersistenceSchema.systemParameters.filter(_.id === parameterId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntitySystemParameter, List(parameterId.toString))
      _ <- {
        onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntitySystemParameter, Some(parameterId.toString)))
        DBIO.successful(())
      }
    } yield ()
  }

  private def deleteSystemParametersByCommunity(communityId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    // The values and files are already deleted as part of the system deletes
    for {
      ids <- PersistenceSchema.systemParameters.filter(_.community === communityId).map(_.id).result
      _ <- PersistenceSchema.systemParameters.filter(_.community === communityId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntitySystemParameter, ids.map(_.toString))
      _ <- {
        if (ids.nonEmpty) onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntitySystemParameter, None))
        DBIO.successful(())
      }
    } yield ()
  }

  def checkOrganisationParameterExists(parameter: OrganisationParameters, isUpdate: Boolean): Future[Boolean] = {
    var q = PersistenceSchema.organisationParameters
      .filter(_.community === parameter.community)
      .filter(x => {
        x.name === parameter.name || x.testKey === parameter.testKey
      })
    if (isUpdate) {
      q = q.filter(_.id =!= parameter.id)
    }
    DB.run(q.result.headOption).map(_.isDefined)
  }

  def checkSystemParameterExists(parameter: SystemParameters, isUpdate: Boolean): Future[Boolean] = {
    var q = PersistenceSchema.systemParameters
      .filter(_.community === parameter.community)
      .filter(x => {
        x.name === parameter.name || x.testKey === parameter.testKey
      })
    if (isUpdate) {
      q = q.filter(_.id =!= parameter.id)
    }
    DB.run(q.result.headOption).map(_.isDefined)
  }

  def getOrganisationParameterById(parameterId: Long): Future[Option[OrganisationParameters]] = {
    DB.run(PersistenceSchema.organisationParameters.filter(_.id === parameterId).result.headOption)
  }

  def getSystemParameterById(parameterId: Long): Future[Option[SystemParameters]] = {
    DB.run(PersistenceSchema.systemParameters.filter(_.id === parameterId).result.headOption)
  }

  def getOrganisationParameters(communityId: Long): Future[List[OrganisationParameters]] = {
    getOrganisationParameters(communityId, None, onlyPublic = false)
  }

  def getOrganisationParameters(communityId: Long, forFiltering: Option[Boolean], onlyPublic: Boolean): Future[List[OrganisationParameters]] = {
    var typesToCheck: Option[Set[String]] = None
    if (forFiltering.isDefined && forFiltering.get) {
      typesToCheck = Some(PropertyKind.SIMPLE_LIKE)
    }
    DB.run(PersistenceSchema.organisationParameters
      .filter(_.community === communityId)
      .filterOpt(typesToCheck)((table, propertyTypes)=> table.kind inSet propertyTypes)
      .filterIf(onlyPublic)(_.hidden === false)
      .sortBy(x => (x.displayOrder.asc, x.name.asc))
      .result).map(_.toList)
  }

  def getSimpleOrganisationParameters(communityId: Long, forExports: Option[Boolean]): Future[List[OrganisationParameters]] = {
    DB.run(PersistenceSchema.organisationParameters
      .filter(_.community === communityId)
      .filterOpt(forExports)((q, flag) => q.inExports === flag)
      .filter(_.kind inSet PropertyKind.SIMPLE_LIKE)
      .sortBy(_.testKey.asc)
      .result).map(_.toList)
  }

  private def getOrganisationParametersValuesForExport(communityId: Long, organisationIds: Option[List[Long]]): Future[Map[Long, Map[Long, String]]] = {
    // Maps are based on organisationID, parameterID pointing to value.
    var query = PersistenceSchema.organisationParameterValues
      .join(PersistenceSchema.organisationParameters).on(_.parameter === _.id)
      .join(PersistenceSchema.organizations).on(_._1.organisation === _.id)
      .filter(_._2.community === communityId)
      .filter(_._1._2.inExports === true)
      .filter(_._1._2.kind inSet PropertyKind.SIMPLE_LIKE)
    if (organisationIds.isDefined) {
      query = query.filter(_._2.id inSet organisationIds.get)
    }
    DB.run(query.result).map { values =>
      val valuesPerOrganisation = mutable.Map[Long, mutable.Map[Long, String]]()
      values.foreach{ value =>
        var parameterMap = valuesPerOrganisation.get(value._2.id)
        if (parameterMap.isEmpty) {
          parameterMap = Some(mutable.Map[Long, String]())
          valuesPerOrganisation(value._2.id) = parameterMap.get
        }
        parameterMap.get(value._1._1.parameter) = value._1._1.value
      }
      valuesPerOrganisation.view.mapValues(_.toMap).toMap
    }
  }

  def getSystemParameters(communityId: Long): Future[List[SystemParameters]] = {
    getSystemParameters(communityId, None, onlyPublic = false)
  }

  def getSystemParameters(communityId: Long, forFiltering: Option[Boolean], onlyPublic: Boolean): Future[List[SystemParameters]] = {
    var typesToCheck: Option[Set[String]] = None
    if (forFiltering.isDefined && forFiltering.get) {
      typesToCheck = Some(PropertyKind.SIMPLE_LIKE)
    }
    DB.run(PersistenceSchema.systemParameters
      .filter(_.community === communityId)
      .filterOpt(typesToCheck)((table, propertyTypes)=> table.kind inSet propertyTypes)
      .filterIf(onlyPublic)(_.hidden === false)
      .sortBy(x => (x.displayOrder.asc, x.name.asc))
      .result).map(_.toList)
  }

  /**
   * The organisation property definitions of a community for presentation: the name, description and labels of allowed
   * values are translated to the given language (where translations exist).
   */
  def getOrganisationParametersTranslated(communityId: Long, forFiltering: Option[Boolean], onlyPublic: Boolean, language: String): Future[List[OrganisationParameters]] = {
    getOrganisationParameters(communityId, forFiltering, onlyPublic).flatMap { parameters =>
      dataTranslationManager.translateOrganisationParameters(parameters, Some(language)).map { translated =>
        parameters.map(x => translated.getOrElse(x.id, x))
      }
    }
  }

  /**
   * The system property definitions of a community for presentation (see `getOrganisationParametersTranslated`).
   */
  def getSystemParametersTranslated(communityId: Long, forFiltering: Option[Boolean], onlyPublic: Boolean, language: String): Future[List[SystemParameters]] = {
    getSystemParameters(communityId, forFiltering, onlyPublic).flatMap { parameters =>
      dataTranslationManager.translateSystemParameters(parameters, Some(language)).map { translated =>
        parameters.map(x => translated.getOrElse(x.id, x))
      }
    }
  }

  /**
   * The organisation property definitions of a community for editing, with their translations (by parameter ID).
   */
  def getOrganisationParametersForEditing(communityId: Long, forFiltering: Option[Boolean]): Future[(List[OrganisationParameters], EntityTranslations[String])] = {
    for {
      parameters <- getOrganisationParameters(communityId, forFiltering, onlyPublic = false)
      translations <- dataTranslationManager.getAllOf(DataTranslationManager.EntityOrganisationParameter, parameters.map(_.id.toString))
    } yield (parameters, translations)
  }

  /**
   * The system property definitions of a community for editing, with their translations (by parameter ID).
   */
  def getSystemParametersForEditing(communityId: Long, forFiltering: Option[Boolean]): Future[(List[SystemParameters], EntityTranslations[String])] = {
    for {
      parameters <- getSystemParameters(communityId, forFiltering, onlyPublic = false)
      translations <- dataTranslationManager.getAllOf(DataTranslationManager.EntitySystemParameter, parameters.map(_.id.toString))
    } yield (parameters, translations)
  }

  def getSimpleSystemParameters(communityId: Long, forExports: Option[Boolean]): Future[List[SystemParameters]] = {
    DB.run(PersistenceSchema.systemParameters
      .filter(_.community === communityId)
      .filterOpt(forExports)((q, flag) => q.inExports === flag)
      .filter(_.kind inSet PropertyKind.SIMPLE_LIKE)
      .sortBy(_.testKey.asc)
      .result).map(_.toList)
  }

  def getParameterInfo(communityId: Long, organizationIds: Option[List[Long]], systemIds: Option[List[Long]]): Future[ParameterInfo] = {
    // Run futures in parallel
    getSimpleOrganisationParameters(communityId, Some(true)).zip(
      getOrganisationParametersValuesForExport(communityId, organizationIds).zip(
        getSimpleSystemParameters(communityId, Some(true)).zip(
          getSystemParametersValuesForExport(communityId, organizationIds, systemIds)
        )
      )
    ).map { results =>
      // Flatten the results
      ParameterInfo(results._1, results._2._1, results._2._2._1, results._2._2._2)
    }
  }

  private def getSystemParametersValuesForExport(communityId: Long, organisationIds: Option[List[Long]], systemIds: Option[List[Long]]): Future[Map[Long, Map[Long, String]]] = {
    // Maps are based on systemID, parameterID pointing to value.
    var query = PersistenceSchema.systemParameterValues
      .join(PersistenceSchema.systemParameters).on(_.parameter === _.id)
      .join(PersistenceSchema.systems).on(_._1.system === _.id)
      .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
      .filter(_._2.community === communityId)
      .filter(_._1._1._2.inExports === true)
      .filter(_._1._1._2.kind inSet PropertyKind.SIMPLE_LIKE)
    if (organisationIds.isDefined) {
      query = query.filter(_._2.id inSet organisationIds.get)
    }
    if (systemIds.isDefined) {
      query = query.filter(_._1._2.id inSet systemIds.get)
    }
    DB.run(query.result).map { values =>
      val valuesPerSystem = mutable.Map[Long, mutable.Map[Long, String]]()
      values.foreach{ value =>
        var parameterMap = valuesPerSystem.get(value._1._2.id)
        if (parameterMap.isEmpty) {
          parameterMap = Some(scala.collection.mutable.Map[Long, String]())
          valuesPerSystem(value._1._2.id) = parameterMap.get
        }
        parameterMap.get(value._1._1._2.id) = value._1._1._1.value
      }
      valuesPerSystem.view.mapValues(_.toMap).toMap
    }
  }

  def deleteCommunityLabel(communityId: Long, labelType: Short, language: String): DBIO[_] = {
    PersistenceSchema.communityLabels.filter(_.community === communityId).filter(_.labelType === labelType).filter(_.language === language).delete
  }

  def createCommunityLabel(label: CommunityLabels): DBIO[_] = {
    PersistenceSchema.communityLabels += label
  }

  private def setCommunityLabelsInternal(communityId: Long, labels: List[CommunityLabels]): DBIO[_] = {
    val actions = new ListBuffer[DBIO[_]]()
    // Delete existing labels
    actions += PersistenceSchema.communityLabels.filter(_.community === communityId).delete
    // Add new labels
    labels.foreach { label =>
      actions += (PersistenceSchema.communityLabels += label)
    }
    toDBIO(actions)
  }

  def setCommunityLabels(communityId: Long, labels: List[CommunityLabels]): Future[Unit] = {
    DB.run(setCommunityLabelsInternal(communityId, labels).transactionally).map(_ => ())
  }

  def getCommunityLabels(communityId: Long): Future[List[CommunityLabels]] = {
    DB.run(getCommunityLabelsInternal(communityId)).map(_.toList)
  }

  private def getCommunityLabelsInternal(communityId: Long): DBIO[Seq[CommunityLabels]] = {
    PersistenceSchema.communityLabels
      .filter(_.community === communityId)
      .result
  }

  def getCommunityKeystoreType(communityId: Long): Future[Option[String]] = {
    DB.run(PersistenceSchema.communityKeystores.filter(_.community === communityId).map(_.keystoreType).result.headOption)
  }

  def getCommunityKeystore(communityId: Long, decryptKeys: Boolean): Future[Option[CommunityKeystore]] = {
    DB.run(PersistenceSchema.communityKeystores.filter(_.community === communityId).result.headOption).map { keystore =>
      if (decryptKeys && keystore.isDefined) {
        Some(keystore.get.withDecryptedKeys())
      } else {
        keystore
      }
    }
  }

  def deleteCommunityKeystore(communityId: Long): Future[Unit] = {
    DB.run(deleteCommunityKeystoreInternal(communityId).transactionally).map(_ => ())
  }

  def deleteCommunityKeystoreInternal(communityId: Long): DBIO[_] = {
    PersistenceSchema.communityKeystores.filter(_.community === communityId).delete
  }

  def saveCommunityKeystoreInternal(communityId: Long, keystoreType: String, keystoreData: Option[String], keyPass: Option[String], keystorePass: Option[String]): DBIO[_] = {
    // Prepare passwords
    val keyPassToUse = if (keyPass.isDefined) {
      Some(MimeUtil.encryptString(keyPass.get))
    } else {
      None
    }
    val keystorePassToUse = if (keystorePass.isDefined) {
      Some(MimeUtil.encryptString(keystorePass.get))
    } else {
      None
    }
    // Proceed with updates
    val query = for {
      existingSettingsInfo <- PersistenceSchema.communityKeystores.filter(_.community === communityId).map(x => (x.id, x.keystoreType)).result.headOption
      _ <- if (existingSettingsInfo.isEmpty) {
        // Create new keystore
        if (keystoreData.isEmpty || keystorePassToUse.isEmpty || keyPassToUse.isEmpty) {
          throw new IllegalArgumentException("Missing expect keystore information")
        }
        PersistenceSchema.insertCommunityKeystore += CommunityKeystore(0L, keystoreData.get, keystoreType, keystorePassToUse.get, keyPassToUse.get, communityId)
      } else {
        // Update existing keystore
        val actions = ListBuffer[DBIO[_]]()
        if (keystoreData.isDefined) {
          actions += PersistenceSchema.communityKeystores.filter(_.id === existingSettingsInfo.get._1)
            .map(_.keystoreFile)
            .update(keystoreData.get)
        }
        if (keystorePassToUse.isDefined) {
          actions += PersistenceSchema.communityKeystores.filter(_.id === existingSettingsInfo.get._1)
            .map(x => (x.keystorePassword, x.keyPassword))
            .update((keystorePassToUse.get, keyPassToUse.get))
        }
        if (existingSettingsInfo.get._2 != keystoreType) {
          actions += PersistenceSchema.communityKeystores.filter(_.id === existingSettingsInfo.get._1)
            .map(_.keystoreType)
            .update(keystoreType)
        }
        toDBIO(actions)
      }
    } yield ()
    query
  }

  def saveCommunityKeystore(communityId: Long, keystoreType: String, keystoreData: Option[String], keyPass: Option[String], keystorePass: Option[String]): Future[Unit] = {
    val query = saveCommunityKeystoreInternal(communityId, keystoreType, keystoreData, keyPass, keystorePass)
    DB.run(query.transactionally).map(_ => ())
  }

  def getConformanceCertificateSettingsForExport(communityId: Long, snapshotId: Option[Long]): Future[ConformanceCertificateInfo] = {
    getConformanceCertificateSettingsWrapper(communityId, defaultIfMissing = true, snapshotId).flatMap { settings =>
      getCommunityKeystore(communityId, decryptKeys = true).map { keystore =>
        settings.get.toConformanceCertificateInfo(keystore)
      }
    }
  }

  def getConformanceCertificateSettingsWrapper(communityId: Long, defaultIfMissing: Boolean, snapshotId: Option[Long]): Future[Option[ConformanceCertificate]] = {
    DB.run(getConformanceCertificateSettings(communityId, snapshotId)).map { settings =>
      if (settings.isEmpty && defaultIfMissing) {
        val title = "Conformance Certificate"
        Some(ConformanceCertificate(
          id = 0L, title = Some(title), includeTitle = true, includeMessage = false, includeTestStatus = true, includeTestCases = true,
          includeDetails = true, includeSignature = false, includePageNumbers = true, message = None, community = communityId
        ))
      } else {
        settings
      }
    }
  }

  /**
   * The levels (all, domain, group, specification) for which overview certificates are enabled in the community.
   */
  def conformanceOverviewCertificateEnabledLevels(communityId: Long): Future[(Boolean, Boolean, Boolean, Boolean)] = {
    DB.run(conformanceOverviewCertificateEnabledLevelsInternal(communityId))
  }

  def conformanceOverviewCertificateEnabledLevelsInternal(communityId: Long): DBIO[(Boolean, Boolean, Boolean, Boolean)] = {
    PersistenceSchema.conformanceOverviewCertificates
      .filter(_.community === communityId)
      .map(x => (x.enableAllLevel, x.enableDomainLevel, x.enableGroupLevel, x.enableSpecificationLevel))
      .result
      .headOption
      .map(_.getOrElse((false, false, false, false)))
  }

  /** Whether organisation users of the community may download certificates regardless of the testing status. */
  def allowCertificateDownloadAnyStatusInternal(communityId: Long): DBIO[Boolean] = {
    PersistenceSchema.communities
      .filter(_.id === communityId)
      .map(_.allowCertificateDownloadAnyStatus)
      .result
      .headOption
      .map(_.getOrElse(false))
  }

  def conformanceOverviewCertificateEnabledInternal(communityId: Long, level: OverviewLevelType): DBIO[Boolean] = {
    conformanceOverviewCertificateEnabledLevelsInternal(communityId).map { flags =>
      level match {
        case OverviewLevelType.DomainLevel => flags._2
        case OverviewLevelType.SpecificationGroupLevel => flags._3
        case OverviewLevelType.SpecificationLevel => flags._4
        case _ => flags._1
      }
    }
  }

  def getConformanceOverviewCertificateSettingsWrapper(communityId: Long, defaultIfMissing: Boolean, snapshotId: Option[Long], levelForMessage: Option[OverviewLevelType], identifierForMessage: Option[Long]): Future[Option[ConformanceOverviewCertificateWithMessages]] = {
    DB.run(getConformanceOverviewCertificateSettings(communityId, snapshotId, levelForMessage, identifierForMessage)).map { settings =>
      if (settings.isEmpty && defaultIfMissing) {
        val title = "Conformance Overview Certificate"
        Some(
          ConformanceOverviewCertificateWithMessages(
            ConformanceOverviewCertificate(
              id = 0L, title = Some(title), includeTitle = true, includeMessage = false, includeStatementStatus = true, includeStatements = true, includeStatementDetails = true,
              includeDetails = true, includeSignature = false, includePageNumbers = true, enableAllLevel = false, enableDomainLevel = false,
              enableGroupLevel = false, enableSpecificationLevel = false, community = communityId
            ),
            List.empty
          )
        )
      } else {
        settings
      }
    }
  }

  /**
   * The settings of the conformance statement certificate of a community, with the translations of their title and
   * message (for editing).
   */
  def getConformanceCertificateSettingsForEditing(communityId: Long): Future[Option[(ConformanceCertificate, FieldTranslations)]] = {
    for {
      settings <- getConformanceCertificateSettingsWrapper(communityId, defaultIfMissing = true, None)
      translations <- dataTranslationManager.getAll(DataTranslationManager.EntityConformanceCertificate, communityId.toString)
    } yield settings.map((_, translations))
  }

  /**
   * The settings of the conformance statement certificate of a community with the title and message presented in the
   * given language (for presenting them before a certificate is produced).
   */
  def getTranslatedConformanceCertificateSettings(communityId: Long, language: String): Future[Option[ConformanceCertificate]] = {
    for {
      settings <- getConformanceCertificateSettingsWrapper(communityId, defaultIfMissing = true, None)
      texts <- dataTranslationManager.statementCertificateTexts(communityId, None, language)
    } yield settings.map(x => x.copy(title = texts.titleFor(x.title), message = texts.messageFor(x.message)))
  }

  /**
   * The message of the conformance statement certificate of a community (or the one of a snapshot) in the given language.
   */
  def getTranslatedConformanceStatementCertificateMessage(snapshotId: Option[Long], communityId: Long, language: String): Future[Option[String]] = {
    for {
      message <- getConformanceStatementCertificateMessage(snapshotId, communityId)
      texts <- if (message.isDefined) dataTranslationManager.statementCertificateTexts(communityId, snapshotId, language) else Future.successful(DataTranslationManager.CertificateTexts(None, None))
    } yield texts.messageFor(message)
  }

  /**
   * The message of a conformance overview certificate in the given language.
   */
  def getTranslatedConformanceOverviewCertificateMessage(snapshot: Option[Long], messageId: Long, communityId: Long, language: String): Future[Option[String]] = {
    for {
      message <- getConformanceOverviewCertificateMessage(snapshot.isDefined, messageId)
      texts <- if (message.isDefined) dataTranslationManager.overviewCertificateTexts(communityId, Some(messageId), snapshot, language) else Future.successful(DataTranslationManager.CertificateTexts(None, None))
    } yield texts.messageFor(message)
  }

  /**
   * The settings and messages of the conformance overview certificate of a community, with the translations of their
   * title and messages (for editing). The translations of the messages follow the order of the messages.
   */
  def getConformanceOverviewCertificateSettingsForEditing(communityId: Long): Future[Option[(ConformanceOverviewCertificateWithMessages, ConformanceOverviewCertificateTranslations)]] = {
    for {
      settings <- getConformanceOverviewCertificateSettingsWrapper(communityId, defaultIfMissing = true, None, None, None)
      titleTranslations <- dataTranslationManager.getAll(DataTranslationManager.EntityConformanceOverviewCertificate, communityId.toString)
      messageTranslations <- dataTranslationManager.getAllOf(DataTranslationManager.EntityConformanceOverviewCertificateMessage, settings.map(_.messages.map(_.id.toString)).getOrElse(List.empty))
    } yield settings.map { data =>
      (data, ConformanceOverviewCertificateTranslations(titleTranslations, data.messages.toList.map(message => messageTranslations.getOrElse(message.id.toString, Map.empty))))
    }
  }

  /**
   * The settings of the conformance overview certificate of a community with the title and the applicable message
   * presented in the given language (for presenting them before a certificate is produced).
   */
  def getTranslatedConformanceOverviewCertificateSettings(communityId: Long, snapshotId: Option[Long], levelForMessage: Option[OverviewLevelType], identifierForMessage: Option[Long], language: String): Future[Option[ConformanceOverviewCertificateWithMessages]] = {
    getConformanceOverviewCertificateSettingsWrapper(communityId, defaultIfMissing = true, snapshotId, levelForMessage, identifierForMessage).flatMap {
      case Some(data) =>
        Future.sequence(data.messages.toList.map { message =>
          dataTranslationManager.overviewCertificateTexts(communityId, Some(message.id), snapshotId, language).map { texts =>
            message.copy(message = texts.messageFor(Some(message.message)).getOrElse(message.message))
          }
        }).zip(dataTranslationManager.overviewCertificateTexts(communityId, None, snapshotId, language)).map { case (messages, texts) =>
          Some(ConformanceOverviewCertificateWithMessages(data.settings.copy(title = texts.titleFor(data.settings.title)), messages))
        }
      case None => Future.successful(None)
    }
  }

  private def getConformanceCertificateSettings(communityId: Long, snapshotId: Option[Long]): DBIO[Option[ConformanceCertificate]] = {
    if (snapshotId.isEmpty) {
      PersistenceSchema.conformanceCertificates.filter(_.community === communityId).result.headOption
    } else {
      for {
        settings <- PersistenceSchema.conformanceCertificates.filter(_.community === communityId).result.headOption
        messageToUse <- {
          if (settings.isDefined && settings.get.includeMessage) {
            PersistenceSchema.conformanceSnapshotCertificateMessages.filter(_.snapshotId === snapshotId).map(_.message).result.headOption
          } else {
            DBIO.successful(None)
          }
        }
        settingsToUse <- {
          if (messageToUse.isDefined) {
            DBIO.successful(Some(settings.get.withMessage(messageToUse.get)))
          } else {
            DBIO.successful(settings)
          }
        }
      } yield settingsToUse
    }
  }

  def getConformanceStatementCertificateMessage(snapshotId: Option[Long], communityId: Long): Future[Option[String]] = {
    DB.run(
      for {
        message <- if (snapshotId.isEmpty) {
          PersistenceSchema.conformanceCertificates.filter(_.community === communityId).map(_.message).result.headOption
        } else {
          DBIO.successful(None)
        }
        snapshotMessage <- if (snapshotId.isDefined) {
          PersistenceSchema.conformanceSnapshotCertificateMessages.filter(_.snapshotId === snapshotId.get).map(_.message).result.headOption
        } else {
          DBIO.successful(None)
        }
        messageToUse <- if (snapshotId.isEmpty) {
          DBIO.successful(message.flatten)
        } else {
          DBIO.successful(snapshotMessage)
        }
      } yield messageToUse
    )
  }

  def getConformanceOverviewCertificateMessage(snapshot: Boolean, messageId: Long): Future[Option[String]] = {
    DB.run(for {
        message <- if (snapshot) {
          PersistenceSchema.conformanceSnapshotOverviewCertificateMessages.filter(_.id === messageId).map(_.message).result.headOption
        } else {
          PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.id === messageId).map(_.message).result.headOption
        }
      } yield message
    )
  }

  private def getConformanceOverviewCertificateSettings(communityId: Long, snapshotId: Option[Long], levelForMessage: Option[OverviewLevelType], identifierForMessage: Option[Long]): DBIO[Option[ConformanceOverviewCertificateWithMessages]] = {
    for {
      settings <- PersistenceSchema.conformanceOverviewCertificates.filter(_.community === communityId).result.headOption
      messages <- {
        // Load the current messages if this not related to a snapshot
        if (snapshotId.isEmpty && settings.isDefined && settings.get.includeMessage) {
          PersistenceSchema.conformanceOverviewCertificateMessages
            .filter(_.community === communityId)
            .filterOpt(levelForMessage)((q, level) => q.messageType === level.id.toShort)
            .result
        } else {
          DBIO.successful(Seq.empty)
        }
      }
      snapshotMessages <- {
        // Load the snapshot messages if this is related to a snapshot
        if (snapshotId.isDefined && settings.isDefined && settings.get.includeMessage) {
          PersistenceSchema.conformanceSnapshotOverviewCertificateMessages
            .filter(_.snapshotId === snapshotId.get)
            .filterOpt(levelForMessage)((q, level) => q.messageType === level.id.toShort)
            .result
        } else {
          DBIO.successful(Seq.empty)
        }
      }
      messagesToUse <- {
        // Pick the current or snapshot messages depending on the case
        if (snapshotId.isEmpty) {
          DBIO.successful(messages)
        } else {
          DBIO.successful(snapshotMessages.map(_.toConformanceOverviewCertificateMessage()))
        }
      }
      result <- if (settings.isDefined) {
        // Check for the message to apply for the specific identifier or return the default for the requested level
        val filteredMessages = if (levelForMessage.isDefined) {
          levelForMessage.get match {
            case OverviewLevelType.DomainLevel =>
              identifierForMessage
                .flatMap(_ => messagesToUse.find(msg => msg.domain.isDefined && msg.domain.get == identifierForMessage.get))
                .orElse(messagesToUse.find(msg => msg.domain.isEmpty))
                .map(Seq(_)).getOrElse(Seq.empty)
            case OverviewLevelType.SpecificationGroupLevel =>
              identifierForMessage
                .flatMap(_ => messagesToUse.find(msg => msg.group.isDefined && msg.group.get == identifierForMessage.get))
                .orElse(messagesToUse.find(msg => msg.group.isEmpty))
                .map(Seq(_)).getOrElse(Seq.empty)
            case OverviewLevelType.SpecificationLevel =>
              identifierForMessage
                .flatMap(_ => messagesToUse.find(msg => msg.specification.isDefined && msg.specification.get == identifierForMessage.get))
                .orElse(messagesToUse.find(msg => msg.specification.isEmpty))
                .map(Seq(_)).getOrElse(Seq.empty)
            case _ =>
              messagesToUse
          }
        } else {
          messagesToUse
        }
        DBIO.successful(Some(ConformanceOverviewCertificateWithMessages(settings.get, filteredMessages)))
      } else {
        DBIO.successful(None)
      }
    } yield result
  }

  def deleteConformanceCertificateSettings(communityId: Long): DBIO[_] = {
    for {
      _ <- PersistenceSchema.conformanceCertificates.filter(_.community === communityId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceCertificate, List(communityId.toString))
    } yield ()
  }

  def conformanceStatementDocumentationReportEnabled(communityId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.conformanceStatementDocumentationReportSettings
        .filter(_.community === communityId)
        .map(_.enabled)
        .result
        .headOption
    ).map(_.getOrElse(false))
  }

  def getConformanceStatementDocumentationReportSettingsWrapper(communityId: Long, defaultIfMissing: Boolean): Future[Option[ConformanceStatementDocumentationReportSettings]] = {
    DB.run(PersistenceSchema.conformanceStatementDocumentationReportSettings.filter(_.community === communityId).result.headOption).map { settings =>
      if (settings.isEmpty && defaultIfMissing) {
        Some(ConformanceStatementDocumentationReportSettings(
          id = 0L, enabled = false, includeOverview = true, includeStatementDocumentation = true,
          includeTestCaseListing = true, includeTestSuiteDocumentation = true, includeTestCaseDocumentation = true,
          includeSignature = false, community = communityId
        ))
      } else {
        settings
      }
    }
  }

  def deleteConformanceStatementDocumentationReportSettings(communityId: Long): DBIO[_] = {
    PersistenceSchema.conformanceStatementDocumentationReportSettings.filter(_.community === communityId).delete
  }

  def getPropertyDocumentation(communityId: Long, propertyType: Option[String] = None): Future[(Option[String], Option[String])] = {
    DB.run(for {
      organisationDoc <- propertyType match {
        case Some("system") => DBIO.successful(None) // The system-level documentation was specifically requested.
        case _ => PersistenceSchema.organisationPropertyDocumentation.filter(_.community === communityId).map(_.documentation).result.headOption
      }
      systemDoc <- propertyType match {
        case Some("organisation") => DBIO.successful(None) // The organisation-level documentation was specifically requested.
        case _ => PersistenceSchema.systemPropertyDocumentation.filter(_.community === communityId).map(_.documentation).result.headOption
      }
    } yield (organisationDoc, systemDoc))
  }

  /**
   * The documentation of the organisation and system properties of a community, for presentation: translated to the
   * given language (if there is a translation, otherwise as recorded).
   */
  def getPropertyDocumentationForLanguage(communityId: Long, propertyType: Option[String], language: String): Future[(Option[String], Option[String])] = {
    getPropertyDocumentation(communityId, propertyType).flatMap { case (organisationDoc, systemDoc) =>
      if (organisationDoc.isEmpty && systemDoc.isEmpty) {
        Future.successful((organisationDoc, systemDoc))
      } else {
        val fields = List(DataTranslationManager.FieldOrganisationPropertyDocumentation, DataTranslationManager.FieldSystemPropertyDocumentation)
        dataTranslationManager.overlay(DataTranslationManager.EntityCommunity, List(communityId.toString), fields, language).map { translations =>
          (
            organisationDoc.flatMap(x => translations.get((communityId.toString, DataTranslationManager.FieldOrganisationPropertyDocumentation)).orElse(Some(x))),
            systemDoc.flatMap(x => translations.get((communityId.toString, DataTranslationManager.FieldSystemPropertyDocumentation)).orElse(Some(x)))
          )
        }
      }
    }
  }

  /**
   * The documentation of the organisation or system properties of a community for editing: as recorded (not
   * translated) together with its translations (field to language to text).
   */
  def getPropertyDocumentationForEdit(communityId: Long, organisation: Boolean): Future[(Option[String], FieldTranslations)] = {
    val field = if (organisation) DataTranslationManager.FieldOrganisationPropertyDocumentation else DataTranslationManager.FieldSystemPropertyDocumentation
    for {
      documentation <- getPropertyDocumentation(communityId, Some(if (organisation) "organisation" else "system")).map(x => if (organisation) x._1 else x._2)
      translations <- dataTranslationManager.getAll(DataTranslationManager.EntityCommunity, communityId.toString)
    } yield (documentation, translations.view.filterKeys(_ == field).toMap)
  }

  def updateOrganisationPropertyDocumentation(communityId: Long, documentation: Option[String], translations: FieldTranslations = Map.empty): Future[Unit] = {
    updatePropertyDocumentation(communityId, documentation, translations, DataTranslationManager.FieldOrganisationPropertyDocumentation, upsertOrDeleteOrganisationPropertyDocumentation(communityId, documentation))
  }

  def updateSystemPropertyDocumentation(communityId: Long, documentation: Option[String], translations: FieldTranslations = Map.empty): Future[Unit] = {
    updatePropertyDocumentation(communityId, documentation, translations, DataTranslationManager.FieldSystemPropertyDocumentation, upsertOrDeleteSystemPropertyDocumentation(communityId, documentation))
  }

  private def updatePropertyDocumentation(communityId: Long, documentation: Option[String], translations: FieldTranslations, field: String, upsertAction: DBIO[_]): Future[Unit] = {
    // Only the translations of this documentation are considered, and none remain if there is no documentation.
    val documentationTranslations = if (documentation.exists(_.nonEmpty)) translations.view.filterKeys(_ == field).toMap else Map(field -> Map.empty[String, String])
    val action = for {
      _ <- upsertAction
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, communityId.toString, documentationTranslations)
    } yield ()
    DB.run(action.transactionally).flatMap { _ =>
      dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(communityId.toString))
    }
  }

  def upsertOrDeleteOrganisationPropertyDocumentation(communityId: Long, documentation: Option[String]): DBIO[_] = {
    if (documentation.exists(_.nonEmpty)) {
      for {
        existingId <- PersistenceSchema.organisationPropertyDocumentation.filter(_.community === communityId).map(_.id).result.headOption
        _ <- existingId match {
          case Some(id) => PersistenceSchema.organisationPropertyDocumentation.filter(_.id === id).map(_.documentation).update(documentation.get)
          case None => PersistenceSchema.organisationPropertyDocumentation += models.OrganisationPropertyDocumentation(0L, communityId, documentation.get)
        }
      } yield ()
    } else {
      PersistenceSchema.organisationPropertyDocumentation.filter(_.community === communityId).delete
    }
  }

  def upsertOrDeleteSystemPropertyDocumentation(communityId: Long, documentation: Option[String]): DBIO[_] = {
    if (documentation.exists(_.nonEmpty)) {
      for {
        existingId <- PersistenceSchema.systemPropertyDocumentation.filter(_.community === communityId).map(_.id).result.headOption
        _ <- existingId match {
          case Some(id) => PersistenceSchema.systemPropertyDocumentation.filter(_.id === id).map(_.documentation).update(documentation.get)
          case None => PersistenceSchema.systemPropertyDocumentation += models.SystemPropertyDocumentation(0L, communityId, documentation.get)
        }
      } yield ()
    } else {
      PersistenceSchema.systemPropertyDocumentation.filter(_.community === communityId).delete
    }
  }

  def deletePropertyDocumentationByCommunity(communityId: Long): DBIO[_] = {
    for {
      _ <- PersistenceSchema.organisationPropertyDocumentation.filter(_.community === communityId).delete
      _ <- PersistenceSchema.systemPropertyDocumentation.filter(_.community === communityId).delete
    } yield ()
  }

  def deleteConformanceOverviewCertificateSettings(communityId: Long): DBIO[_] = {
    for {
      messageIds <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.community === communityId).map(_.id).result
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, messageIds.map(_.toString))
      _ <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.community === communityId).delete
      _ <- PersistenceSchema.conformanceOverviewCertificates.filter(_.community === communityId).delete
      _ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceOverviewCertificate, List(communityId.toString))
    } yield ()
  }

  def applyConfigurationViaAutomationApi(communityKey: String, request: ConfigurationRequest): Future[List[String]] = {
    val warnings = new ListBuffer[String]()
    val dbAction = for {
      communityIds <- PersistenceSchema.communities.filter(_.apiKey === communityKey).map(x => (x.id, x.domain)).result.headOption
      // Process domain properties
      _ <- {
        if (communityIds.isDefined) {
          if (request.domainProperties.nonEmpty) {
            domainParameterManager.updateDomainParametersViaApiInternal(communityIds.get._2, request.domainProperties, warnings)
          } else {
            DBIO.successful(())
          }
        } else {
          throw AutomationApiException(ErrorCodes.API_COMMUNITY_NOT_FOUND, "No community found for the provided API key")
        }
      }
      // Process organisation properties
      _ <- {
        val actions = new ListBuffer[DBIO[_]]
        if (communityIds.isDefined && request.organisationProperties.nonEmpty) {
          request.organisationProperties.foreach { updates =>
            actions += updateOrganisationParametersViaApi(updates, communityIds.get._1, warnings)
          }
        }
        toDBIO(actions)
      }
      // Process system properties
      _ <- {
        val actions = new ListBuffer[DBIO[_]]
        if (communityIds.isDefined && request.systemProperties.nonEmpty) {
          request.systemProperties.foreach { updates =>
            actions += updateSystemParametersViaApi(updates, communityIds.get._1, warnings)
          }
        }
        toDBIO(actions)
      }
      // Process statement properties
      _ <- {
        val actions = new ListBuffer[DBIO[_]]
        if (communityIds.isDefined && request.statementProperties.nonEmpty) {
          request.statementProperties.foreach { updates =>
            actions += updateStatementPropertiesViaApi(updates, communityIds.get._1, communityIds.get._2, warnings)
          }
        }
        toDBIO(actions)
      }
    } yield warnings.toList
    DB.run(dbAction.transactionally)
  }

  private def updateStatementPropertiesViaApi(updateData: StatementConfiguration, communityId: Long, domainId: Option[Long], warnings: ListBuffer[String]): DBIO[_] = {
    for {
      // Get relevant statement information
      statementIds <- PersistenceSchema.conformanceResults
        .join(PersistenceSchema.systems).on(_.sut === _.id)
        .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
        .join(PersistenceSchema.actors).on(_._1._1.actor === _.id)
        .filter(_._1._2.community === communityId)
        .filterOpt(domainId)((q, domainId) => q._2.domain === domainId)
        .filter(_._1._1._2.apiKey === updateData.system)
        .filter(_._2.apiKey === updateData.actor)
        .filter(_._2.archived === false) // The configuration of archived statements cannot be updated.
        .map(x => (x._1._1._1.sut, x._1._1._1.actor)) // (system ID, actor ID)
        .result
        .headOption
      // Get configuration properties
      existingProperties <- if (statementIds.isDefined) {
        PersistenceSchema.parameters
        .join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
        .filter(_._2.actor === statementIds.get._2)
        .map(x => (x._1.id, x._1.endpoint, x._1.testKey, x._1.kind))
        .result
        .map { properties =>
          val keyMap = new mutable.HashMap[String, (Long, Long, String)]() // property key to (property ID, endpoint ID, property type)
          properties.foreach { property =>
            keyMap += (property._3 -> (property._1, property._2, property._4))
          }
          keyMap.toMap
        }
      } else {
        warnings += "No conformance statement defined for system [%s] and actor [%s] (or the statement is archived and cannot be updated).".formatted(updateData.system, updateData.actor)
        DBIO.successful(new mutable.HashMap[String, (Long, Long, String)]())
      }
      // Load the properties for which the system has existing values
      existingValues <- if (statementIds.isDefined) {
        PersistenceSchema.configs
          .join(PersistenceSchema.parameters).on(_.parameter === _.id)
          .join(PersistenceSchema.endpoints).on(_._2.endpoint === _.id)
          .filter(_._1._1.system === statementIds.get._1)
          .filter(_._2.actor === statementIds.get._2)
          .map(x => (x._1._2.testKey, x._1._2.id, x._1._2.endpoint))
          .result
          .map { properties =>
            val keyMap = new mutable.HashMap[String, (Long, Long)]() // property key to (property ID, endpoint ID)
            properties.foreach { property =>
              keyMap += (property._1 -> (property._2, property._3))
            }
            keyMap.toMap
          }
      } else {
        DBIO.successful(new mutable.HashMap[String, (Long, Long)]())
      }
      // Process updates
      _ <- {
        val actions = new ListBuffer[DBIO[_]]()
        if (statementIds.isDefined) {
          updateData.properties.foreach { configData =>
            if (existingProperties.contains(configData.key)) {
              if (PropertyKind.isText(existingProperties(configData.key)._3)) {
                val valueToSet = configData.value.map { v =>
                  if (existingProperties(configData.key)._3 == PropertyKind.RICH_TEXT) HtmlUtil.sanitizeMinimalEditorContent(v) else v
                }
                if (existingValues.contains(configData.key)) {
                  if (valueToSet.isDefined) {
                    // Update
                    actions += PersistenceSchema.configs
                      .filter(_.system === statementIds.get._1)
                      .filter(_.parameter === existingValues(configData.key)._1)
                      .map(_.value)
                      .update(valueToSet.get)
                  } else {
                    // Delete
                    actions += PersistenceSchema.configs
                      .filter(_.system === statementIds.get._1)
                      .filter(_.parameter === existingValues(configData.key)._1)
                      .delete
                  }
                } else {
                  if (valueToSet.isDefined) {
                    // Insert
                    actions += (PersistenceSchema.configs += Configs(statementIds.get._1, existingProperties(configData.key)._1, existingProperties(configData.key)._2, valueToSet.get, None))
                  } else {
                    warnings += "Ignoring delete for conformance statement property [%s] of system [%s] for actor [%s]. No value for this property was defined.".formatted(configData.key, updateData.system, updateData.actor)
                  }
                }
              } else {
                warnings += "Ignoring update for conformance statement property [%s] of system [%s] for actor [%s]. Only simple or text properties can be updated via the automation API.".formatted(configData.key, updateData.system, updateData.actor)
              }
            } else {
              warnings += "Ignoring update for conformance statement property [%s] of system [%s] for actor [%s]. No property with that key is defined for the conformance statement.".formatted(configData.key, updateData.system, updateData.actor)
            }
          }
        }
        toDBIO(actions)
      }
    } yield ()
  }

  private def updateOrganisationParametersViaApi(updateData: PartyConfiguration, communityId: Long, warnings: ListBuffer[String]): DBIO[_] = {
    for {
      // Load organisation ID
      organisationId <- PersistenceSchema.organizations
        .filter(_.community === communityId)
        .filter(_.apiKey === updateData.partyKey)
        .map(_.id)
        .result
        .headOption
      // Load the properties for which the organisation has existing values
      existingValues <- if (organisationId.isDefined) {
        PersistenceSchema.organisationParameterValues
          .join(PersistenceSchema.organisationParameters).on(_.parameter === _.id)
          .filter(_._1.organisation === organisationId.get)
          .map(x => (x._2.id, x._2.testKey))
          .result
          .map { properties =>
            val keyMap = new mutable.HashMap[String, Long]() // property key to property ID
            properties.foreach { property =>
              keyMap += (property._2 -> property._1)
            }
            keyMap.toMap
        }
      } else {
        warnings += "No organisation was found for API Key [%s]".formatted(updateData.partyKey)
        DBIO.successful(new mutable.HashMap[String, Long]())
      }
      // Load the community's properties and record their type
      existingProperties <- if (organisationId.isDefined) {
        PersistenceSchema.organisationParameters
          .filter(_.community === communityId)
          .map(x => (x.id, x.testKey, x.kind))
          .result
          .map { properties =>
            val keyMap = new mutable.HashMap[String, (Long, String)]() // property key to (property ID, property type)
            properties.foreach { property =>
              keyMap += (property._2 -> (property._1, property._3))
            }
            keyMap.toMap
          }
      } else {
        DBIO.successful(new mutable.HashMap[String, (Long, String)]())
      }
      // Process the updates
      _ <- {
        val actions = new ListBuffer[DBIO[_]]
        if (organisationId.isDefined) {
          updateData.properties.foreach { configData =>
            if (existingProperties.contains(configData.key)) {
              if (PropertyKind.isText(existingProperties(configData.key)._2)) {
                val valueToSet = configData.value.map { v =>
                  if (existingProperties(configData.key)._2 == PropertyKind.RICH_TEXT) HtmlUtil.sanitizeMinimalEditorContent(v) else v
                }
                if (existingValues.contains(configData.key)) {
                  if (valueToSet.isDefined) {
                    // Update
                    actions += PersistenceSchema.organisationParameterValues
                      .filter(_.organisation === organisationId.get)
                      .filter(_.parameter === existingValues(configData.key))
                      .map(_.value)
                      .update(valueToSet.get)
                  } else {
                    // Delete
                    actions += PersistenceSchema.organisationParameterValues
                      .filter(_.organisation === organisationId.get)
                      .filter(_.parameter === existingValues(configData.key))
                      .delete
                  }
                } else {
                  if (valueToSet.isDefined) {
                    // Insert
                    actions += (PersistenceSchema.organisationParameterValues += OrganisationParameterValues(organisationId.get, existingProperties(configData.key)._1, valueToSet.get, None))
                  } else {
                    warnings += "Ignoring delete for organisation property [%s] and organisation [%s]. No value for this property was defined for the organisation.".formatted(configData.key, updateData.partyKey)
                  }
                }
              } else {
                warnings += "Ignoring update for organisation property [%s] and organisation [%s]. Only simple or text properties can be updated via the automation API.".formatted(configData.key, updateData.partyKey)
              }
            } else {
              warnings += "Ignoring update for organisation property [%s] and organisation [%s]. No organisation property with that key is configured for the community.".formatted(configData.key, updateData.partyKey)
            }
          }
        }
        toDBIO(actions)
      }
    } yield ()
  }

  private def updateSystemParametersViaApi(updateData: PartyConfiguration, communityId: Long, warnings: ListBuffer[String]): DBIO[_] = {
    for {
      // Load system ID
      systemId <- PersistenceSchema.systems
        .join(PersistenceSchema.organizations).on(_.owner === _.id)
        .filter(_._2.community === communityId)
        .filter(_._1.apiKey === updateData.partyKey)
        .map(_._1.id)
        .result
        .headOption
      // Load the properties for which the organisation has existing values
      existingValues <- if (systemId.isDefined) {
        PersistenceSchema.systemParameterValues
          .join(PersistenceSchema.systemParameters).on(_.parameter === _.id)
          .filter(_._1.system === systemId.get)
          .map(x => (x._2.id, x._2.testKey))
          .result
          .map { properties =>
            val keyMap = new mutable.HashMap[String, Long]() // property key to property ID
            properties.foreach { property =>
              keyMap += (property._2 -> property._1)
            }
            keyMap.toMap
          }
      } else {
        warnings += "No system was found for API Key [%s]".formatted(updateData.partyKey)
        DBIO.successful(new mutable.HashMap[String, Long]())
      }
      // Load the community's properties and record their type
      existingProperties <- if (systemId.isDefined) {
        PersistenceSchema.systemParameters
          .filter(_.community === communityId)
          .map(x => (x.id, x.testKey, x.kind))
          .result
          .map { properties =>
            val keyMap = new mutable.HashMap[String, (Long, String)]() // property key to (property ID, property type)
            properties.foreach { property =>
              keyMap += (property._2 -> (property._1, property._3))
            }
            keyMap.toMap
          }
      } else {
        DBIO.successful(new mutable.HashMap[String, (Long, String)]())
      }
      // Process the updates
      _ <- {
        val actions = new ListBuffer[DBIO[_]]
        if (systemId.isDefined) {
          updateData.properties.foreach { configData =>
            if (existingProperties.contains(configData.key)) {
              if (PropertyKind.isText(existingProperties(configData.key)._2)) {
                val valueToSet = configData.value.map { v =>
                  if (existingProperties(configData.key)._2 == PropertyKind.RICH_TEXT) HtmlUtil.sanitizeMinimalEditorContent(v) else v
                }
                if (existingValues.contains(configData.key)) {
                  if (valueToSet.isDefined) {
                    // Update
                    actions += PersistenceSchema.systemParameterValues
                      .filter(_.system === systemId.get)
                      .filter(_.parameter === existingValues(configData.key))
                      .map(_.value)
                      .update(valueToSet.get)
                  } else {
                    // Delete
                    actions += PersistenceSchema.systemParameterValues
                      .filter(_.system === systemId.get)
                      .filter(_.parameter === existingValues(configData.key))
                      .delete
                  }
                } else {
                  if (valueToSet.isDefined) {
                    // Insert
                    actions += (PersistenceSchema.systemParameterValues += SystemParameterValues(systemId.get, existingProperties(configData.key)._1, valueToSet.get, None))
                  } else {
                    warnings += "Ignoring delete for system property [%s] and system [%s]. No value for this property was defined for the system.".formatted(configData.key, updateData.partyKey)
                  }
                }
              } else {
                warnings += "Ignoring update for system property [%s] and system [%s]. Only simple or text properties can be updated via the automation API.".formatted(configData.key, updateData.partyKey)
              }
            } else {
              warnings += "Ignoring update for system property [%s] and system [%s]. No system property with that key is configured for the community.".formatted(configData.key, updateData.partyKey)
            }
          }
        }
        toDBIO(actions)
      }
    } yield ()
  }

  private def checkOrganisationParameterExistence(communityId: Long, propertyKey: String, expectedToExist: Boolean, propertyIdToIgnore: Option[Long]): DBIO[Option[OrganisationParameters]] = {
    for {
      property <- PersistenceSchema.organisationParameters
        .filter(_.community === communityId)
        .filter(_.testKey === propertyKey)
        .filterOpt(propertyIdToIgnore)((q, id) => q.id =!= id)
        .result
        .headOption
      _ <- {
        if (property.isDefined && !expectedToExist) {
          throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "A property with name [%s] already exists in the target community".formatted(propertyKey))
        } else if (property.isEmpty && expectedToExist) {
          throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "No property with name [%s] exists in the target community".formatted(propertyKey))
        } else {
          DBIO.successful(())
        }
      }
    } yield property
  }

  private def checkSystemParameterExistence(communityId: Long, propertyKey: String, expectedToExist: Boolean, propertyIdToIgnore: Option[Long]): DBIO[Option[SystemParameters]] = {
    for {
      property <- PersistenceSchema.systemParameters
        .filter(_.community === communityId)
        .filter(_.testKey === propertyKey)
        .filterOpt(propertyIdToIgnore)((q, id) => q.id =!= id)
        .result
        .headOption
      _ <- {
        if (property.isDefined && !expectedToExist) {
          throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "A property with name [%s] already exists in the target community".formatted(propertyKey))
        } else if (property.isEmpty && expectedToExist) {
          throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "No property with name [%s] exists in the target community".formatted(propertyKey))
        } else {
          DBIO.successful(())
        }
      }
    } yield property
  }

  def createOrganisationParameterDefinitionThroughAutomationApi(communityApiKey: String, input: CustomPropertyInfo): Future[Unit] = {
    val dbAction = for {
      // Load community ID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityApiKey)
      // Check for existing property with provided name.
      _ <- checkOrganisationParameterExistence(communityId, input.key, expectedToExist = false, None)
      // If this depends on another property check that it exists.
      dependency <- checkDependedOrganisationParameterExistence(communityId, input.dependsOn.flatten, None)
      // Create property.
      _ <- {
        val kind = automationApiHelper.propertyKind(input.kind)
        val dependsOnStatus = automationApiHelper.propertyDependsOnStatus(input, dependency.flatMap(_.allowedValues))
        createOrganisationParameterInternal(OrganisationParameters(0L,
          input.name.getOrElse(input.key),
          input.key,
          input.description.flatten,
          automationApiHelper.propertyUseText(input.required),
          kind,
          !input.editableByUsers.getOrElse(true),
          !input.inTests.getOrElse(false),
          PropertyKind.isSimpleLike(kind) && input.inExports.getOrElse(false),
          input.inSelfRegistration.getOrElse(false),
          input.hidden.getOrElse(false),
          if (PropertyKind.isSimpleLike(kind)) automationApiHelper.propertyAllowedValuesText(input.allowedValues.flatten) else None,
          input.displayOrder.getOrElse(0),
          dependsOnStatus._1.flatten,
          dependsOnStatus._2.flatten,
          if (PropertyKind.isSimpleLike(kind)) automationApiHelper.propertyDefaultValue(input.defaultValue.flatten, input.allowedValues.flatten, kind) else None,
          communityId
        ), input.translations)
      }
    } yield ()
    DB.run(dbAction.transactionally)
  }

  def createSystemParameterDefinitionThroughAutomationApi(communityApiKey: String, input: CustomPropertyInfo): Future[Unit] = {
    val dbAction = for {
      // Load community ID.
      communityId <- automationApiHelper.getCommunityByCommunityApiKey(communityApiKey)
      // Check for existing property with provided name.
      _ <- checkSystemParameterExistence(communityId, input.key, expectedToExist = false, None)
      // If this depends on another property check that it exists.
      dependency <- checkDependedSystemParameterExistence(communityId, input.dependsOn.flatten, None)
      // Create property.
      _ <- {
        val kind = automationApiHelper.propertyKind(input.kind)
        val dependsOnStatus = automationApiHelper.propertyDependsOnStatus(input, dependency.flatMap(_.allowedValues))
        createSystemParameterInternal(SystemParameters(0L,
          input.name.getOrElse(input.key),
          input.key,
          input.description.flatten,
          automationApiHelper.propertyUseText(input.required),
          kind,
          !input.editableByUsers.getOrElse(true),
          !input.inTests.getOrElse(false),
          PropertyKind.isSimpleLike(kind) && input.inExports.getOrElse(false),
          input.hidden.getOrElse(false),
          if (PropertyKind.isSimpleLike(kind)) automationApiHelper.propertyAllowedValuesText(input.allowedValues.flatten) else None,
          input.displayOrder.getOrElse(0),
          dependsOnStatus._1.flatten,
          dependsOnStatus._2.flatten,
          if (PropertyKind.isSimpleLike(kind)) automationApiHelper.propertyDefaultValue(input.defaultValue.flatten, input.allowedValues.flatten, kind) else None,
          communityId
        ), input.translations)
      }
    } yield ()
    DB.run(dbAction.transactionally)
  }

  def getCommunityIdOfDomain(domainId: Long): Future[Option[Long]] = {
    DB.run(
      PersistenceSchema.communities
        .filter(_.domain === domainId)
        .map(_.id)
        .result
    ).map { communityIds =>
      if (communityIds.size == 1) {
        Some(communityIds.head)
      } else {
        None
      }
    }
  }

  def getCommunityIdOfActor(actorId: Long): Future[Option[Long]] = {
    DB.run(
      PersistenceSchema.communities
        .join(PersistenceSchema.actors).on(_.domain === _.domain)
        .filter(_._2.id === actorId)
        .map(_._1.id)
        .result
    ).map { communityIds =>
      if (communityIds.size == 1) {
        Some(communityIds.head)
      } else {
        None
      }
    }
  }

  def getCommunityIdOfSnapshot(snapshotId: Long): Future[Option[Long]] = {
    DB.run(
      PersistenceSchema.conformanceSnapshots
      .filter(_.id === snapshotId)
      .map(_.community)
      .result
      .headOption
    )
  }

}