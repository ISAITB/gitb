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
import {DataService} from './data.service';
import {AccountService} from './account.service';
import {AuthProviderService} from './auth-provider.service';
import {languageOptions, PSEUDO_LANGUAGE} from '../common/languages';

/**
 * Determines the language of the user and allows changing it.
 *
 * The language in use is recorded in a cookie (also read by the server-rendered pages). On entry it is the cookie's
 * language, otherwise the default language of the instance. A language is only used if it is among the available ones.
 *
 * The language never changes between the pages before and after login. If the user explicitly selected a language
 * before login (recorded by a session cookie that only exists in that case), it is saved as the user's preference at
 * login, if different. On direct access to an authenticated page (a tab that was not entered before login) without a
 * language cookie, the language of the user's preferences is used.
 */
@Injectable({
  providedIn: 'root'
})
export class LanguageService {

  /** The cookie recording the language selected in this browser (also read by the server-rendered pages). */
  static readonly COOKIE_NAME = 'ITB-LANGUAGE'
  /** Session cookie, only present when a language was explicitly selected before login (removed after login). */
  static readonly FLOW_COOKIE_NAME = 'ITB-LANGUAGE-FLOW'
  private static readonly PRE_LOGIN_KEY = 'itb-language-pre-login'
  private static readonly PENDING_NOTIFICATION_KEY = 'itb-language-pending-notification'
  private static readonly UNSUPPORTED_NOTICE_KEY = 'itb-language-unsupported-notice'

  private switchDeferred = false

  constructor(
    private readonly dataService: DataService,
    private readonly accountService: AccountService,
    private readonly authProviderService: AuthProviderService
  ) { }

  /**
   * Record a notice (in the language the user had selected) that their language is not supported by their community.
   * It is kept in the tab's session storage, as it is shown once the application is reloaded with the community's default
   * language.
   */
  setUnsupportedLanguageNotice(notice: string) {
    try {
      sessionStorage.setItem(LanguageService.UNSUPPORTED_NOTICE_KEY, notice)
    } catch (e) {
      // Storage not available: no notice.
    }
  }

  /** The notice recorded for the user (if any), which is removed so that it is only shown once. */
  takeUnsupportedLanguageNotice(): string|undefined {
    try {
      const notice = sessionStorage.getItem(LanguageService.UNSUPPORTED_NOTICE_KEY)
      if (notice != undefined) {
        sessionStorage.removeItem(LanguageService.UNSUPPORTED_NOTICE_KEY)
        return notice
      }
    } catch (e) {
      // Storage not available.
    }
    return undefined
  }

  /**
   * Record a notification (as an i18n key, so that it is presented in the language in use after the reload) to be shown
   * once the application is reloaded following a change of language.
   */
  setPendingNotification(key: string) {
    try {
      sessionStorage.setItem(LanguageService.PENDING_NOTIFICATION_KEY, key)
    } catch (e) {
      // Storage not available: no notification.
    }
  }

  /** Discard the recorded notification (e.g. the operation failed). */
  clearPendingNotification() {
    try {
      sessionStorage.removeItem(LanguageService.PENDING_NOTIFICATION_KEY)
    } catch (e) {
      // Storage not available.
    }
  }

  /** The key of the notification recorded (if any), which is removed so that it is only shown once. */
  takePendingNotification(): string|undefined {
    try {
      const key = sessionStorage.getItem(LanguageService.PENDING_NOTIFICATION_KEY)
      if (key != undefined) {
        sessionStorage.removeItem(LanguageService.PENDING_NOTIFICATION_KEY)
        return key
      }
    } catch (e) {
      // Storage not available.
    }
    return undefined
  }

  /**
   * Whether the given language would no longer be usable (and the application switch to the new default) once the
   * languages of the Test Bed are replaced by the ones provided. The pseudo-locale used for testing is never switched away from.
   */
  willBeUnavailable(language: string, newAvailableLanguages: string[]): boolean {
    return language != PSEUDO_LANGUAGE && !newAvailableLanguages.includes(language)
  }

  /** The languages available at Test Bed level. */
  get instanceLanguages(): string[] {
    return this.dataService.configuration?.availableLanguages ?? ['en']
  }

  /**
   * The languages available to the user. For a user of a community (other than a Test Bed administrator) these are the
   * languages enabled for the community: the Test Bed default and the community's additional languages. Otherwise they
   * are all languages available at Test Bed level.
   */
  get availableLanguages(): string[] {
    const instanceLanguages = this.instanceLanguages
    const community = this.dataService.community
    if (community != undefined && !this.dataService.isSystemAdmin && this.authProviderService.isAuthenticated()) {
      const defaultLanguage = this.defaultLanguage
      return [defaultLanguage, ...(community.languages ?? []).filter(code => code != defaultLanguage && instanceLanguages.includes(code))]
    }
    return instanceLanguages
  }

