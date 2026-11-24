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
import models.I18nMessage
import org.slf4j.{Logger, LoggerFactory}
import play.api.mvc.RequestHeader
import utils.PseudoLocale

import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.{Locale, Properties}
import javax.inject.Singleton
import scala.jdk.CollectionConverters._

object I18nManager {

  /** The language that is always present and acts as the last fallback. */
  private val DefaultLanguage = "en"

  /** The official EU languages for which built-in bundles are (or will be) provided. */
  private val BuiltInLanguages: List[String] = List(
    "bg", "cs", "da", "de", "el", "en", "es", "et", "fi", "fr", "ga", "hr",
    "hu", "it", "lt", "lv", "mt", "nl", "pl", "pt", "ro", "sk", "sl", "sv"
  )

  private val PlaceholderPattern = """\{(\w+)}""".r

  /** The languages for which the JVM has locale data. */
  private lazy val JvmLocaleLanguages: Set[String] = Locale.getAvailableLocales.map(_.getLanguage).toSet

  /** The cookie in which the browser's selected language is recorded (see the Angular LanguageService). */
  val LanguageCookieName = "ITB-LANGUAGE"

  private def normalise(language: String): String = {
    Option(language).map(_.trim.toLowerCase).filter(_.nonEmpty).map(_.split("[-_]").head).getOrElse(DefaultLanguage)
  }

  /**
   * The language recorded in the language cookie of the request, if it is among the available languages.
   */
  def cookieLanguage(request: RequestHeader): Option[String] = {
    request.cookies.get(LanguageCookieName)
      .map(cookie => normalise(cookie.value))
      .filter(Configurations.LANGUAGE_SETTINGS.availableLanguages.contains)
  }

  /**
   * The language to use for a request: the one in the language cookie, otherwise the default language of the instance.
   */
  def languageOfRequest(request: RequestHeader): String = {
    cookieLanguage(request).getOrElse(Configurations.LANGUAGE_SETTINGS.defaultLanguage)
  }

}

/**
 * Provides access to the Test Bed's translations. Two bundle sets are managed, both loaded from the classpath
 * (conf/i18n):
 *  - "ui" (ui_[lang].properties): the texts presented by the Angular app, and texts of the backend that are keyed
 *    from the UI (e.g. report labels). These are the only translations that are meant to be overridable by
 *    administrators.
 *  - "internal" (internal_[lang].properties): texts that are built-in and not overridable (e.g. emails, health
 *    check summaries).
 *
 * Texts are resolved for a language by layering: the effective bundle of a language is the English bundle,
 * overridden by the bundle of the requested language. A key missing from both resolves to "[key]".
 *
 * Only simple {name} placeholders are supported on the server side. ICU syntax (plurals, selects) is reserved for
 * keys that are rendered by the Angular app.
 */
@Singleton
class I18nManager {

  import I18nManager._

  private final val logger: Logger = LoggerFactory.getLogger(classOf[I18nManager])

  private val loadedUiBundles: Map[String, Map[String, String]] = loadBundles("ui")
  // The pseudo-locale (for testing layouts) is generated from the English texts and only available in development mode.
  // The operation mode is determined at start-up (PostStartHook), after this manager has been created, so the bundles are
  // resolved against the mode in force when they are used (and again once the mode becomes known): the callers that react
  // to the start-up (reloading the overrides) clear the derived caches and refresh the supported languages.
  @volatile private var resolvedUiBundles: (String, Map[String, Map[String, String]]) = (null, loadedUiBundles)
  private def uiBundles: Map[String, Map[String, String]] = {
    val mode = Configurations.TESTBED_MODE
    val current = resolvedUiBundles
    if (current._1 == mode) {
      current._2
    } else {
      val bundles = if (mode == models.Constants.DevelopmentMode && loadedUiBundles.contains(DefaultLanguage)) {
        loadedUiBundles + (PseudoLocale.Language -> PseudoLocale.convert(loadedUiBundles(DefaultLanguage)))
      } else {
        loadedUiBundles
      }
      resolvedUiBundles = (mode, bundles)
      bundles
    }
  }
  private val internalBundles: Map[String, Map[String, String]] = loadBundles("internal")
  // The texts that administrators have set to override the built-in ones, per language (these are node-local copies of
  // the persisted overrides and are replaced as a whole).
  @volatile private var uiOverrides: Map[String, Map[String, String]] = Map.empty
  // The names of the languages added by administrators, as texts of each language they are presented in (language to
  // the text key of the name to the name).
  @volatile private var languageNames: Map[String, Map[String, String]] = Map.empty
  // The effective texts per language, which also depend on the default language (the fallback of other languages).
  private val uiEffective = new java.util.concurrent.ConcurrentHashMap[(String, String), Map[String, String]]()
  private val gzipCache = new java.util.concurrent.ConcurrentHashMap[String, (String, Array[Byte])]()
  // The keys of the English bundle in their original order (used for downloads).
  private lazy val uiKeyOrder: List[String] = builtInUiFile(DefaultLanguage).map(text => managers.translations.TranslationValidator.parseProperties(text).entries.map(_._1)).getOrElse(List.empty)

