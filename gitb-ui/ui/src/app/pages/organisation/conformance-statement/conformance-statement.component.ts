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

import {Component, ElementRef, HostListener, NgZone, OnDestroy, OnInit, QueryList, ViewChild, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {saveAs} from 'file-saver';
import {finalize, forkJoin, mergeMap, Observable, of, Subscription, tap} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {Counters} from 'src/app/components/test-status-base/counters';
import {MissingConfigurationAction} from 'src/app/modals/missing-configuration-modal/missing-configuration-action';
import {MissingConfigurationModalComponent} from 'src/app/modals/missing-configuration-modal/missing-configuration-modal.component';
import {CommunityService} from 'src/app/services/community.service';
import {ActorService} from 'src/app/services/actor.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {OrganisationService} from 'src/app/services/organisation.service';
import {PopupService} from 'src/app/services/popup.service';
import {ReportSupportService} from 'src/app/services/report-support.service';
import {ReportService} from 'src/app/services/report.service';
import {RoutingService} from 'src/app/services/routing.service';
import {SystemService} from 'src/app/services/system.service';
import {TestService} from 'src/app/services/test.service';
import {ConformanceStatementItem} from 'src/app/types/conformance-statement-item';
import {EndpointParameter} from 'src/app/types/endpoint-parameter';
import {LoadingStatus} from 'src/app/types/loading-status.type';
import {OrganisationParameter} from 'src/app/types/organisation-parameter';
import {SystemParameter} from 'src/app/types/system-parameter';
import {ConformanceTestCase} from './conformance-test-case';
import {Utils} from 'src/app/common/utils';
import {ConformanceTestSuite} from './conformance-test-suite';
import {ConfigurationPropertyVisibility} from 'src/app/types/configuration-property-visibility';
import {CustomProperty} from 'src/app/types/custom-property.type';
import {ValidationState} from 'src/app/types/validation-state';
import {share, shareReplay} from 'rxjs/operators';
import {TestCaseFilterState} from '../../../components/test-case-filter/test-case-filter-state';
import {TestCaseFilterApi} from '../../../components/test-case-filter/test-case-filter-api';
import {NavigationControlsConfig} from '../../../components/navigation-controls/navigation-controls-config';
import {BaseTabbedComponent} from '../../base-tabbed-component';
import {PagingEvent} from '../../../components/paging-controls/paging-event';
import {TestCaseSearchCriteria} from '../../../types/test-case-search-criteria';
import {ConformanceStatus} from '../../../types/conformance-status';
import {PagingPlacement} from '../../../components/paging-controls/paging-placement';
import {PagingControlsApi} from '../../../components/paging-controls/paging-controls-api';
import {TestSuiteMinimalInfo} from '../../../types/test-suite-minimal-info';
import {FilterUpdate} from '../../../components/test-filter/filter-update';
import {TestSuiteDisplayComponentApi} from '../../../components/test-suite-display/test-suite-display-component-api';
import {DisplayState} from '../../../types/display-state';
import {StatementTestCaseSearchCriteria} from './statement-test-case-search-criteria';
import {MultiSelectConfig} from '../../../components/multi-select-filter/multi-select-config';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {TestStatusBaseApi} from '../../../components/test-status-base/test-status-base-api';
import {TestStatusBase} from '../../../components/test-status-base/test-status-base';
import {PreviewBadgeModalComponent} from '../../../modals/preview-badge-modal/preview-badge-modal.component';
import {NavigationTarget} from '../../../types/navigation-target';

@Component({
    selector: 'app-conformance-statement',
    templateUrl: './conformance-statement.component.html',
    styleUrls: ['./conformance-statement.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceStatementComponent extends BaseTabbedComponent implements OnInit, OnDestroy {

  @ViewChild('testCaseResultFilter') testCaseResultFilter?: TestCaseFilterApi
  @ViewChild("pagingControls") pagingControls?: PagingControlsApi
  @ViewChildren("testSuiteDisplayComponent") testSuiteDisplayComponents?: QueryList<TestSuiteDisplayComponentApi>
  @ViewChild('conformanceDetailPage') conformanceDetailPage?: ElementRef
  @ViewChild('statusInfoContainer') statusInfoContainer?: ElementRef
  @ViewChild('resultsContainer') resultsContainer?: ElementRef
  @ViewChildren("testStatusDisplay") testStatusDisplay?: QueryList<TestStatusBaseApi>

  communityId?: number
  communityIdOfStatement?: number
  snapshotId?: number
  organisationId!: number
  systemId!: number
  domainId?: number
  specId?: number
  actorId!: number
  private viewReturnTarget?: string
  updatingTests = true
  loadingTests: LoadingStatus = {status: Constants.STATUS.NONE}
  loadingConfiguration: LoadingStatus = {status: Constants.STATUS.NONE}
  Constants = Constants
  hasTests = false
  unfilteredTestCaseCount = 0
  unfilteredTestSuiteCount = 0
  displayedTestSuites: ConformanceTestSuite[] = []
  statusCounters?: Counters
  lastUpdate?: string
  conformanceStatus = ''
  deletePending = false
  exportPending = false
  updateConfigurationPending = false
  collapsedDetails = false
  collapsedDetailsFinished = false
  hasBadge = false
  hasDisabledTests = false
  hasOptionalTests = false
  canEditOrganisationConfiguration = false
  canEditSystemConfiguration = false
  canEditStatementConfiguration = false
  navigationConfig?: NavigationControlsConfig
  testCasePage = 1
  testCaseCount = 0
  protected readonly PagingPlacement = PagingPlacement;
  copyBadgePending = false
  animatedDetails = false
  clickableDetails = false
  statementLabel: string = ''
  documentationReportEnabled = false

  testSuiteSelectionConfig: MultiSelectConfig<TestSuiteMinimalInfo> = {
    name: "testSuiteChoice",
    singleSelection: true,
    singleSelectionClearable: true,
    singleSelectionPersistent: false,
    textField: "sname",
    filterLabel: this.i18n.t('statements.detail.showTestSuite'),
    filterLabelIcon: Constants.BUTTON_ICON.FILTER,
    loader: () => this.loadStatementTestSuites()
  }

  testCaseSearchCriteria: StatementTestCaseSearchCriteria = {
    succeeded: true,
    failed: true,
    incomplete: true,
    optional: true,
    disabled: false,
    testSuiteId: undefined,
    testCaseFilterText: undefined,
    tagKeys: undefined,
    untagged: undefined,
    selectedTestSuite: undefined,
    testCaseFilterOptions: {
      tagsLoader: () => this.conformanceService.getConformanceStatementTagsForFiltering(this.systemId, this.actorId, this.snapshotId),
      initialState: {
        showOptional: true,
        showDisabled: false,
        showSuccessful: true,
        showFailed: true,
        showIncomplete: true
      }
    }
  }

  executionModeSequential = "backgroundSequential"
  executionModeParallel = "backgroundParallel"
  executionModeInteractive = "interactive"
  executionModeLabelSequential = this.i18n.t('statements.detail.executionSequential')
  executionModeLabelParallel = this.i18n.t('statements.detail.executionParallel')
  executionModeLabelInteractive = this.i18n.t('statements.detail.executionInteractive')

  executionMode = this.executionModeInteractive
  executionModeButton = this.executionModeLabelInteractive

  statement?: ConformanceStatementItem
  statementDocumentation?: string
  systemName?: string
  organisationName?: string
  snapshotLabel?: string
  isReadonly!: boolean
  archived = false

  organisationProperties: OrganisationParameter[] = []
  systemProperties: SystemParameter[] = []
  statementProperties: EndpointParameter[] = []
  organisationPropertiesCollapsed = false
  systemPropertiesCollapsed = false
  statementPropertiesCollapsed = false
  organisationPropertyVisibility?: ConfigurationPropertyVisibility
  systemPropertyVisibility?: ConfigurationPropertyVisibility
  statementPropertyVisibility?: ConfigurationPropertyVisibility
  propertyValidation = new ValidationState()
  organisationPropertyDocumentation?: string
  systemPropertyDocumentation?: string
  statementPropertyDocumentation?: string

  resizeObserver!: ResizeObserver
  resultsWrapped = false
  refreshPending = false
  statementExecutionPending = false

  conformanceStatementDetailVisibilitySubscription?: Subscription
  private initialDataLoaded$!: Observable<any>

  constructor(
    public readonly dataService: DataService,
    route: ActivatedRoute,
    router: Router,
    private readonly conformanceService: ConformanceService,
    private readonly modalService: NgbModal,
    private readonly systemService: SystemService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly reportService: ReportService,
    private readonly testService: TestService,
    private readonly popupService: PopupService,
    private readonly organisationService: OrganisationService,
    private readonly routingService: RoutingService,
    private readonly reportSupportService: ReportSupportService,
    private readonly communityService: CommunityService,
    private readonly actorService: ActorService,
    private readonly zone: NgZone
  ) {
    super(router, route)
    const navigation = router.currentNavigation()
    if (navigation?.extras?.state) {
      this.snapshotLabel = navigation.extras.state[Constants.NAVIGATION_PATH_PARAM.SNAPSHOT_LABEL]
    }
  }

  ngAfterViewInit(): void {
    super.ngAfterViewInit()
    this.updateTestCasePaging(1, this.unfilteredTestCaseCount)
    setTimeout(() => {
      this.updateTestCaseFilterOptions()
    })
    this.resizeObserver = new ResizeObserver(() => {
      this.zone.run(() => {
        this.calculateWrapping()
      })
    })
    if (this.conformanceDetailPage) {
      this.resizeObserver.observe(this.conformanceDetailPage.nativeElement)
    }
  }

  ngOnInit(): void {
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.systemId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SYSTEM_ID))
    this.actorId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ACTOR_ID))
    this.organisationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
    if (this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID)) {
      this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    }
    if (this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.SNAPSHOT_ID)) {
      this.snapshotId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SNAPSHOT_ID))
    }
    this.isReadonly = this.snapshotId != undefined
    this.toggleOverviewVisibility(this.dataService.conformanceStatementDetailVisibility, true)
    this.conformanceStatementDetailVisibilitySubscription = this.dataService.onConformanceStatementDetailVisibilityChange$.subscribe((visible) => {
      this.toggleOverviewVisibility(visible)
    })
    this.initialDataLoaded$ = this.loadInitialData()
    this.initialDataLoaded$.pipe(
      mergeMap(() => {
        const existingDisplayState = this.getDisplayState<TestCaseSearchCriteria>(Constants.DISPLAY_STATE_KEY.CONFORMANCE_STATEMENT, true)
        if (existingDisplayState && existingDisplayState.key == this.stateKey()) {
          if (existingDisplayState.state) {
            // Restore search criteria
            this.testCaseSearchCriteria = existingDisplayState.state
            if (this.testCaseSearchCriteria.testCaseFilterOptions) {
              // The loader function is not JSON-serialisable so it does not survive the sessionStorage
              // round-trip - reattach it to the restored options.
              this.testCaseSearchCriteria.testCaseFilterOptions.tagsLoader = () => this.conformanceService.getConformanceStatementTagsForFiltering(this.systemId, this.actorId, this.snapshotId)
            }
          }
          return this.loadConformanceTestsInternal({
            targetPage: (existingDisplayState.paging != undefined)?existingDisplayState.paging.currentPage:1,
            targetPageSize: (existingDisplayState.paging != undefined)?existingDisplayState.paging.pageSize:this.dataService.defaultPagingTableSize
          })
        } else {
          this.updateTestCasePaging(1, this.unfilteredTestCaseCount)
          return of(true)
        }
      }),
      finalize(() => {
        this.updatingTests = false
        this.animatedDetails = true
        this.clickableDetails = true
        this.loadingTests.status = Constants.STATUS.FINISHED
      })
    ).subscribe(() => {})
  }

  ngOnDestroy(): void {
    this.saveState()
    if (this.conformanceStatementDetailVisibilitySubscription) this.conformanceStatementDetailVisibilitySubscription.unsubscribe()
  }

  private updateTestCasePaging(page: number, total: number) {
    this.pagingControls?.updateStatus(page, total)
    this.testCasePage = page
    this.testCaseCount = total
  }

  private loadInitialData(): Observable<any> {
    // Load conformance statement and its results.
    this.loadingTests.status = Constants.STATUS.PENDING
    const statementsLoaded = this.conformanceService.getConformanceStatement(this.systemId, this.actorId, this.snapshotId, 1, this.dataService.defaultPagingTableSize)
    const snapshotLabelLoaded = this.retrieveSnapshotLabel(this.snapshotId, this.snapshotLabel)
    const obs$ = forkJoin([statementsLoaded, snapshotLabelLoaded]).pipe(
      tap((results) => {
        const statementData = results[0]
        const status = statementData.results.data[0]
        // Statements of archived specifications and actors are presented without the possibility to execute tests.
        this.archived = statementData.archived == true
        if (this.archived) {
          this.isReadonly = true
        }
        let snapshotLabel: string|undefined
        if (results[1]) {
          snapshotLabel = results[1]
        }
        // Party definition.
        this.systemName = statementData.system.fname
        this.organisationName = statementData.organisation.fname
        this.communityIdOfStatement = statementData.organisation.community
        if (this.dataService.isSystemAdmin && this.communityIdOfStatement == Constants.DEFAULT_COMMUNITY_ID) {
          const communityIdForActor = this.route.snapshot.data[Constants.NAVIGATION_DATA.IMPLICIT_COMMUNITY_ID] as number|undefined
          if (communityIdForActor != undefined) {
            this.communityIdOfStatement = communityIdForActor
          }
        }
        // Statement definition.
        this.prepareStatement(statementData.statement)
        this.statement = statementData.statement
        this.statementDocumentation = statementData.documentation
        this.statementLabel = this.breadcrumbLabel()
        if (this.snapshotId == undefined) {
          if (this.dataService.isSystemAdmin) {
            if (this.communityIdOfStatement != Constants.DEFAULT_COMMUNITY_ID) {
              this.conformanceService.conformanceStatementDocumentationReportEnabled(this.communityIdOfStatement).subscribe((result) => {
                this.documentationReportEnabled = result.exists
              })
            }
          } else {
            this.documentationReportEnabled = this.dataService.community?.statementDocumentationReportEnabled === true
          }
        }
        this.routingService.conformanceStatementBreadcrumbs(this.organisationId, this.systemId, this.actorId, this.communityId, this.statementLabel, this.organisationName, this.systemName, this.snapshotId, snapshotLabel)
        // IDs.
        this.domainId = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN)!.id
        this.specId = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION)!.id
        this.prepareNavigationConfig()
        this.hasBadge = status.summary.hasBadge
        this.canEditOrganisationConfiguration = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && (this.dataService.community!.allowPostTestOrganisationUpdates || !this.hasTests))
        this.canEditSystemConfiguration = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && (this.dataService.community!.allowPostTestSystemUpdates || !this.hasTests))
        this.canEditStatementConfiguration = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && (this.dataService.community!.allowPostTestStatementUpdates || !this.hasTests))
        // Test results.
        this.processTestResults(status)
        this.unfilteredTestCaseCount = statementData.results.count
        this.unfilteredTestSuiteCount = status.testSuiteCount
      }),
      shareReplay(1)
    )
    obs$.subscribe()
    return obs$
  }

  private processTestResults(status: ConformanceStatus) {
    this.hasDisabledTests = status.summary.hasDisabled
    this.hasOptionalTests = status.summary.completedOptional > 0 || status.summary.failedOptional > 0 || status.summary.undefinedOptional > 0
    for (let testSuite of status.testSuites) {
      testSuite.testCaseGroupMap = this.dataService.toTestCaseGroupMap(testSuite.testCaseGroups)
    }
    this.displayedTestSuites = status.testSuites
    this.displayedTestSuites.forEach(testSuite => {
      testSuite.expanded = true
    })
    this.statusCounters = {
      completed: status.summary.completed,
      failed: status.summary.failed,
      other: status.summary.undefined,
      completedOptional: status.summary.completedOptional,
      failedOptional: status.summary.failedOptional,
      otherOptional: status.summary.undefinedOptional,
      completedToConsider: status.summary.completedToConsider,
      failedToConsider: status.summary.failedToConsider,
      otherToConsider: status.summary.undefinedToConsider
    }
    this.lastUpdate = status.summary.updateTime
    if (this.lastUpdate) {
      this.hasTests = true
    }
    this.conformanceStatus = status.summary.result
    this.updateTestCaseFilterOptions()
  }

  get certificateDownloadAllowed(): boolean {
    return this.reportSupportService.canDownloadCertificate(this.conformanceStatus)
  }

  private updateTestCaseFilterOptions() {
    if (this.testCaseSearchCriteria.testCaseFilterOptions) {
      this.testCaseSearchCriteria.testCaseFilterOptions.showOptional = this.hasOptionalTests
      this.testCaseSearchCriteria.testCaseFilterOptions.showDisabled = this.hasDisabledTests
    }
    this.testCaseResultFilter?.refreshOptions(this.testCaseSearchCriteria.testCaseFilterOptions, true)
  }

  loadTab(tabIndex: number) {
    if (tabIndex == Constants.TAB.CONFORMANCE_STATEMENT.CONFIGURATION) {
      this.showConfigurationTab()
    } else {
      this.updateTestCasePaging(this.testCasePage, this.testCaseCount)
    }
  }

  testSuitePageNavigation(pagingInfo: PagingEvent) {
    this.loadConformanceTestsInternal(pagingInfo)
  }

  private loadConformanceTests() {
    return this.loadConformanceTestsInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
  }

  private loadConformanceTestsInternal(pagingInfo: PagingEvent): Observable<any> {
    this.updatingTests = true
    const obs$ = this.conformanceService.getConformanceStatementTests(this.systemId, this.actorId, this.snapshotId, this.testCaseSearchCriteria, pagingInfo.targetPage, pagingInfo.targetPageSize).pipe(
      tap((data) => {
        this.processTestResults(data.data[0])
        setTimeout(() => {
          this.testSuiteDisplayComponents?.forEach((component) => {
            component.refresh()
          })
          if (this.statusCounters) {
            this.testStatusDisplay?.forEach((component) => component.refresh(this.statusCounters!))
          }
          this.updateTestCasePaging(pagingInfo.targetPage, data.count)
        })
      }),
      finalize(() => {
        this.updatingTests = false
      }),
      share()
    )
    obs$.subscribe()
    return obs$
  }

  private prepareNavigationConfig() {
    this.navigationConfig = {
      systemId: this.systemId,
      organisationId: this.organisationId,
      communityId: this.communityIdOfStatement,
      actorId: this.actorId,
      specificationId: this.specId,
      domainId: this.domainId,
      showStatement: false
    }
  }

  private retrieveSnapshotLabel(snapshotId: number|undefined, labelFromNavigation: string|undefined): Observable<string|null> {
    let snapshotLabelLoaded: Observable<string|null>
    if (snapshotId != undefined) {
      if (labelFromNavigation == undefined) {
        snapshotLabelLoaded = this.conformanceService.getConformanceSnapshot(snapshotId).pipe(mergeMap((snapshot) => of(snapshot.label)))
      } else {
        snapshotLabelLoaded = of(labelFromNavigation)
      }
    } else {
      snapshotLabelLoaded = of(null)
    }
    return snapshotLabelLoaded
  }

  private appendToLabel(label: string, newPart: ConformanceStatementItem|undefined): string {
    if (newPart && !newPart.hidden) {
      if (label.length > 0) label += ' - '
      label += newPart.name
    }
    return label
  }

  breadcrumbLabel(): string {
    let label = ''
    if (this.statement) {
      const domainItem = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN)
      const specGroupItem = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION_GROUP)
      const specItem = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION)
      const actorItem = this.findByType([this.statement]!, Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.ACTOR)
      label = this.appendToLabel(label, domainItem)
      label = this.appendToLabel(label, specGroupItem)
      label = this.appendToLabel(label, specItem)
      label = this.appendToLabel(label, actorItem)
    }
    return label
  }

  private showConfigurationTab() {
    this.loadConfigurations()
    if (this.tabs) {
      this.tabIdToShow = Constants.TAB.CONFORMANCE_STATEMENT.CONFIGURATION
    }
  }

  private findByType(items: ConformanceStatementItem[], itemType: number): ConformanceStatementItem|undefined {
    if (items) {
      for (let item of items) {
        if (item.itemType == itemType) {
          return item;
        } else if (item.items) {
          return this.findByType(item.items, itemType)
        }
      }
      return undefined
    } else {
      return undefined
    }
  }

  private prepareStatement(statement: ConformanceStatementItem) {
    if (statement.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN) {
      // Hide the domain unless the user has access to any domain.
      statement.hidden = this.dataService.community?.domain != undefined
    }
  }

  loadConfigurations() {
    if (this.loadingConfiguration.status == Constants.STATUS.NONE) {
      this.loadingConfiguration.status = Constants.STATUS.PENDING
      // Wait for the initial statement load to complete (it resolves communityIdOfStatement) before
      // querying configuration data - this may already be resolved (shareReplay caches it) if the
      // configuration tab is shown well after the initial page load.
      this.initialDataLoaded$.subscribe(() => {
        const systemConfiguration = this.systemService.getSystemParameterValues(this.systemId)
        const organisationConfiguration = this.communityService.getOrganisationParameterValues(this.organisationId)
        const statementConfiguration = this.conformanceService.getStatementParameterValues(this.actorId, this.systemId)
        const propertyDocumentation = this.communityService.getPropertyDocumentation(this.communityIdOfStatement!)
        const actorPropertyDocumentation = this.actorService.getPropertyDocumentation(this.actorId)
        forkJoin([organisationConfiguration, systemConfiguration, statementConfiguration, propertyDocumentation, actorPropertyDocumentation])
        .subscribe((data) => {
          // Organisation properties
          this.organisationProperties = data[0]
          // System properties
          this.systemProperties = data[1]
          // Statement properties
          this.statementProperties = data[2]
          // Configuration documentation
          this.organisationPropertyDocumentation = data[3].organisation
          this.systemPropertyDocumentation = data[3].system
          this.statementPropertyDocumentation = data[4]
          // Determine visibility of properties
          this.organisationPropertyVisibility = this.dataService.checkPropertyVisibility(this.organisationProperties)
          this.systemPropertyVisibility = this.dataService.checkPropertyVisibility(this.systemProperties)
          this.statementPropertyVisibility = this.dataService.checkPropertyVisibility(this.statementProperties)
          // Initialise validation status
          this.organisationProperties.forEach((p) => this.propertyValidation.set('organisation'+p.id))
          this.systemProperties.forEach((p) => this.propertyValidation.set('system'+p.id))
          this.statementProperties.forEach((p) => this.propertyValidation.set('statement'+p.id))
          // Highlight validation issues
          this.applyPropertyValidation()
        }).add(() => {
          this.loadingConfiguration.status = Constants.STATUS.FINISHED
        })
      })
    }
  }

  resultFilterUpdated(choices: TestCaseFilterState) {
    this.testCaseSearchCriteria.succeeded = choices.showSuccessful
    this.testCaseSearchCriteria.failed = choices.showFailed
    this.testCaseSearchCriteria.incomplete = choices.showIncomplete
    this.testCaseSearchCriteria.optional = choices.showOptional
    this.testCaseSearchCriteria.disabled = choices.showDisabled
    this.testCaseSearchCriteria.tagKeys = choices.tagKeys
    this.testCaseSearchCriteria.untagged = choices.untagged
    this.applySearchFilters()
  }

  applySearchFilters() {
    this.loadConformanceTests()
  }

  private validateConfiguration(testSuite: ConformanceTestSuite|undefined, testCase: ConformanceTestCase|undefined): Observable<boolean> {
    if (testSuite) {
      testSuite.executionPending = true
    } else if (testCase) {
      testCase.executionPending = true
    } else {
      this.statementExecutionPending = true
    }
    // Check configurations
    const organisationParameterCheck = this.organisationService.checkOrganisationParameterValues(this.organisationId)
    const systemParameterCheck = this.systemService.checkSystemParameterValues(this.systemId)
    const statementParameterCheck = this.conformanceService.checkConfigurations(this.actorId, this.systemId)
    // Check status once everything is loaded.
    return forkJoin([organisationParameterCheck, systemParameterCheck, statementParameterCheck]).pipe(
      mergeMap((data) => {
        const organisationProperties = data[0]
        const systemProperties = data[1]
        const endpoints = data[2]
        const statementProperties = this.dataService.getEndpointParametersToDisplay(endpoints)
        let organisationConfigurationValid = this.dataService.isMemberConfigurationValid(organisationProperties)
        let systemConfigurationValid = this.dataService.isMemberConfigurationValid(systemProperties)
        let configurationValid = this.dataService.isConfigurationValid(endpoints)
        if (testSuite) {
          testSuite.executionPending = false
        } else if (testCase) {
          testCase.executionPending = false
        } else {
          this.statementExecutionPending = false
        }
        if (!configurationValid || !systemConfigurationValid || !organisationConfigurationValid) {
          // Missing configuration.
          const modalRef = this.modalService.open(MissingConfigurationModalComponent, { size: 'lg' })
          const modalInstance = modalRef.componentInstance as MissingConfigurationModalComponent
          modalInstance.organisationProperties = organisationProperties
          modalInstance.organisationConfigurationValid = organisationConfigurationValid
          modalInstance.systemProperties = systemProperties
          modalInstance.systemConfigurationValid = systemConfigurationValid
          modalInstance.statementProperties = statementProperties
          modalInstance.configurationValid = configurationValid
          modalRef.closed.subscribe((action: MissingConfigurationAction) => {
            this.organisationPropertiesCollapsed = !action.viewOrganisationProperties
            this.systemPropertiesCollapsed = !action.viewSystemProperties
            this.statementPropertiesCollapsed = !action.viewStatementProperties
            this.showConfigurationTab()
          })
          return modalRef.hidden.pipe(
            mergeMap(() => {
              return of(false)
            })
          )
        } else {
          return of(true)
        }
      })
    )
  }

  private isPropertyValid(property: CustomProperty) {
    if (property.use == "R") {
      return property.configured
    } else {
      return true
    }
  }

  private setPropertyValidation(property: CustomProperty, propertyType: 'organisation'|'system'|'statement') {
    const invalid = !this.isPropertyValid(property)
    property.showAsInvalid = invalid
    this.propertyValidation.update(propertyType+property.id, {
      invalid: invalid,
      feedback: (property.kind == "BINARY")?this.i18n.t('statements.detail.requiredFileMissing'):this.i18n.t('statements.detail.requiredValueMissing')
    })
  }

  private applyPropertyValidation() {
    this.organisationProperties.forEach(p => this.setPropertyValidation(p, 'organisation'))
    this.systemProperties.forEach(p => this.setPropertyValidation(p, 'system'))
    this.statementProperties.forEach(p => this.setPropertyValidation(p, 'statement'))
  }

  private executeHeadless(testCases: ConformanceTestCase[]) {
    const testCaseIds = testCases.map((test) => test.id)
    this.testService.startHeadlessTestSessions(testCaseIds, this.specId!, this.systemId, this.actorId, this.executionMode == this.executionModeSequential)
    .subscribe((result) => {
      if (this.isShutdownPreparationError(result)) {
        this.dataService.togglePrepareForShutdown(true)
      } else {
        this.popupService.success(this.i18n.t('statements.detail.testSessionsStarted', {count: testCaseIds.length}))
      }
    })
  }

  onTestSelect(test: ConformanceTestCase) {
    // Check status once everything is loaded.
    this.validateConfiguration(undefined, test).subscribe((proceed) => {
      if (proceed) {
        // Proceed with execution.
        if (this.executionMode == this.executionModeInteractive) {
            this.dataService.setTestsToExecute([test])
            if (this.communityId == undefined) {
              void this.routingService.toOwnTestCaseExecution(this.organisationId, this.systemId, this.actorId, test.id)
            } else {
              void this.routingService.toTestCaseExecution(this.communityId, this.organisationId, this.systemId, this.actorId, test.id)
            }
        } else {
          this.executeHeadless([test])
        }
      }
    })
  }

  private stateKey(): string {
    return `${this.systemId}|${this.actorId}|${this.snapshotId}`
  }

  private saveState() {
    const activeFiltering = !this.testCaseSearchCriteria.failed
      || !this.testCaseSearchCriteria.incomplete
      || !this.testCaseSearchCriteria.optional
      || this.testCaseSearchCriteria.disabled
      || this.testCaseSearchCriteria.testSuiteId != undefined
      || this.textProvided(this.testCaseSearchCriteria.testCaseFilterText)
      || this.testCaseSearchCriteria.tagKeys != undefined
    const pagingStatus = this.pagingControls?.getCurrentStatus()
    const activePaging = pagingStatus != undefined && pagingStatus.currentPage > 1
    if (activeFiltering || activePaging) {
      const state: DisplayState<StatementTestCaseSearchCriteria> = {
        key: this.stateKey(),
        state: this.testCaseSearchCriteria,
        paging: pagingStatus
      }
      if (state.state?.testCaseFilterOptions?.initialState) {
        state.state.testCaseFilterOptions.initialState.showIncomplete = state.state.incomplete
        state.state.testCaseFilterOptions.initialState.showFailed = state.state.failed
        state.state.testCaseFilterOptions.initialState.showSuccessful = state.state.succeeded
        state.state.testCaseFilterOptions.initialState.showOptional = state.state.optional
        state.state.testCaseFilterOptions.initialState.showDisabled = state.state.disabled
        state.state.testCaseFilterOptions.initialState.tagKeys = state.state.tagKeys
        state.state.testCaseFilterOptions.initialState.untagged = state.state.untagged
      }
      this.saveDisplayState(Constants.DISPLAY_STATE_KEY.CONFORMANCE_STATEMENT, state)
    } else {
      this.clearDisplayState(Constants.DISPLAY_STATE_KEY.CONFORMANCE_STATEMENT)
    }
  }

  onMultipleTestSelect(testSuite?: ConformanceTestSuite) {
    // Check status once everything is loaded.
    this.validateConfiguration(testSuite, undefined).subscribe((proceed) => {
      if (proceed) {
        const searchCriteria = {...this.testCaseSearchCriteria}
        searchCriteria.disabled = false
        searchCriteria.testSuiteId = testSuite?.id
        this.conformanceService.getConformanceStatementTests(this.systemId, this.actorId, this.snapshotId, searchCriteria, 1, 1000000)
          .subscribe((data) => {
            const testsToExecute: ConformanceTestCase[] = []
            data.data[0].testSuites.forEach(testSuite => {
              testsToExecute.push(...testSuite.testCases)
            })
            if (this.executionMode == this.executionModeInteractive) {
              this.dataService.setTestsToExecute(testsToExecute)
              if (this.communityId == undefined) {
                if (testSuite) {
                  void this.routingService.toOwnTestSuiteExecution(this.organisationId, this.systemId, this.actorId, testSuite.id)
                } else {
                  void this.routingService.toOwnStatementExecution(this.organisationId, this.systemId, this.actorId)
                }
              } else {
                if (testSuite) {
                  void this.routingService.toTestSuiteExecution(this.communityId, this.organisationId, this.systemId, this.actorId, testSuite.id)
                } else {
                  void this.routingService.toStatementExecution(this.communityId, this.organisationId, this.systemId, this.actorId)
                }
              }
            } else {
              this.executeHeadless(testsToExecute)
            }
          })
      }
    })
  }

  updateConfigurationDisabled() {
    return (!this.dataService.customPropertiesValid(this.organisationProperties)) ||
      (!this.dataService.customPropertiesValid(this.systemProperties)) ||
      (!this.dataService.customPropertiesValid(this.statementProperties))
  }

  private updatePropertyConfiguredStatus(property: CustomProperty) {
    if (property.kind == "SECRET") {
      property.configured = (property.changeValue == true && this.textProvided(property.value)) || (!property.changeValue && property.configured == true)
    } else if (property.kind == "BINARY") {
      property.configured = property.configured || property.file != undefined
    } else if (property.kind == "RICH_TEXT") {
      property.configured = Utils.hasRichTextContent(property.value)
    } else if (Utils.isLoneCheckboxProperty(property.kind, property.allowedValues) && property.use == 'R') {
      // A required single checkbox needs to be checked (e.g. a consent).
      property.configured = property.value == 'true'
    } else {
      // SIMPLE, MULTILINE_TEXT, CODE, RADIO_BUTTON, CHECKBOX - all hold a plain string value.
      property.configured = this.textProvided(property.value)
    }
  }

  updateConfiguration() {
    this.updateConfigurationPending = true
    const orgParams = this.canEditOrganisationConfiguration?this.organisationProperties:undefined
    const sysParams = this.canEditSystemConfiguration?this.systemProperties:undefined
    const stmParams = this.canEditStatementConfiguration?this.statementProperties:undefined
    this.conformanceService.updateStatementConfiguration(this.systemId, this.actorId, orgParams, sysParams, stmParams)
    .subscribe((error) => {
      if (!error) {
        this.popupService.success(this.i18n.t('statements.detail.configurationUpdated'))
      }
    }).add(() => {
      this.organisationProperties.forEach(p => this.updatePropertyConfiguredStatus(p))
      this.systemProperties.forEach(p => this.updatePropertyConfiguredStatus(p))
      this.statementProperties.forEach(p => this.updatePropertyConfiguredStatus(p))
      this.applyPropertyValidation()
      this.updateConfigurationPending = false
    })
  }

  canDelete() {
    return !this.isReadonly && (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && this.dataService.community!.allowStatementManagement && (this.dataService.community!.allowPostTestStatementUpdates || !this.hasTests)))
  }

  deleteConformanceStatement() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('statements.detail.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.systemService.deleteConformanceStatement(this.systemId, [this.actorId])
      .subscribe(() => {
        this.back()
        this.popupService.success(this.i18n.t('statements.detail.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  onExportConformanceStatement(format: 'xml'|'pdf') {
    this.exportPending = true
    let testCaseCount = 0
    if (this.statusCounters) {
      testCaseCount = this.statusCounters.completed + this.statusCounters.failed + this.statusCounters.other
    }
    this.reportSupportService.handleConformanceStatementReport(this.communityIdOfStatement!, this.actorId, this.systemId, this.snapshotId, format, testCaseCount)
    .subscribe(() => {
      this.exportPending = false
    })
  }

  onExportConformanceCertificate() {
    this.exportPending = true
    // Non-administrators get the certificate directly, whereas administrators can override its settings and language first.
    this.reportSupportService.handleConformanceStatementCertificate(this.communityIdOfStatement!, this.actorId, this.systemId, this.snapshotId)
    .subscribe(() => {
      // Do nothing further
    }).add(() => {
      this.exportPending = false
    })
  }

  onExportConformanceStatementDocumentation() {
    this.exportPending = true
    this.reportService.exportConformanceStatementDocumentationReport(this.actorId, this.systemId)
    .subscribe((response) => {
      const blobData = new Blob([response.body as ArrayBuffer], {type: 'application/pdf'});
      saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_statement_documentation.pdf"));
    }).add(() => {
      this.exportPending = false
    })
  }

  viewSessionsTarget = (testCase: ConformanceTestCase): NavigationTarget => {
    if (this.organisationId == this.dataService.vendor?.id) {
      return this.routingService.linkToTestHistory(this.organisationId, undefined, this.systemId, testCase.id, testCase.sessionId)
    } else {
      return this.routingService.linkToSessionDashboard(undefined, this.systemId, testCase.id, testCase.sessionId)
    }
  }

  /**
   * Called on click of the "View test sessions" option (which navigates via its own [navTarget])
   * so the "return to source" location can still be recorded before leaving this page - guarded to
   * a plain (unmodified, primary-button) click since a modified click opens the destination in a
   * new tab/window rather than navigating away from this one.
   */
  onViewSessionsNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.routingService.recordViewReturnTarget()
    }
  }

  toggleOverviewVisibility(visible: boolean, immediate?: boolean) {
    const toggle = () => {
      this.collapsedDetails = !visible
      if (immediate && this.collapsedDetails) {
        this.collapsedDetailsFinished = true
      } else if (!immediate && !this.collapsedDetails) {
        this.toggleOverviewCollapse(false)
      }
    }
    if (immediate) {
      toggle()
    } else {
      setTimeout(() => {
        toggle()
      })
    }
  }

  toggleOverviewCollapse(value: boolean) {
    setTimeout(() => {
      this.collapsedDetailsFinished = value
    }, 1)
  }

  back() {
    // If we were brought here via a "View XYZ"/"View statement" navigation, return there instead of
    // following the default hierarchical navigation below.
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      if (this.communityId == undefined) {
        void this.routingService.toOwnConformanceStatements(this.organisationId, this.systemId, this.snapshotId)
      } else {
        void this.routingService.toConformanceStatements(this.communityId, this.organisationId, this.systemId, this.snapshotId)
      }
    })
  }

  protected calculateWrapping() {
    if (this.statusInfoContainer && this.resultsContainer) {
      this.resultsWrapped = this.statusInfoContainer.nativeElement.getBoundingClientRect().top != this.resultsContainer.nativeElement.getBoundingClientRect().top
    }
  }

  refresh() {
    this.refreshPending = true
    this.loadConformanceTests().subscribe(() => {
        this.testCaseResultFilter?.clearCachedTags()
        this.refreshPending = false
    })
  }

  private loadStatementTestSuites(): Observable<TestSuiteMinimalInfo[]> {
    return this.conformanceService.getConformanceStatementTestSuitesForFiltering(this.systemId, this.actorId, this.snapshotId)
  }

  selectedTestSuiteChanged(event: FilterUpdate<TestSuiteMinimalInfo>) {
    if (event.values.active.length == 0) {
      this.testCaseSearchCriteria.testSuiteId = undefined
    } else {
      this.testCaseSearchCriteria.testSuiteId = event.values.active[0].id
    }
    this.applySearchFilters()
  }

  onTestCaseOptionsOpened(testCase: ConformanceTestCase) {
    this.testSuiteDisplayComponents?.forEach((component) => {
      component.closeOptions(testCase)
    })
  }

  toggleTestCaseExpand(expand: boolean) {
    this.testSuiteDisplayComponents?.forEach((component) => {
      component.expandAll(expand)
    })
  }

  headerClicked() {
    if (this.clickableDetails) {
      this.dataService.setConformanceStatementDetailVisibility(this.collapsedDetails)
    }
  }

  @HostListener('document:click', ['$event'])
  clickRegistered(event: Event) {
    this.testStatusDisplay?.forEach((component) => component.documentClick(event))
    this.testCaseResultFilter?.documentClick(event)
    this.testSuiteDisplayComponents?.forEach((item) => item.documentClick(event))
  }

  @HostListener('document:keyup.escape')
  escapeRegistered() {
    this.testStatusDisplay?.forEach((component) => component.documentEscape())
    this.testCaseResultFilter?.documentEscape()
    this.testSuiteDisplayComponents?.forEach((item) => item.documentEscape())
  }

  testStatusOpened(source: TestStatusBase) {
    this.testStatusDisplay?.forEach((component) => {
      if (component !== source) {
        component.close()
      }
    })
  }

  copyBadgeURL() {
    this.copyBadgePending = true
    this.conformanceService.copyBadgeURL(this.systemId, this.actorId, this.snapshotId).subscribe(() => {
      this.copyBadgePending = false
    })
  }

  previewBadge() {
    const modal = this.modalService.open(PreviewBadgeModalComponent)
    const modalInstance = modal.componentInstance as PreviewBadgeModalComponent
    modalInstance.config =  {
      systemId: this.systemId,
      actorId: this.actorId,
      snapshotId: this.snapshotId
    }
  }

  /**
   * Called on click of any of the "View X" options below (which navigate via their own
   * [navTarget]) so the "return to source" location can still be recorded before leaving this
   * page - guarded to a plain (unmodified, primary-button) click since a modified click opens the
   * destination in a new tab/window rather than navigating away from this one.
   */
  optionNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.routingService.recordViewReturnTarget()
    }
  }

  systemTarget(): NavigationTarget {
    if (this.organisationId == this.dataService.vendor?.id) {
      // This is the user's own organisation
      return this.routingService.linkToOwnSystemDetails(this.systemId!)
    } else {
      return this.routingService.linkToSystemDetails(this.communityIdOfStatement!, this.organisationId!, this.systemId!)
    }
  }

  organisationTarget(): NavigationTarget {
    if (this.organisationId == this.dataService.vendor?.id) {
      // This is the user's own organisation
      return this.routingService.linkToOwnOrganisationDetails()
    } else {
      // Another organisation
      return this.routingService.linkToOrganisationDetails(this.communityIdOfStatement!, this.organisationId!)
    }
  }

  communityTarget(): NavigationTarget {
    return this.routingService.linkToCommunity(this.communityIdOfStatement!)
  }

  actorTarget(): NavigationTarget {
    return this.routingService.linkToActor(this.domainId!, this.specId!, this.actorId!)
  }

  specificationTarget(): NavigationTarget {
    return this.routingService.linkToSpecification(this.domainId!, this.specId!)
  }

  domainTarget(): NavigationTarget {
    return this.routingService.linkToDomain(this.domainId!)
  }

  isNavigable(identifier: number|undefined): boolean {
    return identifier != undefined && identifier > 0
  }
}