  /**
   * The languages available for a community: the Test Bed default and the additional languages enabled for the
   * community (as long as they are available at Test Bed level). Without a community (e.g. the Test Bed's own
   * statements) these are all languages available at Test Bed level.
   */
  languagesForCommunity(community?: {languages?: string[]}): string[] {
    const instanceLanguages = this.instanceLanguages
    if (community == undefined) {
      return instanceLanguages
    }
    const defaultLanguage = this.defaultLanguage
    return [defaultLanguage, ...(community.languages ?? []).filter(code => code != defaultLanguage && instanceLanguages.includes(code))]
  }

  get defaultLanguage(): string {
    return this.dataService.configuration?.defaultLanguage ?? 'en'
  }

  /** Whether users can choose a language. */
  get selectionPossible(): boolean {
    return this.availableLanguages.length > 1
  }

  get options(): {code: string, name: string}[] {
    return languageOptions(this.availableLanguages)
  }

  /**
   * The language to use on entry (before the user's preferences are known): the one recorded in the cookie, otherwise
   * the default one.
   */
  resolveEntryLanguage(): string {
    return this.cookieLanguage() ?? this.defaultLanguage
  }

  /**
   * The language recorded in the cookie, if any and available.
   */
  cookieLanguage(): string|undefined {
    return this.normalise(this.readCookie(LanguageService.COOKIE_NAME))
  }

  /**
   * Whether the user explicitly selected a language before login (and the selection was not yet synchronised to the
   * user's preferences).
   */
  languageSelectedBeforeLogin(): boolean {
    return this.readCookie(LanguageService.FLOW_COOKIE_NAME) === 'selected'
  }

  /**
   * Record, for this browser tab, that the application (or the welcome page) was entered before login. A tab that
   * starts directly on an authenticated page (e.g. a pasted link) lacks this record. It is not cookie-based so as to
   * be specific to the tab, and is cleared with the session storage when the welcome page is loaded (e.g. after logout).
   */
  markEnteredBeforeLogin() {
    try {
      sessionStorage.setItem(LanguageService.PRE_LOGIN_KEY, 'true')
    } catch (e) {
      // Storage not available.
    }
  }

  enteredBeforeLogin(): boolean {
    try {
      return sessionStorage.getItem(LanguageService.PRE_LOGIN_KEY) != undefined
    } catch (e) {
      // Storage not available: assume the language in use must be kept.
      return true
    }
  }

  /**
   * To be called after login, once the selection (if any) was handled.
   */
  clearSelectedBeforeLogin() {
    document.cookie = `${LanguageService.FLOW_COOKIE_NAME}=; path=/; max-age=0; SameSite=Lax`
  }

  /**
   * The language set in the preferences of the user, if any and available.
   */
  userLanguage(): string|undefined {
    return this.normalise(this.dataService.user?.preferences?.language)
  }

  /**
   * Remember the language selected in this browser.
   */
  rememberLanguage(language: string) {
    document.cookie = `${LanguageService.COOKIE_NAME}=${encodeURIComponent(language)}; path=/; max-age=31536000; SameSite=Lax`
  }

  /**
   * Select a language: it is saved (in the preferences when logged in) and the application is reloaded to apply it.
   */
  selectLanguage(language: string) {
    this.rememberLanguage(language)
    if (this.authProviderService.isAuthenticated()) {
      this.accountService.updatePreferenceForLanguage(language).subscribe(() => {
        window.location.reload()
      })
    } else {
      document.cookie = `${LanguageService.FLOW_COOKIE_NAME}=selected; path=/; SameSite=Lax`
      window.location.reload()
    }
  }

  /**
   * Postpone any switch of language (see switchIfUnavailable) until resumeSwitch is called, e.g. to allow a modal to be
   * hidden before the application is reloaded.
   */
  deferSwitch() {
    this.switchDeferred = true
  }

  /** Discard a postponed switch (e.g. the operation requiring it failed). */
  cancelDeferredSwitch() {
    this.switchDeferred = false
  }

  /** Apply a postponed switch (if any). */
  resumeSwitch(language: string) {
    if (this.switchDeferred) {
      this.switchDeferred = false
      this.switchIfUnavailable(language)
    }
  }

  /**
   * Switch to the default language if the language in use is no longer available (e.g. it was removed by an
   * administrator). The pseudo-locale used for testing is never switched away from.
   */
  switchIfUnavailable(language: string) {
    if (this.switchDeferred) {
      // To be applied by resumeSwitch.
      return
    }
    if (language != PSEUDO_LANGUAGE && !this.availableLanguages.includes(language) && this.availableLanguages.includes(this.defaultLanguage)) {
      this.selectLanguage(this.defaultLanguage)
    }
  }

  private normalise(language?: string): string|undefined {
    if (language) {
      const code = language.toLowerCase().split(/[-_]/)[0]
      if (this.availableLanguages.includes(code)) {
        return code
      }
    }
    return undefined
  }

  private readCookie(name: string): string|undefined {
    const prefix = name + '='
    const entry = document.cookie.split(';').map(x => x.trim()).find(x => x.startsWith(prefix))
    if (entry) {
      try {
        return decodeURIComponent(entry.substring(prefix.length))
      } catch (e) {
        // A malformed value is ignored.
      }
    }
    return undefined
  }

}
