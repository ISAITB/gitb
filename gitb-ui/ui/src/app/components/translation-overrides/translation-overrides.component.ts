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

import {formatDate} from '@angular/common';
import {ChangeDetectionStrategy, Component, EventEmitter, inject, Input, Output} from '@angular/core';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {languageLabel} from 'src/app/common/languages';
import {formatLocale} from 'src/app/common/locale-data';
import {TableColumns} from 'src/app/common/table-columns';
import {
  TranslationOverrideModalComponent
} from 'src/app/modals/translation-override-modal/translation-override-modal.component';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {currentLanguage} from 'src/app/services/i18n.service';
import {TranslationOverrideService} from 'src/app/services/translation-override.service';
import {LoadingStatus} from 'src/app/types/loading-status.type';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {LanguageSettings} from 'src/app/types/language-settings';
import {TranslationChange, TranslationFileType, TranslationLanguageOverview, TranslationReportRow} from 'src/app/types/translation-override';

type Pill = { text: string, variant: 'neutral'|'info'|'success'|'warning'|'danger', tooltip?: string }

interface LanguageRow extends TranslationLanguageOverview {
  /** The label of the language, shown with a pending indicator while its report is being loaded. */
  nameInfo: { label: string, pending: boolean }
  updatedLabel?: string
  statusPills: Pill[]
  userDefined: boolean
  /** Whether the language is available to users without being the default one. */
  available: boolean
  isDefault: boolean
}

