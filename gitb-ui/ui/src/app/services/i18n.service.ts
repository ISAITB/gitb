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

import {Injectable} from '@angular/core';
import {IntlMessageFormat} from 'intl-messageformat';

export type I18nParams = Record<string, string|number|boolean|Date|null|undefined>

/** A part of a translated message with rich text tags (see I18nService.tRich). */
export interface RichPart {
  text: string
  tag?: string
}

let instance: I18nService|undefined

/**
 * Translate a key from code that cannot inject the I18nService, i.e. static metadata (tables of labels) that is
 * defined at module level. Use it only lazily (e.g. in a getter), never when the module is evaluated, as the
 * translations are loaded afterwards.
 */
export function translate(key: string, params?: I18nParams): string {
  return instance ? instance.t(key, params) : `[${key}]`
}

/**
 * The current language, for code that cannot inject the I18nService (e.g. when sorting or formatting).
 */
export function currentLanguage(): string {
  return instance ? instance.language : 'en'
}

/**
 * Set (or remove) a text of the language in use, for code that cannot inject the I18nService.
 */
export function setTranslation(key: string, value?: string) {
  instance?.setText(key, value)
}

/**
 * The raw text of a key if it exists in the texts in use (without any formatting), otherwise undefined.
 */
export function translationIfPresent(key: string): string|undefined {
  return instance?.raw(key)
}

/**
 * Compare two texts according to the rules of the current language (e.g. for sorting names).
 */
export function compareText(a: string, b: string): number {
  return a.localeCompare(b, currentLanguage())
}

/**
 * The text of an error reported by the backend: its message translated if a key was provided (and is known), otherwise
 * the (English) description. For code that cannot inject the I18nService.
 */
export function errorText(error?: ErrorMessage): string|undefined {
  return instance ? instance.errorText(error) : error?.error_description
}

/** The parts of an error reported by the backend that determine its text (see ErrorDescription). */
export interface ErrorMessage {
  error_description?: string
  error_key?: string
  error_params?: Record<string, string>
}

/**
 * Provides the translations of the UI texts.
 *
 * The texts (key to ICU message) are loaded once from the server before the application is presented, in the
 * language of the user. Changing the language reloads the application, which is why a single language is held.
 *
 * This service deliberately has no dependencies, as it is used by services that are themselves used for loading
 * data (e.g. ErrorService). Community labels are made available to all messages as automatic parameters (e.g.
 * {organisation}, {organisationLower}, {organisations}, {organisationsLower}) through a provider registered by the
 * DataService.
 */
@Injectable({
  providedIn: 'root'
})
export class I18nService {

  private static readonly DEFAULT_LANGUAGE = 'en'

  private texts: Record<string, string> = {}
  private compiled = new Map<string, IntlMessageFormat>()
  private reportedMissing = new Set<string>()
  private reportedFailures = new Set<string>()
  private currentLanguage = I18nService.DEFAULT_LANGUAGE
  private labelParamsProvider?: () => I18nParams
  private labelParams?: I18nParams
  private labelParamsVersion = 0
  private loaded = false

  constructor() {
    instance = this
  }

  get language(): string {
    return this.currentLanguage
  }

  /**
   * The unformatted text of a key, if there is one.
   */
  raw(key: string): string|undefined {
    return this.texts[key]
  }

  get isLoaded(): boolean {
    return this.loaded
  }

  /**
   * A value that changes whenever the automatic (label) parameters change.
   */
  get version(): number {
    return this.labelParamsVersion
  }

  /**
   * Set (or remove, if no value is provided) a text of the language in use, e.g. because it was changed by an
   * administrator after the texts were loaded.
   */
  setText(key: string, value?: string) {
    if (value == undefined) {
      delete this.texts[key]
    } else {
      this.texts[key] = value
    }
    this.compiled.delete(key)
    this.reportedMissing.delete(key)
    this.reportedFailures.delete(key)
    this.labelParamsVersion += 1
  }

  setTexts(language: string, texts: Record<string, string>) {
    this.currentLanguage = language
    this.texts = texts
    this.compiled.clear()
    this.reportedMissing.clear()
    this.reportedFailures.clear()
    this.loaded = true
    this.labelParamsVersion += 1
    document.documentElement.lang = language
  }

