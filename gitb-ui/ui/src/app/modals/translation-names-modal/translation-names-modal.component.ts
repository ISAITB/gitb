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

import {ChangeDetectionStrategy, Component, inject, Input, OnInit} from '@angular/core';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Constants} from 'src/app/common/constants';
import {applyLanguageNames} from 'src/app/common/languages';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {TranslationOverrideService} from 'src/app/services/translation-override.service';
import {PopupService} from 'src/app/services/popup.service';
import {TranslationChange} from 'src/app/types/translation-override';
import {ValidationState} from 'src/app/types/validation-state';

/**
 * Presents the names of a language added by an administrator (in the language itself and in the default and other
 * available languages) for update.
 */
@Component({
  selector: 'app-translation-names-modal',
  templateUrl: './translation-names-modal.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class TranslationNamesModalComponent extends BaseComponent implements OnInit {

  private readonly modalInstance = inject(NgbActiveModal)
  private readonly translationService = inject(TranslationOverrideService)
  private readonly popupService = inject(PopupService)
  private readonly dataService = inject(DataService)

  /** The language whose names are managed. */
  @Input() language!: string
  /** The names currently recorded (language to name). */
  @Input() names: Record<string, string> = {}

  title = ''
  validation = new ValidationState()
  /** The name in the language itself. */
  ownName = ''
  /** The name in the default language (the same as the name in the language itself if this is the default language). */
  defaultLanguageName = ''
  /** The names in the other available languages. */
  nameTranslations: Record<string, string> = {}
  saving = false

  ngOnInit(): void {
    this.title = this.i18n.t('admin.translations.names.title')
    this.ownName = this.names[this.language] ?? ''
    this.defaultLanguageName = this.ownIsDefault ? this.ownName : (this.names[this.defaultLanguage] ?? '')
    const translations: Record<string, string> = {}
    this.dataService.configuration.availableLanguages
      .filter(code => code != this.language && code != this.defaultLanguage)
      .forEach(code => translations[code] = this.names[code] ?? '')
    this.nameTranslations = translations
  }

  get defaultLanguage(): string {
    return this.dataService.configuration.defaultLanguage
  }

  /** Whether the language is the default one (in which case its name in the default language is its own name). */
  get ownIsDefault(): boolean {
    return this.language == this.defaultLanguage
  }

  get canSave(): boolean {
    return !this.saving && this.ownName.trim().length > 0
  }

  save() {
    if (this.canSave) {
      this.validation.clearErrors()
      // Names in languages that are not available (and so not shown) are kept.
      const names: Record<string, string> = { ...this.names, ...this.nameTranslations }
      names[this.language] = this.ownIsDefault ? this.defaultLanguageName : this.ownName
      if (!this.ownIsDefault) {
        names[this.defaultLanguage] = this.defaultLanguageName
      }
      this.saving = true
      this.translationService.saveNames(this.language, names).subscribe(result => {
        if (this.isErrorDescription(result)) {
          if (!this.validation.applyError(result)) {
            this.popupService.error(this.i18n.errorText(result) ?? '')
          }
        } else {
          const change: TranslationChange = { language: this.language, overview: result }
          applyLanguageNames(this.language, result.names)
          this.popupService.success(this.i18n.t('admin.translations.names.updated'))
          this.modalInstance.close(change)
        }
      }).add(() => {
        this.saving = false
      })
    }
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  protected readonly Constants = Constants
}
