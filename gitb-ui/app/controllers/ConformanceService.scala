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

package controllers

import actors.BulkTaskActor
import managers.translations.Translations.FieldTranslations
import actors.events.obsolete.{DeleteAllObsoleteSessions, DeleteObsoleteSessionsForCommunity, DeleteObsoleteSessionsForOrganisation}
import actors.events.sessions.DeleteTestSessions
import com.gitb.tr.TestResultType
import config.Configurations
import controllers.ConformanceService.{KeystoreInfo, TestSuiteUploadInfo}
import controllers.dto.ParameterInfo
import controllers.util._
import exceptions.{ErrorCodes, NotFoundException, UnacceptableUriException, UserException}
import managers._
import models.Enums.TestSuiteReplacementChoice.{PROCEED, TestSuiteReplacementChoice}
import models.Enums.{Result => _, _}
import models._
import models.prerequisites.PrerequisiteUtil
import models.statement.ArchivedStatements
import org.apache.commons.codec.binary.Base64
import org.apache.commons.io.{FileUtils, FilenameUtils}
import org.apache.pekko.NotUsed
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.stream.scaladsl.Source
import org.slf4j.{Logger, LoggerFactory}
import play.api.libs.json.{JsBoolean, JsString, Json}
import play.api.mvc._
import utils._
import utils.signature.SigUtils

import java.io.File
import java.nio.file.{Files, StandardCopyOption}
import java.security.cert.{Certificate, CertificateExpiredException, CertificateNotYetValidException, X509Certificate}
import java.security.{KeyStore, NoSuchAlgorithmException}
import java.util.UUID
import javax.inject.Inject
import scala.collection.mutable
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

object ConformanceService {

  // Number of test sessions from which a deletion is processed asynchronously.
  private val ASYNC_SESSION_DELETE_THRESHOLD = 10

  case class KeystoreInfo(failure: Option[Result], keystorePassword: Option[String], keyPassword: Option[String], keystoreFile: Option[File])

  object TestSuiteUploadInfo {

    def withFailure(result: Result): TestSuiteUploadInfo = {
      TestSuiteUploadInfo(Some(result), None, None)
    }

    def withActions(actions: List[TestSuiteDeploymentAction]): TestSuiteUploadInfo = {
      TestSuiteUploadInfo(None, Some(actions), None)
    }

    def withResult(result: TestSuiteUploadResult): TestSuiteUploadInfo = {
      TestSuiteUploadInfo(None, None, Some(result))
    }

  }

  case class TestSuiteUploadInfo(failure: Option[Result], actions: Option[List[TestSuiteDeploymentAction]], uploadResult: Option[TestSuiteUploadResult])

}

