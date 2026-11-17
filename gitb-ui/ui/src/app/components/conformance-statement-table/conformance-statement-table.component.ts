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

import {AfterViewInit, Component, EventEmitter, HostListener, Input, OnInit, Output, QueryList, ViewChild, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from '../../common/constants';
import {DataService} from '../../services/data.service';
import {PagingControlsApi} from '../paging-controls/paging-controls-api';
import {PagingEvent} from '../paging-controls/paging-event';
import {ConformanceResultFullWithTestSuites} from '../../types/conformance-result-full-with-test-suites';
import {ConformanceResultFullList} from '../../types/conformance-result-full-list';
import {Observable, ReplaySubject} from 'rxjs';
import {ConformanceStatementTableApi} from './conformance-statement-table-api';
import {ConformanceResultFull} from '../../types/conformance-result-full';
import {BaseComponent} from '../../pages/base-component.component';
import {ReportSupportService} from '../../services/report-support.service';
import {FilterState} from '../../types/filter-state';
import {TestResultSearchCriteria} from '../../types/test-result-search-criteria';
import {TestStatusBaseApi} from '../test-status-base/test-status-base-api';
import {StatementOptionsButtonApi} from '../statement-options-button/statement-options-button-api';
import {TestStatusBase} from '../test-status-base/test-status-base';
import {NavigationTarget} from '../../types/navigation-target';

@Component({
  selector: 'app-conformance-statement-table',
  standalone: false,
  templateUrl: './conformance-statement-table.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './conformance-statement-table.component.less'
})
export class ConformanceStatementTableComponent extends BaseComponent implements OnInit, AfterViewInit, ConformanceStatementTableApi {

  @Input() communityId?: number
  @Input() organisationId?: number
  @Input() snapshotId?: number
  @Input() statementLoader!: (searchCriteria: TestResultSearchCriteria, pagingInfo: PagingEvent, fullResults: boolean, forExport: boolean, sortColumn: string, sortOrder: string) => Observable<ConformanceResultFullList>;
  /** Restored filter selections (as previously captured via getCurrentState()), applied on first load. */
  @Input() initialFilters?: {[key: string]: any}
  @Input() initialSortColumn?: string
  @Input() initialSortOrder?: string
  @Input() initialPaging?: PagingEvent
  @Output() exportChange = new EventEmitter<boolean>()
  @Output() searchChange = new EventEmitter<boolean>()
  @Output() communityChange = new EventEmitter<number|undefined>()
  /** Forwards the embedded test-filter's custom-property loading status, so the external
   * "Filter..." button can show loading feedback (the embedded filter's own header/pending
   * icon is not rendered). */
  @Output() filterLoading = new EventEmitter<boolean>()
  @Input() rowTarget!: (statement: ConformanceResultFullWithTestSuites) => NavigationTarget
  @Output() navigating = new EventEmitter<MouseEvent>()
  @ViewChild("pagingControls") pagingControls?: PagingControlsApi
  @ViewChildren("testStatusDisplay") testStatusDisplay?: QueryList<TestStatusBaseApi>
  @ViewChildren("optionButtons") optionButtons?: QueryList<StatementOptionsButtonApi<ConformanceResultFullWithTestSuites>>

  readonly Constants = Constants
  dataStatus = {status: Constants.STATUS.PENDING}
  filterCommands = new EventEmitter<number>()
  conformanceStatements: ConformanceResultFullWithTestSuites[] = []
  sortOrder = Constants.ORDER.ASC
  sortColumn!: string
  columnCount!: number
  filterState: FilterState = {
    filters: [],
    updatePending: false,
    updateDisabled: false
  }
  showExportControls = false

  constructor(
    protected readonly dataService: DataService,
    private readonly reportSupportService: ReportSupportService
  ) { super() }

  ngOnInit(): void {
    this.filterState.names = {}
    this.filterState.names[Constants.FILTER_TYPE.RESULT] = this.i18n.t('statements.table.status')
    this.filterState.names[Constants.FILTER_TYPE.END_TIME] = this.i18n.t('statements.table.lastUpdateTime')
    this.sortColumn = Constants.FILTER_TYPE.COMMUNITY
    this.showExportControls = this.dataService.isCommunityAdmin || this.dataService.isSystemAdmin
    if (this.organisationId == undefined) {
      this.filterState.filters = [ Constants.FILTER_TYPE.SPECIFICATION, Constants.FILTER_TYPE.SPECIFICATION_GROUP, Constants.FILTER_TYPE.ACTOR, Constants.FILTER_TYPE.ORGANISATION, Constants.FILTER_TYPE.SYSTEM, Constants.FILTER_TYPE.ORGANISATION_PROPERTY, Constants.FILTER_TYPE.SYSTEM_PROPERTY, Constants.FILTER_TYPE.RESULT, Constants.FILTER_TYPE.END_TIME ]
      if (this.dataService.isSystemAdmin) {
        this.columnCount = 10
        this.filterState.filters.push(Constants.FILTER_TYPE.DOMAIN)
        this.filterState.filters.push(Constants.FILTER_TYPE.COMMUNITY)
      } else {
        this.sortColumn = Constants.FILTER_TYPE.ORGANISATION
        if (this.dataService.community!.domain == undefined) {
          this.filterState.filters.push(Constants.FILTER_TYPE.DOMAIN)
        }
        if (this.dataService.isCommunityAdmin) {
          if (this.dataService.community!.domain == undefined) {
            this.columnCount = 9
          } else {
            this.columnCount = 8
          }
        } else {
          if (this.dataService.community!.domain == undefined) {
            this.columnCount = 8
          } else {
            this.columnCount = 7
          }
        }
      }
    } else {
      this.filterState.filters = [ Constants.FILTER_TYPE.SPECIFICATION, Constants.FILTER_TYPE.SPECIFICATION_GROUP, Constants.FILTER_TYPE.ACTOR, Constants.FILTER_TYPE.SYSTEM, Constants.FILTER_TYPE.RESULT, Constants.FILTER_TYPE.END_TIME ]
      if (this.dataService.isSystemAdmin) {
        this.columnCount = 8
        this.filterState.filters.push(Constants.FILTER_TYPE.DOMAIN)
      } else {
        this.sortColumn = Constants.FILTER_TYPE.SYSTEM
        if (this.dataService.community!.domain == undefined) {
          this.columnCount = 8
          this.filterState.filters.push(Constants.FILTER_TYPE.DOMAIN)
        } else {
          this.columnCount = 7
        }
      }
    }
    if (this.initialSortColumn != undefined) {
      this.sortColumn = this.initialSortColumn
    }
    if (this.initialSortOrder != undefined) {
      this.sortOrder = this.initialSortOrder
    }
  }

  ngAfterViewInit(): void {
    // Deferred to ngAfterViewInit (rather than ngOnInit) so that the child app-test-filter (and its
    // own multi-select children) have already run their ngOnInit - this is what populates
    // filterState.filterData with any restored initialFilters selections, so the very first query
    // already reflects them instead of firing filter-less and never being retriggered. The setTimeout
    // avoids mutating filterState/dataStatus (read by this same view) within the initial CD cycle.
    setTimeout(() => {
      this.selectPage(this.initialPaging ?? { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
    })
  }

  getConformanceStatements() {
    this.selectPage({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
  }

  /** The table's current filters, sort and paging - used to persist/restore this view's state. */
  getCurrentState() {
    return {
      filters: this.filterState?.filterData ? this.filterState.filterData() : undefined,
      sortColumn: this.sortColumn,
      sortOrder: this.sortOrder,
      paging: this.pagingControls?.getCurrentStatus()
    }
  }

  doPageNavigation(event: PagingEvent) {
    this.selectPage(event)
  }

  private selectPage(pagingInfo: PagingEvent) {
    this.updateFilterState(true)
    this.getConformanceStatementsInternal(pagingInfo, false, false)
      .subscribe((data) => {
        this.conformanceStatements = data.data
        this.pagingControls?.updateStatus(pagingInfo.targetPage, data.count)
      }).add(() => {
      this.updateFilterState(false)
      this.dataStatus.status = Constants.STATUS.FINISHED
      this.exportChange.emit(this.conformanceStatements.length > 0)
    })
  }

  private updateFilterState(pending: boolean) {
    this.filterState.updatePending = pending
    this.searchChange.emit(pending)
  }

  private getCurrentSearchCriteria() {
    let searchCriteria: TestResultSearchCriteria = {}
    if (this.dataService.isCommunityAdmin) {
      searchCriteria.communityIds = [this.dataService.community!.id]
      if (this.dataService.community!.domain != undefined) {
        searchCriteria.domainIds = [this.dataService.community!.domain.id]
      }
    }
    let filterData:{[key: string]: any}|undefined = undefined
    if (this.filterState?.filterData) {
      filterData = this.filterState.filterData()
    }
    if (filterData) {
      if (this.dataService.isSystemAdmin) {
        searchCriteria.communityIds = filterData[Constants.FILTER_TYPE.COMMUNITY]
        searchCriteria.domainIds = filterData[Constants.FILTER_TYPE.DOMAIN]
      } else {
        if (this.dataService.community!.domain == undefined) {
          searchCriteria.domainIds = filterData[Constants.FILTER_TYPE.DOMAIN]
        }
      }
      searchCriteria.specIds = filterData[Constants.FILTER_TYPE.SPECIFICATION]
      searchCriteria.specGroupIds = filterData[Constants.FILTER_TYPE.SPECIFICATION_GROUP]
      searchCriteria.actorIds = filterData[Constants.FILTER_TYPE.ACTOR]
      searchCriteria.organisationIds = filterData[Constants.FILTER_TYPE.ORGANISATION]
      searchCriteria.systemIds = filterData[Constants.FILTER_TYPE.SYSTEM]
      searchCriteria.results = filterData[Constants.FILTER_TYPE.RESULT]
      searchCriteria.endTimeBeginStr = filterData.endTimeBeginStr
      searchCriteria.endTimeEndStr = filterData.endTimeEndStr
      searchCriteria.organisationProperties = filterData.organisationProperties
      searchCriteria.systemProperties = filterData.systemProperties
    }
    if (this.communityId == undefined) {
      if (searchCriteria.communityIds != undefined && searchCriteria.communityIds.length == 1) {
        this.communityChange.emit(searchCriteria.communityIds[0])
      } else {
        this.communityChange.emit(undefined)
      }
    }
    return searchCriteria
  }

  private getConformanceStatementsInternal(pagingInfo: PagingEvent, fullResults: boolean, forExport: boolean) {
    return new Observable<ConformanceResultFullList>((subscriber) => {
      let params = this.getCurrentSearchCriteria()
      this.statementLoader(params, pagingInfo, fullResults, forExport, this.sortColumn, this.sortOrder)
        .subscribe((data: ConformanceResultFullList) => {
          for (let conformanceStatement of data.data) {
            const completedCountToConsider = Number(conformanceStatement.completedToConsider)
            const failedCountToConsider = Number(conformanceStatement.failedToConsider)
            const undefinedCountToConsider = Number(conformanceStatement.undefinedToConsider)
            conformanceStatement.counters = {
              completed: Number(conformanceStatement.completed),
              failed: Number(conformanceStatement.failed),
              other: Number(conformanceStatement.undefined),
              completedOptional: Number(conformanceStatement.completedOptional),
              failedOptional: Number(conformanceStatement.failedOptional),
              otherOptional: Number(conformanceStatement.undefinedOptional),
              completedToConsider: completedCountToConsider,
              failedToConsider: failedCountToConsider,
              otherToConsider: undefinedCountToConsider
            }
            conformanceStatement.overallStatus = this.dataService.conformanceStatusForTests(completedCountToConsider, failedCountToConsider, undefinedCountToConsider)
          }
          subscriber.next(data)
        }).add(() => {
        this.dataStatus = {status: Constants.STATUS.FINISHED}
        subscriber.complete()
      })
    })
  }

  toggleFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.TOGGLE)
  }

  clearFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.CLEAR)
  }

  snapshotChanged() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.CLEAR_WITHOUT_RELOAD)
    this.reloadData()
  }

  refreshFilters() {
    this.filterCommands.emit(Constants.FILTER_COMMAND.REFRESH)
  }

  sort(column: string) {
    if (column == this.sortColumn) {
      if (this.sortOrder == Constants.ORDER.DESC) {
        this.sortOrder = Constants.ORDER.ASC
      } else {
        this.sortOrder = Constants.ORDER.DESC
      }
    } else {
      this.sortColumn = column
      this.sortOrder = Constants.ORDER.DESC
    }
    this.getConformanceStatements()
  }

  trackStatement(index: number, statement: ConformanceResultFullWithTestSuites): string {
    return `${statement.actorId}_${statement.systemId}_${this.snapshotId}`;
  }

  onExportConformanceStatement(statement: ConformanceResultFull, format: 'xml'|'pdf'|'certificate') {
    if (format == 'xml') {
      statement.exportXmlPending = true
    } else {
      statement.exportPdfPending = true
    }
    const testCaseCount = statement.completed + statement.failed + statement.undefined
    let reportObservable: Observable<any>
    if (format == 'certificate') {
      reportObservable = this.reportSupportService.handleConformanceStatementCertificate(statement.communityId, statement.actorId, statement.systemId, this.snapshotId)
    } else {
      reportObservable = this.reportSupportService.handleConformanceStatementReport(statement.communityId, statement.actorId, statement.systemId, this.snapshotId, format, testCaseCount)
    }
    reportObservable
      .subscribe(() => {
        // Do nothing further
      })
      .add(() => {
        if (format == 'xml') {
          statement.exportXmlPending = false
        } else {
          statement.exportPdfPending = false
        }
      })
  }

  exportAsCsv(): Observable<void> {
    const status$ = new ReplaySubject<void>(1);
    const pagingInfo = {
      targetPage: 1,
      targetPageSize: 100000000
    }
    this.getConformanceStatementsInternal(pagingInfo, true, true)
      .subscribe((data) => {
        let headers: string[] = []
        let columnMap: string[] = []
        if (!this.dataService.isCommunityAdmin) {
          headers.push(this.i18n.t('common.term.community'))
          columnMap.push("communityName")
        }
        headers.push(this.dataService.labelOrganisation())
        columnMap.push("organizationName")
        if (data.orgParameters != undefined) {
          for (let param of data.orgParameters) {
            headers.push(this.i18n.t('sessions.dashboard.exportOrganisationProperty', {property: param}))
            columnMap.push("orgparam_"+param)
          }
        }
        headers.push(this.dataService.labelSystem())
        columnMap.push("systemName")
        if (data.sysParameters != undefined) {
          for (let param of data.sysParameters) {
            headers.push(this.i18n.t('sessions.dashboard.exportSystemProperty', {property: param}))
            columnMap.push("sysparam_"+param)
          }
        }
        if (!this.dataService.isCommunityAdmin || this.dataService.isCommunityAdmin && this.dataService.community!.domain == undefined) {
          headers.push(this.dataService.labelDomain())
          columnMap.push("domainName")
        }
        headers = headers.concat([this.dataService.labelSpecification(), this.dataService.labelActor(), this.i18n.t('common.term.testSuite'), this.i18n.t('common.term.testCase'), this.i18n.t('common.term.result')])
        columnMap = columnMap.concat(["specName", "actorName", "testSuiteName", "testCaseName", "result"])
        this.dataService.exportPropertiesAsCsv(headers, columnMap, data.data)
        status$.next()
      }).add(() => {
      status$.complete()
    })
    return status$.asObservable()
  }

  reloadData() {
    this.dataStatus.status = Constants.STATUS.PENDING
    this.getConformanceStatements()
  }

  statementClicked(event: MouseEvent) {
    this.navigating.emit(event)
  }

  @HostListener('document:click', ['$event'])
  clickRegistered(event: Event) {
    this.testStatusDisplay?.forEach((component) => component.documentClick(event))
    this.optionButtons?.forEach((component) => component.documentClick(event))
  }

  @HostListener('document:keyup.escape')
  escapeRegistered() {
    this.testStatusDisplay?.forEach((component) => component.documentEscape())
    this.optionButtons?.forEach((component) => component.documentEscape())
  }

  expandedStatusIcons(source: TestStatusBase) {
    this.testStatusDisplay?.forEach((component) => {
      if (component !== source) {
        component.close()
      }
    })
  }
}
