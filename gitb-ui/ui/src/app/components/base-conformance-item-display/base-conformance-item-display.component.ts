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

import {AfterViewInit, Component, ElementRef, EventEmitter, HostListener, inject, NgZone, OnDestroy, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {ReportSupportService} from '../../services/report-support.service';
import {OverviewCertificateLevels} from '../../types/overview-certificate-levels';
import {CheckboxOption} from '../checkbox-option-panel/checkbox-option';
import {ConformanceStatementItem} from 'src/app/types/conformance-statement-item';
import {DataService} from 'src/app/services/data.service';
import {Constants} from 'src/app/common/constants';
import {CheckboxOptionState} from '../checkbox-option-panel/checkbox-option-state';
import {ExportReportEvent} from '../../types/export-report-event';
import {BaseComponent} from '../../pages/base-component.component';
import {ConformanceSnapshot} from '../../types/conformance-snapshot';
import {ConformanceStatementTableApi} from '../conformance-statement-table/conformance-statement-table-api';
import {TestResultSearchCriteria} from '../../types/test-result-search-criteria';
import {PagingEvent} from '../paging-controls/paging-event';
import {Observable} from 'rxjs';
import {ConformanceResultFullList} from '../../types/conformance-result-full-list';
import {ConformanceService} from '../../services/conformance.service';
import {FilterControlApi} from '../filter-control/filter-control-api';
import {PagingControlsApi} from '../paging-controls/paging-controls-api';
import {ConformanceStatementSearchCriteria} from '../../types/conformance-statement-search-criteria';
import {
  ConformanceStatementItemsDisplayComponentApi
} from '../conformance-statement-items-display/conformance-statement-items-display-component-api';
import {ConformanceStatementSearchResult} from '../../types/conformance-statement-search-result';
import {PagingPlacement} from '../paging-controls/paging-placement';
import {DisplayState} from '../../types/display-state';
import {PagingStatus} from '../paging-controls/paging-status';
import {CheckBoxOptionPanelComponentApi} from '../checkbox-option-panel/check-box-option-panel-component-api';
import {TestStatusBaseApi} from '../test-status-base/test-status-base-api';

/** Persisted display state for the list view - kept separate from the tree view's DisplayState since
 * its data key (see listViewDisplayStateDataKey()) must be available synchronously on arrival, before
 * any async system/snapshot resolution completes (list view itself is now driven by the user's
 * persisted statementsListView preference - this only carries the list table's filters/sort/paging so
 * they survive a "drill into a statement and come back" hop). */
interface ConformanceListViewDisplayState {
  filters?: {[key: string]: any}
  sortColumn?: string
  sortOrder?: string
}

@Component({
    template: '',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export abstract class BaseConformanceItemDisplayComponent extends BaseComponent implements AfterViewInit, OnDestroy {

  @ViewChild("conformanceItemTree") conformanceItemTree?: ConformanceStatementItemsDisplayComponentApi
  @ViewChild("filterControl") filterControl?: FilterControlApi
  @ViewChild("listViewTable") listViewTable?: ConformanceStatementTableApi
  @ViewChild('searchControls') searchControls?: ElementRef
  @ViewChild('selectorControls') selectorControls?: ElementRef
  @ViewChild('conformanceItemPage') conformanceItemPage?: ElementRef
  @ViewChild("pagingControls") pagingControls?: PagingControlsApi
  @ViewChild('showStatementFilter') showStatementFilter?: CheckBoxOptionPanelComponentApi

  protected static SHOW_SUCCEEDED = '0'
  protected static SHOW_FAILED = '1'
  protected static SHOW_INCOMPLETE = '2'
  protected static SHOW_ARCHIVED = '3'
  protected readonly PagingPlacement = PagingPlacement;

  readonly Constants = Constants
  /** Whether the overall overview certificate can be downloaded (for the top level of the displayed statements). */
  overviewCertificateAvailable = false
  /** The overview levels for which overview certificates are enabled in the community (once loaded). */
  overviewCertificateLevels?: OverviewCertificateLevels
  private overviewCertificateLevelsCommunityId?: number
  private readonly overviewReportSupportService = inject(ReportSupportService)
  searchCriteria: ConformanceStatementSearchCriteria = {
    succeeded: true,
    failed: true,
    incomplete: true
  }
  statusOptions: CheckboxOption[][] = []
  hasStatementsBeforeFiltering = false
  animated = true
  resizeObserver!: ResizeObserver
  searchControlsWrapped = false
  statements: ConformanceStatementItem[] = []
  latestSnapshotButtonLabel?: string
  snapshotButtonLabel?: string
  activeConformanceSnapshot?: Partial<ConformanceSnapshot>
  dataStatus = {status: Constants.STATUS.PENDING}
  filterCommands = new EventEmitter<number>()
  showExport = false
  updatePending = false
  exportPending = false
  /** Whether the list view's embedded filter is still loading its organisation/system custom
   * properties - bound to the external "Filter..." button's [pending] so the filter icon
   * turns into a spinner (the embedded filter's own header/pending icon isn't rendered). */
  filterLoading = false
  organisationId?: number
  communityId?: number
  listView = false
  initialPagingStatus?: PagingStatus
  restoredListViewFilters?: {[key: string]: any}
  restoredListViewSortColumn?: string
  restoredListViewSortOrder?: string
  restoredListViewPaging?: PagingEvent

  protected constructor(
    public readonly dataService: DataService,
    private readonly zone: NgZone,
    protected readonly conformanceService: ConformanceService
  ) {
    super()
    this.listView = dataService.statementsListView
  }

  ngAfterViewInit(): void {
    this.resizeObserver = new ResizeObserver(() => {
      this.zone.run(() => {
        this.calculateWrapping()
      })
    })
    if (this.conformanceItemPage) {
      this.resizeObserver.observe(this.conformanceItemPage.nativeElement)
    }
  }

  protected createStatusOptions(): void {
    this.statusOptions = [
      [
        {key: BaseConformanceItemDisplayComponent.SHOW_SUCCEEDED, label: this.i18n.t('statements.filter.succeeded'), default: this.searchCriteria.succeeded, iconClass: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.SUCCESS)},
        {key: BaseConformanceItemDisplayComponent.SHOW_FAILED, label: this.i18n.t('statements.filter.failed'), default: this.searchCriteria.failed, iconClass: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.FAILURE)},
        {key: BaseConformanceItemDisplayComponent.SHOW_INCOMPLETE, label: this.i18n.t('statements.filter.incomplete'), default: this.searchCriteria.incomplete, iconClass: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.UNDEFINED)},
      ]
    ]
    if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
      this.statusOptions.push([
        {key: BaseConformanceItemDisplayComponent.SHOW_ARCHIVED, label: this.i18n.t('statements.filter.archived'), default: this.searchCriteria.archived == true, iconClass: Constants.BUTTON_ICON.ARCHIVE}
      ])
    }
  }

  resetStatementFilters() {
    this.searchCriteria.filterText = undefined
    this.searchCriteria.succeeded = true
    this.searchCriteria.failed = true
    this.searchCriteria.incomplete = true
    this.searchCriteria.archived = false
  }

  filterByStatus(choices: CheckboxOptionState) {
    this.searchCriteria.succeeded = choices[BaseConformanceItemDisplayComponent.SHOW_SUCCEEDED]
    this.searchCriteria.failed = choices[BaseConformanceItemDisplayComponent.SHOW_FAILED]
    this.searchCriteria.incomplete = choices[BaseConformanceItemDisplayComponent.SHOW_INCOMPLETE]
    this.searchCriteria.archived = choices[BaseConformanceItemDisplayComponent.SHOW_ARCHIVED] == true
  }

  ngOnDestroy() {
    if (this.resizeObserver) {
      if (this.conformanceItemPage) {
        this.resizeObserver.unobserve(this.conformanceItemPage.nativeElement)
      }
    }
    this.saveState()
  }

  protected calculateWrapping() {
    if (this.selectorControls && this.searchControls) {
      this.searchControlsWrapped = this.statements.length > 0 && this.selectorControls.nativeElement.getBoundingClientRect().top != this.searchControls.nativeElement.getBoundingClientRect().top
    }
  }

  protected determineReportLevel(event: ExportReportEvent) {
    let reportLevel: 'all'|'domain'|'specification'|'group'
    if (event.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN) {
      reportLevel = "domain"
    } else if (event.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION_GROUP) {
      reportLevel = "group"
    } else if (event.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION) {
      reportLevel = "specification"
    } else {
      reportLevel = "all"
    }
    return reportLevel
  }

  toggleFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.TOGGLE)
    this.listViewTable?.toggleFilters()
  }

  clearFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.CLEAR)
    this.listViewTable?.clearFilters()
  }

  refreshFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.REFRESH)
    this.listViewTable?.refreshFilters()
  }

  onExportConformanceStatementsAsCsv() {
    this.exportPending = true
    this.listViewTable?.exportAsCsv().subscribe().add(() => {
      this.exportPending = false
    })
  }

  listViewExportChange(showExport: boolean) {
    this.showExport = showExport
  }

  protected recordListViewPreference() {
    this.dataService.setStatementsListView(this.listView)
  }

  listViewSearching(pending: boolean) {
    setTimeout(() => {
      this.updatePending = pending
    })
  }

  onFilterLoading(pending: boolean) {
    setTimeout(() => {
      this.filterLoading = pending
    })
  }

  loadConformanceStatementsForListViewFactory() {
    return (this.loadConformanceStatementsForListView).bind(this)
  }

  loadConformanceStatementsForListView(params: TestResultSearchCriteria, pagingInfo: PagingEvent, sortColumn: string, sortOrder: string): Observable<ConformanceResultFullList> {
    return this.conformanceService.getConformanceOverview(params, this.activeConformanceSnapshot?.id, false, sortColumn, sortOrder, pagingInfo.targetPage, pagingInfo.targetPageSize, this.organisationId)
  }

  exportConformanceStatementsForListViewFactory() {
    return (this.exportConformanceStatementsForListView).bind(this)
  }

  exportConformanceStatementsForListView(params: TestResultSearchCriteria, sortColumn: string, sortOrder: string): Observable<void> {
    return this.conformanceService.exportConformanceOverviewAsCsv(params, this.activeConformanceSnapshot?.id, sortColumn, sortOrder, this.organisationId)
  }

  updateTreeViewPagination(page: number, count: number) {
    this.pagingControls?.updateStatus(page, count)
  }

  resetConformanceItemTree() {
    setTimeout(() => {
      if (this.conformanceItemTree) {
        this.conformanceItemTree.reset()
      }
    })
  }

  applyTreeViewSearchResult(data: ConformanceStatementSearchResult, pagingInfo: PagingEvent) {
    this.statements = this.dataService.prepareConformanceStatementItemsForDisplay(data.data)
    this.hasStatementsBeforeFiltering = data.hasStatements
    this.updateTreeViewPagination(pagingInfo.targetPage, data.count)
    this.resetConformanceItemTree()
    this.loadOverviewCertificateLevels()
  }

  /** The community for which overview certificates apply to the displayed statements. */
  protected abstract overviewCertificateCommunityId(): number|undefined

  /**
   * Load (once per community, with a single lookup for the whole page) the levels for which overview certificates are
   * enabled, and determine whether the overall overview certificate can be downloaded.
   */
  private loadOverviewCertificateLevels() {
    const communityId = this.overviewCertificateCommunityId()
    if (communityId != this.overviewCertificateLevelsCommunityId) {
      this.overviewCertificateLevelsCommunityId = communityId
      this.overviewCertificateLevels = undefined
      if (communityId != undefined) {
        this.conformanceService.conformanceOverviewCertificateEnabledLevels(communityId).subscribe((levels) => {
          if (this.overviewCertificateLevelsCommunityId == communityId) {
            this.overviewCertificateLevels = levels
            this.updateOverviewCertificateAvailability()
          }
        })
      }
    }
    this.updateOverviewCertificateAvailability()
  }

  /**
   * Update whether an overview certificate can be downloaded for the overall overview of the displayed statements
   * (considering the user, the status and whether certificates are enabled for the top level).
   */
  protected updateOverviewCertificateAvailability() {
    if (this.statements.length == 0) {
      this.overviewCertificateAvailable = false
    } else {
      const status = this.dataService.conformanceStatusForConformanceItems(this.statements)
      this.overviewCertificateAvailable = this.overviewReportSupportService.overviewCertificateAvailable(this.overviewCertificateLevels, 'all', status)
    }
  }

  /** Restores tree-view search criteria/paging. Called once system/snapshot context is resolved
   * (their ids are part of the data key), so this only ever applies to the tree view. */
  protected restoreState() {
    if (!this.listView) {
      const existingDisplayState = this.getDisplayState<ConformanceStatementSearchCriteria>(this.displayStateKey(), true)
      if (existingDisplayState && existingDisplayState.key == this.displayStateDataKey()) {
        if (existingDisplayState.state) {
          this.searchCriteria = existingDisplayState.state
          this.createStatusOptions()
        }
        this.initialPagingStatus = existingDisplayState.paging
      }
    }
  }

  /** Restores the list view's filters/sort/paging (list view mode itself is already set from the
   * user's persisted statementsListView preference - see the constructor) - called early (synchronously
   * in ngOnInit, before any async system/snapshot resolution), which is why its data key must rely only
   * on values already known at that point (see listViewDisplayStateDataKey()). */
  protected restoreListViewState() {
    if (!this.listView) {
      return
    }
    const existingListViewState = this.getDisplayState<ConformanceListViewDisplayState>(this.listViewDisplayStateKey(), true)
    if (existingListViewState && existingListViewState.key == this.listViewDisplayStateDataKey()) {
      this.restoredListViewFilters = existingListViewState.state?.filters
      this.restoredListViewSortColumn = existingListViewState.state?.sortColumn
      this.restoredListViewSortOrder = existingListViewState.state?.sortOrder
      if (existingListViewState.paging) {
        this.restoredListViewPaging = { targetPage: existingListViewState.paging.currentPage, targetPageSize: existingListViewState.paging.pageSize }
      }
    }
  }

  protected saveState() {
    if (this.listView) {
      const tableState = this.listViewTable?.getCurrentState()
      const state: DisplayState<ConformanceListViewDisplayState> = {
        key: this.listViewDisplayStateDataKey(),
        state: { filters: tableState?.filters, sortColumn: tableState?.sortColumn, sortOrder: tableState?.sortOrder },
        paging: tableState?.paging
      }
      this.saveDisplayState(this.listViewDisplayStateKey(), state)
    } else {
      const activeFiltering = !this.searchCriteria.failed
        || this.searchCriteria.archived == true
        || !this.searchCriteria.succeeded
        || !this.searchCriteria.incomplete
        || this.textProvided(this.searchCriteria.filterText)
      const pagingStatus = this.pagingControls?.getCurrentStatus()
      const activePaging = pagingStatus != undefined && pagingStatus.currentPage > 1
      if (activeFiltering || activePaging) {
        const state: DisplayState<ConformanceStatementSearchCriteria> = {
          key: this.displayStateDataKey(),
          state: this.searchCriteria,
          paging: pagingStatus
        }
        this.saveDisplayState(this.displayStateKey(), state)
      } else {
        this.clearDisplayState(this.displayStateKey())
      }
    }
  }

  @HostListener('document:keyup.escape')
  documentEscape(): void {
    this.showStatementFilter?.documentEscape()
    this.conformanceItemTree?.documentEscape()
  }

  @HostListener('document:click', ['$event'])
  documentClick(event: Event): void {
    this.showStatementFilter?.documentClick(event)
    this.conformanceItemTree?.documentClick(event)
  }

  manageTestStatusOpened(source: TestStatusBaseApi) {
    this.conformanceItemTree?.manageTestStatusOpened(source)
  }

  protected abstract displayStateKey(): string
  protected abstract displayStateDataKey(): string
  protected abstract listViewDisplayStateKey(): string
  protected abstract listViewDisplayStateDataKey(): string

}
