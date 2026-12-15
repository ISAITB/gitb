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

import com.gitb.utils.HmacUtils
import com.nimbusds.jose.crypto.{ECDSAVerifier, RSASSAVerifier}
import com.nimbusds.jose.jwk.{ECKey, JWKSet, RSAKey}
import com.nimbusds.jose.{JWSObjectJSON, JWSVerifier}
import config.Configurations
import controllers.HealthCheckService.HealthCheckType.HealthCheckType
import controllers.HealthCheckService._
import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, ResponseConstructor}
import managers._
import models.Enums.ServiceHealthStatusType.ServiceHealthStatusType
import models.Enums.{ReleaseMessageSeverity, ServiceHealthStatusType, TestServiceType}
import models.health.ReleaseMessage
import models.{Constants, EmailSettings, ServiceHealthInfo}
import org.apache.commons.lang3.{StringUtils, Strings}
import org.apache.pekko.NotUsed
import org.apache.pekko.stream.scaladsl.Source
import org.apache.pekko.util.ByteString
import org.slf4j.LoggerFactory
import play.api.http.HttpEntity
import play.api.libs.json.Json
import play.api.libs.ws.WSClient
import play.api.mvc._
import utils.signature.ValidationTimeStamp
import utils.{ClamAVClient, JsonUtil}

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.{Instant, LocalDateTime, ZoneOffset, ZonedDateTime}
import java.util.concurrent.atomic.AtomicReference
import java.util.{Objects, UUID}
import javax.inject.Inject
import scala.concurrent.duration.{DurationInt, FiniteDuration}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Success, Using}

object HealthCheckService {

  private case class TestEngineCheckResult(success: Boolean, message: String, error: Option[String] = None) {

    def errorToUse(noErrorText: String): String = {
      error.flatMap(x => if (StringUtils.isBlank(x)) None else Some(x)).getOrElse(noErrorText)
    }

  }

  private case class ResponseInfo(status: Int, payload: String) {}

  // The time for which the server-sent events check keeps its stream open.
  private val SSE_CHECK_DURATION: FiniteDuration = 3.seconds
  private case class CachedHealthStatus(calculationTime: Option[Instant], status: ServiceHealthStatusType.ServiceHealthStatusType)

  object HealthCheckType extends Enumeration(1) {
    type HealthCheckType = Value
    val AntivirusService, EmailService, TrustedTimestampService, UserInterfaceCommunication, TestEngineCallbacks, TestEngineCommunication, SoftwareVersion, TestServiceCallbacks, Translations = Value
  }

  private val currentStatusMap = new AtomicReference[Map[HealthCheckType, CachedHealthStatus]](
    Map(
      HealthCheckType.AntivirusService -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.EmailService -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.TrustedTimestampService -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.UserInterfaceCommunication -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.TestEngineCallbacks -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.TestEngineCommunication -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.SoftwareVersion -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.TestServiceCallbacks -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown),
      HealthCheckType.Translations -> CachedHealthStatus(None, ServiceHealthStatusType.Unknown)
    )
  )

  private val lastOverallStatusCalculationTime = new AtomicReference[Option[Instant]](None)

}

