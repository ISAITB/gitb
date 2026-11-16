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

import {Component, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {AccountService} from 'src/app/services/account.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {FileData} from 'src/app/types/file-data.type';
import {FeedbackType} from './feedback-type.type';
import {ValidationState} from 'src/app/types/validation-state';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-contact-support',
    templateUrl: './contact-support.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ContactSupportComponent extends BaseComponent implements OnInit {

  attachments: FileData[] = []
  /** The names of the feedback types as sent to the server (independent of the user's language). */
  private static readonly FEEDBACK_TYPE_NAMES: {[key: number]: string} = { 0: 'Technical issue', 1: 'Feature request', 2: 'Question on usage', 3: 'Other' } // i18n-ignore
  feedbackTypes: FeedbackType[] = [
    {id: 0, description: this.i18n.t('support.feedbackTypeTechnical')},
    {id: 1, description: this.i18n.t('support.feedbackTypeFeature')},
    {id: 2, description: this.i18n.t('support.feedbackTypeQuestion')},
    {id: 3, description: this.i18n.t('support.feedbackTypeOther')}
  ]
  surveyAddress?: string
  sendPending = false
  feedback?: FeedbackType
  contactAddress?: string
  contentMessage: string = ''
  maximumAttachments = 0
  validation = new ValidationState()

  constructor(
    private readonly dataService: DataService,
    private readonly modalInstance: NgbActiveModal,
    private readonly accountService: AccountService,
    private readonly popupService: PopupService
  ) {
    super()
  }

  ngOnInit(): void {
    if (this.dataService.user && this.dataService.configuration.ssoEnabled) {
      this.contactAddress = this.dataService.user.email
    }
    this.surveyAddress = this.dataService.configuration.surveyAddress
    if (this.dataService.configuration !== undefined && this.dataService.configuration.emailAttachmentsMaxCount != undefined) {
      this.maximumAttachments = this.dataService.configuration.emailAttachmentsMaxCount
    }
  }

  sendDisabled() {
    return !(this.textProvided(this.contactAddress) && this.feedback && this.textProvided(this.contentMessage))
  }

  showSurveyLink() {
    return this.dataService.configuration !== undefined && this.dataService.configuration.surveyEnabled == true
  }

  private validateAttachments(): string|undefined {
    if (this.attachments.length > 0) {
        if (this.attachments.length > this.maximumAttachments) {
          return this.i18n.t('support.maxAttachments', {count: this.maximumAttachments})
        }
        let totalSize = 0
        for (let attachment of this.attachments) {
          totalSize += attachment.size
        }
        let maxSizeMBs = 5
        if (this.dataService.configuration !== undefined && this.dataService.configuration.emailAttachmentsMaxSize != undefined) {
          maxSizeMBs = this.dataService.configuration.emailAttachmentsMaxSize
        }
        const maxSize = maxSizeMBs * 1024 * 1024
        if (totalSize > maxSize) {
          return this.i18n.t('support.maxAttachmentsSize', {size: maxSizeMBs})
        }
    }
    return undefined
  }

  send() {
    if (!this.sendDisabled()) {
      this.validation.clearErrors()
      const emailInvalid = !this.isValidEmail(this.contactAddress)
      if (emailInvalid) {
        this.validation.invalid('email', this.i18n.t('support.emailInvalid'))
      }
      const attachmentsError = this.validateAttachments()
      const attachmentsInvalid = attachmentsError != undefined
      if (attachmentsInvalid) {
        this.allAttachmentsInvalid(attachmentsError)
      }
      if (!emailInvalid && !attachmentsInvalid) {
        this.sendPending = true
        this.accountService.submitFeedback(this.contactAddress!, this.feedback!.id, ContactSupportComponent.FEEDBACK_TYPE_NAMES[this.feedback!.id], this.contentMessage!, this.attachments)
        .subscribe((data) => {
          if (data && data.error_code) {
            if (data.error_hint && data.error_hint.includes("files")) {
              // Error that relates to all attachments.
              this.allAttachmentsInvalid(this.i18n.errorText(data))
            }
            this.validation.applyError(data)
            this.sendPending = false
          } else {
            this.cancel()
            this.popupService.success(this.i18n.t('support.feedbackSubmitted'))
          }
        }).add(() => {
          this.sendPending = false
        })
      }
    }
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  attachFile(file: FileData) {
    this.clearAttachmentWarnings()
    this.validation.set("file"+this.attachments.length)
    this.attachments.push(file)
  }

  removeAttachment(index: number) {
    this.clearAttachmentWarnings()
    this.attachments.splice(index, 1)
  }

  private allAttachmentsInvalid(feedback?: string) {
    for (let index = 0; index < this.attachments.length; index++) {
      this.validation.invalid('file'+index, feedback)
    }
  }

  private clearAttachmentWarnings() {
    for (let index = 0; index < this.attachments.length; index++) {
      this.validation.clear('file'+index)
    }
  }

  showUpload() {
    return this.maximumAttachments > 0
  }

  protected readonly Constants = Constants;
}
