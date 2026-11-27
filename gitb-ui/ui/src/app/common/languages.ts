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

import {currentLanguage, setTranslation, translationIfPresent} from '../services/i18n.service';
import {LanguageItem} from '../types/language-item';

let endonymProvider: (() => Record<string, string>)|undefined

/**
 * Register the provider of the names of the supported languages in the languages themselves (provided by the server,
 * as they include the languages added by administrators).
 */
export function registerEndonymProvider(provider: () => Record<string, string>) {
  endonymProvider = provider
}

/**
 * The official EU languages for which the Test Bed provides built-in translations (ISO 639-1 codes).
 */
export const BUILT_IN_LANGUAGES: string[] = [
  'bg', 'cs', 'da', 'de', 'el', 'en', 'es', 'et', 'fi', 'fr', 'ga', 'hr',
  'hu', 'it', 'lt', 'lv', 'mt', 'nl', 'pl', 'pt', 'ro', 'sk', 'sl', 'sv'
]

/**
 * The identifiers of the HugeRTE (rich text editor) language packs (src/hugerte-langs) of the application's languages.
 * Languages without a pack show the editor in English.
 */
export const HUGERTE_LANGUAGES: Record<string, string> = {
  bg: 'bg_BG', cs: 'cs', da: 'da', de: 'de', el: 'el', es: 'es', et: 'et', fi: 'fi', fr: 'fr_FR', ga: 'ga', hr: 'hr',
  hu: 'hu_HU', it: 'it', lt: 'lt', lv: 'lv', mt: 'mt', nl: 'nl', pl: 'pl', pt: 'pt_PT', ro: 'ro', sk: 'sk', sl: 'sl_SI', sv: 'sv_SE'
}

/**
 * A text in capital letters according to the rules of the language.
 */
export function upperCase(text: string, language: string): string {
  let result = text.toLocaleUpperCase(language)
  if (language == 'el') {
    result = result.normalize('NFD').replace(/[̀́͂΄]/g, '').normalize('NFC')
  }
  return result
}

/**
 * Make the name of a language added by an administrator in the language in use (from its names in the languages they
 * are provided in) part of the texts in use, so that changes are reflected without reloading.
 */
export function applyLanguageNames(code: string, names?: Record<string, string>) {
  setTranslation('language.name.' + code, names?.[currentLanguage()])
}

/**
 * The name of a language in the language itself (its endonym, e.g. "français"), starting with a capital letter.
 * Languages are always presented this way so that users can recognise their language regardless of the current one.
 */
export function languageName(code: string): string {
  return endonymProvider?.()[code] ?? displayName(code, code) ?? code
}

/**
 * The name of a language in another language (e.g. "French" in English), starting with a capital letter. If the name
 * is not known (e.g. for a language added by an administrator) this is undefined.
 */
export function languageNameInIfKnown(code: string, inLanguage: string): string|undefined {
  if (inLanguage == currentLanguage()) {
    // The names of languages are part of the texts in use (including those set for languages added by administrators).
    const known = translationIfPresent('language.name.' + code)
    if (known) {
      return known
    }
  }
  return displayName(code, inLanguage)
}

/**
 * The name of a language in another language (e.g. "French" in English), starting with a capital letter, or the code
 * if the name is not known.
 */
export function languageNameIn(code: string, inLanguage: string): string {
  return languageNameInIfKnown(code, inLanguage) ?? code
}

function displayName(code: string, inLanguage: string): string|undefined {
  if (!BUILT_IN_LANGUAGES.includes(code)) {
    // The names of languages added by administrators are only those they provided.
    return undefined
  }
  try {
    const name = new Intl.DisplayNames([inLanguage], {type: 'language', fallback: 'none'}).of(code)
    if (name) {
      return name.charAt(0).toLocaleUpperCase(inLanguage) + name.slice(1)
    }
  } catch (e) {
    // Unknown code.
  }
  return undefined
}

/**
 * A language code as displayed (in capitals). Only for display: codes are otherwise used as they are. Codes are plain
 * identifiers, not texts, so upperCase() is not needed.
 */
export function displayLanguageCode(code: string): string {
  return code.toUpperCase()
}

/**
 * The name of a language in another language, its code and (if different) its own name, e.g. "French (FR) - Français".
 * If the name in the other language is not known, this is the code and the language's own name, e.g. "XX - Xxish".
 */
export function languageLabel(code: string, inLanguage: string): string {
  const localName = languageNameInIfKnown(code, inLanguage)
  const ownName = languageName(code)
  const displayCode = displayLanguageCode(code)
  if (localName == undefined) {
    return ownName != code ? `${displayCode} - ${ownName}` : displayCode
  }
  return `${localName} (${displayCode})` + (ownName != localName ? ` - ${ownName}` : '')
}

/**
 * The text of an option for a language (matched when searching) and the hint to show next to it (its own name, if
 * different). The text is the code and the name in the other language, or the own name if the former is not known.
 */
export function languageOption(code: string, inLanguage: string): {text: string, hint: string} {
  const localName = languageNameInIfKnown(code, inLanguage)
  const ownName = languageName(code)
  const displayCode = displayLanguageCode(code)
  if (localName == undefined) {
    return {text: ownName != code ? `${displayCode} - ${ownName}` : displayCode, hint: ''}
  }
  return {text: `${displayCode} - ${localName}`, hint: ownName != localName ? ownName : ''}
}

/**
 * The items to select languages from in a control for users working in the given language (e.g. the language of a
 * report): the label is the code and the name in that language ("FR - French") and the own name (e.g. "Français") is
 * provided as a hint. The items are sorted by code, as names in different alphabets have no evident order.
 */
export function languageSelectItems(codes: string[], inLanguage: string): LanguageItem[] {
  return codes.map(code => {
    const option = languageOption(code, inLanguage)
    return { id: 0, code: code, label: option.text, ownName: option.hint }
  }).sort((a, b) => a.code.localeCompare(b.code)).map((item, index) => ({ ...item, id: index }))
}

/**
 * The languages with their names, sorted by name.
 */
export function languageOptions(codes: string[]): {code: string, name: string}[] {
  return codes.map(code => ({code: code, name: languageName(code)})).sort((a, b) => a.name.localeCompare(b.name))
}
