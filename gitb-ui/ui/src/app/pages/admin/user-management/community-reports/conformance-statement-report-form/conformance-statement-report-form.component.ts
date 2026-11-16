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

import {Component, ChangeDetectionStrategy} from '@angular/core';
import {ReportService} from 'src/app/services/report.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {CommunityXmlReportFormComponent} from '../community-xml-report-form/community-xml-report-form.component';
import {ConformanceService} from 'src/app/services/conformance.service';
import {PreviewConfig} from '../community-xml-report-form/preview-config';
import {ErrorService} from 'src/app/services/error.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-conformance-statement-report-form',
    templateUrl: './../community-xml-report-form/community-xml-report-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceStatementReportFormComponent extends CommunityXmlReportFormComponent {

  constructor(
    conformanceService: ConformanceService,
    reportService: ReportService,
    popupService: PopupService,
    modalService: NgbModal,
    confirmationDialogService: ConfirmationDialogService,
    errorService: ErrorService
  ) { super(conformanceService, reportService, popupService, modalService, confirmationDialogService, errorService) }

  getPreviewConfig(): PreviewConfig {
    return {
      baseIdValue: "conformanceStatementReport",
      previewFileNamePdf: "conformance_report.pdf",
      supportsOptionalTests: true,
      previewFileNameXml: "conformance_report.xml",
      previewTitleXml: this.i18n.t('admin.reports.statementReportPreviewTitle'),
      reportType: this.Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT,
      previewOptions: [
        [
          { label: this.i18n.t('admin.reports.xmlReport'), isXml: true },
          { label: this.i18n.t('admin.reports.xmlReportWithTestCaseDetails'), isXml: true, data: { tests: "true" } }
        ],
        [
          { label: this.i18n.t('admin.reports.pdfReport'), isXml: false },
          { label: this.i18n.t('admin.reports.pdfReportWithTestCaseDetails'), isXml: false, data: { tests: "true" } }
        ]
      ]
    }
  }

}
