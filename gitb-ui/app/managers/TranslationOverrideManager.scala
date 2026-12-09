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

import config.Configurations
import managers.translations.{TranslationIssue, TranslationValidationResult, TranslationValidator}
import models.{TranslationLanguageOverview, TranslationOverrides, TranslationReportRow, TranslationSaveResult}
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import org.slf4j.{Logger, LoggerFactory}
import play.api.libs.json.{JsObject, JsString, Json}

import java.sql.Timestamp
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

object TranslationOverrideManager {

  /**
   * Parses the stored baseline (a JSON object of key to built-in text). Invalid content is treated as an empty baseline.
   */
  def parseBaseline(json: String): Map[String, String] = {
    readBaseline(json).getOrElse(Map.empty)
  }

  /**
   * Parses a baseline, returning no value if the content is invalid.
   */
  def readBaseline(json: String): Option[Map[String, String]] = {
    try {
      Some(Json.parse(json).as[JsObject].fields.map(field => field._1 -> field._2.as[String]).toMap)
    } catch {
      case _: Exception => None
    }
  }

  /**
   * @param indented Whether to record each entry on its own line (for content that is to be read by users).
   */
  def baselineToJson(baseline: Iterable[(String, String)], indented: Boolean = false): String = {
    val json = JsObject(baseline.map(entry => entry._1 -> JsString(entry._2)).toSeq)
    if (indented) Json.prettyPrint(json) else Json.stringify(json)
  }

}

/**
 * Manages the overrides of the built-in UI texts that administrators can set per language. An override is stored as a
 * whole per language (entries identical to the built-in text are not kept) together with the built-in texts it
 * replaced (the baseline), which allows detecting built-in texts that changed after the override was saved.
 *
 * The overrides are held in memory by the I18nManager (reloaded here whenever they change).
 */
