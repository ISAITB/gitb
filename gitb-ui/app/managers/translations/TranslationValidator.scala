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

package managers.translations

import scala.collection.mutable
import scala.collection.mutable.ListBuffer

/**
 * A problem found in a translation, either in the uploaded file as a whole (no key) or in a specific entry. The
 * description of a problem is not provided as text: it is determined by the kind, the (optional) code that refines it
 * and its parameters, so that it can be presented in the language of the user.
 *
 * @param kind     One of the TranslationIssue.* constants.
 * @param blocking True if the problem prevents the override from being saved.
 * @param code     A code that refines the kind (see the TranslationIssue.*Code constants).
 * @param params   Values to include in the description of the problem (e.g. the placeholders concerned).
 */
case class TranslationIssue(kind: String, blocking: Boolean, key: Option[String] = None, line: Option[Int] = None, code: Option[String] = None, params: Map[String, String] = Map.empty)

object TranslationIssue {
  // Blocking problems.
  val Parse = "parse"
  val Icu = "icu"
  val Select = "select"
  val UnknownPlaceholder = "unknownPlaceholder"
  val Markup = "markup"
  val Empty = "empty"
  // Non-blocking problems.
  val Orphan = "orphan"
  val MissingPlaceholder = "missingPlaceholder"
  val PluralCategories = "pluralCategories"
  val Changed = "changed"
  val Redundant = "redundant"
  // A key without a text, reported when a complete set of texts is expected (a new language).
  val Missing = "missing"

  // Codes refining the "parse" kind.
  val EmptyKey = "emptyKey"
  val DuplicateKey = "duplicateKey"
  val CannotParse = "cannotParse"
  val MalformedEscape = "malformedEscape"
  // Codes refining the "icu" kind.
  val UnmatchedBrace = "unmatchedBrace"
  val InvalidArgument = "invalidArgument"
  val UnsupportedArgumentType = "unsupportedArgumentType"
  val InvalidPlural = "invalidPlural"
  val InvalidPluralCategory = "invalidPluralCategory"
  val DuplicatePluralOption = "duplicatePluralOption"
  val MissingPluralOther = "missingPluralOther"
  // Codes refining the "markup" kind.
  val MalformedMarkup = "malformedMarkup"
  val TagNotAllowed = "tagNotAllowed"
  val AttributesNotAllowed = "attributesNotAllowed"
}

/**
 * The result of validating an override.
 *
 * @param accepted  The entries to keep (in the order of the file), i.e. without the redundant ones.
 * @param redundant The keys of entries that are identical to the built-in text and are therefore dropped.
 * @param issues    All problems found.
 */
case class TranslationValidationResult(accepted: List[(String, String)], redundant: List[String], issues: List[TranslationIssue]) {
  def hasBlockingIssues: Boolean = issues.exists(_.blocking)
}

/** The outcome of reading a .properties text (with the line on which each key is defined). */
case class ParsedProperties(entries: List[(String, String)], issues: List[TranslationIssue], lines: Map[String, Int] = Map.empty)

/** A syntax error of an ICU message (a TranslationIssue code with its parameters). */
case class IcuError(code: String, params: Map[String, String] = Map.empty)

/** The outcome of analysing an ICU message. */
case class IcuAnalysis(arguments: Set[String], pluralSelectors: List[List[String]], error: Option[IcuError], usesSelect: Boolean)

/** A problem with the markup of a text (a TranslationIssue code with its parameters). */
case class MarkupProblem(code: String, params: Map[String, String] = Map.empty)

/**
 * Validation of translation bundles (.properties files with ICU MessageFormat texts) uploaded by administrators. This
 * follows the rules of the Angular checker (scripts/i18n-check.mjs): same placeholders as English, valid ICU syntax, no
 * select, and the plural categories of the language. In addition, markup is restricted as the texts may be rendered as HTML.
 *
 * Only the subset of ICU used by the Test Bed is supported (arguments, number/date/time arguments and plural), which
 * avoids a dependency on a full ICU library.
 */
object TranslationValidator {

