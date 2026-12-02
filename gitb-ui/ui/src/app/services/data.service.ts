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

import {Injectable} from '@angular/core';
import {mergeMap, Observable, of, ReplaySubject, Subject} from 'rxjs';
import {Constants} from '../common/constants';
import {Utils} from '../common/utils';
import {ObjectWithId} from '../components/test-filter/object-with-id';
import {ConformanceTestCase} from '../pages/organisation/conformance-statement/conformance-test-case';
import {ActualUserInfo} from '../types/actual-user-info';
import {AppConfigurationProperties} from '../types/app-configuration-properties';
import {Community} from '../types/community';
import {ConfigurationPropertyVisibility} from '../types/configuration-property-visibility';
import {CustomPropertySubmissionInfo} from '../types/custom-property-submission-info.type';
import {CustomProperty} from '../types/custom-property.type';
import {FileParam} from '../types/file-param.type';
import {IdLabel} from '../types/id-label';
import {NumberSet} from '../types/number-set';
import {Organisation} from '../types/organisation.type';
import {Parameter} from '../types/parameter';
import {SystemConfigurationEndpoint} from '../types/system-configuration-endpoint';
import {TypedLabelConfig} from '../types/typed-label-config.type';
import {UserAccount} from '../types/user-account';
import {User} from '../types/user.type';
import {saveAs} from 'file-saver';
import {LogLevel} from '../types/log-level';
import {Specification} from '../types/specification';
import {DomainSpecification} from '../types/domain-specification';
import {PageChange} from '../types/page-change';
import {BadgesInfo} from '../components/manage-badges/badges-info';
import {BreadcrumbChange} from '../types/breadcrumb-change';
import {FieldInfo} from '../types/field-info';
import {HttpResponse} from '@angular/common/http';
import {ConformanceTestSuite} from '../pages/organisation/conformance-statement/conformance-test-suite';
import {ConformanceStatementItem} from '../types/conformance-statement-item';
import {EndpointParameter} from '../types/endpoint-parameter';
import {CookieOptions, CookieService} from 'ngx-cookie-service';
import {LocationData} from '../types/location-data';
import {TagData} from '../types/tag-data';
import {TestFlagForUser} from '../types/test-flag-for-user';
import {CommunityTestFlags} from '../types/community-test-flags';
import {ConformanceTestCaseGroup} from '../pages/organisation/conformance-statement/conformance-test-case-group';
import {MenuItemStatusChange} from '../types/menu-item-status-change';
import {MenuItem} from '../types/menu-item.enum';
import {MenuItemStatus} from '../types/menu-item-status.enum';
import {currentLanguage, I18nParams, I18nService} from './i18n.service';
import {registerEndonymProvider} from '../common/languages';

@Injectable({
  providedIn: 'root'
})
export class DataService {

  public configuration!: AppConfigurationProperties
  public configurationLoaded = false
  public acceptedEmailAttachmentTypes?: {[key: string]: boolean}
  public actualUser?: ActualUserInfo
  public user?: User
  public vendor?: Organisation
  public community?: Community
  /** Test Bed administrator only - every community's test flags, loaded once at login (see profile-resolver.ts).
   * For other roles the current community's flags are already carried on `community.testFlags`. */
  public allCommunityTestFlags?: CommunityTestFlags[]
  public labels?: {[key: number]: TypedLabelConfig}
  public isSystemAdmin = false
  public isVendorUser = false
  public isVendorAdmin = false
  public isCommunityAdmin = false
  public isDomainUser = false
  public showNavigationControls = false
  public showCommunityAdminMenu = false
  public showSystemAdminMenu = false
  public showCommunityViewMenu = false
  private tests?: ConformanceTestCase[]
  public currentLandingPageContent?: string
  public cookiePath?: string
  private locationData?: LocationData
  private loginOption?: string
  public defaultPagingTableSize: number = Constants.TABLE_PAGE_SIZE
  public latestPageChange?: PageChange
  public menuVisibility: boolean = false
  public conformanceStatementDetailVisibility: boolean = false
  public statementsListView: boolean = false
  public messagesSplitView: boolean = false
  public homePageType: number = Constants.HOME_PAGE_TYPE.LANDING_PAGE
  public sessionColumnPrefs: {[key: string]: string} = {}
  private menuItemStatus = new Map<MenuItem, MenuItemStatus>()
  // ID of the unread-messages popup notification so that MessagesComponent can close it
  public unreadMessagesNotificationId: string|null = null
  // ID of the service health popup notification so that ServiceHealthDashboardComponent can close it
  public healthNotificationId: string|null = null

  private languageSettingsChangeSource = new Subject<void>()
  public onLanguageSettingsChange$ = this.languageSettingsChangeSource.asObservable()
  private onBannerChangeSource = new Subject<string>()
  public onBannerChange$ = this.onBannerChangeSource.asObservable()
  private onPageChangeSource = new Subject<PageChange>()
  public onPageChange$ = this.onPageChangeSource.asObservable()
  private onBreadcrumbChangeSource = new Subject<BreadcrumbChange>()
  public onBreadcrumbChange$ = this.onBreadcrumbChangeSource.asObservable()
  private onUserLoaded = new ReplaySubject<void>(1)
  public onUserLoaded$ = this.onUserLoaded.asObservable()
  private onCommunityLoaded = new ReplaySubject<void>(1)
  public onCommunityLoaded$ = this.onCommunityLoaded.asObservable()
  private onMenuItemStatusChangeSource = new ReplaySubject<MenuItemStatusChange>(1)
  public onMenuItemStatusChange$ = this.onMenuItemStatusChangeSource.asObservable()
  private onButtonPopupOpenSource = new Subject<any>()
  public onButtonPopupOpen$ = this.onButtonPopupOpenSource.asObservable()
  private onPageSizeChangeSource = new Subject<number>()
  public onPageSizeChange$ = this.onPageSizeChangeSource.asObservable()
  private menuVisibilityChangeSource = new Subject<boolean>()
  public onMenuVisibilityChange$ = this.menuVisibilityChangeSource.asObservable()
  private conformanceStatementDetailVisibilityChangeSource = new Subject<boolean>()
  public onConformanceStatementDetailVisibilityChange$ = this.conformanceStatementDetailVisibilityChangeSource.asObservable()
  private statementsListViewChangeSource = new Subject<boolean>()
  public onStatementsListViewChange$ = this.statementsListViewChangeSource.asObservable()
  private messagesSplitViewChangeSource = new Subject<boolean>()
  public onMessagesSplitViewChange$ = this.messagesSplitViewChangeSource.asObservable()
  private sessionColumnsChangeSource = new Subject<{key: string, value: string}>()
  public onSessionColumnsChange$ = this.sessionColumnsChangeSource.asObservable()
  private preparingForShutdownSource = new ReplaySubject<boolean>(1)
  public onPreparingForShutdown$ = this.preparingForShutdownSource.asObservable()

  triggerEventToDataTypeMap?: {[key: number]: { [key: number]: boolean } }

  private static STORAGE_TESTS = "com.itb.tests"
  private static STORAGE_TESTS_LANGUAGE = "com.itb.tests.language"
  private static STORAGE_LOCATION = "com.itb.location"
  private static STORAGE_USER = "com.itb.user"
  private static STORAGE_USER_OPTIONAL = "com.itb.userOptional"
  private static COOKIE_LOGIN_OPTION = "LOGIN_OPTION"
  private static COOKIE_REQUESTED_URL = "ITB_REQUESTED_URL"

  constructor(
    private readonly cookieService: CookieService,
    private readonly i18n: I18nService
  ) {
    this.configuration = this.emptyAppConfiguration()
    this.destroy()
    this.i18n.registerLabelParamsProvider(() => this.labelParams())
    registerEndonymProvider(() => this.configuration?.languageEndonyms ?? {})
  }

  destroy(full?: boolean) {
    this.actualUser = undefined
    this.user = undefined
    this.vendor = undefined
    this.community = undefined
    this.configuration = this.emptyAppConfiguration()
    this.isSystemAdmin = false
    this.isVendorUser = false
    this.isVendorAdmin = false
    this.isCommunityAdmin = false
    this.isDomainUser = false
    this.acceptedEmailAttachmentTypes = undefined
    this.tests = undefined
    this.latestPageChange = undefined
    this.currentLandingPageContent = undefined
    this.cookiePath = undefined
    this.defaultPagingTableSize = Constants.TABLE_PAGE_SIZE
    if (full) {
      this.clearAllDisplayStates()
      this.clearTestsToExecute()
      this.removeLocationData()
    }
  }

