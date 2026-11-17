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

import {AfterViewInit, Component, ElementRef, EventEmitter, Input, OnInit, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {ReportService} from 'src/app/services/report.service';
import {saveAs} from 'file-saver';
import {ConformanceOverviewCertificateSettings} from 'src/app/types/conformance-overview-certificate-settings';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {ConformanceOverviewMessage} from 'src/app/pages/admin/user-management/community-reports/conformance-overview-message';
import {ConformanceService} from 'src/app/services/conformance.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from 'src/app/common/utils';

/**
 * Modal for administrators to generate a conformance overview certificate, optionally overriding the certificate
 * settings and selecting the language to generate it in. All data needed is loaded before the modal is opened.
 */
@Component({
    selector: 'app-conformance-overview-certificate-modal',
    templateUrl: './conformance-overview-certificate-modal.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceOverviewCertificateModalComponent extends BaseComponent implements OnInit, AfterViewInit {

  @Input() communityId!: number
  @Input() systemId!: number
  @Input() identifier?: number
  @Input() snapshotId?: number
  @Input() reportLevel!: 'all'|'domain'|'specification'|'group'
  /** The settings to override (not set if the certificate is produced by a custom service). */
  @Input() settings?: ConformanceOverviewCertificateSettings
  /** The message (with resolved placeholders) that applies to the report level, if there is one to override. */
  @Input() message?: string
  /** The codes of the languages the certificate can be generated in. */
  @Input() languages: string[] = []
  /** The code of the language selected initially (the one in which the settings were loaded). */
  @Input() language!: string
  @ViewChild("editorContainer") editorContainerRef?: ElementRef;

  languagePending = false
  exportPending = false
  Constants = Constants
  maximised = false
  editorHeight = 300
  editorSizeEmitter = new EventEmitter<number>()
  // The message section is displayed immediately when the modal opens, and animated only when toggled by the user.
  animateCollapse = false
  reportLanguage!: string

  constructor(
    public readonly dataService: DataService,
    private readonly modalInstance: NgbActiveModal,
    private readonly reportService: ReportService,
    private readonly conformanceService: ConformanceService
  ) {
    super()
  }

  ngOnInit(): void {
    this.reportLanguage = this.language
  }

  ngAfterViewInit(): void {
    setTimeout(() => {
      this.animateCollapse = true
    })
  }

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

  /**
   * The title and message are texts that depend on the language, so they are reloaded (replacing any changes made to
   * them). The remaining options are kept as set by the user.
   */
  languageChanged(language: string) {
    this.reportLanguage = language
    if (this.settings) {
      this.languagePending = true
      this.conformanceService.getConformanceOverviewCertificateSettingsWithResolvedMessage(this.communityId, this.systemId, this.reportLevel, this.identifier, this.snapshotId, language)
        .subscribe((data) => {
          if (data && this.settings) {
            this.settings.title = data.settings.title
            this.settings.messages = data.settings.messages
            this.message = data.message
          }
        }).add(() => {
          this.languagePending = false
        })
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
    this.reportService.exportConformanceOverviewCertificate(this.communityId, this.systemId, domainId, groupId, specId, this.settings, this.snapshotId, this.reportLanguage)
      .subscribe((response) => {
        const blobData = new Blob([response.body as ArrayBuffer], {type: "application/pdf"});
        saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_overview_certificate.pdf"));
        this.modalInstance.dismiss()
      }).add(() => {
        this.exportPending = false
      })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

}
