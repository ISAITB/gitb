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

package models

import config.Configurations
import managers.translations.TranslationValidator
import org.apache.commons.lang3.StringUtils

/**
 * The languages enabled for a community. Only the additional (non-default) languages are meaningful (recorded as a
 * comma-separated list in `communities.languages`): the Test Bed default language always applies and always matches the
 * current Test Bed default. Whatever is read to be used is filtered against the current language settings, so that
 * languages not (or no longer) available, or being the default, are ignored. Values set by users are filtered before
 * being recorded, but those of imported data are all recorded, so that they apply if such a language becomes available.
 */
object CommunityLanguages {

  private val Separator = ","
  private val MaximumLength = 255

  /** The codes (lower-cased, distinct) from the given values that are available at Test Bed level and are not its default. */
  def normalise(codes: Iterable[String]): List[String] = {
    val settings = Configurations.LANGUAGE_SETTINGS
    codes.iterator
      .map(_.trim.toLowerCase)
      .filter(code => StringUtils.isNotEmpty(code) && code != settings.defaultLanguage && settings.availableLanguages.contains(code))
      .toList
      .distinct
  }

  /** The codes in the given values that are not available at Test Bed level (the default is always accepted). */
  def unsupported(codes: Iterable[String]): List[String] = {
    val settings = Configurations.LANGUAGE_SETTINGS
    codes.iterator
      .map(_.trim.toLowerCase)
      .filter(code => StringUtils.isNotEmpty(code) && code != settings.defaultLanguage && !settings.availableLanguages.contains(code))
      .toList
      .distinct
  }

  /** The effective additional languages of a community from its stored value. */
  def parse(stored: Option[String]): List[String] = {
    normalise(stored.map(_.split(Separator).toList).getOrElse(Nil))
  }

  /** The value to store for the given additional languages (None if there are none). */
  def serialise(codes: Iterable[String]): Option[String] = {
    val normalised = normalise(codes)
    if (normalised.isEmpty) None else Some(normalised.mkString(Separator))
  }

  /** The value to store for imported languages: all well-formed codes, whether or not they are currently available. */
  def serialiseAll(codes: Iterable[String]): Option[String] = {
    val valid = codes.iterator
      .map(_.trim.toLowerCase)
      .filter(TranslationValidator.isValidLanguage)
      .toList
      .distinct
    val value = valid.foldLeft("") { (result, code) =>
      val next = if (result.isEmpty) code else result + Separator + code
      if (next.length > MaximumLength) result else next
    }
    Option(value).filter(_.nonEmpty)
  }

  /** All recorded additional languages (also those currently not available), without the default language. */
  def recorded(stored: Option[String]): List[String] = {
    split(stored).filter(_ != Configurations.LANGUAGE_SETTINGS.defaultLanguage)
  }

  /** Split a request value (comma-separated list) into codes. */
  def split(value: Option[String]): List[String] = {
    value.map(_.split(Separator).toList.map(_.trim).filter(StringUtils.isNotEmpty)).getOrElse(Nil)
  }

}