  private val LabelTypes = List("domain", "specification", "specificationGroup", "specificationInGroup", "actor", "endpoint", "organisation", "system")
  /** The community label placeholders that are available in every message. */
  val LabelParams: Set[String] = LabelTypes.flatMap(t => List(t, t + "Lower", t + "s", t + "sLower")).toSet

  private val LanguagePattern = "^[a-z]{2,3}$".r
  private val PseudoLanguage = "qps"

  /** The key prefix of the texts with the name of a language (followed by the language code). */
  val LanguageNameKeyPrefix = "language.name."
  private val LanguageNameKey = "^language\\.name\\.[a-z]{2,3}$".r

  /** The key of the text holding the name of a language. */
  def languageNameKey(language: String): String = LanguageNameKeyPrefix + language

  /** The plural categories of the built-in languages (as defined by the CLDR and reported by Intl.PluralRules). */
  private val PluralCategoriesByLanguage: Map[String, Set[String]] = Map(
    "bg" -> Set("one", "other"),
    "cs" -> Set("one", "few", "many", "other"),
    "da" -> Set("one", "other"),
    "de" -> Set("one", "other"),
    "el" -> Set("one", "other"),
    "en" -> Set("one", "other"),
    "es" -> Set("one", "many", "other"),
    "et" -> Set("one", "other"),
    "fi" -> Set("one", "other"),
    "fr" -> Set("one", "many", "other"),
    "ga" -> Set("one", "two", "few", "many", "other"),
    "hr" -> Set("one", "few", "other"),
    "hu" -> Set("one", "other"),
    "it" -> Set("one", "many", "other"),
    "lt" -> Set("one", "few", "many", "other"),
    "lv" -> Set("zero", "one", "other"),
    "mt" -> Set("one", "two", "few", "many", "other"),
    "nl" -> Set("one", "other"),
    "pl" -> Set("one", "few", "many", "other"),
    "pt" -> Set("one", "many", "other"),
    "ro" -> Set("one", "few", "other"),
    "sk" -> Set("one", "few", "many", "other"),
    "sl" -> Set("one", "two", "few", "other"),
    "sv" -> Set("one", "other")
  )
  private val AllPluralKeywords = Set("zero", "one", "two", "few", "many", "other")

  /** Tags that may be used in the texts of keys that hold HTML (ending in ".html"). */
  private val AllowedHtmlTags = Set("b", "strong", "i", "em", "u", "br", "p", "ul", "ol", "li", "code", "span", "a")
  private val AllowedLinkAttributes = Set("href", "target", "rel")
  private val AllowedLinkTargets = Set("_blank", "_self")
  private val SafeLinkPattern = "(?i)^(https?://|mailto:|/|#)[^\\s\"'<>]*$".r

  private val TagPattern = "<(/?)([A-Za-z][A-Za-z0-9-]*)((?:\\s[^<>]*?)?)\\s*(/?)>".r
  private val AttributePattern = "\\s*([A-Za-z][A-Za-z0-9-]*)\\s*=\\s*\"([^\"<>]*)\"\\s*".r

  /** Whether the code can be used for a language (a pseudo-locale is never allowed). */
  def isValidLanguage(language: String): Boolean = {
    language != null && language != PseudoLanguage && LanguagePattern.matches(language)
  }

  // ---------------------------------------------------------------------------------------------------------------
  // .properties files
  // ---------------------------------------------------------------------------------------------------------------

