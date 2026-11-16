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
import {ActivatedRoute, Router} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {DiagramLoaderService} from 'src/app/components/diagram/test-session-presentation/diagram-loader.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ReportService} from 'src/app/services/report.service';
import {TestService} from 'src/app/services/test.service';
import {TestResultReport} from 'src/app/types/test-result-report';
import {TestResultSearchCriteria} from 'src/app/types/test-result-search-criteria';
import {Observable} from 'rxjs';
import {RoutingService} from 'src/app/services/routing.service';
import {FieldInfo} from 'src/app/types/field-info';
import {BaseSessionDashboardComponent} from '../../sessions/base-session-dashboard.component';
import {TestResultData} from '../../../types/test-result-data';
import {TestResultForExport} from '../../admin/session-dashboard/test-result-for-export';
import {SessionColumnCase, SessionColumnsService} from 'src/app/services/session-columns.service';

@Component({
    selector: 'app-organisation-tests',
    templateUrl: './../../sessions/base-session-dashboard.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class OrganisationTestsComponent extends BaseSessionDashboardComponent implements OnInit {

  domainId?: number

  constructor(
    route: ActivatedRoute,
    reportService: ReportService,
    conformanceService: ConformanceService,
    dataService: DataService,
    confirmationDialogService: ConfirmationDialogService,
    testService: TestService,
    popupService: PopupService,
    diagramLoaderService: DiagramLoaderService,
    routingService: RoutingService,
    sessionColumnsService: SessionColumnsService,
    router: Router
  ) { super(dataService, conformanceService, reportService, confirmationDialogService, testService, popupService, route, diagramLoaderService, routingService, sessionColumnsService, router) }

  ngOnInit(): void {
    this.organisationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
    if (!this.dataService.isSystemAdmin && this.dataService.community?.domainId != undefined) {
      this.domainId = this.dataService.community.domainId
    }
    if (this.domainId == undefined) {
      this.filterState.filters.push(Constants.FILTER_TYPE.DOMAIN)
    }
    super.ngOnInit()
  }

  protected getColumnCase(): SessionColumnCase {
    return SessionColumnCase.Own
  }

  protected includeCustomPropertyFilters(): boolean {
    return false
  }

  protected includeOrganisationFilter(): boolean {
    return false
  }

  protected setBreadcrumbs() {
    this.routingService.testHistoryBreadcrumbs(this.organisationId!)
  }

  protected override stateKey(): string {
    return Constants.DISPLAY_STATE_KEY.ORGANISATION_TESTS + '|' + this.organisationId
  }

  protected showCopyForOtherRoleOption(): boolean {
    return this.dataService.isVendorUser || this.dataService.isVendorAdmin
  }

  protected showTogglePendingAdminInteractionControl(): boolean {
    return false
  }

  protected addExtraSearchCriteria(searchCriteria: TestResultSearchCriteria, filterData: { [p: string]: any } | undefined) {
    if (this.domainId != undefined) {
      searchCriteria.domainIds = [this.domainId]
    } else if (filterData) {
      searchCriteria.domainIds = filterData[Constants.FILTER_TYPE.DOMAIN]
    }
  }

  protected loadActiveTests(page: number, pageSize: number, params: TestResultSearchCriteria, forExport?: boolean): Observable<TestResultData> {
    return this.reportService.getSystemActiveTestResults(page, pageSize, this.organisationId!, params)
  }

  protected loadCompletedTests(page: number, pageSize: number, params: TestResultSearchCriteria, forExport?: boolean): Observable<TestResultData> {
    return this.reportService.getTestResults(this.organisationId!, page, pageSize, params);
  }

  protected addExtraExportData(data: TestResultData, fields: FieldInfo[]) {
    // Nothing.
  }

  protected mapExtraDataToResult(result: TestResultForExport, originalResult: TestResultReport, data: TestResultData) {
    // Nothing.
  }

  protected getExportFieldInfoForCompletedTests(): FieldInfo[] {
    return [
      { header: this.i18n.t('common.term.session'), field: 'session'},
      { header: this.dataService.labelDomain(), field: 'domain'},
      { header: this.dataService.labelSpecification(), field: 'specification'},
      { header: this.dataService.labelActor(), field: 'actor'},
      { header: this.i18n.t('common.term.testSuite'), field: 'testSuite'},
      { header: this.i18n.t('common.term.testCase'), field: 'testCase'},
      { header: this.dataService.labelSystem(), field: 'system'},
      { header: this.i18n.t('common.term.startTime'), field: 'startTime'},
      { header: this.i18n.t('common.term.endTime'), field: 'endTime'},
      { header: this.i18n.t('common.term.result'), field: 'result'},
      { header: this.i18n.t('common.term.obsolete'), field: 'obsolete'}
    ]
  }

  protected getExportFieldInfoForActiveTests(): FieldInfo[] {
    return [
      { header: this.i18n.t('common.term.session'), field: 'session'},
      { header: this.dataService.labelDomain(), field: 'domain'},
      { header: this.dataService.labelSpecification(), field: 'specification'},
      { header: this.dataService.labelActor(), field: 'actor'},
      { header: this.i18n.t('common.term.testSuite'), field: 'testSuite'},
      { header: this.i18n.t('common.term.testCase'), field: 'testCase'},
      { header: this.dataService.labelSystem(), field: 'system'},
      { header: this.i18n.t('common.term.startTime'), field: 'startTime'},
    ]
  }

  protected stopAllOperation(): Observable<void> {
    return this.testService.stopAllOrganisationSessions(this.organisationId!)
  }

  protected deleteObsoleteOperation(): Observable<void> {
    return this.conformanceService.deleteObsoleteTestResultsForOrganisation(this.organisationId!)
  }

  protected override showDeleteObsolete() {
    if (this.dataService.isVendorAdmin) {
      return this.dataService.community?.allowObsoleteSessionDeletion ?? true
    }
    return super.showDeleteObsolete()
  }

}