  // Make the English texts of messages available to code that has no access to this manager (e.g. exceptions).
  refreshSupportedLanguages()
  I18nMessage.renderer = (key, params) => text(DefaultLanguage, key, params)
  I18nMessage.defaultLanguageRenderer = (key, params) => text(defaultLanguage(), key, params)

  private def loadBundles(prefix: String): Map[String, Map[String, String]] = {
    BuiltInLanguages.flatMap { language =>
      loadBundle("i18n/%s_%s.properties".formatted(prefix, language)).map(language -> _)
    }.toMap
  }

  private def loadBundle(path: String): Option[Map[String, String]] = {
    val stream = Thread.currentThread().getContextClassLoader.getResourceAsStream(path)
    if (stream == null) {
      None
    } else {
      try {
        val reader = new InputStreamReader(stream, StandardCharsets.UTF_8)
        try {
          val properties = new Properties()
          properties.load(reader)
          Some(properties.asScala.toMap)
        } finally {
          reader.close()
        }
      } finally {
        stream.close()
      }
    }
  }

  private def normaliseLanguage(language: String): String = {
    Option(language).map(_.trim.toLowerCase).filter(_.nonEmpty).map(_.split("[-_]").head).getOrElse(DefaultLanguage)
  }

  /**
   * The language of the instance, used for texts that are not produced for a specific user (e.g. emails).
   */
  def defaultLanguage(): String = {
    Configurations.LANGUAGE_SETTINGS.defaultLanguage
  }

  /**
   * The language to present for a request (matching the Angular app's entry language): the one selected in this browser
   * (cookie), otherwise the default language.
   */
  def resolveLanguage(request: RequestHeader): String = {
    I18nManager.languageOfRequest(request)
  }

  /**
   * The language in which to present the options of a list (e.g. a filter) if the request asked for them to be translated
   * (the same language as `resolveLanguage`), otherwise none (the stored texts are presented).
   */
  def resolveLanguageIfRequested(request: RequestHeader, translate: Option[Boolean]): Option[String] = {
    if (translate.contains(true)) Some(resolveLanguage(request)) else None
  }

  /**
   * The language in which to produce a report: the requested one if it is available, otherwise the default language of
   * the instance.
   */
  def resolveReportLanguage(requested: Option[String]): String = {
    requested.map(normaliseLanguage).filter(availableLanguages().contains).getOrElse(defaultLanguage())
  }

  /**
   * The name of a language in the language itself (e.g. "français").
   */
  def languageName(language: String): String = {
    languageNameIn(language, language)
  }

  /**
   * The name of a language in another language (e.g. "French" in English). This is the text of the language name key in
   * the texts of the other language (which includes the names of the built-in languages and those set for languages
   * added by administrators), otherwise a name known to the JVM, otherwise the language code.
   */
  def languageNameIn(language: String, inLanguage: String): String = {
    ui(inLanguage).get(managers.translations.TranslationValidator.languageNameKey(language))
      // The names of languages added by administrators are only those they provided.
      .orElse(if (isBuiltInLanguage(language)) jvmLanguageName(language, inLanguage) else None)
      .getOrElse(language)
  }

  /**
   * The name of a language in the language itself as known to the JVM (if known).
   */
  def jvmLanguageName(language: String, inLanguage: String): Option[String] = {
    // For a language without locale data the JVM falls back to another language (e.g. English), which would not be the
    // name in the language requested.
    if (JvmLocaleLanguages.contains(inLanguage)) {
      val locale = Locale.forLanguageTag(inLanguage)
      Option(Locale.forLanguageTag(language).getDisplayLanguage(locale))
        .filter(name => name.nonEmpty && !name.equalsIgnoreCase(language))
        .map(name => name.substring(0, 1).toUpperCase(locale) + name.substring(1))
    } else {
      None
    }
  }

  /**
   * The name of every language for which texts exist in the language itself.
   */
  def languageEndonyms(): Map[String, String] = {
    availableUiLanguages().map(language => language -> languageName(language)).toMap
  }

