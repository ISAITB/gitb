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

import actors.TestEngineSettingsUpdateActor
import actors.TestEngineSettingsUpdateActor.PushSettings
import config.Configurations
import managers.SystemConfigurationManager.ThemeStatus
import managers.ratelimit.RateLimitManager
import models.Enums.UserRole
import models._
import models.health.SoftwareVersionCheckSettings
import models.theme.{Theme, ThemeFiles}
import org.apache.commons.io.{FileUtils, FilenameUtils}
import org.apache.commons.lang3.{StringUtils, Strings}
import org.apache.pekko.actor.{ActorRef, ActorSystem}
import org.slf4j.{Logger, LoggerFactory}
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import play.api.libs.json.{JsObject, JsString, Json}
import slick.collection.heterogeneous.HNil
import utils._

import java.io.File
import java.nio.file.Files
import java.sql.Timestamp
import java.time.temporal.ChronoUnit
import java.time.Duration
import java.util.{Calendar, UUID}
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future, Promise}
import scala.util.{Failure, Success, Using}

object SystemConfigurationManager {

  case class ThemeStatus(activeTheme: Option[Theme], environmentTheme: Option[Theme], defaultTheme: Option[Theme])

}

@Singleton
class SystemConfigurationManager @Inject() (testResultManager: TestResultManager,
                                            testExecutionManager: TestExecutionManager,
                                            repositoryUtils: RepositoryUtils,
                                            rateLimitManager: RateLimitManager,
                                            actorSystem: ActorSystem,
                                            testbedClient: TestbedBackendClient,
                                            i18nManager: I18nManager,
                                            dbConfigProvider: DatabaseConfigProvider)
                                           (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  private final val logger: Logger = LoggerFactory.getLogger(classOf[SystemConfigurationManager])
  private final val editableSystemConfigurationTypes = Set(
    Constants.SessionAliveTime, Constants.RestApiEnabled, Constants.RestApiAdminKey, Constants.RestApiDevelopmentKey, Constants.RestApiRateLimits, Constants.SelfRegistrationEnabled,
    Constants.DemoAccount, Constants.WelcomeMessage, Constants.WelcomeMessageHidden, Constants.AccountRetentionPeriod,
    Constants.EmailSettings, Constants.SoftwareVersionCheck, Constants.WelcomeTexts, Constants.StartupWizard, Constants.UsageTips,
    Constants.TestServiceCallbacks, Constants.ReportSettings, Constants.LanguageSettings
  )
  // Configuration types whose value changes need to be pushed eagerly to the test engine (gitb-srv).
  private final val testEngineNotifiedConfigurationTypes = Set(Constants.TestServiceCallbacks)

  private var activeThemeId: Option[Long] = None
  private var activeThemeCss: Option[String] = None
  private var activeThemeFavicon: Option[String] = None
  private var defaultEmailSettings: Option[EmailSettings] = None
  private var defaultSoftwareVersionCheckSettings: Option[SoftwareVersionCheckSettings] = None
  private var defaultTestEngineCallbackSettings: Option[TestEngineCallbackSettings] = None
  private var testEngineSettingsUpdateActor: Option[ActorRef] = None

  private def getTestEngineSettingsUpdateActor(): ActorRef = {
    if (testEngineSettingsUpdateActor.isEmpty) {
      testEngineSettingsUpdateActor = Some(
        actorSystem
          .actorSelection("/user/"+TestEngineSettingsUpdateActor.actorName)
          .resolveOne(Duration.of(5, ChronoUnit.SECONDS))
          .toCompletableFuture
          .get()
      )
    }
    testEngineSettingsUpdateActor.get
  }

  /**
   * Push the latest global settings that the test engine (gitb-srv) needs to be aware of, so that they are applied
   * as soon as possible rather than waiting for the next test session to be initiated (through which they are also
   * always propagated as a fallback).
   */
  def notifyTestEngineOfUpdatedSettings(): Unit = {
    getTestEngineSettingsUpdateActor() ! PushSettings(TypedActorConfiguration.fromSettings())
  }

  private def constructLogoPath(themeId: Long, partialLogoPath: String): String = {
    // We go up two levels as URLs are relative to the CSS defining them which here is under "/api/theme/
    val path = new StringBuilder("url('../../")
    if (!isBuiltInThemeResource(partialLogoPath)) {
      path.append("api/theme/resource/").append(themeId).append("/")
    }
    path.append(Strings.CS.removeStart(partialLogoPath, "/"))
      .append("')")
      .toString()
  }

  def getThemeResource(themeId: Long, resourceName: String): Future[Option[File]] = {
    Future.successful {
      repositoryUtils.getThemeResource(themeId, resourceName)
    }
  }

  private [managers] def getOrSetActiveTheme(): DBIO[ThemeStatus] = {
    for {
      activeTheme <- PersistenceSchema.themes
        .filter(_.active === true)
        .result.headOption
      environmentTheme <- {
        if (activeTheme.isDefined) {
          DBIO.successful(None)
        } else if (sys.env.contains(Constants.EnvironmentTheme)) {
          PersistenceSchema.themes.filter(_.key === sys.env(Constants.EnvironmentTheme)).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
      defaultTheme <- {
        if (activeTheme.isDefined || environmentTheme.isDefined) {
          DBIO.successful(None)
        } else {
          PersistenceSchema.themes.filter(_.key === Constants.DefaultTheme).result.headOption
        }
      }
      // In case we have a environment-based or default theme mark it as active.
      _ <- {
        var themeIdToActivate: Option[Long] = None
        if (activeTheme.isEmpty) {
          if (environmentTheme.isDefined) {
            themeIdToActivate = Some(environmentTheme.get.id)
          } else if (defaultTheme.isDefined) {
            themeIdToActivate = Some(defaultTheme.get.id)
          }
        }
        if (themeIdToActivate.isDefined) {
          PersistenceSchema.themes.filter(_.id === themeIdToActivate.get).map(_.active).update(true)
        } else {
          DBIO.successful(())
        }
      }
    } yield ThemeStatus(activeTheme, environmentTheme, defaultTheme)
  }

  private [managers] def reloadThemeCssInternal(themeData: ThemeStatus): DBIO[Unit] = {
    val themeToUse = if (themeData.activeTheme.isDefined) {
      logger.info(s"Loaded theme [${themeData.activeTheme.get.key}] marked as active.")
      themeData.activeTheme.get
    } else if (themeData.environmentTheme.isDefined) {
      logger.info(s"Loaded theme [${themeData.environmentTheme.get.key}] selected via environment variable.")
      themeData.environmentTheme.get
    } else {
      logger.info("Loaded default theme.")
      themeData.defaultTheme.get
    }
    val cssContent = ":root {" +
      "  --itb-separator-title-color: " + themeToUse.separatorTitleColor + ";\n" +
      "  --itb-modal-title-color: " + themeToUse.modalTitleColor + ";\n" +
      "  --itb-table-title-color: " + themeToUse.tableTitleColor + ";\n" +
      "  --itb-card-title-color: " + themeToUse.cardTitleColor + ";\n" +
      "  --itb-page-title-color: " + themeToUse.pageTitleColor + ";\n" +
      "  --itb-heading-color: " + themeToUse.headingColor + ";\n" +
      "  --itb-tab-link-color: " + themeToUse.tabLinkColor + ";\n" +
      "  --itb-footer-text-color: " + themeToUse.footerTextColor + ";\n" +
      "  --itb-header-background-color: " + themeToUse.headerBackgroundColor + ";\n" +
      "  --itb-header-border-color: " + themeToUse.headerBorderColor + ";\n" +
      "  --itb-header-separator-color: " + themeToUse.headerSeparatorColor + ";\n" +
      "  --itb-header-logo-path: " + constructLogoPath(themeToUse.id, themeToUse.headerLogoPath) + ";\n" +
      "  --itb-footer-background-color: " + themeToUse.footerBackgroundColor + ";\n" +
      "  --itb-footer-border-color: " + themeToUse.footerBorderColor + ";\n" +
      "  --itb-footer-logo-path: " + constructLogoPath(themeToUse.id, themeToUse.footerLogoPath) + ";\n" +
      "  --itb-footer-logo-display: " + themeToUse.footerLogoDisplay + ";\n" +
      "  --itb-btn-primary-color: " + themeToUse.primaryButtonColor + ";\n" +
      "  --itb-btn-primary-label-color: " + themeToUse.primaryButtonLabelColor + ";\n" +
      "  --itb-btn-primary-hover-color: " + themeToUse.primaryButtonHoverColor + ";\n" +
      "  --itb-btn-primary-active-color: " + themeToUse.primaryButtonActiveColor + ";\n" +
      "  --itb-btn-secondary-color: " + themeToUse.secondaryButtonColor + ";\n" +
      "  --itb-btn-secondary-label-color: " + themeToUse.secondaryButtonLabelColor + ";\n" +
      "  --itb-btn-secondary-hover-color: " + themeToUse.secondaryButtonHoverColor + ";\n" +
      "  --itb-btn-secondary-active-color: " + themeToUse.secondaryButtonActiveColor + ";\n" +
      "  --itb-welcome-login-color: " + themeToUse.welcomeLoginColor + ";\n" +
      "  --itb-welcome-login-label-color: " + themeToUse.welcomeLoginLabelColor + ";\n" +
      "  --itb-welcome-option-label-color: " + themeToUse.welcomeOptionLabelColor + ";\n" +
      "  --itb-alert-info-background-color: " + themeToUse.alertInfoBackgroundColor + ";\n" +
      "  --itb-alert-info-text-color: " + themeToUse.alertInfoTextColor + ";\n" +
      "  --itb-alert-info-border-color: " + themeToUse.alertInfoBorderColor + ";\n" +
      "}"
    activeThemeCss = Some(cssContent)
    activeThemeFavicon = Some(themeToUse.faviconPath)
    activeThemeId = Some(themeToUse.id)
    DBIO.successful(())
  }

  def reloadThemeCss(): Future[Unit] = {
    DB.run(getOrSetActiveTheme().flatMap(reloadThemeCssInternal).transactionally)
  }

  def getActiveThemeId(): Future[Long] = {
    if (activeThemeId.isEmpty) {
      reloadThemeCss().map { _ =>
        activeThemeId.get
      }
    } else {
      Future.successful {
        activeThemeId.get
      }
    }
  }

  def getCssForActiveTheme(): Future[String] = {
    if (activeThemeCss.isEmpty) {
      reloadThemeCss().map { _ =>
        activeThemeCss.get
      }
    } else {
      Future.successful {
        activeThemeCss.get
      }
    }
  }

  def getFaviconPath(): Future[String] = {
    if (activeThemeFavicon.isEmpty) {
      reloadThemeCss().map { _ =>
        activeThemeFavicon.get
      }
    } else {
      Future.successful {
        activeThemeFavicon.get
      }
    }
  }

  def getSystemConfigurationAsync(name: String): Future[Option[SystemConfigurations]] = {
    DB.run(PersistenceSchema.systemConfigurations.filter(_.name === name).result.headOption)
  }

  /**
   * Gets system config by name
   */
  def getSystemConfiguration(name: String): Future[Option[SystemConfigurations]] = {
    DB.run(PersistenceSchema.systemConfigurations.filter(_.name === name).result.headOption)
  }

  def getEditableSystemConfigurationValues(onlyPersisted: Boolean = false): Future[List[SystemConfigurationsWithEnvironment]] = {
    DB.run(
      PersistenceSchema.systemConfigurations
        .filter(_.name inSet editableSystemConfigurationTypes)
        .map(x => (x.name, x.parameter))
        .result
    ).map { results =>
      var persistedConfigs = results.map(x => SystemConfigurationsWithEnvironment(SystemConfigurations(x._1, x._2, None), defaultSetting = false, environmentSetting = false)).toList
      if (!onlyPersisted) {
        val restApiEnabledConfig = persistedConfigs.find(config => config.config.name == Constants.RestApiEnabled)
        val demoAccountConfig = persistedConfigs.find(config => config.config.name == Constants.DemoAccount)
        val selfRegistrationConfig = persistedConfigs.find(config => config.config.name == Constants.SelfRegistrationEnabled)
        val startupWizardConfig = persistedConfigs.find(config => config.config.name == Constants.StartupWizard)
        val usageTipsConfig = persistedConfigs.find(config => config.config.name == Constants.UsageTips)
        val welcomeMessageConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeMessage)
        val welcomeHiddenConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeMessageHidden)
        val welcomeTextsConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeTexts)
        val emailSettingsConfig = persistedConfigs.find(config => config.config.name == Constants.EmailSettings)
        val softwareVersionCheckConfig = persistedConfigs.find(config => config.config.name == Constants.SoftwareVersionCheck)
        val testEngineCallbacksConfig = persistedConfigs.find(config => config.config.name == Constants.TestServiceCallbacks)
        val rateLimitConfig = persistedConfigs.find(config => config.config.name == Constants.RestApiRateLimits)
        val reportSettingsConfig = persistedConfigs.find(config => config.config.name == Constants.ReportSettings)
        val languageSettingsConfig = persistedConfigs.find(config => config.config.name == Constants.LanguageSettings)
        if (languageSettingsConfig.isEmpty || languageSettingsConfig.get.config.parameter.isEmpty) {
          persistedConfigs = persistedConfigs.filterNot(config => config.config.name == Constants.LanguageSettings) :+
            SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.LanguageSettings, Some(JsonUtil.jsLanguageSettings(LanguageSettings.fromEnvironment()).toString()), None), defaultSetting = true, environmentSetting = sys.env.contains("DEFAULT_LANGUAGE") || sys.env.contains("AVAILABLE_LANGUAGES"))
        }
        if (restApiEnabledConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.RestApiEnabled, Some(Configurations.AUTOMATION_API_ENABLED.toString), None), defaultSetting = true, environmentSetting = sys.env.contains("AUTOMATION_API_ENABLED"))
        }
        if (selfRegistrationConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.SelfRegistrationEnabled, Some(Configurations.REGISTRATION_ENABLED.toString), None), defaultSetting = true, environmentSetting = sys.env.contains("REGISTRATION_ENABLED"))
        }
        if (startupWizardConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.StartupWizard, Some(Configurations.STARTUP_WIZARD_ENABLED.toString), None), defaultSetting = true, environmentSetting = sys.env.contains("STARTUP_WIZARD_ENABLED"))
        }
        if (usageTipsConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.UsageTips, Some(JsonUtil.serializeUsageTipsConfiguration(Configurations.USAGE_TIPS_CONFIGURATION).toString), None), defaultSetting = true, environmentSetting = sys.env.contains("USAGE_TIPS_ENABLED"))
        }
        if (demoAccountConfig.isEmpty) {
          if (Configurations.DEMOS_ENABLED && Configurations.DEMOS_ACCOUNT != -1) {
            persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.DemoAccount, Some(Configurations.DEMOS_ACCOUNT.toString), None), defaultSetting = true, environmentSetting = sys.env.contains("DEMOS_ENABLED") && sys.env.contains("DEMOS_ACCOUNT"))
          } else {
            persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.DemoAccount, None, None), defaultSetting = true, environmentSetting = sys.env.contains("DEMOS_ENABLED") || sys.env.contains("DEMOS_ACCOUNT"))
          }
        } else if (demoAccountConfig.get.config.parameter.nonEmpty && demoAccountConfig.get.config.parameter.get.toLong != Configurations.DEMOS_ACCOUNT) {
          // Invalid ID configured in the DB.
          persistedConfigs = persistedConfigs.filterNot(config => config.config.name == Constants.DemoAccount)
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.DemoAccount, None, None), defaultSetting = true, environmentSetting = sys.env.contains("DEMOS_ENABLED") || sys.env.contains("DEMOS_ACCOUNT"))
        }
        if (welcomeMessageConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeMessage, Some(Configurations.WELCOME_MESSAGE_DEFAULT), None), defaultSetting = true, environmentSetting = false)
        }
        if (welcomeHiddenConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeMessageHidden, Some("false"), None), defaultSetting = true, environmentSetting = false)
        }
        if (welcomeTextsConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeTexts, Some(JsonUtil.jsWelcomeTexts(WelcomeTexts.defaultConfiguration()).toString()), None), defaultSetting = true, environmentSetting = false)
        } else if (welcomeTextsConfig.get.config.parameter.isDefined) {
          // Always re-serialize through jsWelcomeTexts (rather than passing the persisted JSON through
          // as-is) so that every text is always reported, even for a partial value (e.g. one written by
          // the V154 migration, or predating a text added after it was last saved).
          val backfilledTexts = JsonUtil.parseJsWelcomeTexts(welcomeTextsConfig.get.config.parameter.get)
          persistedConfigs = persistedConfigs.filterNot(config => config.config.name == Constants.WelcomeTexts) :+
            SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeTexts, Some(JsonUtil.jsWelcomeTexts(backfilledTexts).toString()), None), defaultSetting = false, environmentSetting = false)
        }
        if (emailSettingsConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.EmailSettings, Some(JsonUtil.jsEmailSettings(EmailSettings.fromEnvironment()).toString()), None), defaultSetting = true, environmentSetting = sys.env.contains("EMAIL_ENABLED"))
        }
        if (softwareVersionCheckConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.SoftwareVersionCheck, Some(JsonUtil.jsSoftwareVersionCheckSettings(SoftwareVersionCheckSettings.fromEnvironment()).toString()), None), defaultSetting = true, environmentSetting = sys.env.contains("SOFTWARE_VERSION_CHECK_ENABLED"))
        }
        if (testEngineCallbacksConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.TestServiceCallbacks, Some(JsonUtil.jsTestEngineCallbackSettings(TestEngineCallbackSettings.fromEnvironment()).toString()), None), defaultSetting = true, environmentSetting = sys.env.contains("TEST_SERVICE_CALLBACKS_ENABLED"))
        }
        if (rateLimitConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.RestApiRateLimits, Some(JsonUtil.jsRestApiLimits(RestApiLimits.defaultSettings(), withDescriptions = false).toString()), None), defaultSetting = true, environmentSetting = false)
        }
        if (reportSettingsConfig.isEmpty) {
          persistedConfigs = persistedConfigs :+ SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.ReportSettings, Some(JsonUtil.jsReportSettings(ReportSettings(
            enabled = false,
            fileNameExpressions = Configurations.REPORT_NAMING_EXPRESSIONS,
            timeZone = Some(Configurations.TIME_ZONE.getId),
            dateFormat = Some(Configurations.DATE_FORMAT_DATE),
            dateTimeFormat = Some(Configurations.DATE_FORMAT_DATETIME),
            dateFileFormat = Some(Configurations.DATE_FORMAT_DATE_FILE)
          )).toString()), None), defaultSetting = true, environmentSetting = false)
        } else if (reportSettingsConfig.get.config.parameter.isDefined) {
          // Always re-serialize through jsReportSettings (rather than passing the persisted JSON through
          // as-is) so that a time zone, date formats, and a naming expression for every report type are
          // always reported. Backfilling older persisted settings that predate these properties, or that
          // predate a report type added after the settings were last saved.
          val parsedSettings = JsonUtil.parseJsReportSettings(reportSettingsConfig.get.config.parameter.get)
          val backfilledSettings = parsedSettings.copy(
            timeZone = Some(parsedSettings.timeZone.getOrElse(Configurations.TIME_ZONE.getId)),
            dateFormat = Some(parsedSettings.dateFormat.getOrElse(Configurations.DATE_FORMAT_DATE)),
            dateTimeFormat = Some(parsedSettings.dateTimeFormat.getOrElse(Configurations.DATE_FORMAT_DATETIME)),
            dateFileFormat = Some(parsedSettings.dateFileFormat.getOrElse(Configurations.DATE_FORMAT_DATE_FILE))
          )
          persistedConfigs = persistedConfigs.filterNot(config => config.config.name == Constants.ReportSettings) :+
            SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.ReportSettings, Some(JsonUtil.jsReportSettings(backfilledSettings).toString()), None), defaultSetting = false, environmentSetting = false)
        }
      }
      persistedConfigs
    }
  }

  def isEditableSystemParameter(name: String): Boolean = {
    editableSystemConfigurationTypes.contains(name)
  }

  def updateSystemParameters(configs: Iterable[SystemConfigurations]): Future[Iterable[SystemConfigurationsWithEnvironment]] = {
    val action = for {
      updates <- DBIO.sequence {
        configs.map { config =>
          updateSystemParameterInternal(config.name, config.parameter, applySetting = true)
        }
      }
    } yield updates
    DB.run(action.transactionally).map { results =>
      if (configs.exists(config => testEngineNotifiedConfigurationTypes.contains(config.name))) {
        notifyTestEngineOfUpdatedSettings()
      }
      results.filter(result => result.isDefined).map(_.get)
    }
  }

  /**
   * Set system parameter
   */
  def updateSystemParameter(name: String, value: Option[String] = None): Future[Option[SystemConfigurationsWithEnvironment]] = {
    DB.run(updateSystemParameterInternal(name, value, applySetting = true).transactionally).map { result =>
      if (testEngineNotifiedConfigurationTypes.contains(name)) {
        notifyTestEngineOfUpdatedSettings()
      }
      result
    }
  }

  private def processReceivedEmailSettings(jsonString: String): EmailSettings = {
    var settings = JsonUtil.parseJsEmailSettings(jsonString)
    if (settings.authEnabled.isDefined && settings.authEnabled.get) {
      // We have authentication.
      if (settings.authPassword.isDefined) {
        // Encrypt the SMTP password at rest.
        settings = settings.withPassword(MimeUtil.encryptString(settings.authPassword.get))
      } else if (Configurations.EMAIL_SMTP_AUTH_PASSWORD.isDefined) {
        // A password was not submitted. This means we keep the existing value.
        settings = settings.withPassword(MimeUtil.encryptString(Configurations.EMAIL_SMTP_AUTH_PASSWORD.get))
      }
    }
    settings
  }

  private [managers] def updateSystemParameterInternal(name: String, providedValue: Option[String] = None, applySetting: Boolean): DBIO[Option[SystemConfigurationsWithEnvironment]] = {
    // Do any pre-processing as needed.
    var rateApiLimits: Option[RestApiLimits] = None
    val value = if (name == Constants.EmailSettings && providedValue.isDefined) {
      Some(JsonUtil.jsEmailSettings(processReceivedEmailSettings(providedValue.get), maskPassword = false).toString())
    } else if (name == Constants.RestApiRateLimits && providedValue.isDefined) {
      // Parse and serialize as we want to only record what we expect. Also the parsed object is used later to reset the live settings.
      rateApiLimits = Some(JsonUtil.parseJsRestApiLimits(providedValue.get, withDescriptions = false))
      Some(JsonUtil.jsRestApiLimits(rateApiLimits.get, withDescriptions = false).toString())
    } else if (name == Constants.RestApiAdminKey && providedValue.isEmpty) {
      Some(CryptoUtil.generateApiKey())
    } else if (name == Constants.RestApiDevelopmentKey && providedValue.isEmpty) {
      Some(CryptoUtil.generateApiKey())
    } else if (name == Constants.UsageTips && providedValue.isDefined) {
      var config = JsonUtil.parseJsUsageTipsConfiguration(providedValue.get)
      if (!config.enabled) {
        config = config.copy(disabledForScreens = Set())
      }
      Some(JsonUtil.serializeUsageTipsConfiguration(config).toString())
    } else if (name == Constants.ReportSettings && providedValue.isDefined) {
      val settings = JsonUtil.parseJsReportSettings(providedValue.get)
      if (settings.enabled) {
        // Only keep the setting persisted while it is enabled with custom naming expressions.
        Some(JsonUtil.jsReportSettings(settings).toString())
      } else {
        None
      }
    } else if (name == Constants.LanguageSettings && providedValue.isDefined) {
      // Parse and re-serialize so that what is stored is always valid (a default language that is also available).
      Some(JsonUtil.jsLanguageSettings(JsonUtil.parseJsLanguageSettings(providedValue.get)).toString())
    } else if (name == Constants.WelcomeTexts && providedValue.isDefined) {
      // Parse and re-serialize so that what is stored is always a complete set of texts (any missing
      // or blank property is backfilled with its built-in default).
      Some(JsonUtil.jsWelcomeTexts(JsonUtil.parseJsWelcomeTexts(providedValue.get)).toString())
    } else {
      providedValue
    }
    // Store in the DB.
    for {
      exists <- PersistenceSchema.systemConfigurations.filter(_.name === name).exists.result
      _ <- {
        if (exists) {
          if ((name == Constants.SoftwareVersionCheck || name == Constants.TestServiceCallbacks || name == Constants.WelcomeMessage || name == Constants.WelcomeMessageHidden || name == Constants.WelcomeTexts || name == Constants.EmailSettings || name == Constants.AccountRetentionPeriod || name == Constants.SessionAliveTime || name == Constants.ReportSettings || name == Constants.LanguageSettings) && value.isEmpty) {
            PersistenceSchema.systemConfigurations.filter(_.name === name).delete
          } else {
            PersistenceSchema.systemConfigurations.filter(_.name === name).map(_.parameter).update(value)
          }
        } else if ((name == Constants.WelcomeMessage || name == Constants.WelcomeMessageHidden || name == Constants.WelcomeTexts) && value.isEmpty) {
          // Reverting a welcome page setting that was never customised (e.g. because only another one
          // of the message/hidden flag/texts trio was): nothing to record. Inserting a row with a NULL
          // parameter here would make getEditableSystemConfigurationValues treat the setting as
          // persisted but unset, so the built-in defaults would stop being reported to the admin UI -
          // reachable since the "Custom welcome page content" section resets all three settings together.
          DBIO.successful(0)
        } else {
          PersistenceSchema.systemConfigurations += SystemConfigurations(name, value, None)
        }
      }
      returnValue <- if (applySetting) {
        // Now apply also to the current instance.
        name match {
          case Constants.RestApiEnabled =>
            if (value.isDefined) {
              Configurations.AUTOMATION_API_ENABLED = value.get.toBoolean
            }
            DBIO.successful(None)
          case Constants.RestApiAdminKey =>
            Configurations.AUTOMATION_API_MASTER_KEY = value
            DBIO.successful(value.map(_ => {
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.RestApiAdminKey, value, None), defaultSetting = false, environmentSetting = false)
            }))
          case Constants.RestApiDevelopmentKey =>
            Configurations.AUTOMATION_API_DEVELOPMENT_KEY = value
            repositoryUtils.updateDevelopmentApiKeyFile(value)
            DBIO.successful(value.map(_ => {
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.RestApiDevelopmentKey, value, None), defaultSetting = false, environmentSetting = false)
            }))
          case Constants.RestApiRateLimits =>
            val settings = rateApiLimits match {
              case Some(limits) => limits
              case None => RestApiLimits.defaultSettings()
            }
            rateLimitManager.reset(settings)
            DBIO.successful(value.map(_ => {
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.RestApiRateLimits, value, None), defaultSetting = false, environmentSetting = false)
            }))
          case Constants.SelfRegistrationEnabled =>
            if (value.isDefined) {
              Configurations.REGISTRATION_ENABLED = value.get.toBoolean
            }
            DBIO.successful(None)
          case Constants.StartupWizard =>
            Configurations.STARTUP_WIZARD_ENABLED = value.exists(_.toBoolean)
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.StartupWizard, Some(Configurations.STARTUP_WIZARD_ENABLED.toString), None), defaultSetting = false, environmentSetting = sys.env.contains("STARTUP_WIZARD_ENABLED"))
            ))
          case Constants.UsageTips =>
            if (value.isDefined) {
              Configurations.USAGE_TIPS_CONFIGURATION = JsonUtil.parseJsUsageTipsConfiguration(value.get)
            } else {
              Configurations.USAGE_TIPS_CONFIGURATION = UsageTipsConfiguration.defaultConfiguration()
            }
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.UsageTips, Some(JsonUtil.serializeUsageTipsConfiguration(Configurations.USAGE_TIPS_CONFIGURATION).toString()), None), defaultSetting = false, environmentSetting = sys.env.contains("USAGE_TIPS_ENABLED"))
            ))
          case Constants.DemoAccount =>
            if (value.isDefined) {
              Configurations.DEMOS_ENABLED = true
              Configurations.DEMOS_ACCOUNT = value.get.toLong
            } else {
              Configurations.DEMOS_ENABLED = false
              Configurations.DEMOS_ACCOUNT = -1
            }
            DBIO.successful(None)
          case Constants.WelcomeMessage =>
            Configurations.applyWelcomeMessage(value)
            if (value.isDefined) {
              DBIO.successful(None)
            } else {
              DBIO.successful(Some(
                SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeMessage, Some(Configurations.WELCOME_MESSAGE_DEFAULT), None), defaultSetting = true, environmentSetting = false)
              ))
            }
          case Constants.WelcomeMessageHidden =>
            val hidden = value.exists(_.toBoolean)
            Configurations.applyWelcomeMessageHidden(hidden)
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeMessageHidden, Some(hidden.toString), None), defaultSetting = value.isEmpty, environmentSetting = false)
            ))
          case Constants.WelcomeTexts =>
            if (value.isDefined) {
              Configurations.WELCOME_TEXTS = JsonUtil.parseJsWelcomeTexts(value.get)
              DBIO.successful(None)
            } else {
              Configurations.WELCOME_TEXTS = WelcomeTexts.defaultConfiguration()
              DBIO.successful(Some(
                SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.WelcomeTexts, Some(JsonUtil.jsWelcomeTexts(Configurations.WELCOME_TEXTS).toString()), None), defaultSetting = true, environmentSetting = false)
              ))
            }
          case Constants.AccountRetentionPeriod =>
            if (value.isDefined) {
              deleteInactiveUserAccountsInternal().map(_ => None)
            } else {
              DBIO.successful(None)
            }
          case Constants.EmailSettings =>
            if (value.isDefined) {
              val emailSettings = JsonUtil.parseJsEmailSettings(value.get)
              emailSettings.toEnvironment()
              testResultManager.schedulePendingTestInteractionNotifications()
              DBIO.successful(Some(
                SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.EmailSettings, Some(JsonUtil.jsEmailSettings(EmailSettings.fromEnvironment()).toString()), None), defaultSetting = false, environmentSetting = false)
              ))
            } else {
              defaultEmailSettings.foreach(_.toEnvironment())
              testResultManager.schedulePendingTestInteractionNotifications()
              DBIO.successful(Some(
                SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.EmailSettings, Some(JsonUtil.jsEmailSettings(EmailSettings.fromEnvironment()).toString()), None), defaultSetting = true, environmentSetting = sys.env.contains("EMAIL_ENABLED"))
              ))
            }
          case Constants.SoftwareVersionCheck =>
            var fromDefault = false
            var fromEnv = false
            val settings = if (value.isDefined) {
              JsonUtil.parseJsSoftwareVersionCheckSettings(value.get)
            } else {
              fromDefault = true
              fromEnv = sys.env.contains("SOFTWARE_VERSION_CHECK_ENABLED")
              defaultSoftwareVersionCheckSettings.get
            }
            settings.toEnvironment()
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.SoftwareVersionCheck, Some(JsonUtil.jsSoftwareVersionCheckSettings(settings).toString()), None), fromDefault, fromEnv)
            ))
          case Constants.TestServiceCallbacks =>
            var fromDefault = false
            var fromEnv = false
            val settings = if (value.isDefined) {
              JsonUtil.parseJsTestEngineCallbackSettings(value.get)
            } else {
              fromDefault = true
              fromEnv = sys.env.contains("TEST_SERVICE_CALLBACKS_ENABLED")
              defaultTestEngineCallbackSettings.get
            }
            settings.toEnvironment()
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.TestServiceCallbacks, Some(JsonUtil.jsTestEngineCallbackSettings(settings).toString()), None), fromDefault, fromEnv)
            ))
          case Constants.ReportSettings =>
            val settings = if (value.isDefined) {
              JsonUtil.parseJsReportSettings(value.get)
            } else {
              ReportSettings.defaultConfiguration()
            }
            Configurations.applyReportSettings(settings)
            // When not enabled, report back the built-in default expressions as a starting point for the form.
            // Always report the currently applicable time zone and date formats, so the form has values to display.
            val settingsToReport = settings.copy(
              fileNameExpressions = if (settings.enabled) settings.fileNameExpressions else Configurations.REPORT_NAMING_EXPRESSIONS,
              timeZone = Some(Configurations.TIME_ZONE.getId),
              dateFormat = Some(Configurations.DATE_FORMAT_DATE),
              dateTimeFormat = Some(Configurations.DATE_FORMAT_DATETIME),
              dateFileFormat = Some(Configurations.DATE_FORMAT_DATE_FILE)
            )
            DBIO.successful(Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.ReportSettings, Some(JsonUtil.jsReportSettings(settingsToReport).toString()), None), defaultSetting = !settings.enabled, environmentSetting = false)
            ))
          case Constants.LanguageSettings =>
            val settings = value.map(JsonUtil.parseJsLanguageSettings).getOrElse(LanguageSettings.fromEnvironment())
            Configurations.LANGUAGE_SETTINGS = settings
            for {
              // Remove from the communities' additional languages those no longer available (or that became the default).
              communityLanguages <- PersistenceSchema.communities.filter(_.languages.isDefined).map(x => (x.id, x.languages)).result
              _ <- DBIO.seq(communityLanguages.flatMap { case (communityId, stored) =>
                val cleaned = CommunityLanguages.serialise(CommunityLanguages.parse(stored))
                if (cleaned != stored) Some(PersistenceSchema.communities.filter(_.id === communityId).map(_.languages).update(cleaned)) else None
              }: _*)
            } yield Some(
              SystemConfigurationsWithEnvironment(SystemConfigurations(Constants.LanguageSettings, Some(JsonUtil.jsLanguageSettings(settings).toString()), None), defaultSetting = value.isEmpty, environmentSetting = value.isEmpty && (sys.env.contains("DEFAULT_LANGUAGE") || sys.env.contains("AVAILABLE_LANGUAGES")))
            )
          case _ => DBIO.successful(None)
        }
      } else {
        DBIO.successful(None)
      }
    } yield returnValue
  }

  def updateMasterPassword(previousPassword: Array[Char], newPassword: Array[Char]): Future[Unit] = {
    val dbAction = for {
      // Update the hashed stored value
      _ <- updateSystemParameterInternal(Constants.MasterPassword, Some(CryptoUtil.hashPassword(String.valueOf(newPassword))), applySetting = false)
      // Update domain parameters
      domainParams <- PersistenceSchema.domainParameters.filter(_.kind === "HIDDEN").filter(_.value.isDefined).map(x => (x.id, x.value)).result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        domainParams.foreach { param =>
          val q = for { p <- PersistenceSchema.domainParameters if p.id === param._1 } yield p.value
          actions += q.update(Some(MimeUtil.encryptString(MimeUtil.decryptString(param._2.get, previousPassword), newPassword)))
        }
        toDBIO(actions)
      }
      // Update organisation parameters
      orgParams <- PersistenceSchema.organisationParameterValues
                    .join(PersistenceSchema.organisationParameters).on(_.parameter === _.id)
                    .filter(_._2.kind === PropertyKind.SECRET)
                    .map(x => (x._1.parameter, x._1.organisation, x._1.value))
                    .result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        orgParams.foreach { param =>
          val q = for { p <- PersistenceSchema.organisationParameterValues if p.parameter === param._1 && p.organisation === param._2 } yield p.value
          actions += q.update(MimeUtil.encryptString(MimeUtil.decryptString(param._3, previousPassword), newPassword))
        }
        toDBIO(actions)
      }
      // Update system parameters
      sysParams <- PersistenceSchema.systemParameterValues
                    .join(PersistenceSchema.systemParameters).on(_.parameter === _.id)
                    .filter(_._2.kind === PropertyKind.SECRET)
                    .map(x => (x._1.parameter, x._1.system, x._1.value))
                    .result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        sysParams.foreach { param =>
          val q = for { p <- PersistenceSchema.systemParameterValues if p.parameter === param._1 && p.system === param._2 } yield p.value
          actions += q.update(MimeUtil.encryptString(MimeUtil.decryptString(param._3, previousPassword), newPassword))
        }
        toDBIO(actions)
      }
      // Update statement parameters
      stmtParams <- PersistenceSchema.configs
                      .join(PersistenceSchema.parameters).on(_.parameter === _.id)
                      .filter(_._2.kind === PropertyKind.SECRET)
                      .map(x => (x._1.parameter, x._1.system, x._1.value))
                      .result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        stmtParams.foreach { param =>
          val q = for { p <- PersistenceSchema.configs if p.parameter === param._1 && p.system === param._2 } yield p.value
          actions += q.update(MimeUtil.encryptString(MimeUtil.decryptString(param._3, previousPassword), newPassword))
        }
        toDBIO(actions)
      }
      // Update community keystore keys
      communityKeystores <- PersistenceSchema.communityKeystores.map(x => (x.community, x.keyPassword, x.keystorePassword)).result
      _ <- {
        val actions = ListBuffer[DBIO[_]]()
        communityKeystores.foreach { keystore =>
          val q = for { c <- PersistenceSchema.communityKeystores if c.id === keystore._1 } yield (c.keyPassword, c.keystorePassword)
          actions += q.update(
            MimeUtil.encryptString(MimeUtil.decryptString(keystore._2, previousPassword), newPassword),
            MimeUtil.encryptString(MimeUtil.decryptString(keystore._3, previousPassword), newPassword)
          )
        }
        toDBIO(actions)
      }
      // Update stored SMTP settings
      emailSettings <- PersistenceSchema.systemConfigurations.filter(_.name === Constants.EmailSettings).result.headOption
      _ <- {
        if (emailSettings.isDefined && emailSettings.get.parameter.isDefined) {
          val existingSettings = JsonUtil.parseJsEmailSettings(emailSettings.get.parameter.get)
          if (existingSettings.authPassword.isDefined) {
            val newEncryptedSmtpPassword = MimeUtil.encryptString(MimeUtil.decryptString(existingSettings.authPassword.get, previousPassword), newPassword)
            val newEmailSettingsToStore = JsonUtil.jsEmailSettings(existingSettings.withPassword(newEncryptedSmtpPassword), maskPassword = false)
            PersistenceSchema.systemConfigurations.filter(_.name === Constants.EmailSettings).map(_.parameter).update(Some(newEmailSettingsToStore.toString()))
          } else {
            DBIO.successful(())
          }
        } else {
          DBIO.successful(())
        }
      }
    } yield ()
    DB.run(dbAction.transactionally)
  }

  def getThemes(page: Long, limit: Long): Future[SearchResult[Theme]] = {
    val queryBuilder = (forCount: Boolean) => {
      if (forCount) {
        PersistenceSchema.themes
      } else {
        PersistenceSchema.themes.sortBy(_.key.asc)
      }
    }
    DB.run(
      for {
        results <- queryBuilder(false).drop((page - 1) * limit).take(limit).result
        resultCount <- queryBuilder(true).size.result
      } yield SearchResult(results, resultCount)
    )
  }

  def getTheme(themeId: Long): Future[Theme] = {
    DB.run(PersistenceSchema.themes.filter(_.id === themeId).result).map(_.head)
  }

  def themeExists(themeKey: String, exclude: Option[Long]): Future[Boolean] = {
    DB.run(
      PersistenceSchema.themes
      .filter(_.key === themeKey)
      .filterOpt(exclude)((q, id) => q.id =!= id)
      .exists
      .result
    )
  }

  def createTheme(referenceThemeId: Long, theme: Theme, themeFiles: ThemeFiles): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = createThemeInternal(Some(referenceThemeId), theme, themeFiles, canActivateTheme = true, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).flatMap { reloadNeeded =>
      if (reloadNeeded) {
        reloadThemeCss()
      } else {
        Future.successful(())
      }
    }
  }

  def activateTheme(themeId: Long): Future[Unit] = {
    DB.run((for {
      // Deactivate previously active theme.
      _ <- PersistenceSchema.themes.filter(_.active === true).map(_.active).update(false)
      // Activate theme.
      _ <- PersistenceSchema.themes.filter(_.id === themeId).map(_.active).update(true)
    } yield ()).transactionally).map { _ =>
      reloadThemeCss()
    }
  }

  def createThemeInternal(referenceThemeId: Option[Long], theme: Theme, themeFiles: ThemeFiles, canActivateTheme: Boolean, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[Boolean] = {
    for {
      // Active status to set.
      themeToUse <- {
        if (theme.active && !canActivateTheme) {
          // Ensure the new theme is not set as active.
          DBIO.successful(theme.copy(active = false))
        } else {
          DBIO.successful(theme)
        }
      }
      // Check to see that no other theme has the same key.
      referencedThemeFiles <- {
        if (referenceThemeId.isDefined && (themeFiles.headerLogo.isEmpty || themeFiles.footerLogo.isEmpty || themeFiles.faviconFile.isEmpty)) {
          PersistenceSchema.themes.filter(_.id === referenceThemeId).map(x => (x.headerLogoPath, x.footerLogoPath, x.faviconPath)).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
      // Save the theme in the DB.
      savedTheme <- {
        val headerPathToSet = getThemeResourcePathToSave(themeFiles.headerLogo,
          determineReferencePath(referenceThemeId.isDefined, themeToUse.headerLogoPath, referencedThemeFiles.map(_._1)),
          isUpdate = false)
        val footerPathToSet = getThemeResourcePathToSave(themeFiles.footerLogo,
          determineReferencePath(referenceThemeId.isDefined, themeToUse.footerLogoPath, referencedThemeFiles.map(_._2)),
          isUpdate = false)
        val faviconPathToSet = getThemeResourcePathToSave(themeFiles.faviconFile,
          determineReferencePath(referenceThemeId.isDefined, themeToUse.faviconPath, referencedThemeFiles.map(_._3)),
          isUpdate = false)
        val themeToSave = themeToUse.withImagePaths(headerPathToSet, footerPathToSet, faviconPathToSet)
        (PersistenceSchema.insertTheme += themeToSave).map(id => themeToSave.withId(id))
      }
      // Deactivate the other active theme if this was active.
      reloadNeeded <- {
        if (savedTheme.active) {
          for {
            _ <- PersistenceSchema.themes.filter(_.id =!= savedTheme.id).filter(_.active === true).map(_.active).update(false)
            _ <- getOrSetActiveTheme()
          } yield true
        } else {
          DBIO.successful(false)
        }
      }
      // Save the theme resources on the file system.
      _ <- {
        saveThemeResourceFile(themeFiles.headerLogo, savedTheme.id, savedTheme.headerLogoPath, referenceThemeId, referencedThemeFiles.map(_._1), onSuccessCalls)
        saveThemeResourceFile(themeFiles.footerLogo, savedTheme.id, savedTheme.footerLogoPath, referenceThemeId, referencedThemeFiles.map(_._2), onSuccessCalls)
        saveThemeResourceFile(themeFiles.faviconFile, savedTheme.id, savedTheme.faviconPath, referenceThemeId, referencedThemeFiles.map(_._3), onSuccessCalls)
        DBIO.successful(())
      }
    } yield reloadNeeded
  }

  private def determineReferencePath(checkReference: Boolean, themePath: String, referencePath: Option[String]): Option[String] = {
    if (checkReference) {
      referencePath
    } else {
      // This is an import.
      Some(themePath)
    }
  }

  private def saveThemeResourceFile(providedFile: Option[NamedFile], savedThemeId: Long, savedPath: String, referenceId: Option[Long], referencePath: Option[String], onSuccessCalls: mutable.ListBuffer[() => _]): Unit = {
    if (providedFile.isDefined) {
      onSuccessCalls += (() => repositoryUtils.saveThemeResource(savedThemeId, savedPath, providedFile.get.file))
      // The provided file is a throwaway temp file that has been copied - delete it.
      onSuccessCalls += (() => FileUtils.deleteQuietly(providedFile.get.file))
    } else if (referenceId.isDefined && referencePath.isDefined && !isBuiltInThemeResource(savedPath)) {
      val referencedFile = repositoryUtils.getThemeResource(referenceId.get, referencePath.get)
      onSuccessCalls += (() => repositoryUtils.saveThemeResource(savedThemeId, savedPath, referencedFile.get))
    }
  }

  private def getThemeResourcePathToSave(providedFile: Option[NamedFile], referenceThemeFilePath: Option[String], isUpdate: Boolean): String = {
    var pathToSet: Option[String] = None
    var fileNameToProcess: Option[String] = None
    if (providedFile.isDefined) {
      fileNameToProcess = Some(providedFile.get.name)
    } else if (isUpdate || referenceThemeFilePath.isDefined && isBuiltInThemeResource(referenceThemeFilePath.get)) {
      // We are either updating a theme and keeping the resource unchanged or creating a theme and using a built-in resource. The path is left unchanged.
      pathToSet = referenceThemeFilePath
    } else {
      // We are creating a theme and reusing the reference theme's custom resource. We will make a copy of the theme resource.
      fileNameToProcess = referenceThemeFilePath
    }
    if (pathToSet.isEmpty) {
      val extension = Option(StringUtils.trimToNull(FilenameUtils.getExtension(fileNameToProcess.get)))
      pathToSet = Some(UUID.randomUUID().toString + extension.map(ext => "." + ext).getOrElse(""))
    }
    pathToSet.get
  }

  def isBuiltInThemeResource(resourcePath: String): Boolean = {
    Strings.CI.startsWith(resourcePath, "/assets/")
  }

  def adaptBuiltInThemeResourcePathForClasspathLookup(resourcePath: String): String = {
    // Built-in resource. This is exposed as "/assets/*" but to look it up on the classpath we use "public/*".
    "public/" + Strings.CI.removeStart(resourcePath, "/assets/")
  }

  def updateTheme(theme: Theme, themeFiles: ThemeFiles): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = updateThemeInternal(theme, themeFiles, canActivateTheme = true, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).flatMap { reloadNeeded =>
      if (reloadNeeded) {
        reloadThemeCss()
      } else {
        Future.successful(())
      }
    }
  }

  def updateThemeInternal(theme: Theme, themeFiles: ThemeFiles, canActivateTheme: Boolean, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[Boolean] = {
    for {
      // Look up the existing data for the theme.
      existingTheme <- PersistenceSchema.themes.filter(_.id === theme.id).filter(_.custom === true).result.headOption
      // Active status to set.
      newActiveStatus <- {
        if (canActivateTheme) {
          DBIO.successful(theme.active)
        } else {
          // Ensure there is no change to the theme's active status.
          DBIO.successful(existingTheme.exists(_.active))
        }
      }
      // Update the DB.
      resourcePathsToUse <- {
        if (existingTheme.isDefined) {
          val headerPathToUse = getThemeResourcePathToSave(themeFiles.headerLogo, Some(theme.headerLogoPath), isUpdate = true)
          val footerPathToUse = getThemeResourcePathToSave(themeFiles.footerLogo, Some(theme.footerLogoPath), isUpdate = true)
          val faviconPathToUse = getThemeResourcePathToSave(themeFiles.faviconFile, Some(theme.faviconPath), isUpdate = true)
          PersistenceSchema.themes.filter(_.id === theme.id).map(x =>
            x.key :: x.description :: x.active :: x.separatorTitleColor :: x.modalTitleColor :: x.tableTitleColor :: x.cardTitleColor ::
            x.pageTitleColor :: x.headingColor :: x.tabLinkColor :: x.footerTextColor :: x.headerBackgroundColor ::
            x.headerBorderColor :: x.headerSeparatorColor :: x.headerLogoPath :: x.footerBackgroundColor ::
            x.footerBorderColor :: x.footerLogoPath :: x.footerLogoDisplay :: x.faviconPath ::
            x.primaryButtonColor :: x.primaryButtonLabelColor :: x.primaryButtonHoverColor :: x.primaryButtonActiveColor ::
            x.secondaryButtonColor :: x.secondaryButtonLabelColor :: x.secondaryButtonHoverColor :: x.secondaryButtonActiveColor ::
            x.welcomeLoginColor :: x.welcomeLoginLabelColor :: x.welcomeOptionLabelColor ::
            x.alertInfoBackgroundColor :: x.alertInfoTextColor :: x.alertInfoBorderColor :: HNil
          ).update(
            theme.key :: theme.description :: newActiveStatus :: theme.separatorTitleColor :: theme.modalTitleColor :: theme.tableTitleColor :: theme.cardTitleColor ::
            theme.pageTitleColor :: theme.headingColor :: theme.tabLinkColor :: theme.footerTextColor :: theme.headerBackgroundColor ::
            theme.headerBorderColor :: theme.headerSeparatorColor :: headerPathToUse :: theme.footerBackgroundColor ::
            theme.footerBorderColor :: footerPathToUse :: theme.footerLogoDisplay :: faviconPathToUse ::
            theme.primaryButtonColor :: theme.primaryButtonLabelColor :: theme.primaryButtonHoverColor :: theme.primaryButtonActiveColor ::
            theme.secondaryButtonColor :: theme.secondaryButtonLabelColor :: theme.secondaryButtonHoverColor :: theme.secondaryButtonActiveColor ::
            theme.welcomeLoginColor :: theme.welcomeLoginLabelColor :: theme.welcomeOptionLabelColor ::
            theme.alertInfoBackgroundColor :: theme.alertInfoTextColor :: theme.alertInfoBorderColor :: HNil
          ).map(_ => Some(headerPathToUse, footerPathToUse, faviconPathToUse))
        } else {
          DBIO.successful(None)
        }
      }
      // Ensure we have a single active theme.
      reloadNeeded <- {
        if (existingTheme.isDefined) {
          if (existingTheme.get.active && newActiveStatus) {
            // Update the currently active theme.
            getOrSetActiveTheme().map(_ => true)
          } else if (existingTheme.get.active && !newActiveStatus) {
            // The currently active theme was deactivated.
            getOrSetActiveTheme().map(_ => true)
          } else if (!existingTheme.get.active && newActiveStatus) {
            // The theme was activated. Deactivate the previously active theme and refresh.
            for {
              _ <- PersistenceSchema.themes.filter(_.id =!= theme.id).filter(_.active === true).map(_.active).update(false)
              _ <- getOrSetActiveTheme()
            } yield true
          } else {
            // No changes needed.
            DBIO.successful(false)
          }
        } else {
          DBIO.successful(false)
        }
      }
      // Update the file system resources.
      _ <- {
        if (existingTheme.isDefined && resourcePathsToUse.isDefined) {
          updateThemeResource(existingTheme.get.id, existingTheme.get.headerLogoPath, resourcePathsToUse.get._1, themeFiles.headerLogo, onSuccessCalls)
          updateThemeResource(existingTheme.get.id, existingTheme.get.footerLogoPath, resourcePathsToUse.get._2, themeFiles.footerLogo, onSuccessCalls)
          updateThemeResource(existingTheme.get.id, existingTheme.get.faviconPath, resourcePathsToUse.get._3, themeFiles.faviconFile, onSuccessCalls)
        }
        DBIO.successful(())
      }
    } yield reloadNeeded
  }

  private def updateThemeResource(themeId: Long, existingResourcePath: String, newResourcePath: String, newResourceFile: Option[NamedFile], onSuccessCalls: mutable.ListBuffer[() => _]) = {
    if (newResourceFile.isDefined) {
      onSuccessCalls += (() => repositoryUtils.saveThemeResource(themeId, newResourcePath, newResourceFile.get.file))
      onSuccessCalls += (() => FileUtils.deleteQuietly(newResourceFile.get.file))
      onSuccessCalls += (() => repositoryUtils.deleteThemeResource(themeId, existingResourcePath))
    }
  }

  def deleteTheme(themeId: Long): Future[Boolean] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = deleteThemeInternal(themeId, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).flatMap { results =>
      if (results._2) {
        reloadThemeCss().map { _ =>
          results._1
        }
      } else {
        Future.successful {
          results._1
        }
      }
    }
  }

  def deleteThemeInternal(themeId: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[(Boolean, Boolean)] = {
    for {
      // Ensure that we are allowed to delete the theme (only a custom theme can be deleted).
      existingThemeInfo <- PersistenceSchema.themes
          .filter(_.id === themeId)
          .filter(_.custom === true)
          .map(_.active)
          .result
          .headOption
      // Delete the theme.
      reloadNeeded <- {
        if (existingThemeInfo.isDefined) {
          for {
            _ <- PersistenceSchema.themes.filter(_.id === themeId).delete
            reloadNeeded <- {
              if (existingThemeInfo.get) {
                // This was the active theme.
                getOrSetActiveTheme() andThen DBIO.successful(true)
              } else {
                DBIO.successful(false)
              }
            }
          } yield reloadNeeded
        } else {
          DBIO.successful(false)
        }
      }
      // Delete the theme's resources.
      _ <- {
        if (existingThemeInfo.isDefined) {
          onSuccessCalls += (() => repositoryUtils.deleteThemeResources(themeId))
        }
        DBIO.successful(())
      }
    } yield (existingThemeInfo.isDefined, reloadNeeded)
  }

  private def deleteInactiveUserAccountsInternal(): DBIO[Option[Int]] = {
    for {
      retentionPeriod <- PersistenceSchema.systemConfigurations.filter(_.name === Constants.AccountRetentionPeriod).map(_.parameter).result.headOption
      usersDeleted <- {
        if (retentionPeriod.isDefined && retentionPeriod.get.isDefined) {
          // Calculate threshold date.
          val now = Calendar.getInstance()
          now.add(Calendar.DAY_OF_YEAR, -1 * Integer.parseInt(retentionPeriod.get.get))
          val minimumStartTime = new Timestamp(now.getTimeInMillis)
          // We must keep users of organisation without with recent tests.
          val organisationsWithRecentTests = PersistenceSchema.testResults
            .filter(_.organizationId.isDefined)
            .filter(_.startTime > minimumStartTime)
            .map(_.organizationId)
            .distinct
          // We must keep users of organisation without any tests that have been recently updated.
          val organisationsWithoutAnyTestsButWithRecentUpdates = PersistenceSchema.organizations
            .filterNot(_.id in PersistenceSchema.testResults.filter(_.organizationId.isDefined).map(_.organizationId).distinct)
            .filter(_.updateTime > minimumStartTime)
            .map(_.id)
          // Delete the matching users.
          PersistenceSchema.users
            .filterNot(_.organization in organisationsWithoutAnyTestsButWithRecentUpdates)
            .filterNot(_.organization in organisationsWithRecentTests)
            .filter(_.id =!= Configurations.DEMOS_ACCOUNT)
            .filter(_.role inSet Set(UserRole.VendorUser.id.toShort, UserRole.VendorAdmin.id.toShort))
            .delete
            .flatMap(deletedCount => {
              DBIO.successful(Some(deletedCount))
            })
        } else {
          DBIO.successful(None)
        }
      }
    } yield usersDeleted
  }

  def deleteInactiveUserAccounts(): Future[Option[Int]] = {
    DB.run(deleteInactiveUserAccountsInternal().transactionally)
  }

  def testEmailSettings(settings: EmailSettings, toAddress: String): Future[Option[List[String]]] = {
    val settingsToUse = if (settings.authEnabled.isDefined && settings.authEnabled.get && settings.authPassword.isEmpty && Configurations.EMAIL_SMTP_AUTH_PASSWORD.isDefined) {
      // No password was received. This means that the existing one should be reuse.
      settings.withPassword(Configurations.EMAIL_SMTP_AUTH_PASSWORD.get)
    } else {
      settings
    }
    val promise = Promise[Option[List[String]]]()
    val future = Future {
      val language = i18nManager.defaultLanguage()
      val subject = i18nManager.internal(language, "email.test.subject")
      var content = "<h2>%s</h2>".formatted(i18nManager.internal(language, "email.test.title"))
      content += i18nManager.internal(language, "email.test.message")
      EmailUtil.sendEmail(settingsToUse, Array[String](toAddress), null, subject, content, null)
      None
    }
    future.onComplete {
      case Success(result) => promise.success(result)
      case Failure(exception) => promise.success(Some(extractFailureDetails(exception)))
    }
    promise.future
  }

  def recordDefaultEmailSettings(): EmailSettings = {
    // This is called before we adapt the settings based on stored values.
    defaultEmailSettings = Some(EmailSettings.fromEnvironment())
    defaultEmailSettings.get
  }

  def recordDefaultSoftwareVersionCheckSettings(): SoftwareVersionCheckSettings = {
    // This is called before we adapt the settings based on stored values.
    defaultSoftwareVersionCheckSettings = Some(SoftwareVersionCheckSettings.fromEnvironment())
    defaultSoftwareVersionCheckSettings.get
  }

  def recordDefaultTestEngineCallbackSettings(): TestEngineCallbackSettings = {
    // This is called before we adapt the settings based on stored values.
    defaultTestEngineCallbackSettings = Some(TestEngineCallbackSettings.fromEnvironment())
    defaultTestEngineCallbackSettings.get
  }

  def disableStartupWizard(): Future[Unit] = {
    DB.run(updateSystemParameterInternal(Constants.StartupWizard, Some("false"), applySetting = true).transactionally).map(_ => ())
  }

  def terminateIdleSessions(): Future[Unit] = {
    for {
      timeoutConfig <- {
        getSystemConfiguration(Constants.SessionAliveTime).map { config =>
          config.flatMap(_.parameter).map(x => JsonUtil.parseJsSessionTimeoutConfiguration(x))
        }
      }
      sessionsToProcess <- {
        if (timeoutConfig.exists(_.enabled)) {
          getIdleAndDeadCandidateSessions(timeoutConfig.get).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      _ <- {
        if (sessionsToProcess.isDefined) {
          val (idleSessions, deadCandidateSessions) = sessionsToProcess.get
          for {
            _ <- terminateSessions(idleSessions, "idle", signalStop = true)
            deadSessions <- {
              if (deadCandidateSessions.nonEmpty) {
                testbedClient.getDeadSessions(deadCandidateSessions).recover {
                  case e: Exception =>
                    // The test engine may be unreachable - this must never be treated as all sessions being dead.
                    logger.warn("Failure while checking for dead test sessions", e)
                    Iterable.empty
                }
              } else {
                Future.successful(Iterable.empty)
              }
            }
            // Dead sessions are already unknown to the test engine - no need to signal them to stop.
            _ <- terminateSessions(deadSessions, "dead", signalStop = false)
          } yield ()
        } else {
          Future.successful(())
        }
      }
    } yield ()
  }

  private def terminateSessions(sessionIds: Iterable[String], sessionKind: String, signalStop: Boolean): Future[Unit] = {
    Future.sequence {
      sessionIds.map { sessionId =>
        testExecutionManager.endSession(sessionId, logResult = false, signalStop = signalStop).map { _ =>
          logger.info("Terminated {} session [{}]", sessionKind, sessionId)
        }.recover {
          case e: Exception =>
            logger.warn("Failure while terminating %s session [%s]".formatted(sessionKind, sessionId), e)
        }
      }
    }.map(_ => ())
  }

  /**
   * Determine, among the currently active test sessions, which are idle (per the admin/user/other pending
   * interaction timeouts) and which are merely candidates for being considered dead (sessions not already
   * classified as idle, whose age has nonetheless exceeded the configured dead session timeout). The
   * latter still need to be confirmed as dead by pinging the test engine.
   */
  private def getIdleAndDeadCandidateSessions(config: SessionTimeoutConfiguration): Future[(Iterable[String], Iterable[String])] = {
    DB.run {
      for {
        activeSessions <- PersistenceSchema.testResults
          .filter(_.endTime.isEmpty)
          .map(x => (x.testSessionId, x.startTime))
          .result
        pendingInteractions <- PersistenceSchema.testInteractions
          .map(x => (x.testSessionId, x.admin))
          .result
          .map { results =>
            results.map(x => x._1 -> x._2).toMap
          }
        result <- {
          DBIO.successful {
            val sessionsWithAge = activeSessions.map(x => (x._1, TimeUtil.getTimeDifferenceInSeconds(x._2)))
            val (idleSessions, otherSessions) = sessionsWithAge.partition(x => {
              if (pendingInteractions.contains(x._1)) {
                if (pendingInteractions(x._1)) {
                  // Pending admin interaction
                  x._2 >= config.adminPendingTimeout
                } else {
                  // Pending user interaction
                  x._2 >= config.userPendingTimeout
                }
              } else {
                // Not pending interaction
                x._2 >= config.otherTimeout
              }
            })
            val deadCandidateSessions = otherSessions.filter(_._2 >= config.deadTimeout)
            (idleSessions.map(_._1), deadCandidateSessions.map(_._1))
          }
        }
      } yield result
    }
  }

  def getRestApiEndpointsFromDocumentation(): collection.Seq[RestApiEndpointLimit] = {
    Using(Files.newInputStream(repositoryUtils.getRestApiDocsDocumentation().toPath)) { stream =>
      val json = Json.parse(stream)
      val paths = (json \ "paths").as[JsObject]
      paths.fields.flatMap { pathItem =>
        pathItem._2.as[JsObject].fields
          .filter(x => Constants.HttpMethods.contains(x._1))
          .map { methodItem =>
            RestApiEndpointLimit(
              path = pathItem._1,
              method = methodItem._1,
              limit = 0,
              description = methodItem._2.as[JsObject].value.get("summary").map(_.as[JsString].value)
            )
          }
      }
    }.get
  }

}
