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

import managers.translations.TranslationValidationResult

import java.sql.Timestamp

/**
 * The UI texts set by administrators for a language.
 *
 * @param language  The language code.
 * @param content   The overriding texts as a .properties text (without entries identical to the built-in ones).
 * @param baseline  A JSON object with the built-in texts of the overridden keys at the time the override was saved.
 * @param updatedAt The time the override was saved.
 */
case class TranslationOverrides(language: String, content: String, baseline: String, updatedAt: Timestamp)

/**
 * The status of the translations of a language.
 *
 * @param language    The language code.
 * @param builtIn     Whether the language has built-in texts (otherwise it was added through an override).
 * @param hasOverride Whether the language has overriding texts.
 * @param updatedAt   The time the override was last saved.
 * @param overridden  The number of overridden texts.
 * @param changed     The number of overridden texts for which the built-in text changed since the override was saved.
 * @param orphans     The number of overridden texts for keys that no longer exist.
 * @param invalid     The number of overridden texts that are no longer valid (e.g. because of changed placeholders).
 * @param missing     The number of keys that have no text in the language (these use the default language).
 * @param names       The name of a language that is not built in, in each language it is provided in (language to name).
 */
case class TranslationLanguageOverview(language: String, builtIn: Boolean, hasOverride: Boolean, updatedAt: Option[Timestamp], overridden: Int, changed: Int, orphans: Int, invalid: Int, missing: Int, names: Map[String, String] = Map.empty)

/**
 * The outcome of saving the overriding texts of a language.
 *
 * @param validation The result of validating the saved texts.
 * @param overview   The resulting status of the language's translations (not set if the language no longer exists).
 */
case class TranslationSaveResult(validation: TranslationValidationResult, overview: Option[TranslationLanguageOverview])

/**
 * A row of the translation report of a language.
 *
 * @param key           The text key.
 * @param status        One of "builtIn", "overridden" or "missing".
 * @param builtInValue  The built-in text, if any.
 * @param overrideValue The overriding text, if any.
 * @param effectiveValue The text in use (which is the text of the default language or English if the language has none).
 * @param issues        The kinds of issues found for the key (see TranslationIssue).
 */
case class TranslationReportRow(key: String, status: String, builtInValue: Option[String], overrideValue: Option[String], effectiveValue: Option[String], issues: List[String])
