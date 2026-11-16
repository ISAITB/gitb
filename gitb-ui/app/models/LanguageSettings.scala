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

import org.apache.commons.lang3.StringUtils

object LanguageSettings {

  val BuiltInDefaultLanguage = "en"

  private val LanguagePattern = "^[a-z]{2,3}$".r

  /**
   * The settings resulting from the environment variables DEFAULT_LANGUAGE and AVAILABLE_LANGUAGES (a comma-separated
   * list). By default the Test Bed is monolingual (English).
   */
  def fromEnvironment(): LanguageSettings = {
    val defaultLanguage = sys.env.get("DEFAULT_LANGUAGE")
    val availableLanguages = sys.env.get("AVAILABLE_LANGUAGES").map(_.split(',').toList).getOrElse(List.empty)
    normalise(defaultLanguage.getOrElse(BuiltInDefaultLanguage), availableLanguages)
  }

  /**
   * Create valid settings: language codes are lower-case and well-formed, there is always a default language, and the
   * default language is always among the available ones (which are listed with the default language first).
   */
  def normalise(defaultLanguage: String, availableLanguages: Iterable[String], supportDataTranslations: Boolean = true, highlightMissingTranslations: Boolean = true): LanguageSettings = {
    def clean(language: String): Option[String] = {
      Option(language).map(x => StringUtils.trim(x).toLowerCase).filter(x => LanguagePattern.matches(x))
    }
    val defaultToUse = clean(defaultLanguage).getOrElse(BuiltInDefaultLanguage)
    val others = availableLanguages.flatMap(clean).filter(_ != defaultToUse).toList.distinct
    LanguageSettings(defaultToUse, defaultToUse :: others, supportDataTranslations, highlightMissingTranslations)
  }

}

/**
 * The instance-level language settings: the language used when a user has not selected one (and for texts that are not
 * produced for a specific user, such as emails), and the languages that users can select. Data entered by users can
 * optionally be translated to the available languages (if supported, and if so whether inputs for translatable data
 * highlight that translations are missing).
 */
case class LanguageSettings(defaultLanguage: String, availableLanguages: List[String], supportDataTranslations: Boolean = true, highlightMissingTranslations: Boolean = true)