class ConformanceService @Inject() (authorizedAction: AuthorizedAction,
                                    cc: ControllerComponents,
                                    reportManager: ReportManager,
                                    systemManager: SystemManager,
                                    endpointManager: EndPointManager,
                                    specificationManager: SpecificationManager,
                                    domainManager: DomainManager,
                                    communityManager: CommunityManager,
                                    conformanceManager: ConformanceManager,
                                    actorManager: ActorManager,
                                    testSuiteManager: TestSuiteManager,
                                    testResultManager: TestResultManager,
                                    testCaseManager: TestCaseManager,
                                    parameterManager: ParameterManager,
                                    authorizationManager: AuthorizationManager,
                                    communityLabelManager: CommunityLabelManager,
                                    actorSystem: ActorSystem,
                                    repositoryUtils: RepositoryUtils,
                                    remoteArchiveFetcher: RemoteArchiveFetcher,
                                    dataTranslationManager: DataTranslationManager,
                                    csvExportManager: CsvExportManager,
                                    userJobManager: UserJobManager,
                                    i18nManager: I18nManager)
                                   (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[ConformanceService])

  def getDomain(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      for {
        domains <- domainManager.getDomains(Some(List(domainId)))
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntityDomain, domainId.toString)
      } yield {
        val json = JsonUtil.jsDomain(domains.head, withApiKeys = true, withTags = true) + ("translations" -> JsonUtil.jsDataTranslations(translations))
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  def getDomainTags(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      domainManager.getDomainTags(domainId).map { result =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTags(result).toString())
      }
    }
  }

  /**
   * Gets the list of domains
   */
  def getDomains: Action[AnyContent] = authorizedAction.async { request =>
    val ids = ParameterExtractor.extractLongIdsQueryParameter(request)
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.TRANSLATE))
    authorizationManager.canViewDomains(request, ids, snapshotId).flatMap { _ =>
      domainManager.getDomains(ids, snapshotId, language).map { domains =>
        val withApiKeys = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.KEYS)
          .getOrElse(ids.exists(_.nonEmpty))
        val json = JsonUtil.jsDomains(domains, withApiKeys, withTags = false).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchDomains: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllDomains(request).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      domainManager.searchDomains(page, limit, filter).map { result =>
        val json = JsonUtil.jsSearchResult(result, list => JsonUtil.jsDomains(list, withApiKeys = false, withTags = true)).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getDomainOfSpecification(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewDomainBySpecificationId(request, specId).flatMap { _ =>
      domainManager.getDomainOfSpecification(specId).map { domain =>
        val json = JsonUtil.jsDomain(domain, withApiKeys = false, withTags = false).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getDomainOfActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewActor(request, actorId).flatMap { _ =>
      domainManager.getDomainOfActor(actorId).map { domain =>
        val json = JsonUtil.jsDomain(domain, withApiKeys = false, withTags = false).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the domain of the given community
   */
  def getCommunityDomain: Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canViewDomainByCommunityId(request, communityId).flatMap { _ =>
      domainManager.getCommunityDomain(communityId).map { domain =>
        if (domain.isDefined) {
          val json = JsonUtil.jsDomain(domain.get, withApiKeys = false, withTags = false).toString()
          ResponseConstructor.constructJsonResponse(json)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  /**
   * Gets the applicable domains for the given community (a specific domain or all domains).
   */
  def getCommunityDomains: Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canViewDomainByCommunityId(request, communityId).flatMap { _ =>
      domainManager.getCommunityDomain(communityId).flatMap { communityDomain =>
        val domainLookup = if (communityDomain.isDefined) {
          Future.successful {
            (List(communityDomain.get), Some(communityDomain.get.id))
          }
        } else {
          domainManager.getDomains(None).map { domains =>
            (domains, None)
          }
        }
        domainLookup.map { domainInfo =>
          val json = JsonUtil.jsCommunityDomains(domainInfo._1, domainInfo._2).toString()
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def searchCommunityDomains: Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canViewDomainByCommunityId(request, communityId).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      domainManager.searchCommunityDomains(page, limit, filter, communityId).map { result =>
        val json = JsonUtil.jsSearchResult(result, list => JsonUtil.jsDomains(list, withApiKeys = false, withTags = true)).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the list of specifications
   */
  def getSpecs: Action[AnyContent] = authorizedAction.async { request =>
    val ids = ParameterExtractor.extractLongIdsBodyParameter(request)
    val domainIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.DOMAIN_IDS)
    val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS)
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
    val auth = if (domainIds.isDefined && domainIds.get.nonEmpty) {
      authorizationManager.canViewDomains(request, domainIds, snapshotId)
    } else {
      authorizationManager.canViewSpecifications(request, ids, snapshotId)
    }
    auth.flatMap { _ =>
      // This is used to populate filters, which never include archived specifications.
      specificationManager.getSpecifications(ids, domainIds, groupIds, withGroups = false, snapshotId, language, excludeArchived = true).map { result =>
        val json = JsonUtil.jsSpecifications(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  private def nameForBadge(badgeFile: File, baseName: String): String = {
    val extension = FilenameUtils.getExtension(badgeFile.getName)
    if (extension.isEmpty) {
      baseName
    } else {
      baseName + "." + extension.toLowerCase
    }
  }

  def getSpecification(specificationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specificationId).flatMap { _ =>
      for {
        result <- specificationManager.getSpecificationById(specificationId)
        documentation <- specificationManager.getSpecificationDocumentation(specificationId)
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntitySpecification, specificationId.toString)
      } yield {
        val successBadge = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = false)
        val otherBadge = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = false)
        val failureBadge = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = false)
        val badgeStatus = BadgeStatus(
          successBadge.map(nameForBadge(_, "success")),
          failureBadge.map(nameForBadge(_, "failure")),
          otherBadge.map(nameForBadge(_, "other"))
        )
        val successBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = true)
        val otherBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = true)
        val failureBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, None, None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = true)
        val badgeStatusForReport = BadgeStatus(
          successBadgeForReport.map(nameForBadge(_, "success.report")),
          failureBadgeForReport.map(nameForBadge(_, "failure.report")),
          otherBadgeForReport.map(nameForBadge(_, "other.report"))
        )
        val json = JsonUtil.jsSpecification(result, withApiKeys = true, Some((badgeStatus, badgeStatusForReport)), documentation) + ("translations" -> JsonUtil.jsDataTranslations(translations))
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  /**
   * Gets the list of specifications
   */
  def getActors: Action[AnyContent] = authorizedAction.async { request =>
    val ids = ParameterExtractor.extractLongIdsBodyParameter(request)
    authorizationManager.canViewActors(request, ids).flatMap { _ =>
      val specificationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS)
      actorManager.getActorsWithSpecificationId(ids, specificationIds).map { result =>
        val json = JsonUtil.jsActorsNonCase(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageActor(request, actorId).flatMap { _ =>
      val specificationId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SPEC).toLong
      for {
        results <- actorManager.getActorsWithSpecificationId(Some(List(actorId)), Some(List(specificationId)))
        documentation <- actorManager.getActorDocumentation(actorId)
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntityActor, actorId.toString)
        specificationArchived <- conformanceManager.isSpecificationArchived(specificationId, None)
      } yield {
        val result = results.headOption
        if (result.isDefined) {
          val successBadge = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = false)
          val otherBadge = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = false)
          val failureBadge = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = false)
          val badgeStatus = BadgeStatus(
            successBadge.map(nameForBadge(_, "success")),
            failureBadge.map(nameForBadge(_, "failure")),
            otherBadge.map(nameForBadge(_, "other"))
          )
          val successBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = true)
          val otherBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = true)
          val failureBadgeForReport = repositoryUtils.getConformanceBadge(specificationId, Some(result.get.id), None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = true)
          val badgeStatusForReport = BadgeStatus(
            successBadgeForReport.map(nameForBadge(_, "success.report")),
            failureBadgeForReport.map(nameForBadge(_, "failure.report")),
            otherBadgeForReport.map(nameForBadge(_, "other.report"))
          )
          // The translations of the properties' documentation are managed separately.
          val actorTranslations = translations.view.filterKeys(_ != DataTranslationManager.FieldPropertyDocumentation).toMap
          val json = (JsonUtil.jsActor(result.get, Some((badgeStatus, badgeStatusForReport)), documentation) + ("translations" -> JsonUtil.jsDataTranslations(actorTranslations)) + ("specificationArchived" -> JsBoolean(specificationArchived))).toString()
          ResponseConstructor.constructJsonResponse(json)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def searchActors(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewActors(request, None, snapshotId).flatMap { _ =>
      val domainIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.DOMAIN_IDS)
      val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS)
      val specificationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS)
      val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
      actorManager.searchActors(domainIds, specificationIds, groupIds, snapshotId, language).map { result =>
        val json = JsonUtil.jsActorsNonCase(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchActorsInDomain(): Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.DOMAIN_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewActorsByDomainId(request, domainId, snapshotId).flatMap { _ =>
      val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS)
      val specificationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS)
      val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
      actorManager.searchActors(Some(List(domainId)), specificationIds, groupIds, snapshotId, language).map { result =>
        val json = JsonUtil.jsActorsNonCase(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getAvailableConformanceStatementIds(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystem(request, systemId).flatMap { _ =>
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val searchCriteria = ParameterExtractor.extractAvailableConformanceStatementSearchCriteria(request)
      conformanceManager.getAvailableConformanceStatementIds(domainId, systemId, searchCriteria, Some(i18nManager.resolveLanguage(request))).map { result =>
        val json = JsonUtil.jsNumberArray(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getAvailableConformanceStatements(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystem(request, systemId).flatMap { _ =>
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      val searchCriteria = ParameterExtractor.extractAvailableConformanceStatementSearchCriteria(request)
      conformanceManager.getAvailableConformanceStatements(domainId, systemId, searchCriteria, page, limit, Some(i18nManager.resolveLanguage(request))).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsConformanceStatementItems).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the specifications that are defined/tested in the platform
   */
  def getUnlinkedDomainSpecs(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSpecificationsByDomainId(request, domainId).flatMap { _ =>
      val testSuiteId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.TEST_SUITE_ID).toLong
      specificationManager.getUnlinkedDomainSpecs(domainId, testSuiteId).map { specs =>
        val json = JsonUtil.jsSpecifications(specs).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getDomainSpecsWithPaging(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSpecificationsByDomainId(request, domainId).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      val includeHidden = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.HIDDEN).getOrElse(true)
      val includeArchived = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.ARCHIVED).getOrElse(true)
      specificationManager.getSpecificationsWithPaging(domainId, filter, page, limit, includeHidden, includeArchived).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsDomainSpecifications).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets actors defined  for the spec
   */
  def getSpecActors(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).flatMap { _ =>
      actorManager.getActorsWithSpecificationId(None, Some(List(specId))).map { actors =>
        val json = JsonUtil.jsActorsNonCase(actors).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchSpecActors(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).flatMap { _ =>
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      val includeHidden = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.HIDDEN).getOrElse(true)
      val includeArchived = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.ARCHIVED).getOrElse(true)
      actorManager.searchActorsWithSpecificationId(specId, page, limit, includeHidden, includeArchived).map { result =>
        val json: String = JsonUtil.jsSearchResult(result, JsonUtil.jsActorsNonCase).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getSpecTestSuites(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      testSuiteManager.getTestSuitesWithSpecificationId(filter, page, limit, specId).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsTestSuitesList).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getSpecSharedTestSuites(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).flatMap { _ =>
      testSuiteManager.getSharedTestSuitesWithSpecificationId(specId).map { result =>
        val json = JsonUtil.jsTestSuitesList(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchSharedTestSuites(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      testSuiteManager.searchSharedTestSuitesWithDomainId(filter, page, limit, domainId).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsTestSuitesList).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getSharedTestSuites(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      testSuiteManager.getSharedTestSuitesWithDomainId(domainId).map { testSuites =>
        val json = JsonUtil.jsTestSuitesList(testSuites).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def createDomain(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateDomainAsync(request).flatMap { _ =>
      val domain = ParameterExtractor.extractDomain(request)
      extractDomainTranslations(request) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          domainManager.createDomain(domain, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  /**
   * The (validated) translations provided for a domain. Fields not provided are not touched.
   */
  private def extractDomainTranslations(request: RequestWithAttributes[AnyContent]): Either[String, FieldTranslations] = {
    ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS) match {
      case Some(json) => DataTranslationRegistry.prepare(DataTranslationManager.EntityDomain, JsonUtil.parseJsDataTranslations(json))
      case None => Right(Map.empty)
    }
  }

  def updateDomain(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateDomain(request, domainId).flatMap { _ =>
      domainManager.checkDomainExists(domainId).flatMap { domainExists =>
        if (domainExists) {
          val shortName = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SHORT_NAME)
          val fullName = ParameterExtractor.requiredBodyParameter(request, ParameterNames.FULL_NAME)
          val description = ParameterExtractor.optionalBodyParameter(request, ParameterNames.DESC)
          val reportMetadata = ParameterExtractor.optionalBodyParameter(request, ParameterNames.METADATA)
          val tags = ParameterExtractor.optionalBodyParameter(request, ParameterNames.TAGS)
          extractDomainTranslations(request) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              domainManager.updateDomain(domainId, shortName, fullName, description, reportMetadata, tags, translations).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
          }
        } else {
          communityLabelManager.getLabel(request, LabelType.Domain).map { domainLabel =>
            throw NotFoundException(ErrorCodes.SYSTEM_NOT_FOUND, I18nMessage.of("error.domain.notFound", "domain" -> domainLabel, "id" -> domainId))
          }
        }
      }
    }
  }

  /**
   * The response for an expected failure reported by a manager.
   */
  private val userExceptionResponse: PartialFunction[Throwable, Result] = {
    case e: UserException =>
      e.i18nMessage.map(ResponseConstructor.constructBadRequestResponse(e.errorCode, _)).getOrElse(ResponseConstructor.constructBadRequestResponse(e.errorCode, e.message))
  }

  def createActor(): Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val specificationId = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SPECIFICATION_ID).toLong
    authorizationManager.canCreateActor(request, specificationId).flatMap { _ =>
      val actor = ParameterExtractor.extractActor(paramMap)
      actorManager.checkActorExistsInSpecification(actor.actorId, specificationId, None).flatMap { actorExists =>
        if (actorExists) {
          communityLabelManager.getLabelsByUserId(ParameterExtractor.extractUserId(request)).map { labels =>
            ResponseConstructor.constructBadRequestResponse(500, I18nMessage.of("error.actor.idAlreadyExistsForSpecification",
              "actor" -> communityLabelManager.getLabel(labels, LabelType.Actor),
              "specificationLower" -> communityLabelManager.getLabel(labels, LabelType.Specification, single = true, lowercase = true)
            ))
          }
        } else {
          val badgeInfo = ParameterExtractor.extractBadges(request, paramMap, forReport = false)
          if (badgeInfo._2.nonEmpty) {
            Future.successful(badgeInfo._2.get)
          } else {
            val badgeInfoForReport = ParameterExtractor.extractBadges(request, paramMap, forReport = true)
            if (badgeInfoForReport._2.nonEmpty) {
              Future.successful(badgeInfoForReport._2.get)
            } else {
              val domainId = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.DOMAIN_ID).toLong
              val actorDocumentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeEditorContent)
              ParameterExtractor.extractTranslations(DataTranslationManager.EntityActor, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
                case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
                case Right(translations) =>
                  actorManager.createActorWrapper(actor.toCaseObject(CryptoUtil.generateApiKey(), domainId), specificationId, actorDocumentation, BadgeInfo(badgeInfo._1.get, badgeInfoForReport._1.get), translations).map { _ =>
                    ResponseConstructor.constructEmptyResponse
                  }.recover(userExceptionResponse)
              }
            }
          }
        }
      }
    }
  }

  def createEndpoint(): Action[AnyContent] = authorizedAction.async { request =>
    val endpoint = ParameterExtractor.extractEndpoint(request)
    authorizationManager.canCreateEndpoint(request, endpoint.actor).flatMap { _ =>
      endpointManager.checkEndPointExistsForActor(endpoint.name, endpoint.actor, None).flatMap { endpointExists =>
        if (endpointExists) {
          communityLabelManager.getLabelsByUserId(ParameterExtractor.extractUserId(request)).map { labels =>
            ResponseConstructor.constructBadRequestResponse(500, I18nMessage.of("error.endpoint.nameAlreadyExists",
              "endpoint" -> communityLabelManager.getLabel(labels, LabelType.Endpoint),
              "actorLower" -> communityLabelManager.getLabel(labels, LabelType.Actor, single = true, lowercase = true)
            ))
          }
        } else{
          endpointManager.createEndpointWrapper(endpoint).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }.recover(userExceptionResponse)
        }
      }
    }
  }

  def createParameter(): Action[AnyContent] = authorizedAction.async { request =>
    val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
    authorizationManager.canManageActor(request, actorId).flatMap { _ =>
      val parameter = ParameterExtractor.extractParameter(request)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityEndpointParameter, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          if (parameter.endpoint == 0L) {
            // New endpoint.
            parameterManager.createParameterAndEndpoint(parameter, actorId, translations).map { createdIds =>
              ResponseConstructor.constructJsonResponse(JsonUtil.jsEndpointId(createdIds._1).toString)
            }.recover(userExceptionResponse)
          } else {
            // Existing endpoint.
            parameterManager.checkParameterExistsForEndpoint(parameter.name, parameter.endpoint, None).flatMap { exists =>
              if (exists) {
                communityLabelManager.getLabel(request, LabelType.Endpoint, single = true, lowercase = true).map { endpointLabel =>
                  ResponseConstructor.constructBadRequestResponse(500, I18nMessage.of("error.endpoint.parameterNameAlreadyExists", "endpointLower" -> endpointLabel))
                }
              } else {
                parameterManager.createParameterWrapper(parameter, translations).map { _ =>
                  ResponseConstructor.constructJsonResponse(JsonUtil.jsEndpointId(parameter.endpoint).toString)
                }.recover(userExceptionResponse)
              }
            }
          }
      }
    }
  }

  def createSpecification(): Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val specification = ParameterExtractor.extractSpecification(paramMap)
    authorizationManager.canCreateSpecification(request, specification.domain).flatMap { _ =>
      val badgeInfo = ParameterExtractor.extractBadges(request, paramMap, forReport = false)
      if (badgeInfo._2.nonEmpty) {
        Future.successful(badgeInfo._2.get)
      } else {
        val badgeInfoForReport = ParameterExtractor.extractBadges(request, paramMap, forReport = true)
        if (badgeInfoForReport._2.nonEmpty) {
          Future.successful(badgeInfoForReport._2.get)
        } else {
          val specDocumentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeEditorContent)
          ParameterExtractor.extractTranslations(DataTranslationManager.EntitySpecification, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              specificationManager.createSpecifications(specification, specDocumentation, BadgeInfo(badgeInfo._1.get, badgeInfoForReport._1.get), translations).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
          }
        }
      }
    }
  }

  def getEndpointsForActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewEndpoints(request, actorId).flatMap { _ =>
      endpointManager.getEndpointsForActor(actorId).flatMap { endpoints =>
        endpointsResponse(request, endpoints)
      }
    }
  }

  /**
   * The endpoints with their parameters. When requested for editing the translations of the parameters are included.
   */
  private def endpointsResponse(request: play.api.mvc.Request[AnyContent], endpoints: List[Endpoint]): Future[play.api.mvc.Result] = {
    if (ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.EDIT).getOrElse(false)) {
      val parameterIds = endpoints.flatMap(_.parameters.getOrElse(List.empty)).map(_.id.toString)
      dataTranslationManager.getAllOf(DataTranslationManager.EntityEndpointParameter, parameterIds).map { translations =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsEndpoints(endpoints, Some(translations)).toString())
      }
    } else {
      Future.successful(ResponseConstructor.constructJsonResponse(JsonUtil.jsEndpoints(endpoints).toString()))
    }
  }

  def getEndpoints: Action[AnyContent] = authorizedAction.async { request =>
    val ids = ParameterExtractor.extractLongIdsQueryParameter(request)
    authorizationManager.canViewEndpointsById(request, ids).flatMap { _ =>
      endpointManager.getEndpoints(ids).flatMap { endpoints =>
        endpointsResponse(request, endpoints)
      }
    }
  }

  def deleteDomain(domain_id: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteDomain(request, domain_id).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        domainManager.deleteDomain(domain_id).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  private def specsMatch(allowedIds: Set[Long], actions: List[TestSuiteDeploymentAction]): Boolean = {
    actions.foreach { action =>
      if (!allowedIds.contains(action.specification.get)) {
        return false
      }
    }
    true
  }

  def resolvePendingTestSuites(): Action[AnyContent] = authorizedAction.async { request =>
    for {
      // Extract parameters and inputs.
      domainId <- Future.successful(ParameterExtractor.requiredBodyParameter(request, ParameterNames.DOMAIN_ID).toLong)
      specificationIds <- Future.successful(ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS))
      pendingFolderId <- Future.successful(ParameterExtractor.requiredBodyParameter(request, ParameterNames.PENDING_ID))
      sharedTestSuite <- Future.successful(specificationIds.isEmpty || specificationIds.get.isEmpty)
      // Authorisation check.
      _ <- {
        if (specificationIds.isDefined) {
          authorizationManager.canManageSpecifications(request, specificationIds.get)
        } else {
          authorizationManager.canManageDomain(request, domainId)
        }
      }
      archivedTarget <- specificationManager.containsArchivedSpecification(specificationIds.getOrElse(List.empty))
      // Initial checks and actions.
      uploadInfo <- {
        val overallActionStr = ParameterExtractor.requiredBodyParameter(request, ParameterNames.PENDING_ACTION)
        var overallAction: TestSuiteReplacementChoice = TestSuiteReplacementChoice.CANCEL
        if ("proceed".equals(overallActionStr)) {
          overallAction = TestSuiteReplacementChoice.PROCEED
        }
        if (overallAction == TestSuiteReplacementChoice.CANCEL) {
          testSuiteManager.cancelPendingTestSuiteActions(pendingFolderId, domainId, sharedTestSuite).map { result =>
            TestSuiteUploadInfo.withResult(result)
          }
        } else if (archivedTarget) {
          Future.successful {
            TestSuiteUploadInfo.withFailure(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testSuite.archivedSpecification")))
          }
        } else {
          val actionsStr = ParameterExtractor.optionalBodyParameter(request, ParameterNames.ACTIONS)
          if (actionsStr.isDefined) {
            val actions = JsonUtil.parseJsPendingTestSuiteActions(actionsStr.get)
            if (!sharedTestSuite && !specsMatch(specificationIds.get.toSet, actions.filter(_.specification.isDefined))) {
              Future.successful {
                TestSuiteUploadInfo.withFailure(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_PARAM, I18nMessage("error.testSuite.actionsDoNotMatchSpecifications")))
              }
            } else {
              Future.successful {
                TestSuiteUploadInfo.withActions(actions)
              }
            }
          } else {
            if (sharedTestSuite) {
              // We would have this case if we had a new shared test suite with only validation warnings.
              Future.successful {
                TestSuiteUploadInfo.withActions(List(new TestSuiteDeploymentAction(None, PROCEED, updateTestSuite = true, updateActors = None, sharedTestSuite = true, testCaseUpdates = None)))
              }
            } else if (specificationIds.isDefined && specificationIds.get.nonEmpty) {
              // We can have this case if we had no needed confirmation for deployment to specifications.
              val actions = specificationIds.get.map { specId =>
                new TestSuiteDeploymentAction(Some(specId), TestSuiteReplacementChoice.PROCEED, updateTestSuite = false, updateActors = Some(false), sharedTestSuite = false, testCaseUpdates = None)
              }
              Future.successful {
                TestSuiteUploadInfo.withActions(actions)
              }
            } else {
              Future.successful {
                TestSuiteUploadInfo.withFailure(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_PARAM, I18nMessage("error.testSuite.sharedOrSpecificationsExpected")))
              }
            }
          }
        }
      }
      // Preparation of the result based on the parsed actions.
      uploadInfo <- {
        if (uploadInfo.failure.isEmpty && uploadInfo.uploadResult.isEmpty) {
          if (uploadInfo.actions.isDefined) {
            testSuiteManager.completePendingTestSuiteActions(pendingFolderId, domainId, sharedTestSuite, uploadInfo.actions.get).map { result =>
              TestSuiteUploadInfo.withResult(result)
            }
          } else {
            throw new IllegalStateException("Expected to have actions to process")
          }
        } else {
          // Nothing to do. Propagate the earlier results.
          Future.successful {
            uploadInfo
          }
        }
      }
      // Preparation of the final response.
      result <- {
        Future.successful {
          if (uploadInfo.failure.isEmpty) {
            if (uploadInfo.uploadResult.isDefined) {
              val json = JsonUtil.jsTestSuiteUploadResult(uploadInfo.uploadResult.get).toString()
              ResponseConstructor.constructJsonResponse(json)
            } else {
              throw new IllegalStateException("Expected to have a result to process")
            }
          } else {
            uploadInfo.failure.get
          }
        }
      }
    } yield result
  }

  def deployTestSuiteToSpecifications(): Action[AnyContent] = authorizedAction.async { request =>
    val action = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      domainId <- Future.successful(ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.DOMAIN_ID).toLong)
      specIds <- Future.successful(ParameterExtractor.optionalLongCommaListBodyParameter(paramMap, ParameterNames.SPEC_IDS))
      sharedTestSuite <- Future.successful(ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.SHARED).getOrElse(false))
      _ <- {
        if (specIds.isDefined) {
          authorizationManager.canManageSpecifications(request, specIds.get)
        } else {
          authorizationManager.canManageDomain(request, domainId)
        }
      }
      archivedTarget <- specificationManager.containsArchivedSpecification(specIds.getOrElse(List.empty))
      archiveOrError <- {
        val testSuiteUri = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TEST_SUITE_URI)
        ParameterExtractor.extractFiles(request).get(ParameterNames.FILE) match {
          case _ if archivedTarget =>
            Future.successful(Left(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testSuite.archivedSpecification"))))
          case Some(testSuite) =>
            val file = repositoryUtils.newTestSuiteUploadFile()
            Files.move(testSuite.file.toPath, file.toPath, StandardCopyOption.REPLACE_EXISTING)
            logger.debug("Test suite file uploaded - filename: [{}] content type: [{}]", file.getName, testSuite.contentType)
            Future.successful(Right(file): Either[Result, File])
          case None =>
            testSuiteUri match {
              case Some(uri) =>
                remoteArchiveFetcher.fetchToTempFile(uri)
                  .map(Right(_): Either[Result, File])
                  .recover {
                    case e: UnacceptableUriException =>
                      Left(
                        e.i18nMessage.map(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_REQUEST, _, Some(ParameterNames.TEST_SUITE_URI)))
                          .getOrElse(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_REQUEST, e.getMessage, Some(ParameterNames.TEST_SUITE_URI)))
                      )
                  }
              case None =>
                Future.successful(Left(ResponseConstructor.constructBadRequestResponse(ErrorCodes.MISSING_PARAMS, I18nMessage.of("error.parameter.missing", "parameter" -> ParameterNames.FILE))))
            }
        }
      }
      response <- archiveOrError match {
        case Left(errorResponse) => Future.successful(errorResponse)
        case Right(file) =>
          var virusCheckResponse: Result = null
          if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
            val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
            val scanResult = virusScanner.scan(file)
            if (!ClamAVClient.isCleanReply(scanResult)) {
              virusCheckResponse = ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.testSuite"))
            }
          }
          if (virusCheckResponse == null) {
            testSuiteManager.deployTestSuiteFromZipFile(domainId, specIds, sharedTestSuite, file, i18nManager.resolveLanguage(request)).map { result =>
              ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteUploadResult(result).toString())
            }
          } else {
            FileUtils.deleteQuietly(file.getParentFile)
            Future.successful(virusCheckResponse)
          }
      }
    } yield response
    action.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def getConformanceStatus(actorId: Long, sutId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewConformanceStatus(request, actorId, sutId, snapshotId).flatMap { _ =>
      conformanceManager.getConformanceStatus(actorId, sutId, None, includeDisabled = true, snapshotId, Some(i18nManager.resolveLanguage(request))).map { results =>
        if (results.isEmpty) {
          ResponseConstructor.constructEmptyResponse
        } else {
          val json: String = JsonUtil.jsConformanceStatus(results.get).toString
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def getConformanceStatusForTestSuiteExecution(actorId: Long, sutId: Long, testSuite: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceStatus(request, actorId, sutId).flatMap { _ =>
      conformanceManager.getConformanceStatus(actorId, sutId, Some(testSuite), includeDisabled = false, language = Some(i18nManager.resolveLanguage(request))).map { results =>
        if (results.isEmpty) {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.conformanceStatus.noDetails"))
        } else {
          val json: String = JsonUtil.jsConformanceStatus(results.get).toString
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def getTestSuiteTestCaseForExecution(testCaseId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestSuiteByTestCaseId(request, testCaseId).flatMap { _ =>
      (for {
        testCase <- testCaseManager.getTestCase(testCaseId.toString)
        texts <- dataTranslationManager.testCaseTexts(Map(testCaseId -> None), None, Some(i18nManager.resolveLanguage(request)))
      } yield (testCase, texts.get(testCaseId))).map { case (testCase, texts) =>
        if (testCase.isEmpty) {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testCase.notFound"))
        } else if (testCase.get.isDisabled) {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testCase.disabled"))
        } else {
          var jsonObject = JsonUtil.jsTestCase(testCase.get)
          texts.foreach { translated =>
            translated.name.foreach(name => jsonObject = jsonObject + ("sname" -> JsString(name)) + ("fname" -> JsString(name)))
            translated.description.foreach(description => jsonObject = jsonObject + ("description" -> JsString(description)))
          }
          val json: String = jsonObject.toString
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  private def getPageOrDefault(_page: Option[String] = None):Int = _page match {
    case Some(p) => p.toInt
    case None => Constants.defaultPage.toInt
  }

  private def getLimitOrDefault(_limit: Option[String] = None):Int  = _limit match {
    case Some(l) => l.toInt
    case None => Constants.defaultLimit.toInt
  }


  def getConformanceOverviewForOrganisation(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val csv = CsvUtil.wantsCsv(request)
    for {
      _ <- authorizationManager.canViewConformanceOverviewForOrganisation(request, organisationId, snapshotId)
      isAdmin <- authorizationManager.isRequestFromTestBedOrCommunityAdmin(request)
      organisationIds <- Future.successful(Some(List(organisationId)))
      systemIds <- Future.successful(ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS))
      result <- {
        val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
        val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
        val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
        val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
        val (archived, status) = ArchivedStatements.fromStatusFilter(ParameterExtractor.optionalListBodyParameter(request, ParameterNames.STATUS), isAdmin)
        val updateTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.UPDATE_TIME_BEGIN)
        val updateTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.UPDATE_TIME_END)
        val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
        val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
        if (csv) {
          conformanceManager.streamConformanceStatementsFull(domainIds, specIds, specGroupIds, actorIds,
            None, organisationIds, systemIds, None, None,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, i18nManager.resolveLanguage(request), archived
          ).flatMap { statements =>
            conformanceCsvResponse(request, statements, None, Some(organisationId), Future.successful(None))
          }
        } else if (ParameterExtractor.requiredBodyParameter(request, ParameterNames.FULL).toBoolean) {
          conformanceManager.getConformanceStatementsFull(domainIds, specIds, specGroupIds, actorIds,
            None, organisationIds, systemIds, None, None,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, archived
          ).flatMap(conformancePageResponse(request, _, snapshotId))
        } else {
          conformanceManager.getConformanceStatements(domainIds, specIds, specGroupIds, actorIds,
            None, organisationIds, systemIds, None, None,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, archived
          ).flatMap(conformancePageResponse(request, _, snapshotId))
        }
      }
    } yield result
  }

  /**
   * The requested page of a search of conformance statements as JSON (the statements are determined in memory).
   */
  private def conformancePageResponse(request: RequestWithAttributes[AnyContent], results: List[ConformanceStatementFull], snapshotId: Option[Long]): Future[Result] = {
    val paging = PagingInfo(
      getPageOrDefault(ParameterExtractor.optionalBodyParameter(request, ParameterNames.PAGE)),
      getLimitOrDefault(ParameterExtractor.optionalBodyParameter(request, ParameterNames.LIMIT))
    )
    val pageResults = results.slice(paging.offset.toInt, (paging.offset + paging.limit).toInt)
    conformanceManager.translateStatements(pageResults, snapshotId, i18nManager.resolveLanguage(request)).map { translatedResults =>
      ResponseConstructor.constructJsonResponse(JsonUtil.jsConformanceResultFullList(SearchResult(translatedResults, results.size)).toString())
    }
  }

  /**
   * The CSV export of a search of conformance statements.
   *
   * @param statements The (translated) statement results, streamed.
   * @param communityId The community the search is limited to (if a single one).
   * @param organisationId The organisation the search is limited to (if any).
   * @param parameterInfo The organisation and system properties to include.
   */
  private def conformanceCsvResponse(request: RequestWithAttributes[AnyContent], statements: Source[ConformanceStatementFull, NotUsed],
                                     communityId: Option[Long], organisationId: Option[Long], parameterInfo: => Future[Option[ParameterInfo]]): Future[Result] = {
    // The export is produced as a background job (see UserJobManager).
    val userId = ParameterExtractor.extractUserId(request)
    val language = i18nManager.resolveLanguage(request)
    userJobManager.submit(userId, UserJobType.CsvExport) { _ =>
      for {
        info <- parameterInfo
        file <- csvExportManager.conformanceStatements(statements, info, communityId, organisationId, userId, language)
      } yield UserJobManager.FileResult(file.file, file.fileName, Some(CsvUtil.CSV_CONTENT_TYPE))
    }.map(ResponseConstructor.constructJobResponse)
  }

  def getConformanceBadgeStatus(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val specificationId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SPECIFICATION_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canManageSpecification(request, specificationId).map { _ =>
      // Check to see if we have badges. We use the SUCCESS badge as this will always be present if badges are defined.
      val hasBadge = repositoryUtils.getConformanceBadge(specificationId, Some(actorId), snapshotId, TestResultType.SUCCESS.toString, exactMatch = false, forReport = false).isDefined
      ResponseConstructor.constructJsonResponse(hasBadge.toString)
    }
  }

  def getConformanceOverview(): Action[AnyContent] = authorizedAction.async { request =>
    val communityIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.COMMUNITY_IDS)
    val csv = CsvUtil.wantsCsv(request)
    for {
      _ <- authorizationManager.canViewConformanceOverview(request, communityIds)
      isAdmin <- authorizationManager.isRequestFromTestBedOrCommunityAdmin(request)
      organisationIds <- Future.successful(ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ORG_IDS))
      systemIds <- Future.successful(ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS))
      snapshotId <- Future.successful(ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT))
      communityId <- Future.successful(communityIds.filter(_.size == 1).map(_.head))
      result <- {
        val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
        val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
        val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
        val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
        val orgParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.ORGANISATION_PARAMETERS))
        val sysParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.SYSTEM_PARAMETERS))
        val (archived, status) = ArchivedStatements.fromStatusFilter(ParameterExtractor.optionalListBodyParameter(request, ParameterNames.STATUS), isAdmin)
        val updateTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.UPDATE_TIME_BEGIN)
        val updateTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.UPDATE_TIME_END)
        val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
        val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
        if (csv) {
          conformanceManager.streamConformanceStatementsFull(domainIds, specIds, specGroupIds, actorIds,
            communityIds, organisationIds, systemIds, orgParameters, sysParameters,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, i18nManager.resolveLanguage(request), archived
          ).flatMap { statements =>
            conformanceCsvResponse(request, statements, communityId, None, {
              // The organisation and system properties marked for exports are included if the search is for a single community.
              if (communityId.isDefined) {
                communityManager.getParameterInfo(communityId.get, organisationIds, systemIds).map(Some(_))
              } else {
                Future.successful(None)
              }
            })
          }
        } else if (ParameterExtractor.requiredBodyParameter(request, ParameterNames.FULL).toBoolean) {
          conformanceManager.getConformanceStatementsFull(domainIds, specIds, specGroupIds, actorIds,
            communityIds, organisationIds, systemIds, orgParameters, sysParameters,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, archived
          ).flatMap(conformancePageResponse(request, _, snapshotId))
        } else {
          conformanceManager.getConformanceStatements(domainIds, specIds, specGroupIds, actorIds,
            communityIds, organisationIds, systemIds, orgParameters, sysParameters,
            status, updateTimeBegin, updateTimeEnd,
            sortColumn, sortOrder, snapshotId, archived
          ).flatMap(conformancePageResponse(request, _, snapshotId))
        }
      }
    } yield result
  }

  def deleteTestResults(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.COMMUNITY_ID)
    authorizationManager.canDeleteTestResults(request, communityId).flatMap { _ =>
      val sessionIds = JsonUtil.parseStringArray(ParameterExtractor.requiredBodyParameter(request, ParameterNames.SESSION_IDS))
      if (sessionIds.size >= ConformanceService.ASYNC_SESSION_DELETE_THRESHOLD) {
        // Large deletions can exceed request timeouts (e.g. of a reverse proxy) so are processed in the background.
        actorSystem.actorSelection(s"/user/${BulkTaskActor.actorName}") ! DeleteTestSessions(sessionIds)
        Future.successful(ResponseConstructor.constructJsonResponse("""{"scheduled":true}"""))
      } else {
        testResultManager.deleteTestSessions(sessionIds).map { _ =>
          ResponseConstructor.constructJsonResponse("""{"scheduled":false}""")
        }
      }
    }
  }

  def deleteAllObsoleteTestResults(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteAllObsoleteTestResults(request).map { _ =>
      actorSystem.actorSelection(s"/user/${BulkTaskActor.actorName}") ! DeleteAllObsoleteSessions()
      ResponseConstructor.constructEmptyResponse
    }
  }

  def deleteObsoleteTestResultsForOrganisation(): Action[AnyContent] = authorizedAction.async { request =>
    val organisationId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ORGANIZATION_ID).toLong
    authorizationManager.canDeleteObsoleteTestResultsForOrganisation(request, organisationId).map { _ =>
      actorSystem.actorSelection(s"/user/${BulkTaskActor.actorName}") ! DeleteObsoleteSessionsForOrganisation(organisationId)
      ResponseConstructor.constructEmptyResponse
    }
  }

  def deleteObsoleteTestResultsForCommunity(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canDeleteObsoleteTestResultsForCommunity(request, communityId).map { _ =>
      actorSystem.actorSelection(s"/user/${BulkTaskActor.actorName}") ! DeleteObsoleteSessionsForCommunity(communityId)
      ResponseConstructor.constructEmptyResponse
    }
  }

  def deleteCommunityKeystore(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      communityManager.deleteCommunityKeystore(communityId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def downloadCommunityKeystore(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      communityManager.getCommunityKeystore(communityId, decryptKeys = false).map { keystoreInfo =>
        if (keystoreInfo.isDefined) {
          // Serve the keystore directly from memory to avoid writing it to the file system.
          val keystoreBytes = try {
            Base64.decodeBase64(MimeUtil.getBase64FromDataURL(keystoreInfo.get.keystoreFile))
          } catch {
            case e:Exception => throw new IllegalStateException("Unable to generate keystore file", e)
          }
          Ok(keystoreBytes).as("application/octet-stream").withHeaders("Content-Disposition" ->"attachment; filename=\"keystore\"")
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getCommunityKeystoreInfo(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      communityManager.getCommunityKeystoreType(communityId).map { storedKeystoreType =>
        if (storedKeystoreType.isDefined) {
          ResponseConstructor.constructJsonResponse(JsonUtil.jsCommunityKeystore(storedKeystoreType.get).toString())
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  /** The language to present the texts of a certificate in: the one requested (query parameter `locale`) or the default one. */
  private def reportLanguage(request: Request[AnyContent]): String = {
    i18nManager.resolveReportLanguage(ParameterExtractor.optionalQueryParameter(request, ParameterNames.LOCALE))
  }

  def getConformanceCertificateSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      // The settings are either loaded for editing (with their translations) or presented in a report language.
      val settings = if (ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.EDIT).getOrElse(false)) {
        communityManager.getConformanceCertificateSettingsForEditing(communityId).map(_.map(x => JsonUtil.jsConformanceSettings(x._1, Some(x._2))))
      } else {
        communityManager.getTranslatedConformanceCertificateSettings(communityId, reportLanguage(request)).map(_.map(JsonUtil.jsConformanceSettings(_)))
      }
      settings.map { json =>
        if (json.isDefined) {
          ResponseConstructor.constructJsonResponse(json.get.toString)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getConformanceOverviewCertificateSettingsWithApplicableMessage(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      val identifier = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.ID)
      val level = OverviewLevelType.withName(ParameterExtractor.requiredQueryParameter(request, ParameterNames.LEVEL))
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      communityManager.getTranslatedConformanceOverviewCertificateSettings(communityId, snapshotId, Some(level), identifier, reportLanguage(request)).map { settings =>
        if (settings.isDefined) {
          val json = JsonUtil.jsConformanceOverviewSettings(settings.get)
          ResponseConstructor.constructJsonResponse(json.toString)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getResolvedMessageForConformanceOverviewCertificate(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      val id = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ID).toLong
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      val language = reportLanguage(request)
      communityManager.getTranslatedConformanceOverviewCertificateMessage(snapshotId, id, communityId, language).flatMap { message =>
        if (message.isDefined) {
          if (message.get.indexOf("$") > 0) {
            // Resolve placeholders for message
            val systemId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
            val domainId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.DOMAIN_ID)
            val groupId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.GROUP_ID)
            val specificationId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SPECIFICATION_ID)
            reportManager.resolveConformanceOverviewCertificateMessage(message.get, systemId, domainId, groupId, specificationId, snapshotId, communityId, Some(language)).map { message =>
              ResponseConstructor.constructStringResponse(message)
            }
          } else {
            Future.successful {
              ResponseConstructor.constructStringResponse(message.get)
            }
          }
        } else {
          Future.successful {
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  def getResolvedMessageForConformanceStatementCertificate(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      val language = reportLanguage(request)
      communityManager.getTranslatedConformanceStatementCertificateMessage(snapshotId, communityId, language).flatMap { message =>
        if (message.isDefined) {
          if (message.get.indexOf("$") > 0) {
            // Resolve placeholders for message
            val systemId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
            val actorId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR_ID).toLong
            reportManager.resolveConformanceStatementCertificateMessage(message.get, actorId, systemId, communityId, snapshotId, Some(language)).map { message =>
              ResponseConstructor.constructStringResponse(message)
            }
          } else {
            Future.successful {
              ResponseConstructor.constructStringResponse(message.get)
            }
          }
        } else {
          Future.successful {
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  def getConformanceOverviewCertificateSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConformanceCertificateSettings(request, communityId).flatMap { _ =>
      communityManager.getConformanceOverviewCertificateSettingsForEditing(communityId).map { settings =>
        if (settings.isDefined) {
          val json = JsonUtil.jsConformanceOverviewSettings(settings.get._1, Some(settings.get._2))
          ResponseConstructor.constructJsonResponse(json.toString)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def saveCommunityKeystore(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val task = for {
      _ <- authorizationManager.canUpdateConformanceCertificateSettings(request, communityId)
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      keystoreData <- {
        var response: Option[Result] = None
        val files = ParameterExtractor.extractFiles(request)
        var keystoreData: Option[String] = None
        if (files.contains(ParameterNames.FILE)) {
          if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
            val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
            val scanResult = virusScanner.scan(files(ParameterNames.FILE).file)
            if (!ClamAVClient.isCleanReply(scanResult)) {
              response = Some(ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.keystore")))
            }
          }
          if (response.isEmpty) {
            keystoreData = Some(MimeUtil.getFileAsDataURL(files(ParameterNames.FILE).file, "application/octet-stream"))
          }
        }
        Future.successful((response, keystoreData))
      }
      result <- {
        if (keystoreData._1.isEmpty) {
          val keystorePassword = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.KEYSTORE_PASS)
          val keyPassword = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.KEY_PASS)
          val keystoreType = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.TYPE)
          communityManager.saveCommunityKeystore(communityId, keystoreType, keystoreData._2, keyPassword, keystorePassword).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        } else {
          Future.successful(keystoreData._1.get)
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def conformanceOverviewCertificateEnabled(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewCommunityBasic(request, communityId).flatMap { _ =>
      // Return the flags indicating the levels for which overview certificates are enabled.
      communityManager.conformanceOverviewCertificateEnabledLevels(communityId).map { flags =>
        ResponseConstructor.constructJsonResponse(Json.obj(
          "all" -> flags._1,
          "domain" -> flags._2,
          "group" -> flags._3,
          "specification" -> flags._4
        ).toString())
      }
    }
  }

  def getConformanceStatementDocumentationReportSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      communityManager.getConformanceStatementDocumentationReportSettingsWrapper(communityId, defaultIfMissing = true).map { settings =>
        if (settings.isDefined) {
          val json = JsonUtil.jsConformanceStatementDocumentationReportSettings(settings.get)
          ResponseConstructor.constructJsonResponse(json.toString)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def conformanceStatementDocumentationReportEnabled(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewCommunityBasic(request, communityId).flatMap { _ =>
      communityManager.conformanceStatementDocumentationReportEnabled(communityId).map { checkResult =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsExists(checkResult).toString())
      }
    }
  }

  def testCommunityKeystore(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val tempKeystorePath = repositoryUtils.getWorkFolder().toPath.resolve(UUID.randomUUID().toString)
    val task = for {
      _ <- authorizationManager.canUpdateConformanceCertificateSettings(request, communityId)
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      keystoreInfo <- {
        var keystoreFile: Option[File] = None
        val files = ParameterExtractor.extractFiles(request)
        var response: Option[Result] = None
        if (files.contains(ParameterNames.FILE)) {
          keystoreFile = Some(files(ParameterNames.FILE).file)
          if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
            val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
            val scanResult = virusScanner.scan(keystoreFile.get)
            if (!ClamAVClient.isCleanReply(scanResult)) {
              response = Some(ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.keystore")))
            }
          }
        }
        Future.successful {
          KeystoreInfo(response, None, None, keystoreFile)
        }
      }
      keystoreInfoToUse <- {
        if (keystoreInfo.failure.isEmpty) {
          val keystorePassword = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.KEYSTORE_PASS)
          val keyPassword = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.KEY_PASS)
          if (keystorePassword.isEmpty || keyPassword.isEmpty || keystoreInfo.keystoreFile.isEmpty) {
            communityManager.getCommunityKeystore(communityId, decryptKeys = true).map { storedSettings =>
              if (storedSettings.isEmpty) {
                throw new IllegalStateException("Missing keystore settings.")
              }
              val keystorePasswordToUse = keystorePassword.getOrElse(storedSettings.get.keystorePassword)
              val keyPasswordToUse = keyPassword.getOrElse(storedSettings.get.keyPassword)
              val keystoreFileToUse = keystoreInfo.keystoreFile.getOrElse {
                Files.createDirectories(tempKeystorePath.getParent)
                Files.write(tempKeystorePath, Base64.decodeBase64(MimeUtil.getBase64FromDataURL(storedSettings.get.keystoreFile)))
                tempKeystorePath.toFile
              }
              KeystoreInfo(None, Some(keystorePasswordToUse), Some(keyPasswordToUse), Some(keystoreFileToUse))
            }
          } else {
            Future.successful {
              KeystoreInfo(None, keystorePassword, keyPassword, keystoreInfo.keystoreFile)
            }
          }
        } else {
          Future.successful(keystoreInfo)
        }
      }
      result <- {
        if (keystoreInfoToUse.failure.isEmpty) {
          // We have all the information we need - proceed.
          var problem: Option[String] = None
          var level: Option[String] = None
          val keystoreType = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.TYPE)
          val keystore = KeyStore.getInstance(keystoreType)
          Using.resource(Files.newInputStream(keystoreInfoToUse.keystoreFile.get.toPath)) { input =>
            try {
              keystore.load(input, keystoreInfoToUse.keystorePassword.get.toCharArray)
            } catch {
              case _: NoSuchAlgorithmException =>
                problem = Some("The keystore defines an invalid integrity check algorithm.")
                level = Some("error")
              case _: Exception =>
                problem = Some("The keystore could not be opened.")
                level = Some("error")
            }
          }
          if (problem.isEmpty) {
            var certificate: Option[Certificate] = None
            try {
              certificate = Some(SigUtils.checkKeystore(keystore, keystoreInfoToUse.keyPassword.get.toCharArray))
              if (certificate == null) {
                problem = Some("A valid key could not be found in the keystore.")
                level = Some("error")
              }
            } catch {
              case _: Exception =>
                problem = Some("The key could not be read from the keystore.")
                level = Some("error")
            }
            if (problem.isEmpty) {
              certificate.get match {
                case x509Cert: X509Certificate =>
                  try {
                    SigUtils.checkCertificateValidity(x509Cert)
                    if (!SigUtils.checkCertificateUsage(x509Cert) || !SigUtils.checkCertificateExtendedUsage(x509Cert)) {
                      problem = Some("The provided certificate is not valid for signature use.")
                      level = Some("warning")
                    }
                  } catch {
                    case _: CertificateExpiredException =>
                      problem = Some("The contained certificate is expired.")
                      level = Some("error")
                    case _: CertificateNotYetValidException =>
                      problem = Some("The certificate is not yet valid.")
                      level = Some("error")
                  }
                case _ =>
              }
            }
          }
          Future.successful {
            if (problem.isEmpty) {
              ResponseConstructor.constructEmptyResponse
            } else {
              val json = JsonUtil.jsConformanceSettingsValidation(problem.get, level.get)
              ResponseConstructor.constructJsonResponse(json.toString)
            }
          }
        } else {
          Future.successful(keystoreInfoToUse.failure.get)
        }
      }
    } yield result
    task.andThen { _ =>
      // Clean up the uploaded file (if any)
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
      // Clean up the temporary generated file from the stored settings (if any)
      if (Files.exists(tempKeystorePath)) {
        FileUtils.deleteQuietly(tempKeystorePath.toFile)
      }
    }
  }

  def updateStatementConfiguration(): Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val system = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SYSTEM_ID).toLong
    val actor = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.ACTOR_ID).toLong
    val organisationParameters = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.ORGANISATION_PARAMETERS, optional = true)
    val systemParameters = ParameterExtractor.extractSystemParameterValues(paramMap, ParameterNames.SYSTEM_PARAMETERS, optional = true)
    val statementParameters = ParameterExtractor.extractStatementParameterValues(paramMap, ParameterNames.STATEMENT_PARAMETERS, optional = true, system)
    val task = for {
      _ <- authorizationManager.canManageStatementConfiguration(request, system, actor, organisationParameters.exists(_.nonEmpty), systemParameters.exists(_.nonEmpty), statementParameters.exists(_.nonEmpty))
      result <- {
        val organisationFiles = new mutable.HashMap[Long, FileInfo]()
        val systemFiles = new mutable.HashMap[Long, FileInfo]()
        val statementFiles = new mutable.HashMap[Long, FileInfo]()
        val files = ParameterExtractor.extractFiles(request)
        files.foreach { entry =>
          val parts = entry._1.split('_')
          val ownerId = parts(1).toLong
          if (parts(0) == "org") {
            organisationFiles += (ownerId -> entry._2)
          } else if (parts(0) == "sys") {
            systemFiles += (ownerId -> entry._2)
          } else if (parts(0) == "stm") {
            statementFiles += (ownerId -> entry._2)
          } else {
            throw new IllegalArgumentException("Invalid name for uploaded file [%s]".formatted(entry._1))
          }
        }
        if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
          }
        } else {
          val userId = ParameterExtractor.extractUserId(request)
          conformanceManager.updateStatementConfiguration(userId, system, actor, organisationParameters, systemParameters, statementParameters, organisationFiles.toMap, systemFiles.toMap, statementFiles.toMap).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }.recover(userExceptionResponse)
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def getStatementParameterValues(): Action[AnyContent] = authorizedAction.async { request =>
    val system = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewEndpointConfigurationsForSystem(request, system).flatMap { _ =>
      val actor = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR_ID).toLong
      for {
        values <- conformanceManager.getStatementParameterValues(system, actor)
        // Present the parameters in the language of the request.
        translated <- parameterManager.translateParameters(values.map(_.parameter), Some(i18nManager.resolveLanguage(request)))
      } yield {
        values.foreach(value => translated.get(value.parameter.id).foreach(translatedParameter => value.parameter = translatedParameter))
        val json: String = JsonUtil.jsParametersWithValues(values, includeValues = true).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def checkConfigurations(): Action[AnyContent] = authorizedAction.async { request =>
    val system = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewEndpointConfigurationsForSystem(request, system).flatMap { _ =>
      val actor = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR_ID).toLong
      conformanceManager.getSystemConfigurationStatus(system, actor).flatMap { status =>
        status.map { configStatus =>
          if (configStatus.endpointParameters.isDefined) {
            // Filter out values with missing prerequisites.
            configStatus.endpointParameters = Some(PrerequisiteUtil.withValidPrerequisites(configStatus.endpointParameters.get))
          }
          configStatus
        }
        // Present the parameters in the language of the request.
        val parameters = status.flatMap(_.endpointParameters.getOrElse(List.empty))
        parameterManager.translateParameters(parameters.map(_.parameter), Some(i18nManager.resolveLanguage(request))).map { translated =>
          parameters.foreach(parameter => translated.get(parameter.parameter.id).foreach(translatedParameter => parameter.parameter = translatedParameter))
          val json = JsonUtil.jsSystemConfigurationEndpoints(status, addValues = false, isAdmin = false) // The isAdmin flag only affects whether or a hidden value will be added (i.e. not applicable is addValues is false)
          ResponseConstructor.constructJsonResponse(json.toString)
        }
      }
    }
  }

  def getDocumentationForPreview(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canPreviewDocumentation(request).map { _ =>
      val documentation = HtmlUtil.sanitizeEditorContent(ParameterExtractor.requiredBodyParameter(request, ParameterNames.CONTENT))
      ResponseConstructor.constructStringResponse(documentation)
    }
  }

  def getTestCaseDocumentation(id: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestCase(request, id.toString).flatMap { _ =>
      (for {
        documentation <- testCaseManager.getTestCaseDocumentation(id)
        translations <- dataTranslationManager.overlay(DataTranslationManager.EntityTestCase, List(id.toString), List(DataTranslationManager.FieldDocumentation), i18nManager.resolveLanguage(request))
      } yield translations.get((id.toString, DataTranslationManager.FieldDocumentation)).orElse(documentation)).map { documentation =>
        if (documentation.isDefined) {
          ResponseConstructor.constructStringResponse(documentation.get)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getTestSuiteDocumentation(id: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestSuite(request, id).flatMap { _ =>
      (for {
        documentation <- testSuiteManager.getTestSuiteDocumentation(id)
        translations <- dataTranslationManager.overlay(DataTranslationManager.EntityTestSuite, List(id.toString), List(DataTranslationManager.FieldDocumentation), i18nManager.resolveLanguage(request))
      } yield translations.get((id.toString, DataTranslationManager.FieldDocumentation)).orElse(documentation)).map { documentation =>
        if (documentation.isDefined) {
          ResponseConstructor.constructStringResponse(documentation.get)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getStatementParametersOfCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      conformanceManager.getStatementParametersByCommunityId(communityId).map { result =>
        val json = JsonUtil.jsStatementParametersMinimal(result).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def linkSharedTestSuite(): Action[AnyContent] = authorizedAction.async { request =>
    val testSuiteId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TEST_SUITE_ID).toLong
    val specificationIds = ParameterExtractor.requiredLongListBodyParameter(request, ParameterNames.SPEC_IDS)
    authorizationManager.canManageSpecifications(request, specificationIds).flatMap { _ =>
      testSuiteManager.prepareSharedTestSuiteLink(testSuiteId, specificationIds).map { result =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteUploadResult(result).toString())
      }
    }
  }

  def confirmLinkSharedTestSuite(): Action[AnyContent] = authorizedAction.async { request =>
    val testSuiteId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TEST_SUITE_ID).toLong
    val specificationIds = ParameterExtractor.requiredLongListBodyParameter(request, ParameterNames.SPEC_IDS)
    authorizationManager.canManageSpecifications(request, specificationIds).flatMap { _ =>
      val actionsStr = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTIONS)
      val actions = JsonUtil.parseJsPendingTestSuiteActions(actionsStr)
      if (!specsMatch(specificationIds.toSet, actions.filter(_.specification.isDefined))) {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_PARAM, I18nMessage("error.testSuite.actionsDoNotMatchSpecifications"))
        }
      } else {
        specificationManager.containsArchivedSpecification(specificationIds).flatMap { archivedTarget =>
          if (archivedTarget) {
            Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testSuite.archivedSpecification")))
          } else {
            testSuiteManager.linkSharedTestSuiteWrapper(testSuiteId, actions).map { result =>
              ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteUploadResult(result).toString())
            }.recover(userExceptionResponse)
          }
        }
      }
    }
  }

  def unlinkSharedTestSuite(): Action[AnyContent] = authorizedAction.async { request =>
    val testSuiteId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TEST_SUITE_ID).toLong
    val specificationIds = ParameterExtractor.requiredLongListBodyParameter(request, ParameterNames.SPEC_IDS)
    authorizationManager.canManageSpecifications(request, specificationIds).flatMap { _ =>
      specificationManager.containsArchivedSpecification(specificationIds).flatMap { archivedTarget =>
        if (archivedTarget) {
          Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testSuite.archivedSpecification")))
        } else {
          testSuiteManager.unlinkSharedTestSuite(testSuiteId, specificationIds).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  def createConformanceSnapshot(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val label = ParameterExtractor.requiredBodyParameter(request, ParameterNames.LABEL)
      val publicLabel = ParameterExtractor.optionalBodyParameter(request, ParameterNames.PUBLIC_LABEL)
      val isPublic = ParameterExtractor.requiredBodyParameter(request, ParameterNames.PUBLIC).toBoolean
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityConformanceSnapshot, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          // Executed as a background job (see UserJobManager).
          userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
            conformanceManager.createConformanceSnapshot(communityId, label, publicLabel, isPublic, translations).map { snapshot =>
              UserJobManager.JsonResult(JsonUtil.jsConformanceSnapshot(snapshot, public = false, withApiKey = true, translations).toString)
            }
          }.map(ResponseConstructor.constructJobResponse)
      }
    }
  }

  def getConformanceSnapshot(snapshotId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val public = ParameterExtractor.requiredQueryParameter(request, ParameterNames.PUBLIC).toBoolean
    val auth = if (public) {
      authorizationManager.canViewConformanceSnapshot(request, snapshotId)
    } else {
      authorizationManager.canManageConformanceSnapshot(request, snapshotId)
    }
    auth.flatMap { _ =>
      conformanceManager.getConformanceSnapshotForPresentation(snapshotId, public, i18nManager.resolveLanguage(request)).map { result =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsConformanceSnapshot(result.snapshot, public, withApiKey = false, result.translations).toString)
      }
    }
  }

  def getConformanceSnapshots(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.COMMUNITY_ID).toLong
    val public = ParameterExtractor.requiredQueryParameter(request, ParameterNames.PUBLIC).toBoolean
    for {
      _ <- {
        if (public) {
          authorizationManager.canViewCommunityBasic(request, communityId)
        } else {
          authorizationManager.canManageCommunity(request, communityId)
        }
      }
      result <- {
        val withApiKeys = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.KEYS).getOrElse(false)
        // Users see the translated labels; administrators get the stored labels with their translations.
        conformanceManager.getConformanceSnapshotList(communityId, public, i18nManager.resolveLanguage(request)).map { list =>
          ResponseConstructor.constructJsonResponse(JsonUtil.jsConformanceSnapshotList(list.latestLabel, list.snapshots, public, withApiKeys, list.translations, list.latestTranslations).toString)
        }
      }
    } yield result
  }

  def setLatestConformanceStatusLabel(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val label = ParameterExtractor.optionalBodyParameter(request, ParameterNames.LABEL)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityCommunity, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          conformanceManager.setLatestConformanceStatusLabel(communityId, label, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def editConformanceSnapshot(snapshotId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageConformanceSnapshot(request, snapshotId).flatMap { _ =>
      val label = ParameterExtractor.requiredBodyParameter(request, ParameterNames.LABEL)
      val publicLabel = ParameterExtractor.optionalBodyParameter(request, ParameterNames.PUBLIC_LABEL)
      val isPublic = ParameterExtractor.requiredBodyParameter(request, ParameterNames.PUBLIC).toBoolean
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityConformanceSnapshot, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          conformanceManager.editConformanceSnapshot(snapshotId, label, publicLabel, isPublic, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def deleteConformanceSnapshot(snapshotId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageConformanceSnapshot(request, snapshotId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        conformanceManager.deleteConformanceSnapshot(snapshotId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def conformanceBadge(systemKey: String, actorKey: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canLookupConformanceBadge(request).flatMap { _ =>
      conformanceManager.getConformanceBadge(systemKey: String, actorKey: String, None, forReport = false).map { badge =>
        if (badge.isDefined && badge.get.exists()) {
          Ok.sendFile(content = badge.get)
        } else {
          NotFound
        }
      }
    }
  }

  def conformanceBadgeForSnapshot(systemKey: String, actorKey: String, snapshotKey: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canLookupConformanceBadge(request).flatMap { _ =>
      conformanceManager.getConformanceBadge(systemKey: String, actorKey: String, Some(snapshotKey), forReport = false).map { badge =>
        if (badge.isDefined && badge.get.exists()) {
          Ok.sendFile(content = badge.get)
        } else {
          NotFound
        }
      }
    }
  }

  def conformanceBadgeReportPreview(status: String, systemId: Long, specificationId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    returnConformanceBadgeForReportPreview(status, systemId, specificationId, actorId, None, request)
  }

  def conformanceBadgeReportPreviewForSnapshot(status: String, systemId: Long, specificationId: Long, actorId: Long, snapshotId: Long): Action[AnyContent] = authorizedAction.async { request =>
    returnConformanceBadgeForReportPreview(status, systemId, specificationId, actorId, Some(snapshotId), request)
  }

  def conformanceBadgeByIds(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, systemId).flatMap { _ =>
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      val forReport = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.REPORT)
      conformanceManager.getConformanceBadgeByIds(systemId, actorId, snapshotId, forReport.getOrElse(false)).map { badge =>
        if (badge.isDefined && badge.get.exists()) {
          Ok.sendFile(content = badge.get)
        } else {
          NotFound
        }
      }
    }
  }

  private def returnConformanceBadgeForReportPreview(status: String, systemId: Long, specificationId: Long, actorId: Long, snapshotId: Option[Long], request: RequestWithAttributes[_]): Future[Result] = {
    for {
      _ <- {
        if (snapshotId.isDefined) {
          authorizationManager.canViewSystemInSnapshot(request, systemId, snapshotId.get)
        } else {
          authorizationManager.canViewSystem(request, systemId)
        }
      }
      result <- {
        val badge = repositoryUtils.getConformanceBadge(specificationId, Some(actorId), snapshotId, status, exactMatch = false, forReport = true)
        if (badge.isDefined && badge.get.exists()) {
          Future.successful(Ok.sendFile(content = badge.get))
        } else {
          Future.successful(NotFound)
        }
      }
    } yield result
  }

  def conformanceBadgeUrl(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, systemId).flatMap { _ =>
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      conformanceManager.getConformanceBadgeUrl(systemId, actorId, snapshotId).map { url =>
        if (url.isDefined) {
          ResponseConstructor.constructStringResponse(url.get)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getConformanceStatementsForSystem(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    (for {
      _ <- authorizationManager.canViewConformanceStatements(request, systemId, snapshotId)
      isAdmin <- authorizationManager.isRequestFromTestBedOrCommunityAdmin(request)
    } yield isAdmin).flatMap { isAdmin =>
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      val requestedCriteria = ParameterExtractor.extractConformanceStatementSearchCriteria(request)
      // Only administrators can request archived statements.
      val searchCriteria = requestedCriteria.copy(archived = isAdmin && requestedCriteria.archived)
      conformanceManager.getConformanceStatementsForSystemPaged(page, limit, searchCriteria, systemId, isAdmin, snapshotId, Some(i18nManager.resolveLanguage(request))).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsConformanceStatementItems).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getConformanceStatement(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    (for {
      _ <- authorizationManager.canViewConformanceStatements(request, systemId, snapshotId)
      isAdmin <- authorizationManager.isRequestFromTestBedOrCommunityAdmin(request)
      archived <- conformanceManager.isActorArchived(actorId, snapshotId)
    } yield (isAdmin, archived)).flatMap { case (isAdmin, archived) =>
      // Archived statements in snapshots are only visible to administrators.
      val includeArchived = isAdmin || snapshotId.isEmpty
      conformanceManager.getConformanceStatementsForSystem(systemId, Some(actorId), snapshotId, withDescriptions = true, withResults = false, language = Some(i18nManager.resolveLanguage(request)), includeArchived = includeArchived).flatMap { result =>
        val conformanceStatement = result.headOption
        if (conformanceStatement.isDefined) {
          val page = ParameterExtractor.extractPageNumber(request)
          val limit = ParameterExtractor.extractPageLimit(request)
          conformanceManager.getConformanceStatusWithPagedTests(actorId, systemId, None, snapshotId, page, limit, Some(i18nManager.resolveLanguage(request))).flatMap { results =>
            if (results.isDefined) {
              val systemInfoTask = if (systemId >= 0) {
                systemManager.getSystemProfile(systemId)
              } else if (snapshotId.isDefined) {
                // This is a deleted system from a snapshot.
                conformanceManager.getSystemInfoFromConformanceSnapshot(systemId, snapshotId.get)
              } else {
                throw new IllegalStateException("The conformance statement's system could not be found.")
              }
              systemInfoTask.flatMap { systemInfo =>
                conformanceManager.getConformanceStatementDocumentation(actorId, snapshotId, Some(i18nManager.resolveLanguage(request))).map { documentation =>
                  val json = JsonUtil.jsConformanceStatement(conformanceStatement.get, results.get, systemInfo, documentation, archived).toString()
                  ResponseConstructor.constructJsonResponse(json)
                }
              }
            } else {
              Future.successful {
                ResponseConstructor.constructEmptyResponse
              }
            }
          }
        } else {
          Future.successful {
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  def getConformanceStatementTests(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewConformanceStatements(request, systemId, snapshotId).flatMap { _ =>
      val searchCriteria = ParameterExtractor.extractConformanceStatementTestSearchCriteria(request)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      conformanceManager.getConformanceStatementTests(actorId, systemId, snapshotId, searchCriteria, page, limit, Some(i18nManager.resolveLanguage(request))).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsConformanceStatusForPaging).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getConformanceStatementTestSuitesForFiltering(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewConformanceStatements(request, systemId, snapshotId).flatMap { _ =>
      conformanceManager.getConformanceStatementTestSuitesForFiltering(systemId, actorId, snapshotId, Some(i18nManager.resolveLanguage(request))).map { results =>
        val json = JsonUtil.jsTestSuiteMinimalInformations(results).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getConformanceStatementTagsForFiltering(systemId: Long, actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewConformanceStatements(request, systemId, snapshotId).flatMap { _ =>
      conformanceManager.getConformanceStatementTagsForFiltering(systemId, actorId, snapshotId, Some(i18nManager.resolveLanguage(request))).map { case (tags, untagged) =>
        val json = JsonUtil.jsTestCaseTagsForFiltering(tags, untagged).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

}
