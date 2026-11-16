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
import {EMPTY, Observable} from 'rxjs';
import {map, mergeMap, share} from 'rxjs/operators';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {AuthService} from 'src/app/services/auth.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {UserService} from 'src/app/services/user.service';
import {IdLabel} from 'src/app/types/id-label';
import {User} from 'src/app/types/user.type';
import {Constants} from 'src/app/common/constants';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {ValidationState} from 'src/app/types/validation-state';

@Component({
    selector: 'app-user-details',
    templateUrl: './user-details.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class UserDetailsComponent extends BaseComponent implements OnInit {

  communityId!: number
  orgId!: number
  userId!: number
  user: Partial<User> = {}
  roleChoices!: IdLabel[]
  savePending = false
  deletePending = false
  originalRoleId!: number
  changePassword = false
  fromCommunityManagement!: boolean
  isSelf = false
  validation = new ValidationState()
  loaded = false
  focusField = "name"

  constructor(
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly userService: UserService,
    public readonly dataService: DataService,
    private readonly authService: AuthService,
    private readonly popupService: PopupService
  ) { super() }

  ngOnInit(): void {
    if (this.dataService.configuration.ssoEnabled) {
      this.focusField = "role"
    }
    this.fromCommunityManagement = this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID)
    if (this.fromCommunityManagement) {
      this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
      this.orgId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
    }
    this.userId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.USER_ID))
    this.isSelf = this.dataService.user!.id == this.userId
    this.roleChoices = this.dataService.vendorUserRoles()
    let result: Observable<User|undefined>
    if (this.fromCommunityManagement) {
      result = this.userService.getUserById(this.userId)
    } else {
      result = this.userService.getOwnOrganisationUserById(this.userId)
    }
    result.subscribe((data) => {
      this.user = data!
      this.user.ssoStatusText = this.dataService.userStatus(this.user.ssoStatus)
      this.user.roleText = this.i18n.t(USER_ROLE_KEY[this.user.role!])
      this.originalRoleId = this.user.role!
      this.routingService.organisationUserBreadcrumbs(this.communityId, this.orgId, this.userId, this.dataService.userDisplayName(this.user))
    }).add(() => {
      this.loaded = true
    })
  }

  saveDisabled() {
    if (this.dataService.configuration.ssoEnabled) {
      return !(this.user.role != undefined)
    } else {
      return !(this.textProvided(this.user.name) && (!this.changePassword || this.textProvided(this.user.password))  && this.user.role != undefined)
    }
  }

  private emptyEmailCheck(): Observable<{available: boolean}> {
    return new Observable((observer) => {
      observer.next({available: true})
      observer.complete()
    })
  }

  updateUser() {
    this.clearAlerts()
    this.validation.clearErrors()
    const isSSO = this.dataService.configuration.ssoEnabled
    let ok = true
    let emailCheckResult = this.emptyEmailCheck()
    if (isSSO) {
      if (this.originalRoleId != this.user.role) {
        if (this.fromCommunityManagement) {
          emailCheckResult = this.authService.checkEmailOfOrganisationUser(this.user.email!, this.orgId, this.user.role!)
        } else {
          emailCheckResult = this.authService.checkEmailOfOrganisationMember(this.user.email!, this.user.role!)
        }
      }
    }
    if (ok) {
      this.savePending = true
      emailCheckResult.pipe(
        mergeMap((data) => {
          if (data.available) {
            let newPassword: string|undefined
            let newName: string|undefined
            if (!isSSO) {
              newName = this.user.name!
              if (this.changePassword) {
                newPassword = this.user.password
              }
            }
            return this.userService.updateUserProfile(this.userId, newName, this.user.role!, newPassword).pipe(
              map((result) => {
                if (this.isErrorDescription(result)) {
                  if (!this.validation.applyError(result)) {
                    this.addAlertError(this.i18n.errorText(result))
                  }
                } else {
                  this.cancelDetailUser()
                  this.popupService.success(this.i18n.t('admin.users.updated'))
                  this.dataService.breadcrumbUpdate({ id: this.userId, type: BreadcrumbType.organisationUser, label: this.dataService.userDisplayName(this.user)})
                }
              })
            )
          } else {
            let feedback: string
            if (isSSO) {
              feedback = this.i18n.t('admin.users.emailAlreadyRegistered')
            } else {
              feedback = this.i18n.t('admin.users.usernameAlreadyRegistered')
            }
            this.validation.invalid('role', feedback)
            return EMPTY
          }
        }),
        share()
      ).subscribe(() => {}).add(() => {
        this.savePending = false
      })
    }
  }

  deleteUser() {
    this.clearAlerts()
    this.validation.clearErrors()
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.users.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.userService.deleteVendorUser(this.userId)
      .subscribe((data) => {
        if (this.isErrorDescription(data)) {
          this.addAlertError(this.i18n.errorText(data))
        } else {
          this.cancelDetailUser()
          this.popupService.success(this.i18n.t('admin.users.deleted'))
        }
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  cancelDetailUser() {
    if (this.fromCommunityManagement) {
      void this.routingService.toOrganisationDetails(this.communityId, this.orgId, Constants.TAB.ORGANISATION.USERS)
    } else {
      void this.routingService.toOwnOrganisationDetails(Constants.TAB.ORGANISATION.USERS)
    }
  }

}
