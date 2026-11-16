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

/** The status of the translations of a language. */
export interface TranslationLanguageOverview {
  language: string
  /** Whether the language has built-in texts (otherwise it was added through an override). */
  builtIn: boolean
  hasOverride: boolean
  updatedAt?: number
  overridden: number
  /** Overridden texts for which the built-in text changed since the override was saved. */
  changed: number
  /** Overridden texts for keys that no longer exist. */
  orphans: number
  /** Overridden texts that are no longer valid. */
  invalid: number
  /** Keys without a text in the language (the default language is used). */
  missing: number
  /** The name of a language that is not built in, in each language it is provided in (language to name). */
  names: Record<string, string>
}

export type TranslationReportStatus = 'builtIn'|'overridden'|'missing'

/** A row of the translation report of a language. */
export interface TranslationReportRow {
  key: string
  status: TranslationReportStatus
  builtInValue?: string
  overrideValue?: string
  /** The text in use. */
  effectiveValue?: string
  /** The kinds of issues found for the key. */
  issues: string[]
}

/**
 * A problem found in a translations file. Its description is determined by the kind, the code that refines it (if any)
 * and the parameters.
 */
export interface TranslationIssue {
  kind: string
  blocking: boolean
  key?: string
  line?: number
  code?: string
  params?: Record<string, string>
}

/** The outcome of checking or saving an uploaded translations file. */
export interface TranslationValidationResult {
  applied: boolean
  /** The resulting status of the language (set when the file was applied). */
  overview?: TranslationLanguageOverview
  accepted: number
  blocking: boolean
  issues: TranslationIssue[]
}

export type TranslationFileType = 'builtin'|'override'|'effective'

/** A change made to the translations of a language, as reported by the modal that made it. */
export interface TranslationChange {
  language: string
  /** The resulting status of the language (not set if the language no longer exists). */
  overview?: TranslationLanguageOverview
}
