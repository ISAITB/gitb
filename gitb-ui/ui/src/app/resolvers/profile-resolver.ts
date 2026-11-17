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
import {ActivatedRouteSnapshot, RouterStateSnapshot} from '@angular/router';
import {catchError, forkJoin, NEVER, Observable, of, switchMap, tap} from 'rxjs';
import {map} from 'rxjs/operators';
import {I18nService} from '../services/i18n.service';
import {LanguageService} from '../services/language.service';
import {AppStartupService} from '../services/app-startup.service';
import {AuthProviderService} from '../services/auth-provider.service';
import {AccountService} from '../services/account.service';
import {DataService} from '../services/data.service';
import {UserGuideService} from '../services/user-guide.service';
import {CommunityService} from '../services/community.service';
import {AuthService} from '../services/auth.service';
import {Constants} from '../common/constants';
import {AuthenticationStatus} from '../types/authentication-status';
import {IntlMessageFormat} from 'intl-messageformat';
import {languageName, PSEUDO_LANGUAGE} from '../common/languages';

@Injectable({
  providedIn: 'root'
})
export class ProfileResolver {

  constructor(
    private readonly authProviderService: AuthProviderService,
    private readonly accountService: AccountService,
    private readonly dataService: DataService,
    private readonly userGuideService: UserGuideService,
    private readonly communityService: CommunityService,
    private readonly authService: AuthService,
    private readonly i18nService: I18nService,
    private readonly languageService: LanguageService,
    private readonly appStartupService: AppStartupService,
  ) { }

  resolve(route: ActivatedRouteSnapshot, state: RouterStateSnapshot): Observable<void> {
    return this.resolveData(state);
  }

  resolveData(state: RouterStateSnapshot): Observable<void> {
    return this.loadConfiguration().pipe(
      switchMap(() => this.loadTranslations(this.languageService.resolveEntryLanguage())),
      switchMap(() => {
        const authStatus = this.authProviderService.getAuthenticatedStatus()
        if (authStatus === AuthenticationStatus.AuthenticatedWithAccessToken) {
          return this.loadAuthenticatedData();
        } else {
          return this.loadUnauthenticatedData(authStatus);
        }
      }),
      switchMap(() => this.applyUserLanguage()),
      switchMap(() => this.enforceCommunityLanguages()),
      map(() => void 0)
    )
  }

  /**
   * A user of a community can only use the languages enabled for the community. If the language in use (e.g. selected
   * before login) is not one of them, the community's default language (the Test Bed default) is used instead and the user
   * is informed with a notice, shown once the application is presented, in the language they had selected.
   *
   * The application is reloaded to apply the default language: texts and data (e.g. the community's labels) were already
   * loaded for the unsupported language.
   */
  private enforceCommunityLanguages(): Observable<void> {
    if (this.authProviderService.getAuthenticatedStatus() !== AuthenticationStatus.AuthenticatedWithAccessToken) {
      return of(void 0)
    }
    const unsupported = this.i18nService.language
    if (unsupported == PSEUDO_LANGUAGE || this.languageService.availableLanguages.includes(unsupported)) {
      return of(void 0)
    }
    const defaultLanguage = this.languageService.defaultLanguage
    return this.accountService.getUiTranslations(unsupported).pipe(
      catchError(() => of(undefined)),
      tap(texts => {
        // The notice is in the language that the user had selected.
        const text = texts?.['app.languageNotSupportedForCommunity']
        if (text != undefined) {
          try {
            this.languageService.setUnsupportedLanguageNotice(String(new IntlMessageFormat(text, unsupported, undefined, {ignoreTag: true}).format({language: languageName(unsupported)})))
          } catch (error) {
            console.error('Unable to format the unsupported language notice', error)
          }
        }
      }),
      switchMap(() => this.accountService.updatePreferenceForLanguage(defaultLanguage).pipe(
        catchError(error => {
          console.error('Unable to save the language preference', error)
          return of(void 0)
        })
      )),
      tap(() => {
        this.languageService.rememberLanguage(defaultLanguage)
        window.location.reload()
      }),
      // Nothing is presented until the application is reloaded.
      switchMap(() => NEVER)
    )
  }

  /**
   * - Before login: record that this tab was entered before login.
   * - After login: the language in use never changes. If the user explicitly selected a language before login, it is
   *   synchronised to the user's preferences (when different).
   * - Direct access to an authenticated page (this tab was not entered before login): the language cookie is kept, and
   *   without one the language of the user's preferences is used (if set).
   */
  private applyUserLanguage(): Observable<void> {
    if (this.authProviderService.getAuthenticatedStatus() !== AuthenticationStatus.AuthenticatedWithAccessToken) {
      this.languageService.markEnteredBeforeLogin()
      return of(void 0)
    }
    const selectedBeforeLogin = this.languageService.languageSelectedBeforeLogin()
    this.languageService.clearSelectedBeforeLogin()
    const active = this.i18nService.language
    const preferred = this.languageService.userLanguage()
    if (selectedBeforeLogin) {
      return this.synchronisePreference(active, preferred)
    }
    if (!this.languageService.enteredBeforeLogin() && this.languageService.cookieLanguage() == undefined && preferred && preferred !== active) {
      // The page shell is not yet presented when entering directly, so the texts can be replaced without reloading.
      this.languageService.rememberLanguage(preferred)
      return this.loadTranslations(preferred, true)
    }
    return of(void 0)
  }

