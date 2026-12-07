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

import {Component, OnInit, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import {USER_ROLE_KEY} from 'src/app/pages/admin/user-management/user-form/user-role-keys';
import {ActivatedRoute, Router} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {OptionalCustomPropertyFormData} from 'src/app/components/optional-custom-property-form/optional-custom-property-form-data.type';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {OrganisationService} from 'src/app/services/organisation.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {UserService} from 'src/app/services/user.service';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {TableColumns} from 'src/app/common/table-columns';
import {User} from 'src/app/types/user.type';
import {OrganisationFormData} from '../organisation-form/organisation-form-data';
import {SystemService} from 'src/app/services/system.service';
import {System} from 'src/app/types/system';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {ValidationState} from 'src/app/types/validation-state';
import {CommunityService} from 'src/app/services/community.service';
import {distinctUntilChanged, forkJoin, map, Observable, of, skip} from 'rxjs';
import {CustomContent} from 'src/app/types/custom-content';
import {CustomContentService} from 'src/app/services/custom-content.service';
import {NavigationTarget} from 'src/app/types/navigation-target';
import {OrganisationFormComponent} from '../organisation-form/organisation-form.component';
import {BaseTabbedComponent} from '../../../../base-tabbed-component';
import {PagingEvent} from 'src/app/components/paging-controls/paging-event';
import {TableApi} from 'src/app/components/table/table-api';
import {ApiKeyInfoState} from 'src/app/components/api-key-info/api-key-info-state';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {MergeOrganisationModalComponent} from 'src/app/modals/merge-organisation-modal/merge-organisation-modal.component';
import {MergeResult} from 'src/app/modals/merge-organisation-modal/merge-result';
import {CopyTestSetupModalComponent} from 'src/app/modals/copy-test-setup-modal/copy-test-setup-modal.component';
import {TestSetupCopyOptions} from 'src/app/types/test-setup-copy-options';
import {Organisation} from 'src/app/types/organisation.type';

@Component({
    selector: 'app-organisation-details',
    templateUrl: './organisation-details.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class OrganisationDetailsComponent extends BaseTabbedComponent implements OnInit {

  @ViewChild("systemsTable") systemsTable?: TableApi
  @ViewChild("usersTable") usersTable?: TableApi

  orgId!: number
  communityId!: number
  organisation: Partial<OrganisationFormData> = {}
  /** The persisted template flag (the one in organisation is bound to the form's checkbox). */
  private savedTemplate = false
  propertyData: OptionalCustomPropertyFormData = {
    properties: [],
    edit: false,
    propertyType: 'organisation'
  }
  users: User[] = []
  systems: System[] = []
  usersPage = 1
  systemsPage = 1
  usersTotal = 0
  systemsTotal = 0
  usersRefreshing = false
  systemsRefreshing = false
  landingPages: CustomContent[] = []
  legalNotices: CustomContent[] = []
  errorTemplates: CustomContent[] = []
  usersStatus = {status: Constants.STATUS.NONE}
  systemsStatus = {status: Constants.STATUS.NONE}
  userColumns: TableColumnDefinition[] = []
  systemColumns: TableColumnDefinition[] = [
    { field: 'sname', title: this.i18n.t('common.term.shortName') },
    { field: 'fname', title: this.i18n.t('common.term.fullName') },
    { field: 'description', title: this.i18n.t('common.term.description') },
    { field: 'version', title: this.i18n.t('common.term.version') }
  ]
  loaded = false
  savePending = false
  deletePending = false
  @ViewChild('form') form?: OrganisationFormComponent
  showAdminInfo!: boolean
  showBackButton!: boolean
  private viewReturnTarget?: string
  showLandingPage!: boolean
  showCreateUser!: boolean
  showCreateSystem!: boolean
  showUsersTab!: boolean
  readonly!: boolean
  apiInfoVisible?: boolean
  fromCommunityManagement?: boolean
  formDataLoaded = false
  formDataUpdated = false
  validation = new ValidationState()
  apiKeyState?: ApiKeyInfoState
  // Not a constructor parameter to avoid affecting subclasses.
  private readonly modalService = inject(NgbModal)

  constructor(
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly organisationService: OrganisationService,
    private readonly userService: UserService,
    public readonly dataService: DataService,
    protected readonly popupService: PopupService,
    protected readonly routingService: RoutingService,
    private readonly systemService: SystemService,
    private readonly communityService: CommunityService,
    private readonly customContentService: CustomContentService,
    router: Router,
    route: ActivatedRoute
  ) {
    super(router, route)
  }

  ngAfterViewInit(): void {
    super.ngAfterViewInit()
    this.updateFormData()
  }

  loadTab(tabIndex: number) {
    if (tabIndex == Constants.TAB.ORGANISATION.SYSTEMS) {
      this.showSystems();
    } else if (tabIndex == Constants.TAB.ORGANISATION.USERS) {
      this.showUsers();
    } else {
      this.showApiInfo()
    }
  }

  private updateFormData() {
    if (this.form && this.formDataLoaded && !this.formDataUpdated) {
      this.formDataUpdated = true
      this.form.dataLoaded()
    }
  }

  protected getOrganisationId() {
    return Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
  }

  protected getCommunityId() {
    return Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
  }

  protected isShowAdminInfo() {
    return true
  }

  protected isShowLandingPage() {
    return false
  }

  protected isReadonly() {
    return false
  }

  protected showUserStatus() {
    return true
  }

  protected isApiInfoVisible() {
    return this.dataService.configuration.automationApiEnabled
  }

  protected isShowCreateUser() {
    return true
  }

  protected isShowCreateSystem() {
    return true
  }

  protected breadcrumbInit() {
    this.routingService.organisationBreadcrumbs(this.communityId, this.orgId, this.organisation.sname!)
  }

  protected isShowUsersTab() {
    return true
  }

  ngOnInit(): void {
    this.initialise()
    // The component instance is reused when navigating from one organisation to another (e.g. after merging
    // organisations), in which case the previous organisation's state must be discarded.
    this.route.paramMap.pipe(
      map(params => params.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID)),
      distinctUntilChanged(),
      skip(1)
    ).subscribe(() => this.reset())
  }

  private reset() {
    this.loaded = false
    this.formDataLoaded = false
    this.formDataUpdated = false
    this.organisation = {}
    this.savedTemplate = false
    this.users = []
    this.systems = []
    this.usersStatus.status = Constants.STATUS.NONE
    this.systemsStatus.status = Constants.STATUS.NONE
    this.propertyData.properties = []
    this.propertyData.edit = false
    this.apiKeyState = undefined
    this.initialise()
    this.showTab()
  }

  private initialise(): void {
    this.fromCommunityManagement = this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID)
    this.orgId = this.getOrganisationId()
    this.organisation.id = this.orgId
    this.communityId = this.getCommunityId()
    this.showAdminInfo = this.isShowAdminInfo()
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.showBackButton = this.showAdminInfo || this.viewReturnTarget != undefined
    this.showLandingPage = this.isShowLandingPage()
    this.readonly = this.isReadonly()
    this.showCreateUser = this.isShowCreateUser()
    this.showCreateSystem = this.isShowCreateSystem()
    this.showUsersTab = this.isShowUsersTab()
    const viewPropertiesParam = this.route.snapshot.queryParamMap.get(Constants.NAVIGATION_QUERY_PARAM.VIEW_PROPERTIES)
    if (viewPropertiesParam != undefined) {
      this.propertyData.edit = Boolean(viewPropertiesParam)
    }
    this.userColumns = []
    this.userColumns.push({ field: 'name', title: this.i18n.t('common.term.name') })
    if (this.dataService.configuration.ssoEnabled) {
      this.userColumns.push({ field: 'email', title: this.i18n.t('common.term.email') })
    } else {
      this.userColumns.push({ field: 'email', title: this.i18n.t('common.term.username') })
    }
    this.userColumns.push(TableColumns.userRole())
    if (this.showUserStatus()) {
      this.userColumns.push(TableColumns.userStatus())
    }
    this.propertyData.owner = this.organisation.id
    this.apiInfoVisible = this.isApiInfoVisible()
    // Load form data
    const organisation$ = this.organisationService.getOrganisationById(this.orgId)
    const properties$ = this.communityService.getOrganisationParameterValues(this.organisation.id)
    // Landing pages, legal notices and error templates are retrieved together (only landing pages if that is all that is needed).
    let customContent$: Observable<CustomContent[]> = of([])
    if (this.showAdminInfo) {
      customContent$ = this.customContentService.getCustomContentByCommunity(this.communityId)
    } else if (this.showLandingPage) {
      customContent$ = this.customContentService.getCustomContentByCommunity(this.communityId, [Constants.CUSTOM_CONTENT_TYPE.LANDING_PAGE])
    }
    const documentation$ = this.communityService.getPropertyDocumentation(this.communityId, 'organisation')
    forkJoin([organisation$, properties$, customContent$, documentation$]).subscribe((data) => {
      this.organisation = data[0]
      this.savedTemplate = this.organisation.template === true
      if (this.organisation.landingPage == null) this.organisation.landingPage = undefined
      if (this.organisation.errorTemplate == null) this.organisation.errorTemplate = undefined
      if (this.organisation.legalNotice == null) this.organisation.legalNotice = undefined
      this.apiKeyState = {
        organisationId: this.orgId,
        organisationName: this.organisation.fname,
        adminOrganisation: this.organisation.adminOrganization === true,
        communityId: this.communityId,
        status: Constants.STATUS.NONE
    }
      this.breadcrumbInit()
      this.propertyData.properties = data[1]
      this.landingPages = data[2].filter(x => x.type == Constants.CUSTOM_CONTENT_TYPE.LANDING_PAGE)
      this.legalNotices = data[2].filter(x => x.type == Constants.CUSTOM_CONTENT_TYPE.LEGAL_NOTICE)
      this.errorTemplates = data[2].filter(x => x.type == Constants.CUSTOM_CONTENT_TYPE.ERROR_TEMPLATE)
      this.propertyData.documentation = data[3].organisation
      this.formDataLoaded = true
      this.updateFormData()
    }).add(() => {
      this.loaded = true
    })
  }

  protected getUsers(pagingInfo: PagingEvent) {
    return this.userService.searchUsersByOrganisation(this.orgId, pagingInfo.targetPage, pagingInfo.targetPageSize)
  }

  showUsers() {
    if (this.usersStatus.status == Constants.STATUS.NONE) {
      this.queryUsers({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    } else {
      this.updateUsersPagination(this.usersPage, this.usersTotal)
    }
  }

  showSystems() {
    if (this.systemsStatus.status == Constants.STATUS.NONE) {
      this.querySystems({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    } else {
      this.updateSystemsPagination(this.systemsPage, this.systemsTotal)
    }
  }

  queryUsers(pagingInfo: PagingEvent) {
    if (this.usersStatus.status == Constants.STATUS.FINISHED) {
      this.usersRefreshing = true
    } else {
      this.usersStatus.status = Constants.STATUS.PENDING
    }
    this.getUsers(pagingInfo).subscribe((data) => {
      this.users = data.data
      for (let user of this.users) {
        user.ssoStatusText = this.dataService.userStatus(user.ssoStatus)
        user.roleText = this.i18n.t(USER_ROLE_KEY[user.role!])
      }
      this.updateUsersPagination(pagingInfo.targetPage, data.count!)
    }).add(() => {
      this.usersRefreshing = false
      this.usersStatus.status = Constants.STATUS.FINISHED
    })
  }

  querySystems(pagingInfo: PagingEvent) {
    if (this.systemsStatus.status == Constants.STATUS.FINISHED) {
      this.systemsRefreshing = true
    } else {
      this.systemsStatus.status = Constants.STATUS.PENDING
    }
    this.systemService.searchSystemsByOrganisation(this.orgId, pagingInfo.targetPage, pagingInfo.targetPageSize)
      .subscribe((data) => {
        this.systems = data.data
        this.updateSystemsPagination(pagingInfo.targetPage, data.count!)
      })
      .add(() => {
        this.systemsRefreshing = false
        this.systemsStatus.status = Constants.STATUS.FINISHED
      })
  }

  private updateUsersPagination(page: number, count: number) {
    this.usersTable?.getPagingControls()?.updateStatus(page, count)
    this.usersPage = page
    this.usersTotal = count
  }

  private updateSystemsPagination(page: number, count: number) {
    this.systemsTable?.getPagingControls()?.updateStatus(page, count)
    this.systemsPage = page
    this.systemsTotal = count
  }

  doUserPaging(event: PagingEvent) {
    this.queryUsers(event)
    if (event.pageSizeChanged) {
      this.systemsStatus.status = Constants.STATUS.NONE
    }
  }

  doSystemPaging(event: PagingEvent) {
    this.querySystems(event)
    if (event.pageSizeChanged) {
      this.usersStatus.status = Constants.STATUS.NONE
    }
  }

  deleteOrganisation() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.organisation.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.organisationService.deleteOrganisation(this.orgId)
      .subscribe(() => {
        this.cancelDetailOrganisation()
        this.popupService.success(this.i18n.t('admin.organisation.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  /** Merging is only offered to Test Bed and community administrators in the community management screens, and never for the administrator's own, administration or template organisations. */
  mergeVisible() {
    return this.showAdminInfo && this.fromCommunityManagement === true && this.organisation.id != undefined
      && this.organisation.adminOrganization !== true && this.organisation.template !== true
      && this.orgId != this.dataService.vendor?.id
  }

  mergeOrganisation() {
    const modal = this.modalService.open(MergeOrganisationModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as MergeOrganisationModalComponent
    modalInstance.organisation = this.organisation as Organisation
    modalInstance.communityId = this.communityId
    modal.closed.subscribe((result: MergeResult) => {
      if (result.operation == Constants.MERGE_OPERATION.MERGE_ORGANISATIONS) {
        // The current organisation no longer exists.
        void this.routingService.toOrganisationDetails(this.communityId, result.organisationId)
      } else {
        // Refresh the organisation's systems.
        this.systemsStatus.status = Constants.STATUS.NONE
        this.showSystems()
      }
    })
  }

  /** Copying a test setup is only offered to Test Bed and community administrators in the community management screens. */
  copyTestSetupVisible() {
    return this.showAdminInfo && !this.readonly && this.organisation.id != undefined
  }

  copyTestSetup() {
    const modal = this.modalService.open(CopyTestSetupModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as CopyTestSetupModalComponent
    modalInstance.targetId = this.orgId
    modalInstance.communityId = this.communityId
    modal.closed.subscribe((options: TestSetupCopyOptions) => {
      if (options.organisationProperties) {
        // Show the copied property values.
        this.communityService.getOrganisationParameterValues(this.orgId).subscribe((properties) => {
          this.propertyData.properties = properties
        })
      }
      if (options.systems) {
        // The organisation's systems (and their API keys) have been replaced.
        this.systemsStatus.status = Constants.STATUS.NONE
        if (this.apiKeyState) {
          // A new state object (without the loaded keys) makes the API keys view reload.
          const { organisationId, organisationName, adminOrganisation, communityId } = this.apiKeyState
          this.apiKeyState = { organisationId, organisationName, adminOrganisation, communityId, status: Constants.STATUS.NONE }
        }
        this.showTab()
      }
    })
  }

  get selfRegInfoKey(): string|undefined {
    // Only in community management (showAdminInfo is false for the user's own organisation).
    if (this.showAdminInfo && this.dataService.configuration.registrationEnabled) {
      if (this.organisation.selfRegistrationDefault) {
        return this.savedTemplate ? 'admin.organisation.selfRegDefaultAndTemplateInfo' : 'admin.organisation.selfRegDefaultInfo'
      } else if (this.savedTemplate) {
        return 'admin.organisation.selfRegTemplateInfo'
      }
    }
    return undefined
  }

  saveDisabled() {
    return !(this.textProvided(this.organisation.sname) && this.textProvided(this.organisation.fname) && (!this.dataService.configuration.registrationEnabled || (!this.organisation.template || this.textProvided(this.organisation.templateName))) && (!this.propertyData.edit || this.dataService.customPropertiesValid(this.propertyData.properties)))
  }

  doUpdate() {
    this.validation.clearErrors()
    this.savePending = true
    const templateToSave = this.organisation.template === true
    this.organisationService.updateOrganisation(this.orgId, this.organisation.sname!, this.organisation.fname!, this.organisation.landingPage, this.organisation.legalNotice, this.organisation.errorTemplate, this.organisation.template!, this.organisation.templateName, this.propertyData.edit, this.propertyData.properties, this.dataService.dataTranslationsSupported ? this.organisation.translations : undefined)
    .subscribe((result) => {
      if (this.isErrorDescription(result)) {
        this.validation.applyError(result)
      } else {
        this.savedTemplate = templateToSave
        this.popupService.success(this.i18n.t('admin.organisation.updated'))
        this.dataService.breadcrumbUpdate({ id: this.orgId, type: BreadcrumbType.organisation, label: this.organisation.sname })
      }
    }).add(() => {
      this.savePending = false
    })
  }

  /** Only navigational when row selection is itself allowed (see [allowSelect]="showCreateUser") -
   * users without user-management permission cannot view other users' details. */
  userRowTarget = (user: User): NavigationTarget|undefined => {
    if (!this.showCreateUser) {
      return undefined
    }
    if (user.id == this.dataService.user?.id) {
      return this.routingService.linkToProfile()
    } else if (this.fromCommunityManagement) {
      return this.routingService.linkToOrganisationUser(this.communityId, this.orgId, user.id!)
    } else {
      return this.routingService.linkToOwnOrganisationUser(user.id!)
    }
  }

  cancelDetailOrganisation() {
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      void this.routingService.toCommunity(this.communityId, Constants.TAB.COMMUNITY.ORGANISATIONS)
    })
  }

  manageOrganisationTestsTarget(): NavigationTarget {
    if (this.orgId == this.dataService.vendor?.id) {
      return this.routingService.linkToOwnConformanceStatements(this.orgId)
    } else {
      return this.routingService.linkToConformanceStatements(this.communityId, this.orgId)
    }
  }

  createUserTarget(): NavigationTarget {
    if (this.fromCommunityManagement) {
      return this.routingService.linkToCreateOrganisationUser(this.communityId, this.organisation.id!)
    } else {
      return this.routingService.linkToCreateOwnOrganisationUser()
    }
  }

  systemRowTarget = (system: System): NavigationTarget => {
    if (this.fromCommunityManagement) {
      return this.routingService.linkToSystemDetails(this.communityId, this.orgId, system.id)
    } else {
      return this.routingService.linkToOwnSystemDetails(system.id)
    }
  }

  createSystemTarget(): NavigationTarget {
    if (this.fromCommunityManagement) {
      return this.routingService.linkToCreateSystem(this.communityId, this.orgId)
    } else {
      return this.routingService.linkToCreateOwnSystem()
    }
  }

  showApiInfo() {
    // No action needed
  }

}
