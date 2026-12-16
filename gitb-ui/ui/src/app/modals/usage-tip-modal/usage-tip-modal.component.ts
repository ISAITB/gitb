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

import {Component, Input, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from '../../services/i18n.service';
import {Constants} from '../../common/constants';
import {RoutingService} from '../../services/routing.service';
import {finalize, mergeMap, Observable, of} from 'rxjs';
import {PopupService} from '../../services/popup.service';
import {UsageTipService} from '../../services/usage-tip.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
  selector: 'app-usage-tip-modal',
  standalone: false,
  templateUrl: './usage-tip-modal.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './usage-tip-modal.component.less'
})
export class UsageTipModalComponent {

  @Input() tip!: number
  disableUsageTip = false
  disableUsageTips = false
  closePending = false
  private dismissing = false
  goToCommunityManagementPending = false
  goToSystemAdministrationPending = false
  protected readonly Constants = Constants;
  private readonly i18n = inject(I18nService)

  constructor(
    private readonly modal: NgbActiveModal,
    private readonly routingService: RoutingService,
    private readonly popupService: PopupService,
    private readonly usageTipService: UsageTipService
  ) {}

  private closeModal(pendingFn: (pending: boolean) => void): Observable<any> {
    let close$: Observable<any>
    if (this.disableUsageTips || this.disableUsageTip) {
      pendingFn(true)
      if (this.disableUsageTips) {
        close$ = this.usageTipService.disableUsageTips()
      } else {
        close$ = this.usageTipService.disableUsageTip(this.tip)
      }
      close$ = close$.pipe(
        mergeMap(() => {
          this.dismissModal()
          if (this.disableUsageTips) {
            this.popupService.success(this.i18n.t('usageTip.disabled'))
          }
          return of(true)
        }),
        finalize(() => {
          pendingFn(false)
        })
      )
    } else {
      this.dismissModal()
      close$ = of(true)
    }
    return close$
  }

  private dismissModal() {
    this.dismissing = true
    this.modal.dismiss()
  }

  /**
   * Dismissal requested through the modal framework (Escape key). Routed through the close operation so
   * that a chosen "don't show again" option is saved. Dismissals initiated by this component are let through.
   */
  beforeDismiss(): boolean {
    if (this.dismissing) {
      return true
    }
    if (!this.closePending && !this.goToCommunityManagementPending && !this.goToSystemAdministrationPending) {
      this.close()
    }
    return false
  }

  toCommunityManagement() {
    this.closeModal((pending) => this.goToCommunityManagementPending = pending).subscribe(() => {
      void this.routingService.toUserManagement()
    })
  }

  toSystemAdministration() {
    this.closeModal((pending) => this.goToSystemAdministrationPending = pending).subscribe(() => {
      void this.routingService.toSystemAdministration(Constants.TAB.SYSTEM_ADMINISTRATION.CUSTOM_CONTENT)
    })
  }

  close() {
    this.closeModal((pending) => this.closePending = pending).subscribe(() => {
    })
  }

}