  /**
   * Read a .properties text (UTF-8 text already decoded), keeping the order of the entries. Like java.util.Properties,
   * this supports comments, continuation lines and the escapes \t \n \r \f \\ and \\uXXXX.
   */
  def parseProperties(text: String): ParsedProperties = {
    val entries = ListBuffer[(String, String)]()
    val issues = ListBuffer[TranslationIssue]()
    val seen = mutable.HashSet[String]()
    val lineOfKey = mutable.HashMap[String, Int]()
    val lines = text.stripPrefix("\uFEFF").split("\r\n|\n|\r", -1)
    var i = 0
    while (i < lines.length) {
      val startLine = i + 1
      var line = lines(i).dropWhile(c => c == ' ' || c == '\t' || c == '\f')
      i += 1
      if (line.nonEmpty && line.head != '#' && line.head != '!') {
        while (endsWithContinuation(line) && i < lines.length) {
          line = line.dropRight(1) + lines(i).dropWhile(c => c == ' ' || c == '\t' || c == '\f')
          i += 1
        }
        if (endsWithContinuation(line)) {
          line = line.dropRight(1)
        }
        splitEntry(line) match {
          case Some((rawKey, rawValue)) =>
            try {
              val key = unescape(rawKey)
              val value = unescape(rawValue)
              if (key.isEmpty) {
                issues += TranslationIssue(TranslationIssue.Parse, blocking = true, line = Some(startLine), code = Some(TranslationIssue.EmptyKey))
              } else if (!seen.add(key)) {
                issues += TranslationIssue(TranslationIssue.Parse, blocking = true, key = Some(key), line = Some(startLine), code = Some(TranslationIssue.DuplicateKey))
              } else {
                entries += (key -> value)
                lineOfKey += (key -> startLine)
              }
            } catch {
              case _: IllegalArgumentException =>
                issues += TranslationIssue(TranslationIssue.Parse, blocking = true, line = Some(startLine), code = Some(TranslationIssue.MalformedEscape))
            }
          case None =>
            issues += TranslationIssue(TranslationIssue.Parse, blocking = true, line = Some(startLine), code = Some(TranslationIssue.CannotParse))
        }
      }
    }
    ParsedProperties(entries.toList, issues.toList, lineOfKey.toMap)
  }

  private def endsWithContinuation(line: String): Boolean = {
    var count = 0
    var index = line.length - 1
    while (index >= 0 && line.charAt(index) == '\\') {
      count += 1
      index -= 1
    }
    count % 2 == 1
  }

  /** Split a logical line into its (still escaped) key and value. */
  private def splitEntry(line: String): Option[(String, String)] = {
    var index = 0
    val keyEnd = {
      var end = -1
      while (end < 0 && index < line.length) {
        val c = line.charAt(index)
        if (c == '\\') {
          index += 2
        } else if (c == '=' || c == ':' || c == ' ' || c == '\t' || c == '\f') {
          end = index
        } else {
          index += 1
        }
      }
      if (end < 0) line.length else end
    }
    if (keyEnd == 0) {
      None
    } else {
      var valueStart = keyEnd
      while (valueStart < line.length && (line.charAt(valueStart) == ' ' || line.charAt(valueStart) == '\t' || line.charAt(valueStart) == '\f')) valueStart += 1
      if (valueStart < line.length && (line.charAt(valueStart) == '=' || line.charAt(valueStart) == ':')) valueStart += 1
      while (valueStart < line.length && (line.charAt(valueStart) == ' ' || line.charAt(valueStart) == '\t' || line.charAt(valueStart) == '\f')) valueStart += 1
      Some((line.substring(0, Math.min(keyEnd, line.length)), line.substring(Math.min(valueStart, line.length))))
    }
  }

  private def unescape(text: String): String = {
    if (text.indexOf('\\') < 0) {
      text
    } else {
      val out = new StringBuilder
      var i = 0
      while (i < text.length) {
        val c = text.charAt(i)
        if (c == '\\' && i + 1 < text.length) {
          text.charAt(i + 1) match {
            case 't' => out.append('\t'); i += 2
            case 'n' => out.append('\n'); i += 2
            case 'r' => out.append('\r'); i += 2
            case 'f' => out.append('\f'); i += 2
            case 'u' =>
              if (i + 6 > text.length || !text.substring(i + 2, i + 6).matches("[0-9a-fA-F]{4}")) {
                throw new IllegalArgumentException("malformed \\u escape")
              }
              out.append(Integer.parseInt(text.substring(i + 2, i + 6), 16).toChar)
              i += 6
            case other => out.append(other); i += 2
          }
        } else {
          out.append(c)
          i += 1
        }
      }
      out.toString()
    }
  }

  /** Write entries as a .properties text (UTF-8, one entry per line, no timestamp). */
  def writeProperties(entries: Iterable[(String, String)]): String = {
    val out = new StringBuilder
    entries.foreach { entry =>
      out.append(escape(entry._1, key = true)).append('=').append(escape(entry._2, key = false)).append('\n')
    }
    out.toString()
  }

