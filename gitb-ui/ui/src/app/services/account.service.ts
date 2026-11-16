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

import { Injectable } from '@angular/core';
import { RestService } from './rest.service'
import { Observable } from 'rxjs';
import { ROUTES } from '../common/global';
import { DataService } from './data.service';
import { User } from '../types/user.type';
import { Organisation } from '../types/organisation.type';
import { AppConfigurationProperties } from '../types/app-configuration-properties';
import { ErrorDescription } from '../types/error-description';
import { FileData } from '../types/file-data.type';
import { CustomProperty } from '../types/custom-property.type';
import { FileParam } from '../types/file-param.type';
import {SearchResult} from '../types/search-result';
import {UserPreferences} from '../types/user-preferences';

@Injectable({
  providedIn: 'root'
})
export class AccountService {

  constructor(
    private readonly restService: RestService,
    private readonly dataService: DataService
  ) {
    this.dataService.onMenuVisibilityChange$.subscribe((menuVisible) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForMenuCollapsed(!menuVisible).subscribe(() => {})
      }
    })
    this.dataService.onConformanceStatementDetailVisibilityChange$.subscribe((statementDetailsVisible) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForStatementsCollapsed(!statementDetailsVisible).subscribe(() => {})
      }
    })
    this.dataService.onStatementsListViewChange$.subscribe((listView) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForStatementsListView(listView).subscribe(() => {})
      }
    })
    this.dataService.onMessagesSplitViewChange$.subscribe((splitView) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForMessagesSplitView(splitView).subscribe(() => {})
      }
    })
    this.dataService.onPageSizeChange$.subscribe((pageSize) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForPageSize(pageSize).subscribe(() => {})
      }
    })
    this.dataService.onSessionColumnsChange$.subscribe(({ key, value }) => {
      if (!this.dataService.isDemoAccount()) {
        this.updatePreferenceForSessionColumns(key, value).subscribe(() => {})
      }
    })
  }

  updateVendorProfile(vendorFname: string|undefined, vendorSname: string|undefined, processProperties: boolean, properties: CustomProperty[], landingPageId: number|undefined) {
    let data: any = {}
    if (vendorFname != undefined) {
      data.vendor_fname = vendorFname
    }
    if (vendorSname != undefined) {
      data.vendor_sname = vendorSname
    }
    if (landingPageId != undefined) {
      data.landing_page_id = landingPageId
    }
    let files: FileParam[]|undefined
    if (processProperties) {
      const props = this.dataService.customPropertiesForPost(properties)
      data.properties = props.parameterJson
      files = props.files
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updateVendorProfile().url,
      data: data,
      files: files,
      authenticate: true
    })
  }

  getVendorProfile() {
    return this.restService.get<Organisation>({
      path: ROUTES.controllers.AccountService.getVendorProfile().url,
      authenticate: true
    })
  }

  getVendorUsers(page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<User>>({
      path: ROUTES.controllers.AccountService.getVendorUsers().url,
      authenticate: true,
      params: {
        page: page,
        limit: limit
      }
    })
  }

  getConfiguration() {
    return this.restService.get<AppConfigurationProperties>({
      path: ROUTES.controllers.AccountService.getConfiguration().url,
      authenticate: false
    })
  }

  getUiTranslations(language: string) {
    return this.restService.get<Record<string, string>>({
      path: ROUTES.controllers.I18nService.getUiTranslations(language).url,
      authenticate: false
    })
  }

  getUserProfile() {
    return this.restService.get<User>({
      path: ROUTES.controllers.AccountService.getUserProfile().url,
      authenticate: true
    })
  }

  updateOnetimePassword(username: string, password: string, oldPassword: string) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updateUserProfile().url,
      data: {
        user_name: username,
        password: password,
        old_password: oldPassword
      }
    })
  }

  updatePassword(password: string, oldPassword: string, errorHandler?: (_:any) => Observable<any>) {
    return this.restService.post<ErrorDescription|void>({
      path: ROUTES.controllers.AccountService.updateUserProfile().url,
      data: {
        password: password,
        old_password: oldPassword
      },
      authenticate: true,
      errorHandler: errorHandler
    })
  }

  registerUser(userName: string|undefined, userEmail: string, userPassword: string|undefined, roleId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.registerUser().url,
      data: {
        user_name  : userName,
        user_email : userEmail,
        password   : userPassword,
        role_id: roleId
      },
      authenticate: true
    })
  }

  updateUserProfile(name: string|undefined, preferences: UserPreferences) {
    const data: any = {
      menu_collapsed: preferences.menuCollapsed,
      statements_collapsed: preferences.statementsCollapsed,
      page_size: preferences.pageSize,
      home_page_type: preferences.homePageType,
      own_sessions: preferences.ownSessions,
      all_sessions: preferences.allSessions,
      statements_list_view: preferences.statementsListView,
      messages_split_view: preferences.messagesSplitView,
    }
    if (name != undefined) {
      data.user_name = name
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updateUserProfile().url,
      data: data,
      authenticate: true
    })
  }

  updatePreferenceForMenuCollapsed(value: boolean) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForMenuCollapsed().url,
      data: {
        value: value
      },
      authenticate: true
    })
  }

  updatePreferenceForStatementsCollapsed(value: boolean) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForStatementsCollapsed().url,
      data: {
        value: value
      },
      authenticate: true
    })
  }

  updatePreferenceForStatementsListView(value: boolean) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForStatementsListView().url,
      data: {
        value: value
      },
      authenticate: true
    })
  }

  updatePreferenceForMessagesSplitView(value: boolean) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForMessagesSplitView().url,
      data: {
        value: value
      },
      authenticate: true
    })
  }

  updatePreferenceForLanguage(value?: string) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForLanguage().url,
      data: {
        value: value ?? ''
      },
      authenticate: true
    })
  }

  updatePreferenceForPageSize(value: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForPageSize().url,
      data: {
        value: value
      },
      authenticate: true
    })
  }

  updatePreferenceForSessionColumns(key: string, value: string) {
    return this.restService.post<void>({
      path: ROUTES.controllers.AccountService.updatePreferenceForSessionColumns().url,
      data: {
        key: key,
        value: value
      },
      authenticate: true
    })
  }

  submitFeedback(userEmail: string, messageTypeId: number, messageTypeDescription: string, messageContent: string, messageAttachments: FileData[]) {
    let data:any = {
      user_email: userEmail,
      msg_type_id: messageTypeId,
      msg_type_description: messageTypeDescription,
      msg_content: messageContent
    }
    let files: FileParam[]|undefined
    if (messageAttachments.length > 0) {
      files = []
      for (let i=0; i < messageAttachments.length; i++) {
        files.push({param: 'file'+i, data: messageAttachments[i].file!})
      }
    }
    return this.restService.post<ErrorDescription|undefined>({
      path: ROUTES.controllers.AccountService.submitFeedback().url,
      data: data,
      files: files,
      authenticate: false
    })
  }

}
