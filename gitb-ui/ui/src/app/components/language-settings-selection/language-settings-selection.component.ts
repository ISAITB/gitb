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

import {ChangeDetectionStrategy, Component, EventEmitter, inject, Input, OnChanges, OnInit, Output, SimpleChanges} from '@angular/core';
import {of} from 'rxjs';
import {DataService} from '../../services/data.service';
import {I18nService} from '../../services/i18n.service';
import {LanguageItem} from '../../types/language-item';
import {languageOption} from '../../common/languages';
import {MultiSelectConfig} from '../multi-select-filter/multi-select-config';
import {FilterUpdate} from '../test-filter/filter-update';
import {ValidationState} from '../../types/validation-state';

/**
 * The selection of the default language and of the available languages of the Test Bed (shared by the system settings
 * and the startup wizard). The available languages must always include the default language.
 *
 * The selection is bound with [(defaultLanguage)] and [(availableLanguages)]. The controls are re-created when the
 * bound values are replaced from outside (e.g. after a save or a reset), but not for changes made through the controls.
 */
@Component({
  selector: 'app-language-settings-selection',
  standalone: false,
  templateUrl: './language-settings-selection.component.html',
  changeDetection: ChangeDetectionStrategy.Eager
})
export class LanguageSettingsSelectionComponent implements OnInit, OnChanges {

  private readonly dataService = inject(DataService)
  private readonly i18n = inject(I18nService)

  @Input() defaultLanguage = 'en'
  @Input() availableLanguages: string[] = ['en']
  /** Languages that can be offered in addition to the supported ones and those configured (e.g. those with translations). */
  @Input() extraLanguages: string[] = []
  @Input() labelClass = 'col-3'
  @Input() controlClass = 'col-5'
  @Output() defaultLanguageChange = new EventEmitter<string>()
  @Output() availableLanguagesChange = new EventEmitter<string[]>()

  languageItems: LanguageItem[] = []
  defaultSelectConfig!: MultiSelectConfig<LanguageItem>
  availableSelectConfig!: MultiSelectConfig<LanguageItem>
  controlsVersion = 0
  validation = new ValidationState()
  private validationShown = false
  private initialised = false

  ngOnInit() {
    this.createControls()
    this.initialised = true
  }

  ngOnChanges(changes: SimpleChanges) {
    if (this.initialised) {
      // Re-create the controls only if the values differ from those currently selected (i.e. not as a result of our own events).
      if (changes['extraLanguages'] || !this.sameSelection(this.currentAvailable, this.availableLanguages) || this.currentDefault != this.defaultLanguage) {
        this.createControls()
      }
    }
  }

  private currentDefault = ''
  private currentAvailable: string[] = []

  private sameSelection(a: string[], b: string[]): boolean {
    return a.length == b.length && [...a].sort().join(',') == [...b].sort().join(',')
  }

  private createControls() {
    this.currentDefault = this.defaultLanguage
    this.currentAvailable = [...this.availableLanguages]
    // The languages that can be offered are those supported, those for which translations exist, plus those already configured.
    const codes = new Set<string>(this.dataService.configuration.supportedLanguages)
    this.extraLanguages.forEach(code => codes.add(code))
    this.availableLanguages.forEach(code => codes.add(code))
    codes.add(this.defaultLanguage)
    const currentLanguage = this.i18n.language
    this.languageItems = [...codes].map(code => ({
      id: 0,
      code: code,
      // Option text: the code and the name in the current language (matched when searching).
      label: languageOption(code, currentLanguage).text,
      // Option hint: the name in the language itself.
      ownName: languageOption(code, currentLanguage).hint
    })).sort((a, b) => a.label.localeCompare(b.label, currentLanguage)).map((item, index) => ({...item, id: index}))
    this.controlsVersion += 1
    this.defaultSelectConfig = {
      name: 'defaultLanguage',
      textField: 'label',
      textDecorator: (item) => item.ownName,
      singleSelection: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.systemSettings.selectDefaultLanguage'),
      searchPlaceholder: this.i18n.t('admin.systemSettings.searchLanguages'),
      noItemsMessage: this.i18n.t('admin.systemSettings.noLanguagesAvailableMessage'),
      replaceSelectedItems: new EventEmitter(),
      initialValues: this.selectedItems([this.defaultLanguage]),
      loader: () => of(this.languageItems)
    }
    this.availableSelectConfig = {
      name: 'availableLanguages',
      textField: 'label',
      textDecorator: (item) => item.ownName,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.systemSettings.selectAvailableLanguages'),
      searchPlaceholder: this.i18n.t('admin.systemSettings.searchLanguages'),
      noItemsMessage: this.i18n.t('admin.systemSettings.noLanguagesAvailableMessage'),
      countLabel: this.i18n.t('admin.systemSettings.languagesCountLabel'),
      enableSelectAll: true,
      replaceSelectedItems: new EventEmitter(),
      initialValues: this.selectedItems(this.availableLanguages),
      loader: () => of(this.languageItems)
    }
  }

  private selectedItems(codes: string[]): LanguageItem[] {
    return this.languageItems.filter(item => codes.includes(item.code))
  }

  defaultSelected(event: FilterUpdate<LanguageItem>) {
    const selected = event.values.active[0]
    if (selected) {
      this.defaultLanguage = selected.code
      this.currentDefault = selected.code
      this.defaultLanguageChange.emit(selected.code)
      if (!this.availableLanguages.includes(selected.code)) {
        // The default language must always be available.
        this.availableLanguages = [...this.availableLanguages, selected.code]
        this.availableLanguagesChange.emit(this.availableLanguages)
        // Re-create the controls to reflect the added available language.
        this.createControls()
      }
      if (this.validationShown) {
        this.validate()
      }
    }
  }

  availableSelected(event: FilterUpdate<LanguageItem>) {
    const selected = event.values.active.map(item => item.code)
    // The controls also apply their initial selection: ignore it if nothing changed (this also keeps the order bound by the parent).
    if (!this.sameSelection(selected, this.availableLanguages)) {
      this.availableLanguages = selected
      this.currentAvailable = [...selected]
      this.availableLanguagesChange.emit(selected)
    }
    if (this.validationShown) {
      this.validate()
    }
  }

  /**
   * The available languages must include the default language (which also means that there is at least one).
   */
  validate(): boolean {
    this.validation.clearErrors()
    const valid = this.availableLanguages.includes(this.defaultLanguage)
    if (!valid) {
      this.validationShown = true
      this.validation.invalid('availableLanguages', this.i18n.t('admin.systemSettings.availableLanguagesInvalid'))
    }
    return valid
  }

  /** Stop showing validation feedback (e.g. after a successful save). */
  resetValidation() {
    this.validationShown = false
    this.validation.clearErrors()
  }

}
