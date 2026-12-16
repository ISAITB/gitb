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

import {Component, Input, OnDestroy, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {EditorOptions} from 'src/app/components/code-editor-modal/code-editor-options';
import {TriggerService} from 'src/app/services/trigger.service';
import {Subscription} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from '../../../../base-component.component';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {formatterTypeFor, prettyPrint} from 'src/app/components/code-editor/code-formatter';

@Component({
    selector: 'app-test-trigger-modal',
    templateUrl: './test-trigger-modal.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestTriggerModalComponent extends BaseComponent implements OnInit, OnDestroy {

  @Input() request!: string
  @Input() communityId!: number
  @Input() url: string|undefined
  @Input() serviceType!: number
  initialRequest!: string
  callSubscription?: Subscription
  editorOptionsRequest!: EditorOptions
  editorOptionsResponse!: EditorOptions
  editorOptionsResponseError!: EditorOptions
  actionPending = false
  editStep = true
  responseSuccess = false
  response?: string
  originalResponse?: string
  prettyPrintedResponse = false

  constructor(
    private readonly modalRef: NgbActiveModal,
    public readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly triggerService: TriggerService
  ) { super() }

  ngOnInit(): void {
    if (this.serviceType == Constants.TRIGGER_SERVICE_TYPE.JSON || this.serviceType == Constants.TRIGGER_SERVICE_TYPE.GITB_REST) {
      this.request = this.dataService.prettifyJSON(this.request)
    }
    this.initialRequest = this.request
    this.editorOptionsRequest = {
      readOnly: false,
      lineNumbers: true,
      mode: ((this.serviceType == Constants.TRIGGER_SERVICE_TYPE.GITB)? 'application/xml' : 'application/json')
    }
    this.editorOptionsResponse = {
      readOnly: true,
      lineNumbers: true,
      mode: ((this.serviceType == Constants.TRIGGER_SERVICE_TYPE.GITB)? 'application/xml' : 'application/json')
    }
    this.editorOptionsResponseError = {
      readOnly: true,
      lineNumbers: true,
      mode: 'text/plain'
    }
  }

  callService() {
    if (this.editStep && this.url) {
      this.actionPending = true
      this.callSubscription = this.triggerService.test(this.url, this.serviceType, this.request, this.communityId)
        .subscribe((data) => {
          if (data?.texts?.length) {
            if (data.success) {
              this.responseSuccess = true
              if (this.serviceType == Constants.TRIGGER_SERVICE_TYPE.JSON || this.serviceType == Constants.TRIGGER_SERVICE_TYPE.GITB_REST) {
                let valueToShow = ''
                if (data.texts && data.texts.length > 0) {
                  valueToShow = data.texts[0]
                  try {
                    valueToShow = this.dataService.prettifyJSON(valueToShow)
                  } catch (e) {
                    console.warn('Response reported as JSON but could not be parsed')
                    valueToShow = data.texts[0]
                  }
                }
                this.response = valueToShow
              } else {
                this.response = data.texts[0]
              }
            } else {
              this.responseSuccess = false
              this.response = this.dataService.errorArrayToString(data.texts)
            }
            this.prettyPrintedResponse = false
            this.originalResponse = undefined
            this.editStep = false
          }
        })
      this.callSubscription.add(() => {
        this.actionPending = false
      })
    }
  }

  reset() {
    this.request = this.initialRequest
  }

  get canPrettyPrint(): boolean {
    if (this.editStep) {
      return formatterTypeFor(this.editorOptionsRequest?.mode) != undefined && this.request != undefined && this.request.trim().length > 0
    } else {
      return this.responseSuccess && formatterTypeFor(this.editorOptionsResponse?.mode) != undefined && this.response != undefined && this.response.trim().length > 0
    }
  }

  togglePrettyPrint() {
    if (this.editStep) {
      // The request is editable so it is formatted once (use "Reset sample payload" to restore the initial payload).
      const formatted = prettyPrint(this.request, this.editorOptionsRequest.mode)
      if (formatted == undefined) {
        this.popupService.warning(this.i18n.t('common.contentNotFormatted'))
      } else {
        this.request = formatted
      }
    } else if (this.prettyPrintedResponse) {
      this.response = this.originalResponse
      this.prettyPrintedResponse = false
    } else if (this.response != undefined) {
      const formatted = prettyPrint(this.response, this.editorOptionsResponse.mode)
      if (formatted == undefined) {
        this.popupService.warning(this.i18n.t('common.contentNotFormatted'))
      } else {
        this.originalResponse = this.response
        this.response = formatted
        this.prettyPrintedResponse = true
      }
    }
  }

  copyToClipboard() {
    let contents = this.response
    if (this.editStep) {
      contents = this.request
    }
    if (contents) {
      this.dataService.copyToClipboard(contents).subscribe(() => {
        this.popupService.success(this.i18n.t('common.contentCopied'))
      })
    }
  }

  back() {
    this.editStep = true
  }

  close() {
    this.modalRef.dismiss()
  }

  ngOnDestroy(): void {
    // Also covers dismissal by Escape or backdrop click, which do not go through close()
    if (this.callSubscription) {
      this.callSubscription.unsubscribe()
    }
  }

  protected readonly Constants = Constants;
}