  private def escape(text: String, key: Boolean): String = {
    val out = new StringBuilder
    text.zipWithIndex.foreach { case (c, index) =>
      c match {
        case '\\' => out.append("\\\\")
        case '\n' => out.append("\\n")
        case '\r' => out.append("\\r")
        case '\t' => out.append("\\t")
        case '\f' => out.append("\\f")
        case ' ' if key || index == 0 => out.append("\\ ")
        case '=' | ':' if key => out.append('\\').append(c)
        case '#' | '!' if key && index == 0 => out.append('\\').append(c)
        case _ if c < 0x20 => out.append("\\u%04x".formatted(c.toInt))
        case _ => out.append(c)
      }
    }
    out.toString()
  }

  // ---------------------------------------------------------------------------------------------------------------
  // ICU messages
  // ---------------------------------------------------------------------------------------------------------------

  private class IcuSyntaxError(val error: IcuError) extends Exception(error.code)

  /**
   * Analyse an ICU message: the names of its arguments and the selectors of each plural, or the first syntax error.
   * Apostrophes follow the "double optional" convention (as in formatjs): '' is an apostrophe, and a single apostrophe
   * quotes text only when followed by a brace (or # within a plural). Tags are not special.
   */
  def analyseIcu(message: String): IcuAnalysis = {
    val arguments = mutable.LinkedHashSet[String]()
    val plurals = ListBuffer[List[String]]()
    val length = message.length
    var position = 0

    def fail(code: String, params: Map[String, String] = Map.empty): Nothing = throw new IcuSyntaxError(IcuError(code, params))
    def skipSpaces(): Unit = while (position < length && message.charAt(position).isWhitespace) position += 1
    def readWord(): String = {
      val start = position
      while (position < length && (message.charAt(position).isLetterOrDigit || message.charAt(position) == '_')) position += 1
      message.substring(start, position)
    }

    def parseMessage(nested: Boolean, inPlural: Boolean): Unit = {
      var closed = false
      while (!closed && position < length) {
        message.charAt(position) match {
          case '\'' =>
            if (position + 1 < length && message.charAt(position + 1) == '\'') {
              position += 2
            } else if (position + 1 < length && (message.charAt(position + 1) == '{' || message.charAt(position + 1) == '}' || (inPlural && message.charAt(position + 1) == '#'))) {
              position += 1
              var quoteClosed = false
              while (!quoteClosed && position < length) {
                if (message.charAt(position) == '\'') {
                  if (position + 1 < length && message.charAt(position + 1) == '\'') position += 2 else { position += 1; quoteClosed = true }
                } else {
                  position += 1
                }
              }
            } else {
              position += 1
            }
          case '{' => parseArgument()
          case '}' => if (nested) closed = true else fail(TranslationIssue.UnmatchedBrace)
          case _ => position += 1
        }
      }
      if (nested && !closed) fail(TranslationIssue.UnmatchedBrace)
    }

    def parseArgument(): Unit = {
      position += 1 // Skip '{'.
      skipSpaces()
      val name = readWord()
      if (name.isEmpty) fail(TranslationIssue.InvalidArgument)
      skipSpaces()
      if (position >= length) fail(TranslationIssue.UnmatchedBrace)
      message.charAt(position) match {
        case '}' =>
          position += 1
        case ',' =>
          position += 1
          skipSpaces()
          val argumentType = readWord()
          skipSpaces()
          argumentType match {
            case "plural" =>
              if (position >= length || message.charAt(position) != ',') fail(TranslationIssue.InvalidPlural)
              position += 1
              parsePlural()
            case "select" | "selectordinal" =>
              throw new SelectUsed
            case "number" | "date" | "time" =>
              // Optional style (which is not examined).
              while (position < length && message.charAt(position) != '}') {
                if (message.charAt(position) == '{') fail(TranslationIssue.InvalidArgument)
                position += 1
              }
              if (position >= length) fail(TranslationIssue.UnmatchedBrace)
              position += 1
            case other =>
              fail(TranslationIssue.UnsupportedArgumentType, Map("type" -> other))
          }
        case _ =>
          fail(TranslationIssue.InvalidArgument)
      }
      arguments += name
    }

    def parsePlural(): Unit = {
      skipSpaces()
      if (message.startsWith("offset:", position)) {
        position += "offset:".length
        skipSpaces()
        if (readWord().isEmpty) fail(TranslationIssue.InvalidPlural)
        skipSpaces()
      }
      val selectors = ListBuffer[String]()
      while (position < length && message.charAt(position) != '}') {
        val selectorStart = position
        if (message.charAt(position) == '=') {
          position += 1
          if (readWord().isEmpty) fail(TranslationIssue.InvalidPlural)
        } else {
          val keyword = readWord()
          if (!AllPluralKeywords.contains(keyword)) fail(TranslationIssue.InvalidPluralCategory, Map("category" -> keyword))
        }
        val selector = message.substring(selectorStart, position)
        if (selectors.contains(selector)) fail(TranslationIssue.DuplicatePluralOption, Map("option" -> selector))
        selectors += selector
        skipSpaces()
        if (position >= length || message.charAt(position) != '{') fail(TranslationIssue.InvalidPlural)
        position += 1
        parseMessage(nested = true, inPlural = true)
        position += 1 // Skip '}'.
        skipSpaces()
      }
      if (position >= length) fail(TranslationIssue.UnmatchedBrace)
      if (!selectors.contains("other")) fail(TranslationIssue.MissingPluralOther)
      position += 1 // Skip the '}' closing the argument.
      plurals += selectors.toList
    }

    try {
      parseMessage(nested = false, inPlural = false)
      IcuAnalysis(arguments.toSet, plurals.toList, None, usesSelect = false)
    } catch {
      case _: SelectUsed => IcuAnalysis(arguments.toSet, plurals.toList, None, usesSelect = true)
      case e: IcuSyntaxError => IcuAnalysis(arguments.toSet, plurals.toList, Some(e.error), usesSelect = false)
    }
  }

