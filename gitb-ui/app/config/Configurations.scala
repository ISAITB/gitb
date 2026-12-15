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

package config

import authentication.ecas.AuthenticationLevel
import com.gitb.utils.HmacUtils
import com.typesafe.config.{Config, ConfigFactory}
import managers.export.SandboxImportOptions
import models.{Constants, I18nMessage, LanguageSettings, ReportSettings, UsageTipsConfiguration, WelcomeTexts}
import models.Enums.ReportType
import org.apache.commons.lang3.{StringUtils, Strings}
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.slf4j.LoggerFactory
import utils.signature.TsaSettings

import java.time.{Duration, ZoneId}
import java.time.format.DateTimeFormatter
import java.util.Locale
import scala.collection.mutable
import scala.jdk.CollectionConverters.CollectionHasAsScala
import scala.util.matching.Regex

object Configurations {

  private val LOGGER = LoggerFactory.getLogger(Configurations.getClass)

  // Built-in default date/time formatting patterns, applied when no persisted report setting nor
  // environment variable override is in effect.
  private val DEFAULT_DATE_FORMAT = "dd/MM/yyyy"
  private val DEFAULT_DATE_TIME_FORMAT = "dd/MM/yyyy HH:mm:ss"
  private val DEFAULT_DATE_FILE_FORMAT = "yyyy-MM-dd"

  private var _IS_LOADED = false
  var STARTUP_FAILURE = false
  var PREPARE_FOR_SHUTDOWN = false

  // Database parameters
  var DB_JDBC_URL:String = ""
  var DB_USER:String = ""
  var DB_PASSWORD = ""

  var DB_ROOT_URL:String = ""
  var DB_NAME:String = ""
  var DB_MIGRATION_TABLE:String = ""
  var DB_LATEST_DB_BASELINE_SCRIPT: Option[String] = None

  // Redis parameters
  var REDIS_HOST:String = ""
  var REDIS_PORT = 0