  private emptyAppConfiguration(): AppConfigurationProperties {
    this.configurationLoaded = false
    return {
      emailEnabled: (this.configuration?.emailEnabled != undefined)?this.configuration!.emailEnabled:false,
      emailContactFormEnabled: (this.configuration?.emailContactFormEnabled != undefined)?this.configuration!.emailContactFormEnabled:false,
      emailAttachmentsMaxCount: (this.configuration?.emailAttachmentsMaxCount != undefined)?this.configuration!.emailAttachmentsMaxCount:5,
      emailAttachmentsMaxSize: (this.configuration?.emailAttachmentsMaxSize != undefined)?this.configuration!.emailAttachmentsMaxSize:5,
      emailAttachmentsAllowedTypes: (this.configuration?.emailAttachmentsAllowedTypes != undefined)?this.configuration!.emailAttachmentsAllowedTypes:'',
      surveyEnabled: (this.configuration?.surveyEnabled != undefined)?this.configuration!.surveyEnabled:false,
      surveyAddress: (this.configuration?.surveyAddress != undefined)?this.configuration!.surveyAddress:'',
      moreInfoEnabled: (this.configuration?.moreInfoEnabled != undefined)?this.configuration!.moreInfoEnabled:false,
      moreInfoAddress: (this.configuration?.moreInfoAddress != undefined)?this.configuration!.moreInfoAddress:'',
      releaseInfoEnabled: (this.configuration?.releaseInfoEnabled != undefined)?this.configuration!.releaseInfoEnabled:false,
      releaseInfoAddress: (this.configuration?.releaseInfoAddress != undefined)?this.configuration!.releaseInfoAddress:'',
      userGuideOU: (this.configuration?.userGuideOU != undefined)?this.configuration!.userGuideOU:'',
      userGuideOA: (this.configuration?.userGuideOA != undefined)?this.configuration!.userGuideOA:'',
      userGuideCA: (this.configuration?.userGuideCA != undefined)?this.configuration!.userGuideCA:'',
      userGuideTA: (this.configuration?.userGuideTA != undefined)?this.configuration!.userGuideTA:'',
      ssoEnabled: (this.configuration?.ssoEnabled != undefined)?this.configuration!.ssoEnabled:false,
      ssoWithNativeLogin: (this.configuration?.ssoWithNativeLogin != undefined)?this.configuration!.ssoWithNativeLogin:false,
      ssoInMigration: (this.configuration?.ssoInMigration != undefined)?this.configuration!.ssoInMigration:false,
      demosEnabled: (this.configuration?.demosEnabled != undefined)?this.configuration!.demosEnabled:false,
      demosAccount: (this.configuration?.demosAccount != undefined)?this.configuration!.demosAccount:-1,
      registrationEnabled: (this.configuration?.registrationEnabled != undefined)?this.configuration!.registrationEnabled:false,
      startupWizardEnabled: (this.configuration?.startupWizardEnabled != undefined)?this.configuration!.startupWizardEnabled:false,
      usageTipsEnabled: (this.configuration?.usageTipsEnabled != undefined)?this.configuration!.usageTipsEnabled:false,
      usageTipsDisabledForScreens: (this.configuration?.usageTipsDisabledForScreens != undefined)?this.configuration!.usageTipsDisabledForScreens:[],
      savedFileMaxSize: (this.configuration?.savedFileMaxSize != undefined)?this.configuration!.savedFileMaxSize:5,
      mode: (this.configuration?.mode != undefined)?this.configuration!.mode:'development',
      automationApiEnabled: (this.configuration?.automationApiEnabled != undefined)?this.configuration!.automationApiEnabled:false,
      testServiceCallbacksApiKeysEnabled: (this.configuration?.testServiceCallbacksApiKeysEnabled != undefined)?this.configuration!.testServiceCallbacksApiKeysEnabled:false,
      versionNumber: (this.configuration?.versionNumber != undefined)?this.configuration!.versionNumber:'',
      hasDefaultLegalNotice: (this.configuration?.hasDefaultLegalNotice != undefined)?this.configuration!.hasDefaultLegalNotice:false,
      conformanceStatementReportMaxTestCases: (this.configuration?.conformanceStatementReportMaxTestCases != undefined)?this.configuration!.conformanceStatementReportMaxTestCases:100,
      headerNameAuthenticationCookiePath: (this.configuration?.headerNameAuthenticationCookiePath != undefined)?this.configuration!.headerNameAuthenticationCookiePath:"ITB-PATH",
      welcomePageTitle: (this.configuration?.welcomePageTitle != undefined)?this.configuration!.welcomePageTitle:'',
      welcomePageTitleDefault: this.configuration?.welcomePageTitleDefault ?? true,
      preparingForShutdown: this.configuration?.preparingForShutdown,
      dateFormat: this.configuration?.dateFormat??'dd/MM/yyyy',
      dateTimeFormat: this.configuration?.dateTimeFormat??'dd/MM/yyyy HH:mm:ss',
      defaultLanguage: this.configuration?.defaultLanguage??'en',
      availableLanguages: this.configuration?.availableLanguages??['en'],
      supportedLanguages: this.configuration?.supportedLanguages??['en'],
      languageEndonyms: this.configuration?.languageEndonyms??{},
      fixedCaseLanguages: this.configuration?.fixedCaseLanguages??[],
      environmentDefaultLanguage: this.configuration?.environmentDefaultLanguage??'en',
      environmentAvailableLanguages: this.configuration?.environmentAvailableLanguages??['en'],
      supportDataTranslations: this.configuration?.supportDataTranslations??true,
      highlightMissingTranslations: this.configuration?.highlightMissingTranslations??true
    }
  }

  setActualUser(actualUser: ActualUserInfo) {
    this.actualUser = actualUser
    if (!this.user) {
      this.user = {}
    }
    this.user.name = actualUser.name
    this.user.email = actualUser.email
  }

  setUser(user: User) {
    this.user = user
    if (user.id != undefined) {
      this.setLocationUser(user.id)
    }
    if (this.actualUser) {
      this.setActualUser(this.actualUser)
    }
    this.isVendorAdmin = (user.role == Constants.USER_ROLE.VENDOR_ADMIN)
    this.isVendorUser = (user.role == Constants.USER_ROLE.VENDOR_USER)
    this.isDomainUser = (user.role == Constants.USER_ROLE.DOMAIN_USER)
    this.isSystemAdmin = (user.role == Constants.USER_ROLE.SYSTEM_ADMIN)
    this.isCommunityAdmin = (user.role == Constants.USER_ROLE.COMMUNITY_ADMIN)
    this.defaultPagingTableSize = user.preferences?.pageSize??Constants.TABLE_PAGE_SIZE
    this.menuVisibility = user.preferences?.menuCollapsed === false // Collapsed by default
    this.conformanceStatementDetailVisibility = user.preferences?.statementsCollapsed !== true // Not collapsed by default
    this.statementsListView = user.preferences?.statementsListView === true // Tree view by default
    this.messagesSplitView = user.preferences?.messagesSplitView === true // Continuous view by default
    this.homePageType = user.preferences?.homePageType??Constants.HOME_PAGE_TYPE.LANDING_PAGE
    this.sessionColumnPrefs = {
      own_sessions: user.preferences?.ownSessions ?? '',
      all_sessions: user.preferences?.allSessions ?? '',
    }
    setTimeout(() => {
      this.showCommunityAdminMenu = this.isCommunityAdmin
      this.showSystemAdminMenu = this.isSystemAdmin
      this.showCommunityViewMenu = !this.isCommunityAdmin && !this.isSystemAdmin && this.community?.allowCommunityView == true
      this.showNavigationControls = true
      this.onUserLoaded.next()
    })
  }

  isDevelopmentMode(): boolean {
    return this.configuration != undefined && this.configuration.mode == 'development'
  }

  /**
   * True if the session was started through the demo option of the welcome page (set by the server). A login with
   * the demo account's credentials is a normal session.
   */
  isDemoAccount(): boolean {
    return this.user != undefined && this.configuration.demosEnabled && this.user.demoSession == true
  }

  /**
   * Whether internal messages are available to the current user. Administrators always have access whereas
   * organisation users depend on their community's permission.
   */
  internalMessagesAvailable(): boolean {
    return !this.isDemoAccount() && (this.isSystemAdmin || this.isCommunityAdmin || this.community?.allowInternalMessages === true)
  }

  /**
   * Whether the current user is an organisation user whose community doesn't allow commenting on test sessions.
   */
  sessionCommentsDisabled(): boolean {
    return !this.isSystemAdmin && !this.isCommunityAdmin && this.community?.allowSessionComments === false
  }

  setConfiguration(config: AppConfigurationProperties) {
    this.configuration = config
    this.applyAcceptedEmailAttachmentTypes()
    this.configurationLoaded = true
  }

  /**
   * (Re)computes the lookup map of allowed email attachment types from the current configuration's comma-separated
   * list (see e.g. ContactSupportComponent). Called both after loading the initial configuration and after a live
   * update to it (see updateConfiguration) that changes the allowed types.
   */
  private applyAcceptedEmailAttachmentTypes() {
    this.acceptedEmailAttachmentTypes = {}
    if (this.configuration.emailAttachmentsAllowedTypes) {
      const acceptedTypes = this.configuration.emailAttachmentsAllowedTypes.split(',')
      for (let acceptedType of acceptedTypes) {
        this.acceptedEmailAttachmentTypes[acceptedType] = true
      }
    }
  }

  getRoleDescription(full: boolean, account?: UserAccount): string {
    let role: number | undefined
    let organisation = ''
    let community = ''
    if (account == undefined) {
      if (this.user && this.vendor && this.community) {
        role = this.user.role
        if (full) {
          organisation = this.vendor.fname
          community = this.translatedCommunityText('fullName', this.community.fname)
        } else {
          organisation = this.vendor.sname
          community = this.translatedCommunityText('shortName', this.community.sname)
        }
      }
    } else {
      role = account.role
      if (full) {
        organisation = account.organisationFullName
        community = account.communityFullName
      } else {
        organisation = account.organisationShortName
        community = account.communityShortName
      }
    }
    let description: string
    if (role == Constants.USER_ROLE.SYSTEM_ADMIN) {
      description = this.i18n.t('enum.roleDescription.systemAdmin')
    } else if (role == Constants.USER_ROLE.COMMUNITY_ADMIN) {
      description = this.i18n.t('enum.roleDescription.communityAdmin', {communityName: community})
    } else if (role == Constants.USER_ROLE.VENDOR_ADMIN) {
      description = this.i18n.t('enum.roleDescription.organisationAdmin', {organisationName: organisation, communityName: community})
    } else {
      description = this.i18n.t('enum.roleDescription.organisationUser', {organisationName: organisation, communityName: community})
    }
    return description
  }

  /**
   * The name of a user role (see Constants.USER_ROLE).
   */
  userRoleLabel(role: number): string {
    switch (role) {
      case Constants.USER_ROLE.VENDOR_ADMIN: return this.i18n.t('enum.userRole.organisationAdmin')
      case Constants.USER_ROLE.VENDOR_USER: return this.i18n.t('enum.userRole.organisationUser')
      case Constants.USER_ROLE.DOMAIN_USER: return this.i18n.t('enum.userRole.domainUser')
      case Constants.USER_ROLE.SYSTEM_ADMIN: return this.i18n.t('enum.userRole.systemAdmin')
      case Constants.USER_ROLE.COMMUNITY_ADMIN: return this.i18n.t('enum.userRole.communityAdmin')
      default: throw new Error('Unknown user role ['+role+']')
    }
  }

  /**
   * The roles that can be selected for the users of an organisation.
   */
  vendorUserRoles(): IdLabel[] {
    return [
      {id: Constants.USER_ROLE.VENDOR_ADMIN, label: this.userRoleLabel(Constants.USER_ROLE.VENDOR_ADMIN)},
      {id: Constants.USER_ROLE.VENDOR_USER, label: this.userRoleLabel(Constants.USER_ROLE.VENDOR_USER)}
    ]
  }

  /**
   * The label of the option to view the latest (live) conformance status as opposed to a conformance snapshot.
   */
  latestConformanceStatusLabel(): string {
    return this.i18n.t('enum.latestConformanceStatus')
  }

  setVendor(vendor: Organisation) {
    this.vendor = vendor
    this.currentLandingPageContent = vendor.landingPages?.content
  }

  /** The text of the cached community (its name) in the current language: its translation if there is one, otherwise the text itself. */
  translatedCommunityText(field: string, text: string): string {
    return this.community?.translations?.[field]?.[currentLanguage()] ?? text
  }

  /**
   * The test flags to cache: their names are replaced by their translation in the current language (the language does not
   * change without reloading the application). The translations sent with the flags concern the name that is presented.
   */
  private presentTestFlags(flags: TestFlagForUser[]|undefined): TestFlagForUser[]|undefined {
    return flags?.map(flag => {
      const translated = flag.translations?.['name']?.[currentLanguage()]
      return translated == undefined ? flag : { ...flag, name: translated }
    })
  }

  setCommunity(community: Community) {
    community.testFlags = this.presentTestFlags(community.testFlags)
    this.community = community
    if (community?.labels) {
      this.setupLabels(community.labels)
      delete community.labels
    }
    setTimeout(() => {
      this.showCommunityViewMenu = !this.isCommunityAdmin && !this.isSystemAdmin && community.allowCommunityView
      this.signalCommunityUpdated()
    })
  }

  signalCommunityUpdated() {
    this.onCommunityLoaded.next()
  }

  setAllCommunityTestFlags(data: CommunityTestFlags[]) {
    this.allCommunityTestFlags = data.map(entry => ({ communityId: entry.communityId, flags: this.presentTestFlags(entry.flags)! }))
  }