  /**
   * Store the language in use as the user's preference, if different. This does not change the language in use.
   */
  private synchronisePreference(active: string, preferred?: string): Observable<void> {
    if (preferred === active) {
      return of(void 0)
    }
    return this.accountService.updatePreferenceForLanguage(active).pipe(
      tap(() => {
        if (this.dataService.user?.preferences) {
          this.dataService.user.preferences.language = active
        }
      }),
      catchError(error => {
        console.error('Unable to save the language preference', error)
        return of(void 0)
      }),
      map(() => void 0)
    )
  }

  private loadConfiguration(): Observable<void> {
    return this.appStartupService.loadConfiguration()
  }

  private loadTranslations(language: string, force = false): Observable<void> {
    return this.appStartupService.loadTranslations(language, force)
  }

  private loadAuthenticatedData(): Observable<any> {
    // The role must be known before we can decide whether to load the Test Bed administrator's
    // all-communities test flag cache, so that one load is sequenced after loadUserData() - the other
    // two keep running in parallel exactly as before.
    return this.loadUserData().pipe(
      switchMap(() => forkJoin([
        this.loadOrganisation(),
        this.loadCommunity(),
        this.loadAllCommunityTestFlagsIfNeeded()
      ]))
    );
  }

  private loadUserData(): Observable<any> {
    if (this.dataService.user?.role !== undefined) {
      return of(void 0);
    }
    const actualUser$ = this.dataService.configuration.ssoEnabled
      ? this.loadActualUserIfNeeded()
      : of(void 0);
    return actualUser$.pipe(
      switchMap(() =>
        this.accountService.getUserProfile().pipe(
          tap(data => {
            this.dataService.setUser(data);
            this.userGuideService.initialise();
          })
        )
      )
    );
  }

  private loadOrganisation(): Observable<any> {
    if (this.dataService.vendor) {
      return of(void 0);
    }
    return this.accountService.getVendorProfile().pipe(
      tap(data => this.dataService.setVendor(data))
    );
  }

  private loadCommunity(): Observable<any> {
    if (this.dataService.community) {
      return of(void 0);
    }
    return this.communityService.getUserCommunity().pipe(
      tap(data => this.dataService.setCommunity(data))
    );
  }

  /** Only the Test Bed administrator receives the all-communities test flag cache - the session
   * dashboard has no single "community in scope" to lazily key a per-community fetch off (see
   * DataService.getApplicableTestFlags). Other roles get their own community's flags as part of the
   * regular loadCommunity() call above. */
  private loadAllCommunityTestFlagsIfNeeded(): Observable<any> {
    if (!this.dataService.isSystemAdmin || this.dataService.allCommunityTestFlags != undefined) {
      return of(void 0);
    }
    return this.communityService.getAllCommunityTestFlags().pipe(
      tap(data => this.dataService.setAllCommunityTestFlags(data))
    );
  }

  private loadActualUserIfNeeded(): Observable<any> {
    if (this.dataService.actualUser) {
      return of(void 0);
    }
    return this.authService.getUserFunctionalAccounts().pipe(
      tap(data => this.dataService.setActualUser(data))
    );
  }

  private loadUnauthenticatedData(authStatus: AuthenticationStatus): Observable<any> {
    if (!this.loadAccountsForSelection(authStatus)) {
      return of(void 0);
    }
    return this.authService.getUserFunctionalAccounts().pipe(
      tap(data => this.dataService.setActualUser(data))
    );
  }

  private loadAccountsForSelection(authStatus: AuthenticationStatus): boolean {
    let result = this.dataService.configuration.ssoEnabled && !this.dataService.actualUser;
    if (result && this.dataService.configuration.ssoWithNativeLogin) {
      const loginOption = this.dataService.retrieveLoginOption();
      if (authStatus === AuthenticationStatus.NotAuthenticated || (loginOption !== Constants.LOGIN_OPTION.REGISTER_INTERNAL && loginOption !== Constants.LOGIN_OPTION.LINK_ACCOUNT_INTERNAL && loginOption !== Constants.LOGIN_OPTION.FORCE_CHOICE)) {
        // We need to present the login form.
        result = false;
      }
    }
    return result;
  }

}
