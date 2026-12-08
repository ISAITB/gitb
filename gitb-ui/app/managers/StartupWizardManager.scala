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

import managers.`export`.{ImportCompleteManager, SandboxImportOptions}
import config.Configurations
import models.{Constants, LanguageSettings}
import models.health.SoftwareVersionCheckSettings
import org.apache.commons.io.FileUtils
import play.api.db.slick.DatabaseConfigProvider
import utils.{JsonUtil, RepositoryUtils}

import java.nio.file.{Files, StandardCopyOption}
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

@Singleton
class StartupWizardManager @Inject() (systemConfigurationManager: SystemConfigurationManager,
                                      importCompleteManager: ImportCompleteManager,
                                      repositoryUtils: RepositoryUtils,
                                      dbConfigProvider: DatabaseConfigProvider)
                                     (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  def completeStartupWizard(samples: Boolean, updates: Boolean, api: Boolean, defaultLanguage: Option[String] = None, availableLanguages: Option[List[String]] = None): Future[Unit] = {
    // Only persist the language settings if they differ from those in effect (an unchanged, environment-derived configuration stays as is)
    val languageSettingsToApply = defaultLanguage.map { language =>
      val current = Configurations.LANGUAGE_SETTINGS
      LanguageSettings.normalise(language, availableLanguages.getOrElse(List.empty), current.supportDataTranslations, current.highlightMissingTranslations)
    }.filter(settings => settings.defaultLanguage != Configurations.LANGUAGE_SETTINGS.defaultLanguage || settings.availableLanguages != Configurations.LANGUAGE_SETTINGS.availableLanguages)
    val action =       for {
      // Configure the languages
      _ <- languageSettingsToApply.map { settings =>
        systemConfigurationManager.updateSystemParameterInternal(Constants.LanguageSettings, Some(JsonUtil.jsLanguageSettings(settings).toString()), applySetting = true)
      }.getOrElse(DBIO.successful(()))
      // Disable the startup wizard
      _ <- systemConfigurationManager.updateSystemParameterInternal(Constants.StartupWizard, Some("false"), applySetting = true)
      // Configure the REST API
      _ <- systemConfigurationManager.updateSystemParameterInternal(Constants.RestApiEnabled, Some(api.toString), applySetting = true)
      // Configure software update checks
      _ <- {
        val config = SoftwareVersionCheckSettings.fromEnvironment().copy(enabled = updates)
        systemConfigurationManager.updateSystemParameterInternal(Constants.SoftwareVersionCheck, Some(JsonUtil.jsSoftwareVersionCheckSettings(config).toString()), applySetting = true)
      }
    } yield ()
    DB.run(action.transactionally).flatMap { _ =>
      // Import samples (if needed)
      if (samples) {
        val samplesArchive = repositoryUtils.createTempFile("samples_", Some(".zip"))
        Using.resource(Thread.currentThread().getContextClassLoader.getResourceAsStream("other/samples.zip")) { stream =>
          Files.copy(stream, samplesArchive, StandardCopyOption.REPLACE_EXISTING)
        }
        // The samples may be installed again: existing data that is not part of them must be retained.
        importCompleteManager.importSandboxData(samplesArchive.toFile, "samples", checkArchiveHash = false, options = SandboxImportOptions.default.copy(deleteUnmatched = false)).map { result =>
          if (!result.processingComplete) {
            throw new IllegalStateException("Unexpected error occurred while importing the samples")
          }
        }.andThen { _ =>
          FileUtils.deleteQuietly(samplesArchive.toFile)
        }
      } else {
        Future.successful(())
      }
    }
  }

}