  /**
   * The test flags applicable for the given community, from whichever login-time cache applies to the
   * current role - empty if the community defines none (or, for the Test Bed administrator, if the id
   * is unknown or wasn't included in the all-communities cache, e.g. because the cap described on
   * `allCommunityTestFlags` was exceeded at login).
   */
  /** Resolves a single flag's cached name/colour by id, for display (tag, column) purposes - `undefined`
   * if unknown (e.g. cache miss, or the flag was since deleted). */
  getTestFlag(communityId: number|undefined, flagId: number|undefined): TestFlagForUser|undefined {
    if (flagId == undefined) return undefined
    return this.getApplicableTestFlags(communityId).find(f => f.id == flagId)
  }

  /**
   * As `getTestFlag`, but for the Test Bed administrator falls back to searching every cached community's
   * flags (ids are globally unique) if the given community id doesn't resolve one. This covers callers
   * that may pass a community id that doesn't match the flagged session's actual community - e.g. the
   * conformance statement screen, which for the Test Bed administrator replaces the statement's community
   * with an implicit (domain) one when the statement belongs to the default community.
   */
  findTestFlag(communityId: number|undefined, flagId: number|undefined): TestFlagForUser|undefined {
    const flag = this.getTestFlag(communityId, flagId)
    if (flag != undefined || flagId == undefined || !this.isSystemAdmin) return flag
    for (const community of this.allCommunityTestFlags ?? []) {
      const match = community.flags.find(f => f.id == flagId)
      if (match != undefined) return match
    }
    return undefined
  }

  getApplicableTestFlags(communityId?: number): TestFlagForUser[] {
    if (this.isSystemAdmin) {
      if (communityId == undefined || this.allCommunityTestFlags == undefined) return []
      return this.allCommunityTestFlags.find(c => c.communityId == communityId)?.flags ?? []
    } else {
      return this.community?.testFlags ?? []
    }
  }

  /**
   * Updates the cached test flags for a community after an admin creates/edits/deletes/reorders flags
   * in the community details management tab - mirroring the refresh-what-we-cached-at-login pattern
   * used elsewhere (e.g. `cacheCommunityTags`). A no-op if the given community isn't the one currently
   * cached (own community, or - for the Test Bed administrator - not part of the all-communities cache).
   */
  updateCachedTestFlagsForCommunity(communityId: number, flagsToCache: TestFlagForUser[]) {
    const flags = this.presentTestFlags(flagsToCache)!
    if (this.isSystemAdmin) {
      if (this.allCommunityTestFlags != undefined) {
        const existingIndex = this.allCommunityTestFlags.findIndex(c => c.communityId == communityId)
        if (existingIndex >= 0) {
          this.allCommunityTestFlags[existingIndex] = { communityId: communityId, flags: flags }
        } else {
          this.allCommunityTestFlags.push({ communityId: communityId, flags: flags })
        }
      }
    } else if (this.community?.id == communityId) {
      this.community.testFlags = flags
    }
  }