  /**
   * Register the function that provides the automatic parameters derived from the community's labels.
   */
  registerLabelParamsProvider(provider: () => I18nParams) {
    this.labelParamsProvider = provider
    this.invalidateLabelParams()
  }

  /**
   * To be called when the community's labels change.
   */
  invalidateLabelParams() {
    this.labelParams = undefined
    this.labelParamsVersion += 1
  }

  /**
   * The text of an error reported by the backend: its message translated if a key was provided (and is known),
   * otherwise the (English) description.
   */
  errorText(error?: ErrorMessage): string|undefined {
    if (error?.error_key && this.has(error.error_key)) {
      return this.t(error.error_key, error.error_params)
    }
    return error?.error_description
  }

  has(key: string): boolean {
    return this.texts[key] !== undefined
  }

  /**
   * Translate the provided key, replacing the message's placeholders with the provided parameters (and the automatic
   * label parameters). A missing key is rendered as "[key]".
   */
  t(key: string, params?: I18nParams): string {
    const text = this.texts[key]
    if (text === undefined) {
      if (!this.reportedMissing.has(key)) {
        this.reportedMissing.add(key)
        console.warn(`Missing translation for key [${key}] and language [${this.currentLanguage}]`)
      }
      return `[${key}]`
    }
    if (!text.includes('{')) {
      // Nothing to format.
      return text
    }
    try {
      let message = this.compiled.get(key)
      if (message === undefined) {
        // Tags are plain text here (e.g. HTML in .html keys); only tRich treats them as rich text tags.
        message = new IntlMessageFormat(text, this.currentLanguage, undefined, {ignoreTag: true})
        this.compiled.set(key, message)
      }
      const result = message.format<string>(this.valuesFor(params))
      return Array.isArray(result) ? result.join('') : String(result)
    } catch (error) {
      // Show the text as it is (e.g. text with unquoted braces that is not valid ICU), and report it only once.
      this.reportFormatFailure(key, error)
      return text
    }
  }

  /**
   * Translate a message that contains rich text tags (e.g. "You must <link>create a system</link> first.") into
   * parts: plain text parts and parts carrying the name of the tag that enclosed them. This is used (through
   * TRichComponent) for sentences that embed elements that cannot be part of an HTML text, such as links with
   * bindings. Tags cannot be nested.
   */
  tRich(key: string, params?: I18nParams): RichPart[] {
    const text = this.texts[key]
    if (text === undefined) {
      this.t(key)
      return [{text: `[${key}]`}]
    }
    try {
      const values: Record<string, unknown> = {...this.valuesFor(params)}
      for (const match of text.matchAll(/<(\w+)>/g)) {
        const tag = match[1]
        values[tag] = (chunks: unknown[]) => ({tag: tag, text: chunks.join('')} as RichPart)
      }
      const compiledKey = 'rich:'+key
      let message = this.compiled.get(compiledKey)
      if (message === undefined) {
        message = new IntlMessageFormat(text, this.currentLanguage)
        this.compiled.set(compiledKey, message)
      }
      const result = message.format<string|RichPart>(values as any)
      const parts: RichPart[] = []
      for (const item of Array.isArray(result) ? result : [result]) {
        if (typeof item === 'string') {
          const last = parts[parts.length - 1]
          if (last && last.tag === undefined) {
            last.text += item
          } else {
            parts.push({text: item})
          }
        } else {
          parts.push(item)
        }
      }
      return parts
    } catch (error) {
      this.reportFormatFailure(key, error)
      return [{text: text}]
    }
  }

  private reportFormatFailure(key: string, error: unknown) {
    if (!this.reportedFailures.has(key)) {
      this.reportedFailures.add(key)
      console.error(`Unable to format translation for key [${key}] - showing it as is`, error)
    }
  }

  /**
   * Whether the two sets of message parameters are equal (shallow comparison).
   */
  static sameParams(a?: I18nParams, b?: I18nParams): boolean {
    if (a === b) {
      return true
    }
    if (a === undefined || b === undefined) {
      return false
    }
    const keysA = Object.keys(a)
    if (keysA.length !== Object.keys(b).length) {
      return false
    }
    return keysA.every(k => a[k] === b[k])
  }

  private valuesFor(params?: I18nParams): I18nParams {
    if (this.labelParams === undefined) {
      this.labelParams = this.labelParamsProvider ? this.labelParamsProvider() : {}
    }
    return params ? {...this.labelParams, ...params} : this.labelParams
  }

}
