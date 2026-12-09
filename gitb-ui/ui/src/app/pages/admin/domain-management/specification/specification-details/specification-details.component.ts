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

import {Component, EventEmitter, HostListener, OnDestroy, OnInit, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import {CheckboxOption} from 'src/app/components/checkbox-option-panel/checkbox-option';
import {CheckboxOptionState} from 'src/app/components/checkbox-option-panel/checkbox-option-state';
import {CheckBoxOptionPanelComponentApi} from 'src/app/components/checkbox-option-panel/check-box-option-panel-component-api';
import {BreadcrumbService} from 'src/app/services/breadcrumb.service';
import {ActivatedRoute, Router} from '@angular/router';
import {finalize, forkJoin, map, mergeMap, Observable, of, share, Subject, tap} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {LinkSharedTestSuiteModalComponent} from 'src/app/modals/link-shared-test-suite-modal/link-shared-test-suite-modal.component';
import {TestSuiteUploadModalComponent} from 'src/app/modals/test-suite-upload-modal/test-suite-upload-modal.component';
import {TestSuiteUploadResult} from 'src/app/modals/test-suite-upload-modal/test-suite-upload-result';
import {BaseTabbedComponent} from 'src/app/pages/base-tabbed-component';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {SpecificationService} from 'src/app/services/specification.service';
import {Actor} from 'src/app/types/actor';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {Specification} from 'src/app/types/specification';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {TableColumns} from 'src/app/common/table-columns';
import {TestSuite} from 'src/app/types/test-suite';
import {FilterUpdate} from 'src/app/components/test-filter/filter-update';
import {MultiSelectConfig} from 'src/app/components/multi-select-filter/multi-select-config';
import {PagingEvent} from 'src/app/components/paging-controls/paging-event';
import {TableApi} from 'src/app/components/table/table-api';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {DisplayState} from 'src/app/types/display-state';
import {NavigationTarget} from 'src/app/types/navigation-target';

/** Persisted search/paging state for the Test suites tab - restored when returning here (e.g. via
 * Back from a test suite's detail page). */
interface SpecificationListState {
  filter?: string
}

/** Persisted display options of the Actors tab. */
interface SpecificationActorListState {
  showHidden: boolean
  showArchived: boolean
}

@Component({
    selector: 'app-specification-details',
    templateUrl: './specification-details.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SpecificationDetailsComponent extends BaseTabbedComponent implements OnInit, OnDestroy {

  private readonly breadcrumbService = inject(BreadcrumbService)

  @ViewChild("testSuiteTable") testSuiteTable?: TableApi
  @ViewChild("actorTable") actorTable?: TableApi
  @ViewChild("actorFilter") actorFilter?: CheckBoxOptionPanelComponentApi

  sharedTestSuiteId?: number
  specification: Partial<Specification> = {}
  actors: Actor[] = []
  testSuites: TestSuite[] = []
  sharedTestSuites: TestSuite[] = []
  availableSharedTestSuitesLoaded = false
  domainId!: number
  communityId?: number
  specificationId!: number
  actorStatus = {status: Constants.STATUS.NONE}
  testSuiteStatus = {status: Constants.STATUS.NONE}
  actorPage = 1
  testSuitePage = 1
  actorTotal = 0
  testSuiteTotal = 0
  testSuiteTableColumns: TableColumnDefinition[] = [
    { field: 'identifier', title: this.i18n.t('common.term.id') },
    { field: 'sname', title: this.i18n.t('common.term.name') },
    { field: 'description', title: this.i18n.t('common.term.description') },
    { field: 'version', title: this.i18n.t('common.term.version') },
    TableColumns.flag('shared', Constants.BUTTON_ICON.SHARED, this.i18n.t('testSuite.sharedFlagTooltip'))
  ]
  actorTableColumns: TableColumnDefinition[] = [
    { field: 'actorId', title: this.i18n.t('common.term.id') },
    { field: 'name', title: this.i18n.t('common.term.name') },
    { field: 'description', title: this.i18n.t('common.term.description') },
    TableColumns.flag('default', Constants.BUTTON_ICON.DEFAULT, this.i18n.t('admin.domain.defaultActorFlagTooltip')),
    TableColumns.flag('hidden', Constants.BUTTON_ICON.HIDE, this.i18n.t('common.term.hidden')),
    TableColumns.flag('archived', Constants.BUTTON_ICON.ARCHIVE, this.i18n.t('common.term.archived'))
  ]
  /** Whether the specification is archived (as saved). */
  archived = false
  showHiddenActors = false
  showArchivedActors = false
  actorFilterOptions: CheckboxOption[][] = [[
    { key: 'hidden', label: this.i18n.t('admin.domain.showHiddenActors'), default: false, iconClass: Constants.BUTTON_ICON.HIDE },
    { key: 'archived', label: this.i18n.t('admin.domain.showArchivedActors'), default: false, iconClass: Constants.BUTTON_ICON.ARCHIVE }
  ]]
  savePending = false
  deletePending = false
  linkPending = false
  unlinkPending = false
  loaded = false
  testSuitesRefreshing = false
  actorsRefreshing = false
  testSuiteFilter?: string

  linkSharedSelectionConfig!: MultiSelectConfig<TestSuite>
  unlinkSharedSelectionConfig!: MultiSelectConfig<TestSuite>
  private viewReturnTarget?: string

  constructor(
    public readonly dataService: DataService,
    private readonly conformanceService: ConformanceService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly specificationService: SpecificationService,
    public readonly routingService: RoutingService,
    route: ActivatedRoute,
    router: Router,
    private readonly popupService: PopupService,
    private readonly modalService: NgbModal
  ) { super(router, route) }

  loadTab(tabIndex: number): void {
    if (tabIndex == Constants.TAB.SPECIFICATION.TEST_SUITES) {
      this.loadTestSuites()
    } else {
      this.loadActors()
    }
  }

  ngOnDestroy(): void {
    if (this.testSuiteStatus.status != Constants.STATUS.NONE) {
      const state: DisplayState<SpecificationListState> = {
        key: String(this.specificationId),
        state: { filter: this.testSuiteFilter },
        paging: this.testSuiteTable?.getPagingControls()?.getCurrentStatus()
      }
      this.saveDisplayState(Constants.DISPLAY_STATE_KEY.SPECIFICATION_TEST_SUITES, state)
    }
    if (this.actorStatus.status != Constants.STATUS.NONE) {
      const actorState: DisplayState<SpecificationActorListState> = {
        key: String(this.specificationId),
        state: { showHidden: this.showHiddenActors, showArchived: this.showArchivedActors }
      }
      this.saveDisplayState(Constants.DISPLAY_STATE_KEY.SPECIFICATION_ACTORS, actorState)
    }
  }

  ngOnInit(): void {
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.domainId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.DOMAIN_ID))
    this.specificationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SPECIFICATION_ID))
    if (this.dataService.isCommunityAdmin) {
      this.communityId = this.dataService.vendor?.community
    } else {
      this.communityId = this.route.snapshot.data[Constants.NAVIGATION_DATA.IMPLICIT_COMMUNITY_ID] as number|undefined
    }
    // Restore the display options of the actors.
    const actorState = this.getDisplayState<SpecificationActorListState>(Constants.DISPLAY_STATE_KEY.SPECIFICATION_ACTORS, true)
    if (actorState && actorState.key == String(this.specificationId) && actorState.state) {
      this.showHiddenActors = actorState.state.showHidden
      this.showArchivedActors = actorState.state.showArchived
      this.actorFilterOptions[0][0].default = this.showHiddenActors
      this.actorFilterOptions[0][1].default = this.showArchivedActors
    }
    this.linkSharedSelectionConfig = {
      name: 'sharedTestSuitesAvailable',
      textField: 'identifier',
      singleSelection: true,
      filterLabel: this.i18n.t('testSuite.linkShared'),
      filterLabelIcon: Constants.BUTTON_ICON.NEW,
      noItemsMessage: this.i18n.t('testSuite.noSharedAvailableToLink'),
      searchPlaceholder: this.i18n.t('testSuite.searchSinglePlaceholder'),
      clearItems: new EventEmitter(),
      loader: () => this.loadAvailableSharedTestSuites()
    }
    this.unlinkSharedSelectionConfig = {
      name: 'sharedTestSuitesLinked',
      textField: 'identifier',
      singleSelection: true,
      filterLabel: this.i18n.t('testSuite.unlinkShared'),
      filterLabelIcon: Constants.BUTTON_ICON.REMOVE,
      searchPlaceholder: this.i18n.t('testSuite.searchSinglePlaceholder'),
      clearItems: new EventEmitter(),
      loader: () => this.loadLinkedSharedTestSuites()
    }
    const groupObservable = this.specificationService.getDomainSpecificationGroups(this.domainId)
    .pipe(
      mergeMap((data) => {
        return of(data)
      }),
      share()
    )
		const specObservable = this.conformanceService.getSpecification(this.specificationId)
    .pipe(
      map((data) => {
        this.specification = data
        this.archived = data.archived == true
        if (!this.specification.group) {
          // Set to undefined to make sure the "undefined" option in the group select is pre-selected.
          this.specification.group = undefined
          this.specification.groupObject = undefined
        }
        if (this.specification.badges) {
          this.specification.badges.specificationId = this.specificationId
          this.specification.badges.enabled = this.specification.badges.success != undefined && this.specification.badges.success.enabled!
          this.specification.badges.initiallyEnabled = this.specification.badges.enabled
          this.specification.badges.failureBadgeActive = this.specification.badges.failure != undefined && this.specification.badges.failure.enabled!
          this.specification.badges.successBadgeForReportActive = this.specification.badges.successForReport != undefined && this.specification.badges.successForReport.enabled!
          this.specification.badges.otherBadgeForReportActive = this.specification.badges.otherForReport != undefined && this.specification.badges.otherForReport.enabled!
          this.specification.badges.failureBadgeForReportActive = this.specification.badges.failureForReport != undefined && this.specification.badges.failureForReport.enabled!
        }
      }),
      share()
    )
    forkJoin([groupObservable, specObservable]).subscribe((data) => {
      this.specification.groups = data[0]
      if (this.specification.groups && this.specification.groups.length > 0 && this.specification.group != undefined) {
        this.specification.groupObject = this.specification.groups.find(x => x.id == this.specification.group)
      }
      // The label ("group - specification") is resolved by the server (in the language in use).
      this.routingService.publishBreadcrumbs(this.routingService.specificationBreadcrumbs(this.domainId, this.specificationId))
    }).add(() => {
      this.loaded = true
    })
  }

  loadActors(forceLoad?: boolean) {
    if (this.actorStatus.status == Constants.STATUS.NONE || forceLoad) {
      this.loadActorsInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }, forceLoad)
    } else {
      this.updateActorPaging(this.actorPage, this.actorTotal)
    }
  }

  loadTestSuites(forceLoad?: boolean) {
    if (this.testSuiteStatus.status == Constants.STATUS.NONE) {
      this.linkSharedSelectionConfig.clearItems?.emit()
      this.unlinkSharedSelectionConfig.clearItems?.emit()
      let targetPaging: PagingEvent = { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }
      const existingState = this.getDisplayState<SpecificationListState>(Constants.DISPLAY_STATE_KEY.SPECIFICATION_TEST_SUITES, true)
      if (existingState && existingState.key == String(this.specificationId)) {
        if (existingState.state) {
          this.testSuiteFilter = existingState.state.filter
        }
        if (existingState.paging) {
          targetPaging = { targetPage: existingState.paging.currentPage, targetPageSize: existingState.paging.pageSize }
        }
      }
      this.loadTestSuitesInternal(targetPaging).subscribe(() => {
      })
    } else if (forceLoad) {
      this.linkSharedSelectionConfig.clearItems?.emit()
      this.unlinkSharedSelectionConfig.clearItems?.emit()
      this.loadTestSuitesInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }, true).subscribe(() => {
      })
    } else {
      this.updateTestSuitePaging(this.testSuitePage, this.testSuiteTotal)
    }
  }

  loadTestSuitesInternal(pagingInfo?: PagingEvent, forceLoad?: boolean): Observable<{all: TestSuite[], shared: TestSuite[]}> {
    if (this.testSuiteStatus.status == Constants.STATUS.NONE || forceLoad) {
      this.testSuites = []
      this.sharedTestSuites = []
      const specTestSuites$ = this.loadSpecificationTestSuites(pagingInfo ?? { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
      const sharedTestSuites$ = this.conformanceService.getSpecSharedTestSuites(this.specificationId)
      return forkJoin([specTestSuites$, sharedTestSuites$]).pipe(
        mergeMap((data) => {
          this.sharedTestSuites = data[1]
          this.availableSharedTestSuitesLoaded = false
          return of({
            all: this.testSuites,
            shared: this.sharedTestSuites
          })
        })
      )
    } else {
      return of({
        all: this.testSuites,
        shared: this.sharedTestSuites
      })
    }
  }

  private loadActorsInternal(pagingInfo: PagingEvent, forceLoad?: boolean) {
    if (this.actorStatus.status == Constants.STATUS.FINISHED || forceLoad) {
      this.actorsRefreshing = true
    } else {
      this.actorStatus.status = Constants.STATUS.PENDING
    }
    this.conformanceService.searchActorsWithSpecificationId(this.specificationId, pagingInfo.targetPage, pagingInfo.targetPageSize, this.showHiddenActors, this.showArchivedActors)
      .subscribe((data) => {
        // Archived actors are by definition hidden and never the default.
        this.actors = data.data.map(actor => actor.archived ? { ...actor, hidden: true, default: false } : actor)
        this.updateActorPaging(pagingInfo.targetPage, data.count)
      }).add(() => {
        this.actorsRefreshing = false
        this.actorStatus.status = Constants.STATUS.FINISHED
    })
  }

  private updateTestSuitePaging(page: number, count: number) {
    this.testSuiteTable?.getPagingControls()?.updateStatus(page, count)
    this.testSuitePage = page
    this.testSuiteTotal = count
  }

  private updateActorPaging(page: number, count: number) {
    this.actorTable?.getPagingControls()?.updateStatus(page, count)
    this.actorPage = page
    this.actorTotal = count
  }

  applyFilter() {
    this.refreshTestSuites()
  }

  filterActors(choices: CheckboxOptionState) {
    this.showHiddenActors = choices['hidden']
    this.showArchivedActors = choices['archived']
    this.loadActorsInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }, true)
  }

  @HostListener('document:click', ['$event'])
  clickRegistered(event: Event) {
    this.actorFilter?.documentClick(event)
  }

  @HostListener('document:keyup.escape')
  escapeRegistered() {
    this.actorFilter?.documentEscape()
  }

  refreshTestSuites() {
    return this.loadSpecificationTestSuites({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
  }

  doTestSuitePaging(event: PagingEvent) {
    this.loadSpecificationTestSuites(event)
    if (event.pageSizeChanged) {
      this.actorStatus.status = Constants.STATUS.NONE
    }
  }

  doActorPaging(event: PagingEvent) {
    this.loadActorsInternal(event)
    if (event.pageSizeChanged) {
      this.testSuiteStatus.status = Constants.STATUS.NONE
    }
  }

  private loadSpecificationTestSuites(pagingInfo: PagingEvent) {
    if (this.testSuiteStatus.status == Constants.STATUS.FINISHED) {
      this.testSuitesRefreshing = true
    } else {
      this.testSuiteStatus.status = Constants.STATUS.PENDING
    }
    const finished$ = new Subject<void>();
    this.conformanceService.getTestSuites(this.specificationId, this.testSuiteFilter, pagingInfo.targetPage, pagingInfo.targetPageSize).pipe(
      tap((data) => {
        this.testSuites = data.data
        this.updateTestSuitePaging(pagingInfo.targetPage, data.count!)
      }),
      finalize(() => {
        this.testSuitesRefreshing = false
        this.testSuiteStatus.status = Constants.STATUS.FINISHED
        finished$.next()
        finished$.complete()
      })
    ).subscribe()
    return finished$.asObservable()
  }


	uploadTestSuite() {
    const modal = this.modalService.open(TestSuiteUploadModalComponent, { size: 'lg', backdrop: 'static', keyboard: false })
    const modalInstance = modal.componentInstance as TestSuiteUploadModalComponent
    modalInstance.availableSpecifications = [this.specification as Specification]
    modalInstance.testSuitesVisible = true
    modalInstance.domainId = this.domainId
    modal.closed.subscribe((testSuitesUpdated?: boolean) => {
      if (testSuitesUpdated) {
        this.loadTestSuites(true)
        this.loadActors(true)
      }
    })
  }

  loadLinkedSharedTestSuites(): Observable<TestSuite[]> {
    return this.loadTestSuitesInternal().pipe(
      map((data) => {
        return data.shared
      })
    )
  }

  loadAvailableSharedTestSuites(): Observable<TestSuite[]> {
    const sharedTestSuitesInDomain$ = this.conformanceService.getSharedTestSuites(this.domainId)
    const specificationTestSuites$ = this.loadTestSuitesInternal()
    return forkJoin([sharedTestSuitesInDomain$, specificationTestSuites$]).pipe(
      map((results) => {
        const sharedTestSuitesInDomain = results[0]
        const sharedTestSuitesInSpecification = results[1].shared
        return sharedTestSuitesInDomain.filter((testSuite) => {
          const foundTestSuite = sharedTestSuitesInSpecification.find((linkedTestSuite) => linkedTestSuite.id == testSuite.id)
          return foundTestSuite == undefined
        })
      })
    )
  }

  linkTestSuite(event: FilterUpdate<TestSuite>) {
    const testSuite = event.values.active[0]
    this.linkPending = true
    this.clearAlerts()
    this.conformanceService.linkSharedTestSuite(testSuite.id, [this.specificationId]).pipe(
      mergeMap((result) => {
        if (result.needsConfirmation) {
          const modalRef = this.modalService.open(LinkSharedTestSuiteModalComponent, { size: 'lg', keyboard: false, backdrop: 'static' })
          const modalInstance = modalRef.componentInstance as LinkSharedTestSuiteModalComponent
          modalInstance.testSuiteId = testSuite.id
          modalInstance.domainId = this.domainId
          modalInstance.step = 'confirm'
          modalInstance.uploadResult = result
          modalInstance.availableSpecifications = [this.specification as Specification]
          return modalInstance.completed
        } else if (result.success) {
          this.popupService.success(this.i18n.t('testSuite.linkedToSpecification'))
          this.linkPending = false
          return of(true)
        } else {
          this.showErrorMessage(result)
          this.linkPending = false
          return of(false)
        }
      }),
      share()
    ).subscribe((reloadData) => {
      if (reloadData) {
        this.loadTestSuites(true)
        // Actors may have been updated through the linking process
        this.actorStatus.status = Constants.STATUS.NONE
      }
      this.linkPending = false
    })
  }

  showErrorMessage(uploadResult: TestSuiteUploadResult) {
    let msg: string
    if (uploadResult != undefined) {
      if (uploadResult.errorInformation != undefined) {
        msg = this.i18n.t('testSuite.processingErrorWithInfo', {info: uploadResult.errorInformation})
      } else {
        msg = this.i18n.t('testSuite.processingError')
      }
    } else {
      msg = this.i18n.t('testSuite.processingErrorEmptyResponse')
    }
    this.addAlertError(msg)
  }

  unlinkTestSuite(event: FilterUpdate<TestSuite>) {
    const testSuite = event.values.active[0]
    this.unlinkPending = true
    this.conformanceService.unlinkSharedTestSuite(testSuite.id, [this.specificationId]).subscribe(() => {
      this.popupService.success(this.i18n.t('testSuite.unlinkedFromSpecification'))
    }).add(() => {
      this.loadTestSuites(true)
      this.unlinkPending = false
    })
  }

	actorRowTarget = (actor: Actor): NavigationTarget => {
    return this.routingService.linkToActor(this.domainId, this.specificationId, actor.id)
  }

	testSuiteRowTarget = (testSuite: TestSuite): NavigationTarget => {
    return this.routingService.linkToTestSuite(this.domainId, this.specificationId, testSuite.id)
  }

	deleteSpecification() {
		this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.domain.specificationDeleteConfirm'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
		.subscribe(() => {
      this.deletePending = true
      this.specificationService.deleteSpecification(this.specificationId)
      .subscribe(() => {
        void this.routingService.toDomain(this.domainId)
        this.popupService.success(this.i18n.t('admin.domain.specificationDeleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

	saveSpecificationChanges() {
    if (!this.saveDisabled()) {
      this.savePending = true
      this.specificationService.updateSpecification(this.specificationId, this.specification.sname!, this.specification.fname!, this.specification.description, this.specification.documentation, this.specification.reportMetadata, this.specification.hidden, this.specification.group, this.specification.badges!, this.dataService.dataTranslationsSupported ? this.specification.translations : undefined, this.specification.archived)
        .subscribe(() => {
          this.archived = this.specification.archived == true
          // The actors' status depends on that of the specification.
          if (this.actorStatus.status != Constants.STATUS.NONE) {
            this.loadActorsInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }, true)
          }
          this.popupService.success(this.i18n.t('admin.domain.specificationUpdated'))
          this.breadcrumbService.refreshLabel(BreadcrumbType.specification, this.specificationId)
        }).add(() => {
        this.savePending = false
      })
    }
  }

	saveDisabled() {
    return !this.loaded || this.deletePending || this.savePending || !(
      this.textProvided(this.specification?.sname) &&
      this.textProvided(this.specification?.fname) &&
      this.dataService.badgesValid(this.specification?.badges)
    )
  }

	back() {
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      if (this.sharedTestSuiteId) {
        void this.routingService.toSharedTestSuite(this.domainId, this.sharedTestSuiteId)
      } else {
        void this.routingService.toDomain(this.domainId)
      }
    })
  }

}
