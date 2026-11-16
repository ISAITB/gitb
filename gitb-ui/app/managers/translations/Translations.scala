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

/**
 * The vocabulary for the translations of texts entered by users (see DataTranslationManager). The texts of an entity are
 * stored with it in the default language, whereas its translations to other languages are recorded as a map per field:
 *
 * {{{
 *   FieldTranslations   = Map(field -> LanguageTexts)
 *   LanguageTexts       = Map(language code -> text)
 *   EntityTranslations  = Map(entity identifier -> FieldTranslations)
 *   EntityFieldTexts    = Map((entity identifier, field) -> text), for a single language
 * }}}
 *
 * For example the French and Greek names of a test flag are `Map("name" -> Map("fr" -> "Drapeau", "el" -> "Σημαία"))`.
 * These are plain aliases (the JSON structure sent to and from the browser is the same, see DataTranslations on the
 * Angular side) and exist to make clear what each key and value is.
 */
object Translations {

  /** The text of a field in each language: language code to text. */
  type LanguageTexts = Map[String, String]

  /** The translations of the fields of one entity: field name to the text in each language. */
  type FieldTranslations = Map[String, LanguageTexts]

  /** The translations of several entities of a type: entity identifier to the translations of its fields. */
  type EntityTranslations[Id] = Map[Id, FieldTranslations]

  /**
   * The translations in one language (the language that was looked up) of the fields of several entities of a type: a map
   * from the entity identifier and the field name to the text. Fields without a translation are absent.
   */
  type EntityFieldTexts = Map[(String, String), String]

}
