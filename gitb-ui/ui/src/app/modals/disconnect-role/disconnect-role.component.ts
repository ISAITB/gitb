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
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {AuthService} from 'src/app/services/auth.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-disconnect-role',
    templateUrl: './disconnect-role.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class DisconnectRoleComponent extends BaseComponent {

  disconnectPending = false
  choice = Constants.DISCONNECT_ROLE_OPTION.CURRENT_PARTIAL

  constructor(
    public readonly dataService: DataService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly authService: AuthService,
    public readonly modalRef: NgbActiveModal
  ) { super() }

  disconnect() {
    let message: string|undefined
    let dangerous = false
    let sameStyles = true
    if (this.choice == Constants.DISCONNECT_ROLE_OPTION.CURRENT_PARTIAL) {
      message = this.i18n.t('account.disconnectRole.confirmPartialMessage')
    } else {
      dangerous = true
      sameStyles = false
      message = this.i18n.t('account.disconnectRole.confirmFullMessage')
    }
    this.confirmationDialogService.confirmed(this.i18n.t('common.dialog.confirmation'), message, this.i18n.t('account.disconnectRole.endSession'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DISCONNECT, Constants.BUTTON_ICON.CANCEL, sameStyles, dangerous)
    .subscribe(() => {
      this.disconnectPending = true
      this.authService.disconnectFunctionalAccount(this.choice).subscribe(() => {
        this.modalRef.close(this.choice)
      }).add(() => {
        this.disconnectPending = false
      })
    })
  }

  cancel() {
    this.modalRef.dismiss()
  }

}
