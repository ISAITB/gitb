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

import {ChangeDetectionStrategy, Component, ElementRef, Input, OnInit, ViewChild} from '@angular/core';
import {HttpResponse} from '@angular/common/http';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {saveAs} from 'file-saver';
import {Observable} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {Utils} from 'src/app/common/utils';
import {DataService} from 'src/app/services/data.service';
import {I18nService} from 'src/app/services/i18n.service';
import {ReportService} from 'src/app/services/report.service';

/**
 * Modal to select the type of conformance statement report to generate (with or without test case results) in PDF or
 * XML format. Certificates are generated separately.
 */
@Component({
  selector: 'app-conformance-statement-report-modal',
  templateUrl: './conformance-statement-report-modal.component.html',
  styleUrls: ['./conformance-statement-report-modal.component.less'],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class ConformanceStatementReportModalComponent implements OnInit {

  @Input() communityId!: number
  @Input() actorId!: number
  @Input() systemId!: number
  @Input() snapshotId?: number
  @Input() format!: 'xml'|'pdf'
  @Input() testCaseCount?: number
  @ViewChild("reportOption") reportOptionRef?: ElementRef

  exportPending = false
  statementReportDisabled = false
  choice = Constants.REPORT_OPTION_CHOICE.REPORT
  Constants = Constants

  // Reports are by default produced in the language of the user interface.
  private readonly reportLanguage: string

  constructor(
    private readonly dataService: DataService,
    private readonly modalInstance: NgbActiveModal,
    private readonly reportService: ReportService,
    i18n: I18nService
  ) {
    this.reportLanguage = i18n.language
  }

  ngOnInit(): void {
    this.statementReportDisabled = this.testCaseCount != undefined && this.testCaseCount > this.dataService.configuration.conformanceStatementReportMaxTestCases
  }

  choiceChanged(event?: Event) {
    if (this.choice == Constants.REPORT_OPTION_CHOICE.DETAILED_REPORT && this.statementReportDisabled) {
      // We want to skip this option
      setTimeout(() => {
        (event?.target as HTMLElement | undefined)?.blur()
        this.choice = Constants.REPORT_OPTION_CHOICE.REPORT
        this.reportOptionRef?.nativeElement.focus()
      }, 1)
    }
  }

  generate() {
    this.exportPending = true
    let fallbackFileName: string
    let contentType: string
    let exportObservable: Observable<HttpResponse<ArrayBuffer>>
    const includeDetails = this.choice == Constants.REPORT_OPTION_CHOICE.DETAILED_REPORT && !this.statementReportDisabled
    if (this.format == 'pdf') {
      contentType = "application/pdf"
      fallbackFileName = "conformance_report.pdf"
      exportObservable = this.reportService.exportConformanceStatementReport(this.actorId, this.systemId, includeDetails, this.snapshotId, this.reportLanguage)
    } else {
      contentType = "application/xml"
      fallbackFileName = "conformance_report.xml"
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        exportObservable = this.reportService.exportConformanceStatementReportInXML(this.actorId, this.systemId, this.communityId, includeDetails, this.snapshotId)
      } else {
        exportObservable = this.reportService.exportOwnConformanceStatementReportInXML(this.actorId, this.systemId, includeDetails, this.snapshotId)
      }
    }
    exportObservable.subscribe((response) => {
      const blobData = new Blob([response.body as ArrayBuffer], {type: contentType})
      saveAs(blobData, Utils.fileNameFromContentDisposition(response, fallbackFileName))
      this.modalInstance.dismiss()
    }).add(() => {
      this.exportPending = false
    })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

}
