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

import {Component, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {TranslatableInputComponent} from 'src/app/components/translatable-input/translatable-input.component';
import {BaseReportSettingsFormComponent} from './base-report-settings-form.component';
import {ConformanceService} from 'src/app/services/conformance.service';
import {CertificateSettings} from 'src/app/types/certificate-settings';
import {PlaceholderInfo} from 'src/app/components/placeholder-selector/placeholder-info';
import {forkJoin, mergeMap, Observable, of} from 'rxjs';
import {PopupService} from 'src/app/services/popup.service';
import {ReportService} from 'src/app/services/report.service';
import {HttpResponse} from '@angular/common/http';
import {ErrorService} from 'src/app/services/error.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    template: '',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export abstract class BaseCertificateSettingsFormComponent<T extends CertificateSettings> extends BaseReportSettingsFormComponent {

  @ViewChild("titleField") titleField?: TranslatableInputComponent;

  settings: Partial<T>|undefined
  placeholders: PlaceholderInfo[] = []
  updatePending = false
  exportPending = false
  reportType!: number

  constructor(
    conformanceService: ConformanceService,
    modalService: NgbModal,
    private readonly popupService: PopupService,
    reportService: ReportService,
    errorService: ErrorService
  ) { super(conformanceService, modalService, reportService, errorService) }

  /** The default certificate is signed by its "Signature" option, one produced by an external service by "Add signature". */
  protected override signingEnabled(): boolean {
    return this.delegatedToService() ? this.reportSettings?.signPdfs == true : this.settings?.includeSignature == true
  }

  previewEnabled() {
    return (this.reportSettings?.customPdfs == false || (this.textProvided(this.reportSettings?.customPdfService) && (!this.reportSettings?.customPdfsWithCustomXml || this.reportSettings?.stylesheetExists))) && this.fileNameExpressionOk()
  }

  reportConfigurationTypeChanged() {
    this.focusFirstTextField()
  }

  protected focusFirstTextField() {
    if (this.reportSettings?.customPdfs && this.serviceField) {
      this.focusServiceField()
    } else if (this.settings?.includeTitle && this.titleField) {
      this.focusTitleField()
    }
  }

  protected focusTitleField() {
    setTimeout(() => {
      this.titleField?.focus()
    }, 1)
  }

  loadData(): Observable<any> {
    this.placeholders = this.getPlaceholders()
    this.reportType = this.getReportType()
    if (this.settings == undefined) {
      const loadCertificateSettings = this.getSettings()
      const loadReportSettings = this.reportService.loadReportSettings(this.communityId, this.reportType)
      return forkJoin([loadCertificateSettings, loadReportSettings]).pipe(
        mergeMap((data) => {
          if (data[0]) {
            this.settings = data[0]
          } else {
            this.settings = {}
          }
          if (data[1]) {
            this.reportSettings = data[1]
            if (this.reportSettings.stylesheetExists) {
              this.stylesheetNameToShow = 'stylesheet.xslt'
            }
            this.initialiseFileNameCustomisation()
          }
          return this.loadAdditionalData()
        })
      )
    } else {
      return of(true)
    }
  }

  preview(type?: string) {
    this.exportPending = true
    this.exportDemoReport(type)
    .subscribe((response) => {
      this.handlePdfPreviewResult(response, "conformance_certificate.pdf")
    }).add(() => {
      this.exportPending = false
    })
  }

  update() {
    this.prepareFileNameExpressionForSave()
    this.updatePending = true
    this.updateSettings()
    .subscribe(() => {
       this.rememberSavedSigning()
       this.popupService.success(this.i18n.t('admin.reports.certificateSettingsUpdated'))
    }).add(() => {
      this.updatePending = false
    })
  }

  includeTitleChanged() {
    if (this.settings!.includeTitle) {
      this.focusTitleField()
    }
  }

  /** The translations of a field of the settings (e.g. the title). */
  translationsOf(field: string): Record<string, string> {
    return this.settings?.translations?.[field] ?? {}
  }

  setTranslations(field: string, translations: Record<string, string>) {
    if (this.settings) {
      this.settings.translations = { ...(this.settings.translations ?? {}), [field]: translations }
    }
  }

  loadAdditionalData(): Observable<any> {
    return of(true)
  }

  abstract exportDemoReport(type?: string): Observable<HttpResponse<ArrayBuffer>>
  abstract getSettings(): Observable<T|undefined>
  abstract updateSettings(): Observable<any>
  abstract getPlaceholders(): PlaceholderInfo[]
  abstract getReportType(): number

}
