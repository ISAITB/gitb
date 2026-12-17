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

import {AfterViewInit, Component, EventEmitter, OnDestroy, OnInit, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import {BreadcrumbService} from 'src/app/services/breadcrumb.service';
import {ActivatedRoute, Router} from '@angular/router';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {CdkDragDrop, moveItemInArray} from '@angular/cdk/drag-drop';
import {Constants} from 'src/app/common/constants';
import {CommunityService} from 'src/app/services/community.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {OrganisationService} from 'src/app/services/organisation.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {TriggerService} from 'src/app/services/trigger.service';
import {TestFlagService} from 'src/app/services/test-flag.service';
import {UserService} from 'src/app/services/user.service';
import {Community} from 'src/app/types/community';
import {Domain} from 'src/app/types/domain';
import {Organisation} from 'src/app/types/organisation.type';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {TableColumns} from 'src/app/common/table-columns';
import {Trigger} from 'src/app/types/trigger';
import {TestFlag} from 'src/app/types/test-flag';
import {User} from 'src/app/types/user.type';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {ValidationState} from 'src/app/types/validation-state';
import {concatMap, EMPTY, Observable, of} from 'rxjs';
import {ResourceActions} from 'src/app/components/resource-management-tab/resource-actions';
import {FileData} from 'src/app/types/file-data.type';
import {CommunityResourceService} from 'src/app/services/community-resource.service';
import {PagingEvent} from 'src/app/components/paging-controls/paging-event';
import {TableApi} from 'src/app/components/table/table-api';
import {BaseTabbedComponent} from '../../../../base-tabbed-component';
import {ResourceState} from 'src/app/components/resource-management-tab/resource-state';
import {UserPreferences} from 'src/app/types/user-preferences';
import {TagData} from 'src/app/types/tag-data';
import {CustomContentState} from 'src/app/types/custom-content-state';
import {DisplayState} from 'src/app/types/display-state';
import {NavigationTarget} from 'src/app/types/navigation-target';
import {CreateEditTestFlagModalComponent} from 'src/app/modals/create-edit-test-flag-modal/create-edit-test-flag-modal.component';

/** Persisted search/sort/paging state for the Organisations tab - restored when returning here
 * (e.g. via Back from an organisation's detail page) so the list looks the same as when left. */
interface CommunityOrganisationsListState {
  filter?: string
  sortColumn: string
  sortOrder: string
  sortByCreationOrder: string
}

@Component({
    selector: 'app-community-details',
    templateUrl: './community-details.component.html',
    styleUrls: ['./community-details.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityDetailsComponent extends BaseTabbedComponent implements OnInit, AfterViewInit, OnDestroy {

  private readonly breadcrumbService = inject(BreadcrumbService)

  @ViewChild("organisationTable") organisationTable?: TableApi
  @ViewChild("adminsTable") adminsTable?: TableApi
  @ViewChild("triggersTable") triggersTable?: TableApi
  @ViewChild("testFlagsTable") testFlagsTable?: TableApi

  community!: Community
  currentTags?: TagData[]
  adminStatus = {status: Constants.STATUS.NONE}
  organisationStatus = {status: Constants.STATUS.NONE}
  triggerStatus = {status: Constants.STATUS.NONE}
  testFlagStatus = {status: Constants.STATUS.NONE}
  loaded = false
  savePending = false
  deletePending = false
  communityFormValid = true
  communityId!: number
  originalDomainId?: number
  adminColumns: TableColumnDefinition[] = []
  organizationColumns: TableColumnDefinition[] = [
    { field: 'sname', title: this.i18n.t('common.term.shortName'), sortable: true, order: 'asc' },
    { field: 'fname', title: this.i18n.t('common.term.fullName'), sortable: true }
  ]
  triggerColumns: TableColumnDefinition[] = [
    { field: 'name', title: this.i18n.t('common.term.name') },
    { field: 'description', title: this.i18n.t('common.term.description') },
    TableColumns.valuePill('eventTypeLabel', this.i18n.t('admin.community.webhookEventType'), (label: string) => label ? { text: label } : undefined),
    TableColumns.flag('active', Constants.BUTTON_ICON.ACTIVE, this.i18n.t('admin.community.activeWebhook')),
    { field: 'statusText', title: '', iconFn: (result?: string) => this.dataService.iconForTestResult(result, true), iconTooltipFn: (result?: string) => this.tooltipForTriggerResult(result), marker: true }
  ]
  testFlagColumns: TableColumnDefinition[] = [
    { field: 'flagDisplay', title: this.i18n.t('common.term.flag'), iconFn: () => Constants.BUTTON_ICON.FLAG, iconColourFn: (d: {colour: string, name: string}) => d.colour, iconLabelFn: (d: {colour: string, name: string}) => d.name },
    { field: 'description', title: this.i18n.t('common.term.description') },
    { field: 'hasConformancePriority', title: '', marker: true, iconFn: this.iconForTestFlagPriority, iconTooltipFn: (value: boolean) => this.tooltipForTestFlagPriority(value) },
    { field: 'adminOnly', title: '', marker: true, iconFn: this.iconForTestFlagPermission, iconTooltipFn: (value: boolean) => this.tooltipForTestFlagPermission(value) }
  ]
  testFlagsRefreshRows = new EventEmitter<void>()
  organisationsRefreshRows = new EventEmitter<void>()
  domains: Domain[] = []
  admins: User[] = []
  organizations: Organisation[] = []
  triggers: Trigger[] = []
  testFlags: (TestFlag & {flagDisplay: {colour: string, name: string}})[] = []
  adminsPage = 1
  organizationsPage = 1
  triggersPage = 1
  testFlagsPage = 1
  adminsTotal = 0
  organizationsTotal = 0
  triggersTotal = 0
  testFlagsTotal = 0
  customContentState: CustomContentState = {
    content: [],
    total: 0,
    page: 1,
    status: Constants.STATUS.NONE
  }
  resourceState: ResourceState = {
    resources: [],
    total: 0,
    page: 1,
    status: Constants.STATUS.NONE
  }


  organisationFilter?: string
  organisationSortOrder = 'asc'
  organisationSortColumn = 'shortname'

  sortByCreationOrderNone = "none"
  sortByCreationOrderAsc = "asc"
  sortByCreationOrderDesc = "desc"
  sortByCreationOrderLabelNone = this.i18n.t('admin.community.sortByCreationOrder')
  sortByCreationOrderLabelAsc = this.i18n.t('admin.community.earliestCreatedFirst')
  sortByCreationOrderLabelDesc = this.i18n.t('admin.community.latestCreatedFirst')
  sortByCreationOrderLabel = this.sortByCreationOrderLabelNone
  sortByCreationOrder = this.sortByCreationOrderNone

  organisationsRefreshing = false
  adminsRefreshing = false
  triggersRefreshing = false
  testFlagsRefreshing = false
  selfRegistrationWarningActive = false

  managingTestFlagOrder = false
  testFlagOrderSaving = false
  showPublicTestFlagInfo = false
  dragOngoingTestFlags = false

  resourceActions!: ResourceActions
  validation = new ValidationState()
  initialUserPreferences!: UserPreferences
  showBackButton = false
  private viewReturnTarget?: string

  constructor(
    public readonly dataService: DataService,
    public readonly routingService: RoutingService,
    private readonly userService: UserService,
    private readonly triggerService: TriggerService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly organisationService: OrganisationService,
    private readonly communityService: CommunityService,
    private readonly conformanceService: ConformanceService,
    private readonly communityResourceService: CommunityResourceService,
    private readonly testFlagService: TestFlagService,
    private readonly popupService: PopupService,
    private readonly modalService: NgbModal,
    route: ActivatedRoute,
    router: Router,
  ) {
    super(router, route)
  }

  ngOnInit(): void {
    this.community = this.route.snapshot.data['community']
    if (this.community.selfRegDefaultOrganisationEnabled == undefined) {
      this.community.selfRegDefaultOrganisationEnabled = this.community.selfRegDefaultOrganisation != undefined
    }
    if (this.community.tags == undefined) {
      // Needed so that changes are propagated to the header display.
      this.community.tags = []
    }
    this.communityId = this.community.id
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.showBackButton = this.dataService.isSystemAdmin || this.viewReturnTarget != undefined
    this.copyTags(this.community.tags)
    this.resetSelfRegistrationWarning()
    if (Number(this.communityId) == Constants.DEFAULT_COMMUNITY_ID) {
      void this.routingService.toSystemAdministration()
    }
    this.community.domainId = this.community.domain?.id
    this.originalDomainId = this.community.domain?.id
    this.adminColumns.push({ field: 'name', title: this.i18n.t('common.term.name') })
    if (this.dataService.configuration.ssoEnabled) {
      this.adminColumns.push({ field: 'email', title: this.i18n.t('common.term.email') })
    } else {
      this.adminColumns.push({ field: 'email', title: this.i18n.t('common.term.username') })
    }
    this.adminColumns.push(TableColumns.userStatus())
    if (this.dataService.configuration.registrationEnabled) {
      this.organizationColumns.push(
        TableColumns.flag('template', Constants.BUTTON_ICON.TEMPLATE, this.i18n.t('admin.community.templateOrganisationMarker')),
        TableColumns.flag('selfRegistrationDefault', Constants.BUTTON_ICON.DEFAULT, this.i18n.t('admin.community.defaultOrganisationMarker'))
      )
    }
    this.resourceActions = this.createCommunityResourceActions()
    this.initialUserPreferences = { ...this.community.preferences! }
    // The label is resolved by the server (in the language in use).
    this.routingService.publishBreadcrumbs(this.routingService.communityBreadcrumbs(this.communityId))
    let domains$: Observable<Domain[]> = of([])
    if (this.dataService.isSystemAdmin) {
      domains$ = this.conformanceService.getDomains()
    }
    domains$.subscribe((data) => {
      this.domains = data
      if (this.community.domain == undefined && this.community.domainId != undefined) {
        this.community.domain = this.domains.find(x => x.id == this.community.domainId)
      }
    }).add(() => {
      this.loaded = true
    })
  }

  ngOnDestroy(): void {
    if (this.organisationStatus.status != Constants.STATUS.NONE) {
      const state: DisplayState<CommunityOrganisationsListState> = {
        key: String(this.communityId),
        state: {
          filter: this.organisationFilter,
          sortColumn: this.organisationSortColumn,
          sortOrder: this.organisationSortOrder,
          sortByCreationOrder: this.sortByCreationOrder
        },
        paging: this.organisationTable?.getPagingControls()?.getCurrentStatus()
      }
      this.saveDisplayState(Constants.DISPLAY_STATE_KEY.COMMUNITY_ORGANISATIONS, state)
    }
  }

  loadTab(tabIndex: number) {
    if (tabIndex == Constants.TAB.COMMUNITY.ORGANISATIONS) {
      this.showOrganisations()
    } else if (tabIndex == Constants.TAB.COMMUNITY.ADMINISTRATORS) {
      this.showAdministrators()
    } else if (tabIndex == Constants.TAB.COMMUNITY.CUSTOM_CONTENT) {
      this.showCustomContent()
    } else if (tabIndex == Constants.TAB.COMMUNITY.TRIGGERS) {
      this.showTriggers()
    } else if (tabIndex == Constants.TAB.COMMUNITY.TEST_FLAGS) {
      this.showTestFlags()
    } else if (tabIndex == Constants.TAB.COMMUNITY.RESOURCES) {
      this.showResources()
    }
  }

  private resetSelfRegistrationWarning() {
    this.selfRegistrationWarningActive = this.dataService.configuration.registrationEnabled && this.community.selfRegType != Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED && this.community.selfRegJoinExisting == true && (this.community.selfRegDefaultOrganisationEnabled != true || this.community.selfRegDefaultOrganisation == undefined) && this.community.selfRegAllowOrganisationTokens != true
  }

  showOrganisations() {
    if (this.organisationStatus.status == Constants.STATUS.NONE) {
      let targetPaging: PagingEvent = { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }
      const existingState = this.getDisplayState<CommunityOrganisationsListState>(Constants.DISPLAY_STATE_KEY.COMMUNITY_ORGANISATIONS, true)
      if (existingState && existingState.key == String(this.communityId)) {
        if (existingState.state) {
          this.organisationFilter = existingState.state.filter
          this.organisationSortColumn = existingState.state.sortColumn
          this.organisationSortOrder = existingState.state.sortOrder
          this.sortByCreationOrder = existingState.state.sortByCreationOrder
          this.sortByCreationOrderLabel = this.labelForCreationOrderSort(this.sortByCreationOrder)
          this.applyOrganisationColumnSortState()
        }
        if (existingState.paging) {
          targetPaging = { targetPage: existingState.paging.currentPage, targetPageSize: existingState.paging.pageSize }
        }
      }
      this.queryOrganisations(targetPaging)
    } else {
      this.updateOrganisationPagination(this.organizationsPage, this.organizationsTotal)
    }
  }

  private labelForCreationOrderSort(type: string): string {
    if (type == this.sortByCreationOrderAsc) return this.sortByCreationOrderLabelAsc
    if (type == this.sortByCreationOrderDesc) return this.sortByCreationOrderLabelDesc
    return this.sortByCreationOrderLabelNone
  }

  private applyOrganisationColumnSortState() {
    if (this.sortByCreationOrder == this.sortByCreationOrderNone) {
      const fieldForSortColumn: {[key: string]: string} = { shortname: 'sname', fullname: 'fname' }
      const matchingField = fieldForSortColumn[this.organisationSortColumn] ?? 'sname'
      for (let column of this.organizationColumns) {
        column.sortable = !column.marker
        column.order = (column.field == matchingField) ? (this.organisationSortOrder as 'asc'|'desc') : null
      }
    } else {
      for (let column of this.organizationColumns) {
        column.sortable = false
        column.order = undefined
      }
    }
  }

  showAdministrators() {
    if (this.adminStatus.status == Constants.STATUS.NONE) {
      this.queryAdministrators({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    } else {
      this.updateAdminPagination(this.adminsPage, this.adminsTotal)
    }
  }

  showTriggers() {
    if (this.triggerStatus.status == Constants.STATUS.NONE) {
      this.queryTriggers({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    } else {
      this.updateTriggerPagination(this.triggersPage, this.triggersTotal)
    }
  }

  showTestFlags() {
    if (this.testFlagStatus.status == Constants.STATUS.NONE) {
      this.queryTestFlags({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    } else {
      this.updateTestFlagPagination(this.testFlagsPage, this.testFlagsTotal)
    }
  }

  private queryOrganisations(pagingInfo: PagingEvent) {
    if (this.organisationStatus.status == Constants.STATUS.FINISHED) {
      this.organisationsRefreshing = true
    } else {
      this.organisationStatus.status = Constants.STATUS.PENDING
    }
    this.organisationService.searchOrganisationsByCommunity(this.communityId, this.organisationFilter, this.organisationSortOrder, this.organisationSortColumn, pagingInfo.targetPage, pagingInfo.targetPageSize, this.sortByCreationOrder)
    .subscribe((data) => {
        this.organizations = data.data
        this.updateOrganisationPagination(pagingInfo.targetPage, data.count!)
    })
    .add(() => {
      this.organisationsRefreshing = false
      this.organisationStatus.status = Constants.STATUS.FINISHED
    })
  }

  private queryAdministrators(pagingInfo: PagingEvent) {
    if (this.adminStatus.status == Constants.STATUS.FINISHED) {
      this.adminsRefreshing = true
    } else {
      this.adminStatus.status = Constants.STATUS.PENDING
    }
    this.userService.getCommunityAdministrators(this.communityId, pagingInfo.targetPage, pagingInfo.targetPageSize)
      .subscribe((data) => {
        this.admins = data.data
        for (let admin of this.admins) {
          admin.ssoStatusText = this.dataService.userStatus(admin.ssoStatus)
        }
        this.updateAdminPagination(pagingInfo.targetPage, data.count!)
      }).add(() => {
      this.adminsRefreshing = false
      this.adminStatus.status = Constants.STATUS.FINISHED
    })
  }

  private queryTriggers(pagingInfo: PagingEvent) {
    if (this.triggerStatus.status == Constants.STATUS.FINISHED) {
      this.triggersRefreshing = true
    } else {
      this.triggerStatus.status = Constants.STATUS.PENDING
    }
    this.triggerService.getTriggersByCommunity(this.communityId, pagingInfo.targetPage, pagingInfo.targetPageSize)
      .subscribe((data) => {
        this.triggers = data.data
        for (let trigger of this.triggers) {
          trigger.eventTypeLabel = this.dataService.triggerEventTypeLabel(trigger.eventType)
          if (trigger.latestResultOk != undefined) {
            if (trigger.latestResultOk) {
              trigger.statusText = Constants.TEST_CASE_RESULT.SUCCESS
            } else {
              trigger.statusText = Constants.TEST_CASE_RESULT.FAILURE
            }
          } else {
            trigger.statusText = Constants.TEST_CASE_RESULT.UNDEFINED
          }
        }
        this.updateTriggerPagination(pagingInfo.targetPage, data.count!)
      }).add(() => {
      this.triggersRefreshing = false
      this.triggerStatus.status = Constants.STATUS.FINISHED
    })
  }

  private queryTestFlags(pagingInfo: PagingEvent) {
    if (this.testFlagStatus.status == Constants.STATUS.FINISHED) {
      this.testFlagsRefreshing = true
    } else {
      this.testFlagStatus.status = Constants.STATUS.PENDING
    }
    this.testFlagService.getTestFlagsByCommunity(this.communityId, pagingInfo.targetPage, pagingInfo.targetPageSize)
      .subscribe((data) => {
        this.testFlags = data.data.map(x => this.decorateTestFlag(x))
        this.updateTestFlagPagination(pagingInfo.targetPage, data.count!)
      }).add(() => {
      this.testFlagsRefreshing = false
      this.testFlagStatus.status = Constants.STATUS.FINISHED
    })
  }

  private decorateTestFlag(flag: TestFlag): TestFlag & {flagDisplay: {colour: string, name: string}} {
    return {
      ...flag,
      flagDisplay: this.testFlagDisplayInfo(flag)
    }
  }

  private testFlagDisplayInfo(flag: TestFlag): {colour: string, name: string} {
    return {
      colour: this.showPublicTestFlagInfo ? (flag.publicColour ?? flag.colour) : flag.colour,
      name: this.showPublicTestFlagInfo ? (flag.publicName ?? flag.name) : flag.name
    }
  }

  /** Re-applies the name/colour shown in the table for the current showPublicTestFlagInfo toggle,
   * without a re-fetch (the full records are already loaded). Mutates the existing flagDisplay objects
   * in place (rather than replacing the row or flagDisplay objects with new ones) so the table's
   * identity-based @for track doesn't tear down and recreate every row's DOM, then explicitly asks the
   * (already-rendered) table rows to refresh their cell data - row-level cell data is precomputed once
   * from the row object and does not otherwise pick up in-place field mutations. */
  togglePublicTestFlagInfo() {
    this.showPublicTestFlagInfo = !this.showPublicTestFlagInfo
    for (const flag of this.testFlags) {
      const info = this.testFlagDisplayInfo(flag)
      flag.flagDisplay.colour = info.colour
      flag.flagDisplay.name = info.name
    }
    this.testFlagsRefreshRows.emit()
  }

  private iconForTestFlagPriority(hasConformancePriority: boolean): string {
    return hasConformancePriority ? Constants.BUTTON_ICON.CONFORMANCE_STATEMENT : ''
  }

  private tooltipForTestFlagPriority(hasConformancePriority: boolean): string {
    return hasConformancePriority ? this.i18n.t('admin.testFlags.prioritisesConformanceMarker') : ''
  }

  private iconForTestFlagPermission(adminOnly: boolean): string {
    return adminOnly ? Constants.BUTTON_ICON.USER_ADMIN : ''
  }

  private tooltipForTestFlagPermission(adminOnly: boolean): string {
    return adminOnly ? this.i18n.t('admin.testFlags.adminOnlyMarker') : ''
  }

  showCustomContent() {
    // No action needed.
  }

  customContentTabPageSizeChange() {
    this.organisationStatus.status = Constants.STATUS.NONE
    this.adminStatus.status = Constants.STATUS.NONE
    this.triggerStatus.status = Constants.STATUS.NONE
    this.testFlagStatus.status = Constants.STATUS.NONE
    this.resourceState.status = Constants.STATUS.NONE
  }

  showResources() {
    // No action needed.
  }

  saveDisabled() {
    return !this.loaded || this.deletePending || this.savePending || !this.communityFormValid || !(this.textProvided(this.community.sname) && this.textProvided(this.community.fname) &&
      (!this.dataService.configuration.registrationEnabled ||
        (this.community.selfRegType == Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED ||
          (
            (this.community.selfRegType == Constants.SELF_REGISTRATION_TYPE.PUBLIC_LISTING || this.textProvided(this.community.selfRegToken)) &&
            (!this.dataService.configuration.emailEnabled || (!this.community.selfRegNotification || this.textProvided(this.community.email))) &&
            (!this.community.selfRegDefaultOrganisationEnabled || this.community.selfRegDefaultOrganisation)
          )
        )
      ) &&
      (!this.dataService.configuration.emailEnabled || (!this.community.interactionNotification || this.textProvided(this.community.email)))
    )
  }

  private updateCommunityInternal(descriptionToUse: string|undefined, forceUserPreferenceUpdate: boolean) {
    this.savePending = true
    let selfRegDefaultOrganisationId = this.community.selfRegDefaultOrganisation?.id
    if (!this.community.selfRegDefaultOrganisationEnabled) {
      selfRegDefaultOrganisationId = undefined
    }
    this.community.selfRegForceOrganisationTokenInput = this.community.selfRegJoinExisting && this.community.selfRegDefaultOrganisationEnabled != true && this.community.selfRegAllowOrganisationTokens == true
    if (!this.community.selfRegInstructionsEnabled) {
      this.community.selfRegTokenHelpText = undefined
    }
    if (this.community.tags && this.community.tags.length > 0) {
      this.community.tags[0].flag1 = this.community.tagForCommunityAdmin
      this.community.tags[0].flag2 = this.community.tagForTestBedAdmin
    }
    this.communityService.updateCommunity(this.communityId, this.community.sname!, this.community.fname!, this.community.email,
      this.community.selfRegType!, this.community.selfRegRestriction!, this.community.selfRegToken, this.community.selfRegTokenHelpText, this.community.selfRegNotification,
      this.community.interactionNotification, descriptionToUse, this.community.selfRegForceTemplateSelection, this.community.selfRegForceRequiredProperties,
      this.community.selfRegAllowOrganisationTokens, this.community.selfRegAllowOrganisationTokenManagement, this.community.selfRegForceOrganisationTokenInput, selfRegDefaultOrganisationId,
      this.community.selfRegJoinExisting, this.community.selfRegJoinAsAdmin,
      this.community.allowCertificateDownload!, this.community.allowCertificateDownloadAnyStatus == true, this.community.allowStatementManagement!, this.community.allowSystemManagement!, this.community.allowPostTestOrganisationUpdates!,
      this.community.allowPostTestSystemUpdates!, this.community.allowPostTestStatementUpdates!, this.community.allowAutomationApi, this.community.allowCommunityView, this.community.allowUserManagement, this.community.allowXmlReports, this.community.allowObsoleteSessionDeletion!,
      this.community.allowAdminSenderNames!, this.community.allowOrganisationSenderNames!, this.community.allowInternalMessages, this.community.allowSessionComments, this.community.allowOrganisationMessages,
      this.community.domain?.id, this.community.preferences!, forceUserPreferenceUpdate, this.dataService.serializeTags(this.community!.tags),
      this.dataService.dataTranslationsSupported ? { ...(this.community.translations ?? {}), ...(this.community.selfRegInstructionsEnabled ? {} : { selfRegTokenHelpText: {} }) } : undefined, this.community.languages ?? [])
    .subscribe(() => {
      this.originalDomainId = this.community.domain?.id
      if (this.organisationStatus.status == Constants.STATUS.FINISHED) {
        for (const organisation of this.organizations) {
          organisation.selfRegistrationDefault = (organisation.id == selfRegDefaultOrganisationId)
        }
        this.organisationsRefreshRows.emit()
      }
      this.resetSelfRegistrationWarning()
      this.initialUserPreferences = { ...this.community.preferences! }
      if (forceUserPreferenceUpdate && this.communityId == this.dataService.community?.id) {
        this.dataService.setMenuVisibility(!this.community.preferences!.menuCollapsed)
        this.dataService.setConformanceStatementDetailVisibility(!this.community.preferences!.statementsCollapsed)
        this.dataService.setStatementsListView(this.community.preferences!.statementsListView)
        this.dataService.setMessagesSplitView(this.community.preferences!.messagesSplitView)
        this.dataService.setDefaultPageSize(this.community.preferences!.pageSize)
        this.dataService.setHomePageType(this.community.preferences!.homePageType)
      }
      if (this.communityId == this.dataService.community?.id) {
        // Apply the languages directly to the community of the user (otherwise this awaits the server's notification).
        this.dataService.updateCommunityConfiguration({ id: this.communityId, languages: [...(this.community.languages ?? [])] })
      }
      this.copyTags(this.community.tags)
      if (this.selfRegistrationWarningActive) {
        this.popupService.warning(this.i18n.t('admin.community.updatedWithWarnings'))
      } else {
        this.popupService.success(this.i18n.t('admin.community.updated'))
      }
      this.breadcrumbService.refreshLabel(BreadcrumbType.community, this.communityId)
    }).add(() => {
      this.savePending = false
    })
  }

  private copyTags(source: TagData[]|undefined) {
    if (source == undefined) {
      this.currentTags = undefined
    } else {
      this.currentTags = [...source].map(t => ({...t}))
      if (source.length > 0) {
        this.community.tagForCommunityAdmin = source[0].flag1
        this.community.tagForTestBedAdmin = source[0].flag2
      }
    }
    this.dataService.cacheCommunityTags(this.communityId, this.currentTags)
    this.dataService.signalCommunityUpdated()
  }

  updateCommunity() {
    if (!this.saveDisabled()) {
      this.validation.clearErrors()
      const emailValid = !this.textProvided(this.community.email) || this.isValidEmail(this.community.email)
      if (!emailValid) {
        this.validation.invalid("supportEmail", this.i18n.t('admin.community.invalidSupportEmail'))
      }
      const notificationValid = !this.community.selfRegNotification || this.textProvided(this.community.email)
      if (!notificationValid) {
        this.validation.invalid("supportEmail", this.i18n.t('admin.community.supportEmailRequiredForNotifications'))
      }
      // The column preference editors already surface an inline validation message (highlighting the
      // affected checkboxes) when a required column group is emptied, and saveDisabled() already keeps
      // the Save button disabled in that case (communityFormValid) - this is just the final gate.
      if (emailValid && notificationValid && this.communityFormValid) {
        let descriptionToUse: string|undefined
        if (!this.community.sameDescriptionAsDomain) {
          descriptionToUse = this.community.activeDescription
        }
        this.confirmDomainChangeIfNeeded().pipe(
          concatMap(result => result ? this.confirmUserPreferenceUpdateIfNeeded() : EMPTY),
        ).subscribe(forcePreferenceUpdate => {
          this.updateCommunityInternal(descriptionToUse, forcePreferenceUpdate)
        })
      }
    }
  }

  private confirmDomainChangeIfNeeded(): Observable<boolean> {
    if ((this.originalDomainId == undefined && this.community.domain?.id != undefined) || (this.originalDomainId != undefined && this.community.domain?.id != undefined && this.originalDomainId != this.community.domain?.id)) {
      let confirmationMessage: string
      if (this.originalDomainId == undefined) {
        confirmationMessage = this.i18n.t('admin.community.domainSetConfirmMessage')
      } else {
        confirmationMessage = this.i18n.t('admin.community.domainChangeConfirmMessage')
      }
      return this.confirmationDialogService.confirmDangerous(this.i18n.t('admin.community.domainChangeConfirmTitle'), confirmationMessage, this.i18n.t('common.button.change'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.SAVE).asObservable()
    } else {
      return of(true)
    }
  }

  private confirmUserPreferenceUpdateIfNeeded(): Observable<boolean> {
    if (this.userPreferencesChanged()) {
      return this.confirmationDialogService.confirmedWithOption(this.i18n.t('admin.community.preferencesUpdateTitle'), this.i18n.t('admin.community.preferencesUpdateMessage'), this.i18n.t('admin.community.preferencesOverrideOption'), this.i18n.t('common.button.save'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.SAVE, Constants.BUTTON_ICON.CANCEL, false, true)
    } else {
      return of(false)
    }
  }

  deleteCommunity() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.community.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.communityService.deleteCommunity(this.communityId)
      .subscribe(() => {
        this.cancelCommunityDetail()
        this.popupService.success(this.i18n.t('admin.community.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  organisationRowTarget = (organization: Organisation): NavigationTarget => {
    return this.routingService.linkToOrganisationDetails(this.communityId, organization.id)
  }

  triggerRowTarget = (trigger: Trigger): NavigationTarget => {
    return this.routingService.linkToTrigger(this.communityId, trigger.id)
  }

  adminRowTarget = (admin: User): NavigationTarget => {
    return this.routingService.linkToCommunityAdmin(this.communityId, admin.id!)
  }

  cancelCommunityDetail() {
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      void this.routingService.toUserManagement()
    })
  }


  doOrganisationPaging(event: PagingEvent) {
    this.queryOrganisations(event)
    if (event.pageSizeChanged) {
      this.adminStatus.status = Constants.STATUS.NONE
      this.customContentState.status = Constants.STATUS.NONE
      this.triggerStatus.status = Constants.STATUS.NONE
      this.testFlagStatus.status = Constants.STATUS.NONE
      this.resourceState.status = Constants.STATUS.NONE
    }
  }

  doAdminPaging(event: PagingEvent) {
    this.queryAdministrators(event)
    if (event.pageSizeChanged) {
      this.organisationStatus.status = Constants.STATUS.NONE
      this.customContentState.status = Constants.STATUS.NONE
      this.triggerStatus.status = Constants.STATUS.NONE
      this.testFlagStatus.status = Constants.STATUS.NONE
      this.resourceState.status = Constants.STATUS.NONE
    }
  }

  doTriggerPaging(event: PagingEvent) {
    this.queryTriggers(event)
    if (event.pageSizeChanged) {
      this.organisationStatus.status = Constants.STATUS.NONE
      this.adminStatus.status = Constants.STATUS.NONE
      this.customContentState.status = Constants.STATUS.NONE
      this.testFlagStatus.status = Constants.STATUS.NONE
      this.resourceState.status = Constants.STATUS.NONE
    }
  }

  doTestFlagPaging(event: PagingEvent) {
    this.queryTestFlags(event)
    if (event.pageSizeChanged) {
      this.organisationStatus.status = Constants.STATUS.NONE
      this.adminStatus.status = Constants.STATUS.NONE
      this.customContentState.status = Constants.STATUS.NONE
      this.triggerStatus.status = Constants.STATUS.NONE
      this.resourceState.status = Constants.STATUS.NONE
    }
  }

  resourceTabPageSizeChange() {
    this.organisationStatus.status = Constants.STATUS.NONE
    this.adminStatus.status = Constants.STATUS.NONE
    this.customContentState.status = Constants.STATUS.NONE
    this.triggerStatus.status = Constants.STATUS.NONE
    this.testFlagStatus.status = Constants.STATUS.NONE
  }

  refreshOrganisations() {
    this.queryOrganisations({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
  }

  private updateOrganisationPagination(page: number, count: number) {
    this.organisationTable?.getPagingControls()?.updateStatus(page, count)
    this.organizationsPage = page
    this.organizationsTotal = count
  }

  private updateAdminPagination(page: number, count: number) {
    this.adminsTable?.getPagingControls()?.updateStatus(page, count)
    this.adminsPage = page
    this.adminsTotal = count
  }

  private updateTriggerPagination(page: number, count: number) {
    this.triggersTable?.getPagingControls()?.updateStatus(page, count)
    this.triggersPage = page
    this.triggersTotal = count
  }

  private updateTestFlagPagination(page: number, count: number) {
    this.testFlagsTable?.getPagingControls()?.updateStatus(page, count)
    this.testFlagsPage = page
    this.testFlagsTotal = count
  }

  createTestFlag() {
    this.openTestFlagModal({ community: this.communityId })
  }

  openTestFlagModal(testFlag: Partial<TestFlag>) {
    const modalRef = this.modalService.open(CreateEditTestFlagModalComponent, { size: 'lg' })
    const modalInstance = modalRef.componentInstance as CreateEditTestFlagModalComponent
    modalInstance.testFlag = testFlag
    modalInstance.communityId = this.communityId
    modalRef.closed.subscribe(() => {
      this.testFlagStatus.status = Constants.STATUS.NONE
      this.showTestFlags()
      this.refreshCachedTestFlags()
    })
  }

  private refreshCachedTestFlags() {
    this.testFlagService.getAllTestFlagsByCommunity(this.communityId).subscribe((flags) => {
      this.dataService.updateCachedTestFlagsForCommunity(this.communityId, flags.map(f => ({ id: f.id, name: f.name, colour: f.colour, adminOnly: f.adminOnly, translations: f.translations?.['name'] ? { name: f.translations['name'] } : undefined })))
    })
  }

  manageTestFlagOrder() {
    this.managingTestFlagOrder = true
    this.testFlagService.getAllTestFlagsByCommunity(this.communityId).subscribe((flags) => {
      this.testFlags = flags.map(x => this.decorateTestFlag(x))
    })
  }

  cancelManageTestFlagOrder() {
    this.managingTestFlagOrder = false
    this.testFlagStatus.status = Constants.STATUS.NONE
    this.showTestFlags()
  }

  dropTestFlag(event: CdkDragDrop<any>) {
    if (event.currentIndex != event.previousIndex) {
      moveItemInArray(this.testFlags, event.previousIndex, event.currentIndex)
    }
  }

  saveTestFlagOrder() {
    this.testFlagOrderSaving = true
    const orderedIds = this.testFlags.map(x => x.id)
    this.testFlagService.orderTestFlags(this.communityId, orderedIds)
    .subscribe(() => {
      this.popupService.success(this.i18n.t('admin.testFlags.orderSaved'))
      this.refreshCachedTestFlags()
    }).add(() => {
      this.managingTestFlagOrder = false
      this.testFlagOrderSaving = false
      this.testFlagStatus.status = Constants.STATUS.NONE
      this.showTestFlags()
    })
  }

  resetTestFlagOrder() {
    this.testFlagOrderSaving = true
    this.testFlagService.resetTestFlagOrder(this.communityId)
    .subscribe(() => {
      this.popupService.success(this.i18n.t('admin.testFlags.orderReset'))
      this.refreshCachedTestFlags()
      if (this.managingTestFlagOrder) {
        this.manageTestFlagOrder()
      } else {
        this.testFlagStatus.status = Constants.STATUS.NONE
        this.showTestFlags()
      }
    }).add(() => {
      this.testFlagOrderSaving = false
    })
  }

  sortOrganisations(column: TableColumnDefinition) {
    if (column.field == 'sname') {
      this.organisationSortColumn = 'shortname'
    } else if (column.field == 'fname') {
      this.organisationSortColumn = 'fullname'
    }
    this.organisationSortOrder = column.order!
    this.refreshOrganisations()
  }

  applyOrganisationFilter() {
    this.refreshOrganisations()
  }

  applyCreationOrderSort(type: string, label: string) {
    this.sortByCreationOrderLabel = label
    this.sortByCreationOrder = type
    if (type == "none") {
      for (let column of this.organizationColumns) {
        if (column.field == "sname") column.order = "asc"
        column.sortable = !column.marker
      }
    } else {
      for (let column of this.organizationColumns) {
        column.sortable = false
        column.order = undefined
      }
    }
    this.applyOrganisationFilter()
  }

  tooltipForTriggerResult(result?: string): string {
    let text: string
    if (result == Constants.TEST_CASE_RESULT.SUCCESS) {
      text = this.i18n.t('common.term.success')
    } else if (result == Constants.TEST_CASE_RESULT.FAILURE) {
      text = this.i18n.t('common.term.failure')
    } else {
      text = this.i18n.t('common.term.unknown')
    }
    return text
  }

  createCommunityResourceActions(): ResourceActions {
    return {
      searchResources: (filter: string|undefined, page: number|undefined, limit: number|undefined) => {
        return this.communityResourceService.searchCommunityResources(this.communityId, filter, page, limit)
      },
      downloadResources: (filter: string|undefined) => {
        return this.communityResourceService.downloadCommunityResources(this.communityId, filter)
      },
      downloadResource: (resourceId: number) => {
        return this.communityResourceService.downloadCommunityResourceById(resourceId)
      },
      deleteResources: (resourceIds: number[]) => {
        return this.communityResourceService.deleteCommunityResources(this.communityId, resourceIds)
      },
      deleteResource: (resourceId: number) => {
        return this.communityResourceService.deleteCommunityResource(resourceId)
      },
      createResource: (name: string, description: string|undefined, file: FileData) => {
        return this.communityResourceService.createCommunityResource(name, description, file, this.communityId)
      },
      updateResource: (resourceId: number, name: string, description: string|undefined, file?: FileData) => {
        return this.communityResourceService.updateCommunityResource(resourceId, name, description, file)
      },
      uploadBulk: (file: FileData, updateMatching?: boolean) => {
        return this.communityResourceService.uploadCommunityResourcesInBulk(this.communityId, file, updateMatching)
      },
      systemScope: false
    }
  }

  private userPreferencesChanged() {
    return this.community.preferences?.menuCollapsed != this.initialUserPreferences.menuCollapsed ||
      this.community.preferences?.statementsCollapsed != this.initialUserPreferences.statementsCollapsed ||
      this.community.preferences?.pageSize != this.initialUserPreferences.pageSize ||
      this.community.preferences?.homePageType != this.initialUserPreferences.homePageType ||
      this.community.preferences?.ownSessions != this.initialUserPreferences.ownSessions ||
      this.community.preferences?.allSessions != this.initialUserPreferences.allSessions ||
      this.community.preferences?.statementsListView != this.initialUserPreferences.statementsListView ||
      this.community.preferences?.messagesSplitView != this.initialUserPreferences.messagesSplitView
  }

  protected readonly Constants = Constants;

}
