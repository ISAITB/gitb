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

import {ChangeDetectionStrategy, Component, inject, Input, OnInit, ViewChild} from '@angular/core';
import {NgbActiveModal, NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {TranslationNamesModalComponent} from 'src/app/modals/translation-names-modal/translation-names-modal.component';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {applyLanguageNames, languageLabel, PSEUDO_LANGUAGE} from 'src/app/common/languages';
import {TableColumns} from 'src/app/common/table-columns';
import {AssertionReport} from 'src/app/components/diagram/assertion-report';
import {PagingEvent} from 'src/app/components/paging-controls/paging-event';
import {TableApi} from 'src/app/components/table/table-api';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {currentLanguage} from 'src/app/services/i18n.service';
import {PopupService} from 'src/app/services/popup.service';
import {TranslationOverrideService} from 'src/app/services/translation-override.service';
import {FileData} from 'src/app/types/file-data.type';
import {LoadingStatus} from 'src/app/types/loading-status.type';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {ErrorDescription} from 'src/app/types/error-description';
import {
  TranslationChange,
  TranslationFileType,
  TranslationIssue,
  TranslationLanguageOverview,
  TranslationReportRow,
  TranslationValidationResult
} from 'src/app/types/translation-override';
import {ValidationState} from 'src/app/types/validation-state';

type Pill = { text: string, variant: 'neutral'|'info'|'success'|'warning'|'danger', tooltip?: string }
type ReportFilter = 'all'|'warnings'|'replaced'

interface ReportRow {
  key: string
  builtIn: string
  effective: string
  /** The text to show (depending on whether the default texts are shown). */
  text: string
  /** Whether there is a problem with the text (or it is missing). */
  problem: boolean
  /** Whether the text is a replacement of the default one (or provided for a language added by an administrator). */
  replaced: boolean
  statusPills: Pill[]
}

@Component({
  selector: 'app-translation-override-modal',
  templateUrl: './translation-override-modal.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class TranslationOverrideModalComponent extends BaseComponent implements OnInit {

  private static readonly LANGUAGE_PATTERN = /^[a-z]{2,3}$/
  // The kinds of issues that prevent a text from being used (the others are warnings).
  private static readonly ERROR_KINDS = new Set(['parse', 'icu', 'select', 'unknownPlaceholder', 'markup', 'empty'])

  private readonly modalInstance = inject(NgbActiveModal)
  private readonly translationService = inject(TranslationOverrideService)
  private readonly popupService = inject(PopupService)
  private readonly dataService = inject(DataService)
  private readonly confirmationDialogService = inject(ConfirmationDialogService)
  private readonly modalService = inject(NgbModal)

  /** The status of the language to manage (if not set, a language is being added). */
  @Input() overview?: TranslationLanguageOverview
  /** The report of the language to manage (provided if the language is not being added). */
  @Input() report?: TranslationReportRow[]
  /** The languages that are already defined. */
  @Input() existingLanguages: string[] = []
  @ViewChild('reportTable') reportTable?: TableApi

  /** The change that was saved, if any (the opener updates its data accordingly). */
  change?: TranslationChange
  view: 'report'|'upload' = 'report'
  title = ''
  validation = new ValidationState()

  // Report.
  reportStatus: LoadingStatus = { status: Constants.STATUS.FINISHED }
  reportColumns: TableColumnDefinition[] = []
  private reportRows: ReportRow[] = []
  reportFiltered: ReportRow[] = []
  reportPage: ReportRow[] = []
  filterText = ''
  showDefaultTexts = false
  filterChoices: { value: ReportFilter, label: string }[] = []
  selectedFilter: ReportFilter = 'all'
  downloadPending = false
  deletePending = false
  private pagingEvent: PagingEvent = { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }

  // Upload.
  languageCode = ''
  languageNameInput = ''
  /** The name of the language being added in the default language and in the other available languages. */
  defaultLanguageName = ''
  nameTranslations: Record<string, string> = {}
  searchingName = false
  file?: FileData
  applying = false
  /** The step of the upload: the form, or the confirmation (with the report of the file) that follows it. */
  uploadStep: 'form'|'confirm' = 'form'
  result?: TranslationValidationResult
  resultVersion = 0
  resultItems: AssertionReport[] = []

  ngOnInit(): void {
    this.reportColumns = [
      { field: 'key', title: this.i18n.t('admin.translations.report.key'), headerClass: 'th-min', cellClass: 'td-min' },
      { field: 'text', title: this.i18n.t('admin.translations.report.text'), cellClass: 'td-ellipsis' },
      TableColumns.valuePills('statusPills', this.i18n.t('admin.translations.report.status'), (pills: Pill[]) => pills)
    ]
    if (this.overview == undefined) {
      this.title = this.i18n.t('admin.translations.modal.addTitle')
      this.view = 'upload'
    } else {
      this.title = languageLabel(this.overview.language, currentLanguage())
      this.reportRows = (this.report ?? []).map(row => this.toReportRow(row))
      this.filterChoices = [{ value: 'all', label: this.i18n.t('admin.translations.filter.all') }]
      if (this.reportRows.some(row => row.problem)) {
        this.filterChoices.push({ value: 'warnings', label: this.i18n.t('admin.translations.filter.warnings') })
      }
      if (this.reportRows.some(row => row.replaced)) {
        this.filterChoices.push({ value: 'replaced', label: this.i18n.t(this.builtInLanguage ? 'admin.translations.filter.replaced' : 'admin.translations.filter.provided') })
      }
      this.applyReportFilter()
    }
  }

  /** The language whose texts are managed (not set if a language is being added). */
  get language(): string|undefined {
    return this.overview?.language
  }

  get hasOverride(): boolean {
    return this.overview?.hasOverride ?? false
  }

  get builtInLanguage(): boolean {
    return this.overview?.builtIn ?? false
  }

  /**
   * Whether the delete action is offered: the replacements of a built-in language (if there are any) or a language
   * added by an administrator.
   */
  get showDelete(): boolean {
    return this.overview != undefined && (this.overview.builtIn ? this.overview.hasOverride : true)
  }

  /** A language added by an administrator cannot be deleted while it is in use (it would be left without texts). */
  get deleteBlocked(): boolean {
    if (this.overview == undefined || this.overview.builtIn) {
      return false
    }
    const config = this.dataService.configuration
    return config.defaultLanguage == this.overview.language || config.availableLanguages.includes(this.overview.language)
  }

  get selectedFilterLabel(): string {
    return this.filterChoices.find(choice => choice.value == this.selectedFilter)?.label ?? ''
  }

  private toReportRow(row: TranslationReportRow): ReportRow {
    const pills: Pill[] = []
    if (row.status == 'missing') {
      pills.push({ text: this.i18n.t('admin.translations.status.missing'), variant: 'warning' })
    }
    row.issues.forEach(kind => pills.push({
      text: this.i18n.t('admin.translations.issue.' + kind),
      variant: TranslationOverrideModalComponent.ERROR_KINDS.has(kind) ? 'danger' : 'warning'
    }))
    const replaced = row.status == 'overridden'
    if (pills.length == 0) {
      if (!this.builtInLanguage) {
        pills.push({ text: this.i18n.t('admin.translations.status.provided'), variant: 'info' })
      } else if (replaced) {
        pills.push({ text: this.i18n.t('admin.translations.status.replaced'), variant: 'info' })
      } else {
        pills.push({ text: this.i18n.t('admin.translations.status.default'), variant: 'neutral' })
      }
    }
    return {
      key: row.key,
      builtIn: row.builtInValue ?? '',
      // The text provided is shown as it is (also if it cannot be used, which its status then reports).
      effective: row.overrideValue ?? row.effectiveValue ?? '',
      text: '',
      problem: row.status == 'missing' || row.issues.length > 0,
      replaced: replaced,
      statusPills: pills
    }
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Report
  // ---------------------------------------------------------------------------------------------------------------

  selectFilter(filter: ReportFilter) {
    this.selectedFilter = filter
    this.applyReportFilter()
  }

  applyReportFilter() {
    // The search text is undefined when it was cleared.
    const text = (this.filterText ?? '').trim().toLocaleLowerCase()
    this.reportFiltered = this.reportRows.filter(row => {
      if ((this.selectedFilter == 'warnings' && !row.problem) || (this.selectedFilter == 'replaced' && !row.replaced)) {
        return false
      }
      return text.length == 0 || row.key.toLocaleLowerCase().includes(text) || row.builtIn.toLocaleLowerCase().includes(text) || row.effective.toLocaleLowerCase().includes(text)
    })
    this.showReportPage({ targetPage: 1, targetPageSize: this.pagingEvent.targetPageSize })
  }

  showReportPage(event: PagingEvent) {
    this.pagingEvent = event
    const start = (event.targetPage - 1) * event.targetPageSize
    this.reportPage = this.reportFiltered.slice(start, start + event.targetPageSize).map(row => ({
      ...row,
      text: this.showDefaultTexts ? row.builtIn : row.effective
    }))
    // The table is only available after the data was first shown.
    setTimeout(() => this.reportTable?.getPagingControls()?.updateStatus(event.targetPage, this.reportFiltered.length))
  }

  defaultTextsToggled() {
    this.showReportPage(this.pagingEvent)
  }

  download(type: TranslationFileType) {
    this.downloadPending = true
    this.translationService.downloadFile(this.language!, type).subscribe(data => {
      const name = type == 'builtin' ? `ui_${this.language}.properties` : `ui_${this.language}.${type}.properties`
      saveAs(new Blob([data], { type: 'text/plain;charset=utf-8' }), name)
    }).add(() => {
      this.downloadPending = false
    })
  }

  /** Edit the name of a language added by an administrator (the names are part of the language's status). */
  editName() {
    const modal = this.modalService.open(TranslationNamesModalComponent, { size: "lg" })
    const instance = modal.componentInstance as TranslationNamesModalComponent
    instance.language = this.language!
    instance.names = this.overview?.names ?? {}
    modal.closed.subscribe((change?: TranslationChange) => {
      if (change?.overview) {
        // The opener of this modal updates its data when this modal is closed.
        this.change = change
        this.overview = change.overview
        this.title = languageLabel(change.overview.language, currentLanguage())
      }
    })
  }

  deleteProvided() {
    const language = !this.builtInLanguage
    this.confirmationDialogService.confirmedDangerous(
      this.i18n.t(language ? 'admin.translations.deleteLanguageConfirmTitle' : 'admin.translations.deleteConfirmTitle'),
      this.i18n.t(language ? 'admin.translations.deleteLanguageConfirmMessage' : 'admin.translations.deleteConfirmMessage', { language: this.title }),
      this.i18n.t('common.button.delete'),
      this.i18n.t('common.button.cancel'),
      Constants.BUTTON_ICON.DELETE
    ).subscribe(() => {
      this.deletePending = true
      this.translationService.deleteOverride(this.language!).subscribe(overview => {
        this.change = { language: this.language!, overview: overview ?? undefined }
        if (language) {
          // The language no longer exists.
          applyLanguageNames(this.language!, undefined)
        }
        this.popupService.success(this.i18n.t(language ? 'admin.translations.languageDeleted' : 'admin.translations.deleted'))
        this.modalInstance.close(this.change)
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  // ---------------------------------------------------------------------------------------------------------------
  // Upload
  // ---------------------------------------------------------------------------------------------------------------

  showUpload() {
    this.view = 'upload'
  }

  backToReport() {
    this.view = 'report'
    this.file = undefined
    this.backToForm()
  }

  /** Return from the confirmation to the form of the upload. */
  backToForm() {
    this.uploadStep = 'form'
    this.result = undefined
    this.resultItems = []
  }

  /** The language the uploaded file is for. */
  private get targetLanguage(): string {
    return this.language ?? this.languageCode.trim().toLowerCase()
  }

  get normalisedCode(): string {
    return this.languageCode.trim().toLowerCase()
  }

  private get codeFormatValid(): boolean {
    return TranslationOverrideModalComponent.LANGUAGE_PATTERN.test(this.normalisedCode) && this.normalisedCode != PSEUDO_LANGUAGE
  }

  /** Whether a language being added can be added with the information provided so far. */
  get canSubmit(): boolean {
    if (this.applying || this.file == undefined) {
      return false
    }
    return this.language != undefined || (this.codeFormatValid && !this.existingLanguages.includes(this.normalisedCode) && this.languageNameInput.trim().length > 0)
  }

  languageCodeChanged() {
    this.validation.clearErrors()
  }

  /** The code is checked when the user leaves the field (not while typing). */
  languageCodeBlurred() {
    this.validation.clearErrors()
    if (this.languageCode.trim().length > 0) {
      this.validateCode()
    }
  }

  private validateCode(): boolean {
    if (!this.codeFormatValid) {
      this.validation.invalid('languageCode', this.i18n.t('admin.translations.upload.languageCodeInvalid'))
      return false
    } else if (this.existingLanguages.includes(this.normalisedCode)) {
      this.validation.invalid('languageCode', this.i18n.t('admin.translations.upload.languageCodeExists'))
      return false
    }
    return true
  }

  /**
   * Look up the name of the language from its code in the language itself and in the default and available languages
   * (replacing the names entered so far for which a name is found).
   */
  searchName() {
    this.validation.clearErrors()
    if (this.validateCode()) {
      this.searchingName = true
      this.translationService.suggestLanguageName(this.normalisedCode).subscribe(result => {
        let found = false
        if (result.endonym) {
          this.languageNameInput = result.endonym
          found = true
        }
        const defaultLanguage = this.dataService.configuration.defaultLanguage
        const translations = { ...this.nameTranslations }
        Object.entries(result.names ?? {}).forEach(([code, name]) => {
          if (code == defaultLanguage) {
            this.defaultLanguageName = name
            found = true
          } else if (this.dataService.configuration.availableLanguages.includes(code)) {
            translations[code] = name
            found = true
          }
        })
        this.nameTranslations = translations
        if (!found) {
          this.popupService.info(this.i18n.t('admin.translations.upload.languageNameNotFound'))
        }
      }).add(() => {
        this.searchingName = false
      })
    }
  }

  languageNameChanged() {
    this.validation.clearErrors()
  }

  selectFile(file: FileData) {
    this.file = file
    this.validation.clearErrors()
  }

  /**
   * Upload the file (a language being added is also checked): its report is presented for confirmation unless there is
   * nothing to report, in which case it is applied directly.
   */
  apply() {
    if (this.canSubmit) {
      this.validation.clearErrors()
      if (this.language == undefined && !this.validateCode()) {
        return
      }
      this.applying = true
      this.translationService.saveOverride(this.targetLanguage, this.file!, true, this.newLanguageName, this.newLanguageNames).subscribe({
        next: result => {
          if (this.isErrorDescription(result)) {
            this.showError(result)
            this.applying = false
          } else if (!result.blocking && result.issues.length == 0) {
            this.save()
          } else {
            this.showResult(result)
            this.uploadStep = 'confirm'
            this.applying = false
          }
        },
        error: () => {
          this.applying = false
        }
      })
    }
  }

  /** Apply the file after its report was confirmed. */
  confirm() {
    if (this.result && !this.result.blocking && !this.applying) {
      this.applying = true
      this.save()
    }
  }

  private save() {
    this.translationService.saveOverride(this.targetLanguage, this.file!, false, this.newLanguageName, this.newLanguageNames).subscribe({
      next: result => {
        if (this.isErrorDescription(result)) {
          // The problem concerns a form field: return to the form.
          this.backToForm()
          this.showError(result)
          this.applying = false
        } else if (result.applied) {
          this.change = { language: this.targetLanguage, overview: result.overview }
          if (result.overview && !result.overview.builtIn) {
            applyLanguageNames(result.overview.language, result.overview.names)
          }
          this.popupService.success(this.i18n.t('admin.translations.applied'))
          this.modalInstance.close(this.change)
        } else {
          this.showResult(result)
          this.uploadStep = 'confirm'
          this.applying = false
        }
      },
      error: () => {
        this.applying = false
      }
    })
  }

  /** Highlight the form field the error concerns (or otherwise show the error). */
  private showError(error: ErrorDescription) {
    if (!this.validation.applyError(error)) {
      this.popupService.error(this.i18n.errorText(error) ?? '')
    }
  }

  /** The names of the language being added in languages other than itself. */
  private get newLanguageNames(): Record<string, string>|undefined {
    if (this.language != undefined) {
      return undefined
    }
    const names: Record<string, string> = { ...this.nameTranslations }
    names[this.dataService.configuration.defaultLanguage] = this.defaultLanguageName
    return names
  }

  private get newLanguageName(): string|undefined {
    return this.language == undefined ? this.languageNameInput.trim() : undefined
  }

  private showResult(result: TranslationValidationResult) {
    this.result = result
    this.resultVersion += 1
    const typePriority = { error: 3, warning: 2, info: 1 }
    this.resultItems = [...result.issues.map(issue => this.toAssertionReport(issue))].sort((a, b) =>
      typePriority[b.type] - typePriority[a.type] ||
      Number(b.value.location ?? 0) - Number(a.value.location ?? 0)
    )
  }

  /** A finding is described as "[Line X] [KEY] MESSAGE" (without the parts that do not apply). */
  private toAssertionReport(issue: TranslationIssue): AssertionReport {
    const parts: string[] = []
    if (issue.line != undefined) {
      parts.push(`[${this.i18n.t('admin.translations.issue.line', { line: issue.line })}]`)
    }
    if (issue.key != undefined) {
      parts.push(`[${issue.key}]`)
    }
    parts.push(this.i18n.t(`admin.translations.issue.${issue.kind}.${issue.code ?? 'message'}`, issue.params))
    return {
      type: issue.blocking ? 'error' : (issue.kind == 'redundant' ? 'info' : 'warning'),
      value: {
        description: parts.join(' ')
      }
    }
  }

  get hasWarnings(): boolean {
    return this.result != undefined && this.result.issues.some(issue => !issue.blocking && issue.kind != 'redundant')
  }

  close() {
    this.modalInstance.close(this.change)
  }

}
