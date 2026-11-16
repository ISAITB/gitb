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
import {USER_ROLE_KEY} from 'src/app/pages/admin/user-management/user-form/user-role-keys';
import {ActivatedRoute} from '@angular/router';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {UserService} from 'src/app/services/user.service';
import {User} from 'src/app/types/user.type';
import {Constants} from 'src/app/common/constants';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';

@Component({
    selector: 'app-community-admin-details',
    templateUrl: './community-admin-details.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityAdminDetailsComponent extends BaseComponent implements OnInit {

  communityId!: number
  userId!: number
  user: Partial<User> = {}
  disableDeleteButton = false
  changePassword = false
  savePending = false
  deletePending = false
  loaded = false
  focusField?: string

  constructor(
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    public readonly dataService: DataService,
    private readonly userService: UserService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly popupService: PopupService
  ) { super() }

  ngOnInit(): void {
    this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    this.userId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.USER_ID))
    this.disableDeleteButton = Number(this.dataService.user!.id) == Number(this.userId)
    if (!this.dataService.configuration.ssoEnabled) {
      this.focusField = 'name'
    }
    this.userService.getUserById(this.userId)
    .subscribe((data) => {
      this.user = data!
      this.user.ssoStatusText = this.dataService.userStatus(this.user.ssoStatus)
      this.user.roleText = this.i18n.t(USER_ROLE_KEY[this.user.role!])
      this.routingService.communityAdminBreadcrumbs(this.communityId, this.userId, this.dataService.userDisplayName(this.user))
    }).add(() => {
      this.loaded = true
    })
  }

  saveDisabled() {
    return !(this.textProvided(this.user.name) && (!this.changePassword || this.textProvided(this.user.password)))
  }

  updateAdmin() {
    let newPassword: string|undefined
    if (this.changePassword) {
      newPassword = this.user.password
    }
    this.savePending = true
    this.userService.updateCommunityAdminProfile(this.userId, this.user.name!, newPassword)
    .subscribe(() => {
      this.cancelDetailAdmin()
      this.popupService.success(this.i18n.t('admin.admins.updated'))
      this.dataService.breadcrumbUpdate({ id: this.userId, type: BreadcrumbType.communityAdmin, label: this.dataService.userDisplayName(this.user)})
    }).add(() => {
      this.savePending = false
    })
  }

  deleteAdmin() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.admins.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.clearAlerts()
      this.deletePending = true
      this.userService.deleteAdmin(this.userId)
      .subscribe((result) => {
        if (this.isErrorDescription(result)) {
          this.addAlertError(this.i18n.errorText(result))
        } else {
          this.cancelDetailAdmin()
          this.popupService.success(this.i18n.t('admin.admins.deleted'))
        }
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  cancelDetailAdmin() {
    void this.routingService.toCommunity(this.communityId, Constants.TAB.COMMUNITY.ADMINISTRATORS)
  }


}
