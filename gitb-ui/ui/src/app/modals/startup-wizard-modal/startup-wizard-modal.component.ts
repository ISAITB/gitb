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

import {AfterViewInit, Component, ChangeDetectionStrategy, ElementRef, inject, OnDestroy, ViewChild} from '@angular/core';
import {LanguageService} from '../../services/language.service';
import {TranslationOverrideService} from '../../services/translation-override.service';
import {LanguageSettingsSelectionComponent} from '../../components/language-settings-selection/language-settings-selection.component';
import {WizardStep} from './wizard-step';
import {StartupWizardOptions} from '../../types/startup-wizard-options';
import {DataService} from '../../services/data.service';
import {SystemConfigurationService} from '../../services/system-configuration.service';
import {PopupService} from '../../services/popup.service';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {I18nService} from '../../services/i18n.service';

@Component({
  selector: 'app-startup-wizard-modal',
  standalone: false,
  templateUrl: './startup-wizard-modal.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './startup-wizard-modal.component.less'
})
export class StartupWizardModalComponent implements AfterViewInit, OnDestroy {

  private readonly i18n = inject(I18nService)

  pending = false
  step = 0
  steps: WizardStep[] = [
    WizardStep.Introduction,
    WizardStep.Languages,
    WizardStep.ImportSamples,
    WizardStep.EnableRestApi,
    WizardStep.CheckForUpdates,
    WizardStep.Finalise
  ]
  options: StartupWizardOptions = {}
  visitedEnd = false
  languagesCompleted = false
  defaultLanguage = 'en'
  availableLanguages: string[] = ['en']
  // Languages for which translations exist (offered in addition to the supported ones).
  translationLanguages: string[] = []
  @ViewChild('languageSelection') languageSelection?: LanguageSettingsSelectionComponent
  @ViewChild('header') header?: ElementRef<HTMLElement>
  @ViewChild('titleMeasure') titleMeasure?: ElementRef<HTMLElement>
  @ViewChild('status') status?: ElementRef<HTMLElement>
  private headerObserver?: ResizeObserver
  protected readonly WizardStep = WizardStep;
  private readonly languageService = inject(LanguageService)
  private readonly translationService = inject(TranslationOverrideService)

  constructor(
    private readonly modalInstance: NgbActiveModal,
    public readonly dataService: DataService,
    private readonly systemConfigurationService: SystemConfigurationService,
    private readonly popupService: PopupService
  ) {
    // Preset with the current configuration (from the environment or from an earlier configuration).
    this.defaultLanguage = this.dataService.configuration.defaultLanguage
    this.availableLanguages = [...this.dataService.configuration.availableLanguages]
    this.translationService.getOverview().subscribe(overview => {
      this.translationLanguages = overview.map(item => item.language)
    })
  }

  ngAfterViewInit() {
    if (this.header) {
      // Checked on load and whenever the size of the header changes (e.g. the window is resized).
      this.headerObserver = new ResizeObserver(() => this.updateStatusVisibility())
      this.headerObserver.observe(this.header.nativeElement)
    }
    this.updateStatusVisibility()
  }

  ngOnDestroy() {
    this.headerObserver?.disconnect()
  }

  /**
   * Hide the status display if the title would not fit on a single line next to it (with at least 20px between them).
   * This is based on the width of the title on a single line, so that hiding the status does not change the outcome.
   */
  private updateStatusVisibility() {
    if (this.header && this.titleMeasure && this.status) {
      const header = this.header.nativeElement
      const style = getComputedStyle(header)
      const available = header.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight)
      const required = this.titleMeasure.nativeElement.offsetWidth + 20 + this.status.nativeElement.offsetWidth
      this.status.nativeElement.classList.toggle('status-hidden', required > available)
    }
  }

  finish() {
    this.pending = true
    this.options.defaultLanguage = this.defaultLanguage
    this.options.availableLanguages = this.availableLanguages
    // If the language in use will no longer be available, the application switches language and reloads: the
    // notification is then presented once the reload is complete.
    const switching = this.languageService.willBeUnavailable(this.i18n.language, this.options.availableLanguages ?? [])
    if (switching) {
      this.languageService.setPendingNotification('startupWizard.configurationCompleted')
      // The switch (triggered here or by the server's configuration event) waits for the modal to be fully hidden (see HomeComponent).
      this.languageService.deferSwitch()
    }
    this.systemConfigurationService.completeStartupWizard(this.options).subscribe({
      next: () => {
        // Apply settings to current session
        this.dataService.configuration.automationApiEnabled = this.options.enableRestApi === true
        this.dataService.configuration.startupWizardEnabled = false
        if (this.options.defaultLanguage != undefined && this.options.availableLanguages != undefined) {
          this.dataService.configuration.defaultLanguage = this.options.defaultLanguage
          this.dataService.configuration.availableLanguages = this.options.availableLanguages.includes(this.options.defaultLanguage)
            ? this.options.availableLanguages : [this.options.defaultLanguage, ...this.options.availableLanguages]
        }
        if (!switching) {
          this.popupService.success(this.i18n.t('startupWizard.configurationCompleted'))
        }
      },
      error: () => {
        if (switching) {
          this.languageService.clearPendingNotification()
          this.languageService.cancelDeferredSwitch()
        }
      }
    }).add(() => {
      this.pending = false
      this.modalInstance.dismiss()
    })
  }

  stepIncomplete(): boolean {
    switch (this.steps[this.step]) {
      case WizardStep.ImportSamples: return this.options.importSamples == undefined;
      case WizardStep.EnableRestApi: return this.options.enableRestApi == undefined;
      case WizardStep.CheckForUpdates: return this.options.enableSoftwareChecks == undefined;
      default: return false;
    }
  }

  next() {
    if (this.steps[this.step] == WizardStep.Languages) {
      // The default language must be among the available ones.
      if (this.languageSelection?.validate() === false) {
        return
      }
      this.languagesCompleted = true
    }
    this.step = this.step + 1
    if (this.steps[this.step] == WizardStep.Finalise) {
      this.visitedEnd = true
    }
  }

  nextLabel(): string {
    switch (this.steps[this.step]) {
      case WizardStep.Introduction: return this.i18n.t('startupWizard.nextLanguages');
      case WizardStep.Languages: return this.i18n.t('startupWizard.nextSamples');
      case WizardStep.ImportSamples: return this.i18n.t('startupWizard.nextRestApi');
      case WizardStep.EnableRestApi: return this.i18n.t('startupWizard.nextUpdates');
      default: return this.i18n.t('startupWizard.nextFeedback');
    }
  }

  protected readonly Constants = Constants;
}
