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

import {Component, ElementRef, EventEmitter, Input, OnInit, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {HttpResponse} from '@angular/common/http';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {ReportService} from 'src/app/services/report.service';
import {ConformanceCertificateSettings} from 'src/app/types/conformance-certificate-settings';
import {saveAs} from 'file-saver';
import {Observable} from 'rxjs';
import {ConformanceService} from 'src/app/services/conformance.service';
import {LanguageService} from 'src/app/services/language.service';
import {I18nService} from 'src/app/services/i18n.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from 'src/app/common/utils';

@Component({
  selector: 'app-conformance-certificate-modal',
  templateUrl: './conformance-certificate-modal.component.html',
  styleUrls: ['./conformance-certificate-modal.component.less'],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class ConformanceCertificateModalComponent implements OnInit {

  @Input() communityId!: number
  @Input() actorId!: number
  @Input() systemId!: number
  @Input() snapshotId?: number
  @Input() format!: 'xml'|'pdf'
  @Input() settings?: ConformanceCertificateSettings
  @Input() certificateEnabled!: boolean
  @Input() testCaseCount?: number
  @ViewChild("editorContainer") editorContainerRef?: ElementRef;
  @ViewChild("reportOption") reportOptionRef?: ElementRef;
  @ViewChild("certificateOption") certificateOptionRef?: ElementRef;

  exportPending = false
  messagePending = false
  messageLoaded = false
  statementReportDisabled = false
  previousChoice = Constants.REPORT_OPTION_CHOICE.REPORT
  choice = Constants.REPORT_OPTION_CHOICE.REPORT
  Constants = Constants
  maximised = false
  editorHeight = 300
  editorSizeEmitter = new EventEmitter<number>()

  reportLanguage: string

  constructor(
    private readonly dataService: DataService,
    private readonly modalInstance: NgbActiveModal,
    private readonly reportService: ReportService,
    private readonly conformanceService: ConformanceService,
    public readonly languageService: LanguageService,
    i18n: I18nService
  ) {
    // Reports are by default produced in the language of the user interface.
    this.reportLanguage = i18n.language
  }

  ngOnInit(): void {
    this.statementReportDisabled = this.testCaseCount != undefined && this.testCaseCount > this.dataService.configuration.conformanceStatementReportMaxTestCases
  }

  expandModal(): void {
    this.modalInstance.update({
      modalDialogClass: 'conformanceCertificatePreview',
    })
    this.maximised = true
    if (this.editorContainerRef) {
      const editorBottom = this.editorContainerRef.nativeElement.getBoundingClientRect().bottom
      const windowHeight = window.innerHeight
      this.editorSizeEmitter.emit(this.editorHeight + windowHeight - editorBottom - 45)
    }
  }

  private handleCertificateOption() {
    if (this.settings) {
      if (!this.messageLoaded) {
        this.messagePending = true
        this.conformanceService.getResolvedMessageForConformanceStatementCertificate(this.communityId, this.systemId, this.actorId, this.snapshotId, this.reportLanguage)
          .subscribe((data) => {
            if (data) {
              this.settings!.message = this.conformanceService.replaceBadgePlaceholdersInCertificateMessage(data)
            }
          }).add(() => {
          this.messagePending = false
          setTimeout(() => {
            this.messageLoaded = true
          }, 1)
        })
      }
    }
  }

  choiceChanged(event?: Event) {
    if (this.choice == Constants.REPORT_OPTION_CHOICE.CERTIFICATE) {
      this.handleCertificateOption()
      this.previousChoice = this.choice
    } else if (this.choice == Constants.REPORT_OPTION_CHOICE.DETAILED_REPORT && this.statementReportDisabled) {
      // We want to skip this option
      setTimeout(() => {
        (event?.target as HTMLElement).blur();
        if (this.previousChoice == Constants.REPORT_OPTION_CHOICE.REPORT) {
          if (this.format == 'pdf' && this.certificateEnabled) {
            this.choice = Constants.REPORT_OPTION_CHOICE.CERTIFICATE
            if (this.certificateOptionRef) {
              this.certificateOptionRef.nativeElement.focus()
            }
            this.handleCertificateOption()
          } else {
            this.choice = Constants.REPORT_OPTION_CHOICE.REPORT
            if (this.reportOptionRef) {
              this.reportOptionRef.nativeElement.focus()
            }
          }
          this.previousChoice = this.choice
        } else if (this.previousChoice == Constants.REPORT_OPTION_CHOICE.CERTIFICATE) {
          this.choice = Constants.REPORT_OPTION_CHOICE.REPORT
          this.previousChoice = this.choice
          if (this.reportOptionRef) {
            this.reportOptionRef.nativeElement.focus()
          }
        }
      }, 1)
    } else {
      this.previousChoice = this.choice
    }
  }

  certificateChoicesVisible() {
    if (this.settings?.includeTitle) {
      this.dataService.focus('title')
    }
  }

  includeTitleChanged() {
    if (this.settings?.includeTitle) {
      this.dataService.focus('title')
    }
  }

  generate() {
    this.exportPending = true
    let fallbackFileName: string
    let contentType: string
    let exportObservable: Observable<HttpResponse<ArrayBuffer>>
    if (this.choice == Constants.REPORT_OPTION_CHOICE.CERTIFICATE) {
      fallbackFileName = "conformance_certificate.pdf"
      contentType = "application/pdf"
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        exportObservable = this.reportService.exportConformanceCertificate(this.communityId, this.actorId, this.systemId, this.settings, this.snapshotId, this.reportLanguage)
      } else {
        exportObservable = this.reportService.exportOwnConformanceCertificateReport(this.actorId, this.systemId, this.snapshotId, this.reportLanguage)
      }
    } else {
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
