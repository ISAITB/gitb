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

import {Component, ElementRef, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {BaseReportSettingsFormComponent} from '../base-report-settings-form.component';
import {ReportService} from 'src/app/services/report.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {map, Observable, of, share} from 'rxjs';
import {CodeEditorModalComponent} from 'src/app/components/code-editor-modal/code-editor-modal.component';
import {ConformanceService} from 'src/app/services/conformance.service';
import {PreviewOption} from './preview-option';
import {PreviewConfig} from './preview-config';
import {ErrorService} from 'src/app/services/error.service';
import {Constants} from '../../../../../common/constants';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from '../../../../../common/utils';

@Component({
    template: '',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export abstract class CommunityXmlReportFormComponent extends BaseReportSettingsFormComponent {

  @ViewChild("serviceField") serviceField?: ElementRef;

  config!: PreviewConfig

  idValueSign!: string
  idValueStylesheet!: string
  idValueCustomPdf!: string
  idValueCustomPdfWithCustomXml!: string
  idValueCustomiseFileName!: string
  idValueOptionalTests!: string

  useStylesheet = false

  updatePending = false
  previewPending = false
  animated = false

  constructor(
    conformanceService: ConformanceService,
    reportService: ReportService,
    private readonly popupService: PopupService,
    modalService: NgbModal,
    private readonly confirmationDialogService: ConfirmationDialogService,
    errorService: ErrorService
  ) { super(conformanceService, modalService, reportService, errorService) }

  ngOnInit(): void {
    super.ngOnInit()
    this.config = this.getPreviewConfig()
    this.idValueSign = this.config.baseIdValue + 'Sign'
    this.idValueCustomPdf = this.config.baseIdValue + 'UseCustomPdf'
    this.idValueStylesheet = this.config.baseIdValue + 'UseStylesheet'
    this.idValueCustomPdfWithCustomXml = this.config.baseIdValue + 'UseCustomOdfWithCustomXml'
    this.idValueCustomiseFileName = this.config.baseIdValue + 'CustomiseFileName'
    this.idValueOptionalTests = this.config.baseIdValue + 'IncludeOptionalTests'
  }

  loadData(): Observable<any> {
    return this.reportService.loadReportSettings(this.communityId, this.config.reportType)
    .pipe(
      map((result) => {
        this.reportSettings = result
        if (result.stylesheetExists) {
          this.useStylesheet = true
          this.stylesheetNameToShow = 'stylesheet.xslt'
        }
        this.initialiseFileNameCustomisation()
      }), share()
    )
  }

  updateEnabled() {
    return this.reportSettings && (!this.useStylesheet || this.reportSettings.stylesheetExists) && (!this.reportSettings.customPdfs || this.textProvided(this.reportSettings.customPdfService)) && this.fileNameExpressionOk()
  }

  handleExpanded(): void {
    this.animated = true
    if (this.reportSettings && this.reportSettings.customPdfs) {
      this.focusServiceField()
    }
  }

  serviceBlockExpanded() {
    this.focusServiceField()
  }

  update() {
    if (this.reportSettings) {
      let updateObservable: Observable<boolean>
      if (this.reportSettings.stylesheetExists && !this.useStylesheet) {
        // Delete stylesheet
        updateObservable = this.confirmationDialogService.confirmDangerous(this.i18n.t('admin.reports.deleteStylesheetTitle'), this.i18n.t('admin.reports.deleteStylesheetMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
      } else {
        updateObservable = of(true)
      }
      updateObservable.subscribe((proceed) => {
        if (proceed) {
          this.prepareFileNameExpressionForSave()
          this.updatePending = true
          this.reportService.updateReportSettings(this.communityId, this.config.reportType, this.useStylesheet, this.uploadedStylesheet, this.reportSettings!)
          .subscribe(() => {
            if (!this.useStylesheet) {
              this.stylesheetNameToShow = undefined
              this.uploadedStylesheet = undefined
              this.reportSettings!.stylesheetExists = false
              this.resetStylesheet.emit()
            }
            this.popupService.success(this.i18n.t('admin.reports.settingsUpdated'))
          }).add(() => {
            this.updatePending = false
          })
        }
      })
    }
  }

  preview(option: PreviewOption) {
    if (option.isXml) {
      this.previewPending = true
      this.reportService.exportDemoReportXml(this.communityId, this.config.reportType, this.useStylesheet, this.uploadedStylesheet, option.data, this.reportSettings?.fileNameExpression)
      .subscribe((response) => {
        const modal = this.modalService.open(CodeEditorModalComponent, { size: 'lg' })
        const modalInstance = modal.componentInstance as CodeEditorModalComponent
        modalInstance.documentName = this.config.previewTitleXml
        modalInstance.editorOptions = {
          value: response.body ?? '',
          readOnly: true,
          lineNumbers: true,
          mode: 'application/xml',
          download: {
            fileName: Utils.fileNameFromContentDisposition(response, this.config.previewFileNameXml),
            mimeType: 'application/xml'
          }
        }
      }).add(() => {
        this.previewPending = false
      })
    } else {
      this.previewPending = true
      this.reportService.exportDemoReportPdf(this.communityId, this.config.reportType, this.reportSettings!, this.useStylesheet, this.uploadedStylesheet, option.data)
      .subscribe((response) => {
        this.handlePdfPreviewResult(response, this.config.previewFileNamePdf)
      }).add(() => {
        this.previewPending = false
      })
    }
  }

  abstract getPreviewConfig(): PreviewConfig

}
