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

import {Component, ElementRef, EventEmitter, Input, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {HttpResponse} from '@angular/common/http';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {ReportService} from 'src/app/services/report.service';
import {saveAs} from 'file-saver';
import {ConformanceOverviewCertificateSettings} from 'src/app/types/conformance-overview-certificate-settings';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {Observable} from 'rxjs';
import {ConformanceOverviewMessage} from 'src/app/pages/admin/user-management/community-reports/conformance-overview-message';
import {ConformanceService} from 'src/app/services/conformance.service';
import {LanguageService} from 'src/app/services/language.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from 'src/app/common/utils';

@Component({
    selector: 'app-conformance-overview-certificate-modal',
    templateUrl: './conformance-overview-certificate-modal.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceOverviewCertificateModalComponent extends BaseComponent {

  @Input() communityId!: number
  @Input() systemId!: number
  @Input() identifier?: number
  @Input() snapshotId?: number
  @Input() reportLevel!: 'all'|'domain'|'specification'|'group'
  @Input() settings?: ConformanceOverviewCertificateSettings
  @ViewChild("editorContainer") editorContainerRef?: ElementRef;

  message?: string
  messagePending = false
  messageLoaded = false
  exportPending = false
  choice = Constants.REPORT_OPTION_CHOICE.REPORT
  Constants = Constants
  maximised = false
  editorHeight = 300
  editorSizeEmitter = new EventEmitter<number>()

  constructor(
    public readonly dataService: DataService,
    private readonly modalInstance: NgbActiveModal,
    private readonly reportService: ReportService,
    private readonly conformanceService: ConformanceService,
    public readonly languageService: LanguageService
  ) {
    super()
    // Reports are by default produced in the language of the user interface.
    this.reportLanguage = this.i18n.language
  }

  reportLanguage: string

  expandModal(): void {
    this.modalInstance.update({
      modalDialogClass: "conformanceCertificatePreview"
    })
    this.maximised = true
    if (this.editorContainerRef) {
      const editorBottom = this.editorContainerRef.nativeElement.getBoundingClientRect().bottom
      const windowHeight = window.innerHeight
      this.editorSizeEmitter.emit(this.editorHeight + windowHeight - editorBottom - 45)
    }
  }

  choiceChanged() {
    if (this.choice == Constants.REPORT_OPTION_CHOICE.CERTIFICATE && (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) && this.settings) {
      if (!this.messageLoaded) {
        if (this.settings && this.settings.messages && this.settings.messages.length == 1) {
          const messageId = this.settings.messages[0].id!
          this.messagePending = true
          let domainId: number|undefined = undefined
          let groupId: number|undefined = undefined
          let specificationId: number|undefined = undefined
          if (this.reportLevel == 'domain') domainId = this.identifier
          else if (this.reportLevel == 'group') groupId = this.identifier
          else if (this.reportLevel == 'specification') specificationId = this.identifier
          this.conformanceService.getResolvedMessageForConformanceOverviewCertificate(this.communityId, messageId, this.systemId, domainId, groupId, specificationId, this.snapshotId, this.reportLanguage)
          .subscribe((data) => {
            if (data) {
              this.message = this.conformanceService.replaceBadgePlaceholdersInCertificateMessage(data)
            }
          }).add(() => {
            this.messagePending = false
            setTimeout(() => {
              this.messageLoaded = true
            }, 1)
          })
        } else {
          this.messageLoaded = true
        }
      }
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
    let domainId: number|undefined
    let groupId: number|undefined
    let specId: number|undefined
    if (this.reportLevel == 'domain') domainId = this.identifier
    if (this.reportLevel == 'group') groupId = this.identifier
    if (this.reportLevel == 'specification') specId = this.identifier
    let fallbackFileName: string
    let contentType: string
    let exportObservable: Observable<HttpResponse<ArrayBuffer>>
    if (this.choice == Constants.REPORT_OPTION_CHOICE.CERTIFICATE) {
      fallbackFileName = "conformance_overview_certificate.pdf"
      contentType = "application/pdf"
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        if (this.settings) {
          if (this.textProvided(this.message)) {
            const messageDefinition: ConformanceOverviewMessage = {
              level: this.reportLevel,
              message: this.message
            }
            if (this.reportLevel != 'all') messageDefinition.identifier = this.identifier
            this.settings.messages = [messageDefinition]
          } else {
            this.settings.messages = undefined
          }
        }
        exportObservable = this.reportService.exportConformanceOverviewCertificate(this.communityId, this.systemId, domainId, groupId, specId, this.settings, this.snapshotId, this.reportLanguage)
      } else {
        exportObservable = this.reportService.exportOwnConformanceOverviewCertificateReport(this.systemId, domainId, groupId, specId, this.snapshotId, this.reportLanguage)
      }
    } else {
        fallbackFileName = "conformance_overview_report.pdf"
        contentType = "application/pdf"
        exportObservable = this.reportService.exportConformanceOverviewReport(this.systemId, domainId, groupId, specId, this.snapshotId, this.reportLanguage)
    }
    exportObservable.subscribe((response) => {
      const blobData = new Blob([response.body as ArrayBuffer], {type: contentType});
      saveAs(blobData, Utils.fileNameFromContentDisposition(response, fallbackFileName));
      this.modalInstance.dismiss()
    }).add(() => {
      this.exportPending = false
    })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

}
