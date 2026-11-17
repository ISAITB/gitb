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

import {Component, EventEmitter, NgZone, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {SystemService} from 'src/app/services/system.service';
import {RoutingService} from 'src/app/services/routing.service';
import {System} from 'src/app/types/system';
import {ConformanceStatementItem} from 'src/app/types/conformance-statement-item';
import {ConformanceService} from 'src/app/services/conformance.service';
import {ConformanceSnapshot} from 'src/app/types/conformance-snapshot';
import {forkJoin, Observable, of} from 'rxjs';
import {ExportReportEvent} from 'src/app/types/export-report-event';
import {ReportSupportService} from 'src/app/services/report-support.service';
import {
  BaseConformanceItemDisplayComponent
} from 'src/app/components/base-conformance-item-display/base-conformance-item-display.component';
import {ConformanceSnapshotList} from 'src/app/types/conformance-snapshot-list';
import {MultiSelectConfig} from '../../../components/multi-select-filter/multi-select-config';
import {FilterUpdate} from '../../../components/test-filter/filter-update';
import {PagingEvent} from '../../../components/paging-controls/paging-event';
import {CheckboxOptionState} from '../../../components/checkbox-option-panel/checkbox-option-state';
import {ConformanceResultFullWithTestSuites} from '../../../types/conformance-result-full-with-test-suites';
import {NavigationTarget} from '../../../types/navigation-target';
import {Utils} from '../../../common/utils';

@Component({
    selector: 'app-conformance-statements',
    templateUrl: './conformance-statements.component.html',
    styleUrls: ['./conformance-statements.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceStatementsComponent extends BaseConformanceItemDisplayComponent implements OnInit {

  system?: System
  communityIdForSnapshots!: number
  systems!: System[]
  systemStatus = {status: Constants.STATUS.PENDING}
  showCreate = false
  showDomain = false
  showBack = false
  showCreateSystem = false
  conformanceSnapshots?: ConformanceSnapshot[]
  systemSelectionConfig!: MultiSelectConfig<System>

  constructor(
    dataService: DataService,
    zone: NgZone,
    private readonly systemService: SystemService,
    conformanceService: ConformanceService,
    private readonly route: ActivatedRoute,
    public readonly routingService: RoutingService,
    private readonly reportSupportService: ReportSupportService
  ) { super(dataService, zone, conformanceService) }

  ngOnInit(): void {
    this.organisationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
    let isOwnConformanceStatements = true
    if (this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID)) {
      this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
      this.communityIdForSnapshots = this.communityId
      this.showBack = this.organisationId >= 0
      isOwnConformanceStatements = false
    } else {
      this.communityIdForSnapshots = this.dataService.vendor!.community
    }
    this.restoreListViewState()
    let snapshotId: number|undefined
    if (this.route.snapshot.queryParamMap.has(Constants.NAVIGATION_QUERY_PARAM.SNAPSHOT_ID)) {
      snapshotId = Number(this.route.snapshot.queryParamMap.get(Constants.NAVIGATION_QUERY_PARAM.SNAPSHOT_ID))
    }
    this.showCreate = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && this.dataService.community!.allowStatementManagement)
    this.showCreateSystem = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.isVendorAdmin
    this.showDomain = this.dataService.isSystemAdmin || this.dataService.community?.domainId == undefined
    this.systemSelectionConfig = {
      name: "system",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      filterLabel: this.i18n.t('statements.list.selectSystem'),
      filterLabelIcon: Constants.BUTTON_ICON.SYSTEM,
      noItemsMessage: this.i18n.t('statements.list.noSystemsAvailable'),
      searchPlaceholder: this.i18n.t('statements.list.searchSystems'),
      replaceSelectedItems: new EventEmitter(),
      replaceItems: new EventEmitter()
    }
    this.createStatusOptions()
    // Load data
    const systemsLoaded = this.getSystems(snapshotId)
    let snapshotsLoaded: Observable<ConformanceSnapshotList>
    if (isOwnConformanceStatements && (this.dataService.isCommunityAdmin || this.dataService.isSystemAdmin)) {
      // Administrator organisations are not included in conformance snapshots
      snapshotsLoaded = of({snapshots: []})
    } else {
      snapshotsLoaded = this.conformanceService.getConformanceSnapshots(this.communityIdForSnapshots)
    }
    forkJoin([systemsLoaded, snapshotsLoaded]).subscribe((results) => {
      // Snapshots
      this.conformanceSnapshots = results[1].snapshots
      this.latestSnapshotButtonLabel = results[1].latest
      if (this.latestSnapshotButtonLabel == undefined || this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        this.latestSnapshotButtonLabel = this.dataService.latestConformanceStatusLabel()
      }
      if (snapshotId != undefined) {
        const referencedSnapshot = this.conformanceSnapshots.find((snapshot) => snapshot.id == snapshotId)
        if (referencedSnapshot) {
          this.activeConformanceSnapshot = referencedSnapshot
          this.snapshotButtonLabel = this.activeConformanceSnapshot.label
        } else {
          // The snapshot could have been deleted or rendered hidden.
          this.snapshotButtonLabel = this.latestSnapshotButtonLabel
        }
      } else {
        this.snapshotButtonLabel = this.latestSnapshotButtonLabel
      }
      // Systems - this will also load statements and update breadcrumbs.
      this.systemsLoaded(results[0])
    }).add(() => {
      this.systemStatus.status = Constants.STATUS.FINISHED
    })
  }

  private systemsLoaded(systems: System[]) {
    this.systems = systems
    setTimeout(() => {
      this.systemSelectionConfig.replaceItems!.emit(this.systems)
      let systemToSelect: System|undefined
      if (this.systems.length == 1) {
        systemToSelect = systems[0]
      } else if (this.route.snapshot.queryParamMap.has(Constants.NAVIGATION_QUERY_PARAM.SYSTEM_ID)) {
        const systemId = Number(this.route.snapshot.queryParamMap.get(Constants.NAVIGATION_QUERY_PARAM.SYSTEM_ID))
        systemToSelect = this.systems.find((sys) => sys.id == systemId)
      }
      if (systemToSelect) {
        this.systemSelectionConfig.replaceSelectedItems!.emit([systemToSelect])
      } else {
        this.updateBreadcrumbs()
      }
    })
  }

  private updateBreadcrumbs() {
    if (this.communityId == undefined) {
      this.routingService.ownConformanceStatementsBreadcrumbs(this.organisationId!, this.system?.id, this.system?.sname, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    } else {
      this.routingService.conformanceStatementsBreadcrumbs(this.communityId, this.organisationId!, undefined, this.system?.id, this.system?.sname, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    }
  }

  systemSelectionChanged(event: FilterUpdate<System>): void {
    this.system = event.values.active[0]
    this.updateBreadcrumbs()
    this.getConformanceStatements()
    this.updateRouting()
  }

  getConformanceStatements() {
    this.restoreState()
    let pagingEvent: PagingEvent = { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }
    if (this.initialPagingStatus != undefined) {
      pagingEvent = { targetPage: this.initialPagingStatus.currentPage, targetPageSize: this.initialPagingStatus.pageSize }
      this.initialPagingStatus = undefined
    }
    this.getConformanceStatementsInternal(pagingEvent)
  }

  filterByStatus(choices: CheckboxOptionState) {
    super.filterByStatus(choices);
    this.getConformanceStatements()
  }

  private getConformanceStatementsInternal(pagingInfo: PagingEvent) {
    if (this.dataStatus.status == Constants.STATUS.FINISHED) {
      this.updatePending = true
    } else {
      this.dataStatus.status = Constants.STATUS.PENDING
    }
    this.conformanceService.getConformanceStatementsForSystem(this.system!.id, this.activeConformanceSnapshot?.id, pagingInfo.targetPage, pagingInfo.targetPageSize, this.searchCriteria)
      .subscribe((data) => {
        this.applyTreeViewSearchResult(data, pagingInfo)
      }).add(() => {
      this.updatePending = false
      this.dataStatus.status = Constants.STATUS.FINISHED
    })
  }

  doTreeViewPaging(event: PagingEvent) {
    this.getConformanceStatementsInternal(event)
  }

  onStatementSelect(statement: ConformanceStatementItem) {
    this.routingService.recordViewReturnTarget()
    if (this.communityId == undefined) {
      void this.routingService.toOwnConformanceStatement(this.organisationId!, this.system!.id, statement.id, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    } else {
      void this.routingService.toConformanceStatement(this.organisationId!, this.system!.id, statement.id, this.communityId, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    }
  }

  /**
   * Tree-view leaf items now navigate via their own [navTarget] link (see
   * ConformanceStatementItemDisplayComponent.leafTarget()) rather than through onStatementSelect(),
   * so this only runs the "return to source" side effect - guarded to a plain (unmodified,
   * primary-button) click since a modified click opens the destination in a new tab/window rather
   * than navigating away from this one.
   */
  onStatementNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.routingService.recordViewReturnTarget()
    }
  }

  listViewStatementRowTarget = (statement: ConformanceResultFullWithTestSuites): NavigationTarget => {
    if (this.communityId == undefined) {
      return this.routingService.linkToOwnConformanceStatement(statement.organizationId, statement.systemId, statement.actorId, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    } else {
      return this.routingService.linkToConformanceStatement(statement.organizationId, statement.systemId, statement.actorId, this.communityId, this.activeConformanceSnapshot?.id, this.activeConformanceSnapshot?.label)
    }
  }

  /**
   * Bound directly in the template (evaluated on every change detection cycle, unlike the previous
   * click handler), so this must tolerate `system` being undefined rather than relying on the
   * button's [disable] state to prevent the access - the link itself is inert in that case since
   * the control is disabled.
   */
  createStatementTarget(): NavigationTarget {
    return this.routingService.linkToCreateConformanceStatement(this.organisationId!, this.system?.id ?? -1, this.communityId)
  }

  back() {
    void this.routingService.toOrganisationDetails(this.communityId!, this.organisationId!)
  }

  createSystemTarget(): NavigationTarget {
    if (this.communityId != undefined) {
      return this.routingService.linkToCreateSystem(this.communityId, this.organisationId!)
    } else {
      return this.routingService.linkToCreateOwnSystem()
    }
  }

  private updateRouting() {
    if (this.communityId != undefined) {
      void this.routingService.toConformanceStatements(this.communityId, this.organisationId!, this.system?.id, this.activeConformanceSnapshot?.id, true)
    } else {
      void this.routingService.toOwnConformanceStatements(this.organisationId!, this.system?.id, this.activeConformanceSnapshot?.id, true)
    }
  }

  snapshotSelected(snapshot?: ConformanceSnapshot) {
    const reloadNeeded = snapshot?.id != this.activeConformanceSnapshot?.id
    if (reloadNeeded) {
      this.pagingControls?.hide()
      this.activeConformanceSnapshot = snapshot
      this.snapshotButtonLabel = (snapshot == undefined)?this.latestSnapshotButtonLabel:snapshot.label
      setTimeout(() => {
        if (this.listView) {
          this.filterControl?.setToggleState(false)
          this.listViewTable?.snapshotChanged()
          this.updateRouting()
        } else {
          this.systemStatus.status = Constants.STATUS.PENDING
          this.systemService.getSystemsByOrganisation(this.organisationId!, snapshot?.id).subscribe((data) => {
            this.systemsLoaded(data)
          }).add(() => {
            // Update the routing path (to avoid loss of state on refresh).
            this.updateRouting()
            this.systemStatus.status = Constants.STATUS.FINISHED
          })
        }
      })
    }
  }

  onExportConformanceOverview(event: ExportReportEvent) {
    if (event.format == 'xml') {
      event.item.exportXmlPending = true
    } else {
      event.item.exportPdfPending = true
    }
    const reportLevel = this.determineReportLevel(event)
    let reportObservable: Observable<any>
    if (event.format == 'certificate') {
      reportObservable = this.reportSupportService.handleConformanceOverviewCertificate(this.communityIdForSnapshots, this.system!.id, event.item.id, reportLevel, this.activeConformanceSnapshot?.id)
    } else {
      reportObservable = this.reportSupportService.handleConformanceOverviewReport(this.communityIdForSnapshots, this.system!.id, event.item.id, reportLevel, this.activeConformanceSnapshot?.id, event.format)
    }
    reportObservable
    .subscribe(() => {
      // Do nothing further.
    }).add(() => {
      if (event.format == 'xml') {
        event.item.exportXmlPending = false
      } else {
        event.item.exportPdfPending = false
      }
    })
  }

  protected override overviewCertificateCommunityId(): number|undefined {
    return this.communityIdForSnapshots
  }

  exportOverview(format: 'xml'|'pdf'|'certificate') {
    this.exportPending = true
    let reportObservable: Observable<any>
    if (format == 'certificate') {
      reportObservable = this.reportSupportService.handleConformanceOverviewCertificate(this.communityIdForSnapshots, this.system!.id, undefined, "all", this.activeConformanceSnapshot?.id)
    } else {
      reportObservable = this.reportSupportService.handleConformanceOverviewReport(this.communityIdForSnapshots, this.system!.id, undefined, "all", this.activeConformanceSnapshot?.id, format)
    }
    reportObservable
    .subscribe(() => {
      // Do nothing further
    }).add(() => {
      this.exportPending = false
    })
  }

  viewTypeToggled() {
    this.recordListViewPreference()
    if (!this.listView) {
      this.systemsLoaded(this.systems)
    }
  }

  getSystems(snapshotId?: number) {
    let snapshotIdToUse = snapshotId
    if (snapshotIdToUse == undefined) {
      snapshotIdToUse = this.activeConformanceSnapshot?.id
    }
    return this.systemService.getSystemsByOrganisation(this.organisationId!, snapshotIdToUse)
  }

  protected displayStateKey(): string {
    return Constants.DISPLAY_STATE_KEY.CONFORMANCE_STATEMENTS
  }

  protected displayStateDataKey(): string {
    return `${this.organisationId}|${this.system?.id}|${this.activeConformanceSnapshot?.id}`
  }

  protected listViewDisplayStateKey(): string {
    return Constants.DISPLAY_STATE_KEY.CONFORMANCE_STATEMENTS_LIST
  }

  protected listViewDisplayStateDataKey(): string {
    return `${this.organisationId}`
  }

}
