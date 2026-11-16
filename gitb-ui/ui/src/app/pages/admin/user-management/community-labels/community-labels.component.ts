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

import { Component, EventEmitter, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { of } from 'rxjs';
import { Constants } from 'src/app/common/constants';
import { languageOption } from 'src/app/common/languages';
import { MultiSelectConfig } from 'src/app/components/multi-select-filter/multi-select-config';
import { FilterUpdate } from 'src/app/components/test-filter/filter-update';
import { BaseComponent } from 'src/app/pages/base-component.component';
import { AccountService } from 'src/app/services/account.service';
import { CommunityService } from 'src/app/services/community.service';
import { DataService } from 'src/app/services/data.service';
import { LanguageService } from 'src/app/services/language.service';
import { PopupService } from 'src/app/services/popup.service';
import { RoutingService } from 'src/app/services/routing.service';
import { LanguageItem } from 'src/app/types/language-item';
import { TypedLabelConfig } from 'src/app/types/typed-label-config.type';

@Component({
    selector: 'app-community-labels',
    templateUrl: './community-labels.component.html',
    styleUrls: ['./community-labels.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityLabelsComponent extends BaseComponent implements OnInit {

  communityId!: number
  busy = false
  loaded = false
  Constants = Constants
  labelTypeDescription: {[key:number]: string} = {}
  // The labels shown, for the selected language.
  labels: TypedLabelConfig[] = []

  // The custom labels of all languages, by language (empty for all languages) and label type.
  private store: {[language: string]: {[labelType: number]: TypedLabelConfig}} = {}
  // The built-in terms of the languages for which they were loaded (by language).
  private builtInTerms: {[language: string]: Record<string, string>} = {}
  private currentLanguage = ''
  languageItems: LanguageItem[] = []
  languageSelectConfig!: MultiSelectConfig<LanguageItem>
  languagePending = false

  constructor(
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    private readonly communityService: CommunityService,
    private readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly accountService: AccountService,
    public readonly languageService: LanguageService
  ) { super() }

  ngOnInit(): void {
    this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    for (const labelType of Object.keys(Constants.LABEL_TYPE_KEY).map(Number)) {
      this.labelTypeDescription[labelType] = this.i18n.t('label.type.'+Constants.LABEL_TYPE_KEY[labelType]+'.description')
    }
    this.communityService.getCommunityLabels(this.communityId)
    .subscribe((data) => {
      data.forEach(label => {
        const language = label.language ?? ''
        if (this.store[language] == undefined) {
          this.store[language] = {}
        }
        this.store[language][label.labelType] = {...label, language: language, custom: true}
      })
      this.prepareLanguages()
      this.showLanguage('')
    }).add(() => {
      this.loaded = true
    })
    this.routingService.communityLabelsBreadcrumbs(this.communityId)
  }

  /**
   * The languages for which labels can be defined: all languages, the available ones, and any language for which labels
   * were already defined.
   */
  private prepareLanguages() {
    const codes = new Set<string>(this.languageService.availableLanguages)
    Object.keys(this.store).filter(language => language != '').forEach(language => codes.add(language))
    const current = this.i18n.language
    const items: LanguageItem[] = [{id: 0, code: '', label: this.i18n.t('admin.communityLabels.allLanguages'), ownName: ''}]
    ;[...codes].map(code => ({
      id: 0,
      code: code,
      label: languageOption(code, current).text,
      ownName: languageOption(code, current).hint
    })).sort((a, b) => a.label.localeCompare(b.label, current)).forEach((item, index) => items.push({...item, id: index + 1}))
    this.languageItems = items
    this.languageSelectConfig = {
      name: 'labelLanguage',
      textField: 'label',
      textDecorator: (item) => item.ownName,
      singleSelection: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.communityLabels.selectLanguage'),
      searchPlaceholder: this.i18n.t('admin.systemSettings.searchLanguages'),
      noItemsMessage: this.i18n.t('admin.systemSettings.noLanguagesAvailableMessage'),
      replaceSelectedItems: new EventEmitter(),
      initialValues: [items[0]],
      loader: () => of(this.languageItems)
    }
  }

  languageSelected(event: FilterUpdate<LanguageItem>) {
    const selected = event.values.active[0]
    if (selected && selected.code != this.currentLanguage) {
      this.commitLabels()
      this.showLanguage(selected.code)
    }
  }

  /**
   * Show the labels of a language: its custom labels, and for the other types the labels that apply otherwise.
   */
  private showLanguage(language: string) {
    this.currentLanguage = language
    if (language != '' && this.builtInTerms[language] == undefined) {
      this.languagePending = true
      this.accountService.getUiTranslations(language).subscribe(terms => {
        this.builtInTerms[language] = terms
        this.buildRows(language)
      }).add(() => {
        this.languagePending = false
      })
    } else {
      this.buildRows(language)
    }
  }

  private buildRows(language: string) {
    const rows: TypedLabelConfig[] = []
    for (const labelType of [
      Constants.LABEL_TYPE.DOMAIN, Constants.LABEL_TYPE.SPECIFICATION, Constants.LABEL_TYPE.SPECIFICATION_GROUP,
      Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP, Constants.LABEL_TYPE.ACTOR, Constants.LABEL_TYPE.ENDPOINT,
      Constants.LABEL_TYPE.ORGANISATION, Constants.LABEL_TYPE.SYSTEM]) {
      const own = this.store[language]?.[labelType]
      rows.push(own ? {...own} : {...this.inheritedLabel(labelType, language), custom: false})
    }
    this.labels = rows
  }

  /**
   * The label that applies to a type when none is defined for the language: the label for all languages if defined,
   * otherwise the built-in term (in the language, or in the language of the session for all languages).
   */
  inheritedLabel(labelType: number, language: string): TypedLabelConfig {
    const forAll = language != '' ? this.store['']?.[labelType] : undefined
    if (forAll) {
      return {labelType: labelType, singularForm: forAll.singularForm, pluralForm: forAll.pluralForm, fixedCase: forAll.fixedCase}
    }
    const terms = language != '' ? this.builtInTerms[language] : undefined
    if (terms) {
      const name = Constants.LABEL_TYPE_KEY[labelType]
      return {
        labelType: labelType,
        singularForm: terms['label.'+name+'.singular'],
        pluralForm: terms['label.'+name+'.plural'],
        fixedCase: this.dataService.hasFixedCaseTerms(language)
      }
    }
    return this.dataService.defaultLabel(labelType)
  }

  /**
   * Record the labels being edited in the labels of all languages.
   */
  private commitLabels() {
    const language = this.currentLanguage
    this.store[language] = {}
    for (const label of this.labels) {
      if (label.custom) {
        this.store[language][label.labelType] = {...label, language: language}
      }
    }
  }

  labelTypeLabel(labelType: number) {
    return this.i18n.t('label.type.'+Constants.LABEL_TYPE_KEY[labelType])
  }

  customChecked(event: any, label: TypedLabelConfig) {
    if (event.currentTarget.checked) {
      this.dataService.focus('label-singular-'+label.labelType)
    }
  }

  save() {
    this.busy = true
    this.commitLabels()
    const labelsToSave: TypedLabelConfig[] = []
    for (const language of Object.keys(this.store)) {
      for (const label of Object.values(this.store[language])) {
        labelsToSave.push({
          labelType: label.labelType,
          singularForm: label.singularForm,
          pluralForm: label.pluralForm,
          fixedCase: label.fixedCase,
          language: language
        })
      }
    }
    this.communityService.setCommunityLabels(this.communityId, labelsToSave)
    .subscribe(() => {
      if (this.dataService.isCommunityAdmin || (this.dataService.isSystemAdmin && this.communityId == Constants.DEFAULT_COMMUNITY_ID)) {
        this.dataService.setupLabels(labelsToSave)
      }
      this.popupService.success(this.i18n.t('admin.communityLabels.updated'))
    }).add(() => {
      this.busy = false
    })
  }

  cancel() {
    void this.routingService.toCommunity(this.communityId)
  }

  saveDisabled() {
    const invalid = (label: TypedLabelConfig) => label.custom && (!this.textProvided(label.singularForm) || !this.textProvided(label.pluralForm))
    // The labels being edited and those already recorded for the other languages.
    if (this.labels.some(invalid)) {
      return true
    }
    for (const language of Object.keys(this.store)) {
      if (language != this.currentLanguage && Object.values(this.store[language]).some(label => !this.textProvided(label.singularForm) || !this.textProvided(label.pluralForm))) {
        return true
      }
    }
    return false
  }

}
