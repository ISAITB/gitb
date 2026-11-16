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

import {Component, Input, ChangeDetectionStrategy} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {Constants} from 'src/app/common/constants';
import {AuthProviderService} from 'src/app/services/auth-provider.service';
import {DataService} from 'src/app/services/data.service';
import {RoutingService} from 'src/app/services/routing.service';
import {Utils} from 'src/app/common/utils';
import {LanguageService} from 'src/app/services/language.service';
import {I18nService} from 'src/app/services/i18n.service';
import {languageName, languageNameIn} from 'src/app/common/languages';

@Component({
    selector: 'app-header-menu',
    templateUrl: './header-menu.component.html',
    styleUrls: ['./header-menu.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class HeaderMenuComponent {

  @Input() logoutInProgress!: boolean
  expanded = false
  isOverPopup = false
  isOverHeader = false
  private allowedToHide = false

  languageExpanded = false
  private isOverLanguagePopup = false
  private isOverLanguageHeader = false
  private languageAllowedToHide = false

  constructor(
    public readonly dataService: DataService,
    private readonly authProviderService: AuthProviderService,
    public readonly routingService: RoutingService,
    public readonly languageService: LanguageService,
    private readonly i18n: I18nService
  ) {
    // The language in use may be removed from the available languages (switch to the default one in this case).
    this.dataService.onLanguageSettingsChange$.pipe(takeUntilDestroyed()).subscribe(() => {
      this.languageService.switchIfUnavailable(this.i18n.language)
    })
  }

  get currentLanguage(): string {
    return this.i18n.language
  }

  get currentLanguageName(): string {
    return languageName(this.i18n.language)
  }

  /** The other languages, ordered by their name in their own language. */
  get otherLanguages(): {code: string, name: string}[] {
    return this.languageService.options.filter(option => option.code != this.i18n.language)
  }

  sessionLanguageName(code: string): string {
    return languageNameIn(code, this.i18n.language)
  }

  selectLanguage(code: string) {
    if (code != this.i18n.language) {
      this.languageService.selectLanguage(code)
    }
    this.languageExpanded = false
  }

  overLanguageHeader() {
    this.isOverLanguageHeader = true
    this.expandLanguagePopup()
  }

  leftLanguageHeader() {
    this.isOverLanguageHeader = false
    setTimeout(() => this.checkToHideLanguagePopup(), 5)
  }

  overLanguagePopup() {
    this.isOverLanguagePopup = true
    this.expandLanguagePopup()
  }

  leftLanguagePopup() {
    this.isOverLanguagePopup = false
    setTimeout(() => this.checkToHideLanguagePopup(), 5)
  }

  private checkToHideLanguagePopup() {
    if (!this.isOverLanguageHeader && !this.isOverLanguagePopup && this.languageAllowedToHide) {
      this.languageExpanded = false
    }
  }

  private expandLanguagePopup() {
    if (!this.languageExpanded) {
      this.languageExpanded = true
      setTimeout(() => {
        this.languageAllowedToHide = true
        this.checkToHideLanguagePopup()
      }, 50)
    }
  }

	userLoaded(): boolean {
		return this.dataService.user != undefined && this.dataService.user.name != undefined
  }

	userFullyLoaded(): boolean {
    return this.userLoaded() && this.dataService.vendor != undefined
  }

  isAuthenticated(): boolean {
    return this.authProviderService.isAuthenticated()
  }

	logout() {
    this.dataService.clearAllDisplayStates()
    this.authProviderService.signalLogout({full: true})
    this.expanded = false
  }

  /**
   * Called on click of the "My profile"/"Change password" links (which navigate via their own
   * [navTarget]), so the popup still closes and (for a plain, unmodified, primary-button click)
   * display state still gets cleared before leaving this page - a modified click opens the
   * destination in a new tab/window rather than navigating away from this one, so it must not
   * clear state here.
   */
  profileOptionNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.dataService.clearAllDisplayStates()
    }
    this.expanded = false
  }

	switchAccount() {
    this.dataService.clearAllDisplayStates()
    this.dataService.recordLoginOption(Constants.LOGIN_OPTION.FORCE_CHOICE)
    this.dataService.removeLocationData()
    this.authProviderService.signalLogout({full: false, keepLoginOption: true})
    this.expanded = false
  }

  overHeader() {
    this.isOverHeader = true
    this.expandPopup()
  }

  leftHeader() {
    this.isOverHeader = false
    setTimeout(() => {
      this.checkToHide()
    }, 5)
  }

  overPopup() {
    this.isOverPopup = true
    this.expandPopup()
  }

  leftPopup() {
    this.isOverPopup = false
    setTimeout(() => {
      this.checkToHide()
    }, 5)
  }

  private checkToHide() {
    if (!this.isOverHeader && !this.isOverPopup && this.allowedToHide) {
      this.expanded = false
    }
  }

  private expandPopup() {
    if (!this.expanded) {
      this.expanded = true
      setTimeout(() => {
        this.allowedToHide = true
        this.checkToHide()
      }, 50)
    }
  }

  protected readonly Constants = Constants;
}
