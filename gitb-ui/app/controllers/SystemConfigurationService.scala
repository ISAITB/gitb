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

import config.Configurations
import managers.translations.Translations.FieldTranslations
import controllers.util._
import exceptions.ErrorCodes
import managers.{AuthorizationManager, DataTranslationManager, DataTranslationRegistry, I18nManager, ServerEventManager, StartupWizardManager, SystemConfigurationManager}
import models.{Constants, I18nMessage, WelcomeTexts}
import org.apache.commons.io.FileUtils
import play.api.libs.json.{JsBoolean, Json}
import play.api.mvc._
import utils.{HtmlUtil, JsonUtil, RepositoryUtils}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class SystemConfigurationService @Inject()(authorizedAction: AuthorizedAction,
                                           cc: ControllerComponents,
                                           repositoryUtils: RepositoryUtils,
                                           systemConfigurationManager: SystemConfigurationManager,
                                           startupWizardManager: StartupWizardManager,
                                           environment: play.api.Environment,
                                           authorizationManager: AuthorizationManager,
                                           serverEventManager: ServerEventManager,
                                           dataTranslationManager: DataTranslationManager,
                                           i18nManager: I18nManager)
                                          (implicit ec: ExecutionContext) extends AbstractController(cc) {

  /**
   * The translations of the welcome page content, for editing (field to language to text), for the available languages
   * other than the default. Where nothing was recorded for a language and the default-language content is not
   * customised, the built-in default of the language is offered (as this is what the welcome page presents).
   */
  def getWelcomeTranslations(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemConfigurationValues(request).flatMap { _ =>
      val settings = Configurations.LANGUAGE_SETTINGS
      val languages = settings.availableLanguages.filter(_ != settings.defaultLanguage)
      val textOf = (language: String, key: String) => i18nManager.text(language, key)
      dataTranslationManager.getAll(DataTranslationManager.EntityWelcomePage, DataTranslationManager.WelcomePageId).map { stored =>
        val texts = Configurations.WELCOME_TEXTS
        val builtIn: FieldTranslations = WelcomeTexts.DefaultKeys.map { case (field, key) =>
          val customised = texts.valueOf(field) != I18nMessage(key).textInDefaultLanguage
          field -> (if (customised) Map.empty[String, String] else languages.map(language => language -> textOf(language, key)).toMap)
        } + (DataTranslationManager.FieldWelcomeMessage -> (
          if (Configurations.welcomeMessageCustomised) Map.empty[String, String]
          else languages.map(language => language -> Configurations.welcomeMessageBuiltIn(language, textOf)).toMap
        ))
        val fields = builtIn.keySet ++ stored.keySet
        val result = fields.map { field => field -> (builtIn.getOrElse(field, Map.empty[String, String]) ++ stored.getOrElse(field, Map.empty[String, String])) }.toMap
        ResponseConstructor.constructJsonResponse(JsonUtil.jsDataTranslations(result).toString())
      }
    }
  }

  def testEmailSettings(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.checkTestBedAdmin(request).flatMap { _ =>
      val toAddress = ParameterExtractor.requiredBodyParameter(request, ParameterNames.TO)
      val settingsJson = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SETTINGS)
      val emailSettings = JsonUtil.parseJsEmailSettings(settingsJson)
      systemConfigurationManager.testEmailSettings(emailSettings, toAddress).map { errors =>
        var json = Json.obj("success" -> JsBoolean(errors.isEmpty))
        if (errors.isDefined) {
          json = json + ("messages" -> JsonUtil.jsStringArray(errors.get))
        }
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  def getConfigurationValues(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemConfigurationValues(request).flatMap { _ =>
      systemConfigurationManager.getEditableSystemConfigurationValues().map { configs =>
        val json: String = JsonUtil.jsSystemConfigurations(configs).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def updateConfigurationValues(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateSystemConfigurationValues(request).flatMap { _ =>
      val configs = JsonUtil.parseJsSystemConfigurations(ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUES))
      var proceed = true
      val configsToUse = configs.map { config =>
        if (systemConfigurationManager.isEditableSystemParameter(config.name)) {
          if (config.name == Constants.WelcomeMessage && config.parameter.isDefined) {
            config.copy(parameter = Some(HtmlUtil.sanitizeEditorContent(config.parameter.get)))
          } else {
            config
          }
        } else {
          proceed = false
          config
        }
      }
      if (proceed) {
        // Translations of the welcome page content (field to language to text), if provided.
        val translationsToUse: Either[String, Option[FieldTranslations]] = ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS) match {
          case Some(json) => DataTranslationRegistry.prepare(DataTranslationManager.EntityWelcomePage, JsonUtil.parseJsDataTranslations(json)).map(Some(_))
          case None => Right(None)
        }
        translationsToUse match {
          case Left(error) =>
            Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
          case Right(translations) =>
            systemConfigurationManager.updateSystemParameters(configsToUse).flatMap { resultToReport =>
              // Resetting the welcome page content also removes its translations.
              val welcomeReset = configsToUse.exists(config => config.name == Constants.WelcomeTexts && config.parameter.isEmpty)
              val translationsUpdate = if (welcomeReset) {
                dataTranslationManager.deleteFor(DataTranslationManager.EntityWelcomePage, DataTranslationManager.WelcomePageId)
              } else {
                translations.map(values => dataTranslationManager.replace(DataTranslationManager.EntityWelcomePage, DataTranslationManager.WelcomePageId, values)).getOrElse(Future.successful(()))
              }
              translationsUpdate.map { _ =>
                serverEventManager.publishConfiguration()
                ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemConfigurations(resultToReport).toString)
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

  def updateConfigurationValue(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateSystemConfigurationValues(request).flatMap { _ =>
      val name = ParameterExtractor.requiredBodyParameter(request, ParameterNames.NAME)
      var value = ParameterExtractor.optionalBodyParameter(request, ParameterNames.PARAMETER)
      if (systemConfigurationManager.isEditableSystemParameter(name)) {
        if (name == Constants.WelcomeMessage && value.isDefined) {
          value = Some(HtmlUtil.sanitizeEditorContent(value.get))
          if (value.get.isBlank) {
            value = None
          }
        }
        systemConfigurationManager.updateSystemParameter(name, value).map { resultToReport =>
          serverEventManager.publishConfiguration()
          if (resultToReport.isDefined) {
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemConfiguration(resultToReport.get).toString)
          } else {
            ResponseConstructor.constructEmptyResponse
          }
        }
      } else {
        Future.successful {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getCssForTheme: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessThemeData(request).flatMap { _ =>
      systemConfigurationManager.getCssForActiveTheme().map { css =>
        ResponseConstructor.constructCssResponse(css)
      }
    }
  }

  def getThemeResource(themeId: Long, resourceName: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessThemeData(request).flatMap { _ =>
      systemConfigurationManager.getThemeResource(themeId, resourceName).map { resourceFile =>
        if (resourceFile.isDefined) {
          Ok.sendFile(content = resourceFile.get)
        } else {
          NotFound
        }
      }
    }
  }

  private def streamThemeResource(resourcePath: String, themeId: Option[Long]): Result = {
    if (systemConfigurationManager.isBuiltInThemeResource(resourcePath)) {
      // Built-in resource shared under /assets/. Transform to /public/ for the classpath lookup.
      val resourceClassloaderPath = systemConfigurationManager.adaptBuiltInThemeResourcePathForClasspathLookup(resourcePath)
      Ok.sendResource(resourceClassloaderPath, environment.classLoader, inline = true)
    } else {
      // Custom resource.
      if (themeId.isDefined) {
        val themeResource = repositoryUtils.getThemeResource(themeId.get, resourcePath)
        if (themeResource.isDefined) {
          Ok.sendFile(content = themeResource.get)
        } else {
          NotFound
        }
      } else {
        NotFound
      }
    }
  }

  def previewThemeResource: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).map { _ =>
      val themeId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.ID)
      val resourcePath = ParameterExtractor.requiredQueryParameter(request, ParameterNames.NAME)
      streamThemeResource(resourcePath, themeId)
    }
  }

  def getFaviconForTheme: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessThemeData(request).flatMap { _ =>
      systemConfigurationManager.getActiveThemeId().flatMap { activeThemeId =>
        systemConfigurationManager.getFaviconPath().map { faviconPath =>
          streamThemeResource(faviconPath, Some(activeThemeId))
        }
      }
    }
  }

  def getThemes: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      systemConfigurationManager.getThemes(page, limit).map { result =>
        val json: String = JsonUtil.jsSearchResult(result, JsonUtil.jsThemes).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getTheme(themeId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      systemConfigurationManager.getTheme(themeId).map { theme =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTheme(theme).toString)
      }
    }
  }

  def createTheme: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val themeData = ParameterExtractor.extractTheme(request, paramMap)
      if (themeData._3.isDefined) {
        Future.successful {
          themeData._3.get
        }
      } else if (themeData._1.isDefined && themeData._2.isDefined) {
        systemConfigurationManager.themeExists(themeData._1.get.key, None).flatMap { exists =>
          if (exists) {
            Future.successful {
              ResponseConstructor.constructErrorResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.theme.keyExists"), Some("key"))
            }
          } else {
            val referenceThemeId = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.REFERENCE).toLong
            systemConfigurationManager.createTheme(referenceThemeId, themeData._1.get, themeData._2.get).map { _ =>
              ResponseConstructor.constructEmptyResponse
            }
          }
        }
      } else {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.request.missingInformation"))
        }
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def activateTheme(themeId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      systemConfigurationManager.activateTheme(themeId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updateTheme(themeId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val themeData = ParameterExtractor.extractTheme(request, paramMap, Some(themeId))
      if (themeData._3.isDefined) {
        Future.successful {
          themeData._3.get
        }
      } else if (themeData._1.isDefined && themeData._2.isDefined) {
        systemConfigurationManager.themeExists(themeData._1.get.key, Some(themeId)).flatMap { exists =>
          if (exists) {
            Future.successful {
              ResponseConstructor.constructErrorResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.theme.keyExists"), Some("key"))
            }
          } else {
            systemConfigurationManager.updateTheme(themeData._1.get, themeData._2.get).map { _ =>
              ResponseConstructor.constructEmptyResponse
            }
          }
        }
      } else {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.request.missingInformation"))
        }
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def deleteTheme(themeId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageThemes(request).flatMap { _ =>
      systemConfigurationManager.deleteTheme(themeId).map { deleted =>
        if (deleted) {
          ResponseConstructor.constructEmptyResponse
        } else {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.theme.cannotDelete"))
        }
      }
    }
  }

  def completeStartupWizard: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCompleteStartupWizard(request).flatMap { _ =>
      val samples = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SAMPLES).toBoolean
      val updates = ParameterExtractor.requiredBodyParameter(request, ParameterNames.UPDATES).toBoolean
      val api = ParameterExtractor.requiredBodyParameter(request, ParameterNames.API).toBoolean
      val defaultLanguage = ParameterExtractor.optionalBodyParameter(request, ParameterNames.DEFAULT_LANGUAGE).map(_.trim).filter(_.nonEmpty)
      val availableLanguages = ParameterExtractor.optionalBodyParameter(request, ParameterNames.AVAILABLE_LANGUAGES).map(_.split(',').toList.map(_.trim).filter(_.nonEmpty))
      startupWizardManager.completeStartupWizard(samples, updates, api, defaultLanguage, availableLanguages).map { _ =>
        serverEventManager.publishConfiguration()
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def prepareForShutdown: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).map { _ =>
      val enable = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.ENABLE).getOrElse(false)
      Configurations.PREPARE_FOR_SHUTDOWN = enable
      serverEventManager.publishConfiguration()
      ResponseConstructor.constructEmptyResponse
    }
  }

  def getRestApiEndpointsFromDocumentation: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).map { _ =>
      val endpoints = systemConfigurationManager.getRestApiEndpointsFromDocumentation()
      ResponseConstructor.constructJsonResponse(JsonUtil.jsRestApiEndpointLimits(endpoints, withDescriptions = true).toString)
    }
  }

}