  private class SelectUsed extends Exception

  /** The plural categories required for a language, if known (they are only known for the built-in languages). */
  def pluralCategories(language: String): Option[Set[String]] = PluralCategoriesByLanguage.get(language)

  // ---------------------------------------------------------------------------------------------------------------
  // Markup
  // ---------------------------------------------------------------------------------------------------------------

  private def tagsOf(text: String): List[(String, String)] = {
    TagPattern.findAllMatchIn(text).map(m => (m.group(2).toLowerCase, m.group(3).trim)).toList
  }

  /**
   * The problems with the markup of a text. Texts may be rendered as HTML (texts of keys ending in ".html" and
   * server-rendered pages), so only tags that are in the English text may be used, with the attributes they have there.
   * Keys that hold HTML may also use basic formatting tags and links to http(s), mailto, relative or anchor targets.
   */
  def markupIssues(key: String, english: Option[String], value: String): List[MarkupProblem] = {
    val warnings = ListBuffer[MarkupProblem]()
    val englishTags = english.map(tagsOf).getOrElse(List.empty)
    val englishAttributes = englishTags.groupMap(_._1)(_._2)
    val isHtmlKey = key.endsWith(".html")
    val remainder = TagPattern.replaceAllIn(value, "")
    if (remainder.matches("(?s).*<[A-Za-z/!?].*")) {
      warnings += MarkupProblem(TranslationIssue.MalformedMarkup)
    }
    tagsOf(value).foreach { case (tag, attributes) =>
      val inEnglish = englishAttributes.contains(tag)
      if (!inEnglish && !(isHtmlKey && AllowedHtmlTags.contains(tag))) {
        warnings += MarkupProblem(TranslationIssue.TagNotAllowed, Map("tag" -> tag))
      } else if (attributes.nonEmpty && !englishAttributes.getOrElse(tag, List.empty).contains(attributes)) {
        if (!(isHtmlKey && tag == "a" && linkAttributesAreSafe(attributes))) {
          warnings += MarkupProblem(TranslationIssue.AttributesNotAllowed, Map("tag" -> tag))
        }
      }
    }
    warnings.toList.distinct
  }

