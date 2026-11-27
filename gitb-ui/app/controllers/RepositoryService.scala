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

import com.gitb.tbs.TestStepStatus
import com.gitb.utils.{TranslationBundles, XMLDateTimeUtils, XMLUtils}
import com.gitb.xml.export.Export
import config.Configurations
import controllers.dto.ExportDemoCertificateInfo
import controllers.util.ParameterExtractor.requiredBodyParameter
import controllers.util._
import exceptions.{ErrorCodes, InvalidRequestException, ServiceCallException, UnauthorizedAccessException}
import jakarta.xml.bind.JAXBElement
import managers._
import managers.export._
import models.Enums.ReportType.ReportType
import models.Enums.{ImportItemChoice, ImportItemType, OverviewLevelType, ReportType}
import models._
import org.apache.commons.codec.net.URLCodec
import org.apache.commons.io.FileUtils
import org.apache.commons.lang3.StringUtils
import org.slf4j.LoggerFactory
import play.api.libs.json.Json
import play.api.mvc._
import utils._

import java.io._
import java.nio.file.{Files, Path, Paths}
import java.util.UUID
import javax.inject.Inject
import javax.xml.namespace.QName
import javax.xml.transform.stream.StreamSource
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.jdk.CollectionConverters.CollectionHasAsScala
import scala.util.Using