class HealthCheckService @Inject()(authorizedAction: AuthorizedAction,
                                   cc: ControllerComponents,
                                   authorizationManager: AuthorizationManager,
                                   systemConfigurationManager: SystemConfigurationManager,
                                   domainParameterManager: DomainParameterManager,
                                   ws: WSClient,
                                   testbedClient: TestbedBackendClient,
                                   i18nManager: I18nManager,
                                   translationOverrideManager: TranslationOverrideManager)
                                  (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private val LOGGER = LoggerFactory.getLogger(classOf[HealthCheckService])

  /**
   * The language in which to report: the one requested via the optional "locale" query parameter, otherwise the one
   * selected in the user's browser (cookie) or accepted by it, otherwise the instance's default.
   */
  private def languageOf(request: RequestHeader): String = {
    request.getQueryString("locale").filter(StringUtils.isNotBlank).getOrElse(i18nManager.resolveLanguage(request))
  }

  private def text(language: String, key: String, params: Map[String, Any] = Map.empty): String = {
    i18nManager.internal(language, "health." + key, params)
  }

  private def markdown(language: String, path: String): String = {
    i18nManager.resource(language, path)
  }

  private def updateHealthStatus(checkType: HealthCheckType, status: ServiceHealthStatusType): Unit = {
    var done = false
    while (!done) {
      val current = currentStatusMap.get()
      val updatedMap = current + (checkType -> CachedHealthStatus(Some(Instant.now()), status))
      done = currentStatusMap.compareAndSet(current, updatedMap)
    }
  }

  private def updateOverallHealthStatus(): Unit = {
    var done = false
    while (!done) {
      val current = lastOverallStatusCalculationTime.get()
      done = lastOverallStatusCalculationTime.compareAndSet(current, Some(Instant.now()))
    }
  }

  private def determineCachedOverallStatus(): ServiceHealthStatusType = {
    determineStatus(currentStatusMap.get().values.map(_.status))
  }

  private def determineStatus(statusList: Iterable[ServiceHealthStatusType]): ServiceHealthStatusType = {
    var hasError = false
    var hasWarning = false
    var hasInfo = false
    var hasOk = false
    statusList.foreach {
      case ServiceHealthStatusType.Error => hasError = true
      case ServiceHealthStatusType.Warning => hasWarning = true
      case ServiceHealthStatusType.Info => hasInfo = true
      case ServiceHealthStatusType.Ok => hasOk = true
      case _ => // Nothing needed
    }
    if (hasError) {
      ServiceHealthStatusType.Error
    } else if (hasWarning) {
      ServiceHealthStatusType.Warning
    } else if (hasInfo) {
      ServiceHealthStatusType.Info
    } else if (hasOk) {
      ServiceHealthStatusType.Ok
    } else {
      ServiceHealthStatusType.Unknown
    }
  }

  def runPostLoginChecks(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      val cachedStatus = lastOverallStatusCalculationTime.get()
      val task = if (cachedStatus.exists(calculationTime => calculationTime.isAfter(Instant.now().minus(1, ChronoUnit.HOURS)))) {
        // Within 1 hour of cached status update time - use cached status
        LOGGER.debug("Returning cached")
        Future.successful(determineCachedOverallStatus())
      } else {
        LOGGER.debug("Calculating status")
        // Recalculate status
        val language = languageOf(request)
        val checks = List(
          checkAntivirusServiceInternal(language),
          checkTrustedTimestampServiceInternal(language),
          checkEmailServiceInternal(language),
          checkSoftwareVersionInternal(language),
          checkTestEngineCallbacksInternal(language),
          checkTestEngineCommunicationInternal(language),
          checkTestServiceCallbacksInternal(language),
          checkTranslationsInternal(language)
        )
        Future.sequence(checks).map { _ =>
          determineCachedOverallStatus()
        }.recover {
          case e: Exception =>
            LOGGER.warn("Unexpected failure while running post-login health checks", e)
            ServiceHealthStatusType.Unknown
        }.andThen {
          case Success(_) => updateOverallHealthStatus()
        }
      }
      task.map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthStatus(healthInfo).toString)
      }
    }
  }

  def checkAntivirusService(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkAntivirusServiceInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkAntivirusServiceInternal(language: String): Future[ServiceHealthInfo] = {
    Future.successful {
      if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
        try {
          val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
          Using.resource(new ByteArrayInputStream("TEST".getBytes(StandardCharsets.UTF_8))) { stream =>
            virusScanner.scan(stream)
            ServiceHealthInfo(ServiceHealthStatusType.Ok,
              text(language, "antivirus.summary.ok"),
              markdown(language, "health/antivirus/ok.md").formatted(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
            )
          }
        } catch {
          case e: Exception =>
            val errors = errorsToString(systemConfigurationManager.extractFailureDetails(e))
            ServiceHealthInfo(ServiceHealthStatusType.Error, text(language, "antivirus.summary.error"),
              markdown(language, "health/antivirus/error.md").formatted(errors, Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
            )
        }
      } else {
        if (Configurations.TESTBED_MODE == Constants.DevelopmentMode) {
          ServiceHealthInfo(ServiceHealthStatusType.Info,
            text(language, "antivirus.summary.disabled"),
            markdown(language, "health/antivirus/info.md")
          )
        } else {
          ServiceHealthInfo(ServiceHealthStatusType.Warning,
            text(language, "antivirus.summary.disabled"),
            markdown(language, "health/antivirus/warning.md")
          )
        }
      }
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.AntivirusService, value.status)
    }
  }

  def checkEmailService(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkEmailServiceInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkEmailServiceInternal(language: String): Future[ServiceHealthInfo] = {
    if (Configurations.EMAIL_ENABLED) {
      systemConfigurationManager.testEmailSettings(EmailSettings.fromEnvironment(), UUID.randomUUID().toString+"@itb.ec.europa.eu").map { errors =>
        if (errors.isEmpty) {
          // Ok
          val contactFormText = if (Configurations.EMAIL_CONTACT_FORM_ENABLED.getOrElse(false)) {
            ""
          } else {
            text(language, "email.contactFormDisabledNote")
          }
          ServiceHealthInfo(ServiceHealthStatusType.Ok,
            text(language, "email.summary.ok"),
            markdown(language, "health/email/ok.md").formatted(contactFormText, Configurations.EMAIL_SMTP_HOST.get, Configurations.EMAIL_SMTP_PORT.get)
          )
        } else {
          // Error
          val contactFormText = if (Configurations.EMAIL_CONTACT_FORM_ENABLED.getOrElse(false)) {
            text(language, "common.enabled")
          } else {
            text(language, "common.disabled")
          }
          ServiceHealthInfo(ServiceHealthStatusType.Error,
            text(language, "email.summary.error"),
            markdown(language, "health/email/error.md").formatted(errorsToString(errors.get), contactFormText)
          )
        }
      }
    } else {
      Future.successful {
        if (Configurations.TESTBED_MODE == Constants.DevelopmentMode) {
          // Info
          ServiceHealthInfo(ServiceHealthStatusType.Info,
            text(language, "email.summary.disabled"),
            markdown(language, "health/email/info_dev.md")
          )
        } else {
          // Info
          ServiceHealthInfo(ServiceHealthStatusType.Info,
            text(language, "email.summary.disabled"),
            markdown(language, "health/email/info_prod.md")
          )
        }
      }
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.EmailService, value.status)
    }
  }

  def checkTrustedTimestampService(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkTrustedTimestampServiceInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkTrustedTimestampServiceInternal(language: String): Future[ServiceHealthInfo] = {
    Future.successful{
      if (Configurations.TSA_SERVER_ENABLED) {
        // The settings are shown in the texts (never the credentials).
        val timeout = Configurations.TSA_SERVER_TIMEOUT.toString
        val authentication = text(language, if (Configurations.TSA_SERVER_AUTH_ENABLED) "tsa.authentication.enabled" else "tsa.authentication.disabled")
        val policy = Configurations.TSA_SERVER_POLICY_OID.map(oid => s"`$oid`").getOrElse(text(language, "tsa.policy.notSet"))
        try {
          val tsaClient = new ValidationTimeStamp(Configurations.tsaSettings())
          val tokenBytes = Using.resource(new ByteArrayInputStream("TEST".getBytes(StandardCharsets.UTF_8))) { stream =>
            val signatureBytes = tsaClient.getTimeStampToken(stream)
            if (signatureBytes == null || signatureBytes.isEmpty) {
              throw new IllegalStateException("The TSA server returned an empty timestamp")
            }
            signatureBytes
          }
          if (Configurations.SIGNATURE_LT_ENABLED && !ValidationTimeStamp.containsSignerCertificate(tokenBytes)) {
            // Working but, without the certificate of the TSA, long-term validation data cannot be added for the timestamp.
            ServiceHealthInfo(ServiceHealthStatusType.Warning,
              text(language, "tsa.summary.warningNoCertificate"),
              markdown(language, "health/tsa/warning_no_tsa_certificate.md").formatted(Configurations.TSA_SERVER_URL, timeout, authentication, policy)
            )
          } else {
            ServiceHealthInfo(ServiceHealthStatusType.Ok,
              text(language, "tsa.summary.ok"),
              markdown(language, "health/tsa/ok.md").formatted(Configurations.TSA_SERVER_URL, timeout, authentication, policy)
            )
          }
        } catch {
          case e: Exception =>
            val errors = errorsToString(systemConfigurationManager.extractFailureDetails(e))
            ServiceHealthInfo(ServiceHealthStatusType.Error,
              text(language, "tsa.summary.error"),
              markdown(language, "health/tsa/error.md").formatted(errors, Configurations.TSA_SERVER_URL, timeout, authentication, policy)
            )
        }
      } else if (Configurations.SIGNATURE_LT_ENABLED) {
        // Long-term validation data (PAdES B-LT) is configured but cannot be added without trusted timestamps.
        ServiceHealthInfo(ServiceHealthStatusType.Warning,
          text(language, "tsa.summary.warningLtWithoutTsa"),
          markdown(language, "health/tsa/warning_lt_without_tsa.md")
        )
      } else {
        ServiceHealthInfo(ServiceHealthStatusType.Info,
          text(language, "tsa.summary.disabled"),
          markdown(language, "health/tsa/info.md")
        )
      }
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.TrustedTimestampService, value.status)
    }
  }

  def checkUserInterfaceCommunicationErrorDetails(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).map { _ =>
      val healthInfo = ServiceHealthInfo(ServiceHealthStatusType.Error,
        text(languageOf(request), "sse.summary.unreachable"),
        markdown(languageOf(request), "health/sse/error_unreachable.md").formatted(Configurations.TESTBED_HOME_LINK, Configurations.PUBLIC_CONTEXT_ROOT, Configurations.WEB_CONTEXT_ROOT)
      )
      updateHealthStatus(HealthCheckType.UserInterfaceCommunication, healthInfo.status)
      ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
    }
  }

  def checkUserInterfaceCommunicationBufferedDetails(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).map { _ =>
      val healthInfo = ServiceHealthInfo(ServiceHealthStatusType.Error,
        text(languageOf(request), "sse.summary.buffered"),
        markdown(languageOf(request), "health/sse/error_buffered.md")
      )
      updateHealthStatus(HealthCheckType.UserInterfaceCommunication, healthInfo.status)
      ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
    }
  }

  def checkUserInterfaceCommunicationSuccessDetails(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).map { _ =>
      val healthInfo = ServiceHealthInfo(ServiceHealthStatusType.Ok,
        text(languageOf(request), "sse.summary.ok"),
        markdown(languageOf(request), "health/sse/ok.md")
      )
      updateHealthStatus(HealthCheckType.UserInterfaceCommunication, healthInfo.status)
      ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
    }
  }

  /**
   * Server-sent events check. A "check" event is sent immediately, followed by a "done" event after a delay while
   * the stream is kept open. The client considers communications working if the two events are received separately.
   * If they are received together, a proxy between the server and the client is buffering the response (which would
   * also delay the events sent during test execution).
   */
  def checkUserInterfaceCommunication: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).map { _ =>
      def frame(name: String, data: String): ByteString = ByteString.fromString("event: %s\ndata: %s\n\n".formatted(name, data), StandardCharsets.UTF_8)
      val source = Source.single(frame("check", "OK"))
        .concat(Source.single(frame("done", "done")).delay(HealthCheckService.SSE_CHECK_DURATION))
        .watchTermination() { (_, termination) =>
          termination.foreach(_ => LOGGER.debug("Server-sent events health check stream closed"))
          NotUsed
        }
      Ok.sendEntity(HttpEntity.Streamed(source, None, Some("text/event-stream")))
        .withHeaders(CACHE_CONTROL -> "no-cache", "X-Accel-Buffering" -> "no")
    }
  }

  def checkTestEngineCallbacks(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkTestEngineCallbacksInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkTestEngineCallbacksInternal(language: String): Future[ServiceHealthInfo] = {
    testbedClient.healthCheck("callbacks").map { callbackUrl =>
      if (callbackUrl.startsWith("http://localhost") || callbackUrl.startsWith("https://localhost")) {
        ServiceHealthInfo(ServiceHealthStatusType.Info,
          text(language, "callbacks.summary.localhost"),
          markdown(language, "health/callbacks/info.md").formatted(callbackUrl)
        )
      } else {
        ServiceHealthInfo(ServiceHealthStatusType.Ok,
          text(language, "callbacks.summary.ok"),
          markdown(language, "health/callbacks/ok.md").formatted(callbackUrl)
        )
      }
    }.recover {
      case e: Exception =>
        val errors = errorsToString(systemConfigurationManager.extractFailureDetails(e))
        ServiceHealthInfo(ServiceHealthStatusType.Error,
          text(language, "callbacks.summary.error"),
          markdown(language, "health/callbacks/error.md").formatted(errors)
        )
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.TestEngineCallbacks, value.status)
    }
  }

  def checkTestServiceCallbacks(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkTestServiceCallbacksInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  def checkTranslations(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkTranslationsInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  /**
   * Check the translations of the active languages (the default and available ones): problems are texts with errors
   * (which are not used), replaced texts for which the default text changed, texts for unknown keys and missing texts.
   */
  private def checkTranslationsInternal(language: String): Future[ServiceHealthInfo] = {
    val activeLanguages = (i18nManager.defaultLanguage() :: i18nManager.availableLanguages()).distinct.toSet
    translationOverrideManager.getOverview(Some(activeLanguages)).map { overview =>
      val affected = overview.filter(x => x.invalid + x.changed + x.orphans + x.missing > 0)
      if (affected.isEmpty) {
        ServiceHealthInfo(ServiceHealthStatusType.Ok,
          text(language, "translations.summary.ok"),
          markdown(language, "health/translations/ok.md")
        )
      } else {
        val languageList = affected.map { x =>
          val issues = List("errors" -> x.invalid, "changed" -> x.changed, "orphans" -> x.orphans, "missing" -> x.missing)
            .filter(_._2 > 0)
            .map(issue => text(language, "translations.issue.%s".formatted(issue._1), Map("count" -> issue._2)))
          "- **%s (%s)**: %s\n".formatted(i18nManager.languageNameIn(x.language, language), x.language, issues.mkString("; "))
        }.mkString
        ServiceHealthInfo(ServiceHealthStatusType.Warning,
          text(language, "translations.summary.issues"),
          markdown(language, "health/translations/warning.md").formatted(languageList)
        )
      }
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.Translations, value.status)
    }
  }

  private def enabledOrDisabled(language: String, flag: Boolean): String = {
    if (flag) "**%s**".formatted(text(language, "common.enabled")) else "**%s**".formatted(text(language, "common.disabled"))
  }

  private def checkTestServiceCallbacksInternal(language: String): Future[ServiceHealthInfo] = {
    Future.successful {
      val callbacksEnabled = Configurations.TEST_SERVICE_CALLBACKS_SOAP_ENABLED || Configurations.TEST_SERVICE_CALLBACKS_REST_ENABLED
      val restStatus = enabledOrDisabled(language, Configurations.TEST_SERVICE_CALLBACKS_REST_ENABLED)
      val soapStatus = enabledOrDisabled(language, Configurations.TEST_SERVICE_CALLBACKS_SOAP_ENABLED)
      if (!callbacksEnabled) {
        ServiceHealthInfo(ServiceHealthStatusType.Ok,
          text(language, "testServiceCallbacks.summary.disabled"),
          markdown(language, "health/testServiceCallbacks/ok_disabled.md")
        )
      } else if (Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED && Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL) {
        ServiceHealthInfo(if (Configurations.TESTBED_MODE == Constants.DevelopmentMode) ServiceHealthStatusType.Info else ServiceHealthStatusType.Warning,
          text(language, "testServiceCallbacks.summary.enabledWithOptionalKeys"),
          markdown(language, "health/testServiceCallbacks/optional.md").formatted(restStatus, soapStatus)
        )
      } else if (Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED) {
        ServiceHealthInfo(ServiceHealthStatusType.Ok,
          text(language, "testServiceCallbacks.summary.enabledWithKeys"),
          markdown(language, "health/testServiceCallbacks/ok_enabled.md").formatted(restStatus, soapStatus)
        )
      } else if (Configurations.TESTBED_MODE == Constants.DevelopmentMode) {
        ServiceHealthInfo(ServiceHealthStatusType.Info,
          text(language, "testServiceCallbacks.summary.enabledWithoutKeys"),
          markdown(language, "health/testServiceCallbacks/info.md").formatted(restStatus, soapStatus)
        )
      } else {
        ServiceHealthInfo(ServiceHealthStatusType.Warning,
          text(language, "testServiceCallbacks.summary.enabledWithoutKeys"),
          markdown(language, "health/testServiceCallbacks/warning.md").formatted(restStatus, soapStatus)
        )
      }
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.TestServiceCallbacks, value.status)
    }
  }

  def checkTestEngineCommunication(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkTestEngineCommunicationInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkTestEngineCommunicationInternal(language: String): Future[ServiceHealthInfo] = {
    val successText = text(language, "engine.result.success")
    val failureText = text(language, "engine.result.failure")
    val unknownText = text(language, "engine.result.unknown")
    val noError = text(language, "engine.noError")
    /*
     * Things to check:
     * - Mismatch between WEB_CONTENT_ROOT (gitb-ui) and REPOSITORY_ROOT_URL (gitb-srv)
     * - The HMAC_KEY in gitb-ui and gitb-srv does not match.
     * - Networking issue between gitb-ui and gitb-srv.
     * - Networking issue between gitb-srv and gitb-ui.
     */
    testbedClient.healthCheck("engine").map { result =>
      val testEngineResult = JsonUtil.parseJsTestEngineHealthCheckResponse(result)
      // If we are here it means that gitb-ui got a response from gitb-srv.
      val uiToSrv = TestEngineCheckResult(success = true, successText)
      // Test gitb-srv to gitb-ui (callbacks)
      val srvToUiCallback = testEngineResult.items.find(result => result.name == "tbs").map { x =>
        TestEngineCheckResult(x.status, if (x.status) successText else failureText, x.message)
      }.getOrElse(TestEngineCheckResult(success = false, unknownText))
      // Test gitb-srv to gitb-ui (lookups)
      val srvToUiLookup = testEngineResult.items.find(result => result.name == "repo").map { x =>
        TestEngineCheckResult(x.status, if (x.status) successText else failureText, x.message)
      }.getOrElse(TestEngineCheckResult(success = false, unknownText))
      if (uiToSrv.success && srvToUiCallback.success && srvToUiLookup.success) {
        ServiceHealthInfo(ServiceHealthStatusType.Ok,
          text(language, "engine.summary.ok"),
          markdown(language, "health/engine/ok.md")
        )
      } else {
        ServiceHealthInfo(ServiceHealthStatusType.Error,
          text(language, "engine.summary.error"),
          markdown(language, "health/engine/error.md").formatted(
            uiToSrv.message, uiToSrv.errorToUse(noError),
            srvToUiCallback.message, srvToUiCallback.errorToUse(noError),
            srvToUiLookup.message, srvToUiLookup.errorToUse(noError),
            Configurations.WEB_CONTEXT_ROOT, testEngineResult.repositoryUrl,
            hmacKeysMatchMessage(language, testEngineResult.hmacHash)
          )
        )
      }
    }.recover {
      case e: Exception =>
        val uiToSrv = TestEngineCheckResult(success = false, failureText, Some(errorsToString(systemConfigurationManager.extractFailureDetails(e))))
        val srvToUi = TestEngineCheckResult(success = false, unknownText)
        ServiceHealthInfo(ServiceHealthStatusType.Error,
          text(language, "engine.summary.error"),
          markdown(language, "health/engine/error.md").formatted(
            uiToSrv.message, uiToSrv.errorToUse(noError),
            srvToUi.message, srvToUi.errorToUse(noError),
            srvToUi.message, srvToUi.errorToUse(noError),
            Configurations.WEB_CONTEXT_ROOT, text(language, "engine.notAvailable"),
            text(language, "engine.hmacCannotBeChecked")
          )
        )
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.TestEngineCommunication, value.status)
    }
  }

  def checkSoftwareVersion(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCheckCoreServiceHealth(request).flatMap { _ =>
      checkSoftwareVersionInternal(languageOf(request)).map { healthInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

  private def checkSoftwareVersionInternal(language: String): Future[ServiceHealthInfo] = {
    val task = if (Configurations.SOFTWARE_VERSION_CHECK_ENABLED) {
      for {
        jwsContent <- ws.url(Configurations.SOFTWARE_VERSION_CHECK_INFO_URL)
          .addHttpHeaders("Content-Type" -> Constants.MimeTypeJSON)
          .withFollowRedirects(true)
          .get()
          .map(x => ResponseInfo(x.status, x.body))
        jwksContent <- ws.url(Configurations.SOFTWARE_VERSION_CHECK_JWKS_URL)
          .addHttpHeaders("Content-Type" -> Constants.MimeTypeJSON)
          .withFollowRedirects(true)
          .get()
          .map(x => ResponseInfo(x.status, x.body))
        healthInfo <- {
          val healthInfo = if (jwsContent.status >= 400 || jwksContent.status >= 400) {
            // Some error in the lookup occurred.
            val details = new StringBuilder()
            if (jwsContent.status >= 400) {
              details.append(text(language, "software.lookup.status", Map("url" -> Configurations.SOFTWARE_VERSION_CHECK_INFO_URL, "status" -> jwsContent.status))).append('\n')
            }
            if (jwksContent.status >= 400) {
              details.append(text(language, "software.lookup.key", Map("url" -> Configurations.SOFTWARE_VERSION_CHECK_JWKS_URL, "status" -> jwksContent.status))).append('\n')
            }
            details.deleteCharAt(details.length() - 1)
            ServiceHealthInfo(ServiceHealthStatusType.Warning,
              text(language, "software.summary.lookupFailed"),
              markdown(language, "health/software/warning_lookup.md").formatted(details)
            )
          } else {
            // Load the JWS
            val jwsObject = JWSObjectJSON.parse(jwsContent.payload);
            // Load the JWKS
            val jwkSet = JWKSet.parse(jwksContent.payload)
            // Verify signature(s)
            val verified = jwsObject.getSignatures().stream().allMatch(signature => {
              val verifier: JWSVerifier = Objects.requireNonNull(jwkSet.getKeyByKeyId(signature.getHeader().getKeyID()), "Signature key not found in key set") match {
                case rsaKey: RSAKey => new RSASSAVerifier(rsaKey.toRSAPublicKey())
                case ecKey: ECKey => new ECDSAVerifier(ecKey.toECPublicKey())
                case _ => throw new IllegalStateException("Unsupported JWS key type")
              }
              signature.verify(verifier)
            })
            if (verified) {
              // Extract software information
              val softwareInfo = JsonUtil.parseJsSoftwareVersionInfo(Json.parse(jwsObject.getPayload().toString()))
              val releaseNoteContent = softwareInfo.latest.releaseNotes.map(x => " " + text(language, "software.releaseNotesLink", Map("url" -> x))).getOrElse("")
              val releaseDateContent = DateTimeFormatter.ofPattern(Configurations.DATE_FORMAT_DATE).format(ZonedDateTime.ofInstant(softwareInfo.latest.releaseDate, ZoneOffset.UTC))
              // Parse current release's timestamp
              val currentBuildTime = LocalDateTime.parse(Configurations.BUILD_TIMESTAMP, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")).toInstant(ZoneOffset.UTC)
              if (currentBuildTime.isBefore(softwareInfo.latest.releaseDate)) {
                // A more recent stable release exists.
                val currentBaseVersion = Configurations.mainVersionNumber()
                // Get the reports (if any) that apply to the current version.
                val reports = softwareInfo.reports.flatMap { reports =>
                  reports.find { releaseMessages =>
                    releaseMessages.release.releaseNumber == currentBaseVersion
                  }.map(_.messages)
                }
                if (reports.exists(_.nonEmpty)) {
                  ServiceHealthInfo(ServiceHealthStatusType.Warning,
                    text(language, "software.summary.knownIssues"),
                    markdown(language, "health/software/warning_reports.md").formatted(Constants.VersionNumber, buildReleaseReportList(language, reports.get), softwareInfo.latest.releaseNumber, releaseDateContent, releaseNoteContent)
                  )
                } else {
                  ServiceHealthInfo(ServiceHealthStatusType.Info,
                    text(language, "software.summary.newRelease"),
                    markdown(language, "health/software/info.md").formatted(softwareInfo.latest.releaseNumber, releaseDateContent, releaseNoteContent)
                  )
                }
              } else {
                ServiceHealthInfo(ServiceHealthStatusType.Ok,
                  text(language, "software.summary.upToDate"),
                  markdown(language, "health/software/ok.md").formatted(softwareInfo.latest.releaseNumber, releaseDateContent, releaseNoteContent)
                )
              }
            } else {
              ServiceHealthInfo(ServiceHealthStatusType.Warning,
                text(language, "software.summary.notVerified"),
                markdown(language, "health/software/warning_integrity.md")
              )
            }
          }
          Future.successful(healthInfo)
        }
      } yield healthInfo
    } else {
      Future.successful {
        ServiceHealthInfo(ServiceHealthStatusType.Info,
          text(language, "software.summary.disabled"),
          markdown(language, "health/software/info_disabled.md")
        )
      }
    }
    task.recover {
      case e: Exception =>
        LOGGER.warn("Unexpected error while checking the software version status", e)
        val errors = errorsToString(systemConfigurationManager.extractFailureDetails(e))
        ServiceHealthInfo(ServiceHealthStatusType.Warning,
          text(language, "software.summary.failure"),
          markdown(language, "health/software/warning_failure.md").formatted(errors)
        )
    }.andThen {
      case Success(value) => updateHealthStatus(HealthCheckType.SoftwareVersion, value.status)
    }
  }

  private def buildReleaseReportList(language: String, reports: Iterable[ReleaseMessage]): String = {
    val msg = new StringBuilder()
    reports.foreach { report =>
      msg.append("- **[%s]** %s%s\n".formatted(
          text(language, "software.severity", Map("severity" -> report.messageSeverity.getOrElse(ReleaseMessageSeverity.Low))),
          Strings.CS.removeEnd(report.message, "."),
          report.moreInformation.map(x => " " + text(language, "software.detailsLink", Map("url" -> x))).getOrElse(".")
        )
      )
    }
    msg.toString()
  }

  private def hmacKeysMatchMessage(language: String, receivedHash: String): String = {
    if (HmacUtils.getHashedKey == receivedHash) {
      text(language, "engine.hmacMatch")
    } else {
      text(language, "engine.hmacMismatch")
    }
  }

  private def errorsToString(errorLines: Iterable[String]): String = {
    val buffer = new StringBuilder()
    var lineNumber = -1
    errorLines.foreach { line =>
      lineNumber += 1
      if (buffer.nonEmpty) {
        val padding = "   " * (lineNumber-1)
        buffer.append('\n').append(padding).append("└─ ")
      }
      buffer.append(line)
    }
    buffer.toString()
  }

  private def serviceTypeName(language: String, serviceType: Short): String = {
    if (serviceType == TestServiceType.MessagingService.id) {
      text(language, "customTestService.type.messaging")
    } else if (serviceType == TestServiceType.ProcessingService.id) {
      text(language, "customTestService.type.processing")
    } else {
      text(language, "customTestService.type.validation")
    }
  }

  private def possibleServiceSteps(language: String, serviceType: Short): String = {
    if (serviceType == TestServiceType.MessagingService.id) {
      text(language, "customTestService.steps.messaging")
    } else if (serviceType == TestServiceType.ProcessingService.id) {
      text(language, "customTestService.steps.processing")
    } else {
      text(language, "customTestService.steps.validation")
    }
  }

  def testTestServiceById(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestServices(request, domainId).flatMap { _ =>
      val serviceId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ID).toLong
      val language = languageOf(request)
      domainParameterManager.testTestServiceById(serviceId, domainId).map { result =>
        val healthInfo = if (result._1.success) {
          ServiceHealthInfo(ServiceHealthStatusType.Ok,
            text(language, "customTestService.summary.ok"),
            markdown(language, "health/customTestService/ok.md").formatted(
              serviceTypeName(language, result._2.service.serviceType),
              result._2.parameter.name,
              result._2.parameter.value.getOrElse("-"),
              result._1.errorMessages.map(x => errorsToString(x)).getOrElse("-"),
            )
          )
        } else {
          ServiceHealthInfo(ServiceHealthStatusType.Error,
            text(language, "customTestService.summary.error"),
            markdown(language, "health/customTestService/error.md").formatted(
              serviceTypeName(language, result._2.service.serviceType),
              result._2.parameter.name,
              result._1.errorMessages.map(x => errorsToString(x)).getOrElse("-"),
              possibleServiceSteps(language, result._2.service.serviceType),
              result._2.parameter.name,
              result._2.parameter.value.getOrElse("-")
            )
          )
        }
        ResponseConstructor.constructJsonResponse(JsonUtil.jsServiceHealthInfo(healthInfo).toString)
      }
    }
  }

}
