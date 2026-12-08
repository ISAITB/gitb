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

package hooks

import com.gitb.utils.HmacUtils
import config.Configurations
import config.Configurations.{BUILD_TIMESTAMP, DB_PASSWORD, MASTER_PASSWORD}
import jakarta.xml.ws.Endpoint
import jaxws.TestbedService
import managers._
import managers.export.{ImportCompleteManager, SandboxImportOptions}
import managers.ratelimit.RateLimitManager
import models.Enums.UserRole
import models.{Constants, LanguageSettings, ReportSettings, RestApiLimits, WelcomeTexts}
import org.apache.commons.io.FileUtils
import org.apache.commons.io.comparator.NameFileComparator
import org.apache.commons.lang3.StringUtils
import org.apache.cxf.BusFactory
import org.apache.cxf.io.CachedConstants
import org.apache.cxf.jaxws.EndpointImpl
import org.apache.pekko.actor.{ActorSystem, Cancellable}
import org.slf4j.LoggerFactory
import play.api.libs.Files.TemporaryFileCreator
import play.api.{Configuration, Environment}
import utils._

import java.io.{File, FileFilter}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, StandardCopyOption}
import java.time.{LocalDate, YearMonth}
import java.time.format.TextStyle
import java.util
import java.util.regex.Pattern
import java.util.{Locale, Properties}
import javax.imageio.ImageIO
import javax.inject.{Inject, Singleton}
import scala.concurrent.duration.{Duration, DurationInt}
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.util.Using

