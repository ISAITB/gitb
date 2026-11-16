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
import {CommunityXmlReportFormComponent} from '../community-xml-report-form/community-xml-report-form.component';
import {ReportService} from 'src/app/services/report.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {PreviewConfig} from '../community-xml-report-form/preview-config';
import {DataService} from 'src/app/services/data.service';
import {ErrorService} from 'src/app/services/error.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-conformance-overview-report-form',
    templateUrl: './../community-xml-report-form/community-xml-report-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceOverviewReportFormComponent extends CommunityXmlReportFormComponent {

  constructor(
    conformanceService: ConformanceService,
    reportService: ReportService,
    popupService: PopupService,
    modalService: NgbModal,
    confirmationDialogService: ConfirmationDialogService,
    private readonly dataService: DataService,
    errorService: ErrorService
  ) { super(conformanceService, reportService, popupService, modalService, confirmationDialogService, errorService) }

  getPreviewConfig(): PreviewConfig {
    return {
      baseIdValue: "conformanceOverviewReport",
      previewFileNamePdf: "conformance_overview.pdf",
      supportsOptionalTests: true,
      previewFileNameXml: "conformance_overview.xml",
      previewTitleXml: this.i18n.t('admin.reports.overviewReportPreviewTitle'),
      reportType: this.Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT,
      previewOptions: [
        [
          { label: this.i18n.t('admin.reports.xmlReportAggregateLevel'), isXml: true, data: { level: "all" } },
          { label: this.i18n.t('admin.reports.xmlReportDomainLevel'), isXml: true, data: { level: "domain" } },
          { label: this.i18n.t('admin.reports.xmlReportGroupLevel'), isXml: true, data: { level: "group" } },
          { label: this.i18n.t('admin.reports.xmlReportSpecificationLevel'), isXml: true, data: { level: "specification" } }
        ],
        [
          { label: this.i18n.t('admin.reports.pdfReportAggregateLevel'), isXml: false, data: { level: "all" } },
          { label: this.i18n.t('admin.reports.pdfReportDomainLevel'), isXml: false, data: { level: "domain" } },
          { label: this.i18n.t('admin.reports.pdfReportGroupLevel'), isXml: false, data: { level: "group" } },
          { label: this.i18n.t('admin.reports.pdfReportSpecificationLevel'), isXml: false, data: { level: "specification" } }
        ]
      ]
    }
  }

}
