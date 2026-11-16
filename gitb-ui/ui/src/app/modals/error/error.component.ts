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

import {Component, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {Constants} from 'src/app/common/constants';
import {ErrorData} from 'src/app/types/error-data.type';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-error',
    templateUrl: './error.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ErrorComponent implements OnInit {

  private readonly i18n = inject(I18nService)
  title = this.i18n.t('dialog.unexpectedError')
  error?: ErrorData
  errorMessage = '-'
  messageToShow?: string

  constructor(
    public readonly modalRef: NgbActiveModal
  ) { }

  ngOnInit(): void {
    if (this.error?.statusText) {
      this.title = this.error.statusText
    }
    if (this.error) {
      const errorText = this.i18n.errorText(this.error.error)
      if (errorText) {
        this.errorMessage = errorText
      }
      let errorContent = this.error.template!.split(Constants.PLACEHOLDER__ERROR_DESCRIPTION).join(this.errorMessage)
      if (this.error.error && this.error.error.error_id) {
        errorContent = errorContent.split(Constants.PLACEHOLDER__ERROR_ID).join(this.error.error.error_id)
      }
      this.messageToShow = errorContent
    }
  }

  close() {
    this.modalRef.dismiss()
  }

  protected readonly Constants = Constants;
}