@Singleton
class PostStartHook @Inject() (authenticationManager: AuthenticationManager,
                               actorSystem: ActorSystem,
                               systemConfigurationManager: SystemConfigurationManager,
                               testResultManager: TestResultManager,
                               testResultTextsManager: TestResultTextsManager,
                               userJobManager: UserJobManager,
                               importCompleteManager: ImportCompleteManager,
                               repositoryUtils: RepositoryUtils,
                               environment: Environment,
                               userManager: UserManager,
                               rateLimitManager: RateLimitManager,
                               translationOverrideManager: TranslationOverrideManager,
                               dataTranslationManager: DataTranslationManager,
                               temporaryFileCreator: TemporaryFileCreator,
                               config: Configuration)
                              (implicit ec: ExecutionContext) {

  private val logger = LoggerFactory.getLogger(this.getClass)
  // Suffix used for the temporary file a month folder is first zipped into, before it atomically replaces the
  // folder as the archive. Also used to detect and clean up leftovers from an interrupted archival run.
  private val TEMP_ARCHIVE_SUFFIX = ".zip.tmp"
  // Suffix used for the temporary merged copy of an existing archive - kept here too so that a leftover from an
  // interrupted merge is also cleaned up.
  private val TEMP_MERGE_ARCHIVE_SUFFIX = ".zip.merge.tmp"

  onStart()

  def onStart(): Unit = {
    if (!Configurations.STARTUP_FAILURE) {
      Await.result(
        (
          for {
            _ <- Future.successful {
              logger.info("Starting Application")
              configureTempFolders()
              BUILD_TIMESTAMP = getBuildTimestamp()
              if (Configurations.PROXY_SERVER_ENABLED) {
                logger.info("Configured proxy [{}] at port [{}] for HTTP/HTTPS calls.", Configurations.PROXY_SERVER_HOST, Configurations.PROXY_SERVER_PORT)
              }
            }
            _ <- checkOperationMode()
            _ <- initialiseTestbedClient()
            _ <- checkMasterPassword()
            _ <- loadDataExports()
            _ <- adaptSystemConfiguration()
            _ <- translationOverrideManager.reload()
            _ <- dataTranslationManager.reloadLanguageNames()
            _ <- destroyIdleSessions()
            _ <- deleteInactiveUserAccounts()
            _ <- cleanupWorkingFolders()
            _ <- cleanupPendingImports()
            _ <- cleanupTempFiles()
            _ <- archiveOldTestSessions()
            _ <- cleanupTestResultTexts()
            _ <- cleanupUserJobs()
            _ <- prepareRestApiDocumentation()
            _ <- prepareTheme()
            _ <- setupAdministratorOneTimePassword()
            _ <- setupInteractionNotifications()
            _ <- setupSsoMigrationModeIfNeeded()
            _ <- removeOverrideConfiguration()
          } yield ()
        ).recover {
          case e: Exception =>
            Configurations.STARTUP_FAILURE = true
            throw e
        }.andThen { _ =>
          completeStartup()
        }, Duration.Inf)
    } else {
      completeStartup()
    }
  }

  private def completeStartup(): Unit = {
    if (Configurations.STARTUP_FAILURE) {
      logger.error("Application failed to start")
    } else {
      var banner = ""
      Using.resource(Thread.currentThread().getContextClassLoader.getResourceAsStream("banner.txt")) { stream =>
        banner = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
      }
      logger.info("Using time zone [{}] ({})", Configurations.TIME_ZONE.getId, Configurations.TIME_ZONE.getDisplayName(TextStyle.FULL, Locale.ENGLISH));
      logger.info("Web context root is [{}], public context root is [{}] and public home link is [{}]", Configurations.WEB_CONTEXT_ROOT, Configurations.PUBLIC_CONTEXT_ROOT, Configurations.TESTBED_HOME_LINK)
      logger.info("Started ITB frontend (itb-ui) in {} mode - release {} ({})\n{}", Configurations.TESTBED_MODE, Constants.VersionNumber, Configurations.BUILD_TIMESTAMP, banner)
    }
  }

  private def checkOperationMode(): Future[Unit] = {
    Future.successful {
      val modeSetting = sys.env.get("TESTBED_MODE")
      if (modeSetting.isDefined && modeSetting.get == Constants.DevelopmentMode) {
        // Explicitly set to development mode.
        Configurations.TESTBED_MODE = Constants.DevelopmentMode
      } else {
        val secretsNotForProduction = secretsSetForDevelopment()
        if (modeSetting.isDefined && modeSetting.get == Constants.ProductionMode) {
          if (secretsNotForProduction) {
            // Production mode with dev-level secrets - Fail the start-up.
            throw new IllegalStateException("Your application is running in production mode with default values set for sensitive configuration properties. Switch to development mode by setting on gitb-ui the TESTBED_MODE environment variable to \""+Constants.DevelopmentMode+"\" or replace these settings accordingly. For more details refer to the test bed's production installation guide.")
          } else {
            // All ok.
            Configurations.TESTBED_MODE = Constants.ProductionMode
          }
        } else {
          // Sandbox or other non-production mode.
          Configurations.TESTBED_MODE = Constants.DevelopmentMode
          if (secretsNotForProduction) {
            // Log a warning.
            logger.warn("Your application is running with default values set for sensitive configuration properties. Replace these settings accordingly and switch to production mode by setting on gitb-ui the TESTBED_MODE environment variable to \""+Constants.ProductionMode+"\". For more details refer to the test bed's production installation guide.")
          }
        }
      }
    }
  }

  private def secretsSetForDevelopment(): Boolean = {
    val appSecret = Option(config.get[String]("play.http.secret.key")).map(_.trim).getOrElse("")
    val dbPassword = Option(DB_PASSWORD).map(_.trim).getOrElse("")
    val hmacKey = Option(HmacUtils.getKey).map(_.trim).getOrElse("")
    val masterPassword = Option(String.valueOf(MASTER_PASSWORD)).map(_.trim).getOrElse("")

    val developmentDefaults = Map(
      "APPLICATION_SECRET" -> readDevSecretValue("APPLICATION_SECRET"),
      "MASTER_PASSWORD" -> readDevSecretValue("MASTER_PASSWORD"),
      "DB_DEFAULT_PASSWORD" -> readDevSecretValue("DB_DEFAULT_PASSWORD"),
      "HMAC_KEY" -> readDevSecretValue("HMAC_KEY")
    )

    isSameAsDevelopmentDefault(appSecret, developmentDefaults("APPLICATION_SECRET")) ||
      isSameAsDevelopmentDefault(masterPassword, developmentDefaults("MASTER_PASSWORD")) ||
      isSameAsDevelopmentDefault(dbPassword, developmentDefaults("DB_DEFAULT_PASSWORD")) ||
      isSameAsDevelopmentDefault(hmacKey, developmentDefaults("HMAC_KEY"))
  }

  private def isSameAsDevelopmentDefault(currentValue: String, developmentDefault: Option[String]): Boolean = {
    currentValue.nonEmpty && (developmentDefault.contains(currentValue) || currentValue.equalsIgnoreCase("CHANGE_ME"))
  }

  private def readDevSecretValue(secretName: String): Option[String] = {
    val path = sys.env.get(secretName + "_FILE_DEV") match {
      case Some(envPath) if envPath.trim.nonEmpty => Path.of(envPath.trim)
      case _ => Path.of("/usr/local/gitb-ui/conf/extra-configs", secretName)
    }
    if (Files.isRegularFile(path)) {
      try {
        Option(Files.readString(path).trim).filter(_.nonEmpty)
      } catch {
        case e: Exception =>
          logger.warn("Unable to read development fallback configuration file [{}]", path.toAbsolutePath, e)
          None
      }
    } else {
      None
    }
  }

  private def adaptSystemConfiguration(): Future[Unit] = {
    // Record the default settings (from the config, fixed values and the environment).
    val defaultEmailSettings = systemConfigurationManager.recordDefaultEmailSettings()
    systemConfigurationManager.recordDefaultSoftwareVersionCheckSettings()
    systemConfigurationManager.recordDefaultTestEngineCallbackSettings()
    // Load persisted configuration parameters.
    systemConfigurationManager.getEditableSystemConfigurationValues(onlyPersisted = true).flatMap { persistedConfigs =>
      // Check against environment settings.
      for {
        // REST API.
        _ <- {
          val restApiEnabledConfig = persistedConfigs.find(config => config.config.name == Constants.RestApiEnabled).map(_.config)
          if (restApiEnabledConfig.nonEmpty && restApiEnabledConfig.get.parameter.nonEmpty) {
            Configurations.AUTOMATION_API_ENABLED = restApiEnabledConfig.get.parameter.get.toBoolean
          }
          // Master API key.
          val restApiAdminKey = persistedConfigs.find(config => config.config.name == Constants.RestApiAdminKey).map(_.config)
          if (restApiAdminKey.flatMap(_.parameter).isEmpty) {
            val initialApiKeyValue = Configurations.AUTOMATION_API_MASTER_KEY.getOrElse(CryptoUtil.generateApiKey())
            systemConfigurationManager.updateSystemParameter(Constants.RestApiAdminKey, Some(initialApiKeyValue))
          } else {
            Future.successful(())
          }
        }
        // Development API key.
        _ <- {
          val restApiDevelopmentKey = persistedConfigs.find(config => config.config.name == Constants.RestApiDevelopmentKey).map(_.config)
          val existingValue = restApiDevelopmentKey.flatMap(_.parameter)
          if (existingValue.isEmpty) {
            // Not yet seeded - create it (this also synchronises the key file with the current operation mode).
            val initialApiKeyValue = Configurations.AUTOMATION_API_DEVELOPMENT_KEY.getOrElse(CryptoUtil.generateApiKey())
            systemConfigurationManager.updateSystemParameter(Constants.RestApiDevelopmentKey, Some(initialApiKeyValue))
          } else {
            // Already seeded - still (re)synchronise the key file, as the operation mode may have changed since it was last written.
            Configurations.AUTOMATION_API_DEVELOPMENT_KEY = existingValue
            repositoryUtils.updateDevelopmentApiKeyFile(existingValue)
            Future.successful(())
          }
        }
        // Rate limits.
        _ <- {
          val restApiLimitsConfig = persistedConfigs.find(config => config.config.name == Constants.RestApiRateLimits).map(_.config)
          val settingsToApply = restApiLimitsConfig.flatMap(_.parameter.map(JsonUtil.parseJsRestApiLimits(_, withDescriptions = false))).getOrElse(RestApiLimits.defaultSettings())
          Future.successful {
            rateLimitManager.reset(settingsToApply)
          }
        }
        // Self-registration.
        _ <- {
          val selfRegistrationConfig = persistedConfigs.find(config => config.config.name == Constants.SelfRegistrationEnabled).map(_.config)
          if (selfRegistrationConfig.nonEmpty && selfRegistrationConfig.get.parameter.nonEmpty) {
            Configurations.REGISTRATION_ENABLED = selfRegistrationConfig.get.parameter.get.toBoolean
          }
          Future.successful(())
        }
        // Startup wizard.
        _ <- {
          val wizardConfig = persistedConfigs.find(config => config.config.name == Constants.StartupWizard).map(_.config)
          if (wizardConfig.nonEmpty && wizardConfig.get.parameter.nonEmpty) {
            Configurations.STARTUP_WIZARD_ENABLED = wizardConfig.get.parameter.get.toBoolean
          }
          Future.successful(())
        }
        // Usage tips.
        _ <- {
          val usageTipsConfig = persistedConfigs.find(config => config.config.name == Constants.UsageTips).map(_.config)
          if (usageTipsConfig.nonEmpty && usageTipsConfig.get.parameter.nonEmpty) {
            Configurations.USAGE_TIPS_CONFIGURATION = JsonUtil.parseJsUsageTipsConfiguration(usageTipsConfig.get.parameter.get)
          }
          Future.successful(())
        }
        // Demo account.
        _ <- {
          val demoAccountConfig = persistedConfigs.find(config => config.config.name == Constants.DemoAccount).map(_.config)
          Configurations.DEMOS_ENABLED = demoAccountConfig.nonEmpty && demoAccountConfig.get.parameter.nonEmpty
          if (Configurations.DEMOS_ENABLED) {
            Configurations.DEMOS_ACCOUNT = demoAccountConfig.get.parameter.get.toLong
          } else {
            Configurations.DEMOS_ACCOUNT = -1
          }
          // Make sure that the configured demo account is an existing basic user.
          if (Configurations.DEMOS_ACCOUNT != -1) {
            userManager.getUserById(Configurations.DEMOS_ACCOUNT).map { demoUser =>
              if (demoUser.isEmpty || demoUser.get.role != UserRole.VendorUser.id.toShort) {
                logger.warn("Configured demo account ID [{}] does not match a non-administrator user and will be ignored.", Configurations.DEMOS_ACCOUNT)
                Configurations.DEMOS_ENABLED = false
                Configurations.DEMOS_ACCOUNT = -1
              }
            }
          } else {
            Future.successful(())
          }
        }
        // Welcome page message.
        _ <- {
          val welcomeMessageConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeMessage).map(_.config)
          val welcomeHiddenConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeMessageHidden).map(_.config)
          Configurations.applyWelcomeMessageSettings(
            welcomeMessageConfig.flatMap(_.parameter),
            welcomeHiddenConfig.flatMap(_.parameter).exists(_.toBoolean)
          )
          Future.successful(())
        }
        // Welcome page texts.
        _ <- {
          val welcomeTextsConfig = persistedConfigs.find(config => config.config.name == Constants.WelcomeTexts).map(_.config)
          Configurations.WELCOME_TEXTS = welcomeTextsConfig.flatMap(_.parameter)
            .map(JsonUtil.parseJsWelcomeTexts)
            .getOrElse(WelcomeTexts.defaultConfiguration())
          Future.successful(())
        }
        // Email settings.
        _ <- {
          val emailSettings = persistedConfigs.find(config => config.config.name == Constants.EmailSettings).map(_.config)
          if (emailSettings.nonEmpty && emailSettings.get.parameter.nonEmpty) {
            JsonUtil.parseJsEmailSettings(emailSettings.get.parameter.get).toEnvironment(Some(defaultEmailSettings))
          }
          Future.successful(())
        }
        // Software version check settings.
        _ <- {
          val checkSettings = persistedConfigs.find(config => config.config.name == Constants.SoftwareVersionCheck).map(_.config)
          if (checkSettings.nonEmpty && checkSettings.get.parameter.nonEmpty) {
            JsonUtil.parseJsSoftwareVersionCheckSettings(checkSettings.get.parameter.get).toEnvironment()
          }
          Future.successful(())
        }
        // Test engine callback settings.
        _ <- {
          val callbackSettings = persistedConfigs.find(config => config.config.name == Constants.TestServiceCallbacks).map(_.config)
          if (callbackSettings.nonEmpty && callbackSettings.get.parameter.nonEmpty) {
            JsonUtil.parseJsTestEngineCallbackSettings(callbackSettings.get.parameter.get).toEnvironment()
          }
          // Push the current settings to the test engine as soon as possible, rather than relying only on the
          // fallback propagation that takes place through test session initiation calls. The test engine may not
          // yet be reachable at this point (e.g. still starting up) - this is retried internally.
          systemConfigurationManager.notifyTestEngineOfUpdatedSettings()
          Future.successful(())
        }
        // Report settings.
        _ <- {
          val reportSettingsConfig = persistedConfigs.find(config => config.config.name == Constants.ReportSettings).map(_.config)
          val settings = if (reportSettingsConfig.nonEmpty && reportSettingsConfig.get.parameter.nonEmpty) {
            JsonUtil.parseJsReportSettings(reportSettingsConfig.get.parameter.get)
          } else {
            ReportSettings.defaultConfiguration()
          }
          Configurations.applyReportSettings(settings)
          Future.successful(())
        }
        // Language settings.
        _ <- {
          val languageSettingsConfig = persistedConfigs.find(config => config.config.name == Constants.LanguageSettings).map(_.config)
          Configurations.LANGUAGE_SETTINGS = languageSettingsConfig.flatMap(_.parameter)
            .map(JsonUtil.parseJsLanguageSettings)
            .getOrElse(LanguageSettings.fromEnvironment())
          Future.successful(())
        }
      } yield ()
    }
  }

  private def getBuildTimestamp(): String = {
    var timestamp = ""
    Using.resource(environment.classLoader.getResourceAsStream("core-module.properties")) { stream =>
      val props = new Properties()
      props.load(stream)
      timestamp = props.getOrDefault("gitb.buildTimestamp", "").asInstanceOf[String]
    }
    timestamp
  }

  private def checkMasterPassword(): Future[Unit] = {
    for {
      existingHash <- systemConfigurationManager.getSystemConfiguration(Constants.MasterPassword)
      existingValue <- {
        if (existingHash.isEmpty || existingHash.get.parameter.isEmpty) {
          // Store master password.
          val existingValue = Some(CryptoUtil.hashPassword(String.valueOf(Configurations.MASTER_PASSWORD)))
          systemConfigurationManager.updateSystemParameter(Constants.MasterPassword, existingValue).map { _ =>
            existingValue
          }
        } else {
          Future.successful(existingHash.get.parameter)
        }
      }
      _ <- {
        if (CryptoUtil.checkPassword(String.valueOf(Configurations.MASTER_PASSWORD), existingValue.get)) {
          // Set master password matches stored value.
          if (Configurations.MASTER_PASSWORD_TO_REPLACE.isDefined) {
            Configurations.MASTER_PASSWORD_TO_REPLACE = None
            logger.warn("You have configured property MASTER_PASSWORD_TO_REPLACE, however the configured MASTER_PASSWORD " +
              "matches the one currently in place. Property MASTER_PASSWORD_TO_REPLACE will be ignored. To silence this warning " +
              "remove property MASTER_PASSWORD_TO_REPLACE.")
          }
          if (Configurations.MASTER_PASSWORD_FORCE) {
            logger.warn("You have set property MASTER_PASSWORD_FORCE to true, however the configured MASTER_PASSWORD " +
              "matches the one currently in place. To silence this warning remove property MASTER_PASSWORD_FORCE or set it to false.")
          }
          Future.successful(())
        } else {
          // Set master password does not match stored value.
          if (Configurations.MASTER_PASSWORD_TO_REPLACE.isDefined) {
            if (CryptoUtil.checkPassword(String.valueOf(Configurations.MASTER_PASSWORD_TO_REPLACE.get), existingValue.get)) {
              systemConfigurationManager.updateMasterPassword(Configurations.MASTER_PASSWORD_TO_REPLACE.get, Configurations.MASTER_PASSWORD).map { _ =>
                logger.info("The master password has been successfully updated and existing secrets have been re-encrypted using it. " +
                  "In the application's next startup remove property MASTER_PASSWORD_TO_REPLACE to avoid startup warnings.")
              }
            } else {
              if (Configurations.MASTER_PASSWORD_FORCE) {
                systemConfigurationManager.updateSystemParameter(Constants.MasterPassword, Some(CryptoUtil.hashPassword(String.valueOf(Configurations.MASTER_PASSWORD)))).map { _ =>
                  logger.warn("The configured MASTER_PASSWORD does not match the one currently in place but the previous one to " +
                    "replace, provided via MASTER_PASSWORD_TO_REPLACE, does not match it either. As property MASTER_PASSWORD_FORCE " +
                    "is set to true the new MASTER_PASSWORD will be used from now on, however any existing secret values will be " +
                    "rendered invalid and lost as they cannot be re-encrypted.")
                }
              } else {
                throw new IllegalStateException("The configured MASTER_PASSWORD does not match the one currently in place but " +
                  "the previous one to replace, provided via MASTER_PASSWORD_TO_REPLACE, does not match it either. As property " +
                  "MASTER_PASSWORD_FORCE is not set to true this is considered an invalid state resulting in a startup failure. " +
                  "To avoid this you should provide the correct previous password via property MASTER_PASSWORD_TO_REPLACE in the " +
                  "next startup to allow existing secret values to be decrypted and re-encrypted with the new password. If you do " +
                  "not know the previous password or want to proceed without updating existing secrets you can force the startup by " +
                  "setting MASTER_PASSWORD_FORCE to true when you restart. Doing so however will result in the loss of any existing " +
                  "secret values.")
              }
            }
          } else {
            if (Configurations.MASTER_PASSWORD_FORCE) {
              systemConfigurationManager.updateSystemParameter(Constants.MasterPassword, Some(CryptoUtil.hashPassword(String.valueOf(Configurations.MASTER_PASSWORD)))).map { _ =>
                logger.warn("The configured MASTER_PASSWORD does not match the one currently in place but you did not specify " +
                  "the previous password via property MASTER_PASSWORD_TO_REPLACE. As property MASTER_PASSWORD_FORCE is set to true " +
                  "the new MASTER_PASSWORD will be used from now on, however any existing secret values will be rendered invalid and lost " +
                  "as they could not be re-encrypted.")
              }
            } else {
              throw new IllegalStateException("The configured MASTER_PASSWORD does not match the one currently in place but " +
                "you did not specify the previous password via property MASTER_PASSWORD_TO_REPLACE. As property " +
                "MASTER_PASSWORD_FORCE is not set to true this is considered an invalid state resulting in a startup failure. " +
                "To avoid this you should provide the previous password via property MASTER_PASSWORD_TO_REPLACE in the next startup " +
                "to allow existing secret values to be decrypted and re-encrypted with the new password. If you do not know the " +
                "previous password or want to proceed without updating existing secrets you can force the startup by setting " +
                "MASTER_PASSWORD_FORCE to true when you restart. Doing so however will result in the loss of any existing secret " +
                "values.")
            }
          }
        }
      }
    } yield ()
  }

  private def setupAdministratorOneTimePassword(): Future[Unit] = {
    val defaultUsername = "admin@itb"
    authenticationManager.replaceDefaultAdminPasswordIfNeeded(defaultUsername).map { newDefaultAdminAccountPassword =>
      if (newDefaultAdminAccountPassword.isDefined) {
        logger.info(
          "The default administrator account has a onetime password to be replaced on first login.\n\n\n" +
            "###############################################################################\n\n" +
            s"The one-time password for the default administrator account [$defaultUsername] is:\n\n"+
            s"${newDefaultAdminAccountPassword.get}\n\n"+
            "###############################################################################\n\n"
        )
      }
    }
  }

  private def setupInteractionNotifications(): Future[Unit] = {
    Future.successful {
      testResultManager.schedulePendingTestInteractionNotifications()
    }
  }

  private def setupSsoMigrationModeIfNeeded(): Future[Unit] = {
    if (Configurations.AUTHENTICATION_SSO_ENABLED && !Configurations.AUTHENTICATION_SSO_IN_MIGRATION_PERIOD) {
      userManager.migratedAdministratorsExist().map { exist =>
        if (!exist) {
          // We force migration mode because otherwise the ITB instance is unusable without being manually set to migration mode.
          logger.info("SSO is enabled without any SSO-enabled accounts. Forcing SSO migration mode until an initial account is migrated.")
          Configurations.AUTHENTICATION_SSO_IN_MIGRATION_PERIOD = true
        }
      }
    } else {
      Future.successful(())
    }
  }

  private def initialiseTestbedClient(): Future[Unit] = {
    Future.successful {
      val endpoint = Endpoint.create(new TestbedService(actorSystem)).asInstanceOf[EndpointImpl]
      if (Configurations.TESTBED_CLIENT_URL_INTERNAL != Configurations.TESTBED_CLIENT_URL) {
        endpoint.setPublishedEndpointUrl(Configurations.TESTBED_CLIENT_URL)
      }
      endpoint.publish(Configurations.TESTBED_CLIENT_URL_INTERNAL)
      TestbedService.endpoint = endpoint
    }
  }

  /**
    * Scheduled job that kills idle sessions
    */
  private def destroyIdleSessions(): Future[Cancellable] = {
    Future.successful {
      actorSystem.scheduler.scheduleWithFixedDelay(5.minutes, 30.minutes) {
        () => {
          Await.result(
            systemConfigurationManager.terminateIdleSessions().recover {
              case e: Exception =>
                logger.warn("Failure while terminating idle sessions", e)
            }, Duration.Inf
          )
        }
      }
    }
  }

  /**
   * Scheduled job that deletes inactive user accounts.
   */
  private def deleteInactiveUserAccounts(): Future[Cancellable] = {
    Future.successful {
      actorSystem.scheduler.scheduleWithFixedDelay(5.minutes, 1.day) {
        () => {
          Await.result(
            systemConfigurationManager.deleteInactiveUserAccounts().map { deletedAccounts =>
              if (deletedAccounts.isDefined) {
                logger.info("Deleted {} inactive user account(s)", deletedAccounts.get)
              } else {
                logger.debug("Skipped the deletion of inactive user accounts")
              }
            }, Duration.Inf
          )
        }
      }
    }
  }

  /**
   * Scheduled job that deletes what interrupted or failed operations left in the working folders (test suite uploads,
   * pending test suites, test suite validations and the general work folder). Also removes, once at startup, the
   * leftovers of releases that created such files directly in the temp folder.
   */
  private def cleanupWorkingFolders(): Future[Cancellable] = {
    Future.successful {
      deleteLegacyTempEntries()
      actorSystem.scheduler.scheduleWithFixedDelay(1.hours, 1.hours) {
        () => {
          deleteSubfolders(repositoryUtils.getTestSuiteUploadFolder(), 3600000) // 1 hour
          deleteSubfolders(repositoryUtils.getPendingFolder(), 3600000) // 1 hour
          deleteSubfolders(repositoryUtils.getTmpValidationFolder(), 3600000) // 1 hour
          // Files of the work folder may be used throughout a long operation (e.g. a large data import).
          deleteSubfolders(repositoryUtils.getWorkFolder(), 86400000) // 1 day
        }
      }
    }
  }

  /**
   * Delete the entries that previous releases created directly in the temp folder (test suite uploads, resource
   * archives, keystore checks, translation downloads, samples and other temporary files) and that were left behind.
   * Only entries matching their naming patterns and unchanged for a day are deleted.
   */
  private def deleteLegacyTempEntries(): Unit = {
    val legacyName = Pattern.compile("^(\\d{10}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(\\.zip)?|i18n_\\d+|samples_\\d+\\.zip|(import|signature_|itb)\\d+.*)$")
    val threshold = System.currentTimeMillis() - 86400000 // 1 day
    val entries = Option(repositoryUtils.getTempFolder().listFiles()).getOrElse(Array.empty[File])
      .filter(entry => legacyName.matcher(entry.getName).matches() && entry.lastModified() < threshold)
    entries.foreach(entry => FileUtils.deleteQuietly(entry))
    if (entries.nonEmpty) {
      logger.info("Deleted {} temporary file(s) or folder(s) left over in the temp folder", entries.length)
    }
  }

  /**
   * Scheduled job that deletes the pending data imports whose preview was never confirmed or cancelled. The grace
   * period is generous to leave time for the review of an import preview.
   */
  private def cleanupPendingImports(): Future[Cancellable] = {
    Future.successful {
      actorSystem.scheduler.scheduleWithFixedDelay(1.hours, 1.hours) {
        () => {
          deleteSubfolders(repositoryUtils.getPendingImportFolder(), 14400000) // 4 hours
        }
      }
    }
  }

  private def cleanupTempFiles(): Future[Cancellable] = {
    Future.successful {
      // Make sure the root temp folders exist
      Files.createDirectories(repositoryUtils.getTempReportFolder().toPath)
      Files.createDirectories(repositoryUtils.getTempArchivedSessionWorkspaceFolder().toPath)
      // Schedule the clean-up job.
      actorSystem.scheduler.scheduleAtFixedRate(0.minutes, 5.minutes) {
        () => {
          deleteSubfolders(repositoryUtils.getTempReportFolder(), 300000) // 5 minutes
          deleteSubfolders(repositoryUtils.getTempArchivedSessionWorkspaceFolder(), 300000) // 5 minutes
        }
      }
    }
  }

  /**
   * Keep the temporary files of the libraries in use in the repository's temp folder (never in the OS temp folder).
   * Uploaded files are configured separately (play.temporaryFile.dir), and the JVM's own temp folder (java.io.tmpdir)
   * can only be set reliably as a JVM option (see the Docker entrypoint).
   */
  private def configureTempFolders(): Unit = {
    val tempFolder = repositoryUtils.getTempFolder().toPath
    // CXF caches large messages and attachments in files (read once, before CXF is first used).
    val cxfFolder = tempFolder.resolve("cxf")
    FileUtils.deleteQuietly(cxfFolder.toFile)
    Files.createDirectories(cxfFolder)
    System.setProperty(CachedConstants.OUTPUT_DIRECTORY_SYS_PROP, cxfFolder.toString)
    BusFactory.getDefaultBus().setProperty(CachedConstants.OUTPUT_DIRECTORY_BUS_PROP, cxfFolder.toString)
    // PDFBox's cache of system fonts (a persistent cache, not emptied).
    System.setProperty("pdfbox.fontcache", Files.createDirectories(tempFolder.resolve("pdfbox")).toString)
    // ImageIO caches images being read (e.g. for PDF reports) in temp files: keep them in memory (images are small).
    ImageIO.setUseCache(false)
    // Remove the upload folders left over from previous runs (Play removes its own folder only on a clean shutdown).
    val probe = temporaryFileCreator.create("probe", ".tmp")
    val currentUploadFolder = probe.path.getParent
    temporaryFileCreator.delete(probe)
    Option(currentUploadFolder.getParent.toFile.listFiles()).getOrElse(Array.empty[File]).foreach { folder =>
      if (folder.isDirectory && folder.getName.startsWith("playtemp") && folder.toPath != currentUploadFolder) {
        FileUtils.deleteQuietly(folder)
      }
    }
  }

  private def deleteSubfolders(rootFolder: File, gracePeriodMillis: Long): Unit = {
    if (rootFolder.exists() && rootFolder.isDirectory) {
      for (file <- rootFolder.listFiles()) {
        if (file.lastModified() + gracePeriodMillis < System.currentTimeMillis) {
          try {
            FileUtils.deleteQuietly(file)
          } catch {
            case e:Exception =>
              logger.warn("Unable to delete temp folder [" + file.getAbsolutePath + "]", e)
          }
        }
      }
    }
  }

  private def loadDataExports(): Future[Unit] = {
    val dataIn = repositoryUtils.getDataInFolder()
    if (dataIn.exists() && dataIn.isDirectory && dataIn.canRead) {
      val containedFiles = dataIn.listFiles()
      // Make sure the processing order is consistent and matches the file name alphabetical ordering.
      util.Arrays.sort(containedFiles, NameFileComparator.NAME_INSENSITIVE_COMPARATOR)
      if (containedFiles != null && containedFiles.nonEmpty) {
        val archiveKey = Configurations.DATA_ARCHIVE_KEY
        if (archiveKey.isBlank) {
          logger.warn("No key was provided to open provided data archives. Skipping data import.")
          Future.successful(())
        } else {
          val dataArchives = containedFiles.filter(_.getName.toLowerCase.endsWith(".zip"))
          for {
            _ <- importDataArchives(dataArchives.toList, archiveKey)
            _ <- {
              // Make sure we disable the startup configuration wizard if sandbox data archives are present.
              systemConfigurationManager.disableStartupWizard()
            }
          } yield ()
        }
      } else {
        Future.successful(())
      }
    } else {
      Future.successful(())
    }
  }

  private def importDataArchives(dataArchives: List[File], archiveKey: String): Future[Unit] = {
    Configurations.DATA_ARCHIVE_OPTIONS match {
      case Left(errors) =>
        // Never apply an archive with options other than the intended ones.
        errors.foreach(error => logger.error(error))
        logger.error("Data archives were not processed due to invalid import options. Correct these and restart.")
        Future.successful(())
      case Right(configuredOptions) =>
        importCompleteManager.isFreshInstance().flatMap { freshInstance =>
          // A new instance receives its data in full. The configured options concern the updates that follow.
          val options = if (freshInstance) SandboxImportOptions.default else configuredOptions
          if (configuredOptions != SandboxImportOptions.default) {
            if (freshInstance) {
              logger.info("This instance has no data yet: data archives are imported in full and the configured import options will apply to later updates.")
            } else {
              logger.info("Data archive import options - {}", options.describe())
            }
          }
          // We use foldLeft to ensure that the items are processed in sequence producing futures that execute before proceeding to the next one.
          dataArchives.foldLeft(Future.successful(())) { (previousFuture, currentArchive) =>
            previousFuture.flatMap { _ =>
              importCompleteManager.importSandboxData(currentArchive, archiveKey, options = options).map(_ => ())
            }
          }
        }
    }
  }

  private def archiveOldTestSessions(): Future[Cancellable] = {
    Future.successful {
      actorSystem.scheduler.scheduleAtFixedRate(0.minutes, 20.hours) {
        () => {
          // First get the months for which we have currently active test sessions.
          testResultManager.getActiveTestSessionStartMonths().map { activeMonths =>
            processTestSessionArchival(activeMonths)
          }.recover {
            case e: Exception =>
              // Errors here must never bubble up and cancel the schedule - log and retry on the next run.
              logger.error("Failed to archive old test session folders.", e)
          }
        }
      }
    }
  }

  /**
   * Scheduled job that deletes the sets of translated texts recorded with test sessions that are no longer referenced by
   * any test session (see TestResultTextsManager). It is cheap as it only reads the test sessions if there are sets that
   * have not been used for a long time.
   */
  private def cleanupTestResultTexts(): Future[Cancellable] = {
    Future.successful {
      actorSystem.scheduler.scheduleWithFixedDelay(15.minutes, 7.days) {
        () => {
          testResultTextsManager.deleteUnusedTexts().map { deleted =>
            if (deleted > 0) {
              logger.info("Deleted {} unused set(s) of translated texts of test sessions", deleted)
            } else {
              logger.debug("No unused sets of translated texts of test sessions to delete")
            }
          }.recover {
            case e: Exception =>
              // Errors here must never bubble up and cancel the schedule - log and retry on the next run.
              logger.warn("Failed to delete unused sets of translated texts of test sessions.", e)
          }
        }
      }
    }
  }

  /**
   * Mark the background user jobs interrupted by the last stop as failed and schedule the deletion of the results that
   * are not retrieved in time (see UserJobManager).
   */
  private def cleanupUserJobs(): Future[Cancellable] = {
    userJobManager.recoverInterruptedJobs().recover {
      case e: Exception => logger.warn("Failed to mark interrupted user jobs as failed.", e)
    }.map { _ =>
      actorSystem.scheduler.scheduleWithFixedDelay(1.minutes, 5.minutes) {
        () => {
          userJobManager.cleanup().recover {
            case e: Exception =>
              // Errors here must never bubble up and cancel the schedule - log and retry on the next run.
              logger.warn("Failed to clean up user jobs.", e)
          }
        }
      }
    }
  }

  private def processTestSessionArchival(activeMonths: Set[YearMonth]): Unit = {
    // Process the status update folders.
    val now = LocalDate.now()
    val nowYearMonth = YearMonth.from(now)
    val archivalThreshold = now.minusDays(Configurations.TEST_SESSION_ARCHIVE_THRESHOLD)
    val statusUpdatesFolder = repositoryUtils.getStatusUpdatesFolder()
    if (statusUpdatesFolder.exists() && statusUpdatesFolder.isDirectory) {
      val yearFolders = statusUpdatesFolder.listFiles(new FileFilter {
        override def accept(pathname: File): Boolean = {
          pathname.isDirectory && isNumeric(pathname.getName)
        }
      })
      if (yearFolders != null) {
        yearFolders.foreach { yearFolder =>
          // Remove any leftover temporary archive files from a previous archival run that was interrupted
          // (e.g. an application restart) before it could complete.
          cleanupStaleArchiveTempFiles(yearFolder)
          val monthFolders = yearFolder.listFiles(new FileFilter {
            override def accept(pathname: File): Boolean = {
              pathname.isDirectory && isNumeric(pathname.getName)
            }
          })
          if (monthFolders != null) {
            // Partition the month folders into the two cases handled below - a folder is never a candidate
            // for both, given that whether it is due for a merge depends only on the presence of an archive.
            val monthFoldersToMerge = new util.ArrayList[File]()
            val monthFoldersToArchive = new util.ArrayList[File]()
            monthFolders.foreach { monthFolder =>
              try {
                val folderYearMonth = YearMonth.of(Integer.parseInt(yearFolder.getName), Integer.parseInt(monthFolder.getName))
                val zipArchive = Path.of(yearFolder.getAbsolutePath, monthFolder.getName+".zip")
                if (Files.exists(zipArchive)) {
                  /*
                   * A month folder found alongside its own archive is an anomaly - normally, a folder linked to
                   * active test sessions is never selected for archival below, so the two should never coexist.
                   * It can still arise in the exceptional case of a test session that was already running when
                   * its month was archived, and only completed afterwards - re-creating this folder with the
                   * remaining data for that session. This is handled independently of the archival eligibility
                   * checks (in particular the age threshold), since leaving it in place until the folder would
                   * otherwise be due for archival would mean the folder's test session data stays effectively
                   * invisible in the meantime (reporting always prefers a live folder over an archive for the
                   * same test session). The one check still applied is for active test sessions, so as to never
                   * delete a folder that a running session is still writing into - if found, the merge is
                   * skipped and retried on the next run. Coexistence is also only handled for months before the
                   * current one, since an archive for the current month cannot have been produced by this
                   * process in the first place, and would therefore point to manual intervention.
                   */
                  if (nowYearMonth.isAfter(folderYearMonth)) {
                    if (activeMonths.contains(folderYearMonth)) {
                      logger.warn("Test session folder for year [{}] and month [{}] exists alongside its archive, but has incomplete test sessions - skipping the merge for now.", folderYearMonth.getYear, folderYearMonth.getMonthValue)
                    } else {
                      logger.warn("Test session folder for year [{}] and month [{}] exists alongside its archive. This should not normally occur - merging the folder into the existing archive.", folderYearMonth.getYear, folderYearMonth.getMonthValue)
                      monthFoldersToMerge.add(monthFolder)
                    }
                  }
                } else {
                  // Compared against the last (not first) day of the month so that a folder is only archived
                  // once every test session that could ever have been recorded in it is older than the
                  // threshold.
                  val folderDate = folderYearMonth.atEndOfMonth()
                  /*
                   * Folders to archive are those that:
                   * - Are before the archival threshold (measured from the end of the month).
                   * - Are before the current month.
                   * - Are not related to active test sessions.
                   */
                  if (folderDate.isBefore(archivalThreshold) && nowYearMonth.isAfter(folderYearMonth)) {
                    if (activeMonths.contains(folderYearMonth)) {
                      logger.info("Skipping archival of test session folder for year [{}] and month [{}] due to incomplete test sessions.", folderYearMonth.getYear, folderYearMonth.getMonthValue)
                    } else {
                      monthFoldersToArchive.add(monthFolder)
                    }
                  }
                }
              } catch {
                case _: NumberFormatException =>
                // In case we have unexpected folders that don't match what we expect
              }
            }
            // Process the merge cases first - by the time archival eligibility is (re)considered on a later run,
            // any coexisting archive will already have been merged and removed.
            monthFoldersToMerge.forEach { monthFolder =>
              try {
                mergeMonthFolder(yearFolder, monthFolder)
              } catch {
                case e: Exception =>
                  // Do not let a single problematic month folder prevent the others from being processed.
                  logger.error("Failed to merge test session folder for year [{}] and month [{}] into its existing archive.", yearFolder.getName, monthFolder.getName, e)
              }
            }
            monthFoldersToArchive.forEach { monthFolder =>
              try {
                archiveMonthFolder(yearFolder, monthFolder)
              } catch {
                case e: Exception =>
                  // Do not let a single problematic month folder prevent the others from being processed.
                  logger.error("Failed to archive test session folder for year [{}] and month [{}].", yearFolder.getName, monthFolder.getName, e)
              }
            }
          }
        }
      }
    }
  }

  private def cleanupStaleArchiveTempFiles(yearFolder: File): Unit = {
    val staleTempFiles = yearFolder.listFiles(new FileFilter {
      override def accept(pathname: File): Boolean = {
        pathname.isFile && (pathname.getName.endsWith(TEMP_ARCHIVE_SUFFIX) || pathname.getName.endsWith(TEMP_MERGE_ARCHIVE_SUFFIX))
      }
    })
    if (staleTempFiles != null) {
      staleTempFiles.foreach { staleTempFile =>
        logger.warn("Removing stale temporary test session archive file [{}] left over from a previous, presumably interrupted, archival run.", staleTempFile.getName)
        FileUtils.deleteQuietly(staleTempFile)
      }
    }
  }

  private def mergeMonthFolder(yearFolder: File, monthFolder: File): Unit = {
    val zipArchive = Path.of(yearFolder.getAbsolutePath, monthFolder.getName+".zip")
    val workFolder = Path.of(repositoryUtils.getTempFolder().getAbsolutePath, "archive_merge", yearFolder.getName+"_"+monthFolder.getName+"_"+System.currentTimeMillis())
    val result = new TestSessionArchiveMerger(monthFolder.toPath, zipArchive, workFolder).merge()
    FileUtils.deleteDirectory(monthFolder)
    logger.warn("Merged test session folder for year [{}] and month [{}] into its existing archive: [{}] file(s) added, [{}] file(s) replaced, [{}] session log(s) merged.", yearFolder.getName, monthFolder.getName, result.filesAdded(), result.filesReplaced(), result.filesLogMerged())
  }

  private def archiveMonthFolder(yearFolder: File, monthFolder: File): Unit = {
    val zipArchive = Path.of(yearFolder.getAbsolutePath, monthFolder.getName+".zip")
    // Build the archive in a temporary file first, only replacing it into place once complete, so that an
    // interruption between creating the archive and deleting the folder never leaves the folder deleted
    // without a complete archive having taken its place.
    val tempZipArchive = Path.of(yearFolder.getAbsolutePath, monthFolder.getName+TEMP_ARCHIVE_SUFFIX)
    new ZipArchiver(monthFolder.toPath, tempZipArchive).zip()
    Files.move(tempZipArchive, zipArchive, StandardCopyOption.REPLACE_EXISTING)
    // All OK - delete the folder.
    FileUtils.deleteDirectory(monthFolder)
    logger.info("Archived test session folder for year [{}] and month [{}].", yearFolder.getName, monthFolder.getName)
  }

  private def prepareRestApiDocumentation(): Future[Unit] = {
    Future.successful {
      val apiDocsFile = repositoryUtils.getRestApiDocsDocumentation()
      if (apiDocsFile.exists()) {
        FileUtils.deleteQuietly(apiDocsFile)
      }
      var apiUrl = Configurations.TESTBED_HOME_LINK
      if (apiUrl == "/") {
        apiUrl = s"http://localhost:${sys.env.getOrElse("http.port", 9000)}${Configurations.API_ROOT}/rest"
      } else {
        if (!apiUrl.endsWith("/")) {
          apiUrl += "/"
        }
        apiUrl += Configurations.API_PREFIX+"/rest"
      }
      try {
        Using.resource(Thread.currentThread().getContextClassLoader.getResourceAsStream("api/openapi.json")) { stream =>
          var template = new String(stream.readAllBytes(), StandardCharsets.UTF_8)
          template = StringUtils.replaceEach(template,
            Array("${version}", "${contactEmail}", "${userGuideAddress}", "${apiUrl}"),
            Array(Constants.VersionNumber, Configurations.EMAIL_TO.getOrElse(Array.empty).headOption.getOrElse(Configurations.EMAIL_DEFAULT.getOrElse("-")), Configurations.USERGUIDE_OU, apiUrl)
          )
          Files.createDirectories(apiDocsFile.getParentFile.toPath)
          Files.writeString(apiDocsFile.toPath, template, StandardCharsets.UTF_8)
        }
        logger.info("Prepared REST API documentation")
      } catch {
        case e: Exception =>
          logger.error("Failed to generate REST API documentation", e)
          throw e
      }
    }
  }

  private def isNumeric(name: String): Boolean = {
    try {
      Integer.parseInt(name)
      true
    } catch {
      case _: NumberFormatException =>
        false
    }
  }

  private def prepareTheme(): Future[String] = {
    // Calling this method will parse and cache the active theme.
    systemConfigurationManager.getCssForActiveTheme()
  }

  private def removeOverrideConfiguration(): Future[Unit] = {
    Future.successful {
      if (Configurations.TESTBED_MODE == Constants.ProductionMode) {
        /*
         * If we are running in production we may have secrets defined in a separate configuration file
         * that is generated by the Docker entrypoint script. At this point we have fully loaded our
         * configuration so we can safely delete this file (upon restart it will again be re-created for
         * the duration of the bootstrap process).
         */
        Files.deleteIfExists(Path.of(sys.env.getOrElse("OVERRIDE_CONFIG_PATH", "/usr/local/gitb-ui/conf/overrides.conf")))
      }
    }
  }

}
