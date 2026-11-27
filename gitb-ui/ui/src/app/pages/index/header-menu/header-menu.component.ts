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

import {Component, Input, ChangeDetectionStrategy, ElementRef, HostListener, ViewChild} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {Constants} from 'src/app/common/constants';
import {AuthProviderService} from 'src/app/services/auth-provider.service';
import {DataService} from 'src/app/services/data.service';
import {RoutingService} from 'src/app/services/routing.service';
import {Utils} from 'src/app/common/utils';
import {LanguageService} from 'src/app/services/language.service';
import {I18nService} from 'src/app/services/i18n.service';
import {languageNameIn} from 'src/app/common/languages';

@Component({
    selector: 'app-header-menu',
    templateUrl: './header-menu.component.html',
    styleUrls: ['./header-menu.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class HeaderMenuComponent {

  /** The number of languages from which they are listed in two columns (also in gitb-language.js). */
  private static readonly TWO_COLUMNS_FROM = 11

  @Input() logoutInProgress!: boolean
  expanded = false
  isOverPopup = false
  isOverHeader = false
  private allowedToHide = false

  languageExpanded = false
  /** Whether a language was selected and the application is being reloaded to apply it. */
  languagePending = false
  @ViewChild('languageIndicator') languageIndicator?: ElementRef<HTMLElement>
  private languagePopupElement?: ElementRef<HTMLElement>
  @ViewChild('languagePopup') set languagePopup(popup: ElementRef<HTMLElement>|undefined) {
    this.languagePopupElement = popup
    this.fitLanguagePopup()
  }
  @ViewChild('userIndicator') userIndicator?: ElementRef<HTMLElement>
  // Whether the user popup was opened (or kept open) by a click or the keyboard, in which case it is not closed when the pointer leaves.
  private userPinned = false
  private isOverLanguagePopup = false
  private isOverLanguageHeader = false
  private languageAllowedToHide = false
  // Whether the popup was opened (or kept open) by a click or the keyboard, in which case it is not closed when the pointer leaves.
  private languagePinned = false

  constructor(
    public readonly dataService: DataService,
    private readonly authProviderService: AuthProviderService,
    public readonly routingService: RoutingService,
    public readonly languageService: LanguageService,
    private readonly i18n: I18nService,
    private readonly eRef: ElementRef
  ) {
    // The language in use may be removed from the available languages (switch to the default one in this case).
    this.dataService.onLanguageSettingsChange$.pipe(takeUntilDestroyed()).subscribe(() => {
      this.languageService.switchIfUnavailable(this.i18n.language)
    })
  }

  get currentLanguage(): string {
    return this.i18n.language
  }

  /** The available languages, ordered by their code (names are in different alphabets, so their order is not evident). */
  get languages(): {code: string, name: string}[] {
    return [...this.languageService.options].sort((a, b) => a.code.localeCompare(b.code))
  }

  /** The rows of the popup when its languages are displayed in two columns. */
  languageRows(count: number): number {
    return Math.ceil(count / 2)
  }

  /**
   * Displays the popup in two columns if there are enough languages and these fit in the window, otherwise in one. It is
   * aligned to the right of the selector, and moved further to the right if it would otherwise exceed the window. This is
   * measured as the position of the selector depends on the width of what follows it (the user's name).
   */
  @HostListener('window:resize')
  fitLanguagePopup() {
    const popup = this.languagePopupElement?.nativeElement
    if (popup) {
      const margin = 8
      popup.style.right = ''
      popup.classList.remove('shifted')
      popup.classList.toggle('two-columns', this.languageEntries().length >= HeaderMenuComponent.TWO_COLUMNS_FROM)
      if (popup.offsetWidth > document.documentElement.clientWidth - 2 * margin) {
        popup.classList.remove('two-columns')
      }
      const left = popup.getBoundingClientRect().left
      if (left < margin) {
        popup.style.right = `${left - margin}px`
        popup.classList.add('shifted')
      }
    }
  }

  sessionLanguageName(code: string): string {
    return languageNameIn(code, this.i18n.language)
  }

  selectLanguage(code: string) {
    this.closeLanguagePopup()
    if (code != this.i18n.language) {
      // The application is reloaded to apply the language: until then the selector is disabled and shows the pending state.
      this.languagePending = true
      this.languageService.selectLanguage(code, () => this.languagePending = false)
    }
  }

  /** Click (or Enter/Space) on the indicator: opens the popup and keeps it open, or closes it. */
  toggleLanguagePopup(event?: Event) {
    event?.preventDefault()
    if (this.languageExpanded && this.languagePinned) {
      this.closeLanguagePopup()
    } else {
      this.languagePinned = true
      this.expandLanguagePopup()
    }
  }

  openLanguagePopupWithKeyboard(event: Event) {
    event.preventDefault()
    this.languagePinned = true
    this.expandLanguagePopup()
    this.focusLanguageEntry(0)
  }

  closeLanguagePopup(restoreFocus = false) {
    this.languageExpanded = false
    this.languagePinned = false
    this.isOverLanguagePopup = false
    this.isOverLanguageHeader = false
    if (restoreFocus) {
      this.languageIndicator?.nativeElement.focus()
    }
  }

  /** Keyboard navigation of the entries of the popup (menu). */
  languageEntryKeyDown(event: KeyboardEvent, index: number, code?: string) {
    const count = this.languageEntries().length
    switch (event.key) {
      case 'ArrowDown': event.preventDefault(); this.focusLanguageEntry((index + 1) % count); break
      case 'ArrowUp': event.preventDefault(); this.focusLanguageEntry((index - 1 + count) % count); break
      case 'Home': event.preventDefault(); this.focusLanguageEntry(0); break
      case 'End': event.preventDefault(); this.focusLanguageEntry(count - 1); break
      case 'ArrowLeft':
      case 'ArrowRight': {
        event.preventDefault()
        // The entry next to this one in the other column (if the popup has two).
        const target = index + (event.key == 'ArrowRight' ? 1 : -1) * this.languageRows(count)
        if (this.languagePopupElement?.nativeElement.classList.contains('two-columns') && target >= 0 && target < count) {
          this.focusLanguageEntry(target)
        }
        break
      }
      case 'Escape': event.preventDefault(); this.closeLanguagePopup(true); break
      case 'Tab': this.closeLanguagePopup(); break
      case 'Enter':
      case ' ':
        event.preventDefault()
        if (code) this.selectLanguage(code); else this.closeLanguagePopup(true)
        break
    }
  }

  private languageEntries(): HTMLElement[] {
    return Array.from(this.languagePopupElement?.nativeElement.querySelectorAll<HTMLElement>('.language-entry') ?? [])
  }

  private focusLanguageEntry(index: number) {
    // The popup is rendered after the change detection that follows the event.
    setTimeout(() => this.languageEntries()[index]?.focus())
  }

  @HostListener('document:click', ['$event'])
  documentClicked(event: Event) {
    const target = event.target as Node
    const root: HTMLElement = this.eRef.nativeElement
    if (this.languageExpanded && !root.querySelector('.language-selector')?.contains(target)) {
      this.closeLanguagePopup()
    }
    if (this.expanded && !root.querySelector('.header-profile-user')?.contains(target) && !root.querySelector('.header-popup')?.contains(target)) {
      this.closeUserPopup()
    }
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
    if (!this.isOverLanguageHeader && !this.isOverLanguagePopup && this.languageAllowedToHide && !this.languagePinned) {
      this.languageExpanded = false
    }
  }

  private expandLanguagePopup() {
    // Only one of the popups is displayed at a time.
    if (this.expanded) {
      this.closeUserPopup()
    }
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
    this.closeUserPopup()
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
    this.closeUserPopup()
  }

	switchAccount() {
    this.dataService.clearAllDisplayStates()
    this.dataService.recordLoginOption(Constants.LOGIN_OPTION.FORCE_CHOICE)
    this.dataService.removeLocationData()
    this.authProviderService.signalLogout({full: false, keepLoginOption: true})
    this.closeUserPopup()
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
    if (!this.isOverHeader && !this.isOverPopup && this.allowedToHide && !this.userPinned) {
      this.expanded = false
    }
  }

  /** Click (or Enter/Space) on the user indicator: opens the popup and keeps it open, or closes it. */
  toggleUserPopup(event?: Event) {
    event?.preventDefault()
    if (this.expanded && this.userPinned) {
      this.closeUserPopup()
    } else {
      this.userPinned = true
      this.expandPopup()
    }
  }

  closeUserPopup(restoreFocus = false) {
    this.expanded = false
    this.userPinned = false
    this.isOverPopup = false
    this.isOverHeader = false
    if (restoreFocus) {
      this.userIndicator?.nativeElement.focus()
    }
  }

  private expandPopup() {
    // Only one of the popups is displayed at a time.
    if (this.languageExpanded) {
      this.closeLanguagePopup()
    }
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