  private def linkAttributesAreSafe(attributes: String): Boolean = {
    val matches = AttributePattern.findAllMatchIn(attributes).toList
    matches.map(_.matched).mkString.length == attributes.length && matches.forall { m =>
      val name = m.group(1).toLowerCase
      val value = m.group(2)
      AllowedLinkAttributes.contains(name) && (name match {
        case "href" => SafeLinkPattern.matches(value)
        case "target" => AllowedLinkTargets.contains(value)
        case _ => value.matches("[A-Za-z ]*")
      })
    }
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Overrides
  // ---------------------------------------------------------------------------------------------------------------

  /**
   * Check the entries of an override for a language.
   *
   * @param language The language of the override.
   * @param entries  The (key, text) entries to check, in file order.
   * @param english  The built-in English texts (the reference for keys and placeholders).
   * @param builtIn  The built-in texts of the language (empty for a language that is not built in).
   * @param baseline The built-in texts of the language at the time the override was saved (empty when uploading).
   * @param lines    The line on which each key is defined in the checked text (if known).
   */
  def validate(language: String, entries: List[(String, String)], english: Map[String, String], builtIn: Map[String, String], baseline: Map[String, String], lines: Map[String, Int] = Map.empty, requireAll: Boolean = false): TranslationValidationResult = {
    val issues = ListBuffer[TranslationIssue]()
    val accepted = ListBuffer[(String, String)]()
    val redundant = ListBuffer[String]()
    val requiredCategories = pluralCategories(language)
    entries.foreach { case (key, value) =>
      val englishText = english.get(key)
      def issue(kind: String, blocking: Boolean, code: Option[String] = None, params: Map[String, String] = Map.empty): Unit = {
        issues += TranslationIssue(kind, blocking, key = Some(key), line = lines.get(key), code = code, params = params)
      }
      // The names of languages are not part of the English texts (a language can be added by an administrator).
      if (englishText.isEmpty && !LanguageNameKey.matches(key)) {
        issue(TranslationIssue.Orphan, blocking = false)
      }
      if (value.trim.isEmpty) {
        issue(TranslationIssue.Empty, blocking = true)
      } else {
        val analysis = analyseIcu(value)
        if (analysis.usesSelect) {
          issue(TranslationIssue.Select, blocking = true)
        } else if (analysis.error.isDefined) {
          issue(TranslationIssue.Icu, blocking = true, Some(analysis.error.get.code), analysis.error.get.params)
        } else {
          englishText.foreach { text =>
            val englishArguments = analyseIcu(text).arguments
            val unknown = analysis.arguments.diff(englishArguments).diff(LabelParams)
            if (unknown.nonEmpty) {
              issue(TranslationIssue.UnknownPlaceholder, blocking = true, params = Map("placeholders" -> unknown.toList.sorted.mkString(", ")))
            }
            val missing = englishArguments.diff(analysis.arguments).diff(LabelParams)
            if (missing.nonEmpty) {
              issue(TranslationIssue.MissingPlaceholder, blocking = false, params = Map("placeholders" -> missing.toList.sorted.mkString(", ")))
            }
          }
          requiredCategories.foreach { required =>
            val missing = analysis.pluralSelectors.flatMap(selectors => required.diff(selectors.toSet))
            if (missing.nonEmpty) {
              issue(TranslationIssue.PluralCategories, blocking = false, params = Map("categories" -> missing.distinct.sorted.mkString(", ")))
            }
          }
        }
        markupIssues(key, englishText, value).foreach { problem =>
          issue(TranslationIssue.Markup, blocking = true, Some(problem.code), problem.params)
        }
      }
      if (builtIn.get(key).contains(value)) {
        redundant += key
        issue(TranslationIssue.Redundant, blocking = false)
      } else {
        accepted += (key -> value)
        if (baseline.contains(key) && builtIn.get(key).exists(_ != baseline(key))) {
          issue(TranslationIssue.Changed, blocking = false)
        }
      }
    }
    if (requireAll) {
      // A complete set of texts is expected: report the texts that were not provided.
      val provided = entries.map(_._1).toSet
      english.keys.filterNot(provided.contains).toList.sorted.foreach { key =>
        issues += TranslationIssue(TranslationIssue.Missing, blocking = false, key = Some(key))
      }
    }
    TranslationValidationResult(accepted.toList, redundant.toList, issues.toList)
  }

}