@Component({
  selector: 'app-translation-overrides',
  templateUrl: './translation-overrides.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class TranslationOverridesComponent extends BaseComponent {

  private readonly translationService = inject(TranslationOverrideService)
  private readonly modalService = inject(NgbModal)
  private readonly dataService = inject(DataService)

  /** Emits the codes of all languages for which texts exist whenever they may have changed. */
  @Output() languagesChanged = new EventEmitter<string[]>()

  rows: LanguageRow[] = []
  // The data is provided by the parent once loaded (when the panel is expanded).
  status: LoadingStatus = { status: Constants.STATUS.FINISHED }
  columns: TableColumnDefinition[] = []
  // Identifies the set of columns (the table is created again when it changes as columns are only determined at creation).
  columnsKey = ''
  refreshRows = new EventEmitter<void>()
  downloadPending = false
  /** The languages added since the component was created (for which a note suggests making them available). */
  private addedLanguages: string[] = []

  /** The added languages that are not yet available to users, with their labels. */
  get addedUnavailableLanguages(): string[] {
    return this.addedLanguages
      .filter(language => !this.languageSettings.availableLanguages.includes(language))
      .map(language => languageLabel(language, currentLanguage()))
  }

  /** The status of the translations of all languages, as loaded by the parent. */
  @Input() set overview(overview: TranslationLanguageOverview[]) {
    this.setRows(overview.map(item => this.toRow(item)))
  }

  get hasOverrides(): boolean {
    return this.rows.some(row => row.hasOverride)
  }

  /**
   * The columns to show: the date of the last update and the indicator of languages added by administrators are only
   * shown if there is at least one such value.
   */
  private buildColumns() {
    const columns: TableColumnDefinition[] = [{
      field: 'nameInfo',
      title: this.i18n.t('admin.translations.column.language'),
      iconFn: (info: LanguageRow['nameInfo']) => Constants.BUTTON_ICON.PENDING_SMALL + (info.pending ? '' : ' invisible'),
      iconLabelFn: (info: LanguageRow['nameInfo']) => info.label,
      // The (invisible when not pending) indicator follows the label to keep the width of the column stable.
      iconAfter: true
    }]
    if (this.rows.some(row => row.updatedLabel != undefined)) {
      columns.push({ field: 'updatedLabel', title: this.i18n.t('admin.translations.column.updated'), tag: true, tagIcon: Constants.BUTTON_ICON.TIME, headerClass: 'th-min centered', cellClass: 'td-min centered' })
    }
    columns.push(TableColumns.valuePills('statusPills', this.i18n.t('admin.translations.column.status'), (pills: Pill[]) => pills))
    if (this.rows.some(row => row.userDefined)) {
      columns.push(TableColumns.flag('userDefined', Constants.BUTTON_ICON.USER, this.i18n.t('admin.translations.userDefinedTooltip')))
    }
    if (this.rows.some(row => row.available)) {
      columns.push(TableColumns.flag('available', Constants.BUTTON_ICON.ENABLED, this.i18n.t('admin.translations.availableTooltip')))
    }
    if (this.rows.some(row => row.isDefault)) {
      columns.push(TableColumns.flag('isDefault', Constants.BUTTON_ICON.DEFAULT, this.i18n.t('admin.translations.defaultTooltip')))
    }
    this.columns = columns
    this.columnsKey = columns.map(column => column.field).join(',')
  }

  private statusPills(item: TranslationLanguageOverview): Pill[] {
    const pills: Pill[] = []
    // The texts of a language added by an administrator are all provided by the administrator.
    if (item.builtIn && item.overridden > 0) {
      pills.push({ text: this.i18n.t('admin.translations.pill.replaced', { count: item.overridden }), variant: 'info', tooltip: this.i18n.t('admin.translations.pill.replacedTooltip') })
    }
    if (item.invalid > 0) {
      pills.push({ text: this.i18n.t('admin.translations.pill.errors', { count: item.invalid }), variant: 'danger', tooltip: this.i18n.t('admin.translations.pill.errorsTooltip') })
    }
    const warnings = item.missing + item.changed + item.orphans
    if (warnings > 0) {
      pills.push({ text: this.i18n.t('admin.translations.pill.warnings', { count: warnings }), variant: 'warning', tooltip: this.i18n.t('admin.translations.pill.warningsTooltip') })
    } else if (item.invalid == 0) {
      pills.push({ text: this.i18n.t('admin.translations.pill.ok'), variant: 'success' })
    }
    return pills
  }

  private toRow(item: TranslationLanguageOverview): LanguageRow {
    return {
      ...item,
      nameInfo: { label: languageLabel(item.language, currentLanguage()), pending: false },
      updatedLabel: item.updatedAt == undefined ? undefined : formatDate(new Date(item.updatedAt), this.dataService.configuration.dateTimeFormat, formatLocale(currentLanguage())),
      statusPills: this.statusPills(item),
      userDefined: !item.builtIn,
      isDefault: item.language == this.languageSettings.defaultLanguage,
      available: item.language != this.languageSettings.defaultLanguage && this.languageSettings.availableLanguages.includes(item.language)
    }
  }

  private languageSettings: LanguageSettings = { defaultLanguage: '', availableLanguages: [], supportDataTranslations: true, highlightMissingTranslations: true }

  /** The language settings in effect (default and available languages), shown as indicators of the languages. */
  @Input() set settings(settings: LanguageSettings) {
    this.languageSettings = settings
    if (this.rows.length > 0) {
      this.setRows(this.rows.map(row => this.toRow(row)))
    }
  }

  private setRows(rows: LanguageRow[]) {
    this.rows = rows
    this.buildColumns()
  }

  /**
   * Reflect a change made to the translations of a language. The resulting status of the language is provided with the
   * change (already determined by the action that made it), so nothing needs to be loaded or checked again.
   */
  private applyChange(change: TranslationChange) {
    if (change.overview && !this.rows.some(row => row.language == change.language) && !this.addedLanguages.includes(change.language)) {
      this.addedLanguages.push(change.language)
    }
    const rows = this.rows.filter(row => row.language != change.language)
    if (change.overview) {
      rows.push(this.toRow(change.overview))
    }
    this.setRows(rows.sort((a, b) => a.language.localeCompare(b.language)))
    // The languages offered elsewhere (with their names) may have changed.
    this.notifyLanguages()
  }

  private notifyLanguages() {
    this.languagesChanged.emit(this.rows.map(row => row.language))
  }

  private setPending(row: LanguageRow, pending: boolean) {
    row.nameInfo = { label: row.nameInfo.label, pending: pending }
    this.refreshRows.emit()
  }

  /**
   * Show the texts of a language. The modal is only opened once its report is available.
   */
  openLanguage(row: LanguageRow) {
    if (!row.nameInfo.pending) {
      this.setPending(row, true)
      this.translationService.getReport(row.language).subscribe(report => {
        this.openModal(row, report)
      }).add(() => {
        this.setPending(row, false)
      })
    }
  }

  addLanguage() {
    this.openModal(undefined, undefined)
  }

  private openModal(row: LanguageRow|undefined, report: TranslationReportRow[]|undefined) {
    const modal = this.modalService.open(TranslationOverrideModalComponent, { size: 'xl' })
    const instance = modal.componentInstance as TranslationOverrideModalComponent
    instance.overview = row
    instance.report = report
    instance.existingLanguages = this.rows.map(item => item.language)
    // Changes may have been saved also when the modal is dismissed.
    const closed = () => {
      if (instance.change) {
        this.applyChange(instance.change)
      }
    }
    modal.closed.subscribe(closed)
    modal.dismissed.subscribe(closed)
  }

  downloadAll(type: TranslationFileType) {
    this.downloadPending = true
    this.translationService.downloadArchive(type).subscribe(data => {
      saveAs(new Blob([data], { type: 'application/zip' }), `translations_${type}.zip`)
    }).add(() => {
      this.downloadPending = false
    })
  }

}