  /**
   * A description of a language to identify it in texts that are not translated: the English name, the code and (if
   * different) the name in the language itself, e.g. "Bulgarian (bg) - Български".
   */
  def languageLabel(language: String): String = {
    val englishName = languageNameIn(language, DefaultLanguage)
    val ownName = languageName(language)
    if (englishName == language) {
      // The name in English is not known.
      if (ownName != language) "%s - %s".formatted(language, ownName) else language
    } else {
      "%s (%s)".formatted(englishName, language) + (if (ownName != englishName) " - " + ownName else "")
    }
  }

  /**
   * The languages that users can select.
   */
  def availableLanguages(): List[String] = {
    Configurations.LANGUAGE_SETTINGS.availableLanguages
  }

  /**
   * Read a built-in classpath text resource (e.g. a health check markdown file) in the given language. The resource of
   * a language has the language as suffix of its name (e.g. "health/email/ok_fr.md" for "health/email/ok.md"), with the
   * unsuffixed file (English) as the fallback.
   */
  def resource(language: String, path: String): String = {
    val lang = normaliseLanguage(language)
    val extensionIndex = path.lastIndexOf('.')
    val localisedPath = if (extensionIndex > 0) "%s_%s%s".formatted(path.substring(0, extensionIndex), lang, path.substring(extensionIndex)) else "%s_%s".formatted(path, lang)
    val stream = Option(Thread.currentThread().getContextClassLoader.getResourceAsStream(localisedPath))
      .orElse(Option(Thread.currentThread().getContextClassLoader.getResourceAsStream(path)))
      .getOrElse(throw new IllegalStateException("Resource not found: %s".formatted(path)))
    try {
      new String(stream.readAllBytes(), StandardCharsets.UTF_8)
    } finally {
      stream.close()
    }
  }

  /**
   * The languages for which UI texts exist: the built-in ones and those added through overrides.
   */
  def availableUiLanguages(): List[String] = {
    (uiBundles.keys ++ uiOverrides.keys).toList.distinct.sorted
  }

  /**
   * Whether a built-in UI bundle exists for the language.
   */
  def isBuiltInLanguage(language: String): Boolean = {
    uiBundles.contains(normaliseLanguage(language))
  }

  /**
   * The built-in UI texts of a language (empty if the language is not built in).
   */
  def builtInUi(language: String): Map[String, String] = {
    uiBundles.getOrElse(normaliseLanguage(language), Map.empty)
  }

  /**
   * The UI texts set by administrators for a language (empty if there are none).
   */
  def overrideUi(language: String): Map[String, String] = {
    uiOverrides.getOrElse(normaliseLanguage(language), Map.empty)
  }

  /**
   * The text of the built-in UI bundle file of a language, as packaged (including its comments).
   */
  def builtInUiFile(language: String): Option[String] = {
    val lang = normaliseLanguage(language)
    if (loadedUiBundles.contains(lang)) {
      Option(Thread.currentThread().getContextClassLoader.getResourceAsStream("i18n/ui_%s.properties".formatted(lang))).map { stream =>
        try {
          new String(stream.readAllBytes(), StandardCharsets.UTF_8)
        } finally {
          stream.close()
        }
      }
    } else {
      None
    }
  }

  /**
   * The keys of the UI texts in the order of the English bundle.
   */
  def uiKeys(): List[String] = uiKeyOrder

  /**
   * Replace the UI overrides (language to key/text). This makes the new texts effective and, as the languages for which
   * texts exist may have changed, refreshes the list of supported languages.
   */
  def setUiOverrides(overrides: Map[String, Map[String, String]]): Unit = {
    // A language that is not built in remains known even if none of its texts can be used (it then uses those of the default language).
    uiOverrides = overrides.map(entry => normaliseLanguage(entry._1) -> entry._2).filter(entry => entry._2.nonEmpty || !uiBundles.contains(entry._1))
    uiEffective.clear()
    gzipCache.clear()
    refreshSupportedLanguages()
  }

  /**
   * Replace the names of the languages added by administrators, provided as (language, language it is presented in,
   * name). They become part of the texts of the languages they are presented in.
   */
  def setLanguageNames(names: List[(String, String, String)]): Unit = {
    languageNames = names
      .groupBy(entry => normaliseLanguage(entry._2))
      .map(entry => entry._1 -> entry._2.map(name => managers.translations.TranslationValidator.languageNameKey(normaliseLanguage(name._1)) -> name._3).toMap)
    uiEffective.clear()
    gzipCache.clear()
    refreshSupportedLanguages()
  }

