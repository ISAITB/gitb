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

import {Component, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ReportService} from 'src/app/services/report.service';
import {TestService} from 'src/app/services/test.service';
import {AnyContent} from '../../any-content';
import {ReportSupport} from '../report-support';
import {StepReport} from '../step-report';
import {saveAs} from 'file-saver';
import {HtmlService} from 'src/app/services/html.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-any-content-view',
    templateUrl: './any-content-view.component.html',
    styleUrls: ['./any-content-view.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class AnyContentViewComponent extends ReportSupport implements OnInit {

  @Input() context!: AnyContent
  @Input() fileNameDownload?: string
  @Input() report?: StepReport
  @Input() sessionId?: string
  @Input() noBorder = false
  @Input() noMargin = false
  @Input() root = true
  @Input() forceDisplay = false
  @Input() preserveName = true
  @Input() showControls = true
  @Input() level?: string = 'NONE'

  Constants = Constants

  name?: string
  value?: string
  showValueInline = true
  downloadPending = false
  openPending = false
  withItems = false
  withName = false
  withValue = false
  hoveringTitle = false
  breakNameText = true
  breakValueText = true
  collapsed = true
  escapeValue = true
  loadingValue = false

  constructor(
    private readonly testService: TestService,
    reportService: ReportService,
    dataService: DataService,
    modalService: NgbModal,
    private readonly popupService: PopupService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    htmlService: HtmlService
  ) { super(modalService, reportService, htmlService, dataService) }

  ngOnInit(): void {
    if (this.context.metadata) {
      this.context.metadata.split(';').forEach(token => {
        const tokenParts = token.trim().split('=')
        const tokenKey = tokenParts[0].trim()
        const tokenValue = tokenParts[1].trim()
        if (tokenKey === 'level') this.level = tokenValue
        else if (tokenKey === 'showControls' && tokenValue === 'false') this.showControls = false
        else if (tokenKey === 'forceDisplay' && tokenValue === 'true') this.forceDisplay = true
        else if (tokenKey === 'sanitized' && tokenValue === 'true') this.escapeValue = false
      })
    }
    this.name = this.context.name
    if (this.textProvided(this.context.valueToUse)) {
      this.value = this.context.valueToUse
      this.withValue = true
    }
    this.withName = this.textProvided(this.name)
    this.withItems = this.context?.item != undefined
    if (this.root) {
      this.collapsed = false
    } else {
      if (this.withItems && !this.withName && !this.withValue) {
        this.name = ""
        this.withName = true
      }
    }
    if (!this.withItems && this.withName && !this.withValue && !this.preserveName) {
      this.value = this.name
      this.name = undefined
      this.withName = false
      this.withValue = true
    }
    this.showValueInline = this.withValue
      && (!this.isFileReference(this.context) && (this.value!.length <= 100 || this.forceDisplay))
      && !(this.context.embeddingMethod == 'BASE64' && this.textProvided(this.context.valueToUse))
    if (this.showValueInline) {
      this.breakValueText = this.value!.indexOf(" ") < 0
    } else if (this.withValue && this.forceDisplay && this.sessionId && this.isFileReference(this.context) && this.context.embeddingMethod != 'BASE64') {
      this.loadReferencedValue(this.sessionId)
    }
    this.breakNameText = this.name != undefined && this.name.indexOf(" ") < 0
  }

  private loadReferencedValue(sessionId: string) {
    // Large values are replaced by file references. If their display is forced we need to load their content.
    this.loadingValue = true
    this.downloadFileReference(sessionId, this.context, false)
    .subscribe((data) => {
      this.value = new TextDecoder('utf-8').decode(data.dataAsBytes)
      this.breakValueText = this.value.indexOf(" ") < 0
      this.showValueInline = true
    }).add(() => {
      this.loadingValue = false
    })
  }

  open(lineNumber?: number) {
    try {
      this.openPending = true
      this.commonOpen(this.context, this.sessionId!, this.report?.reports?.assertionReports, lineNumber)
      .subscribe(() => {
        this.openPending = false
      })
    } catch (e) {
      this.openPending = false
      this.confirmationDialogService.confirmed(this.i18n.t('diagram.content.unableToOpenTitle'), this.i18n.t('diagram.content.unableToOpenMessage'), this.i18n.t('common.button.download'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DOWNLOAD)
      .subscribe(() => {
        this.download()
      })
    }
  }

  private toBlob(mimeType: string) {
    let valueToUse = this.context.valueToUse??this.context.valueToUse
    let bb: Blob
    if (this.context!.embeddingMethod == 'BASE64' || (this.dataService.isImageType(mimeType) && !this.dataService.isMarkup(valueToUse!))) {
      bb = this.dataService.b64toBlob(valueToUse!, mimeType)
    } else {
      bb = new Blob([valueToUse!], {type: mimeType})
    }
    return bb
  }

  download() {
    if (this.isFileReference(this.context) && this.sessionId) {
      this.downloadPending = true
      this.downloadFileReference(this.sessionId, this.context, false)
      .subscribe((data) => {
        if (data.dataAsBytes) {
          const bb = new Blob([data.dataAsBytes], {type: data.mimeType})
          if (this.fileNameDownload != undefined) {
            saveAs(bb, this.fileNameDownload)
          } else {
            saveAs(bb, 'file'+this.extension(data.mimeType))
          }
        }
      }).add(() => {
        this.downloadPending = false
      })
    } else {
      if (this.context.mimeType == undefined) {
        this.downloadPending = true
        this.testService.getBinaryMetadata(this.context.value!, (this.context.embeddingMethod == 'BASE64'))
        .subscribe((info) => {
          const bb = this.toBlob(info.mimeType)
          if (this.fileNameDownload != undefined) {
            saveAs(bb, this.fileNameDownload)
          } else {
            saveAs(bb, 'file'+info.extension)
          }
        }).add(() => {
          this.downloadPending = false
        })
      } else {
        const bb = this.toBlob(this.context.mimeType)
        if (this.fileNameDownload != undefined) {
          saveAs(bb, this.fileNameDownload)
        } else {
          saveAs(bb, 'file'+this.extension(this.context.mimeType))
        }
      }
    }
  }

  copy() {
    this.dataService.copyToClipboard(this.value).subscribe(() => {
      this.popupService.success(this.i18n.t('common.valueCopied'))
    })
  }

  private extension(mimeType: string|undefined) {
    let extension = this.dataService.extensionFromMimeType(mimeType)
    if (extension == undefined) {
      if (this.context.embeddingMethod == 'BASE64') {
        extension = '.bin'
      } else {
        extension = '.txt'
      }
    }
    return extension
  }

  containerClicked() {
    if (!this.root) {
      this.collapsed = !this.collapsed
    }
  }

  hoverUpdate(hovering: boolean) {
    this.hoveringTitle = hovering
  }
}
