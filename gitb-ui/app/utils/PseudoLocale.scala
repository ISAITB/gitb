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

package utils

import scala.collection.mutable

/**
 * Generates the pseudo-locale ("qps") from the English texts, for development use only. Texts are accented, lengthened
 * (by around 40%) and wrapped in brackets, which exposes truncated or overflowing layouts, text that was not externalised
 * (it appears as plain English) and concatenated text. Placeholders, ICU syntax, HTML tags and entities are preserved.
 */
object PseudoLocale {

  val Language = "qps"

  private val Accents = Map(
    'a' -> 'á', 'e' -> 'é', 'i' -> 'í', 'o' -> 'ó', 'u' -> 'ú', 'y' -> 'ý',
    'A' -> 'Å', 'E' -> 'É', 'I' -> 'Í', 'O' -> 'Ó', 'U' -> 'Ú', 'Y' -> 'Ý',
    'c' -> 'ç', 'n' -> 'ñ', 's' -> 'š', 'z' -> 'ž'
  )

  // Keys whose values are technical flags and not texts.
  private def isTechnical(key: String): Boolean = key.endsWith(".fixedCase")

  def convert(texts: Map[String, String]): Map[String, String] = {
    texts.map { case (key, value) =>
      key -> (if (isTechnical(key) || value.isEmpty) value else "⟦" + convertText(value) + "⟧")
    }
  }

  /**
   * Convert a message, leaving its syntax intact.
   */
  def convertText(text: String): String = {
    val out = new StringBuilder
    var i = 0
    while (i < text.length) {
      val c = text.charAt(i)
      if (c == '\'' && i + 1 < text.length && (text.charAt(i + 1) == '{' || text.charAt(i + 1) == '}')) {
        // Quoted (literal) brace: keep up to the closing quote.
        val end = text.indexOf('\'', i + 1)
        val stop = if (end < 0) text.length - 1 else end
        out.append(text, i, stop + 1)
        i = stop + 1
      } else if (c == '{') {
        val end = matchingBrace(text, i)
        out.append(convertArgument(text.substring(i, end + 1)))
        i = end + 1
      } else if (c == '<') {
        val end = text.indexOf('>', i)
        if (end < 0) { out.append(text.substring(i)); i = text.length } else { out.append(text, i, end + 1); i = end + 1 }
      } else if (c == '&') {
        val end = text.indexOf(';', i)
        if (end > 0 && end - i <= 8) { out.append(text, i, end + 1); i = end + 1 } else { out.append(c); i += 1 }
      } else if (c.isLetter) {
        var j = i
        while (j < text.length && text.charAt(j).isLetter) j += 1
        out.append(convertWord(text.substring(i, j)))
        i = j
      } else {
        out.append(c)
        i += 1
      }
    }
    out.toString()
  }

  private def convertWord(word: String): String = {
    val accented = word.map(ch => Accents.getOrElse(ch, ch))
    if (word.length >= 4) accented + "ï" * Math.max(1, Math.round(word.length * 0.4f)) else accented
  }

  private def matchingBrace(text: String, start: Int): Int = {
    var depth = 0
    var i = start
    while (i < text.length) {
      val c = text.charAt(i)
      if (c == '\'' && i + 1 < text.length && (text.charAt(i + 1) == '{' || text.charAt(i + 1) == '}')) {
        val end = text.indexOf('\'', i + 1)
        i = if (end < 0) text.length else end
      } else if (c == '{') {
        depth += 1
      } else if (c == '}') {
        depth -= 1
        if (depth == 0) return i
      }
      i += 1
    }
    text.length - 1
  }

  /**
   * An argument: "{name}" is kept as is. For a plural, the text of each clause is converted.
   */
  private def convertArgument(argument: String): String = {
    val inner = argument.substring(1, argument.length - 1)
    val pluralStart = "^(\\s*\\w+\\s*,\\s*plural\\s*,)".r.findFirstIn(inner)
    pluralStart match {
      case Some(prefix) =>
        val out = new mutable.StringBuilder("{").append(prefix)
        var i = prefix.length
        while (i < inner.length) {
          val c = inner.charAt(i)
          if (c == '{') {
            val end = matchingBrace(inner, i)
            out.append('{').append(convertText(inner.substring(i + 1, end))).append('}')
            i = end + 1
          } else {
            out.append(c)
            i += 1
          }
        }
        out.append('}').toString()
      case None => argument
    }
  }

}