class RepositoryService @Inject() (authorizedAction: AuthorizedAction,
                                   cc: ControllerComponents,
                                   communityManager: CommunityManager,
                                   systemManager: SystemManager,
                                   testCaseManager: TestCaseManager,
                                   testSuiteManager: TestSuiteManager,
                                   reportManager: ReportManager,
                                   testResultManager: TestResultManager,
                                   conformanceManager: ConformanceManager,
                                   authorizationManager: AuthorizationManager,
                                   communityLabelManager: CommunityLabelManager,
                                   exportManager: ExportManager,
                                   importPreviewManager: ImportPreviewManager,
                                   importCompleteManager: ImportCompleteManager,
                                   repositoryUtils: RepositoryUtils,
                                   systemConfigurationManager: SystemConfigurationManager,
                                   serverEventManager: ServerEventManager,
                                   i18nManager: I18nManager)
                                  (implicit ec: ExecutionContext) extends AbstractController(cc) {

	private final val logger = LoggerFactory.getLogger(classOf[RepositoryService])
	private final val codec = new URLCodec()
  private final val EXPORT_QNAME:QName = new QName("http://www.gitb.com/export/v1/", "export")

	def getTestSuiteResource(locationKey: String, filePath:String): Action[AnyContent] = authorizedAction.async { request =>
    // Location key is either a test case ID (e.g. '123') or a test case ID prefixed by a test suite string identifier [TEST_SUITE_IDENTIFIER]|123.
    authorizationManager.canViewTestSuiteResource(request, locationKey).flatMap { _ =>
      var testSuiteIdentifier: Option[String] = None
      var testIdentifier: Option[String] = None
      val locationKeyToUse = codec.decode(locationKey)
      val locationSeparatorIndex = locationKeyToUse.lastIndexOf('|')
      if (locationSeparatorIndex != -1) {
        testSuiteIdentifier = Some(locationKeyToUse.substring(0, locationSeparatorIndex))
        testIdentifier = Some(locationKeyToUse.substring(locationSeparatorIndex+1))
      } else {
        testIdentifier = Some(locationKeyToUse)
      }
      val testCaseId = testIdentifier.get.toLong
      val testSuiteLookup = if (testSuiteIdentifier.isEmpty) {
        // Consider test suite of test case.
        testSuiteManager.getTestSuiteOfTestCase(testCaseId).map(Some(_))
      } else {
        // Find test suite in specification or domain.
        testCaseManager.getSpecificationsOfTestCases(List(testCaseId)).flatMap { specificationsOfTestCase =>
          testCaseManager.getDomainOfTestCase(testCaseId).flatMap { domainId =>
            repositoryUtils.findTestSuiteByIdentifier(testSuiteIdentifier.get, domainId, specificationsOfTestCase.headOption)
          }
        }
      }
      testSuiteLookup.map { testSuite =>
        if (testSuite.isDefined && codec.decode(filePath).startsWith(TranslationBundles.RESERVED_PREFIX)) {
          serveReservedTestSuiteResource(testSuite.get, codec.decode(filePath))
        } else if (testSuite.isEmpty) {
          NotFound("Resource not found")
        } else {
          repositoryUtils.lookupTestSuiteResource(testSuite.get.domain, testSuite.get, codec.decode(filePath)).map { path =>
            if (logger.isDebugEnabled) {
              logger.debug("Reading test resource [{}] definition from the file [{}]", codec.decode(filePath), path)
            }
            Ok.sendFile(path.toFile, inline = true)
          }.getOrElse(NotFound("Resource not found"))
        }
      }
    }
	}

  /**
   * Serve the reserved resources requested by the test engine (see TranslationBundles):
   * - "_gitb/testsuite": the test suite's definition.
   * - "_gitb/translations/[locale]/[path]": the texts of a translation bundle resolved for a locale (properties format).
   * - "_gitb/localised/[locale]/[path]": the variant of a file that best matches a locale.
   */
  private def serveReservedTestSuiteResource(testSuite: TestSuites, path: String): Result = {
    def parseLocalePath(prefix: String): Option[(String, String)] = {
      val remainder = path.substring(prefix.length)
      val separatorIndex = remainder.indexOf('/')
      if (separatorIndex > 0 && separatorIndex < remainder.length - 1) Some((remainder.substring(0, separatorIndex), remainder.substring(separatorIndex + 1))) else None
    }
    def readResource(resourcePath: String): java.util.Optional[Array[Byte]] = {
      repositoryUtils.lookupTestSuiteResource(testSuite.domain, testSuite, resourcePath) match {
        case Some(file) if Files.isRegularFile(file) => java.util.Optional.of(Files.readAllBytes(file))
        case _ => java.util.Optional.empty[Array[Byte]]()
      }
    }
    if (path == TranslationBundles.RESERVED_TEST_SUITE) {
      repositoryUtils.lookupTestSuiteDefinition(testSuite.domain, testSuite).map { definition =>
        Ok.sendFile(definition.toFile, inline = true)
      }.getOrElse(NotFound("Resource not found"))
    } else if (path.startsWith(TranslationBundles.RESERVED_TRANSLATIONS)) {
      parseLocalePath(TranslationBundles.RESERVED_TRANSLATIONS).flatMap { case (locale, bundlePath) =>
        val texts = TranslationBundles.load(bundlePath, locale, (resourcePath: String) => readResource(resourcePath))
        if (texts.isPresent) Some(Ok(TranslationBundles.serialise(texts.get)).as("text/plain; charset=utf-8")) else None
      }.getOrElse(NotFound("Resource not found"))
    } else if (path.startsWith(TranslationBundles.RESERVED_LOCALISED)) {
      parseLocalePath(TranslationBundles.RESERVED_LOCALISED).flatMap { case (locale, filePath) =>
        TranslationBundles.localisedPaths(filePath, locale).asScala
          .flatMap(candidate => repositoryUtils.lookupTestSuiteResource(testSuite.domain, testSuite, candidate))
          .find(file => Files.isRegularFile(file))
          .map(file => Ok.sendFile(file.toFile, inline = true))
      }.getOrElse(NotFound("Resource not found"))
    } else {
      NotFound("Resource not found")
    }
  }

  def healthCheck(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestSuiteResource(request, "test").map { _ =>
      Ok("OK")
    }
  }

  def getTestResult(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestSession(request, sessionId, requireAdmin = false, requireOwnTestSessionIfNotAdmin = false).flatMap { _ =>
      getTestResultInternal(sessionId, isAdmin = false, i18nManager.resolveLanguage(request))
    }
  }

  def getTestResultAdmin(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestSession(request, sessionId, requireAdmin = true, requireOwnTestSessionIfNotAdmin = false).flatMap { _ =>
      getTestResultInternal(sessionId, isAdmin = true, i18nManager.resolveLanguage(request))
    }
  }

  private def getTestResultInternal(sessionId: String, isAdmin: Boolean, language: String): Future[Result] = {
    testResultManager.getTestResult(sessionId, Some(language)).flatMap { result =>
      if (result.isDefined) {
        // Load also logs.
        testResultManager.getTestSessionLog(sessionId, isExpected = true).flatMap { logContents =>
          // Load also pending interactions.
          val adminInteractions = if (isAdmin) None else Some(false)
          testResultManager.getTestInteractions(sessionId, adminInteractions).map { pendingInteractions =>
            // Serialise.
            val json = JsonUtil.jsTestResultReport(result.get, None, withOutputMessage = true, logContents, Some(pendingInteractions)).toString()
            ResponseConstructor.constructJsonResponse(json)
          }
        }
      } else {
        Future.successful {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getPendingTestSessionInteractionsAdmin(session: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestSession(request, session, requireAdmin = true, requireOwnTestSessionIfNotAdmin = false).flatMap { _ =>
      testResultManager.getTestInteractions(session, None).map { results =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTestInteractions(results).toString())
      }
    }
  }

  def getPendingTestSessionInteractions(session: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestSession(request, session, requireAdmin = false, requireOwnTestSessionIfNotAdmin = true).flatMap { _ =>
      testResultManager.getTestInteractions(session, Some(false)).map { results =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTestInteractions(results).toString())
      }
    }
  }

  private def getTestSessionData(sessionFolderInfo: SessionFolderInfo, dataId: String): Option[Path] = {
    var sessionDataFolder = repositoryUtils.getPathForTestSessionData(sessionFolderInfo, tempData = false)
    var dataFile = Path.of(sessionDataFolder.toString, dataId)
    if (!Files.exists(dataFile)) {
      sessionDataFolder = repositoryUtils.getPathForTestSessionData(sessionFolderInfo, tempData = true)
      dataFile = Path.of(sessionDataFolder.toString, dataId)
      if (!Files.exists(dataFile)) {
        None
      } else {
        Some(dataFile)
      }
    } else {
      Some(dataFile)
    }
  }

  def getTestSessionResultMinimal(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      testResultManager.getTestResultMinimal(sessionId).map {
        case Some(result) => ResponseConstructor.constructStringResponse(JsonUtil.jsTestResultMinimal(result).toString())
        case None => ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def getTestSessionLog(sessionId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      testResultManager.getTestSessionLog(sessionId, isExpected = true).map { logContents =>
        if (logContents.isDefined) {
          ResponseConstructor.constructStringResponse(JsonUtil.jsStringArray(logContents.get).toString())
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getTestStepReportDataAsDataUrl(sessionId: String, dataId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      repositoryUtils.getPathForTestSession(sessionId, isExpected = true).map { sessionFolderInfo =>
        try {
          val dataFile = getTestSessionData(sessionFolderInfo, dataId)
          if (dataFile.isEmpty) {
            NotFound
          } else {
            val requestedMimeType = request.headers.get(ACCEPT)
            val detectedMimeType = Option(MimeUtil.getMimeType(dataFile.get))
            var mimeTypeToUse: Option[String] = None
            var dataUrl: Option[String] = None
            if (requestedMimeType.isEmpty || requestedMimeType.get.contains("*")) {
              mimeTypeToUse = detectedMimeType
              dataUrl = Some(MimeUtil.getFileAsDataURL(dataFile.get.toFile, mimeTypeToUse.getOrElse("application/octet-stream")))
            } else {
              mimeTypeToUse = requestedMimeType
              if (MimeUtil.isImageType(requestedMimeType.get) && detectedMimeType.exists(_.equals("text/plain"))) {
                // This is an image stored as a base64-encoded string.
                dataUrl = Some(MimeUtil.base64AsDataURL(Files.readString(dataFile.get), requestedMimeType.get))
              } else {
                dataUrl = Some(MimeUtil.getFileAsDataURL(dataFile.get.toFile, requestedMimeType.get))
              }
            }
            ResponseConstructor.constructJsonResponse(JsonUtil.jsFileReference(dataUrl.get, mimeTypeToUse.getOrElse("application/octet-stream")).toString())
          }
        } finally {
          if (sessionFolderInfo.archived) {
            FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
          }
        }
      }
    }
  }

  def getTestStepReportData(sessionId: String, dataId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      repositoryUtils.getPathForTestSession(sessionId, isExpected = true).map { sessionFolderInfo =>
        val dataFile = getTestSessionData(sessionFolderInfo, dataId)
        if (dataFile.isEmpty) {
          NotFound
        } else {
          var mimeTypeToUse = request.headers.get(ACCEPT)
          if (mimeTypeToUse.isEmpty || mimeTypeToUse.get.contains("*")) {
            mimeTypeToUse = Option(MimeUtil.getMimeType(dataFile.get))
          }
          val extension = MimeUtil.getExtensionFromMimeType(mimeTypeToUse.orNull)
          Ok.sendFile(
            content = dataFile.get.toFile,
            fileName = _ => Some(dataId+extension),
            onClose = () => {
              if (sessionFolderInfo.archived) {
                FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
              }
            }
          ).as(mimeTypeToUse.getOrElse("application/octet-stream"))
        }
      }
    }
  }

  def getTestStepReport(sessionId: String, reportPath: String): Action[AnyContent] = authorizedAction.async { request =>
//    34888315-6781-4d74-a677-8f9001a02cb8/4.xml
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      repositoryUtils.getPathForTestSessionWrapper(sessionId, isExpected = true).flatMap { sessionFolderInfo =>
        Future.successful {
          var path = reportPath
            .replace("__SQS__", "[")
            .replace("__SQE__", "]")

          if (path.startsWith(sessionId)) {
            // Backwards compatibility.
            val pathParts = StringUtils.split(codec.decode(path), "/")
            path = pathParts(1)
          }
          path = codec.decode(path)
          val file = new File(sessionFolderInfo.path.toFile, path)

          if (file.exists()) {
            //read file into a string
            val bytes  = Files.readAllBytes(Paths.get(file.getAbsolutePath))
            val string = new String(bytes)

            //convert string in xml format into its object representation
            val step = XMLUtils.unmarshal(classOf[TestStepStatus], new StreamSource(new StringReader(string)))

            //serialize report inside the object into json
            ResponseConstructor.constructJsonResponse(JacksonUtil.serializeTestReport(step.getReport))
          } else {
            NotFound
          }
        }.andThen { _ =>
          if (sessionFolderInfo.archived) {
            FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
          }
        }
      }
    }
	}

  def exportTestStepReport(sessionId: String, stepReportPath: String): Action[AnyContent] = authorizedAction.async { request =>
    //    34888315-6781-4d74-a677-8f9001a02cb8/4.xml
    val contentType = request.headers.get("Accept").getOrElse(Constants.MimeTypeXML)
    val suffix = if (contentType == Constants.MimeTypePDF) ".pdf" else ".xml"
    val reportPath = getReportTempFile(suffix)
    val language = reportLanguageFromQuery(request)
    authorizationManager.canViewTestResultForSession(request, sessionId).flatMap { _ =>
      var path: String = if (stepReportPath.startsWith(sessionId)) {
        // Backwards compatibility.
        val pathParts = StringUtils.split(codec.decode(stepReportPath), "/")
        pathParts(1)
      } else {
        stepReportPath
      }
      path = codec.decode(path)
      reportManager.generateTestStepReport(reportPath, sessionId, path, contentType, ParameterExtractor.extractOptionalUserId(request), language).map(sendReportFile)
    }.recover {
      case e: Exception =>
        if (Files.exists(reportPath)) {
          FileUtils.deleteQuietly(reportPath.toFile)
        }
        throw e
    }
  }

  /**
   * The language in which to produce a report, as requested (optional 'locale' parameter) in the query string of the request.
   */
  private def reportLanguageFromQuery(request: Request[AnyContent]): String = {
    i18nManager.resolveReportLanguage(ParameterExtractor.optionalQueryParameter(request, ParameterNames.LOCALE))
  }

  /**
   * The language in which to produce a report, as requested (optional 'locale' parameter) in the body of the request.
   */
  private def reportLanguageFromBody(request: Request[AnyContent]): String = {
    i18nManager.resolveReportLanguage(ParameterExtractor.optionalBodyParameter(ParameterExtractor.paramMap(request), ParameterNames.LOCALE))
  }

  private def reportLanguageFromBody(paramMap: Option[Map[String, Seq[String]]]): String = {
    i18nManager.resolveReportLanguage(ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.LOCALE))
  }

  private def sendReportFile(reportFile: ReportFileInfo): Result = {
    Ok.sendFile(
      content = reportFile.file.toFile,
      fileName = _ => Some(reportFile.fileName),
      onClose = () => {
        FileUtils.deleteQuietly(reportFile.file.toFile)
      }
    )
  }

  private def sendReportFile(reportFile: Option[ReportFileInfo]): Result = {
    reportFile match {
      case Some(reportFile) => sendReportFile(reportFile)
      case None => NotFound
    }
  }

  def exportTestCaseReport(): Action[AnyContent] = authorizedAction.async { request =>
    val session = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SESSION_ID)
    val contentType = request.headers.get(Constants.AcceptHeader).getOrElse(Constants.MimeTypeXML)
    val suffix = if (contentType == Constants.MimeTypePDF) ".pdf" else ".xml"
    val reportPath = getReportTempFile(suffix)
    val language = reportLanguageFromQuery(request)
    authorizationManager.canViewTestResultForSession(request, session).flatMap { userInfo =>
      authorizationManager.isTestBedOrCommunityAdmin(userInfo).flatMap { adminView =>
        reportManager.generateTestCaseReport(reportPath, session, contentType, None, ParameterExtractor.extractOptionalUserId(request), adminView, language).map(sendReportFile)
      }
    }.recover {
      case e: Exception =>
        if (Files.exists(reportPath)) {
          FileUtils.deleteQuietly(reportPath.toFile)
        }
        throw e
    }
  }

  private def exportConformanceOverviewCertificateInternal(generate: Path => Future[ReportFileInfo]): Future[Result] = {
    val reportPath = getReportTempFile(".pdf")
    generate(reportPath)
      .map(sendReportFile)
      .recover {
        case e: UnauthorizedAccessException =>
          FileUtils.deleteQuietly(reportPath.toFile)
          throw e
        case e: Exception =>
          FileUtils.deleteQuietly(reportPath.toFile)
          logger.warn("Error while generating conformance certificate preview", e)
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.report.previewFailed"))
    }
  }

  def exportOwnConformanceOverviewCertificateReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewOwnConformanceCertificateReport(request, systemId, snapshotId).flatMap { _ =>
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val groupId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.GROUP_ID)
      val specificationId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SPECIFICATION_ID)
      val language = reportLanguageFromBody(request)
      exportConformanceOverviewCertificateInternal(reportPath =>
        reportManager.generateOwnConformanceOverviewCertificate(reportPath, systemId, domainId, groupId, specificationId, snapshotId, language)
      )
    }
  }

  def exportConformanceOverviewCertificateReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canViewConformanceCertificateReport(request, communityId, snapshotId).flatMap { _ =>
      val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val groupId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.GROUP_ID)
      val specificationId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SPECIFICATION_ID)
      val jsSettings = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SETTINGS)
      val settings = jsSettings.map(JsonUtil.parseJsConformanceOverviewCertificateWithMessages(_, communityId))
      val language = reportLanguageFromBody(request)
      exportConformanceOverviewCertificateInternal(reportPath =>
        reportManager.generateConformanceOverviewCertificate(reportPath, settings, systemId, domainId, groupId, specificationId, communityId, snapshotId, language)
      )
    }
  }

  def exportConformanceOverviewReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewConformanceStatementReport(request, systemId, snapshotId).flatMap { _ =>
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val groupId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.GROUP_ID)
      val specificationId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SPECIFICATION_ID)

      val reportPath = getReportTempFile(".pdf")
      val task = for {
        communityId <- {
          if (snapshotId.isDefined) {
            conformanceManager.getConformanceSnapshot(snapshotId.get).map(_.community)
          } else {
            systemManager.getCommunityIdOfSystem(systemId)
          }
        }
        result <- reportManager.generateConformanceOverviewReport(reportPath, systemId, domainId, groupId, specificationId, communityId, snapshotId, reportLanguageFromBody(request)).map(sendReportFile)
      } yield result
      task.recover {
        case e: Exception =>
          FileUtils.deleteQuietly(reportPath.toFile)
          throw e
      }
    }
  }

  def exportOwnConformanceOverviewReportInXML(): Action[AnyContent] = authorizedAction.async { request =>
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    for {
      _ <- {
        if (snapshotId.isDefined) {
          authorizationManager.canViewSystemInSnapshot(request, systemId, snapshotId.get)
        } else {
          authorizationManager.canViewSystem(request, systemId)
        }
      }
      result <- {
        val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
        val groupId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.GROUP_ID)
        val specificationId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SPECIFICATION_ID)
        systemManager.getCommunityIdOfSystem(systemId).flatMap { communityId =>
          val reportPath = getReportTempFile(".pdf")
          reportManager.generateConformanceOverviewReportInXML(reportPath, systemId, domainId, groupId, specificationId, communityId, snapshotId, reportLanguageFromBody(request))
            .map(sendReportFile)
            .recover {
              case e: Exception =>
                FileUtils.deleteQuietly(reportPath.toFile)
                throw e
            }
        }
      }
    } yield result
  }

  def exportConformanceOverviewReportInXML(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
      val domainId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val groupId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.GROUP_ID)
      val specificationId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SPECIFICATION_ID)
      val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
      val reportPath = getReportTempFile(".pdf")
      reportManager.generateConformanceOverviewReportInXML(reportPath, systemId, domainId, groupId, specificationId, communityId, snapshotId, reportLanguageFromBody(request)).map(sendReportFile)
        .recover {
          case e: Exception =>
            FileUtils.deleteQuietly(reportPath.toFile)
            throw e
        }
    }
  }

  def exportOwnConformanceStatementReportInXML(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewConformanceStatementReport(request, systemId, snapshotId).flatMap { _ =>
      val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
      val withTestSteps = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TESTS).getOrElse(false)
      systemManager.getCommunityIdOfSystem(systemId).flatMap { communityId =>
        val reportPath = getReportTempFile(".pdf")
        reportManager.generateConformanceStatementReportInXML(reportPath, withTestSteps, actorId, systemId, communityId, snapshotId, reportLanguageFromBody(request))
          .map(sendReportFile)
          .recover {
            case e: Exception =>
              FileUtils.deleteQuietly(reportPath.toFile)
              throw e
          }
      }
    }
  }

  def exportConformanceStatementReportInXML(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val withTestSteps = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TESTS).getOrElse(false)
      val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
      val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
      val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
      val reportPath = getReportTempFile(".xml")
      reportManager.generateConformanceStatementReportInXML(reportPath, withTestSteps, actorId, systemId, communityId, snapshotId, reportLanguageFromBody(request))
        .map(sendReportFile)
        .recover {
          case e: Exception =>
            FileUtils.deleteQuietly(reportPath.toFile)
            throw e
      }
    }
  }

  def exportConformanceStatementReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    for {
      _ <- authorizationManager.canViewConformanceStatementReport(request, systemId, snapshotId)
      labels <- communityLabelManager.getLabelsByUserId(ParameterExtractor.extractUserId(request), reportLanguageFromBody(request))
      communityId <- {
        if (snapshotId.isDefined) {
          conformanceManager.getConformanceSnapshot(snapshotId.get).map(_.community)
        } else {
          systemManager.getCommunityIdOfSystem(systemId)
        }
      }
      result <- {
        val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
        val includeTests = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TESTS).toBoolean
        val reportPath = getReportTempFile(".pdf")
        reportManager.generateConformanceStatementReport(reportPath, includeTests, actorId, systemId, labels, communityId, snapshotId, reportLanguageFromBody(request))
          .map(sendReportFile)
          .recover {
            case e: Exception =>
              FileUtils.deleteQuietly(reportPath.toFile)
              throw e
          }
      }
    } yield result
  }

  def exportConformanceStatementDocumentationReport(): Action[AnyContent] = authorizedAction.async { request =>
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
    authorizationManager.canViewConformanceStatementReport(request, systemId).flatMap { _ =>
      systemManager.getCommunityIdOfSystem(systemId).flatMap { communityId =>
        val reportPath = getReportTempFile(".pdf")
        reportManager.generateConformanceStatementDocumentationReport(reportPath, actorId, systemId, communityId, reportLanguageFromBody(request))
          .map(sendReportFile)
          .recover {
            case e: Exception =>
              FileUtils.deleteQuietly(reportPath.toFile)
              throw e
          }
      }
    }
  }

  private def exportConformanceCertificateInternal(generate: Path => Future[ReportFileInfo]): Future[Result] = {
    val reportPath = getReportTempFile(".pdf")
    generate(reportPath)
      .map(sendReportFile)
      .recover {
        case e: Exception =>
          FileUtils.deleteQuietly(reportPath.toFile)
          throw e
      }
  }

  def exportDemoConformanceOverviewCertificateReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoCertificateReport(communityId, request, ReportType.ConformanceOverviewCertificate , exportInfo => {
      val certificateSettings = JsonUtil.parseJsConformanceOverviewCertificateWithMessages(exportInfo.jsSettings, communityId)
      val reportIdentifier = ParameterExtractor.optionalLongBodyParameter(exportInfo.paramMap, ParameterNames.ID)
      val reportLevel = OverviewLevelType.withName(ParameterExtractor.requiredBodyParameter(exportInfo.paramMap, ParameterNames.LEVEL))
      // The texts provided with their translations are presented in the language of the demo report.
      val language = reportLanguageFromBody(exportInfo.paramMap)
      val translations = JsonUtil.parseJsConformanceOverviewCertificateTranslations(ParameterExtractor.optionalBodyParameter(exportInfo.paramMap, ParameterNames.TRANSLATIONS)).fold(
        error => throw InvalidRequestException(ErrorCodes.INVALID_REQUEST, I18nMessage(error)),
        identity
      )
      for {
        keystore <- {
          // Get the keystore (if needed) to use for the signature
          if (certificateSettings.settings.includeSignature) {
            communityManager.getCommunityKeystore(communityId, decryptKeys = true)
          } else {
            Future.successful(None)
          }
        }
        settingsToUse <- {
          if (!exportInfo.reportSettings.customPdfs) {
            // Get the message (if needed) for the specific level
            val customMessage = certificateSettings.messageToUse(reportLevel, reportIdentifier)
            val messageTranslations = customMessage.flatMap { message =>
              val index = certificateSettings.messages.toList.indexWhere(_ eq message)
              translations.messages.lift(index)
            }.getOrElse(Map.empty)
            val texts = DataTranslationManager.CertificateTexts(
              translations.settings.get(DataTranslationManager.FieldTitle).flatMap(_.get(language)),
              messageTranslations.get(DataTranslationManager.FieldMessage).flatMap(_.get(language))
            )
            Future.successful {
              val info = certificateSettings.settings.toConformanceCertificateInfo(customMessage, keystore)
              Some(info.copy(title = texts.titleFor(info.title), message = texts.messageFor(info.message)))
            }
          } else {
            Future.successful(None)
          }
        }
        _ <- reportManager.generateDemoConformanceOverviewCertificate(exportInfo.reportPath, exportInfo.reportSettings, exportInfo.stylesheetPath, settingsToUse, communityId, reportLevel, language)
      } yield ()
    })
  }

  def exportOwnConformanceCertificateReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
    authorizationManager.canViewOwnConformanceCertificateReport(request, systemId, snapshotId).flatMap { _ =>
      val language = reportLanguageFromBody(request)
      exportConformanceCertificateInternal(reportPath =>
        reportManager.generateOwnConformanceCertificate(reportPath, actorId, systemId, snapshotId, language)
      )
    }
  }

  def exportConformanceCertificateReport(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val systemId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SYSTEM_ID).toLong
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    val actorId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ACTOR_ID).toLong
    for {
      _ <- authorizationManager.canViewConformanceCertificateReport(request, communityId, snapshotId)
      settings <- {
        val jsSettings = ParameterExtractor.optionalBodyParameter(request, ParameterNames.SETTINGS)
        jsSettings.map(x => {
          val parsedSettings = JsonUtil.parseJsConformanceCertificateSettings(x, communityId)
          if (parsedSettings.includeSignature) {
            communityManager.getCommunityKeystore(communityId, decryptKeys = true).map { keystore =>
              Some(parsedSettings.toConformanceCertificateInfo(keystore))
            }
          } else {
            Future.successful {
              Some(parsedSettings.toConformanceCertificateInfo(None))
            }
          }
        }).getOrElse(Future.successful(None))
      }
      language = reportLanguageFromBody(request)
      result <- exportConformanceCertificateInternal(reportPath =>
        reportManager.generateConformanceCertificate(reportPath, settings, actorId, systemId, communityId, snapshotId, language)
      )
    } yield result
  }

  private def exportDemoCertificateReport(communityId: Long, request: RequestWithAttributes[AnyContent], reportType: ReportType, reportGenerator: ExportDemoCertificateInfo => Future[Unit]): Future[Result] = {
    val reportPath = getReportTempFile(".pdf")
    val task = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      reportSettings <- Future.successful(ParameterExtractor.extractCommunityReportSettings(paramMap, communityId))
      jsSettings <- Future.successful(ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SETTINGS))
      _ <- authorizationManager.canPreviewConformanceCertificateReport(request, communityId)
      stylesheetInfo <- {
        var result: Option[Result] = None
        var stylesheetFile: Option[Path] = None
        if (reportSettings.customPdfs) {
          if (reportSettings.customPdfsWithCustomXml) {
            val stylesheetInfo = ParameterExtractor.extractReportStylesheet(request)
            if (stylesheetInfo._2.isEmpty) {
              if (stylesheetInfo._1.isDefined) {
                // Stylesheet provided as part of the request
                stylesheetFile = Some(stylesheetInfo._1.get.toPath)
              } else {
                // Already existing stylesheet
                stylesheetFile = repositoryUtils.getCommunityReportStylesheet(communityId, reportType)
              }
            } else {
              result = stylesheetInfo._2
            }
          }
        }
        Future.successful((result, stylesheetFile))
      }
      result <- {
        if (stylesheetInfo._1.isEmpty) {
          reportGenerator.apply(ExportDemoCertificateInfo(reportSettings, stylesheetInfo._2, jsSettings, reportPath, paramMap)).flatMap { _ =>
            communityLabelManager.getLabels(communityId, reportLanguageFromBody(paramMap)).map { labels =>
              val ctx = reportManager.getDemoReportNameContext(labels, reportLanguageFromBody(paramMap))
              Ok.sendFile(
                content = reportPath.toFile,
                fileName = _ => Some(reportManager.resolveReportFileName(reportType, reportSettings.fileNameExpression, ctx, "pdf")),
                onClose = () => {
                  FileUtils.deleteQuietly(reportPath.toFile)
                }
              )
            }
          }
        } else {
          Future.successful(stylesheetInfo._1.get)
        }
      }
    } yield result
    task.recover {
      case e: ServiceCallException => handleDemoReportServiceError(e, reportPath)
      case e: Exception => handleDemoReportGeneralError(e, reportPath)
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
    }
  }

  def exportDemoConformanceCertificateReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoCertificateReport(communityId, request, ReportType.ConformanceStatementCertificate, exportInfo => {
      val certificateSettings = JsonUtil.parseJsConformanceCertificateSettings(exportInfo.jsSettings, communityId)
      // The texts provided with their translations are presented in the language of the demo report.
      val language = reportLanguageFromBody(exportInfo.paramMap)
      val translations = JsonUtil.parseJsConformanceCertificateTranslations(ParameterExtractor.optionalBodyParameter(exportInfo.paramMap, ParameterNames.TRANSLATIONS)).fold(
        error => throw InvalidRequestException(ErrorCodes.INVALID_REQUEST, I18nMessage(error)),
        identity
      )
      val texts = DataTranslationManager.CertificateTexts(translations.get(DataTranslationManager.FieldTitle).flatMap(_.get(language)), translations.get(DataTranslationManager.FieldMessage).flatMap(_.get(language)))
      for {
        keystore <- {
          if (certificateSettings.includeSignature) {
            communityManager.getCommunityKeystore(communityId, decryptKeys = true)
          } else {
            Future.successful(None)
          }
        }
        settingsToUse <- {
          if (!exportInfo.reportSettings.customPdfs) {
            Future.successful {
              val info = certificateSettings.toConformanceCertificateInfo(keystore)
              Some(info.copy(title = texts.titleFor(info.title), message = texts.messageFor(info.message)))
            }
          } else {
            Future.successful(None)
          }
        }
        _ <- reportManager.generateDemoConformanceCertificate(exportInfo.reportPath, exportInfo.reportSettings, exportInfo.stylesheetPath, settingsToUse, communityId, language)
      } yield ()
    })
  }

  def exportDemoTestStepReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReport(request, communityId, ReportType.TestStepReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val settings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
      reportManager.generateDemoTestStepReport(reportPath, settings, xsltPath, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoTestStepReportInXML(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReportInXML(request, communityId, ReportType.TestStepReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      reportManager.generateDemoTestStepReportInXML(reportPath, xsltPath, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoTestCaseReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReport(request, communityId, ReportType.TestCaseReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val settings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
      reportManager.generateDemoTestCaseReport(reportPath, settings, xsltPath, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoTestCaseReportInXML(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReportInXML(request, communityId, ReportType.TestCaseReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      reportManager.generateDemoTestCaseReportInXML(reportPath, xsltPath, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceOverviewReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReport(request, communityId, ReportType.ConformanceOverviewReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val level = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.LEVEL).map(OverviewLevelType.withName).getOrElse(OverviewLevelType.OrganisationLevel)
      val settings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
      reportManager.generateDemoConformanceOverviewReport(reportPath, settings, xsltPath, communityId, level, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceOverviewReportInXML(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReportInXML(request, communityId, ReportType.ConformanceOverviewReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val level = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.LEVEL).map(OverviewLevelType.withName).getOrElse(OverviewLevelType.OrganisationLevel)
      reportManager.generateDemoConformanceOverviewReportInXML(reportPath, xsltPath, communityId, level, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceStatementReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReport(request, communityId, ReportType.ConformanceStatementReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val settings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
      val withTestSteps = ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.TESTS).getOrElse(false)
      reportManager.generateDemoConformanceStatementReport(reportPath, settings, xsltPath, withTestSteps, communityId, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceStatementReportInXML(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReportInXML(request, communityId, ReportType.ConformanceStatementReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val withTestSteps = ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.TESTS).getOrElse(false)
      reportManager.generateDemoConformanceStatementReportInXML(reportPath, xsltPath, withTestSteps, communityId, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceStatementDocumentationReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReport(request, communityId, ReportType.ConformanceStatementDocumentationReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val reportSettings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
      val jsSettings = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SETTINGS)
      val settings = JsonUtil.parseJsConformanceStatementDocumentationReportSettings(jsSettings, communityId)
      reportManager.generateDemoConformanceStatementDocumentationReport(reportPath, reportSettings, xsltPath, settings, communityId, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoConformanceStatementDocumentationReportInXML(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoReportInXML(request, communityId, ReportType.ConformanceStatementDocumentationReport, (reportPath: Path, xsltPath: Option[Path], paramMap: Option[Map[String, Seq[String]]]) => {
      val jsSettings = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SETTINGS)
      val settings = JsonUtil.parseJsConformanceStatementDocumentationReportSettings(jsSettings, communityId)
      reportManager.generateDemoConformanceStatementDocumentationReportInXML(reportPath, xsltPath, settings, communityId, reportLanguageFromBody(paramMap)).map(_ => ())
    })
  }

  def exportDemoTestCaseDocumentationReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoDocumentationReport(communityId, request, ReportType.TestCaseDocumentationReport, (reportPath, reportSettings, language) => {
      reportManager.generateDemoTestCaseDocumentationReport(reportPath, communityId, reportSettings, language)
    })
  }

  def exportDemoTestSuiteDocumentationReport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    exportDemoDocumentationReport(communityId, request, ReportType.TestSuiteDocumentationReport, (reportPath, reportSettings, language) => {
      reportManager.generateDemoTestSuiteDocumentationReport(reportPath, communityId, reportSettings, language)
    })
  }

  /**
   * Generic handler for demo/preview PDF-only report types that have no stylesheet or external
   * service configuration option (only a naming expression and, optionally, a signature setting).
   */
  private def exportDemoDocumentationReport(communityId: Long, request: RequestWithAttributes[AnyContent], reportType: ReportType, generator: (Path, CommunityReportSettings, String) => Future[Unit]): Future[Result] = {
    val reportPath = getReportTempFile(".pdf")
    val task = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      _ <- authorizationManager.canManageCommunity(request, communityId)
      reportSettings <- Future.successful(ParameterExtractor.extractCommunityReportSettings(paramMap, communityId))
      language = reportLanguageFromBody(paramMap)
      _ <- generator(reportPath, reportSettings, language)
      labels <- communityLabelManager.getLabels(communityId, language)
    } yield {
      val ctx = reportManager.getDemoReportNameContext(labels, language)
      Ok.sendFile(
        content = reportPath.toFile,
        fileName = _ => Some(reportManager.resolveReportFileName(reportType, reportSettings.fileNameExpression, ctx, "pdf")),
        onClose = () => {
          FileUtils.deleteQuietly(reportPath.toFile)
        }
      )
    }
    task.recover {
      case e: Exception => handleDemoReportGeneralError(e, reportPath)
    }
  }

  private def exportDemoReport(request: RequestWithAttributes[AnyContent], communityId: Long, reportType: ReportType, handler: (Path, Option[Path], Option[Map[String, Seq[String]]]) => Future[Unit]): Future[Result] = {
    val reportPath = getReportTempFile(".pdf")
    val task = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      _ <- authorizationManager.canManageCommunity(request, communityId)
      stylesheetInfo <- {
        val settings = ParameterExtractor.extractCommunityReportSettings(paramMap, communityId)
        var stylesheetToUse: Option[Path] = None
        var resultToReturn: Option[Result] = None
        val useStyleSheet = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.USE_STYLE_SHEET).toBoolean
        if (useStyleSheet && settings.customPdfsWithCustomXml) {
          val stylesheetInfo = ParameterExtractor.extractReportStylesheet(request)
          if (stylesheetInfo._2.isEmpty) {
            if (stylesheetInfo._1.isDefined) {
              // Stylesheet provided as part of the request
              stylesheetToUse = Some(stylesheetInfo._1.get.toPath)
            } else {
              // Already existing stylesheet
              stylesheetToUse = repositoryUtils.getCommunityReportStylesheet(communityId, reportType)
            }
          } else {
            resultToReturn = stylesheetInfo._2
          }
        }
        Future.successful((resultToReturn, stylesheetToUse))
      }
      result <- {
        if (stylesheetInfo._1.isEmpty) {
          handler.apply(reportPath, stylesheetInfo._2, paramMap).flatMap { _ =>
            val fileNameOverride = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.FILE_NAME_EXPRESSION)
            communityLabelManager.getLabels(communityId, reportLanguageFromBody(paramMap)).map { labels =>
              val ctx = reportManager.getDemoReportNameContext(labels, reportLanguageFromBody(paramMap))
              Ok.sendFile(
                content = reportPath.toFile,
                fileName = _ => Some(reportManager.resolveReportFileName(reportType, fileNameOverride, ctx, "pdf")),
                onClose = () => {
                  FileUtils.deleteQuietly(reportPath.toFile)
                }
              )
            }
          }
        } else {
          Future.successful(stylesheetInfo._1.get)
        }
      }
    } yield result
    task.recover {
      case e: ServiceCallException => handleDemoReportServiceError(e, reportPath)
      case e: Exception => handleDemoReportGeneralError(e, reportPath)
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
    }
  }

  private def handleDemoReportServiceError(e: ServiceCallException, reportPath: Path): Result = {
    FileUtils.deleteQuietly(reportPath.toFile)
    logger.warn("Error while generating PDF report", e)
    val json = if (e.cause.isDefined) {
      JsonUtil.jsErrorMessages(reportManager.extractFailureDetails(e), "text/plain")
    } else if (e.responseBody.exists(StringUtils.isNotBlank)) {
      JsonUtil.jsErrorMessages(List(e.responseBody.get), e.responseContentType.getOrElse("text/plain"))
    } else {
      JsonUtil.jsErrorMessages(List(e.message), "text/plain")
    }
    ResponseConstructor.constructJsonResponse(json.toString())
  }

  private def handleDemoReportGeneralError(e: Exception, reportPath: Path): Result = {
    FileUtils.deleteQuietly(reportPath.toFile)
    logger.warn("Error while generating PDF report", e)
    ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.report.previewFailed"))
  }

  private def exportDemoReportInXML(request: RequestWithAttributes[AnyContent], communityId: Long, reportType: ReportType, handler: (Path, Option[Path], Option[Map[String, Seq[String]]]) => Future[Unit]): Future[Result] = {
    val reportPath = getReportTempFile(".xml")
    val task = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      _ <- authorizationManager.canManageCommunity(request, communityId)
      stylesheetInfo <- {
        val enabled = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.ENABLE).toBoolean
        var stylesheetToUse: Option[Path] = None
        var resultToReturn: Option[Result] = None
        if (enabled) {
          val stylesheetInfo = ParameterExtractor.extractReportStylesheet(request)
          if (stylesheetInfo._2.isEmpty) {
            if (stylesheetInfo._1.isDefined) {
              // Stylesheet provided as part of the request
              stylesheetToUse = Some(stylesheetInfo._1.get.toPath)
            } else {
              // Already existing stylesheet
              stylesheetToUse = repositoryUtils.getCommunityReportStylesheet(communityId, reportType)
            }
          } else {
            resultToReturn = stylesheetInfo._2
          }
        }
        Future.successful {
          (resultToReturn, stylesheetToUse)
        }
      }
      result <- {
        if (stylesheetInfo._1.isEmpty) {
          handler.apply(reportPath, stylesheetInfo._2, paramMap).flatMap { _ =>
            val fileNameOverride = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.FILE_NAME_EXPRESSION)
            communityLabelManager.getLabels(communityId, reportLanguageFromBody(paramMap)).map { labels =>
              val ctx = reportManager.getDemoReportNameContext(labels, reportLanguageFromBody(paramMap))
              Ok.sendFile(
                content = reportPath.toFile,
                fileName = _ => Some(reportManager.resolveReportFileName(reportType, fileNameOverride, ctx, "xml")),
                onClose = () => {
                  FileUtils.deleteQuietly(reportPath.toFile)
                }
              )
            }
          }
        } else {
          Future.successful(stylesheetInfo._1.get)
        }
      }
    } yield result
    task.recover {
      case e: Exception =>
        FileUtils.deleteQuietly(reportPath.toFile)
        logger.warn("Error while generating XML report", e)
        ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.report.previewFailed"))
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
    }
  }

  def loadReportSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val reportType = ReportType.apply(ParameterExtractor.requiredQueryParameter(request, ParameterNames.TYPE).toShort)
      reportManager.getReportSettings(communityId, reportType).map { settings =>
        val styleSheetExists = repositoryUtils.getCommunityReportStylesheet(communityId, reportType).isDefined
        ResponseConstructor.constructJsonResponse(JsonUtil.jsReportSettings(settings, styleSheetExists).toString)
      }
    }
  }

  def getReportStylesheet(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).map { _ =>
      val reportType = ReportType.apply(ParameterExtractor.requiredQueryParameter(request, ParameterNames.TYPE).toShort)
      val stylesheet = repositoryUtils.getCommunityReportStylesheet(communityId, reportType)
      if (stylesheet.isDefined) {
        Ok.sendFile(
          content = stylesheet.get.toFile,
          fileName = _ => Some("stylesheet.xslt")
        )
      } else {
        NotFound
      }
    }
  }

  def updateConformanceCertificateSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    handleUpdateCertificateSettings(communityId, request, (reportSettings, stylesheet, jsSettings, jsTranslations) => {
      val certificateSettings = JsonUtil.parseJsConformanceCertificateSettings(jsSettings, communityId)
      val translations = JsonUtil.parseJsConformanceCertificateTranslations(jsTranslations).fold(
        error => throw InvalidRequestException(ErrorCodes.INVALID_REQUEST, I18nMessage(error)),
        identity
      )
      reportManager.updateConformanceCertificateSettings(certificateSettings, reportSettings, stylesheet, translations)
    })
  }

  def updateConformanceOverviewCertificateSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    handleUpdateCertificateSettings(communityId, request, (reportSettings, stylesheet, jsSettings, jsTranslations) => {
      val certificateSettings = JsonUtil.parseJsConformanceOverviewCertificateWithMessages(jsSettings, communityId)
      val translations = JsonUtil.parseJsConformanceOverviewCertificateTranslations(jsTranslations).fold(
        error => throw InvalidRequestException(ErrorCodes.INVALID_REQUEST, I18nMessage(error)),
        identity
      )
      reportManager.updateConformanceOverviewCertificateSettings(certificateSettings, reportSettings, stylesheet, translations)
    })
  }

  def updateConformanceStatementDocumentationReportSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    handleUpdateCertificateSettings(communityId, request, (reportSettings, stylesheet, jsSettings, _) => {
      val settings = JsonUtil.parseJsConformanceStatementDocumentationReportSettings(jsSettings, communityId)
      reportManager.updateConformanceStatementDocumentationReportSettings(settings, reportSettings, stylesheet).map { result =>
        serverEventManager.publishCommunityUpdate(communityId, Json.obj("statementDocumentationReportEnabled" -> settings.enabled))
        result
      }
    })
  }

  private def handleUpdateCertificateSettings(communityId: Long, request: RequestWithAttributes[AnyContent], certificateSettingsHandler: (CommunityReportSettings, Option[Option[Path]], String, Option[String]) => Future[Unit]): Future[Result] = {
    val task = for {
      _ <- authorizationManager.canUpdateConformanceCertificateSettings(request, communityId)
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      reportSettings <- Future.successful(ParameterExtractor.extractCommunityReportSettings(paramMap, communityId))
      stylesheetInfo <- {
        var result: Option[Result] = None
        var stylesheetFile: Option[Option[Path]] = None
        if (reportSettings.customPdfsWithCustomXml) {
          val stylesheetInfo = ParameterExtractor.extractReportStylesheet(request)
          result = stylesheetInfo._2
          if (result.isEmpty) {
            if (stylesheetInfo._1.isDefined) {
              stylesheetFile = Some(stylesheetInfo._1.map(_.toPath))
            }
          }
        } else {
          // Delete stylesheet.
          stylesheetFile = Some(None)
        }
        Future.successful{
          (result, stylesheetFile)
        }
      }
      result <- {
        if (stylesheetInfo._1.isEmpty) {
          val jsSettings = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SETTINGS)
          val jsTranslations = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)
          certificateSettingsHandler.apply(reportSettings, stylesheetInfo._2, jsSettings, jsTranslations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        } else {
          Future.successful(stylesheetInfo._1.get)
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
    }
  }

  def updateReportSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val task = for {
      _ <- authorizationManager.canManageCommunity(request, communityId)
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      reportSettings <- Future.successful(ParameterExtractor.extractCommunityReportSettings(paramMap, communityId))
      stylesheetInfo <- {
        val useStyleSheet = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.USE_STYLE_SHEET).toBoolean
        var stylesheetFile: Option[Option[Path]] = None
        var result: Option[Result] = None
        if (useStyleSheet) {
          val stylesheetInfo = ParameterExtractor.extractReportStylesheet(request)
          result = stylesheetInfo._2
          if (result.isEmpty) {
            if (stylesheetInfo._1.isDefined) {
              stylesheetFile = Some(stylesheetInfo._1.map(_.toPath))
            }
          }
        } else {
          // Delete stylesheet
          stylesheetFile = Some(None)
        }
        Future.successful {
          (result, stylesheetFile)
        }
      }
      result <- {
        if (stylesheetInfo._1.isEmpty) {
          reportManager.updateReportSettings(reportSettings, stylesheetInfo._2).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        } else {
          Future.successful(stylesheetInfo._1.get)
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) {
        request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
      }
    }
  }

	def getTestCaseDefinition(testId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestCase(request, testId).flatMap { _ =>
      val testCaseId = testId.toLong
      testCaseManager.getTestCaseDefinitionInfo(testCaseId).flatMap { info =>
        if (info.isDefined) {
          testCaseManager.getDomainOfTestCase(testCaseId).map { domainId =>
            repositoryUtils.lookupTestCaseDefinition(domainId, info.get.path).map { path =>
              if (logger.isDebugEnabled) {
                logger.debug("Reading test case [{}] definition from the file [{}]", testId, path)
              }
              // Let the engine know whether it needs the test suite's definition (suite-level translation bundles).
              Ok.sendFile(path.toFile, inline = true)
                .withHeaders(TranslationBundles.SUITE_TRANSLATIONS_HEADER -> info.get.testSuiteHasTranslations.toString)
            }.getOrElse(NotFound)
          }
        } else {
          Future.successful(NotFound)
        }
      }
    }
	}

  def exportTestCaseDocumentationReport(testCaseId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestCase(request, testCaseId.toString).flatMap { _ =>
      testCaseManager.getTestCaseDocumentationByIds(List(testCaseId), Some(reportLanguageFromQuery(request))).map(_.get(testCaseId)).flatMap { documentation =>
        if (documentation.isDefined) {
          val userId = ParameterExtractor.extractUserId(request)
          val reportPath = getReportTempFile(".pdf")
          communityManager.getUserCommunityId(userId).flatMap { communityId =>
            reportManager.generateTestCaseDocumentationReport(reportPath, communityId, documentation.get, testCaseId, reportLanguageFromQuery(request)).map { reportInfo =>
              Ok.sendFile(
                content = reportInfo.file.toFile,
                fileName = _ => Some(reportInfo.fileName),
                onClose = () => {
                  FileUtils.deleteQuietly(reportPath.toFile)
                }
              )
            }
          }.recover {
            case e: Exception =>
              FileUtils.deleteQuietly(reportPath.toFile)
              throw e
          }
        } else {
          Future.successful(NotFound)
        }
      }
    }
  }

  def exportTestSuiteDocumentationReport(testSuiteId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewTestSuite(request, testSuiteId).flatMap { _ =>
      testSuiteManager.getTestSuiteDocumentationByIds(List(testSuiteId), Some(reportLanguageFromQuery(request))).map(_.get(testSuiteId)).flatMap { documentation =>
        if (documentation.isDefined) {
          val userId = ParameterExtractor.extractUserId(request)
          val reportPath = getReportTempFile(".pdf")
          communityManager.getUserCommunityId(userId).flatMap { communityId =>
            reportManager.generateTestSuiteDocumentationReport(reportPath, communityId, documentation.get, testSuiteId, reportLanguageFromQuery(request)).map { reportInfo =>
              Ok.sendFile(
                content = reportInfo.file.toFile,
                fileName = _ => Some(reportInfo.fileName),
                onClose = () => {
                  FileUtils.deleteQuietly(reportPath.toFile)
                }
              )
            }
          }.recover {
            case e: Exception =>
              FileUtils.deleteQuietly(reportPath.toFile)
              throw e
          }
        } else {
          Future.successful(NotFound)
        }
      }
    }
  }

  def searchTestCases(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllTestCases(request).flatMap { _ =>
      val domainIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.DOMAIN_IDS)
      val specificationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS)
      val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS)
      val actorIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.ACTOR_IDS)
      val testSuiteIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
      val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
      testCaseManager.searchTestCases(domainIds, specificationIds, groupIds, actorIds, testSuiteIds, language).map { testCases =>
        val json = JsonUtil.jsTestCasesList(testCases).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchTestCasesInDomain(): Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.DOMAIN_ID).toLong
    authorizationManager.canViewDomains(request, Some(List(domainId))).flatMap { _ =>
      val specificationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS)
      val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS)
      val actorIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.ACTOR_IDS)
      val testSuiteIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.TEST_SUITE_IDS)
      val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
      testCaseManager.searchTestCases(Some(List(domainId)), specificationIds, groupIds, actorIds, testSuiteIds, language).map { testCases =>
        val json = JsonUtil.jsTestCasesList(testCases).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def exportDomain(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      exportInternal(request, includeSettings = false, (exportSettings: ExportSettings) => {
        exportManager.exportDomain(domainId, exportSettings)
      })
    }
  }

  def exportDomainAndSettings(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      exportInternal(request, includeSettings = true, (exportSettings: ExportSettings) => {
        exportManager.exportDomain(domainId, exportSettings)
      })
    }
  }

  def exportCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      exportInternal(request, includeSettings = false, (exportSettings: ExportSettings) => {
        exportManager.exportCommunity(communityId, exportSettings)
      })
    }
  }

  def exportCommunityAndSettings(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      exportInternal(request, includeSettings = true, (exportSettings: ExportSettings) => {
        exportManager.exportCommunity(communityId, exportSettings)
      })
    }
  }

  def exportSystemSettings(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemConfigurationValues(request).flatMap { _ =>
      exportInternal(request, includeSettings = true, (exportSettings: ExportSettings) => {
        exportManager.exportSystemSettings(exportSettings)
      })
    }
  }

  def exportDeletions(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteAnyDomain(request).flatMap { _ =>
      exportInternal(request, includeSettings = false, (exportSettings: ExportSettings) => {
        exportManager.exportDeletions(exportSettings.communitiesToDelete.getOrElse(List.empty[String]), exportSettings.domainsToDelete.getOrElse(List.empty[String]))
      })
    }
  }

  private def exportInternal(request: Request[AnyContent], includeSettings: Boolean, fnExportData: ExportSettings => Future[Export]): Future[Result] = {
    // Get export settings to apply.
    val exportSettings = JsonUtil.parseJsExportSettings(requiredBodyParameter(request, ParameterNames.VALUES), includeSettings)
    fnExportData.apply(exportSettings).map { exportData =>
      exportData.setVersion(Configurations.mainVersionNumber())
      exportData.setTimestamp(XMLDateTimeUtils.getXMLGregorianCalendarDateTime)
      exportData.setDefaultLanguage(Configurations.LANGUAGE_SETTINGS.defaultLanguage)
      // Define temp file paths.
      val exportPathXml = getReportTempFile(".xml")
      val exportPathZip = getReportTempFile(".zip")
      try {
        // Serialise to temp XML file.
        Using.resource(Files.newOutputStream(exportPathXml)) { xmlOS =>
          XMLUtils.marshalToStream(new JAXBElement(EXPORT_QNAME, classOf[com.gitb.xml.export.Export], exportData), xmlOS)
          xmlOS.flush()
        }
        // Compress
        new ZipArchiver(exportPathXml, exportPathZip, exportSettings.encryptionKey.get.toCharArray).zip()
        // Send
        Ok.sendFile(
          content = exportPathZip.toFile,
          inline = false,
          fileName = _ => Some("data.zip"),
          onClose = () => FileUtils.deleteQuietly(exportPathZip.toFile)
        )
      } catch {
        case e:Exception =>
          FileUtils.deleteQuietly(exportPathZip.toFile)
          throw e
      } finally {
        FileUtils.deleteQuietly(exportPathXml.toFile)
      }
    }
  }

  private def processImport(request: Request[AnyContent], requireDomain: Boolean, requireCommunity: Boolean, requireSettings: Boolean, requireDeletions: Boolean, canImportSettings: Boolean, fnImportData: (Export, ImportSettings) => Future[List[ImportItem]]): Future[Result] = {
    // Get import settings.
    val paramMap = ParameterExtractor.paramMap(request)
    val files = ParameterExtractor.extractFiles(request)
    val importSettings = JsonUtil.parseJsImportSettings(ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SETTINGS))
    if (files.contains(ParameterNames.FILE)) {
      // Language settings in the data are assumed to be imported if they can be (the user may still skip them).
      importPreviewManager.prepareImportPreview(files(ParameterNames.FILE).file, importSettings, requireDomain, requireCommunity, requireSettings, requireDeletions, importsLanguageSettings = canImportSettings).flatMap { result =>
        if (result._1.isDefined) {
          // We have an error.
          Future.successful {
            ResponseConstructor.constructErrorResponse(result._1.get._1, result._1.get._2, Some("archive"))
          }
        } else {
          // All ok.
          fnImportData.apply(result._2.get, importSettings).map { importItems =>
            val json = JsonUtil.jsImportPreviewResult(result._3.get, importItems, result._5).toString()
            ResponseConstructor.constructJsonResponse(json)
          }.recover {
            case e:Exception =>
              logger.error("An unexpected error occurred while processing the provided archive.", e)
              // Delete the temporary file.
              if (result._4.isDefined) {
                FileUtils.deleteQuietly(result._4.get.toFile)
              }
              ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.import.archiveProcessingFailed"))
          }
        }
      }
    } else {
      Future.successful {
        ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.import.noArchive"))
      }
    }
  }

  def uploadSystemSettingsExport(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      processImport(request, requireDomain = false, requireCommunity = false, requireSettings = true, requireDeletions = false, canImportSettings = true, (exportData: Export, _: ImportSettings) => {
        importPreviewManager.previewSystemSettingsImport(exportData.getSettings).map { result =>
          List(result._1)
        }
      })
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def uploadDeletionsExport(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteAnyDomain(request).flatMap { _ =>
      processImport(request, requireDomain = false, requireCommunity = false, requireSettings = false, requireDeletions = true, canImportSettings = false, (exportData: Export, _: ImportSettings) => {
        importPreviewManager.previewDeletionsImport(exportData.getDeletions)
      })
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def uploadCommunityExportTestBedAdmin(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateCommunity(request).flatMap { _ =>
      uploadCommunityExportInternal(request, communityId, canDoAdminOperations = true)
    }
  }

  def uploadCommunityExportCommunityAdmin(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      uploadCommunityExportInternal(request, communityId, canDoAdminOperations = false)
    }
  }

  private def emptyForNegativeId(id: Long): Option[Long] = {
    if (id == -1) {
      None
    } else {
      Some(id)
    }
  }

  private def uploadCommunityExportInternal(request: Request[AnyContent], communityId: Long, canDoAdminOperations: Boolean): Future[Result] = {
    processImport(request, requireDomain = false, requireCommunity = true, requireSettings = false, requireDeletions = false, canImportSettings = canDoAdminOperations, (exportData: Export, settings: ImportSettings) => {
      importPreviewManager.previewCommunityImport(exportData, emptyForNegativeId(communityId), canDoAdminOperations, settings).map { result =>
        val items = new ListBuffer[ImportItem]()
        // First add domain.
        if (result._2.isDefined) {
          items += result._2.get
        }
        // Next add community.
        items += result._1.get
        // Finally add system settings.
        if (result._3.isDefined) {
          items += result._3.get
        }
        items.toList
      }
    }).andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def uploadDomainExportTestBedAdmin(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateDomain(request).flatMap { _ =>
      uploadDomainExportInternal(request, domainId, canDoAdminOperations = true)
    }
  }

  def uploadDomainExportCommunityAdmin(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      uploadDomainExportInternal(request, domainId, canDoAdminOperations = false)
    }
  }

  private def uploadDomainExportInternal(request: Request[AnyContent], domainId: Long, canDoAdminOperations: Boolean): Future[Result] = {
    processImport(request, requireDomain = true, requireCommunity = false, requireSettings = false, requireDeletions = false, canImportSettings = false, (exportData: Export, settings: ImportSettings) => {
      importPreviewManager.previewDomainImport(exportData.getDomains.getDomain.get(0), emptyForNegativeId(domainId), canDoAdminOperations, settings).map { result =>
        List(result)
      }
    }).andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  private def cancelImportInternal(request: Request[AnyContent]): Future[Result] = {
    Future.successful {
      val pendingImportId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.PENDING_ID)
      val pendingFolder = Paths.get(importPreviewManager.getPendingFolder().getAbsolutePath, pendingImportId)
      // Delete temporary folder (if exists)
      FileUtils.deleteQuietly(pendingFolder.toFile)
      ResponseConstructor.constructEmptyResponse
    }
  }

  def cancelDomainImport(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      cancelImportInternal(request)
    }
  }

  def cancelSystemSettingsImport(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      cancelImportInternal(request)
    }
  }

  def cancelCommunityImport(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      cancelImportInternal(request)
    }
  }

  private def importsLanguageSettings(items: List[ImportItem]): Boolean = {
    items.exists { item =>
      item.itemChoice.contains(ImportItemChoice.Proceed) && (
        (item.itemType == ImportItemType.SystemConfiguration && item.sourceKey.contains(models.Constants.LanguageSettings)) ||
          importsLanguageSettings(item.childrenItems.toList)
      )
    }
  }

  private def confirmImportInternal(request: Request[AnyContent], fnImportData: (Export, ImportSettings, List[ImportItem]) => Future[Unit]): Future[Result] = {
    val pendingImportId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.PENDING_ID)
    val pendingFolder = Paths.get(importPreviewManager.getPendingFolder().getAbsolutePath, pendingImportId)
    Future.successful {
      // Get XML file and deserialize.
      val xmlFile = importPreviewManager.getPendingImportFile(pendingFolder, pendingImportId)
      if (xmlFile.isDefined) {
        // We can skip XSD validation this time as the time was checked previously (at initial upload).
        val importSettings = JsonUtil.parseJsImportSettings(ParameterExtractor.requiredBodyParameter(request, ParameterNames.SETTINGS))
        importSettings.dataFilePath = Some(xmlFile.get.toPath)
        val importItems = JsonUtil.parseJsImportItems(ParameterExtractor.requiredBodyParameter(request, ParameterNames.ITEMS))
        // The data's texts are adapted to the default language of this instance unless its language settings are to be imported.
        val exportData: Export = importPreviewManager.readExportData(xmlFile.get.toPath, importsLanguageSettings = importsLanguageSettings(importItems))._1
        fnImportData.apply(exportData, importSettings, importItems).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      } else {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.import.unexpectedFailure"))
        }
      }
    }.flatten.andThen { _ =>
      FileUtils.deleteQuietly(pendingFolder.toFile)
    }
  }

  private def confirmDomainImportInternal(request: Request[AnyContent], domainId: Long, canAddOrDeleteDomain: Boolean): Future[Result] = {
    confirmImportInternal(request, (export: Export, importSettings: ImportSettings, importItems: List[ImportItem]) => {
      importCompleteManager.completeDomainImport(export.getDomains.getDomain.asScala.head, importSettings, importItems, emptyForNegativeId(domainId), canAddOrDeleteDomain)
    })
  }

  private def confirmCommunityImportInternal(request: Request[AnyContent], communityId: Long, canDoAdminOperations: Boolean): Future[Result] = {
    confirmImportInternal(request, (export: Export, importSettings: ImportSettings, importItems: List[ImportItem]) => {
      importCompleteManager.completeCommunityImport(export, importSettings, importItems, emptyForNegativeId(communityId), canDoAdminOperations, Some(ParameterExtractor.extractUserId(request)))
    })
  }

  def confirmDomainImportTestBedAdmin(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateDomain(request).flatMap { _ =>
      confirmDomainImportInternal(request, domainId, canAddOrDeleteDomain = true)
    }
  }

  def confirmDomainImportCommunityAdmin(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      confirmDomainImportInternal(request, domainId, canAddOrDeleteDomain = false)
    }
  }

  def confirmCommunityImportTestBedAdmin(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateCommunity(request).flatMap { _ =>
      confirmCommunityImportInternal(request, communityId, canDoAdminOperations = true)
    }
  }

  def confirmCommunityImportCommunityAdmin(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      confirmCommunityImportInternal(request, communityId, canDoAdminOperations = false)
    }
  }

  def confirmSystemSettingsImport: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      confirmImportInternal(request, (export: Export, importSettings: ImportSettings, importItems: List[ImportItem]) => {
        importCompleteManager.completeSystemSettingsImport(export.getSettings, importSettings, importItems, canManageSettings = true, Some(ParameterExtractor.extractUserId(request))).map { result =>
          serverEventManager.publishConfiguration()
          result
        }
      })
    }
  }

  def confirmDeletionsImport: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteAnyDomain(request).flatMap { _ =>
      confirmImportInternal(request, (export: Export, importSettings: ImportSettings, importItems: List[ImportItem]) => {
        importCompleteManager.completeDeletionsImport(export.getDeletions, importSettings, importItems)
      })
    }
  }

  def applySandboxData(): Action[MultipartFormData[play.api.libs.Files.TemporaryFile]] = authorizedAction.async(parse.multipartFormData) { request =>
    authorizationManager.canApplySandboxDataMulti(request).flatMap { _ =>
      val archivePassword = ParameterExtractor.requiredBodyParameterMulti(request, ParameterNames.PASSWORD)
      request.body.file(ParameterNames.FILE) match {
        case Some(archive) =>
          val archiveFile = archive.ref.path.toFile
          importCompleteManager.importSandboxData(archiveFile, archivePassword).flatMap { importResult =>
            if (importResult.processingComplete) {
              // Successful - prevent other imports to take place and return
              repositoryUtils.createDataLockFile()
              // The default theme may have changed.
              systemConfigurationManager.reloadThemeCss().map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
            } else {
              // Unsuccessful.
              Future.successful {
                importResult.errorMessage match {
                  case Some(message) => ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, message)
                  case None => ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.import.archiveProcessingFailedGeneric"))
                }
              }
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(archiveFile)
          }
        case None =>
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.MISSING_PARAMS, I18nMessage.of("error.parameter.missing", "parameter" -> ParameterNames.FILE))
          }
      }
    }
  }

  def exportTestSessionData(): Action[AnyContent] = authorizedAction.async { request =>
    val session = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SESSION_ID)
    val archiveFolder = Path.of(repositoryUtils.getTempReportFolder().getAbsolutePath, UUID.randomUUID().toString)
    authorizationManager.canExportTestSessionData(request, session).flatMap { userInfo =>
      Files.createDirectories(archiveFolder)
      val archiveFile = archiveFolder.resolve("test_data.zip")
      val userId = ParameterExtractor.extractUserId(request)
      authorizationManager.isTestBedOrCommunityAdmin(userInfo).flatMap { adminView =>
        reportManager.generateTestSessionDataArchive(archiveFile, session, None, Some(userId), adminView, reportLanguageFromQuery(request))
      }.map { resultingReport =>
        if (resultingReport.isDefined) {
          Ok.sendFile(
            content = resultingReport.get.file.toFile,
            fileName = _ => Some(resultingReport.get.fileName),
            onClose = () => {
              if (Files.exists(archiveFolder)) {
                FileUtils.deleteQuietly(archiveFolder.toFile)
              }
            }
          )
        } else {
          NotFound
        }
      }
    }.recover {
      case e: Exception =>
        if (Files.exists(archiveFolder)) {
          FileUtils.deleteQuietly(archiveFolder.toFile)
        }
        throw e
    }
  }

  private def getReportTempFile(suffix: String): Path = {
    repositoryUtils.getReportTempFile(suffix)
  }

}