  private def refreshSupportedLanguages(): Unit = {
    Configurations.SUPPORTED_LANGUAGES = availableUiLanguages()
    Configurations.LANGUAGE_ENDONYMS = languageEndonyms()
  }

  private def baseUi(language: String): Map[String, String] = {
    uiBundles.getOrElse(language, Map.empty) ++ uiOverrides.getOrElse(language, Map.empty) ++ languageNames.getOrElse(language, Map.empty)
  }

  /**
   * The effective UI texts (key to unformatted text) to use for the given language, resolved in layers (later layers
   * win): the built-in English texts, the texts of the default language of the instance (built-in and override), and
   * the texts of the language itself (built-in and override). Keys missing from a language are therefore taken from
   * the default language and then from English.
   */
  def ui(language: String): Map[String, String] = {
    val default = defaultLanguage()
    // A language without texts (e.g. one that was removed) uses the texts of the default language.
    val lang = Some(normaliseLanguage(language)).filter(code => uiBundles.contains(code) || uiOverrides.contains(code)).getOrElse(default)
    uiEffective.computeIfAbsent((lang, default), _ => {
      val english = uiBundles.getOrElse(DefaultLanguage, Map.empty)
      if (lang == DefaultLanguage) {
        english ++ uiOverrides.getOrElse(DefaultLanguage, Map.empty) ++ languageNames.getOrElse(DefaultLanguage, Map.empty)
      } else if (lang == default) {
        english ++ baseUi(lang)
      } else {
        english ++ baseUi(default) ++ baseUi(lang)
      }
    })
  }

  /**
   * The effective UI texts of a language as gzip-compressed JSON (cached until the texts change).
   */
  def uiJsonGzipped(language: String): Array[Byte] = {
    val version = uiVersion(language)
    // The version identifies the texts, which are the same for all languages without texts of their own.
    val cached = gzipCache.get(version)
    if (cached != null && cached._1 == version) {
      cached._2
    } else {
      val output = new java.io.ByteArrayOutputStream()
      val gzip = new java.util.zip.GZIPOutputStream(output)
      try {
        gzip.write(play.api.libs.json.Json.toJson(ui(language)).toString().getBytes(StandardCharsets.UTF_8))
      } finally {
        gzip.close()
      }
      val bytes = output.toByteArray
      gzipCache.put(version, (version, bytes))
      bytes
    }
  }

  /**
   * A hash representing the effective UI texts of a language (usable as ETag or for cache busting).
   */
  def uiVersion(language: String): String = {
    val digest = MessageDigest.getInstance("SHA-256")
    ui(language).toSeq.sortBy(_._1).foreach { entry =>
      digest.update(entry._1.getBytes(StandardCharsets.UTF_8))
      digest.update(0.toByte)
      digest.update(entry._2.getBytes(StandardCharsets.UTF_8))
      digest.update(0.toByte)
    }
    digest.digest().take(12).map("%02x".format(_)).mkString
  }

  /**
   * Resolve a UI text for the given language with {name} placeholders replaced by the provided parameters.
   */
  def text(language: String, key: String, params: Map[String, Any] = Map.empty): String = {
    // UI texts follow the ICU conventions for apostrophes, in which two apostrophes stand for one (used to put quotes
    // around a placeholder, e.g. ID ''{id}'').
    format(ui(language), language, key, params).replace("''", "'")
  }

  /**
   * Resolve a built-in (non-overridable) text for the given language with {name} placeholders replaced by the
   * provided parameters.
   */
  def internal(language: String, key: String, params: Map[String, Any] = Map.empty): String = {
    val lang = normaliseLanguage(language)
    val bundle = internalBundles.getOrElse(DefaultLanguage, Map.empty) ++ internalBundles.getOrElse(lang, Map.empty)
    format(bundle, lang, key, params)
  }

  private def format(bundle: Map[String, String], language: String, key: String, params: Map[String, Any]): String = {
    bundle.get(key) match {
      case Some(template) => replacePlaceholders(template, params)
      case None =>
        logger.warn("Missing translation for key [{}] and language [{}]", key, language)
        "[%s]".formatted(key)
    }
  }

  private def replacePlaceholders(template: String, params: Map[String, Any]): String = {
    if (params.isEmpty) {
      template
    } else {
      PlaceholderPattern.replaceAllIn(template, m => {
        val value = params.get(m.group(1)).map(_.toString).getOrElse(m.matched)
        scala.util.matching.Regex.quoteReplacement(value)
      })
    }
  }

}
