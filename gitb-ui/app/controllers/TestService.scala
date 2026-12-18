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

import actors.events.TestSessionStartedEvent
import actors.events.sessions.TerminateAllSessionsEvent
import com.gitb.tbs._
import com.gitb.tr.TestResultType
import config.Configurations
import controllers.util._
import exceptions.ErrorCodes
import managers._
import managers.triggers.TriggerHelper
import models.{I18nMessage, SessionConfigurationData, TestResultComments, TypedActorConfiguration}
import org.apache.commons.io.FileUtils
import org.apache.pekko.actor.ActorSystem
import play.api.mvc._
import utils._

import java.nio.file.Path
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class TestService @Inject() (authorizedAction: AuthorizedAction,
                             cc: ControllerComponents,
                             actorManager: ActorManager,
                             authorizationManager: AuthorizationManager,
                             testbedClient: managers.TestbedBackendClient,
                             actorSystem: ActorSystem,
                             testResultManager: TestResultManager,
                             testExecutionManager: TestExecutionManager,
                             conformanceManager: ConformanceManager,
                             triggerHelper: TriggerHelper,
                             i18nManager: I18nManager)
                            (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private def getTestCasePresentationByDomain(testId:String, domainId: Long, locale: String): Future[GetTestCaseDefinitionResponse] = {
    getSessionConfigurationData(domainId, locale).flatMap { configData =>
      testbedClient.getTestCaseDefinition(testId, None, configData)
    }
  }

  def getTestCasePresentationByStatement(testId:String, sessionId: Option[String], actorId: Long, systemId: Long, locale: String): Future[GetTestCaseDefinitionResponse] = {
    getSessionConfigurationData(systemId, actorId, onlySimple = true, locale).flatMap { configData =>
      testbedClient.getTestCaseDefinition(testId, sessionId, configData)
    }
  }

  /**
   * Gets the test case definition for a specific test
   */
  def getTestCaseDefinitionByStatement(testId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestCase(request, testId).flatMap { _ =>
      val actorId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR).toLong
      val systemId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM).toLong
      getTestCasePresentationByStatement(testId, None, actorId, systemId, i18nManager.resolveLanguage(request)).map { response =>
        val json = JacksonUtil.serializeTestCasePresentation(response.getTestcase)
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the test case definition for a specific test
   */
  def getTestCaseDefinitionByDomain(testId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestCase(request, testId).flatMap { _ =>
      val domainId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.DOMAIN).toLong
      getTestCasePresentationByDomain(testId, domainId, i18nManager.resolveLanguage(request)).map { response =>
        val json = JacksonUtil.serializeTestCasePresentation(response.getTestcase)
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the definition for a actor test
   */
  def getActorDefinitions: Action[AnyContent] = authorizedAction.async { request =>
    val specId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SPECIFICATION_ID).toLong
    authorizationManager.canViewActorsBySpecificationId(request, specId).flatMap { _ =>
      actorManager.getActorsWithSpecificationId(None, Some(List(specId)), Some(i18nManager.resolveLanguage(request))).map { actors =>
        val json = JsonUtil.jsActorsNonCase(actors).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Initiates the test case
   */
  def initiate(testId:String): Action[AnyContent] = authorizedAction.async { request =>
    if (Configurations.PREPARE_FOR_SHUTDOWN) {
      Future.successful {
        authorizationManager.markRequestAsAuthorized(request)
        ResponseConstructor.constructErrorResponse(ErrorCodes.PREPARING_FOR_SHUTDOWN, I18nMessage("error.testBed.preparingForShutdown"))
      }
    } else {
      authorizationManager.canExecuteTestCase(request, testId).flatMap { _ =>
        testbedClient.initiate(testId.toLong, None).map { response =>
          ResponseConstructor.constructJsonResponse(JsonUtil.jsValue(response).toString())
        }
      }
    }
  }

  private def getSessionConfigurationData(domainId: Long, locale: String): Future[SessionConfigurationData] = {
    testExecutionManager.loadDomainParametersByDomainId(domainId, onlySimple = true).map { domainParameters =>
      SessionConfigurationData(
        statementParameters = None,
        domainParameters = domainParameters,
        organisationParameters = None,
        systemParameters = None,
        testServiceParameters = None,
        predefinedVariables = None,
        settings = Some(TypedActorConfiguration.fromSettings(Some(locale)))
      )
    }
  }

  private def getSessionConfigurationData(systemId: Long, actorId: Long, onlySimple: Boolean, locale: String): Future[SessionConfigurationData] = {
    testExecutionManager.loadConformanceStatementParameters(systemId, actorId, onlySimple).zip(
      testExecutionManager.loadDomainParametersByActorId(actorId, onlySimple).zip(
        testExecutionManager.loadOrganisationParameters(systemId, onlySimple).zip(
          testExecutionManager.loadSystemParameters(systemId, onlySimple).zip(
            testExecutionManager.loadTestServicesByActorId(actorId)
          )
        )
      )
    ).map { x =>
      SessionConfigurationData(
        statementParameters = Some(x._1),
        domainParameters = x._2._1,
        organisationParameters = Some(x._2._2._1._2),
        systemParameters = Some(x._2._2._2._1),
        testServiceParameters = x._2._2._2._2,
        predefinedVariables = None,
        settings = Some(TypedActorConfiguration.fromSettings(Some(locale)))
      )
    }
  }

  /**
   * Sends the required data on preliminary steps
   */
  def configure(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
      val systemId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
      val actorId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR_ID).toLong
      getSessionConfigurationData(systemId, actorId, onlySimple = false, i18nManager.resolveLanguage(request)).flatMap { config =>
        testbedClient.configure(sessionId, config, None).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  private def provideInputInternal(sessionId: String, request: RequestWithAttributes[AnyContent], isAdmin: Boolean): Future[Result] = {
    val paramMap = ParameterExtractor.paramMap(request)
    val files = ParameterExtractor.extractFiles(request)
    var response: Result = null
    // Check for viruses in the uploaded file(s)
    if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(_._2.file))) {
      response = ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.common.providedFileVirusFound"))
    }
    if (response == null) {
      val inputs = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.INPUTS)
      val step   = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.TEST_STEP)
      val userInputs = JsonUtil.parseJsUserInputs(inputs)
      // Set files to inputs.
      userInputs.foreach { userInput =>
        if (userInput.getValue == null && userInput.counter.exists(counter => files.contains(s"file_${userInput.getId}_$counter"))) {
          val fileInfo = files(s"file_${userInput.getId}_${userInput.counter.get}")
          userInput.setValue(MimeUtil.getFileAsDataURL(fileInfo.file, fileInfo.contentType.orNull))
          userInput.setFileName(Path.of(fileInfo.name).getFileName.toString)
        }
      }
      testbedClient.provideInput(sessionId, step, Some(userInputs), isAdmin).flatMap { _ =>
        // Delete the test interaction entry.
        testResultManager.deleteTestInteractionsWrapper(sessionId, Some(step)).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    } else {
      Future.successful(response)
    }
  }

  /**
   * Sends inputs to the TestbedService
   */
  def provideInput(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
      provideInputInternal(sessionId, request, isAdmin = false)
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Sends inputs to the TestbedService as an administrator
   */
  def provideInputAdmin(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canExecuteTestSession(request, sessionId, requireAdmin = true).flatMap { _ =>
      provideInputInternal(sessionId, request, isAdmin = true)
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Starts the preliminary phase if test case description has one
   */
  def initiatePreliminary(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
      testbedClient.initiatePreliminary(sessionId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  private def callSessionStartTrigger(sessionId: String): Future[Unit] = {
    testResultManager.getCommunityIdForTestSession(sessionId).map { ids =>
      if (ids.isDefined && ids.get._2.isDefined) {
        triggerHelper.publishTriggerEvent(new TestSessionStartedEvent(ids.get._2.get, ids.get._1))
      }
    }
  }

  /**
   * Starts the test case
   */
  def start(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    if (Configurations.PREPARE_FOR_SHUTDOWN) {
      Future.successful {
        authorizationManager.markRequestAsAuthorized(request)
        ResponseConstructor.constructErrorResponse(ErrorCodes.PREPARING_FOR_SHUTDOWN, I18nMessage("error.testBed.preparingForShutdown"))
      }
    } else {
      authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
        callSessionStartTrigger(sessionId).flatMap { _ =>
          testbedClient.start(sessionId).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  /**
   * Stops the test case
   */
  def stop(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
      testExecutionManager.endSession(sessionId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  /**
   * Stops the selected test sessions. Each one must be a session the user can also stop individually.
   */
  def stopSessions(): Action[AnyContent] = authorizedAction.async { request =>
    val sessionIds = JsonUtil.parseStringArray(ParameterExtractor.requiredBodyParameter(request, ParameterNames.SESSION_IDS)).distinct
    Future.sequence(sessionIds.map(authorizationManager.canExecuteTestSession(request, _))).flatMap { _ =>
      testExecutionManager.endSessions(sessionIds).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def stopAll(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageAnyTestSession(request).flatMap { _ =>
      actorSystem.eventStream.publish(TerminateAllSessionsEvent(None, None, None))
      testExecutionManager.endAllRunningSessions().map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def stopAllCommunitySessions(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      actorSystem.eventStream.publish(TerminateAllSessionsEvent(Some(communityId), None, None))
      testExecutionManager.endRunningSessionsForCommunity(communityId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def stopAllOrganisationSessions(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisation(request, organisationId).flatMap { _ =>
      actorSystem.eventStream.publish(TerminateAllSessionsEvent(None, Some(organisationId), None))
      testExecutionManager.endRunningSessionsForOrganisation(organisationId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  /**
   * Restarts the test case with same preliminary data
   */
  def restart(sessionId:String): Action[AnyContent] = authorizedAction.async { request =>
    if (Configurations.PREPARE_FOR_SHUTDOWN) {
      Future.successful {
        authorizationManager.markRequestAsAuthorized(request)
        ResponseConstructor.constructErrorResponse(ErrorCodes.PREPARING_FOR_SHUTDOWN, I18nMessage("error.testBed.preparingForShutdown"))
      }
    } else {
      authorizationManager.canExecuteTestSession(request, sessionId).flatMap { _ =>
        callSessionStartTrigger(sessionId).flatMap { _ =>
          testbedClient.restart(sessionId).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    }
  }

  def startHeadlessTestSessions(): Action[AnyContent] = authorizedAction.async { request =>
    if (Configurations.PREPARE_FOR_SHUTDOWN) {
      Future.successful {
        authorizationManager.markRequestAsAuthorized(request)
        ResponseConstructor.constructErrorResponse(ErrorCodes.PREPARING_FOR_SHUTDOWN, I18nMessage("error.testBed.preparingForShutdown"))
      }
    } else {
      val testCaseIds = ParameterExtractor.optionalLongListBodyParameter(request, ParameterNames.TEST_CASE_IDS)
      val specId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SPECIFICATION_ID).toLong
      val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
      val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
      val forceSequentialExecution = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SEQUENTIAL).getOrElse("false").toBoolean
      if (testCaseIds.isDefined && testCaseIds.get.nonEmpty) {
        authorizationManager.canExecuteTestCases(request, testCaseIds.get, specId, systemId, actorId).flatMap { _ =>
          actorManager.getById(actorId).flatMap { actor =>
            if (actor.exists(_.archived)) {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.testCase.archived")))
            } else {
              testExecutionManager.startHeadlessTestSessions(testCaseIds.get, systemId, actorId, None, None, forceSequentialExecution, None, i18nManager.resolveLanguage(request)).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
            }
          }
        }
      } else {
        Future.successful {
          authorizationManager.markRequestAsAuthorized(request)
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  private def serializeTestResultComments(comments: Option[TestResultComments]): Result = {
    if (comments.isDefined) {
      ResponseConstructor.constructJsonResponse(JsonUtil.jsTestResultComments(comments.get).toString())
    } else {
      ResponseConstructor.constructEmptyResponse
    }
  }

  def getTestSessionComments(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      testExecutionManager.getTestSessionComments(sessionId).map { comments =>
        serializeTestResultComments(comments)
      }
    }
  }

  def updateTestSessionUserComment(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateTestSessionUserComment(request, sessionId).flatMap { _ =>
      val comment = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMENT).map(HtmlUtil.sanitizeMinimalEditorContent)
      testExecutionManager.updateTestSessionUserComment(sessionId, comment).map { comments =>
        serializeTestResultComments(comments)
      }
    }
  }

  def updateTestSessionAdminComment(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestSession(request, sessionId, requireAdmin = true, requireOwnTestSessionIfNotAdmin = true).flatMap { _ =>
      val comment = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMENT).map(HtmlUtil.sanitizeMinimalEditorContent)
      val forcedResult = ParameterExtractor.optionalBodyParameter(request, ParameterNames.RESULT).map(TestResultType.fromValue)
      val forcedOutputMessage = ParameterExtractor.optionalBodyParameter(request, ParameterNames.OUTPUT)
      val userCommentAllowed = ParameterExtractor.optionalBodyParameter(request, ParameterNames.ALLOWED).forall(_.toBoolean)
      testExecutionManager.updateTestSessionAdminComment(sessionId, comment, forcedResult, forcedOutputMessage, userCommentAllowed).map { comments =>
        serializeTestResultComments(comments)
      }
    }
  }

  def setTestSessionFlag(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    val flagId = ParameterExtractor.optionalBodyParameter(request, ParameterNames.FLAG_ID).map(_.toLong)
    authorizationManager.canSetTestSessionFlag(request, sessionId, flagId).flatMap { _ =>
      testResultManager.setTestSessionFlag(sessionId, flagId).flatMap { changes =>
        // Conformance statement results may have been re-linked to a different session.
        conformanceManager.fireConformanceStatementCompletionTriggersForChanges(changes).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

}