@Singleton
class TranslationOverrideManager @Inject() (dbConfigProvider: DatabaseConfigProvider,
                                            i18nManager: I18nManager,
                                            dataTranslationManager: DataTranslationManager)
                                           (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  private final val logger: Logger = LoggerFactory.getLogger(classOf[TranslationOverrideManager])

  private def english: Map[String, String] = i18nManager.builtInUi("en")

  private def parseBaseline(json: String): Map[String, String] = TranslationOverrideManager.parseBaseline(json)

  private def baselineToJson(baseline: Iterable[(String, String)]): String = TranslationOverrideManager.baselineToJson(baseline)

  /**
   * Load the overrides from the DB and make them effective. This is to be called at startup and after any change.
   */
  def reload(): Future[Unit] = {
    DB.run(PersistenceSchema.translationOverrides.result).map { rows =>
      i18nManager.setUiOverrides(rows.map(row => row.language -> usableEntries(row.language, row.content)).toMap)
    }
  }

  /**
   * The entries of a stored override that can be used without risk. Overrides are validated when they are saved but may
   * become invalid afterwards (e.g. a built-in text now has different placeholders, or the stored content was
   * changed). A problem must never make the Test Bed unusable, so an entry with a blocking problem is ignored (the
   * text then comes from the built-in texts or, for a language that is not built in, from the default language) and
   * if the content as a whole cannot be trusted (e.g. it cannot be parsed) the override is ignored altogether.
   */
  private def usableEntries(language: String, content: String): Map[String, String] = {
    try {
      val parsed = TranslationValidator.parseProperties(content)
      if (!TranslationValidator.isValidLanguage(language) || parsed.issues.exists(issue => issue.blocking && issue.key.isEmpty)) {
        logger.warn("Ignoring the translation overrides of language [{}] as they could not be processed.", language)
        Map.empty
      } else {
        val validation = TranslationValidator.validate(language, parsed.entries, english, i18nManager.builtInUi(language), Map.empty, parsed.lines)
        val blockingIssues = (parsed.issues ++ validation.issues).filter(_.blocking)
        val blocked = blockingIssues.flatMap(_.key).toSet
        if (blockingIssues.exists(_.key.isEmpty)) {
          logger.warn("Ignoring the translation overrides of language [{}] as they could not be processed.", language)
          Map.empty
        } else {
          if (blocked.nonEmpty) {
            logger.warn("Ignoring the translation overrides of language [{}] for keys with problems: {}", language, blocked.toList.sorted.mkString(", "))
          }
          parsed.entries.filterNot(entry => blocked.contains(entry._1)).toMap
        }
      }
    } catch {
      case e: Exception =>
        logger.warn("Ignoring the translation overrides of language [%s] as they could not be processed.".formatted(language), e)
        Map.empty
    }
  }

  private def getOverride(language: String): Future[Option[TranslationOverrides]] = {
    DB.run(PersistenceSchema.translationOverrides.filter(_.language === language).result.headOption)
  }

  /**
   * Whether texts are already defined for a language (it is built in or has overridden texts).
   */
  def languageDefined(language: String): Future[Boolean] = {
    if (i18nManager.isBuiltInLanguage(language)) {
      Future.successful(true)
    } else {
      getOverride(language).map(_.isDefined)
    }
  }

  /**
   * The name of a language in the language itself, if this can be determined for a language code.
   */
  def suggestEndonym(language: String): Option[String] = {
    i18nManager.jvmLanguageName(language, language)
  }

  /**
   * The name of a language in the languages it can be presented in (the default and available ones), where this can be
   * determined for a language code.
   */
  def suggestNames(language: String): Map[String, String] = {
    (i18nManager.defaultLanguage() :: i18nManager.availableLanguages()).distinct
      .filter(_ != language)
      .flatMap(presentedIn => i18nManager.jvmLanguageName(language, presentedIn).map(presentedIn -> _))
      .toMap
  }

  /**
   * Check an uploaded .properties text for a language, without saving it.
   */
  def preview(language: String, text: String, requireAll: Boolean = false): Future[TranslationValidationResult] = {
    Future.successful {
      val parsed = TranslationValidator.parseProperties(text)
      val validation = TranslationValidator.validate(language, parsed.entries, english, i18nManager.builtInUi(language), Map.empty, parsed.lines, requireAll)
      validation.copy(issues = parsed.issues ++ validation.issues)
    }
  }

  /**
   * Save an uploaded .properties text as the override of a language (replacing any previous override). Nothing is saved
   * if the text has blocking issues (the result is returned as a Left). A text without any entry that differs from the
   * built-in texts removes the override.
   */
  def save(language: String, text: String, requireAll: Boolean = false, names: Option[Map[String, String]] = None): Future[Either[TranslationValidationResult, TranslationSaveResult]] = {
    preview(language, text, requireAll).flatMap { result =>
      if (result.hasBlockingIssues) {
        Future.successful(Left(result))
      } else {
        val builtIn = i18nManager.builtInUi(language)
        val updatedAt = new Timestamp(System.currentTimeMillis())
        val action = if (result.accepted.isEmpty) {
          PersistenceSchema.translationOverrides.filter(_.language === language).delete
        } else {
          PersistenceSchema.translationOverrides.insertOrUpdate(TranslationOverrides(
            language,
            TranslationValidator.writeProperties(result.accepted),
            baselineToJson(result.accepted.flatMap(entry => builtIn.get(entry._1).map(entry._1 -> _))),
            updatedAt
          ))
        }
        // The names of a language that is added (in the language itself and in other languages) are saved with the override.
        val namesAction = names.map(x => dataTranslationManager.replaceAction(DataTranslationManager.EntityLanguage, language, Map(DataTranslationManager.FieldName -> x))).getOrElse(DBIO.successful(()))
        // The status of the language is determined from the validation that was just made.
        for {
          _ <- DB.run(action.andThen(namesAction).transactionally)
          _ <- reload()
          _ <- if (names.isDefined) dataTranslationManager.changed(DataTranslationManager.EntityLanguage, Some(language)) else Future.successful(())
          currentNames <- namesOf(language)
        } yield Right(TranslationSaveResult(result, Some(toOverview(language, Some(updatedAt).filter(_ => result.accepted.nonEmpty), result.accepted, result.issues, currentNames))))
      }
    }
  }

  /**
   * The names of a language that is not built in (language to name).
   */
  private def namesOf(language: String): Future[Map[String, String]] = {
    if (i18nManager.isBuiltInLanguage(language)) {
      Future.successful(Map.empty)
    } else {
      dataTranslationManager.getAll(DataTranslationManager.EntityLanguage, language).map(_.getOrElse(DataTranslationManager.FieldName, Map.empty))
    }
  }

  /**
   * Replace the names of a language that is not built in (language to name). The resulting status of the language is
   * returned.
   */
  def saveNames(language: String, names: Map[String, String]): Future[Option[TranslationLanguageOverview]] = {
    for {
      _ <- dataTranslationManager.replace(DataTranslationManager.EntityLanguage, language, Map(DataTranslationManager.FieldName -> names))
      row <- getOverride(language)
      currentNames <- namesOf(language)
    } yield {
      val (entries, validation) = check(language, row)
      Some(toOverview(language, row.map(_.updatedAt), entries, validation.issues, currentNames))
    }
  }

  /**
   * Whether the override of a language can be deleted. A language that is not built in cannot be deleted while it
   * is the default language or available to users, as it would have no texts of its own.
   */
  def canDelete(language: String): Boolean = {
    i18nManager.isBuiltInLanguage(language) ||
      (Configurations.LANGUAGE_SETTINGS.defaultLanguage != language && !Configurations.LANGUAGE_SETTINGS.availableLanguages.contains(language))
  }

  /**
   * Delete the override of a language.
   */
  def delete(language: String): Future[Option[TranslationLanguageOverview]] = {
    // The names of a language that is not built in go with the language.
    val builtIn = i18nManager.isBuiltInLanguage(language)
    val namesAction = if (builtIn) DBIO.successful(()) else dataTranslationManager.deleteAction(DataTranslationManager.EntityLanguage, List(language))
    for {
      _ <- DB.run(PersistenceSchema.translationOverrides.filter(_.language === language).delete.andThen(namesAction).transactionally)
      _ <- reload()
      _ <- if (builtIn) Future.successful(()) else dataTranslationManager.changed(DataTranslationManager.EntityLanguage, Some(language))
    } yield {
      // A language that is not built in no longer exists. Otherwise it has no replacements and so nothing to validate.
      Some(language).filter(i18nManager.isBuiltInLanguage).map(x => toOverview(x, None, List.empty, List.empty))
    }
  }

  /**
   * The validated override of a language: its entries and the issues found, including those that arise because the
   * built-in texts changed since the override was saved.
   */
  private def check(language: String, row: Option[TranslationOverrides]): (List[(String, String)], TranslationValidationResult) = {
    val entries = row.map(r => TranslationValidator.parseProperties(r.content).entries).getOrElse(List.empty)
    val baseline = row.map(r => parseBaseline(r.baseline)).getOrElse(Map.empty)
    (entries, TranslationValidator.validate(language, entries, english, i18nManager.builtInUi(language), baseline))
  }

  /**
   * The status of the translations of every language (built-in languages and those added through overrides).
   */
  def getOverview(onlyLanguages: Option[Set[String]] = None): Future[List[TranslationLanguageOverview]] = {
    for {
      rows <- DB.run(PersistenceSchema.translationOverrides.result)
      allNames <- dataTranslationManager.getAllOfType(DataTranslationManager.EntityLanguage)
    } yield {
      val rowsByLanguage = rows.map(row => row.language -> row).toMap
      val languages = (i18nManager.availableUiLanguages() ++ rowsByLanguage.keys).distinct.filter(language => onlyLanguages.forall(_.contains(language))).sorted
      languages.map { language =>
        val row = rowsByLanguage.get(language)
        val (entries, validation) = check(language, row)
        val names = if (i18nManager.isBuiltInLanguage(language)) Map.empty[String, String] else allNames.get(language).flatMap(_.get(DataTranslationManager.FieldName)).getOrElse(Map.empty[String, String])
        toOverview(language, row.map(_.updatedAt), entries, validation.issues, names)
      }
    }
  }

  /**
   * The status of the translations of a language from its overriding entries and the issues found for them.
   */
  private def toOverview(language: String, updatedAt: Option[Timestamp], entries: List[(String, String)], issues: List[TranslationIssue], names: Map[String, String] = Map.empty): TranslationLanguageOverview = {
    val builtIn = i18nManager.builtInUi(language)
    val issuesByKind = issues.groupBy(_.kind)
    def count(kind: String): Int = issuesByKind.get(kind).map(_.size).getOrElse(0)
    val overriddenKeys = entries.map(_._1).toSet
    TranslationLanguageOverview(
      language = language,
      builtIn = i18nManager.isBuiltInLanguage(language),
      hasOverride = updatedAt.isDefined,
      updatedAt = updatedAt,
      // The name of an added language is part of its entries but not a text that was overridden.
      overridden = entries.count(entry => i18nManager.isBuiltInLanguage(language) || entry._1 != TranslationValidator.languageNameKey(language)),
      changed = count(TranslationIssue.Changed),
      orphans = count(TranslationIssue.Orphan),
      invalid = issues.count(_.blocking),
      missing = english.keys.count(key => !builtIn.contains(key) && !overriddenKeys.contains(key)),
      names = names
    )
  }

  /**
   * The report of the translations of a language: a row per key of the English texts, followed by the overridden
   * keys that no longer exist.
   */
  def getReport(language: String): Future[List[TranslationReportRow]] = {
    getOverride(language).map { row =>
      val (entries, validation) = check(language, row)
      val overrides = entries.toMap
      val builtIn = i18nManager.builtInUi(language)
      val effective = i18nManager.ui(language)
      val issuesByKey = validation.issues.filter(_.key.isDefined).groupBy(_.key.get).view.mapValues(_.map(_.kind)).toMap
      val knownKeys = i18nManager.uiKeys()
      val orphanKeys = entries.map(_._1).filterNot(english.contains)
      (knownKeys ++ orphanKeys).map { key =>
        val status = if (overrides.contains(key)) "overridden" else if (builtIn.contains(key)) "builtIn" else "missing"
        TranslationReportRow(key, status, builtIn.get(key), overrides.get(key), effective.get(key), issuesByKey.getOrElse(key, List.empty))
      }
    }
  }

  /**
   * The content of a downloadable .properties file for a language. The type is "builtin" (the file as packaged),
   * "override" (the overriding texts) or "effective" (the texts in use). Texts are in the order of the English bundle.
   */
  def getFile(language: String, fileType: String): Future[Option[String]] = {
    fileType match {
      case "builtin" =>
        // The file as packaged, with the notice for administrators instead of the one for the translators of the Test Bed.
        Future.successful(i18nManager.builtInUiFile(language).map(text => fileHeader(language) + withoutHeader(text)))
      case "override" =>
        getOverride(language).map(_.map(row => fileHeader(language) + TranslationValidator.writeProperties(TranslationValidator.parseProperties(row.content).entries)))
      case "effective" =>
        Future.successful {
          val texts = i18nManager.ui(language)
          val keys = i18nManager.uiKeys()
          Some(fileHeader(language) + TranslationValidator.writeProperties(keys.filter(texts.contains).map(key => key -> texts(key)) ++ texts.keys.filterNot(english.contains).toList.sorted.map(key => key -> texts(key))))
        }
      case _ =>
        Future.successful(None)
    }
  }

  private val HeaderLine = "# " + "-" * 118

  /**
   * The notice at the start of the downloaded files.
   */
  private def fileHeader(language: String): String = {
    List(
      HeaderLine,
      "# Test Bed UI texts - %s.".formatted(i18nManager.languageLabel(language)),
      "#",
      "# Conventions:",
      "#  - Texts are UTF-8 encoded ICU message formatted. Keys are area.subArea.purpose and should not be changed.",
      "#  - Placeholders use {name}. The community labels are available in every message as {organisation},",
      "#    {organisationLower}, {organisations}, {organisationsLower} (same for domain, specification,",
      "#    specificationGroup, specificationInGroup, actor, endpoint, system).",
      "#  - Use a single ' for apostrophes; to output a literal { or } wrap it in quotes: '{'.",
      HeaderLine
    ).mkString("", "\n", "\n\n")
  }

  /**
   * The text of a packaged bundle without its leading notice (the comment block between two lines of dashes).
   */
  private def withoutHeader(text: String): String = {
    val lines = text.split("\r\n|\n|\r", -1).toList
    if (lines.headOption.exists(_.startsWith("# ------"))) {
      val end = lines.indexWhere(_ == lines.head, 1)
      if (end > 0) lines.drop(end + 1).dropWhile(_.trim.isEmpty).mkString("\n") else text
    } else {
      text
    }
  }

}
