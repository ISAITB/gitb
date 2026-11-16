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
import {catchError, from, Observable, of, switchMap, tap} from 'rxjs';
import {map} from 'rxjs/operators';
import {loadLocaleData} from '../common/locale-data';
import {AccountService} from './account.service';
import {DataService} from './data.service';
import {I18nService} from './i18n.service';
import {LanguageService} from './language.service';

/**
 * Loads what the application needs before any page (or error message) can be presented: the configuration of the
 * instance and the UI texts. This is done when the application starts (see main.ts), and repeated by the profile
 * resolver for whatever is still missing (e.g. after a failure or a logout that cleared the configuration).
 */
@Injectable({
  providedIn: 'root'
})
export class AppStartupService {

  constructor(
    private readonly accountService: AccountService,
    private readonly dataService: DataService,
    private readonly i18nService: I18nService,
    private readonly languageService: LanguageService
  ) { }

  /**
   * Load the configuration and the texts of the language to start with. This never fails: a failure is logged and
   * the application then starts without them.
   */
  initialise(): Observable<void> {
    return this.loadConfiguration().pipe(
      catchError(error => {
        console.error('Unable to load the configuration', error)
        return of(void 0)
      }),
      switchMap(() => this.loadTranslations(this.languageService.resolveEntryLanguage()))
    )
  }

  loadConfiguration(): Observable<void> {
    if (this.dataService.configurationLoaded) {
      return of(void 0)
    }
    return this.accountService.getConfiguration().pipe(
      tap(data => this.dataService.setConfiguration(data)),
      map(() => void 0)
    )
  }

  /**
   * The UI texts must be available before any page is presented. A failure to load them must not block the
   * application: the problem is logged and texts are shown as their keys (error notifications use built-in English
   * texts, see ErrorService).
   */
  loadTranslations(language: string, force = false): Observable<void> {
    if (this.i18nService.isLoaded && !force) {
      return of(void 0)
    }
    return this.accountService.getUiTranslations(language).pipe(
      switchMap(texts => from(loadLocaleData(language)).pipe(map(() => texts))),
      tap(texts => this.i18nService.setTexts(language, texts)),
      catchError(error => {
        console.error('Unable to load UI translations', error)
        return of(void 0)
      }),
      map(() => void 0)
    )
  }

}
