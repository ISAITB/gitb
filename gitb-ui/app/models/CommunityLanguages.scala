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
import org.apache.commons.lang3.StringUtils

/**
 * The languages enabled for a community. Only the additional (non-default) languages are recorded (as a comma-separated
 * list in `communities.languages`): the Test Bed default language always applies and always matches the current Test Bed
 * default. Whatever is read is filtered against the current language settings, so that languages removed from the Test Bed
 * (or becoming its default) are ignored even before they are cleaned up.
 */
object CommunityLanguages {

  private val Separator = ","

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

  /** Split a request value (comma-separated list) into codes. */
  def split(value: Option[String]): List[String] = {
    value.map(_.split(Separator).toList.map(_.trim).filter(StringUtils.isNotEmpty)).getOrElse(Nil)
  }

}