  // General configurations
  var AUTHENTICATION_SESSION_MAX_IDLE_TIME = 0
  var AUTHENTICATION_SESSION_MAX_TOTAL_TIME = 0
  var TOKEN_LENGTH = 0
  var TESTBED_SERVICE_URL = ""
  var TESTBED_CLIENT_URL = ""
  var TESTBED_CLIENT_URL_INTERNAL = ""
	var TEST_CASE_REPOSITORY_PATH = ""
  // The timezone considered by the application for presentation and calculation purposes. Defaults to the
  // platform (JVM/host) timezone if not explicitly configured via the DATE_TIMEZONE environment variable
  // (or the deprecated TIMEZONE environment variable).
  var TIME_ZONE: ZoneId = ZoneId.systemDefault()
  // The date/time formatting patterns considered by the application for presentation purposes. Default to
  // the built-in patterns below if not explicitly configured via the DATE_FORMAT_DATE, DATE_FORMAT_DATETIME
  // and DATE_FORMAT_DATE_FILE environment variables.
  var DATE_FORMAT_DATE: String = DEFAULT_DATE_FORMAT
  var DATE_FORMAT_DATETIME: String = DEFAULT_DATE_TIME_FORMAT
  var DATE_FORMAT_DATE_FILE: String = DEFAULT_DATE_FILE_FORMAT
  // Cached, zone-applied formatters matching the DATE_FORMAT_* patterns above and TIME_ZONE. Refreshed
  // via refreshDateFormatters() whenever the time zone or a format pattern changes, so that callers always
  // format using DateTimeFormatter (thread-safe) without re-parsing the pattern or re-applying the zone
  // on every call.
  var DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_FORMAT_DATE).withZone(TIME_ZONE)
  var DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_FORMAT_DATETIME).withZone(TIME_ZONE)
  var DATE_FILE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_FORMAT_DATE_FILE).withZone(TIME_ZONE)

  var EMAIL_ENABLED = false
  var EMAIL_FROM: Option[String] = None
  var EMAIL_TO: Option[Array[String]] = None
  var EMAIL_DEFAULT: Option[String] = None
  var EMAIL_SMTP_HOST: Option[String] = None
  var EMAIL_SMTP_PORT: Option[Int] = None
  var EMAIL_SMTP_SSL_ENABLED: Option[Boolean] = None
  var EMAIL_SMTP_SSL_PROTOCOLS: Option[Array[String]] = None
  var EMAIL_SMTP_STARTTLS_ENABLED: Option[Boolean] = None
  var EMAIL_CONTACT_FORM_ENABLED: Option[Boolean] = None
  var EMAIL_CONTACT_FORM_COPY_DEFAULT_MAILBOX: Option[Boolean] = None
  var EMAIL_SMTP_AUTH_ENABLED: Option[Boolean] = None
  var EMAIL_SMTP_AUTH_USERNAME: Option[String] = None
  var EMAIL_SMTP_AUTH_PASSWORD: Option[String] = None
  var EMAIL_ATTACHMENTS_MAX_SIZE: Int = -1
  var EMAIL_ATTACHMENTS_MAX_COUNT: Int = -1
  var EMAIL_ATTACHMENTS_ALLOWED_TYPES: Set[String] = _
  var EMAIL_NOTIFICATION_TEST_INTERACTION_REMINDER: Int = -1

  var SURVEY_ENABLED = false
  var SURVEY_ADDRESS = ""
  var MORE_INFO_ENABLED = false
  var MORE_INFO_ADDRESS = ""
  var RELEASE_INFO_ENABLED = false
  var RELEASE_INFO_ADDRESS = ""

  var USERGUIDE_OU = ""
  var USERGUIDE_OA = ""
  var USERGUIDE_TA = ""
  var USERGUIDE_CA = ""

  var GUIDES_EULOGIN_USE = ""
  var GUIDES_EULOGIN_MIGRATION = ""

  var ANTIVIRUS_SERVER_ENABLED = false
  var ANTIVIRUS_SERVER_HOST = ""
  var ANTIVIRUS_SERVER_PORT: Int = -1
  var ANTIVIRUS_SERVER_TIMEOUT = 0

  var USER_JOBS_PARALLELISM = 4
  var USER_JOBS_PER_USER = 2
  var USER_JOBS_RESULT_TTL_MINUTES = 15

  var PROXY_SERVER_ENABLED = false
  var PROXY_SERVER_HOST = ""
  var PROXY_SERVER_PORT: Int = -1
  var PROXY_SERVER_AUTH_ENABLED = false
  var PROXY_SERVER_AUTH_USERNAME = ""
  var PROXY_SERVER_AUTH_PASSWORD = ""
  var PROXY_SERVER_NON_PROXY_HOSTS: Option[String] = None

  var TSA_SERVER_ENABLED = false
  var TSA_SERVER_URL = ""
  var TSA_SERVER_TIMEOUT = 30
  var TSA_SERVER_AUTH_ENABLED = false
  var TSA_SERVER_USERNAME = ""
  var TSA_SERVER_PASSWORD = ""
  var TSA_SERVER_POLICY_OID: Option[String] = None
  var SIGNATURE_LT_ENABLED = false

  var VALIDATION_TDL_EXTERNAL_ENABLED = false
  var VALIDATION_TDL_EXTERNAL_URL = ""

  var MASTER_PASSWORD: Array[Char] = _
  var MASTER_PASSWORD_TO_REPLACE: Option[Array[Char]] = None
  var MASTER_PASSWORD_FORCE = false

  /*
   * SSO related configuration - START
   */
  // General properties (above specific types)
  var AUTHENTICATION_SSO_ENABLED = false
  var AUTHENTICATION_SSO_IN_MIGRATION_PERIOD = false
  var AUTHENTICATION_SSO_IN_MIGRATION_PERIOD_ORIGINAL = false
  var AUTHENTICATION_SSO_CALLBACK_URL = ""
  var AUTHENTICATION_SSO_TYPE: String = Constants.SsoTypeNone
  // CAS-specific properties (EU Login)
  var AUTHENTICATION_SSO_LOGIN_URL = ""
  var AUTHENTICATION_SSO_PREFIX_URL: Option[String] = None
  var AUTHENTICATION_SSO_AUTHENTICATION_LEVEL: Option[AuthenticationLevel] = None
  var AUTHENTICATION_SSO_AUTHENTICATION_LEVEL_PARAMETER = "authenticationLevel"
  var AUTHENTICATION_SSO_CAS_VERSION: Short = 2
  var AUTHENTICATION_SSO_CUSTOM_PARAMETERS_USER_DETAILS: String = "userDetails"
  var AUTHENTICATION_SSO_USER_ATTRIBUTES_EMAIL: String = "email"
  var AUTHENTICATION_SSO_USER_ATTRIBUTES_FIRST_NAME: String = "firstName"
  var AUTHENTICATION_SSO_USER_ATTRIBUTES_LAST_NAME: String = "lastName"
  var AUTHENTICATION_SSO_USER_ATTRIBUTES_AUTHENTICATION_LEVEL: String = "authenticationLevel"
  var AUTHENTICATION_SSO_TICKET_VALIDATION_URL_SUFFIX: String = "laxValidate"
  // OIDC-specific properties
  var AUTHENTICATION_SSO_CLIENT_ID = ""
  var AUTHENTICATION_SSO_CLIENT_SECRET = ""
  var AUTHENTICATION_SSO_CLIENT_AUTHENTICATION_METHOD = ""
  var AUTHENTICATION_SSO_DISCOVERY_URI = ""
  var AUTHENTICATION_SSO_USE_NONCE = false
  var AUTHENTICATION_SSO_SCOPE = "openid profile email"
  var AUTHENTICATION_SSO_PREFERRED_JWS_ALGORITHM: Option[String] = None
  var AUTHENTICATION_SSO_RESPONSE_TYPE: Option[String] = None // code (default), id_token, token, code id_token, code token
  var AUTHENTICATION_SSO_RESPONSE_MODE: Option[String] = None // query, fragment, form_post
  // LDAP-specific properties
  var AUTHENTICATION_SSO_SERVER_URL = ""
  var AUTHENTICATION_SSO_CONNECTION_DN = ""
  var AUTHENTICATION_SSO_CONNECTION_PASSWORD = ""
  var AUTHENTICATION_SSO_USER_DN = ""
  var AUTHENTICATION_SSO_ATTRIBUTE_FIRST_NAME = ""
  var AUTHENTICATION_SSO_ATTRIBUTE_LAST_NAME = ""
  var AUTHENTICATION_SSO_ATTRIBUTE_USER_ID = ""
  var AUTHENTICATION_SSO_ATTRIBUTE_EMAIL = ""
  /*
   * SSO related configuration - END
   */

  var DEMOS_ENABLED = false
  var DEMOS_ACCOUNT:Long = -1

  var REGISTRATION_ENABLED = true
  var STARTUP_WIZARD_ENABLED = true
  var USAGE_TIPS_CONFIGURATION: UsageTipsConfiguration = UsageTipsConfiguration.defaultConfiguration()
  var TESTBED_HOME_LINK: String = "/"

  // 5120 KB default (5 MBs)
  var SAVED_FILE_MAX_SIZE: Long = 5120

  var CONFORMANCE_STATEMENT_REPORT_MAX_TEST_CASES: Int = 100

  var INPUT_SANITIZER_ENABLED = true
  var INPUT_SANITIZER_METHODS_TO_CHECK:Set[String] = _
  var INPUT_SANITIZER_DEFAULT_BLACKLIST_EXPRESSION:Regex = _
  var INPUT_SANITIZER_PARAMETER_WHITELIST_EXPRESSIONS:Map[String, Regex] = _
  var INPUT_SANITIZER_PARAMETERS_TO_SKIP:Set[String] = _
  var INPUT_SANITIZER_PARAMETERS_AS_JSON:Set[String] = _

  var DATA_ARCHIVE_KEY = ""
  // How data archives are applied at startup (the errors of the relevant variables if they cannot be understood).
  var DATA_ARCHIVE_OPTIONS: Either[List[String], SandboxImportOptions] = Right(SandboxImportOptions.default)
  var DATA_WEB_INIT_ENABLED = false

  var TEST_SESSION_ARCHIVE_THRESHOLD = 30
  var TEST_SESSION_EMBEDDED_REPORT_DATA_THRESHOLD = 500L
  var PASSWORD_COMPLEXITY_RULE_REGEX:Regex = _

  var TESTBED_MODE:String = ""

  var WEB_CONTEXT_ROOT = ""
  var WEB_CONTEXT_ROOT_WITH_SLASH = ""
  var PUBLIC_CONTEXT_ROOT = ""
  var PUBLIC_CONTEXT_ROOT_WITH_SLASH = ""
  var API_PREFIX = ""
  var API_ROOT = ""
  var API_PUBLIC_ROOT = ""
  var API_PUBLIC_PREFIX = ""
  var AUTOMATION_API_ENABLED = false
  var AUTOMATION_API_MASTER_KEY: Option[String] = None
  var AUTOMATION_API_DEVELOPMENT_KEY: Option[String] = None
  var BUILD_TIMESTAMP = ""

  val TESTSUITE_DEPLOY_ALLOWED_URIS_NAME = "TESTSUITE_DEPLOY_ALLOWED_URIS"
  var TESTSUITE_DEPLOY_ALLOWED_URIS: Set[String] = Set.empty

  private val WELCOME_MESSAGE_DEFAULT_KEY = "welcomePage.default.message"
  // The built-in default message in the default language of the instance (resolved when needed, as the bundles are loaded at startup).
  def WELCOME_MESSAGE_DEFAULT: String = "<h4>" + I18nMessage(WELCOME_MESSAGE_DEFAULT_KEY).textInDefaultLanguage + "</h4>"
  // Raw persisted state from which WELCOME_MESSAGE is derived.
  private var welcomeMessageValue: Option[String] = None
  private var welcomeMessageHidden: Boolean = false
  // An empty message means the welcome message is not to be displayed at all - see controllers.Application#index and views.index.
  def WELCOME_MESSAGE: String = if (welcomeMessageHidden) "" else welcomeMessageValue.getOrElse(WELCOME_MESSAGE_DEFAULT)

  /**
   * The welcome message to present in a language. A message that is not customised (or still equal to the built-in
   * default of the instance's default language) is replaced by the built-in default of the requested language
   * (given by textOf).
   */
  def welcomeMessageForLanguage(language: String, textOf: (String, String) => String): String = {
    if (welcomeMessageHidden) {
      ""
    } else if (welcomeMessageValue.forall(_ == WELCOME_MESSAGE_DEFAULT)) {
      "<h4>" + textOf(language, WELCOME_MESSAGE_DEFAULT_KEY) + "</h4>"
    } else {
      welcomeMessageValue.get
    }
  }
  /** Whether the welcome message is customised, i.e. different to the built-in default of the instance's default language. */
  def welcomeMessageCustomised: Boolean = !welcomeMessageValue.forall(_ == WELCOME_MESSAGE_DEFAULT)

  /** The built-in default welcome message in a language (given by textOf). */
  def welcomeMessageBuiltIn(language: String, textOf: (String, String) => String): String = {
    "<h4>" + textOf(language, WELCOME_MESSAGE_DEFAULT_KEY) + "</h4>"
  }
  var WELCOME_TEXTS: WelcomeTexts = WelcomeTexts.defaultConfiguration()

  var SESSION_COOKIE_SECURE: Boolean = false

  var HEADER_NAME_AUTHENTICATION_COOKIE_PATH = ""
  var HEADER_NAME_ITB_API_KEY = ""
  var HEADERS_FOR_CORS_FILTERING = ""

  var SOFTWARE_VERSION_CHECK_ENABLED: Boolean = false
  var SOFTWARE_VERSION_CHECK_INFO_URL: String = ""
  var SOFTWARE_VERSION_CHECK_JWKS_URL: String = ""

  var TEST_SERVICE_CALLBACKS_ENABLED: Boolean = true
  var TEST_SERVICE_CALLBACKS_SOAP_ENABLED: Boolean = true
  var TEST_SERVICE_CALLBACKS_REST_ENABLED: Boolean = true
  var TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED: Boolean = false
  var TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL: Boolean = false

  // Built-in default naming expressions per report type. These always apply when no system-wide
  // or community-specific override is in effect for the relevant report type.
  val REPORT_NAMING_EXPRESSIONS: Map[Short, String] = Map(
    ReportType.ConformanceStatementReport.id.toShort -> "conformance_report",
    ReportType.ConformanceOverviewReport.id.toShort -> "conformance_overview",
    ReportType.TestCaseReport.id.toShort -> "test_report",
    ReportType.TestStepReport.id.toShort -> "step_report",
    ReportType.ConformanceStatementCertificate.id.toShort -> "conformance_certificate",
    ReportType.ConformanceOverviewCertificate.id.toShort -> "conformance_certificate",
    ReportType.ConformanceStatementDocumentationReport.id.toShort -> "conformance_statement_documentation",
    ReportType.TestSuiteDocumentationReport.id.toShort -> "test_suite_documentation",
    ReportType.TestCaseDocumentationReport.id.toShort -> "test_case_documentation",
    ReportType.TestDataArchive.id.toShort -> "test_data",
    ReportType.ActiveSessionsExport.id.toShort -> "active_sessions",
    ReportType.CompletedSessionsExport.id.toShort -> "completed_sessions",
    ReportType.ConformanceStatementsExport.id.toShort -> "conformance_statements"
  )
  // Test Bed-wide report settings (loaded from the DB at startup - see PostStartHook#adaptSystemConfiguration).
  // Not sourced from the environment.
  var REPORT_SETTINGS: ReportSettings = ReportSettings.defaultConfiguration()

  // The instance-level language settings (the default environment values can be overridden by administrators and are
  // loaded from the DB at startup - see PostStartHook#adaptSystemConfiguration).
  var LANGUAGE_SETTINGS: LanguageSettings = LanguageSettings.fromEnvironment()
  // The languages for which translations exist (set by the I18nManager).
  @volatile var SUPPORTED_LANGUAGES: List[String] = List(LanguageSettings.BuiltInDefaultLanguage)
  // The name of each supported language in the language itself (set by the I18nManager).
  @volatile var LANGUAGE_ENDONYMS: Map[String, String] = Map.empty
  // The languages whose built-in community label terms keep their case within sentences (see application.conf).
  var FIXED_CASE_LANGUAGES: Set[String] = Set.empty

  def versionInfo(): String = {
    if (Constants.VersionNumber.toLowerCase.endsWith("snapshot")) {
      Constants.VersionNumber + " (" + Configurations.BUILD_TIMESTAMP + ")"
    } else {
      Constants.VersionNumber
    }
  }

  def mainVersionNumber(): String = {
    Strings.CS.removeEnd(Constants.VersionNumber.toLowerCase(Locale.getDefault), "-snapshot")
  }

  /**
   * The settings to use for trusted timestamps, or null if the trusted timestamp service is not enabled.
   */
  def tsaSettings(): TsaSettings = {
    if (TSA_SERVER_ENABLED) {
      new TsaSettings(
        TSA_SERVER_URL,
        if (TSA_SERVER_AUTH_ENABLED) TSA_SERVER_USERNAME else null,
        if (TSA_SERVER_AUTH_ENABLED) TSA_SERVER_PASSWORD else null,
        TSA_SERVER_POLICY_OID.orNull,
        Duration.ofSeconds(TSA_SERVER_TIMEOUT)
      )
    } else {
      null
    }
  }

  /**
   * Resolves the time zone to consider as the application's default, sourced from the DATE_TIMEZONE
   * environment variable (an IANA Time Zone ID) falling back to, if not set or valid, the platform default.
   */
  private def resolveDefaultTimeZone(): ZoneId = {
    val configuredTimeZone = Option(fromEnv("DATE_TIMEZONE", null)).flatMap { value =>
      try {
        // Value is an IANA Time Zone ID
        Some(ZoneId.of(value))
      } catch {
        case _: Exception =>
          LOGGER.warn("Configured DATE_TIMEZONE value [{}] is not a valid timezone identifier and will be ignored.", value)
          None
      }
    }
    configuredTimeZone.getOrElse(ZoneId.systemDefault())
  }

  /**
   * Resolves the time zone to apply given the provided Test Bed-wide report settings: the settings'
   * time zone when defined and valid, otherwise the environment/platform default (see
   * [[resolveDefaultTimeZone]]).
   */
  def resolveTimeZone(settings: ReportSettings): ZoneId = {
    settings.timeZone.flatMap { value =>
      try {
        Some(ZoneId.of(value))
      } catch {
        case _: Exception =>
          LOGGER.warn("Configured report settings time zone [{}] is not a valid timezone identifier and will be ignored.", value)
          None
      }
    }.getOrElse(resolveDefaultTimeZone())
  }

  /**
   * Whether the provided value is a valid [[DateTimeFormatter]] pattern.
   */
  private def isValidDateFormatPattern(pattern: String): Boolean = {
    try {
      DateTimeFormatter.ofPattern(pattern)
      true
    } catch {
      case _: Exception => false
    }
  }

  /**
   * Resolves a date/time formatting pattern sourced from the given environment variable (validated as a
   * [[DateTimeFormatter]] pattern), falling back to the provided built-in default if not set or invalid.
   */
  private def resolveDefaultDateFormatValue(envVariableName: String, builtInDefault: String): String = {
    Option(fromEnv(envVariableName, null)).filter { value =>
      val valid = isValidDateFormatPattern(value)
      if (!valid) {
        LOGGER.warn("Configured {} value [{}] is not a valid date format pattern and will be ignored.", envVariableName, value)
      }
      valid
    }.getOrElse(builtInDefault)
  }

  /**
   * Resolves the date-only formatting pattern to consider as the application's default, sourced from the
   * DATE_FORMAT_DATE environment variable, or, if not set or invalid, the built-in default.
   */
  private def resolveDefaultDateFormat(): String = resolveDefaultDateFormatValue("DATE_FORMAT_DATE", DEFAULT_DATE_FORMAT)

  /**
   * Resolves the date/time formatting pattern to consider as the application's default, sourced from the
   * DATE_FORMAT_DATETIME environment variable, or, if not set or invalid, the built-in default.
   */
  private def resolveDefaultDateTimeFormat(): String = resolveDefaultDateFormatValue("DATE_FORMAT_DATETIME", DEFAULT_DATE_TIME_FORMAT)

  /**
   * Resolves the file name date formatting pattern to consider as the application's default, sourced from
   * the DATE_FORMAT_DATE_FILE environment variable, or, if not set or invalid, the built-in default.
   */
  private def resolveDefaultDateFileFormat(): String = resolveDefaultDateFormatValue("DATE_FORMAT_DATE_FILE", DEFAULT_DATE_FILE_FORMAT)

  /**
   * Resolves a date/time formatting pattern to apply given a value optionally defined in the Test Bed-wide
   * report settings: the settings' value when defined and valid, otherwise the provided environment/platform
   * default.
   */
  private def resolveDateFormatValue(settingValue: Option[String], defaultValue: => String, label: String): String = {
    settingValue.filter { value =>
      val valid = isValidDateFormatPattern(value)
      if (!valid) {
        LOGGER.warn("Configured {} [{}] is not a valid date format pattern and will be ignored.", label, value)
      }
      valid
    }.getOrElse(defaultValue)
  }

  /**
   * Resolves the date-only formatting pattern to apply given the provided Test Bed-wide report settings:
   * the settings' value when defined and valid, otherwise the environment/platform default (see
   * [[resolveDefaultDateFormat]]).
   */
  def resolveDateFormat(settings: ReportSettings): String = resolveDateFormatValue(settings.dateFormat, resolveDefaultDateFormat(), "report settings date format")

  /**
   * Resolves the date/time formatting pattern to apply given the provided Test Bed-wide report settings:
   * the settings' value when defined and valid, otherwise the environment/platform default (see
   * [[resolveDefaultDateTimeFormat]]).
   */
  def resolveDateTimeFormat(settings: ReportSettings): String = resolveDateFormatValue(settings.dateTimeFormat, resolveDefaultDateTimeFormat(), "report settings date/time format")

  /**
   * Resolves the file name date formatting pattern to apply given the provided Test Bed-wide report
   * settings: the settings' value when defined and valid, otherwise the environment/platform default (see
   * [[resolveDefaultDateFileFormat]]).
   */
  def resolveDateFileFormat(settings: ReportSettings): String = resolveDateFormatValue(settings.dateFileFormat, resolveDefaultDateFileFormat(), "report settings file name date format")

  /**
   * Rebuilds [[DATE_FORMATTER]], [[DATE_TIME_FORMATTER]] and [[DATE_FILE_FORMATTER]] from the current
   * DATE_FORMAT_* patterns and TIME_ZONE. Must be called after any of those are updated.
   */
  private def refreshDateFormatters(): Unit = {
    DATE_FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT_DATE).withZone(TIME_ZONE)
    DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT_DATETIME).withZone(TIME_ZONE)
    DATE_FILE_FORMATTER = DateTimeFormatter.ofPattern(DATE_FORMAT_DATE_FILE).withZone(TIME_ZONE)
  }

  /**
   * Applies the given Test Bed-wide report settings: stores them as [[REPORT_SETTINGS]], resolves and
   * applies [[TIME_ZONE]] and the DATE_FORMAT_* patterns (settings' values falling back to the
   * environment/platform defaults), and refreshes the cached formatters accordingly. Used both when
   * report settings are saved (see managers.SystemConfigurationManager) and when they are loaded at
   * startup (see hooks.PostStartHook).
   */
  def applyReportSettings(settings: ReportSettings): Unit = {
    REPORT_SETTINGS = settings
    TIME_ZONE = resolveTimeZone(settings)
    DATE_FORMAT_DATE = resolveDateFormat(settings)
    DATE_FORMAT_DATETIME = resolveDateTimeFormat(settings)
    DATE_FORMAT_DATE_FILE = resolveDateFileFormat(settings)
    refreshDateFormatters()
  }

  /**
   * Applies both raw welcome message settings at once. Used when loading the persisted settings at
   * startup (see hooks.PostStartHook#adaptSystemConfiguration).
   */
  def applyWelcomeMessageSettings(value: Option[String], hidden: Boolean): Unit = {
    welcomeMessageValue = value
    welcomeMessageHidden = hidden
  }

  /**
   * Applies a change to the welcome message's text alone, keeping the current hidden flag. Used when
   * this setting is saved on its own (see managers.SystemConfigurationManager).
   */
  def applyWelcomeMessage(value: Option[String]): Unit = {
    welcomeMessageValue = value
  }

  /**
   * Applies a change to the welcome message's hidden flag alone, keeping the current text. Used when
   * this setting is saved on its own (see managers.SystemConfigurationManager).
   */
  def applyWelcomeMessageHidden(hidden: Boolean): Unit = {
    welcomeMessageHidden = hidden
  }

  def loadConfigurations(): Unit = {
    if (!_IS_LOADED) {
      // Load configuration file
      val conf:Config = ConfigFactory.load()
      // Context paths - start
      WEB_CONTEXT_ROOT = fromEnv("WEB_CONTEXT_ROOT", conf.getString("play.http.context"))
      WEB_CONTEXT_ROOT_WITH_SLASH = Strings.CS.appendIfMissing(WEB_CONTEXT_ROOT, "/")
      API_PREFIX = conf.getString("apiPrefix")
      API_ROOT = WEB_CONTEXT_ROOT_WITH_SLASH + API_PREFIX
      API_PUBLIC_PREFIX = API_PREFIX + "/rest"
      API_PUBLIC_ROOT = API_ROOT + "/rest"
      PUBLIC_CONTEXT_ROOT = fromEnv("AUTHENTICATION_COOKIE_PATH", WEB_CONTEXT_ROOT)
      PUBLIC_CONTEXT_ROOT_WITH_SLASH = Strings.CS.appendIfMissing(PUBLIC_CONTEXT_ROOT, "/")
      // Context paths - end
      //Parse DB Parameters
      DB_JDBC_URL     = conf.getString("db.default.url")
      DB_USER         = conf.getString("db.default.user")
      DB_PASSWORD     = conf.getString("db.default.password")
      DB_ROOT_URL     = conf.getString("db.default.rooturl")
      DB_NAME         = conf.getString("db.default.name")
      DB_MIGRATION_TABLE = conf.getString("db.default.migration.table")
      DB_LATEST_DB_BASELINE_SCRIPT = Some(conf.getString("latestDbBaselineScript"))

      //Parse Redis Parameters
      REDIS_HOST = conf.getString("redis.host")
      REDIS_PORT = conf.getInt("redis.port")

      // Background user jobs (the dispatcher's thread pool is configured from the same parallelism setting).
      USER_JOBS_PARALLELISM = Math.max(1, conf.getInt("userJobs.parallelism"))
      USER_JOBS_PER_USER = Math.max(1, conf.getInt("userJobs.perUser"))
      USER_JOBS_RESULT_TTL_MINUTES = Math.max(1, conf.getInt("userJobs.resultTtlMinutes"))

      //General Parameters
      AUTHENTICATION_SESSION_MAX_IDLE_TIME = fromEnv("AUTHENTICATION_SESSION_MAX_IDLE_TIME", conf.getString("authentication.session.maxIdleTime")).toInt
      AUTHENTICATION_SESSION_MAX_TOTAL_TIME = fromEnv("AUTHENTICATION_SESSION_MAX_TOTAL_TIME", conf.getString("authentication.session.maxTotalTime")).toInt
      TOKEN_LENGTH = conf.getInt("token.length")
      TESTBED_SERVICE_URL = conf.getString("testbed.service.url")
      TESTBED_CLIENT_URL  = conf.getString("testbed.client.url")
      TESTBED_CLIENT_URL_INTERNAL = fromEnv("TESTBED_CLIENT_URL_INTERNAL", TESTBED_CLIENT_URL)

      TEST_CASE_REPOSITORY_PATH = conf.getString("testcase.repository.path")

      TIME_ZONE = resolveDefaultTimeZone()
      DATE_FORMAT_DATE = resolveDefaultDateFormat()
      DATE_FORMAT_DATETIME = resolveDefaultDateTimeFormat()
      DATE_FORMAT_DATE_FILE = resolveDefaultDateFileFormat()
      refreshDateFormatters()

      EMAIL_ENABLED = fromEnv("EMAIL_ENABLED", conf.getString("email.enabled")).toBoolean
      EMAIL_FROM = Option(fromEnv("EMAIL_FROM", null))
      EMAIL_TO = Option(fromEnv("EMAIL_TO", null)).map(_.split(","))
      EMAIL_DEFAULT = Option(fromEnv("EMAIL_DEFAULT", "DIGIT-ITB@ec.europa.eu"))
      EMAIL_SMTP_HOST = Option(fromEnv("EMAIL_SMTP_HOST", null))
      EMAIL_SMTP_PORT = Option(fromEnv("EMAIL_SMTP_PORT", null)).map(_.toInt)
      EMAIL_SMTP_AUTH_ENABLED = Option(fromEnv("EMAIL_SMTP_AUTH_ENABLED", conf.getString("email.smtp.auth.enabled")).toBoolean)
      EMAIL_SMTP_AUTH_USERNAME = Option(fromEnv("EMAIL_SMTP_AUTH_USERNAME", null))
      EMAIL_SMTP_AUTH_PASSWORD = Option(fromEnv("EMAIL_SMTP_AUTH_PASSWORD", conf.getString("email.smtp.auth.password")))
      // Collect as Properties object
      EMAIL_SMTP_SSL_ENABLED = Option(fromEnv("EMAIL_SMTP_SSL_ENABLED", conf.getString("email.smtp.ssl.enabled")).toBoolean)
      val sslProtocolsValue = fromEnv("EMAIL_SMTP_SSL_PROTOCOLS", conf.getString("email.smtp.ssl.protocols")).split(",")
      if (sslProtocolsValue.nonEmpty) {
        EMAIL_SMTP_SSL_PROTOCOLS = Some(sslProtocolsValue)
      }
      EMAIL_SMTP_STARTTLS_ENABLED = Option(fromEnv("EMAIL_SMTP_STARTTLS_ENABLED", conf.getString("email.smtp.starttls.enabled")).toBoolean)
      EMAIL_CONTACT_FORM_ENABLED = Some(fromEnv("EMAIL_CONTACT_FORM_ENABLED", "true").toBoolean)
      EMAIL_CONTACT_FORM_COPY_DEFAULT_MAILBOX = Some(fromEnv("EMAIL_CONTACT_FORM_COPY_DEFAULT_MAILBOX", "true").toBoolean)
      EMAIL_ATTACHMENTS_MAX_SIZE = fromEnv("EMAIL_ATTACHMENTS_MAX_SIZE", conf.getString("email.attachments.maxSize")).toInt
      EMAIL_ATTACHMENTS_MAX_COUNT = fromEnv("EMAIL_ATTACHMENTS_MAX_COUNT", conf.getString("email.attachments.maxCount")).toInt
      val typesStr = fromEnv("EMAIL_ATTACHMENTS_ALLOWED_TYPES", conf.getString("email.attachments.allowedTypes"))
      var tempSet = new scala.collection.mutable.HashSet[String]()
      typesStr.split(",").map(_.trim).foreach{ mimeType =>
        tempSet += mimeType
      }
      EMAIL_ATTACHMENTS_ALLOWED_TYPES = tempSet.toSet
      EMAIL_NOTIFICATION_TEST_INTERACTION_REMINDER = fromEnv("EMAIL_NOTIFICATION_TEST_INTERACTION_REMINDER", "30").toInt

      SURVEY_ENABLED = fromEnv("SURVEY_ENABLED", conf.getString("survey.enabled")).toBoolean
      SURVEY_ADDRESS = fromEnv("SURVEY_ADDRESS", conf.getString("survey.address"))
      MORE_INFO_ENABLED = fromEnv("MORE_INFO_ENABLED", conf.getString("moreinfo.enabled")).toBoolean
      MORE_INFO_ADDRESS = fromEnv("MORE_INFO_ADDRESS", conf.getString("moreinfo.address"))
      RELEASE_INFO_ENABLED = fromEnv("RELEASE_INFO_ENABLED", conf.getString("releaseinfo.enabled")).toBoolean
      RELEASE_INFO_ADDRESS = fromEnv("RELEASE_INFO_ADDRESS", conf.getString("releaseinfo.address"))

      USERGUIDE_OU = replaceUserGuideRelease(fromEnv("USERGUIDE_OU", conf.getString("userguide.ou")))
      USERGUIDE_OA = replaceUserGuideRelease(fromEnv("USERGUIDE_OA", conf.getString("userguide.oa")))
      USERGUIDE_CA = replaceUserGuideRelease(fromEnv("USERGUIDE_CA", conf.getString("userguide.ca")))
      USERGUIDE_TA = replaceUserGuideRelease(fromEnv("USERGUIDE_TA", conf.getString("userguide.ta")))

      ANTIVIRUS_SERVER_ENABLED = fromEnv("ANTIVIRUS_SERVER_ENABLED", conf.getString("antivirus.enabled")).toBoolean
      if (ANTIVIRUS_SERVER_ENABLED) {
        ANTIVIRUS_SERVER_HOST = fromEnv("ANTIVIRUS_SERVER_HOST", conf.getString("antivirus.host"))
        ANTIVIRUS_SERVER_PORT = fromEnv("ANTIVIRUS_SERVER_PORT", conf.getString("antivirus.port")).toInt
        ANTIVIRUS_SERVER_TIMEOUT = fromEnv("ANTIVIRUS_SERVER_TIMEOUT", conf.getString("antivirus.timeout")).toInt
      }

      MASTER_PASSWORD = fromEnv("MASTER_PASSWORD", conf.getString("masterPassword")).toCharArray
      val replacement = fromEnv("MASTER_PASSWORD_TO_REPLACE", "")
      if (replacement.nonEmpty) {
        MASTER_PASSWORD_TO_REPLACE = Some(replacement.toCharArray)
      }
      MASTER_PASSWORD_FORCE = fromEnv("MASTER_PASSWORD_FORCE", "false").toBoolean

      PROXY_SERVER_ENABLED = fromEnv("PROXY_SERVER_ENABLED", conf.getString("proxy.enabled")).toBoolean
      if (PROXY_SERVER_ENABLED) {
        PROXY_SERVER_HOST = fromEnv("PROXY_SERVER_HOST", conf.getString("proxy.host"))
        PROXY_SERVER_PORT = fromEnv("PROXY_SERVER_PORT", conf.getString("proxy.port")).toInt
        PROXY_SERVER_AUTH_ENABLED = fromEnv("PROXY_SERVER_AUTH_ENABLED", conf.getString("proxy.auth.enabled")).toBoolean
        PROXY_SERVER_NON_PROXY_HOSTS = Option(fromEnv("PROXY_SERVER_NON_PROXY_HOSTS", "")).filter(_.nonEmpty)
        if (PROXY_SERVER_AUTH_ENABLED) {
          PROXY_SERVER_AUTH_USERNAME = fromEnv("PROXY_SERVER_AUTH_USERNAME", conf.getString("proxy.auth.user"))
          PROXY_SERVER_AUTH_PASSWORD = fromEnv("PROXY_SERVER_AUTH_PASSWORD", conf.getString("proxy.auth.password"))
        }
      }

      TSA_SERVER_ENABLED = fromEnv("TSA_SERVER_ENABLED", conf.getString("signature.tsa.enabled")).toBoolean
      if (TSA_SERVER_ENABLED) {
        TSA_SERVER_URL = fromEnv("TSA_SERVER_URL", conf.getString("signature.tsa.url"))
        TSA_SERVER_TIMEOUT = fromEnv("TSA_SERVER_TIMEOUT", conf.getString("signature.tsa.timeout")).toInt
        if (TSA_SERVER_TIMEOUT <= 0) {
          throw new IllegalArgumentException("The configured TSA_SERVER_TIMEOUT [%s] must be a positive number of seconds".formatted(TSA_SERVER_TIMEOUT))
        }
        TSA_SERVER_AUTH_ENABLED = fromEnv("TSA_SERVER_AUTH_ENABLED", conf.getString("signature.tsa.auth.enabled")).toBoolean
        if (TSA_SERVER_AUTH_ENABLED) {
          TSA_SERVER_USERNAME = fromEnv("TSA_SERVER_USERNAME", conf.getString("signature.tsa.auth.username"))
          TSA_SERVER_PASSWORD = fromEnv("TSA_SERVER_PASSWORD", conf.getString("signature.tsa.auth.password"))
        }
        TSA_SERVER_POLICY_OID = Option(fromEnv("TSA_SERVER_POLICY_OID", conf.getString("signature.tsa.policy"))).map(_.trim).filter(_.nonEmpty)
        TSA_SERVER_POLICY_OID.foreach { oid =>
          if (ASN1ObjectIdentifier.tryFromID(oid) == null) {
            throw new IllegalArgumentException("The configured TSA_SERVER_POLICY_OID [%s] is not a valid object identifier (expected a dotted format such as 1.2.3.4)".formatted(oid))
          }
        }
      }
      SIGNATURE_LT_ENABLED = fromEnv("SIGNATURE_LT_ENABLED", conf.getString("signature.lt.enabled")).toBoolean
      if (SIGNATURE_LT_ENABLED && !TSA_SERVER_ENABLED) {
        // The value is kept as configured so that this can be reported by the service health check.
        LOGGER.warn("SIGNATURE_LT_ENABLED is set but the TSA server is not enabled (TSA_SERVER_ENABLED). Long-term validation data will not be added to signatures.")
      }

      VALIDATION_TDL_EXTERNAL_ENABLED = fromEnv("VALIDATION_TDL_EXTERNAL_ENABLED", conf.getString("validation.tdl.external.enabled")).toBoolean
      if (VALIDATION_TDL_EXTERNAL_ENABLED) {
        VALIDATION_TDL_EXTERNAL_URL = fromEnv("VALIDATION_TDL_EXTERNAL_URL", conf.getString("validation.tdl.external.url"))
      }

      // Configure HMAC processing
      val hmacKey = fromEnv("HMAC_KEY", conf.getString("hmac.key"))
      val hmacKeyWindow = fromEnv("HMAC_WINDOW", conf.getString("hmac.window"))
      HmacUtils.configure(hmacKey, hmacKeyWindow.toLong)

      /*
       * SSO related configuration - START
       */
      AUTHENTICATION_SSO_ENABLED = fromEnv("AUTHENTICATION_SSO_ENABLED", conf.getString("authentication.sso.enabled")).toBoolean
      AUTHENTICATION_SSO_TYPE = fromEnv("AUTHENTICATION_SSO_TYPE", if (AUTHENTICATION_SSO_ENABLED) Constants.SsoTypeEcas else Constants.SsoTypeNone)
      AUTHENTICATION_SSO_IN_MIGRATION_PERIOD = fromEnv("AUTHENTICATION_SSO_IN_MIGRATION_PERIOD", conf.getString("authentication.sso.inMigrationPeriod")).toBoolean
      AUTHENTICATION_SSO_IN_MIGRATION_PERIOD_ORIGINAL = AUTHENTICATION_SSO_IN_MIGRATION_PERIOD
      AUTHENTICATION_SSO_CALLBACK_URL = fromEnv("AUTHENTICATION_SSO_CALLBACK_URL", conf.getString("authentication.sso.url.callback"))
      // CAS-specific properties (EU Login)
      AUTHENTICATION_SSO_LOGIN_URL = fromEnv("AUTHENTICATION_SSO_LOGIN_URL", conf.getString("authentication.sso.url.login"))
      AUTHENTICATION_SSO_PREFIX_URL = Option(fromEnv("AUTHENTICATION_SSO_PREFIX_URL", "")).filter(StringUtils.isNotBlank)
      AUTHENTICATION_SSO_AUTHENTICATION_LEVEL = Option(fromEnv("AUTHENTICATION_SSO_AUTHENTICATION_LEVEL", conf.getString("authentication.sso.authenticationLevel"))).filter(StringUtils.isNotBlank).map(AuthenticationLevel.fromName)
      AUTHENTICATION_SSO_AUTHENTICATION_LEVEL_PARAMETER = fromEnv("AUTHENTICATION_SSO_AUTHENTICATION_LEVEL_PARAMETER", conf.getString("authentication.sso.authenticationLevelParameter"))
      AUTHENTICATION_SSO_CAS_VERSION = fromEnv("AUTHENTICATION_SSO_CAS_VERSION", conf.getString("authentication.sso.casVersion")).toShort
      AUTHENTICATION_SSO_CUSTOM_PARAMETERS_USER_DETAILS = fromEnv("AUTHENTICATION_SSO_CUSTOM_PARAMETERS__USER_DETAILS", conf.getString("authentication.sso.customParameters.userDetails"))
      AUTHENTICATION_SSO_USER_ATTRIBUTES_EMAIL = fromEnv("AUTHENTICATION_SSO_USER_ATTRIBUTES__EMAIL", conf.getString("authentication.sso.userAttributes.email"))
      AUTHENTICATION_SSO_USER_ATTRIBUTES_FIRST_NAME = fromEnv("AUTHENTICATION_SSO_USER_ATTRIBUTES__FIRST_NAME", conf.getString("authentication.sso.userAttributes.firstName"))
      AUTHENTICATION_SSO_USER_ATTRIBUTES_LAST_NAME = fromEnv("AUTHENTICATION_SSO_USER_ATTRIBUTES__LAST_NAME", conf.getString("authentication.sso.userAttributes.lastName"))
      AUTHENTICATION_SSO_USER_ATTRIBUTES_AUTHENTICATION_LEVEL = fromEnv("AUTHENTICATION_SSO_USER_ATTRIBUTES__AUTHENTICATION_LEVEL", conf.getString("authentication.sso.userAttributes.authenticationLevel"))
      AUTHENTICATION_SSO_TICKET_VALIDATION_URL_SUFFIX = fromEnv("AUTHENTICATION_SSO_TICKET_VALIDATION_URL_SUFFIX", conf.getString("authentication.sso.ticketValidationUrlSuffix"))
      // OIDC-specific properties
      AUTHENTICATION_SSO_CLIENT_ID = fromEnv("AUTHENTICATION_SSO_CLIENT_ID", conf.getString("authentication.sso.clientId"))
      AUTHENTICATION_SSO_CLIENT_SECRET = fromEnv("AUTHENTICATION_SSO_CLIENT_SECRET", conf.getString("authentication.sso.clientSecret"))
      AUTHENTICATION_SSO_CLIENT_AUTHENTICATION_METHOD = fromEnv("AUTHENTICATION_SSO_CLIENT_AUTHENTICATION_METHOD", conf.getString("authentication.sso.clientAuthenticationMethod"))
      AUTHENTICATION_SSO_DISCOVERY_URI = fromEnv("AUTHENTICATION_SSO_DISCOVERY_URI", conf.getString("authentication.sso.discoveryUri"))
      AUTHENTICATION_SSO_SCOPE = fromEnv("AUTHENTICATION_SSO_SCOPE", conf.getString("authentication.sso.scope"))
      AUTHENTICATION_SSO_USE_NONCE = fromEnv("AUTHENTICATION_SSO_USE_NONCE", conf.getString("authentication.sso.useNonce")).toBoolean
      AUTHENTICATION_SSO_PREFERRED_JWS_ALGORITHM = Option(fromEnv("AUTHENTICATION_SSO_PREFERRED_JWS_ALGORITHM", "")).filter(StringUtils.isNotBlank)
      AUTHENTICATION_SSO_RESPONSE_TYPE = Option(fromEnv("AUTHENTICATION_SSO_RESPONSE_TYPE", "")).filter(StringUtils.isNotBlank)
      AUTHENTICATION_SSO_RESPONSE_MODE = Option(fromEnv("AUTHENTICATION_SSO_RESPONSE_MODE", "")).filter(StringUtils.isNotBlank)
      // LDAP-specific properties
      AUTHENTICATION_SSO_SERVER_URL = fromEnv("AUTHENTICATION_SSO_SERVER_URL", conf.getString("authentication.sso.serverUrl"))
      AUTHENTICATION_SSO_CONNECTION_DN = fromEnv("AUTHENTICATION_SSO_CONNECTION_DN", conf.getString("authentication.sso.connectionDn"))
      AUTHENTICATION_SSO_CONNECTION_PASSWORD = fromEnv("AUTHENTICATION_SSO_CONNECTION_PASSWORD", conf.getString("authentication.sso.connectionPassword"))
      AUTHENTICATION_SSO_USER_DN = fromEnv("AUTHENTICATION_SSO_USER_DN", conf.getString("authentication.sso.userDn"))
      AUTHENTICATION_SSO_ATTRIBUTE_FIRST_NAME = fromEnv("AUTHENTICATION_SSO_ATTRIBUTE_FIRST_NAME", conf.getString("authentication.sso.attributeFirstName"))
      AUTHENTICATION_SSO_ATTRIBUTE_LAST_NAME = fromEnv("AUTHENTICATION_SSO_ATTRIBUTE_LAST_NAME", conf.getString("authentication.sso.attributeLastName"))
      AUTHENTICATION_SSO_ATTRIBUTE_USER_ID = fromEnv("AUTHENTICATION_SSO_ATTRIBUTE_USER_ID", conf.getString("authentication.sso.attributeUserId"))
      AUTHENTICATION_SSO_ATTRIBUTE_EMAIL = fromEnv("AUTHENTICATION_SSO_ATTRIBUTE_EMAIL", conf.getString("authentication.sso.attributeEmail"))
      /*
       * SSO related configuration - END
       */
      /*
       * Custom HTTP header names - START
       */
      HEADER_NAME_AUTHENTICATION_COOKIE_PATH = fromEnv("HEADER_NAME_AUTHENTICATION_COOKIE_PATH", "ITB-PATH")
      HEADER_NAME_ITB_API_KEY = fromEnv("HEADER_NAME_ITB_API_KEY", "ITB-API-KEY")
      val headerList = mutable.LinkedHashSet("Authorization", "Origin", "X-Requested-With", "Content-Type", "Accept", "X-Custom-Header", "ITB_API_KEY")
      headerList.add(HEADER_NAME_ITB_API_KEY)
      headerList.add(HEADER_NAME_AUTHENTICATION_COOKIE_PATH)
      HEADERS_FOR_CORS_FILTERING = headerList.mkString(",")
      /*
       * Custom HTTP header names - END
       */
      DEMOS_ENABLED = fromEnv("DEMOS_ENABLED", conf.getString("demos.enabled")).toBoolean
      DEMOS_ACCOUNT = fromEnv("DEMOS_ACCOUNT", conf.getString("demos.account")).toLong

      REGISTRATION_ENABLED = fromEnv("REGISTRATION_ENABLED", conf.getString("registration.enabled")).toBoolean
      STARTUP_WIZARD_ENABLED = fromEnv("STARTUP_WIZARD_ENABLED", conf.getString("startupWizard.enabled")).toBoolean
      USAGE_TIPS_CONFIGURATION = USAGE_TIPS_CONFIGURATION.copy(enabled = fromEnv("USAGE_TIPS_ENABLED", conf.getString("usageTips.enabled")).toBoolean)
      TESTBED_HOME_LINK = fromEnv("TESTBED_HOME_LINK", TESTBED_HOME_LINK)

      SAVED_FILE_MAX_SIZE = fromEnv("SAVED_FILE_MAX_SIZE", SAVED_FILE_MAX_SIZE.toString).toLong

      GUIDES_EULOGIN_USE = fromEnv("GUIDES_EULOGIN_USE", conf.getString("guides.eulogin.use"))
      GUIDES_EULOGIN_MIGRATION = fromEnv("GUIDES_EULOGIN_MIGRATION", conf.getString("guides.eulogin.migration"))

      // Input sanitiser - START
      INPUT_SANITIZER_ENABLED = fromEnv("INPUT_SANITIZER__ENABLED", conf.getString("inputSanitizer.enabled")).toBoolean
      val sanitizerMethodsToCheck = fromEnv("INPUT_SANITIZER__METHODS_TO_CHECK", conf.getString("inputSanitizer.methodsToCheck"))
      tempSet = new scala.collection.mutable.HashSet[String]()
      sanitizerMethodsToCheck.split(",").map(_.trim).foreach{ method =>
        tempSet += method
      }
      INPUT_SANITIZER_METHODS_TO_CHECK = tempSet.toSet
      INPUT_SANITIZER_DEFAULT_BLACKLIST_EXPRESSION = new Regex(fromEnv("INPUT_SANITIZER__DEFAULT_BLACKLIST_EXPRESSION", conf.getString("inputSanitizer.defaultBlacklistExpression")))
      val sanitizerExpressionsConfig = conf.getObjectList("inputSanitizer.parameterWhitelistExpressions")
      if (sanitizerExpressionsConfig == null) {
        INPUT_SANITIZER_PARAMETER_WHITELIST_EXPRESSIONS = Map()
      } else {
        val tempMap: scala.collection.mutable.Map[String, Regex] = scala.collection.mutable.Map()
        sanitizerExpressionsConfig.forEach { entry =>
          entry.entrySet().forEach { mapping =>
            tempMap(mapping.getKey) = new Regex(mapping.getValue.unwrapped.asInstanceOf[String])
          }
        }
        INPUT_SANITIZER_PARAMETER_WHITELIST_EXPRESSIONS = tempMap.iterator.toMap
      }
      FIXED_CASE_LANGUAGES = conf.getStringList("itb.i18n.fixedCaseLanguages").asScala.map(_.trim.toLowerCase).toSet
      val sanitizerSkipped = conf.getStringList("inputSanitizer.parametersToSkip")
      if (sanitizerSkipped == null) {
        INPUT_SANITIZER_PARAMETERS_TO_SKIP = Set()
      } else {
        INPUT_SANITIZER_PARAMETERS_TO_SKIP = sanitizerSkipped.asScala.toSet
      }
      val sanitizerJsonParameters = conf.getStringList("inputSanitizer.parametersAsJson")
      if (sanitizerJsonParameters == null) {
        INPUT_SANITIZER_PARAMETERS_AS_JSON = Set()
      } else {
        INPUT_SANITIZER_PARAMETERS_AS_JSON = sanitizerJsonParameters.asScala.toSet
      }
      // Input sanitiser - END

      DATA_ARCHIVE_KEY = fromEnv("DATA_ARCHIVE_KEY", conf.getString("dataArchive.key"))
      DATA_ARCHIVE_OPTIONS = SandboxImportOptions.parse(sys.env.get)
      DATA_WEB_INIT_ENABLED = fromEnv("DATA_WEB_INIT_ENABLED", "false").toBoolean
      TEST_SESSION_ARCHIVE_THRESHOLD = fromEnv("TEST_SESSION_ARCHIVE_THRESHOLD", conf.getString("testsession.archive.threshold")).toInt
      TEST_SESSION_EMBEDDED_REPORT_DATA_THRESHOLD = fromEnv("TEST_SESSION_EMBEDDED_REPORT_DATA_THRESHOLD", conf.getString("testsession.embeddedReportData.threshold")).toLong
      PASSWORD_COMPLEXITY_RULE_REGEX = new Regex(conf.getString("passwordComplexityRule"))
      AUTOMATION_API_ENABLED = fromEnv("AUTOMATION_API_ENABLED", "false").toBoolean
      // Master API key
      val masterApiKey = fromEnv("AUTOMATION_API_MASTER_KEY", conf.getString("masterApiKey"))
      if (StringUtils.isNotBlank(masterApiKey)) {
        AUTOMATION_API_MASTER_KEY = Some(masterApiKey.trim)
      }
      // Development API key
      val developmentApiKey = fromEnv("AUTOMATION_API_DEVELOPMENT_KEY", conf.getString("developmentApiKey"))
      if (StringUtils.isNotBlank(developmentApiKey)) {
        AUTOMATION_API_DEVELOPMENT_KEY = Some(developmentApiKey.trim)
      }
      // Session cookie
      SESSION_COOKIE_SECURE = fromEnv("SESSION_SECURE", conf.getString("play.http.session.secure")).toBoolean
      // Max test cases to include in detailed conformance statement reports.
      CONFORMANCE_STATEMENT_REPORT_MAX_TEST_CASES = fromEnv("CONFORMANCE_STATEMENT_REPORT_MAX_TEST_CASES", "100").toInt
      // Software version check - START
      SOFTWARE_VERSION_CHECK_ENABLED = fromEnv("SOFTWARE_VERSION_CHECK_ENABLED", "false").toBoolean
      SOFTWARE_VERSION_CHECK_INFO_URL = fromEnv("SOFTWARE_VERSION_CHECK_INFO_URL", conf.getString("softwareVersionCheck.statusUrl"))
      SOFTWARE_VERSION_CHECK_JWKS_URL = fromEnv("SOFTWARE_VERSION_CHECK_JWKS_URL", conf.getString("softwareVersionCheck.jwksUrl"))
      // Software version check - END
      // Test service callbacks - START
      TEST_SERVICE_CALLBACKS_ENABLED = fromEnv("TEST_SERVICE_CALLBACKS_ENABLED", "true").toBoolean
      TEST_SERVICE_CALLBACKS_SOAP_ENABLED = fromEnv("TEST_SERVICE_CALLBACKS_SOAP_ENABLED", "true").toBoolean && TEST_SERVICE_CALLBACKS_ENABLED
      TEST_SERVICE_CALLBACKS_REST_ENABLED = fromEnv("TEST_SERVICE_CALLBACKS_REST_ENABLED", "true").toBoolean && TEST_SERVICE_CALLBACKS_ENABLED
      TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED = fromEnv("TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED", "false").toBoolean && TEST_SERVICE_CALLBACKS_ENABLED
      TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL = fromEnv("TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL", "false").toBoolean && TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED
      // Test service callbacks - END
      // Test suite deploy from URI - allowed base URIs whitelist (overrides the SSRF blacklist for internal hosts)
      TESTSUITE_DEPLOY_ALLOWED_URIS = Option(fromEnv(TESTSUITE_DEPLOY_ALLOWED_URIS_NAME, null))
        .map(_.split(",").map(_.trim).filter(_.nonEmpty).toSet)
        .getOrElse(Set.empty)
      _IS_LOADED = true
    }
  }

  private def fromEnv(propertyName: String, default: String): String = {
    sys.env.getOrElse(propertyName, default)
  }

  def restApiSwaggerLink(): Option[String] = {
    if (Configurations.AUTOMATION_API_ENABLED) {
      Some(Configurations.API_PREFIX + "/rest/swagger")
    } else {
      None
    }
  }

  def restApiJsonLink(): Option[String] = {
    if (Configurations.AUTOMATION_API_ENABLED) {
      Some(API_PUBLIC_PREFIX)
    } else {
      None
    }
  }

  private def replaceUserGuideRelease(link: String): String = {
    val versionNumberForDocs = if (Constants.VersionNumber.toLowerCase().contains("snapshot")) {
      "latest"
    } else {
      Constants.VersionNumber
    }
    link.replace("{RELEASE}", versionNumberForDocs)
  }

}