  /**
   * The labels to use in the current language: for each label type the custom label defined for the language, otherwise
   * the one defined for all languages, otherwise the built-in term of the translations.
   */
  createLabels(customLabels?: TypedLabelConfig[]): {[key: number]: TypedLabelConfig} {
    let labels:{[key: number]: TypedLabelConfig} = {}
    if (customLabels) {
      const language = this.i18n.language
      for (let label of customLabels) {
        if (label.language && label.language != language) {
          // A label for another language.
          continue
        }
        if (label.language || labels[label.labelType] == undefined) {
          // Labels for the language take precedence over the ones for all languages.
          labels[label.labelType] = {
            labelType: label.labelType,
            singularForm: label.singularForm,
            pluralForm: label.pluralForm,
            fixedCase: label.fixedCase,
            custom: true
          }
        }
      }
    }
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.DOMAIN)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.SPECIFICATION)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.ACTOR)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.ENDPOINT)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.ORGANISATION)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.SYSTEM)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP)
    this.setDefaultLabel(labels, Constants.LABEL_TYPE.SPECIFICATION_GROUP)
    return labels
  }

  setupLabels(customLabels?: TypedLabelConfig[]) {
    this.labels = this.createLabels(customLabels)
    this.i18n.invalidateLabelParams()
  }

  /**
   * The terms used for the label types when no custom label is defined. These are provided by the translations.
   */
  /**
   * Whether data entered by users can be translated: this is supported (by the language settings) and there is more
   * than one available language.
   */
  get dataTranslationsSupported(): boolean {
    return (this.configuration?.supportDataTranslations ?? true) && (this.configuration?.availableLanguages?.length ?? 1) > 1
  }

  /** Whether inputs for translatable data highlight that translations are missing. */
  get highlightMissingTranslations(): boolean {
    return this.configuration?.highlightMissingTranslations ?? true
  }

  /**
   * Whether the built-in label terms of a language keep their case within sentences (e.g. German nouns).
   */
  hasFixedCaseTerms(language: string): boolean {
    return (this.configuration?.fixedCaseLanguages ?? []).includes(language)
  }

  defaultLabel(labelType: number): TypedLabelConfig {
    const name = Constants.LABEL_TYPE_KEY[labelType]
    return {
      labelType: labelType,
      singularForm: this.i18n.t('label.'+name+'.singular'),
      pluralForm: this.i18n.t('label.'+name+'.plural'),
      fixedCase: this.hasFixedCaseTerms(this.i18n.language),
      custom: false
    }
  }

  setDefaultLabel(labels: {[key:number]: TypedLabelConfig}, labelType: number) {
    if (labels[labelType] == undefined) {
      labels[labelType] = this.defaultLabel(labelType)
    }
  }

  /**
   * The parameters made automatically available to all translated messages: for each label type the
   * singular, plural and lower-case forms (e.g. {organisation}, {organisationLower}, {organisations},
   * {organisationsLower}). Translations decide whether to use them (see the localisation conventions).
   */
  private labelParams(): I18nParams {
    if (this.labels == undefined) {
      this.labels = this.createLabels()
    }
    const params: I18nParams = {}
    for (const type of Object.keys(Constants.LABEL_TYPE_KEY)) {
      const name = Constants.LABEL_TYPE_KEY[Number(type)]
      params[name] = this.getLabelSingular(Number(type))
      params[name+'Lower'] = this.getLabelLowerSingular(Number(type))
      params[name+'s'] = this.getLabelPlural(Number(type))
      params[name+'sLower'] = this.getLabelLowerPlural(Number(type))
    }
    return params
  }

  private getLabelSingular(type: number) {
    if (this.labels == undefined) {
      this.setupLabels()
    }
    return this.labels![type].singularForm
  }

  private getLabelLowerSingular(type: number) {
    if (this.labels == undefined) {
      this.setupLabels()
    }
    if (this.labels![type].fixedCase) {
      return this.labels![type].singularForm
    } else {
      return this.labels![type].singularForm.toLocaleLowerCase(this.i18n.language)
    }
  }

  private getLabelPlural(type: number) {
    if (this.labels == undefined) {
      this.setupLabels()
    }
    return this.labels![type].pluralForm
  }

  private getLabelLowerPlural(type: number) {
    if (this.labels == undefined) {
      this.setupLabels()
    }
    if (this.labels![type].fixedCase) {
      return this.labels![type].pluralForm
    } else {
      return this.labels![type].pluralForm.toLocaleLowerCase(this.i18n.language)
    }
  }

  labelDomain() {
    return this.getLabelSingular(Constants.LABEL_TYPE.DOMAIN)
  }

  labelDomainLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.DOMAIN)
  }

  labelDomains() {
    return this.getLabelPlural(Constants.LABEL_TYPE.DOMAIN)
  }

  labelDomainsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.DOMAIN)
  }

  labelSpecification() {
    return this.getLabelSingular(Constants.LABEL_TYPE.SPECIFICATION)
  }

  labelSpecificationLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.SPECIFICATION)
  }

  labelSpecifications() {
    return this.getLabelPlural(Constants.LABEL_TYPE.SPECIFICATION)
  }

  labelSpecificationsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.SPECIFICATION)
  }

  labelSpecificationGroup() {
    return this.getLabelSingular(Constants.LABEL_TYPE.SPECIFICATION_GROUP)
  }

  labelSpecificationGroupLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.SPECIFICATION_GROUP)
  }

  labelSpecificationGroups() {
    return this.getLabelPlural(Constants.LABEL_TYPE.SPECIFICATION_GROUP)
  }

  labelSpecificationGroupsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.SPECIFICATION_GROUP)
  }

  labelSpecificationInGroup() {
    return this.getLabelSingular(Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP)
  }

  labelSpecificationInGroupLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP)
  }

  labelSpecificationInGroups() {
    return this.getLabelPlural(Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP)
  }

  labelSpecificationInGroupsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.SPECIFICATION_IN_GROUP)
  }

  labelActor() {
    return this.getLabelSingular(Constants.LABEL_TYPE.ACTOR)
  }

  labelActorLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.ACTOR)
  }

  labelActors() {
    return this.getLabelPlural(Constants.LABEL_TYPE.ACTOR)
  }

  labelActorsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.ACTOR)
  }

  labelEndpoint() {
    return this.getLabelSingular(Constants.LABEL_TYPE.ENDPOINT)
  }

  labelEndpointLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.ENDPOINT)
  }

  labelEndpoints() {
    return this.getLabelPlural(Constants.LABEL_TYPE.ENDPOINT)
  }

  labelEndpointsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.ENDPOINT)
  }

  labelOrganisation() {
    return this.getLabelSingular(Constants.LABEL_TYPE.ORGANISATION)
  }

  labelOrganisationLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.ORGANISATION)
  }

  labelOrganisations() {
    return this.getLabelPlural(Constants.LABEL_TYPE.ORGANISATION)
  }

  labelOrganisationsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.ORGANISATION)
  }

  labelSystem() {
    return this.getLabelSingular(Constants.LABEL_TYPE.SYSTEM)
  }

  labelSystemLower() {
    return this.getLabelLowerSingular(Constants.LABEL_TYPE.SYSTEM)
  }

  labelSystems() {
    return this.getLabelPlural(Constants.LABEL_TYPE.SYSTEM)
  }

  labelSystemsLower() {
    return this.getLabelLowerPlural(Constants.LABEL_TYPE.SYSTEM)
  }

  focus(inputId: string|undefined, delay?: number) {
    if (inputId) {
      let timeToWait = 1
      if (delay) {
        timeToWait = Number(delay)
      }
      setTimeout(() => {
        const element = document.getElementById(inputId)
        if (element) {
          element.focus()
        }
      }, timeToWait)
    }
  }

  async(fn: () => any) {
    setTimeout(() => {
      fn()
    }, 1)
  }

  userStatus(ssoStatus?: number): string {
    if (this.configuration.ssoEnabled) {
      if (ssoStatus == Constants.USER_SSO_STATUS.NOT_MIGRATED) {
        return this.i18n.t('enum.userStatus.notMigrated')
      } else if (ssoStatus == Constants.USER_SSO_STATUS.NOT_LINKED) {
        return this.i18n.t('enum.userStatus.inactive')
      } else {
        return this.i18n.t('enum.userStatus.active')
      }
    } else {
      return this.i18n.t('enum.userStatus.active')
    }
  }

  customPropertiesValid(properties: CustomProperty[]|undefined, forceRequiredValues?: boolean) {
    let valid = true
    if (forceRequiredValues) {
      if (properties != undefined) {
        for (let property of properties) {
          if (property.use == 'R' ) {
            let hasValue: boolean
            if (property.kind == 'RICH_TEXT') {
              hasValue = Utils.hasRichTextContent(property.value)
            } else if (Utils.isLoneCheckboxProperty(property.kind, property.allowedValues)) {
              // A single checkbox needs to be checked (e.g. a consent).
              hasValue = property.value == 'true'
            } else {
              hasValue = property.value != undefined && property.value.trim().length > 0
            }
            if (property.prerequisiteOk && !hasValue) {
              valid = false
            }
          }
        }
      }
    }
    return valid
  }

  customPropertiesForPost(properties: CustomProperty[]|undefined, fileKeyPrefix?: string): CustomPropertySubmissionInfo {
    let filePrefixToUse = (fileKeyPrefix == undefined)?'file_':fileKeyPrefix+'_'
    let propValues = []
    let files: FileParam[] = []
    if (properties) {
      for (let property of properties) {
        let propValue:any = {}
        propValue.parameter = Number(property.id)
        if (property.endpoint) {
          propValue.endpoint = Number(property.endpoint)
        }
        if (property.kind == 'SECRET') {
          if (property.changeValue && property.value && property.value.trim().length > 0) {
            propValue.value = property.value.trim()
          } else if (!property.changeValue && property.configured) {
            propValue.value = ''
          }
        } else if (property.kind == 'BINARY') {
          if (property.file?.file != undefined) {
            propValue.value = ''
            files.push({
              param: filePrefixToUse+propValue.parameter,
              data: property.file.file
            })
          } else if (property.configured) {
            propValue.value = ''
          }
        } else if (property.kind == 'RICH_TEXT') {
          if (Utils.hasRichTextContent(property.value)) {
            propValue.value = property.value
          }
        } else if (Utils.isLoneCheckboxProperty(property.kind, property.allowedValues)) {
          // A single checkbox is recorded as true or false (not recorded if it is not currently applicable).
          if (property.prerequisiteOk != false) {
            propValue.value = property.value == 'true' ? 'true' : 'false'
          }
        } else if (property.kind == 'MULTILINE_TEXT' || property.kind == 'CODE') {
          // Leading/trailing whitespace (e.g. code indentation) is kept as-is.
          if (property.value && property.value.trim().length > 0) {
            propValue.value = property.value
          }
        } else {
          if (property.value && property.value.trim().length > 0) {
            propValue.value = property.value.trim()
          }
        }
        if (propValue.value != undefined) {
          propValues.push(propValue)
        }
      }
    }
    return {
      parameterJson: JSON.stringify(propValues),
      files: files
    }
  }

  base64ToString(base64: string) {
    const bytes = Uint8Array.from(atob(base64), c => c.charCodeAt(0));
    return new TextDecoder().decode(bytes);
  }

  dataUrlFromBase64(base64: string, mimeType: string) {
    return "data:"+mimeType+";base64,"+base64
  }

  stringToBase64(text: string) {
    // Encoded as UTF-8 as btoa only accepts Latin-1 characters.
    return btoa(Array.from(new TextEncoder().encode(text), byte => String.fromCharCode(byte)).join(''))
  }

  isMarkup(value: string) {
    // Used to detect SVG images provided as text (base64 content and data URLs never start with this character).
    return value.trimStart().startsWith('<')
  }

  base64FromDataURL(dataURL: string) {
    // DEPRECATED - To be removed
    return dataURL.substring(dataURL.indexOf(',')+1)
  }

  mimeTypeFromDataURL(dataURL: string) {
    // DEPRECATED - This should be handled server-side
    return dataURL.substring(dataURL.indexOf(':')+1, dataURL.indexOf(';'))
  }

  isImageType(mimeTypeToCheck: string|undefined) {
    if (mimeTypeToCheck != undefined) {
      const mimeType = mimeTypeToCheck.toLowerCase()
      if (mimeType == "image/png" ||
          mimeType == "image/gif" ||
          mimeType == "image/jpeg" ||
          mimeType == "image/svg+xml") {
        return true
      }
    }
    return false
  }

  refineTextMimeType(content: string): string|undefined {
    let prefix = content.trimStart()
    if (prefix.length > 256) prefix = prefix.substring(0, 256)
    const lowerPrefix = prefix.toLowerCase()
    if (prefix.startsWith('{') || prefix.startsWith('[')) {
      return /"@context"\s*:/.test(prefix) ? 'application/ld+json' : 'application/json'
    }
    if (lowerPrefix.startsWith('<!doctype html') || lowerPrefix.startsWith('<html')) return 'text/html'
    if (prefix.startsWith('<')) {
      return /^(<\?xml[^>]*\?>\s*)?(<!--[\s\S]*?-->\s*)*<rdf:RDF[\s>]/.test(prefix) ? 'application/rdf+xml' : 'application/xml'
    }
    if (/^(@prefix|@base)\s/.test(prefix) || /^(prefix\s+[\w.-]*:\s*<|base\s+<)/i.test(prefix)) return 'text/turtle'
    return undefined
  }

  extensionFromMimeType(mimeTypeToCheck: string|undefined) {
    let result = ""
    if (mimeTypeToCheck != undefined) {
      const mimeType = mimeTypeToCheck.toLowerCase()
      if (mimeType == "text/xml" || mimeType == "application/xml") {
        result = ".xml"
      } else if (mimeType == "application/zip" || mimeType == "application/x-zip-compressed") {
        result = ".zip"
      } else if (mimeType == "application/pkix-cert") {
        result = ".cer"
      } else if (mimeType == "application/pdf") {
        result = ".pdf"
      } else if (mimeType == "application/json") {
        result = ".json"
      } else if (mimeType == "text/plain") {
        result = ".txt"
      } else if (mimeType == "image/png") {
        result = ".png"
      } else if (mimeType == "image/gif") {
        result = ".gif"
      } else if (mimeType == "image/jpeg") {
        result = ".jpeg"
      } else if (mimeType == "image/svg+xml") {
        result = ".svg"
      }
    }
    return result
  }

  mimeTypeFromExtension(extensionToCheck: string|undefined) {
    let result = "application/octet-stream"
    if (extensionToCheck != undefined) {
      const extension = extensionToCheck.toLowerCase()
      if (extension == ".xml") {
        result = "application/xml"
      } else if (extension == ".zip") {
        result = "application/zip"
      } else if (extension == ".cer") {
        result = "application/pkix-cert"
      } else if (extension == ".pdf") {
        result = "application/pdf"
      } else if (extension == ".json") {
        result = "application/json"
      } else if (extension == ".txt") {
        result = "text/plain"
      } else if (extension == ".png") {
        result = "image/png"
      } else if (extension == ".gif") {
        result = "image/gif"
      } else if (extension == ".jpeg" || extension == ".jpg") {
        result = "image/jpeg"
      } else if (extension == ".svg") {
        result = "image/svg+xml"
      }
    }
    return result
  }

  b64toBlob(b64Data: string, contentType = '', sliceSize = 512): Blob {
    const byteCharacters = atob(b64Data)
    let byteArrays: BlobPart[] = []
    let offset = 0
    while (offset < byteCharacters.length) {
      let slice = byteCharacters.slice(offset, offset + sliceSize)
      let byteNumbers = new Array(slice.length)
      for (let i = 0; i < slice.length; i++) {
        byteNumbers[i] = slice.charCodeAt(i)
      }
      let byteArray = new Uint8Array(byteNumbers)
      byteArrays.push(byteArray);
      offset += sliceSize
    }
    if (contentType !== undefined) {
      return new Blob(byteArrays, {type: contentType})
    } else {
      return new Blob(byteArrays)
    }
  }

  iconForTestResult(result?: string, noSizing?: boolean): string {
    let icon: string
    if (result == Constants.TEST_CASE_RESULT.SUCCESS) {
      icon = "fa-solid fa-check-circle test-case-success"
    } else if (result == Constants.TEST_CASE_RESULT.FAILURE) {
      icon = "fa-solid fa-times-circle test-case-error"
    } else if (result == Constants.TEST_CASE_RESULT.WARNING) {
      icon = "fa-solid fa-exclamation test-case-warning"
    } else {
      icon = "fa-solid fa-ban test-case-undefined"
    }
    if (noSizing !== true) {
      icon += " testsuite-progress-icon"
    }
    return icon
  }

  tooltipForTestResult(result?: string): string {
    let text: string
    if (result == Constants.TEST_CASE_RESULT.SUCCESS) {
      text = this.i18n.t('enum.testResult.success')
    } else if (result == Constants.TEST_CASE_RESULT.FAILURE) {
      text = this.i18n.t('enum.testResult.failure')
    } else if (result == Constants.TEST_CASE_RESULT.WARNING) {
      text = this.i18n.t('enum.testResult.warning')
    } else {
      text = this.i18n.t('enum.testResult.incomplete')
    }
    return text
  }

  asCsvString(text: any) {
    let textStr = ''
    if (text !== undefined) {
      textStr = String(text)
      if (textStr.length > 0) {
        // Replace values that can break the CSV format
        textStr = textStr.replace(/(,|\s+)/g, ' ')
        // Prevent CSV formula injection attacks
        const charsToEscape = ['=','@','+','-']
        if (charsToEscape.indexOf(textStr.charAt(0)) != -1) {
          textStr = '\'' + textStr
        }
      }
    }
    return textStr
  }

  exportAllAsCsv(fields: FieldInfo[], data: any[]) {
    if (data.length > 0) {
      let csv = ''
      fields.forEach((item) => {
        if (csv.length > 0) csv += ','
        csv += this.asCsvString(item.header)
      })
      csv += '\n'
      data.forEach((dataItem) => {
        let line = ''
        fields.forEach((fieldItem) => {
          if (line.length > 0) line += ','
          line += this.asCsvString(dataItem[fieldItem.field])
        })
        csv += line + '\n'
      })
      const blobData = new Blob([csv], {type: 'text/csv'});
      saveAs(blobData, 'export.csv');
    }
  }

  exportPropertiesAsCsv(header: string[], columnMap: string[], data: any[]) {
    if (data.length > 0) {
      let csv = header.toString() + '\n'
      data.forEach((rowData, rowIndex) => {
        let line = ''
        columnMap.forEach((columnName, columnIndex) => {
          if (columnIndex != 0) {
            line += ','
          }
          line += this.asCsvString(rowData[columnName])
        })
        csv += line
        if (rowIndex < data.length) {
          csv += '\n'
        }
      })
      const blobData = new Blob([csv], {type: 'text/csv'})
      saveAs(blobData, 'export.csv')
    }
  }

  conformanceStatusForConformanceItems(items: ConformanceStatementItem[]) {
    let completedCount = 0
    let failedCount = 0
    let undefinedCount = 0
    for (let item of items) {
      const childStatus = this.conformanceStatusForConformanceItem(item)
      if (childStatus == Constants.TEST_CASE_RESULT.SUCCESS) {
        completedCount += 1
      } else if (childStatus == Constants.TEST_CASE_RESULT.FAILURE) {
        failedCount += 1
      } else {
        undefinedCount += 1
      }
    }
    return this.conformanceStatusForTests(completedCount, failedCount, undefinedCount)
  }

  conformanceStatusForConformanceItem(item: ConformanceStatementItem) {
    if (item.results) {
      return this.conformanceStatusForTests(item.results.completed, item.results.failed, item.results.undefined)
    } else if (item.items) {
      return this.conformanceStatusForConformanceItems(item.items)
    } else {
      return Constants.TEST_CASE_RESULT.UNDEFINED
    }
  }

  conformanceStatusForTests(completedCount: number, failedCount: number, undefinedCount: number) {
    if (failedCount > 0) {
      return Constants.TEST_CASE_RESULT.FAILURE
    } else if (undefinedCount > 0) {
      return Constants.TEST_CASE_RESULT.UNDEFINED
    } else if (completedCount > 0) {
      return Constants.TEST_CASE_RESULT.SUCCESS
    } else {
      return Constants.TEST_CASE_RESULT.UNDEFINED
    }
  }

  idToLabelMap(items: IdLabel[]) {
    const map: {[key: number]: string} = {}
    for (let item of items) {
      map[item.id] = item.label
    }
    return map
  }

  errorArrayToString(errorArray: string[]|undefined): string {
    let content = ''
    if (errorArray != undefined) {
      let counter = -1
      let padding = 4
      for (let text of errorArray) {
        if (counter == -1) {
          content += text
        } else {
          content += ('\n'+(' '.repeat(counter*padding))+'|\n')
          content += (' '.repeat(counter*padding)+'+-- ' + text)
        }
        counter += 1
      }
    }
    return content;
  }

  triggerEventTypeLabel(eventType: number): string {
    switch (eventType) {
      case Constants.TRIGGER_EVENT_TYPE.ORGANISATION_CREATED: return this.i18n.t('enum.triggerEvent.organisationCreated')
      case Constants.TRIGGER_EVENT_TYPE.ORGANISATION_UPDATED: return this.i18n.t('enum.triggerEvent.organisationUpdated')
      case Constants.TRIGGER_EVENT_TYPE.SYSTEM_CREATED: return this.i18n.t('enum.triggerEvent.systemCreated')
      case Constants.TRIGGER_EVENT_TYPE.SYSTEM_UPDATED: return this.i18n.t('enum.triggerEvent.systemUpdated')
      case Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_CREATED: return this.i18n.t('enum.triggerEvent.conformanceStatementCreated')
      case Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_UPDATED: return this.i18n.t('enum.triggerEvent.conformanceStatementUpdated')
      case Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_SUCCEEDED: return this.i18n.t('enum.triggerEvent.conformanceStatementSucceeded')
      case Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_STARTED: return this.i18n.t('enum.triggerEvent.testSessionStarted')
      case Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_SUCCEEDED: return this.i18n.t('enum.triggerEvent.testSessionSucceeded')
      case Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_FAILED: return this.i18n.t('enum.triggerEvent.testSessionFailed')
      default: throw new Error('Unknown trigger event type ['+eventType+']')
    }
  }

  triggerDataTypes(): IdLabel[] {
    return [
      {id: Constants.TRIGGER_DATA_TYPE.COMMUNITY, label: this.i18n.t('enum.triggerDataType.community')},
      {id: Constants.TRIGGER_DATA_TYPE.ORGANISATION, label: this.labelOrganisation()},
      {id: Constants.TRIGGER_DATA_TYPE.SYSTEM, label: this.labelSystem()},
      {id: Constants.TRIGGER_DATA_TYPE.SPECIFICATION, label: this.labelSpecification()},
      {id: Constants.TRIGGER_DATA_TYPE.ACTOR, label: this.labelActor()},
      {id: Constants.TRIGGER_DATA_TYPE.TEST_SESSION, label: this.i18n.t('enum.triggerDataType.testSession')},
      {id: Constants.TRIGGER_DATA_TYPE.TEST_REPORT, label: this.i18n.t('enum.triggerDataType.testReport')},
      {id: Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER, label: this.i18n.t('enum.triggerDataType.organisationProperties')},
      {id: Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER, label: this.i18n.t('enum.triggerDataType.systemProperties')},
      {id: Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER, label: this.i18n.t('enum.triggerDataType.domainProperties')},
      {id: Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER, label: this.i18n.t('enum.triggerDataType.statementProperties')}
    ]
  }

  private addIdMapEntry(map: {[key: number]: { [key: number]: boolean } }, id: number, ids: number[]) {
    map[id] = {}
    for (let otherId of ids) {
      map[id][otherId] = true
    }
  }

  triggerDataTypeAllowedForEvent(eventType: number, dataType: number) {
    if (this.triggerEventToDataTypeMap == undefined) {
      let tempMap: {[key: number]: { [key: number]: boolean }} = {}
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.ORGANISATION_CREATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.ORGANISATION_UPDATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.SYSTEM_CREATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.SYSTEM_UPDATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_CREATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_UPDATED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_SUCCEEDED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.TEST_SESSION,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.TEST_REPORT
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_FAILED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.TEST_SESSION,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.TEST_REPORT
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_STARTED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.TEST_SESSION,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER
      ])
      this.addIdMapEntry(tempMap, Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_SUCCEEDED, [
        Constants.TRIGGER_DATA_TYPE.COMMUNITY,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION,
        Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SYSTEM,
        Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.SPECIFICATION,
        Constants.TRIGGER_DATA_TYPE.ACTOR,
        Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER,
        Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER
      ])
      this.triggerEventToDataTypeMap = tempMap
    }
    return this.triggerEventToDataTypeMap[eventType][dataType] === true
  }

	checkPropertyVisibility(properties: Parameter[]) {
		const results: ConfigurationPropertyVisibility = {
			hasProperties: false,
      hasVisibleProperties: false,
			hasMissingProperties: false,
			hasVisibleMissingRequiredProperties: false,
			hasVisibleMissingOptionalProperties: false,
			hasNonVisibleMissingRequiredProperties: false,
			hasNonVisibleMissingOptionalProperties: false,
      hasVisibleMissingRequiredEditableProperties: false,
      hasVisibleMissingRequiredNonEditableProperties: false
		}
		if (properties != undefined && properties.length > 0) {
			results.hasProperties = true
			for (let prop of properties) {
        if (!prop.hidden) {
          results.hasVisibleProperties = true
        }
				if (!prop.configured) {
					results.hasMissingProperties = true
					if (prop.hidden) {
						if (this.isSystemAdmin || this.isCommunityAdmin) {
							if (prop.use == 'O') {
								results.hasVisibleMissingOptionalProperties = true
              } else {
								results.hasVisibleMissingRequiredProperties = true
              }
            } else {
							if (prop.use == 'O') {
								results.hasNonVisibleMissingOptionalProperties = true
              } else {
								results.hasNonVisibleMissingRequiredProperties = true
              }
            }
          } else {
						if (prop.use == 'O') {
							results.hasVisibleMissingOptionalProperties = true
            } else {
							results.hasVisibleMissingRequiredProperties = true
            }
            if (prop.use == 'R') {
              if (prop.adminOnly) {
                results.hasVisibleMissingRequiredNonEditableProperties = true
              } else {
                results.hasVisibleMissingRequiredEditableProperties = true
              }
            }
          }
        }
      }
      if (results.hasProperties && (this.isCommunityAdmin || this.isSystemAdmin)) {
        results.hasVisibleProperties = true
      }
    }
		return results
  }

	isMemberConfigurationValid(properties: CustomProperty[]) {
		let valid = true
		if (properties != undefined) {
			for (let property of properties) {
				if (property.use == 'R' && !property.configured) {
					return false
        }
      }
    }
		return valid
  }

	isConfigurationValid(endpointRepresentations: SystemConfigurationEndpoint[]) {
		if (endpointRepresentations != undefined) {
			for (let endpoint of endpointRepresentations) {
        let endpointValid = this.isConfigurationOfEndpointValid(endpoint)
        if (!endpointValid) {
          return false
        }
      }
    }
		return true
  }

  getEndpointParametersToDisplay(endpoints: SystemConfigurationEndpoint[]): EndpointParameter[] {
    if (endpoints.length > 0) {
			for (let endpoint of endpoints) {
        let endpointValid = this.isConfigurationOfEndpointValid(endpoint)
        if (!endpointValid) {
          return endpoint.parameters
        }
      }
      return endpoints[0].parameters
    }
    return []
  }

	isConfigurationOfEndpointValid(endpoint: SystemConfigurationEndpoint) {
    for (let parameter of endpoint.parameters) {
      if (!parameter.configured && parameter.use == "R") {
        return false
      }
    }
		return true
  }

  getTestsToExecute(): ConformanceTestCase[]|undefined {
    if (sessionStorage) {
      const cachedTests = sessionStorage.getItem(DataService.STORAGE_TESTS)
      if (cachedTests) {
        return JSON.parse(cachedTests)
      } else {
        return undefined
      }
    } else {
      return this.tests
    }
  }

	setTestsToExecute(tests: ConformanceTestCase[]) {
    if (sessionStorage) {
      sessionStorage.setItem(DataService.STORAGE_TESTS, JSON.stringify(tests))
      // The texts of the tests are in the language in use when they were recorded.
      sessionStorage.setItem(DataService.STORAGE_TESTS_LANGUAGE, currentLanguage())
    } else {
      this.tests = tests
    }
  }

  /** The language of the texts of the tests to execute (undefined if not known or not recorded in the session). */
  getTestsToExecuteLanguage(): string|undefined {
    return sessionStorage?.getItem(DataService.STORAGE_TESTS_LANGUAGE) ?? undefined
  }

  clearTestsToExecute() {
    if (sessionStorage) {
      sessionStorage.removeItem(DataService.STORAGE_TESTS)
      sessionStorage.removeItem(DataService.STORAGE_TESTS_LANGUAGE)
    }
    this.tests = undefined
  }

  isDataURL(str: string) {
    return str.startsWith('data:') && str.slice(0, 256).includes(';base64,');
  }

	getFileInfo(blob: Blob, filename?: string): Observable<{type: string, extension: string, filename: string}> {
    return new Observable((subscriber) => {
      const fileReader = new FileReader()
      fileReader.onloadend = (e) => {
        const result = e.target!.result as ArrayBufferLike
        const byteArray = new Uint8Array(result)
        let arr: Uint8Array
        if (byteArray.length >= 8) {
          arr = (new Uint8Array(result)).subarray(0, 8)
        } else { // if (byteArray.length >= 4) {
          arr = (new Uint8Array(result)).subarray(0, 4)
        }
        let header = ""
        for (let i=0; i <= arr.length-1; i++) {
          header += arr[i].toString(16)
        }
        let type: string|undefined
        let extension: string|undefined
        if (header.startsWith('89504e47')) {
          type = "image/png"
          extension = "png"
        } else if (header.startsWith('47494638')) {
          type = "image/gif"
          extension = "gif"
        } else if (header.startsWith('ffd8ffe0') || header.startsWith('ffd8ffe1') || header.startsWith('ffd8ffe2') || header.startsWith('ffd8ffe3') || header.startsWith('ffd8ffe8')) {
          type = "image/jpeg"
          extension = "jpeg"
        } else if (header.startsWith('49492a00') || header.startsWith('4d4d002d')) {
          type = "image/tiff"
          extension = "tiff"
        } else if (header.startsWith('25504446')) {
          type = "application/pdf"
          extension = "pdf"
        } else if (header.startsWith('504b0304') || header.startsWith('504b0506') || header.startsWith('504b0708')) {
          type = "application/zip"
          extension = "zip"
        } else if (header.startsWith('efbbbf') || header.startsWith('fffe')) {
          type = "text/plain"
          extension = "txt"
        } else if (header.startsWith('3c3f786d6c20')) {
          type = "text/xml"
          extension = "xml"
        } else {
          type = "application/octet-stream"
          extension = "bin"
        }
        if (filename == undefined) {
          filename = "file"
        }
        filename += '.'+extension
        subscriber.next({
          type: type,
          extension: extension,
          filename: filename
        })
        subscriber.complete()
      }
      fileReader.readAsArrayBuffer(blob)
    })
  }

  copyToClipboard(text: string|undefined): Observable<string|undefined> {
    return new Observable<string|undefined>((observer) => {
      if (text != undefined) {
        if (navigator.clipboard) {
          // Normal scenario.
          navigator.clipboard.writeText(text).then(() => {
            observer.next(text)
            observer.complete()
          }, (error) => observer.error(error))
        } else {
          // IE11 support.
          const clipboard = (window as any).clipboardData
          if (clipboard != undefined) {
            clipboard.setData("text", text)
            observer.next(text)
            observer.complete()
          } else {
            // Final fallback solution.
            let listener = (e: ClipboardEvent) => {
              let clipboard = e.clipboardData
              if (clipboard) {
                clipboard.setData("text", text)
              }
              e.preventDefault()
              observer.next(text)
              observer.complete()
            }
            document.addEventListener("copy", listener, false)
            document.execCommand("copy");
            document.removeEventListener("copy", listener, false);
          }
        }
      } else {
        observer.next(undefined)
        observer.complete()
      }
    })
  }

  asSet(items: number[]|undefined): NumberSet {
    const numberSet: NumberSet = {}
    if (items) {
      for (let item of items) {
        numberSet[item] = true
      }
    }
    return numberSet
  }

  asIdSet(items: ObjectWithId[]|undefined): NumberSet {
    const idSet: NumberSet = {}
    if (items) {
      for (let item of items) {
        idSet[item.id] = true
      }
    }
    return idSet
  }

  asIdSetFromIds(ids: number[]|undefined): NumberSet {
    const idSet: NumberSet = {}
    if (ids) {
      for (let id of ids) {
        idSet[id] = true
      }
    }
    return idSet
  }

  prettifyJSON(content: string) {
    return JSON.stringify(JSON.parse(content), null, 3)
  }

  logMessageLevel(message: string, defaultLevel: LogLevel): LogLevel {
    let logLevel = defaultLevel
    let match = Constants.LOG_LEVEL_REGEX.exec(message)
    if (match != null) {
      const logLevelStr = match[1]
      if (logLevelStr == 'DEBUG') {
        logLevel = LogLevel.DEBUG
      } else if (logLevelStr == 'INFO') {
        logLevel = LogLevel.INFO
      } else if (logLevelStr == 'WARN') {
        logLevel = LogLevel.WARN
      } else if (logLevelStr == 'ERROR') {
        logLevel = LogLevel.ERROR
      }
    }
    return logLevel
  }

  private elementValueOrDefault(elementId: string, defaultValue: string): string {
    const element = document.getElementById(elementId)
    if (element) {
      return element.innerText
    } else {
      return defaultValue
    }
  }

  completePath(path: string, resourceLookup?: boolean): string {
    const publicContextPath = this.elementValueOrDefault('ctx-pub-div', '/')
    if (resourceLookup) {
      /*
       * Append the public context root to the resource lookup URL.
       */
      return this.joinWithSlash(publicContextPath, path)
    } else {
      /*
       * This is an API call path. These routes contain by default the application's internal context path.
       * We will need to replace this with the public context path to have valid calls.
       */
      const internalContextPath = this.elementValueOrDefault('ctx-int-div', '/')
      if (publicContextPath != internalContextPath) {
        return this.joinWithSlash(publicContextPath, path.substring(internalContextPath.length))
      } else {
        return path
      }
    }
  }

  private joinWithSlash(left: string, right: string): string {
    let leftEndsWithSlash = false
    if (left.length > 0 && left.charAt(left.length - 1) == '/') {
      leftEndsWithSlash = true
    }
    let rightStartsWithSlash = false
    if (right.length > 0 && right.charAt(0) == '/') {
      rightStartsWithSlash = true
    }
    if (leftEndsWithSlash && !rightStartsWithSlash || !leftEndsWithSlash && rightStartsWithSlash) {
      return left + right
    } else if (leftEndsWithSlash && rightStartsWithSlash) {
      return left + right.substring(1)
    } else {
      return left + "/" + right
    }
  }

  toSpecifications(domainSpecifications: DomainSpecification[]) {
    const specs: Specification[] = []
    for (let domainSpec of domainSpecifications) {
      if (domainSpec.group && domainSpec.options) {
        for (let option of domainSpec.options) {
          specs.push({
            id: option.id,
            sname: domainSpec.sname + ' - ' +option.sname,
            fname: domainSpec.fname + ' - ' +option.fname,
            domain: option.domain,
            order: option.order,
            hidden: false
          })
        }
      } else if (!domainSpec.group) {
        specs.push({
          id: domainSpec.id,
          sname: domainSpec.sname,
          fname: domainSpec.fname,
          domain: domainSpec.domain,
          order: domainSpec.order,
          hidden: false
        })
      }
    }
    return specs
  }

  public changePage(changeInfo: PageChange) {
    this.latestPageChange = changeInfo
    this.onPageChangeSource.next(changeInfo)
  }

  public changeBanner(banner: string) {
    this.onBannerChangeSource.next(banner)
  }

  public breadcrumbUpdate(info: BreadcrumbChange) {
    this.onBreadcrumbChangeSource.next(info)
  }

  parametersForBadgeUpdate(badges: BadgesInfo, params:any): FileParam[]|undefined {
    let files: FileParam[]|undefined
    params.success_badge_enabled = badges && badges.enabled && badges.success.enabled
    params.other_badge_enabled = badges && badges.enabled && badges.other.enabled
    params.failure_badge_enabled = badges && badges.enabled && badges.failureBadgeActive && badges.failure.enabled
    params.success_badge_report_enabled = badges && badges.enabled && badges.success.enabled && badges.successBadgeForReportActive && badges.successForReport.enabled
    params.other_badge_report_enabled = badges && badges.enabled && badges.other.enabled && badges.otherBadgeForReportActive && badges.otherForReport.enabled
    params.failure_badge_report_enabled = badges && badges.enabled && badges.failureBadgeActive && badges.failure.enabled && badges.failureBadgeForReportActive && badges.failureForReport.enabled
    if (badges && badges.enabled) {
      files = []
      if (badges.success.enabled && badges.success.file && badges.success.file.file) {
        files.push({ param: 'success_badge', data: badges.success.file.file})
      }
      if (badges.other.enabled && badges.other.file && badges.other.file.file) {
        files.push({ param: 'other_badge', data: badges.other.file.file})
      }
      if (badges.failureBadgeActive && badges.failure.enabled && badges.failure.file && badges.failure.file.file) {
        files.push({ param: 'failure_badge', data: badges.failure.file.file})
      }
      if (badges.success.enabled && badges.successBadgeForReportActive && badges.successForReport.enabled && badges.successForReport.file && badges.successForReport.file.file) {
        files.push({ param: 'success_badge_report', data: badges.successForReport.file.file})
      }
      if (badges.other.enabled && badges.otherBadgeForReportActive && badges.otherForReport.enabled && badges.otherForReport.file && badges.otherForReport.file.file) {
        files.push({ param: 'other_badge_report', data: badges.otherForReport.file.file})
      }
      if (badges.failureBadgeActive && badges.failure.enabled && badges.failureBadgeForReportActive && badges.failureForReport.enabled && badges.failureForReport.file && badges.failureForReport.file.file) {
        files.push({ param: 'failure_badge_report', data: badges.failureForReport.file.file})
      }
    }
    return files
  }

  userDisplayName(user: User):string {
    if (this.configuration.ssoEnabled) {
      if (user.ssoStatus == Constants.USER_SSO_STATUS.LINKED || user.ssoStatus == Constants.USER_SSO_STATUS.NOT_MIGRATED) {
        return user.name!
      } else {
        return user.email!
      }
    } else {
      return user.name!
    }
  }

  private updateThemeLink(linkId: string, token: number) {
    const linkElement = document.getElementById(linkId)
    if (linkElement) {
      const href = linkElement.getAttribute('href')
      if (href) {
        let newHref = href.split('?')[0] + '?refresh='+ token
        linkElement.setAttribute('href', newHref)
      }
    }
  }

  refreshCss() {
    const token = Date.now()
    this.updateThemeLink(Constants.THEME_CSS_LINK_ID, token)
    this.updateThemeLink(Constants.THEME_FAVICON_LINK_ID, token)
  }

  binaryResponseToBlob(response: Observable<HttpResponse<ArrayBuffer>>): Observable<Blob|undefined> {
    return response.pipe(
      mergeMap((data) => {
        if (data.body) {
          let mimeType: string|undefined = undefined
          if (data.headers.has('Content-Type')) {
            const contentType = data.headers.get('Content-Type')
            if (contentType) {
              mimeType = contentType
            }
          }
          let blobData: Blob
          if (mimeType) {
            blobData = new Blob([data.body], { type: mimeType });
          } else {
            blobData = new Blob([data.body]);
          }
          return of(blobData)
        } else {
          return of(undefined)
        }
      })
    )
  }

  badgesValid(badges: BadgesInfo|undefined) {
    let valid = false
    if (badges?.enabled) {
      if (badges.success.enabled && badges.other.enabled
          && (!badges.successBadgeForReportActive || badges.successForReport.enabled)
          && (!badges.otherBadgeForReportActive || badges.otherForReport.enabled)
          && (!badges.failureBadgeActive || (badges.failure.enabled && (!badges.failureBadgeForReportActive || badges.failureForReport.enabled)))) {
        valid = true
      }
    } else {
      valid = true
    }
    return valid
  }

  organiseTestSuitesForDisplay(testSuites: ConformanceTestSuite[]|undefined) {
    if (testSuites != undefined) {
      for (let testSuite of testSuites) {
        testSuite.expanded = true
      }
    }
  }

  toTestCaseGroupMap(testCaseGroups: ConformanceTestCaseGroup[]|undefined): Map<number, ConformanceTestCaseGroup>|undefined {
    if (testCaseGroups) {
      const testCaseGroupMap = new Map<number, ConformanceTestCaseGroup>()
      for (let group of testCaseGroups) {
        testCaseGroupMap.set(group.id, group)
      }
      return testCaseGroupMap
    } else {
      return undefined
    }
  }

  prepareTestCaseGroupPresentation(testCases: ConformanceTestCase[], groups: Map<number, ConformanceTestCaseGroup>|undefined) {
    let testCasesInGroup: ConformanceTestCase[] = []
    for (let testCase of testCases) {
      this.manageGroup(testCasesInGroup, testCase, groups)
    }
    this.closeGroup(testCasesInGroup, groups)
    if (groups && groups.size > 0) {
      let currentGroup: number|undefined = undefined
      for (let i = 0; i < testCases.length; i++) {
        const testCase = testCases[i]
        testCase.groupFirst = false
        testCase.groupLast = false
        if (testCase.group != undefined) {
          if (currentGroup == undefined) {
            testCase.groupFirst = true
            currentGroup = testCase.group
          } else if (testCase.group != currentGroup) {
            testCase.groupFirst = true
            testCases[i - 1].groupLast = true
            currentGroup = testCase.group
          }
          if (i == testCases.length - 1) {
            // This is the last test case
            testCase.groupLast = true
          }
        } else if (currentGroup != undefined) {
          testCases[i-1].groupLast = true
          currentGroup = undefined
        }
      }
    }
  }

  private manageGroup(currentGroup: ConformanceTestCase[], testCase: ConformanceTestCase, groups: Map<number, ConformanceTestCaseGroup>|undefined) {
    if (testCase.group == undefined) {
      testCase.resultToShow = testCase.result
      if (currentGroup.length > 0) {
        this.closeGroup(currentGroup, groups)
      }
    } else {
      if (currentGroup.length > 0 && currentGroup[0].group != testCase.group) {
        this.closeGroup(currentGroup, groups)
      }
      currentGroup.push(testCase)
    }
  }

  private closeGroup(currentGroup: ConformanceTestCase[], groups: Map<number, ConformanceTestCaseGroup>|undefined) {
    if (currentGroup.length > 0) {
      let groupTag: TagData|undefined
      if (currentGroup[0].group != undefined && groups) {
        const groupInfo = groups.get(currentGroup[0].group)!
        if (groupInfo.name) {
          groupTag = {
            name: groupInfo.name,
            description: groupInfo.description
          }
        }
      }
      let successCount = 0
      let warningCount = 0
      let failureCount = 0
      let incompleteCount = 0
      currentGroup.forEach((testCase) => {
        testCase.groupTag = groupTag
        if (!testCase.disabled && !testCase.optional) {
          switch (testCase.result) {
            case Constants.TEST_CASE_RESULT.SUCCESS: successCount++; break
            case Constants.TEST_CASE_RESULT.WARNING: warningCount++; break
            case Constants.TEST_CASE_RESULT.FAILURE: failureCount++; break
            default: incompleteCount++; break
          }
        }
      })
      let groupStatus = undefined
      if (successCount > 0) {
        groupStatus = Constants.TEST_CASE_RESULT.SUCCESS
      } else if (warningCount > 0) {
        groupStatus = Constants.TEST_CASE_RESULT.WARNING
      } else if (failureCount > 0) {
        groupStatus = Constants.TEST_CASE_RESULT.FAILURE
      } else if (incompleteCount > 0) {
        groupStatus = Constants.TEST_CASE_RESULT.UNDEFINED
      }
      if (groupStatus) {
        currentGroup.forEach((testCaseInGroup) => {
          testCaseInGroup.resultToShow = groupStatus
        })
      }
      currentGroup.splice(0, currentGroup.length)
    }
  }

  prepareConformanceStatementItemsForDisplay(items: ConformanceStatementItem[]) {
    if (items.length == 1) {
      // We only have one domain. Hide it unless the user has access to any domain.
      items[0].hidden = this.community?.domain != undefined
    }
    // Initialise item state.
    this.visitConformanceItems(items, (item) => {
      if (item.collapsed == undefined) {
        item.collapsed = false
      }
      if (item.items && item.items.length == 1) {
        item.items[0].collapsed = false
      }
      if (item.hidden == undefined) {
        item.hidden = false
      }
      item.filtered = true
    })
    return items
  }

  visitConformanceItems(items: ConformanceStatementItem[]|undefined, visitor: (item: ConformanceStatementItem) => any) {
    if (items) {
      for (let item of items) {
        visitor(item)
        this.visitConformanceItems(item.items, visitor)
      }
    }
  }

  setCookie(name:  string, value: string, expires?: Date) {
    const cookieOptions: CookieOptions = {
      path: this.cookiePath,
      sameSite: 'Strict',
      expires: expires
    }
    let protocol = window.location.protocol
    if (protocol && (protocol.toLowerCase().startsWith('https'))) {
      cookieOptions.secure = true
    }
    this.cookieService.set(name, value, cookieOptions.expires, cookieOptions.path, cookieOptions.domain, cookieOptions.secure, cookieOptions.sameSite)
  }

  recordLocationDataOrRequestedRoute(location: string) {
    const applied = this.applyRequestedRoute()
    if (!applied && location != '/home') {
      this.recordLocationData(location)
    }
  }

  private setLocationUser(userId: number) {
    if (this.locationData == undefined) {
      this.locationData = {}
    }
    this.locationData.user = userId
    if (sessionStorage) {
      sessionStorage.setItem(DataService.STORAGE_USER, userId.toString())
    }
  }

  private setLocationData(location: string, user: number|undefined, userIsOptional: boolean): void {
    /*
     * We record location data both as direct properties of this class as well as in the sessionStorage.
     * This is because the sessionStorage, even if synchronous does not always flush its state in time for
     * a read that follows immediately after. This means that if we write to the session storage and then
     * immediately read from it, we may not see the change. This happens on rare occasions but to avoid it
     * altogether we also keep a copy as direct properties (i.e. the sessionStorage is only used if e.g. we
     * are coming from a page refresh).
     */
    if (this.locationData == undefined) {
      this.locationData = {}
    }
    this.locationData.user = user
    this.locationData.userOptional = userIsOptional
    this.locationData.location = location
    if (sessionStorage) {
      sessionStorage.setItem(DataService.STORAGE_LOCATION, location)
      if (user) {
        sessionStorage.setItem(DataService.STORAGE_USER, user.toString())
      }
      if (userIsOptional) {
        sessionStorage.setItem(DataService.STORAGE_USER_OPTIONAL, "true")
      }
    }
  }

  private getLocationData(): LocationData {
    if (this.locationData == undefined) {
      if (sessionStorage) {
        const location = sessionStorage.getItem(DataService.STORAGE_LOCATION)
        const user = sessionStorage.getItem(DataService.STORAGE_USER)
        const userIsOptional = sessionStorage.getItem(DataService.STORAGE_USER_OPTIONAL)
        this.locationData = {
          location: (location == null)?undefined:location,
          user: (user == null)?undefined:Number(user),
          userOptional: (userIsOptional == undefined)?undefined:(userIsOptional == "true")
        }
      } else {
        this.locationData = {}
      }
    }
    return this.locationData
  }

  removeLocationData(): void {
    this.locationData = {}
    if (sessionStorage) {
      sessionStorage.removeItem(DataService.STORAGE_LOCATION)
      sessionStorage.removeItem(DataService.STORAGE_USER)
      sessionStorage.removeItem(DataService.STORAGE_USER_OPTIONAL)
    }
  }

  recordLocationData(location: string) {
    this.setLocationData(location, this.user?.id, false)
  }

  checkLocationUser(): number|undefined {
    return this.getLocationData().user
  }

  retrieveLocationData(currentUserId: number): string|undefined {
    const locationData = this.getLocationData()
    if (locationData.location && (locationData.userOptional == true || (locationData.user && currentUserId != undefined && locationData.user == currentUserId))) {
      this.removeLocationData()
      return locationData.location
    } else {
      this.removeLocationData()
      return undefined
    }
  }

  recordLoginOption(option: string) {
    this.loginOption = option
    this.cookieService.set(DataService.COOKIE_LOGIN_OPTION, option, undefined, "/")
  }

  retrieveLoginOption(): string|undefined {
    let optionToReturn: string|undefined
    if (this.loginOption) {
      optionToReturn = this.loginOption
    } else {
      const option = this.cookieService.get(DataService.COOKIE_LOGIN_OPTION)
      if (option) {
        optionToReturn = option
      }
    }
    return optionToReturn
  }

  clearLoginOption() {
    this.loginOption = undefined
    this.cookieService.delete(DataService.COOKIE_LOGIN_OPTION, "/")
  }

  applyRequestedRoute(): boolean {
    let hasRequestedRoute = false
    const requestedUrl = this.cookieService.get(DataService.COOKIE_REQUESTED_URL)
    if (requestedUrl && requestedUrl.length > 0) {
      this.cookieService.delete(DataService.COOKIE_REQUESTED_URL, "/")
      let requestedPath: string|undefined
      if (requestedUrl.indexOf("://") != -1) {
        // This is a complete URL.
        const currentUrl = window.location.href
        const hashIndex = currentUrl.indexOf("#")
        let baseUrl: string
        if (hashIndex != -1) {
          baseUrl = currentUrl.substring(0, hashIndex)
        } else {
          baseUrl = currentUrl
        }
        if (requestedUrl.startsWith(baseUrl)) {
          requestedPath = requestedUrl.substring(baseUrl.length)
        }
      } else if (requestedUrl.startsWith("/app")) {
        requestedPath = requestedUrl.substring(requestedUrl.indexOf("/app")+4)
      } else {
        requestedPath = requestedUrl
      }
      if (requestedPath && requestedPath.length > 1) {
        if (requestedPath.charAt(0) == "/") {
          requestedPath = requestedPath.substring(1)
        }
        const firstSlashIndex = requestedPath.indexOf("/")
        if (firstSlashIndex != -1) {
          // The first part of the URL is the user ID.
          const userIdPart = requestedPath.substring(0, firstSlashIndex)
          const pathPart = requestedPath.substring(firstSlashIndex)
          this.setLocationData(pathPart, Number(userIdPart), true)
          hasRequestedRoute = true
        }
      }
    }
    return hasRequestedRoute
  }

  private replaceLinkSection(link: string, basePart: string, userIdPart: string, routePath?: string) {
    const index = link.indexOf(basePart)
    if (index != -1) {
      const before = link.substring(0, index)
      const after = link.substring(index + basePart.length)
      link = before + userIdPart
      if (routePath) {
        if (routePath.startsWith("/")) {
          link += routePath.substring(1)
        } else {
          link += routePath
        }
      } else {
        if (after.startsWith("/")) {
          link += after.substring(1)
        } else {
          link += after
        }
      }
    }
    return link
  }

  copyExternalLink(parameters?: Record<string, string>, routePath?: string): Observable<string|undefined> {
    if (this.user?.id) {
      let externalLocation = window.location.href
      externalLocation = this.replaceLinkSection(externalLocation, "/#/", `/${this.user.id}/`, routePath)
      externalLocation = this.replaceLinkSection(externalLocation, "#/", `/${this.user.id}/`, routePath)
      if (parameters) {
        let queryString = ""
        let first = true
        Object.entries(parameters).forEach((param) => {
          // Check to see if the parameter is already present, and if so replace it.
          const regExp = new RegExp(`(.+[&?]?${param[0]}=)([a-zA-z0-9\-\_]+)(&?.*)`, 'g')
          if (externalLocation.match(regExp)) {
            externalLocation = externalLocation.replace(regExp, `$1${param[1]}$3`)
          } else {
            // Append to new querystring.
            if (first) {
              first = false
            } else {
              queryString += "&"
            }
            queryString += `${param[0]}=${encodeURIComponent(param[1])}`
          }
        })
        if (queryString.length > 0) {
          if (externalLocation.indexOf("?") == -1) {
            externalLocation += `?${queryString}`
          } else {
            externalLocation += `&${queryString}`
          }
        }
      }
      return this.copyToClipboard(externalLocation)
    } else {
      return of(undefined)
    }
  }

  triggerExpressionTypeLabel(expressionType: number): string {
    switch (expressionType) {
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.TEST_CASE_IDENTIFIER: return this.i18n.t('common.term.testCase')
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.TEST_SUITE_IDENTIFIER: return this.i18n.t('common.term.testSuite')
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ACTOR_IDENTIFIER: return this.labelActor()
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SPECIFICATION_NAME: return this.labelSpecification()
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SYSTEM_NAME: return this.labelSystem()
      case Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ORGANISATION_NAME: return this.labelOrganisation()
      default: return ''
    }
  }

  determineOutputMessageType(result: string) {
    let outputMessageType: string
    if (result == Constants.TEST_CASE_RESULT.SUCCESS) {
      outputMessageType = 'success'
    } else if (result == Constants.TEST_CASE_RESULT.FAILURE) {
      outputMessageType = 'danger'
    } else {
      outputMessageType = 'info'
    }
    return outputMessageType
  }

  clearImplicitCommunity() {
    this.cookieService.delete("implicitCommunity")
  }

  setImplicitCommunity(communityId?: number) {
    if (this.isSystemAdmin && communityId != undefined) {
      this.setCookie("implicitCommunity", communityId.toString())
    }
  }

  testServiceTypeLabel(serviceType: number) {
    switch (serviceType) {
      case Constants.TEST_SERVICE_TYPE.MESSAGING: return this.i18n.t('enum.testServiceType.messaging')
      case Constants.TEST_SERVICE_TYPE.PROCESSING: return this.i18n.t('enum.testServiceType.processing')
      case Constants.TEST_SERVICE_TYPE.VALIDATION: return this.i18n.t('enum.testServiceType.validation')
      default: throw new Error('Unknown service type ['+serviceType+']')
    }
  }

  testServiceApiTypeLabel(apiType: number) {
    switch (apiType) {
      case Constants.TEST_SERVICE_API_TYPE.SOAP: return 'SOAP'
      case Constants.TEST_SERVICE_API_TYPE.REST: return 'REST'
      default: throw new Error('Unknown service API type ['+apiType+']')
    }
  }

  testServiceAuthTokenPasswordType(passwordType: number) {
    switch (passwordType) {
      case Constants.TEST_SERVICE_AUTH_TOKEN_PASSWORD_TYPE.DIGEST: return this.i18n.t('enum.testServicePasswordType.digest')
      case Constants.TEST_SERVICE_AUTH_TOKEN_PASSWORD_TYPE.TEXT: return this.i18n.t('enum.testServicePasswordType.text')
      default: throw new Error('Unknown service auth token password type ['+passwordType+']')
    }
  }

  updateMenuItemStatus(item: MenuItem, status: MenuItemStatus) {
    this.menuItemStatus.set(item, status)
    this.onMenuItemStatusChangeSource.next({
      menuItem: item,
      status: status
    })
  }

  getMenuItemStatusMap() {
    return this.menuItemStatus
  }

  signalButtonPopup(source: any) {
    this.onButtonPopupOpenSource.next(source)
  }

  clearAllDisplayStates() {
    if (sessionStorage) {
      const keySet = new Set<string>()
      for (let i= 0; i < sessionStorage.length; i++) {
        const key = sessionStorage.key(i)
        if (key && key.startsWith(Constants.DISPLAY_STATE_KEY_PREFIX)) {
          keySet.add(key)
        }
      }
      keySet.forEach(key => {
        sessionStorage.removeItem(key)
      })
    }
  }

  generateApiKeyValue() {
    const chars = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ';
    const bytes = crypto.getRandomValues(new Uint8Array(32));
    const next = () => chars[bytes[i++] % 36];
    let i = 0;
    return (
      Array.from({ length: 8 }, next).join('') + 'X' +
      Array.from({ length: 4 }, next).join('') + 'X' +
      Array.from({ length: 4 }, next).join('') + 'X' +
      Array.from({ length: 4 }, next).join('') + 'X' +
      Array.from({ length: 12 }, next).join('')
    );
  }

  setDefaultPageSize(pageSize: number) {
    if (this.defaultPagingTableSize != pageSize) {
      this.defaultPagingTableSize = pageSize
      this.onPageSizeChangeSource.next(pageSize)
    }
  }

  setSessionColumnPreference(key: string, value: string) {
    if (this.sessionColumnPrefs[key] !== value) {
      this.sessionColumnPrefs[key] = value
      this.sessionColumnsChangeSource.next({ key, value })
    }
  }

  getSessionColumnPreference(key: string): string {
    return this.sessionColumnPrefs[key] ?? ''
  }

  setMenuVisibility(visible: boolean) {
    if (this.menuVisibility != visible) {
      this.menuVisibility = visible
      this.menuVisibilityChangeSource.next(visible)
    }
  }

  setHomePageType(homePageType: number) {
    this.homePageType = homePageType
  }

  setConformanceStatementDetailVisibility(visible: boolean) {
    if (this.conformanceStatementDetailVisibility != visible) {
      this.conformanceStatementDetailVisibility = visible
      this.conformanceStatementDetailVisibilityChangeSource.next(visible)
    }
  }

  setStatementsListView(listView: boolean) {
    if (this.statementsListView != listView) {
      this.statementsListView = listView
      this.statementsListViewChangeSource.next(listView)
    }
  }

  setMessagesSplitView(splitView: boolean) {
    if (this.messagesSplitView != splitView) {
      this.messagesSplitView = splitView
      this.messagesSplitViewChangeSource.next(splitView)
    }
  }

  togglePrepareForShutdown(enable: boolean) {
    this.configuration.preparingForShutdown = enable
    this.preparingForShutdownSource.next(this.configuration.preparingForShutdown)
  }

  /**
   * Apply a configuration update pushed by the server over the SSE channel (see ServerEventService), e.g. to pick up
   * a change made by another user (or by another one of this user's own tabs), or to catch up after a reconnect -
   * which may replay the full configuration, e.g. across a server restart (see ServerEventManager on the server
   * side, which always sends the complete configuration rather than a partial one).
   *
   * Every key present in the update is compared to the current value (arrays compared by content) and, if different,
   * applied directly onto the existing (mutated, not replaced) configuration object, so that every consumer of
   * `dataService.configuration` - whether reading it directly/through a template binding, or via a component field
   * captured once at load time, which will pick up the change on its next navigation - reflects it.
   *
   * A handful of keys additionally require a side effect beyond the plain assignment - these are triggered once
   * below, only when the key's value actually changed.
   */
  updateConfiguration(update: Partial<AppConfigurationProperties>) {
    const changedKeys = Utils.applyChangedKeys(this.configuration, update)
    if (changedKeys.includes('emailAttachmentsAllowedTypes')) {
      this.applyAcceptedEmailAttachmentTypes()
    }
    if (changedKeys.includes('preparingForShutdown')) {
      this.togglePrepareForShutdown(this.configuration.preparingForShutdown)
    }
    if (changedKeys.includes('defaultLanguage') || changedKeys.includes('availableLanguages')) {
      this.languageSettingsChangeSource.next()
    }
  }

  /**
   * As updateConfiguration, but for a partial update of a single community's live configuration pushed.
   * Only the properties present in the update are applied.
   */
  updateCommunityConfiguration(update: Partial<Community> & {id: number}) {
    if (this.community?.id != update.id) {
      return
    }
    const changedKeys = Utils.applyChangedKeys(this.community, update)
    if (changedKeys.includes('allowCommunityView')) {
      this.showCommunityViewMenu = !this.isCommunityAdmin && !this.isSystemAdmin && this.community.allowCommunityView
    }
    if (changedKeys.includes('languages')) {
      // The languages available to the community's users changed (the language in use may no longer be one of them).
      this.languageSettingsChangeSource.next()
    }
  }

  /**
   * Applies the custom labels of a community. A no-op if the labels are not for the community currently cached on
   * this session.
   */
  updateCommunityLabels(communityId: number, labels: TypedLabelConfig[]) {
    if (this.community?.id == communityId) {
      this.setupLabels(labels)
    }
  }

  serializeTags(tags: TagData[]|undefined): string | undefined {
    if (tags && tags.length > 0) {
      const cleanTags = tags.map(tag => {
        const copy = {...tag} as TagData;
        delete copy.id;
        delete copy.translations; // Translations of tags travel separately with the entity's translations.
        return copy;
      })
      return JSON.stringify(cleanTags);
    }
    return undefined;
  }

  retrieveCachedDomainTags(id: number): TagData[]|undefined {
    return this.retrieveCachedTags(id, Constants.SESSION_DATA.CACHED_TAGS_DOMAIN_ID, Constants.SESSION_DATA.CACHED_TAGS_DOMAIN_VALUE)
  }

  retrieveCachedCommunityTags(id: number): TagData[]|undefined {
    return this.retrieveCachedTags(id, Constants.SESSION_DATA.CACHED_TAGS_COMMUNITY_ID, Constants.SESSION_DATA.CACHED_TAGS_COMMUNITY_VALUE)
  }

  cacheDomainTags(id: number, tags: TagData[]|undefined) {
    return this.cacheTags(id, tags, Constants.SESSION_DATA.CACHED_TAGS_DOMAIN_ID, Constants.SESSION_DATA.CACHED_TAGS_DOMAIN_VALUE)
  }

  cacheCommunityTags(id: number, tags: TagData[]|undefined) {
    return this.cacheTags(id, tags, Constants.SESSION_DATA.CACHED_TAGS_COMMUNITY_ID, Constants.SESSION_DATA.CACHED_TAGS_COMMUNITY_VALUE)
  }

  private retrieveCachedTags(id: number, idKey: string, valueKey: string): TagData[]|undefined {
    let cachedTags: TagData[]|undefined
    if (sessionStorage) {
      const cachedIdEntry = sessionStorage.getItem(idKey)
      if (cachedIdEntry != null && Number(cachedIdEntry) === id) {
        // Cached tags found and match what we need
        const cachedTagsEntry = sessionStorage.getItem(valueKey)
        if (cachedTagsEntry) {
          cachedTags = JSON.parse(cachedTagsEntry)
        }
      }
    }
    return cachedTags
  }

  private cacheTags(id: number, tags: TagData[]|undefined, idKey: string, valueKey: string) {
    if (sessionStorage) {
      sessionStorage.setItem(idKey, id.toString())
      sessionStorage.setItem(valueKey, JSON.stringify((tags == undefined)?[]:tags))
    }
  }

}
