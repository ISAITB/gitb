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
import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, ResponseConstructor}
import exceptions.ErrorCodes
import managers.translations.TranslationValidator
import managers.{AuthorizationManager, DataTranslationManager, DataTranslationRegistry, I18nManager, ServerEventManager, TranslationOverrideManager}
import models.I18nMessage
import org.apache.commons.io.FileUtils
import play.api.libs.json.Json
import play.api.mvc._
import utils.{JsonUtil, RepositoryUtils}

import java.nio.charset.{CharacterCodingException, StandardCharsets}
import java.nio.file.Files
import java.util.zip.{ZipEntry, ZipOutputStream}
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

/**
 * Service to manage the overrides of the built-in UI texts (translations) set by administrators.
 */
class TranslationOverrideService @Inject() (authorizedAction: AuthorizedAction,
                                            cc: ControllerComponents,
                                            translationOverrideManager: TranslationOverrideManager,
                                            authorizationManager: AuthorizationManager,
                                            serverEventManager: ServerEventManager,
                                            repositoryUtils: RepositoryUtils,
                                            i18nManager: I18nManager)
                                           (implicit ec: ExecutionContext) extends AbstractController(cc) {

  // The maximum size of an uploaded file (the complete English bundle is around 0.3 MB).
  private val MaxFileSize = 4L * 1024 * 1024
  private val MaxNameLength = 100
  // The identifier of the file field of the upload form (for the UI to highlight it).
  private val FileField = "file"
  private val FileTypes = Set("builtin", "override", "effective")

  private def badRequest(key: String): Future[Result] = {
    Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(key)))
  }

  /**
   * An error related to a form field (identified by the hint), which the UI presents next to the field.
   */
  private def fieldError(key: String, hint: String, code: Int = ErrorCodes.INVALID_REQUEST): Future[Result] = {
    Future.successful(ResponseConstructor.constructErrorResponse(code, I18nMessage(key), Some(hint)))
  }

  private def withValidLanguage(language: String)(fn: => Future[Result]): Future[Result] = {
    if (TranslationValidator.isValidLanguage(language)) fn else badRequest("error.translations.invalidLanguage")
  }

  private def fileTypeOf(request: Request[AnyContent]): Option[String] = {
    Some(ParameterExtractor.optionalQueryParameter(request, ParameterNames.TYPE).getOrElse("effective")).filter(FileTypes.contains)
  }

  private def fileNameFor(language: String, fileType: String): String = {
    fileType match {
      case "builtin" => "ui_%s.properties".formatted(language)
      case other => "ui_%s.%s.properties".formatted(language, other)
    }
  }

  private def attachment(name: String): (String, String) = {
    CONTENT_DISPOSITION -> "attachment; filename=\"%s\"".formatted(name)
  }

  /**
   * The status of the translations of all languages.
   */
  def getOverview: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      translationOverrideManager.getOverview().map { overview =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationLanguageOverviews(overview).toString())
      }
    }
  }

  /**
   * The report of the translations of a language.
   */
  def getReport(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      withValidLanguage(language) {
        translationOverrideManager.getReport(language).map { rows =>
          ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationReportRows(rows).toString())
        }
      }
    }
  }

  /**
   * Download the texts of a language as a .properties file.
   */
  def downloadFile(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      withValidLanguage(language) {
        fileTypeOf(request) match {
          case Some(fileType) =>
            translationOverrideManager.getFile(language, fileType).map {
              case Some(text) => Ok(text).as("text/plain; charset=UTF-8").withHeaders(attachment(fileNameFor(language, fileType)))
              case None => NotFound
            }
          case None => badRequest("error.translations.invalidFileType")
        }
      }
    }
  }

  /**
   * Download the .properties files of all languages in a ZIP archive. The files are prepared one by one in a temporary
   * folder (so that the texts of only one language are held in memory at a time) from which the archive is built and
   * streamed. The folder is removed once the response was consumed or if the preparation failed.
   */
  def downloadArchive: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      fileTypeOf(request) match {
        case Some(fileType) =>
          val tempFolder = Files.createTempDirectory(Files.createDirectories(repositoryUtils.getTempFolder().toPath), "i18n_")
          val result = translationOverrideManager.getOverview().flatMap { overview =>
            val languages = fileType match {
              case "override" => overview.filter(_.hasOverride)
              case "builtin" => overview.filter(_.builtIn)
              case _ => overview
            }
            // One language at a time.
            languages.foldLeft(Future.successful(List.empty[String])) { (previous, language) =>
              previous.flatMap { names =>
                translationOverrideManager.getFile(language.language, fileType).map {
                  case Some(text) =>
                    val name = fileNameFor(language.language, fileType)
                    Files.writeString(tempFolder.resolve(name), text, StandardCharsets.UTF_8)
                    names :+ name
                  case None => names
                }
              }
            }.map { names =>
              val archive = tempFolder.resolve("translations_%s.zip".formatted(fileType))
              Using.resource(new ZipOutputStream(Files.newOutputStream(archive))) { zip =>
                names.foreach { name =>
                  zip.putNextEntry(new ZipEntry(name))
                  Files.copy(tempFolder.resolve(name), zip)
                  zip.closeEntry()
                }
              }
              Ok.sendFile(
                content = archive.toFile,
                fileName = _ => Some(archive.getFileName.toString),
                onClose = () => FileUtils.deleteQuietly(tempFolder.toFile)
              ).as("application/zip")
            }
          }
          result.failed.foreach(_ => FileUtils.deleteQuietly(tempFolder.toFile))
          result
        case None => badRequest("error.translations.invalidFileType")
      }
    }
  }

  /**
   * Check (dry run) or save the override of a language from an uploaded .properties file. The response contains the
   * issues found and whether the override was applied (which it never is for a dry run or if there are blocking issues).
   */
  def saveOverride(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      withValidLanguage(language) {
        ParameterExtractor.extractFiles(request).get(ParameterNames.FILE) match {
          case Some(fileInfo) =>
            if (!fileInfo.name.toLowerCase.endsWith(".properties")) {
              fieldError("error.translations.invalidFileType.upload", FileField)
            } else if (fileInfo.file.length() > MaxFileSize) {
              fieldError("error.translations.fileTooLarge", FileField)
            } else if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(List(fileInfo.file))) {
              fieldError("error.virusScan.file", FileField, ErrorCodes.VIRUS_FOUND)
            } else {
              val text = try {
                Some(Files.readString(fileInfo.file.toPath, StandardCharsets.UTF_8))
              } catch {
                case _: CharacterCodingException => None
              }
              if (text.isEmpty) {
                fieldError("error.translations.invalidEncoding", FileField)
              } else {
                val paramMap = ParameterExtractor.paramMap(request)
                val dryRun = ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.DRY_RUN).getOrElse(false)
                // A language is being added (it must not be defined already and needs a name).
                val create = ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.CREATE).getOrElse(false)
                val endonym = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.ENDONYM).map(_.trim).filter(_.nonEmpty)
                if (endonym.exists(_.length > MaxNameLength) || (create && endonym.isEmpty)) {
                  fieldError("error.translations.endonymRequired", "languageName")
                } else if (create) {
                  // The name of the language in the language itself and in other languages.
                  val names = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.NAMES).map(JsonUtil.parseJsTexts).getOrElse(Map.empty) + (language -> endonym.get)
                  DataTranslationRegistry.prepare(DataTranslationManager.EntityLanguage, Map(DataTranslationManager.FieldName -> names)) match {
                    case Left(error) => fieldError(error, "languageName")
                    case Right(prepared) =>
                      translationOverrideManager.languageDefined(language).flatMap { defined =>
                        if (defined) fieldError("error.translations.languageExists", "languageCode") else processUpload(language, text.get, dryRun, create, prepared.get(DataTranslationManager.FieldName))
                      }
                  }
                } else {
                  processUpload(language, text.get, dryRun, create, None)
                }
              }
            }
          case None => fieldError("error.translations.noFile", FileField)
        }
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  private def processUpload(language: String, text: String, dryRun: Boolean, create: Boolean, names: Option[Map[String, String]]): Future[Result] = {
    // A language that is being added is expected to have all texts.
    if (dryRun) {
      translationOverrideManager.preview(language, text, create).map { result =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationValidationResult(result, applied = false).toString())
      }
    } else {
      translationOverrideManager.save(language, text, create, names).map {
        case Left(result) =>
          ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationValidationResult(result, applied = false).toString())
        case Right(saved) =>
          // The supported languages may have changed.
          serverEventManager.publishConfiguration()
          ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationValidationResult(saved.validation, applied = true, saved.overview).toString())
      }
    }
  }

  /**
   * Replace the names (in the language itself and in other languages) of a language that was added by an administrator.
   * The resulting status of the language is returned.
   */
  def saveNames(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      withValidLanguage(language) {
        translationOverrideManager.languageDefined(language).flatMap { defined =>
          if (!defined || i18nManager.isBuiltInLanguage(language)) {
            badRequest("error.translations.invalidLanguage")
          } else {
            val names = JsonUtil.parseJsTexts(ParameterExtractor.requiredBodyParameter(request, ParameterNames.NAMES))
            if (names.get(language).forall(_.trim.isEmpty)) {
              fieldError("error.translations.endonymRequired", "languageName")
            } else {
              DataTranslationRegistry.prepare(DataTranslationManager.EntityLanguage, Map(DataTranslationManager.FieldName -> names)) match {
                case Left(error) => fieldError(error, "languageName")
                case Right(prepared) =>
                  translationOverrideManager.saveNames(language, prepared(DataTranslationManager.FieldName)).map { overview =>
                    // The names of languages are part of the texts presented by the application.
                    serverEventManager.publishConfiguration()
                    overview.map(x => ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationLanguageOverview(x).toString())).getOrElse(ResponseConstructor.constructEmptyResponse)
                  }
              }
            }
          }
        }
      }
    }
  }

  /**
   * The name of a language in the language itself and in the default and available languages, as far as they can be
   * determined from its code.
   */
  def suggestLanguageName(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).map { _ =>
      if (TranslationValidator.isValidLanguage(language)) {
        ResponseConstructor.constructJsonResponse(Json.obj(
          "endonym" -> translationOverrideManager.suggestEndonym(language),
          "names" -> translationOverrideManager.suggestNames(language)
        ).toString())
      } else {
        ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage("error.translations.invalidLanguage"))
      }
    }
  }

  /**
   * Delete the override of a language.
   */
  def deleteOverride(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemSettings(request).flatMap { _ =>
      withValidLanguage(language) {
        if (translationOverrideManager.canDelete(language)) {
          translationOverrideManager.delete(language).map { overview =>
            serverEventManager.publishConfiguration()
            // The resulting status of the language is returned (unless the language no longer exists).
            overview.map(x => ResponseConstructor.constructJsonResponse(JsonUtil.jsTranslationLanguageOverview(x).toString())).getOrElse(ResponseConstructor.constructEmptyResponse)
          }
        } else {
          badRequest("error.translations.languageInUse")
        }
      }
    }
  }

}
