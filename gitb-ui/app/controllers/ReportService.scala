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

import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, RequestWithAttributes, ResponseConstructor}
import exceptions.ErrorCodes
import managers.{ActorManager, AuthorizationManager, CommunityManager, CsvExportManager, I18nManager, ReportManager, TestResultManager, UserJobManager}
import models.Enums.UserJobType
import controllers.dto.ParameterInfo
import models.{Constants, I18nMessage, PagingInfo}
import play.api.mvc._
import utils.{CsvUtil, JacksonUtil, JsonUtil}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

/**
 * Created by senan on 04.12.2014.
 */
class ReportService @Inject() (authorizedAction: AuthorizedAction,
                               cc: ControllerComponents,
                               reportManager: ReportManager,
                               testResultManager: TestResultManager,
                               testService: TestService,
                               authorizationManager: AuthorizationManager,
                               communityManager: CommunityManager,
                               csvExportManager: CsvExportManager,
                               userJobManager: UserJobManager,
                               i18nManager: I18nManager,
                               actorManager: ActorManager)
                              (implicit ec: ExecutionContext) extends AbstractController(cc) {

  def getSystemActiveTestResults: Action[AnyContent] = authorizedAction.async { request =>
    val organisationId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ORGANIZATION_ID).toLong
    val csv = CsvUtil.wantsCsv(request)
    authorizationManager.canViewTestResultsForOrganisation(request, organisationId).flatMap { _ =>
      val systemIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS)
      val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
      val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
      val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
      val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
      val testSuiteIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
      val testCaseIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS)
      val startTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_BEGIN)
      val startTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_END)
      val sessionId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SESSION_ID)
      val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
      val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
      val language = i18nManager.resolveLanguage(request)
      testResultManager.getOrganisationActiveTestResults(organisationId, systemIds, domainIds, specIds, specGroupIds, actorIds, testSuiteIds, testCaseIds, startTimeBegin, startTimeEnd, sessionId, sortColumn, sortOrder, Some(language)).flatMap { results =>
        testSessionsResponse(request, results, completed = false, csv, withOrganisation = false, None, Some(organisationId), Future.successful(None), language)
      }
    }
  }

  def getTestResults: Action[AnyContent] = authorizedAction.async { request =>
    val organisationId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ORGANIZATION_ID).toLong
    val csv = CsvUtil.wantsCsv(request)
    authorizationManager.canViewTestResultsForOrganisation(request, organisationId).flatMap { _ =>
      val systemIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS)
      val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
      val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
      val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
      val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
      val testSuiteIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
      val testCaseIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS)
      val results = ParameterExtractor.optionalListBodyParameter(request, ParameterNames.RESULTS)
      val startTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_BEGIN)
      val startTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_END)
      val endTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.END_TIME_BEGIN)
      val endTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.END_TIME_END)
      val sessionId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SESSION_ID)
      val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
      val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
      val hasComments = ParameterExtractor.optionalBodyParameter(request, ParameterNames.HAS_COMMENTS).map(_.toBoolean)
      val commentText = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMENT_TEXT)
      val flagIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.FLAG_IDS)
      val includeUnflagged = ParameterExtractor.optionalBodyParameter(request, ParameterNames.INCLUDE_UNFLAGGED).exists(_.toBoolean)
      val language = i18nManager.resolveLanguage(request)
      testResultManager.getTestResults(organisationId, systemIds, domainIds, specIds, specGroupIds, actorIds, testSuiteIds, testCaseIds, results, startTimeBegin, startTimeEnd, endTimeBegin, endTimeEnd, sessionId, sortColumn, sortOrder, hasComments, commentText, flagIds, includeUnflagged, Some(language)).flatMap { results =>
        testSessionsResponse(request, results, completed = true, csv, withOrganisation = false, None, Some(organisationId), Future.successful(None), language)
      }
    }
  }

  def getActiveTestResults: Action[AnyContent] = authorizedAction.async { request =>
    val communityIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.COMMUNITY_IDS)
    val organizationIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ORG_IDS)
    val systemIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS)
    val csv = CsvUtil.wantsCsv(request)
    val language = i18nManager.resolveLanguage(request)
    for {
      _ <- authorizationManager.canViewActiveTestsForCommunity(request, communityIds)
      results <- {
        val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
        val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
        val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
        val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
        val testSuiteIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
        val testCaseIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS)
        val startTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_BEGIN)
        val startTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_END)
        val sessionId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SESSION_ID)
        val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
        val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
        val orgParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.ORGANISATION_PARAMETERS))
        val sysParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.SYSTEM_PARAMETERS))
        val pendingAdminInteraction = ParameterExtractor.optionalBodyParameter(request, ParameterNames.PENDING_ADMIN_INTERACTION).exists(_.toBoolean)
        testResultManager.getActiveTestResults(communityIds, domainIds, specIds, specGroupIds, actorIds, testSuiteIds, testCaseIds, organizationIds, systemIds, startTimeBegin, startTimeEnd, sessionId, orgParameters, sysParameters, sortColumn, sortOrder, pendingAdminInteraction, Some(language))
      }
      result <- communityTestSessionsResponse(request, results, completed = false, csv, communityIds, organizationIds, systemIds, language)
    } yield result
  }

  def getFinishedTestResults: Action[AnyContent] = authorizedAction.async { request =>
    val communityIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.COMMUNITY_IDS)
    val organizationIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ORG_IDS)
    val systemIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS)
    val csv = CsvUtil.wantsCsv(request)
    val language = i18nManager.resolveLanguage(request)
    for {
      _ <- authorizationManager.canViewCommunityTests(request, communityIds)
      results <- {
        val domainIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS)
        val specIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS)
        val specGroupIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS)
        val actorIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS)
        val testSuiteIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
        val testCaseIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS)
        val results = ParameterExtractor.optionalListBodyParameter(request, ParameterNames.RESULTS)
        val startTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_BEGIN)
        val startTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_END)
        val endTimeBegin = ParameterExtractor.optionalBodyParameter(request, ParameterNames.END_TIME_BEGIN)
        val endTimeEnd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.END_TIME_END)
        val sessionId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SESSION_ID)
        val sortColumn = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_COLUMN)
        val sortOrder = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SORT_ORDER)
        val orgParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.ORGANISATION_PARAMETERS))
        val sysParameters = JsonUtil.parseJsIdToValuesMap(ParameterExtractor.optionalBodyParameter(request, ParameterNames.SYSTEM_PARAMETERS))
        val hasComments = ParameterExtractor.optionalBodyParameter(request, ParameterNames.HAS_COMMENTS).map(_.toBoolean)
        val commentText = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMENT_TEXT)
        val flagIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.FLAG_IDS)
        val includeUnflagged = ParameterExtractor.optionalBodyParameter(request, ParameterNames.INCLUDE_UNFLAGGED).exists(_.toBoolean)
        testResultManager.getFinishedTestResults(communityIds, domainIds, specIds, specGroupIds, actorIds, testSuiteIds, testCaseIds, organizationIds, systemIds, results, startTimeBegin, startTimeEnd, endTimeBegin, endTimeEnd, sessionId, orgParameters, sysParameters, sortColumn, sortOrder, hasComments, commentText, flagIds, includeUnflagged, Some(language))
      }
      result <- communityTestSessionsResponse(request, results, completed = true, csv, communityIds, organizationIds, systemIds, language)
    } yield result
  }

  /**
   * Returns the payload of the REST API operation to search test sessions that corresponds to the provided search
   * criteria (as used to list the test sessions of an organisation or the community/communities of the user).
   */
  def getTestSessionSearchApiPayload: Action[AnyContent] = authorizedAction.async { request =>
    val organisationId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.ORGANIZATION_ID).map(_.toLong)
    val communityIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.COMMUNITY_IDS)
    for {
      _ <- if (organisationId.isDefined) {
        authorizationManager.canViewTestResultsForOrganisation(request, organisationId.get)
      } else {
        authorizationManager.canViewCommunityTests(request, communityIds)
      }
      scope <- authorizationManager.canCopyTestSessionSearchApiPayload(request)
      payload <- {
        val criteria = testResultManager.toTestSessionSearchApiRequest(
          scope, organisationId, communityIds,
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.DOMAIN_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SPEC_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.GROUP_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ACTOR_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_SUITE_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.ORG_IDS),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.SYSTEM_IDS),
          ParameterExtractor.optionalListBodyParameter(request, ParameterNames.RESULTS),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_BEGIN),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.START_TIME_END),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.HAS_COMMENTS).map(_.toBoolean),
          ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.FLAG_IDS),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.INCLUDE_UNFLAGGED).exists(_.toBoolean),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.SESSION_ID),
          ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMENT_TEXT)
        )
        criteria
      }
    } yield ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSessionSearchRequest(payload).toString())
  }

  /**
   * The response for a search of test sessions across communities (see testSessionsResponse). If the search is for a
   * single community, the CSV export includes the organisation and system properties marked for exports and is named
   * following that community's report settings.
   */
  private def communityTestSessionsResponse(request: RequestWithAttributes[AnyContent], search: TestResultManager#TestResultsSearch, completed: Boolean, csv: Boolean,
                                            communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
                                            language: String): Future[Result] = {
    val communityId = communityIds.filter(_.size == 1).map(_.head)
    testSessionsResponse(request, search, completed, csv, withOrganisation = true, communityId, None, {
      if (communityId.isDefined) {
        communityManager.getParameterInfo(communityId.get, organizationIds, systemIds).map(Some(_))
      } else {
        Future.successful(None)
      }
    }, language)
  }

  /**
   * The response for a search of test sessions: the requested page as JSON for display, or a CSV export of all
   * results (streamed).
   *
   * @param withOrganisation Whether the CSV export includes the organisation.
   * @param communityId The community the search is limited to (if a single one).
   * @param organisationId The organisation the search is limited to (if any).
   * @param parameterInfo The organisation and system properties to include in the CSV export.
   */
  private def testSessionsResponse(request: RequestWithAttributes[AnyContent], search: TestResultManager#TestResultsSearch, completed: Boolean, csv: Boolean,
                                   withOrganisation: Boolean, communityId: Option[Long], organisationId: Option[Long],
                                   parameterInfo: => Future[Option[ParameterInfo]], language: String): Future[Result] = {
    if (csv) {
      // The export is produced as a background job (see UserJobManager).
      val userId = ParameterExtractor.extractUserId(request)
      userJobManager.submit(userId, UserJobType.CsvExport) { _ =>
        for {
          info <- parameterInfo
          file <- csvExportManager.testSessions(search.stream(), completed, withOrganisation, info, communityId, organisationId, userId, language)
        } yield UserJobManager.FileResult(file.file, file.fileName, Some(CsvUtil.CSV_CONTENT_TYPE))
      }.map(ResponseConstructor.constructJobResponse)
    } else {
      search.page(requestedPage(request)).map { results =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTestResultSessionReports(results).toString())
      }
    }
  }

  /**
   * The page of results requested for display.
   */
  private def requestedPage(request: RequestWithAttributes[AnyContent]): PagingInfo = {
    PagingInfo(
      getPageOrDefault(ParameterExtractor.optionalBodyParameter(request, ParameterNames.PAGE)),
      getLimitOrDefault(ParameterExtractor.optionalBodyParameter(request, ParameterNames.LIMIT))
    )
  }

  private def getPageOrDefault(_page: Option[String] = None) = _page match {
    case Some(p) => p.toLong
    case None => Constants.defaultPage
  }

  private def getLimitOrDefault(_limit: Option[String] = None) = _limit match {
    case Some(l) => l.toLong
    case None => Constants.defaultLimit
  }

  def getTestResultOfSession(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      testResultManager.getTestResultOfSession(sessionId).flatMap { response =>
        // Sessions recorded before the names of actors were fixed with the session get them in the session's language.
        val completion = response._1.specificationId match {
          case Some(specificationId) => reportManager.completePresentationActors(response._2, specificationId, response._1.locale.getOrElse(i18nManager.defaultLanguage()))
          case None => Future.successful(())
        }
        completion.map { _ =>
          val json = JsonUtil.jsTestResult(response._1, Some(JacksonUtil.serializeTestCasePresentation(response._2)), withOutputMessage = true).toString()
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def createTestReport(): Action[AnyContent] = authorizedAction.async { request =>
    val sessionId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SESSION_ID)
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
      val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
      val testId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TEST_ID)
      val locale = i18nManager.resolveLanguage(request)
      actorManager.getById(actorId).flatMap { actor =>
        if (actor.exists(_.archived)) {
          Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testCase.archived")))
        } else {
          testService.getTestCasePresentationByStatement(testId, Some(sessionId), actorId, systemId, locale).flatMap { response =>
            reportManager.createTestReport(sessionId, systemId, testId, actorId, response.getTestcase, locale).map { _ =>
              ResponseConstructor.constructEmptyResponse
            }
          }
        }
      }
    }
  }

  def getTestStepResults(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      reportManager.getTestStepResults(sessionId).map { testStepResults =>
        val json = JsonUtil.jsTestStepResults(testStepResults).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }
}
