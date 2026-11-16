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

/**
 * The instance-level language settings: the language used when users have not selected one, and the languages that
 * users can select (always including the default).
 */
export interface LanguageSettings {
  defaultLanguage: string
  availableLanguages: string[]
  /** Whether data entered by users can optionally be translated to the available languages. */
  supportDataTranslations: boolean
  /** Whether inputs for translatable data show a badge if translations are missing. */
  highlightMissingTranslations: boolean
}
