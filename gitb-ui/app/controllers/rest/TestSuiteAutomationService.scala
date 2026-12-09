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

package controllers.rest

import config.Configurations
import controllers.rest.BaseAutomationService.{EndpointSignature, PostEndpoint}
import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, RequestWithAttributes, ResponseConstructor}
import exceptions.{ErrorCodes, UserException}
import managers.ratelimit.RateLimitManager
import managers.{AuthorizationManager, I18nManager, RemoteArchiveFetcher, SpecificationManager, TestSuiteManager}
import models.TestCaseDeploymentAction
import models.automation.{Base64ArchiveSource, TestSuiteArchiveSource, TestSuiteDeployRequest, UriArchiveSource}
import org.apache.commons.io.FileUtils
import org.apache.commons.lang3.StringUtils
import play.api.mvc._
import utils.{ClamAVClient, JsonUtil, RepositoryUtils}

import java.io.File
import java.nio.file.Files
import java.util.Base64
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

@Singleton
class TestSuiteAutomationService @Inject() (authorizedAction: AuthorizedAction,
                                            cc: ControllerComponents,
                                            authorizationManager: AuthorizationManager,
                                            repositoryUtils: RepositoryUtils,
                                            specificationManager: SpecificationManager,
                                            rateLimitManager: RateLimitManager,
                                            testSuiteManager: TestSuiteManager,
                                            remoteArchiveFetcher: RemoteArchiveFetcher,
                                            i18nManager: I18nManager)
                                           (implicit ec: ExecutionContext) extends BaseAutomationService(cc, rateLimitManager) {

  /**
   * The language in which to report the validation findings, as requested through the optional 'locale' query
   * parameter (the default language otherwise).
   */
  private def validationLanguage(request: Request[AnyContent]): String = {
    i18nManager.resolveReportLanguage(ParameterExtractor.optionalQueryParameter(request, ParameterNames.LOCALE))
  }

  /**
   * Scan the given archive for viruses if virus scanning is enabled.
   *
   * @return A bad request result if the scan found the archive to be infected, [[None]] otherwise (including when scanning is disabled).
   */
  private def scanForVirus(testSuiteArchive: File): Option[Result] = {
    var response: Option[Result] = None
    if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
      val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
      Using.resource(Files.newInputStream(testSuiteArchive.toPath)) { stream =>
        val scanResult = virusScanner.scan(stream)
        if (!ClamAVClient.isCleanReply(scanResult)) {
          response = Some(ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, "Test suite failed virus scan."))
        }
      }
    }
    response
  }

  private def deployInternal(input: TestSuiteDeployRequest, testSuiteArchive: File, request: Request[AnyContent]): Future[Result] = {
    val communityKey = ParameterExtractor.extractApiKeyHeader(request).get
    specificationManager.getSpecificationInfoByApiKeys(input.specification, communityKey).flatMap { ids =>
      var response: Result = null
      if (input.specification.isEmpty && !input.sharedTestSuite) {
        response = ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "A specification API key was expected.")
      } else if (input.specification.isDefined && (ids.isEmpty || ids.get._2.isEmpty)) {
        response = ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "No specification could be identified based on the provided API keys.")
      } else if (input.specification.isEmpty && ids.isEmpty) {
        response = ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "No domain could be identified based on the provided API key.")
      }
      if (response == null) {
        scanForVirus(testSuiteArchive) match {
          case Some(virusResponse) => Future.successful(virusResponse)
          case None =>
            specificationManager.containsArchivedSpecification(ids.get._2).flatMap { archivedTarget =>
              if (archivedTarget) {
                Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.API_SPECIFICATION_ARCHIVED, "Test suites cannot be deployed to an archived specification."))
              } else {
                testSuiteManager.deployTestSuiteFromApi(ids.get._1, ids.get._2, input, testSuiteArchive, validationLanguage(request)).map { result =>
                  ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteDeployInfo(result, input.showIdentifiers).toString)
                }.recover {
                  case e: UserException => ResponseConstructor.constructBadRequestResponse(e.errorCode, e.message)
                }
              }
            }
        }
      } else {
        Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Specification could not be determined from provided API keys."))
      }
    }
  }

  private def validateInternal(testSuiteArchive: File, request: Request[AnyContent]): Future[Result] = {
    scanForVirus(testSuiteArchive) match {
      case Some(virusResponse) => Future.successful(virusResponse)
      case None =>
        testSuiteManager.validateTestSuiteArchive(testSuiteArchive, validationLanguage(request)).map { report =>
          ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteValidationInfo(report).toString)
        }
    }
  }

  private def handleDeployMultipart(request: RequestWithAttributes[AnyContent], signature: EndpointSignature, sharedTestSuite: Boolean) = {
    (for {
      _ <- authorizationManager.canManageTestSuitesThroughAutomationApi(request)
      rateResult <- checkRateLimit(request, signature)
      result <- {
        rateResult match {
          case Some(errorResponse) => Future.successful(errorResponse)
          case None =>
            val params = Some(request.body.asMultipartFormData.get.dataParts)
            val defaultReplaceTestHistory = ParameterExtractor.optionalBodyParameter(params, "replaceTestHistory").map(_.toBoolean)
            val defaultUpdateSpecification = ParameterExtractor.optionalBodyParameter(params, "updateSpecification").map(_.toBoolean)
            val showIdentifiers = ParameterExtractor.optionalBodyParameter(params, "showIdentifiers").forall(_.toBoolean)
            val testCaseActions = mutable.HashMap[String, TestCaseDeploymentAction]()
            // Set update specification flags.
            ParameterExtractor.optionalArrayBodyParameter(params, "testCaseWithSpecificationUpdate").getOrElse(List.empty).foreach { identifier =>
              if (StringUtils.isNotBlank(identifier)) {
                testCaseActions.put(identifier, new TestCaseDeploymentAction(identifier, Some(true), defaultReplaceTestHistory))
              }
            }
            ParameterExtractor.optionalArrayBodyParameter(params, "testCaseWithoutSpecificationUpdate").getOrElse(List.empty).foreach { identifier =>
              if (StringUtils.isNotBlank(identifier)) {
                val testCase = testCaseActions.getOrElseUpdate(identifier, new TestCaseDeploymentAction(identifier, Some(false), defaultReplaceTestHistory))
                testCase.updateDefinition = Some(false)
              }
            }
            // Set replace test history flags.
            ParameterExtractor.optionalArrayBodyParameter(params, "testCaseWithTestHistoryReplacement").getOrElse(List.empty).foreach { identifier =>
              if (StringUtils.isNotBlank(identifier)) {
                val testCase = testCaseActions.getOrElseUpdate(identifier, new TestCaseDeploymentAction(identifier, defaultUpdateSpecification, Some(true)))
                testCase.resetTestHistory = Some(true)
              }
            }
            ParameterExtractor.optionalArrayBodyParameter(params, "testCaseWithoutTestHistoryReplacement").getOrElse(List.empty).foreach { identifier =>
              if (StringUtils.isNotBlank(identifier)) {
                val testCase = testCaseActions.getOrElseUpdate(identifier, new TestCaseDeploymentAction(identifier, defaultUpdateSpecification, Some(false)))
                testCase.resetTestHistory = Some(false)
              }
            }
            val specification = if (sharedTestSuite) {
              None
            } else {
              Some(ParameterExtractor.requiredBodyParameter(params, "specification"))
            }
            val input = TestSuiteDeployRequest(
              specification,
              ParameterExtractor.optionalBodyParameter(params, "ignoreWarnings").getOrElse("false").toBoolean,
              defaultReplaceTestHistory,
              defaultUpdateSpecification,
              testCaseActions,
              sharedTestSuite,
              showIdentifiers
            )
            val uploadedFile = request.body.asMultipartFormData.get.file("testSuite")
            if (uploadedFile.isDefined) {
              deployInternal(input, uploadedFile.get.ref, request)
            } else {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Test suite archive was not provided. Expected a file part named 'testSuite'."))
            }
        }
      }
    } yield result)
      .recover {
        handleException(_)
      }
      .andThen { _ =>
        if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
  }

  private def handleDeployJson(request: RequestWithAttributes[AnyContent], signature: EndpointSignature, sharedTestSuite: Boolean) = {
    processAsJson(request, signature, () => authorizationManager.canManageTestSuitesThroughAutomationApi(request), { body =>
      val (deployRequest, archiveSource) = JsonUtil.parseJsTestSuiteDeployRequest(body, sharedTestSuite)
      archiveSource match {
        case Base64ArchiveSource(base64) =>
          val testSuiteFile = repositoryUtils.newTestSuiteUploadFile().toPath
          Files.write(testSuiteFile, Base64.getDecoder.decode(base64))
          deployInternal(deployRequest, testSuiteFile.toFile, request).andThen { _ =>
            FileUtils.deleteQuietly(testSuiteFile.toFile.getParentFile)
          }
        case UriArchiveSource(uri) =>
          remoteArchiveFetcher.fetchToTempFile(uri).flatMap { tempFile =>
            deployInternal(deployRequest, tempFile, request).andThen { _ =>
              FileUtils.deleteQuietly(tempFile.getParentFile)
            }
          }
      }
    })
  }

  private def handleDeploy(request: RequestWithAttributes[AnyContent], signature: EndpointSignature, sharedTestSuite: Boolean): Future[Result] = {
    if (request.body.asMultipartFormData.isDefined) {
      handleDeployMultipart(request, signature, sharedTestSuite)
    } else {
      handleDeployJson(request, signature, sharedTestSuite)
    }
  }

  def deploy: Action[AnyContent] = authorizedAction.async { request =>
    handleDeploy(request, PostEndpoint("/testsuite/deploy"), sharedTestSuite = false)
  }

  def deployShared: Action[AnyContent] = authorizedAction.async { request =>
    handleDeploy(request, PostEndpoint("/testsuite/deployShared"), sharedTestSuite = true)
  }

  private def handleValidateMultipart(request: RequestWithAttributes[AnyContent], signature: EndpointSignature) = {
    (for {
      _ <- authorizationManager.canValidateTestSuitesThroughAutomationApi(request)
      rateResult <- checkRateLimit(request, signature)
      result <- {
        rateResult match {
          case Some(errorResponse) => Future.successful(errorResponse)
          case None =>
            val uploadedFile = request.body.asMultipartFormData.get.file("testSuite")
            if (uploadedFile.isDefined) {
              validateInternal(uploadedFile.get.ref, request)
            } else {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Test suite archive was not provided. Expected a file part named 'testSuite'."))
            }
        }
      }
    } yield result)
      .recover {
        handleException(_)
      }
      .andThen { _ =>
        if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
  }

  private def handleValidateJson(request: RequestWithAttributes[AnyContent], signature: EndpointSignature) = {
    processAsJson(request, signature, () => authorizationManager.canValidateTestSuitesThroughAutomationApi(request), { body =>
      val archiveSource: TestSuiteArchiveSource = JsonUtil.parseJsTestSuiteValidateRequest(body)
      archiveSource match {
        case Base64ArchiveSource(base64) =>
          val testSuiteFile = repositoryUtils.newTestSuiteUploadFile().toPath
          Files.write(testSuiteFile, Base64.getDecoder.decode(base64))
          validateInternal(testSuiteFile.toFile, request).andThen { _ =>
            FileUtils.deleteQuietly(testSuiteFile.toFile.getParentFile)
          }
        case UriArchiveSource(uri) =>
          remoteArchiveFetcher.fetchToTempFile(uri).flatMap { tempFile =>
            validateInternal(tempFile, request).andThen { _ =>
              FileUtils.deleteQuietly(tempFile.getParentFile)
            }
          }
      }
    })
  }

  def validate: Action[AnyContent] = authorizedAction.async { request =>
    val signature = PostEndpoint("/testsuite/validate")
    if (request.body.asMultipartFormData.isDefined) {
      handleValidateMultipart(request, signature)
    } else {
      handleValidateJson(request, signature)
    }
  }

  private def handleUndeploy(request: RequestWithAttributes[AnyContent], signature: EndpointSignature, sharedTestSuite: Boolean): Future[Result] = {
    processAsJson(request, signature, () => authorizationManager.canManageTestSuitesThroughAutomationApi(request), { body =>
        val communityKey = ParameterExtractor.extractApiKeyHeader(request).get
        val input = JsonUtil.parseJsTestSuiteUndeployRequest(body, sharedTestSuite)
        testSuiteManager.getTestSuiteInfoByApiKeys(communityKey, input.specification, input.testSuite).flatMap { testSuiteInfo =>
          if (testSuiteInfo.isDefined) {
            if (sharedTestSuite && !testSuiteInfo.get._3) {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "The identified test suite is not defined as being shared. Removal was skipped."))
            } else if (!sharedTestSuite && testSuiteInfo.get._3) {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "The identified test suite is defined as being shared. Removal was skipped."))
            } else {
              testSuiteManager.undeployTestSuiteWrapper(testSuiteInfo.get._1).flatMap { _ =>
                Future.successful(ResponseConstructor.constructEmptyResponse)
              }
            }
          } else {
            Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Test suite could not be determined from the provided API keys."))
          }
        }
      }
    )
  }

  def undeploy: Action[AnyContent] = authorizedAction.async { request =>
    handleUndeploy(request, PostEndpoint("/testsuite/undeploy"), sharedTestSuite = false)
  }

  def undeployShared: Action[AnyContent] = authorizedAction.async { request =>
    handleUndeploy(request, PostEndpoint("/testsuite/undeployShared"), sharedTestSuite = true)
  }

  def linkShared: Action[AnyContent] = authorizedAction.async { request =>
    processAsJson(request, PostEndpoint("/testsuite/linkShared"), () => authorizationManager.canManageTestSuitesThroughAutomationApi(request), { body =>
        val communityKey = ParameterExtractor.extractApiKeyHeader(request).get
        val input = JsonUtil.parseJsTestSuiteLinkRequest(body)
        testSuiteManager.getTestSuiteInfoByApiKeys(communityKey, None, input.testSuite).flatMap { testSuiteInfo =>
          if (testSuiteInfo.isDefined) {
            if (input.specifications.nonEmpty) {
              testSuiteManager.linkSharedTestSuiteFromApi(testSuiteInfo.get._1, testSuiteInfo.get._2, input).map { result =>
                ResponseConstructor.constructJsonResponse(JsonUtil.jsTestSuiteLinkResponseSpecifications(result).toString)
              }.recover {
                case e: UserException => ResponseConstructor.constructBadRequestResponse(e.errorCode, e.message)
              }
            } else {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "At least one target specification must be provided."))
            }
          } else {
            Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Test suite could not be determined from the provided API keys."))
          }
        }
      }
    )
  }

  def unlinkShared: Action[AnyContent] = authorizedAction.async { request =>
    processAsJson(request, PostEndpoint("/testsuite/unlinkShared"), () => authorizationManager.canManageTestSuitesThroughAutomationApi(request), { body =>
        val communityKey = ParameterExtractor.extractApiKeyHeader(request).get
        val input = JsonUtil.parseJsTestSuiteUnlinkRequest(body)
        testSuiteManager.getTestSuiteInfoByApiKeys(communityKey, None, input.testSuite).flatMap { testSuiteInfo =>
          if (testSuiteInfo.isDefined) {
            if (input.specifications.nonEmpty) {
              testSuiteManager.unlinkSharedTestSuiteFromApi(testSuiteInfo.get._1, testSuiteInfo.get._2, input).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
            } else {
              Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "At least one target specification must be provided."))
            }
          } else {
            Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, "Test suite could not be determined from the provided API keys."))
          }
        }
      }
    )
  }
}
