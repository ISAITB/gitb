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

import {Component, EventEmitter, HostListener, OnDestroy, OnInit, QueryList, ViewChild, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ReportService} from 'src/app/services/report.service';
import {RoutingService} from 'src/app/services/routing.service';
import {TestSuiteService} from 'src/app/services/test-suite.service';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {TestCase} from 'src/app/types/test-case';
import {TestSuiteWithTestCases} from 'src/app/types/test-suite-with-test-cases';
import {saveAs} from 'file-saver';
import {Specification} from 'src/app/types/specification';
import {LinkSharedTestSuiteModalComponent} from 'src/app/modals/link-shared-test-suite-modal/link-shared-test-suite-modal.component';
import {finalize, forkJoin, Observable, tap} from 'rxjs';
import {ConformanceTestCase} from '../../../../organisation/conformance-statement/conformance-test-case';
import {ConformanceTestCaseGroup} from '../../../../organisation/conformance-statement/conformance-test-case-group';
import {NavigationTarget} from '../../../../../types/navigation-target';
import {FilterUpdate} from '../../../../../components/test-filter/filter-update';
import {MultiSelectConfig} from '../../../../../components/multi-select-filter/multi-select-config';
import {BaseTabbedComponent} from '../../../../base-tabbed-component';
import {TestCaseDisplayComponentApi} from '../../../../../components/test-case-display/test-case-display-component-api';
import {PagingPlacement} from '../../../../../components/paging-controls/paging-placement';
import {PagingEvent} from '../../../../../components/paging-controls/paging-event';
import {share} from 'rxjs/operators';
import {PagingControlsApi} from '../../../../../components/paging-controls/paging-controls-api';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {TableApi} from '../../../../../components/table/table-api';
import {DisplayState} from '../../../../../types/display-state';

/** Persisted search/paging state for the Test cases tab - restored when returning here (e.g. via
 * Back from a test case's detail page). */
interface TestSuiteListState {
  filter?: string
}

@Component({
    selector: 'app-test-suite-details',
    templateUrl: './test-suite-details.component.html',
    styleUrls: ['./test-suite-details.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestSuiteDetailsComponent extends BaseTabbedComponent implements OnInit, OnDestroy {

  @ViewChildren("testCaseDisplayComponent") testCaseDisplayComponents?: QueryList<TestCaseDisplayComponentApi>
  @ViewChild("linkedSpecificationsTable") linkedSpecificationsTable?: TableApi
  @ViewChild("pagingControls") pagingControls?: PagingControlsApi

  testSuite: Partial<TestSuiteWithTestCases> = {}
  domainId!: number
  specificationId?: number
  testSuiteId!: number
  dataStatus = {status: Constants.STATUS.NONE}
  specificationStatus = {status: Constants.STATUS.NONE}
  specificationTableColumns: TableColumnDefinition[] = [
    { field: 'sname', title: this.i18n.t('common.term.specification') },
    { field: 'description', title: this.i18n.t('common.term.description') }
  ]
  loaded = false
  savePending = false
  deletePending = false
  downloadPending = false
  previewPending = false
  selectingForUnlink = false
  unlinkPending = false
  linkPending = false
  linkedSpecifications: Specification[] = []
  unlinkedSpecifications: Specification[] = []
  clearLinkedSpecificationsSelection = new EventEmitter<void>()

  testCasesToShow?: ConformanceTestCase[]
  hasDisabledTestCases = false
  hasOptionalTestCases = false
  testCaseGroupMap?: Map<number, ConformanceTestCaseGroup>
  communityId?: number

  movePending = false
  moveSelectionConfig!: MultiSelectConfig<Specification>
  convertPending = false
  testCasesRefreshing = false
  specificationsRefreshing = false
  linkedSpecificationsPage = 1
  linkedSpecificationsTotal = 0

  testCaseFilter?: string
  protected readonly PagingPlacement = PagingPlacement;
  private viewReturnTarget?: string
  private testCasesInitialLoadDone = false

  constructor(
    public readonly dataService: DataService,
    private readonly routingService: RoutingService,
    private readonly testSuiteService: TestSuiteService,
    private readonly popupService: PopupService,
    private readonly reportService: ReportService,
    private readonly conformanceService: ConformanceService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly modalService: NgbModal,
    route: ActivatedRoute,
    router: Router
  ) { super(router, route) }

  ngOnInit(): void {
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.domainId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.DOMAIN_ID))
    const specIdParameter = this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SPECIFICATION_ID)
    if (specIdParameter) {
      this.specificationId = Number(specIdParameter)
    }
    if (this.dataService.isCommunityAdmin) {
      this.communityId = this.dataService.vendor?.community
    } else {
      this.communityId = this.route.snapshot.data[Constants.NAVIGATION_DATA.IMPLICIT_COMMUNITY_ID] as number|undefined
    }
    this.testSuiteId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.TEST_SUITE_ID))
    this.moveSelectionConfig = {
      name: "specification",
      textField: "sname",
      singleSelection: true,
      filterLabel: this.i18n.t('testSuite.moveToSpecification'),
      filterLabelIcon: Constants.BUTTON_ICON.MOVE,
      noItemsMessage: this.i18n.t('testSuite.noTargetSpecifications'),
      searchPlaceholder: this.i18n.t('admin.domain.specificationSearchPlaceholder'),
      loader: () => this.loadAvailableSpecificationsForMove()
    }
    this.loadInitialData()
  }

  loadTab(tabIndex: number): void {
    if (tabIndex == Constants.TAB.TEST_SUITE.TEST_CASES) {
      this.loadTestCases()
    } else {
      this.loadLinkedSpecifications()
    }
  }

  ngOnDestroy(): void {
    if (this.testCasesInitialLoadDone) {
      const state: DisplayState<TestSuiteListState> = {
        key: String(this.testSuiteId),
        state: { filter: this.testCaseFilter },
        paging: this.pagingControls?.getCurrentStatus()
      }
      this.saveDisplayState(Constants.DISPLAY_STATE_KEY.TEST_SUITE_TEST_CASES, state)
    }
  }

  doTestCasePaging(event: PagingEvent) {
    this.loadTestCasesInternal(event)
    if (event.pageSizeChanged) {
      this.specificationStatus.status = Constants.STATUS.NONE
    }
  }

  loadInitialData(): void {
    if (this.dataStatus.status == Constants.STATUS.NONE) {
      this.dataStatus.status = Constants.STATUS.PENDING
    }
    this.testSuiteService.getTestSuiteWithTestCases(this.testSuiteId).subscribe((data) => {
      this.testSuite = data
      this.testCaseGroupMap = this.dataService.toTestCaseGroupMap(this.testSuite.testCaseGroups)
      if (this.specificationId) {
        this.routingService.testSuiteBreadcrumbs(this.domainId, this.specificationId, this.testSuiteId, this.testSuite.identifier!)
      } else {
        this.routingService.sharedTestSuiteBreadcrumbs(this.domainId, this.testSuiteId, this.testSuite.identifier!)
      }
    }).add(() => {
      this.loaded = true
    })
  }

  private loadTestCases(): Observable<any> {
    let targetPaging: PagingEvent = { targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize }
    if (!this.testCasesInitialLoadDone) {
      this.testCasesInitialLoadDone = true
      const existingState = this.getDisplayState<TestSuiteListState>(Constants.DISPLAY_STATE_KEY.TEST_SUITE_TEST_CASES, true)
      if (existingState && existingState.key == String(this.testSuiteId)) {
        if (existingState.state) {
          this.testCaseFilter = existingState.state.filter
        }
        if (existingState.paging) {
          targetPaging = { targetPage: existingState.paging.currentPage, targetPageSize: existingState.paging.pageSize }
        }
      }
    }
    return this.loadTestCasesInternal(targetPaging)
  }

  private loadTestCasesInternal(pagingInfo: PagingEvent): Observable<any> {
    if (this.dataStatus.status == Constants.STATUS.FINISHED) {
      this.testCasesRefreshing = true
    } else if (this.dataStatus.status == Constants.STATUS.NONE) {
      this.dataStatus.status = Constants.STATUS.PENDING
    }
    const obs$ = this.testSuiteService.getTestSuiteTestCasesWithPaging(this.testSuiteId, this.testCaseFilter, pagingInfo.targetPage, pagingInfo.targetPageSize).pipe(
      tap((data) => {
        this.testCasesToShow = this.toConformanceTestCases(data.data)
        this.pagingControls?.updateStatus(pagingInfo.targetPage, data.count)
        setTimeout(() => {
          this.testCaseDisplayComponents?.forEach((component) => {
            component.refresh()
          })
        })
      }),
      finalize(() => {
        this.testCasesRefreshing = false
        this.dataStatus.status = Constants.STATUS.FINISHED
      }),
      share()
    )
    obs$.subscribe()
    return obs$
  }

  doSpecificationPaging(event: PagingEvent) {
    this.loadLinkedSpecificationsInternal(event)
    if (event.pageSizeChanged) {
      this.dataStatus.status = Constants.STATUS.NONE
    }
  }

  loadLinkedSpecifications(forceLoad?: boolean) {
    if (this.specificationStatus.status == Constants.STATUS.NONE || forceLoad) {
      this.refreshLinkedSpecifications()
    } else {
      this.updateLinkedSpecificationPaging(this.linkedSpecificationsPage, this.linkedSpecificationsTotal)
    }
  }

  private updateLinkedSpecificationPaging(page: number, count: number) {
    this.linkedSpecificationsTable?.getPagingControls()?.updateStatus(page, count)
    this.linkedSpecificationsPage = page
    this.linkedSpecificationsTotal = count
  }

  refreshLinkedSpecifications() {
    this.loadLinkedSpecificationsInternal({ targetPage: 1, targetPageSize: this.dataService.defaultPagingTableSize })
  }

  loadLinkedSpecificationsInternal(pagingInfo: PagingEvent) {
    if (this.specificationStatus.status == Constants.STATUS.FINISHED) {
      this.specificationsRefreshing = true
    } else {
      this.specificationStatus.status = Constants.STATUS.PENDING
    }
    const loadLinked = this.testSuiteService.getLinkedSpecifications(this.testSuiteId, pagingInfo.targetPage, pagingInfo.targetPageSize)
    const loadUnlinked = this.conformanceService.getUnlinkedDomainSpecs(this.domainId, this.testSuiteId)
    forkJoin([loadLinked, loadUnlinked]).subscribe((results) => {
      this.linkedSpecifications = results[0].data
      this.unlinkedSpecifications = results[1]
      this.updateLinkedSpecificationPaging(pagingInfo.targetPage, results[0].count)
    }).add(() => {
      this.specificationsRefreshing = false
      this.specificationStatus.status = Constants.STATUS.FINISHED
    })
  }

	download() {
    this.clearAlerts()
    this.downloadPending = true
		this.testSuiteService.downloadTestSuite(this.testSuite.id!)
    .subscribe((data) => {
			const blobData = new Blob([data], {type: 'application/zip'})
			saveAs(blobData, "test_suite.zip")
    }).add(() => {
      this.downloadPending = false
    })
  }

  /** The translations of a field of the test suite (see the getters below). */
  private translationsOf(field: string): Record<string, string> {
    return this.testSuite.translations?.[field] ?? {}
  }

  private setTranslationsOf(field: string, translations: Record<string, string>) {
    this.testSuite.translations = { ...(this.testSuite.translations ?? {}), [field]: translations }
  }

  get nameTranslations(): Record<string, string> { return this.translationsOf('name') }
  set nameTranslations(translations: Record<string, string>) { this.setTranslationsOf('name', translations) }
  get descriptionTranslations(): Record<string, string> { return this.translationsOf('description') }
  set descriptionTranslations(translations: Record<string, string>) { this.setTranslationsOf('description', translations) }
  get documentationTranslations(): Record<string, string> { return this.translationsOf('documentation') }
  set documentationTranslations(translations: Record<string, string>) { this.setTranslationsOf('documentation', translations) }
  get specDescriptionTranslations(): Record<string, string> { return this.translationsOf('specDescription') }
  set specDescriptionTranslations(translations: Record<string, string>) { this.setTranslationsOf('specDescription', translations) }

	previewDocumentationPdf() {
    this.previewPending = true
		this.reportService.exportTestSuiteDocumentationPreviewReport(this.testSuite.documentation!)
    .subscribe((data) => {
      const blobData = new Blob([data], {type: 'application/pdf'});
      saveAs(blobData, "report_preview.pdf");
    }).add(() => {
      this.previewPending = false
    })
  }

	delete() {
    this.clearAlerts()
    let message: string
    if (this.testSuite.shared) {
      message = this.i18n.t('testSuite.deleteSharedConfirm')
    } else {
      message = this.i18n.t('testSuite.deleteConfirm')
    }
		this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), message, this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
		.subscribe(() => {
      this.deletePending = true
      this.testSuiteService.undeployTestSuite(this.testSuite.id!)
      .subscribe(() => {
        this.back()
        this.popupService.success(this.i18n.t('testSuite.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

	saveChanges() {
    if (!this.saveDisabled()) {
      this.clearAlerts()
      this.savePending = true
      const versionToSave = this.testSuite.version??''
      this.testSuiteService.updateTestSuiteMetadata(this.testSuite.id!, this.testSuite.sname!, this.testSuite.description, this.testSuite.documentation, versionToSave, this.testSuite.order!, this.testSuite.specReference, this.testSuite.specDescription, this.testSuite.specLink, this.dataService.dataTranslationsSupported ? this.testSuite.translations : undefined)
        .subscribe(() => {
          this.popupService.success(this.i18n.t('testSuite.updated'))
        }).add(() => {
        this.savePending = false
      })
    }
  }

	back() {
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      if (this.specificationId) {
        void this.routingService.toSpecification(this.domainId, this.specificationId!, Constants.TAB.SPECIFICATION.TEST_SUITES)
      } else {
        void this.routingService.toDomain(this.domainId, Constants.TAB.DOMAIN.TEST_SUITES)
      }
    })
  }

	saveDisabled() {
    return !this.loaded || this.savePending || !this.textProvided(this.testSuite?.sname)
  }

  testCaseEditTarget = (testCase: ConformanceTestCase): NavigationTarget => {
    if (this.specificationId) {
      return this.routingService.linkToTestCase(this.domainId, this.specificationId!, this.testSuiteId, testCase.id)
    } else {
      return this.routingService.linkToSharedTestCase(this.domainId, this.testSuiteId, testCase.id)
    }
  }

  /** Returns undefined while selecting specifications to unlink - row clicks then toggle the row's
   * checkbox instead of navigating (see [allowSelect]="!selectingForUnlink" / [checkboxEnabled]). */
  specificationRowTarget = (specification: Specification): NavigationTarget|undefined => {
    if (this.selectingForUnlink) {
      return undefined
    }
    return this.routingService.linkToSpecification(this.domainId, specification.id)
  }

  linkSpecifications() {
    this.clearAlerts()
    this.linkPending = true
    const modalRef = this.modalService.open(LinkSharedTestSuiteModalComponent, { size: 'lg', keyboard: false, backdrop: 'static' })
    const modalInstance = modalRef.componentInstance as LinkSharedTestSuiteModalComponent
    modalInstance.testSuiteId = this.testSuite.id!
    modalInstance.domainId = this.domainId
    modalInstance.availableSpecifications = this.unlinkedSpecifications
    modalRef.hidden.subscribe(() => {
      this.linkPending = false
    })
    modalInstance.completed.subscribe((refreshNeeded: boolean) => {
      if (refreshNeeded) {
        this.loadLinkedSpecifications(true)
      }
    })
  }

  checkedSpecifications() {
    return this.linkedSpecifications.filter((spec) => spec.checked != undefined && spec.checked)
  }

  specificationsChecked() {
    return this.linkedSpecifications.find((spec) => spec.checked != undefined && spec.checked) != undefined
  }

  selectUnlinkSpecifications() {
    this.clearAlerts()
    this.selectingForUnlink = true
  }

  confirmUnlinkSpecifications() {
    this.unlinkPending = true
    const checkedSpecifications = this.checkedSpecifications()
    this.conformanceService.unlinkSharedTestSuite(this.testSuiteId, checkedSpecifications.map((x) => x.id)).subscribe(() => {
      if (checkedSpecifications.length == 1) {
        this.popupService.success(this.i18n.t('testSuite.unlinkedFromSpecification'))
      } else {
        this.popupService.success(this.i18n.t('testSuite.unlinkedFromSpecifications'))
      }
    }).add(() => {
      this.unlinkPending = false
      this.cancelUnlinkSpecifications()
      this.loadLinkedSpecifications(true)
    })
  }

  cancelUnlinkSpecifications() {
    for (let spec of this.linkedSpecifications) {
      spec.checked = false
    }
    this.clearLinkedSpecificationsSelection.emit()
    this.selectingForUnlink = false
  }

  private toConformanceTestCases(testCases: TestCase[]) {
    const testCaseToReturn: ConformanceTestCase[] = []
    testCases.forEach(testCase => {
      if (testCase.optional) this.hasOptionalTestCases = true
      if (testCase.disabled) this.hasDisabledTestCases = true
      testCaseToReturn.push({
        optional: testCase.optional,
        disabled: testCase.disabled,
        result: Constants.TEST_CASE_RESULT.UNDEFINED,
        resultToShow: Constants.TEST_CASE_RESULT.UNDEFINED,
        tags: testCase.tags,
        sname: testCase.sname,
        description: testCase.description,
        id: testCase.id,
        hasDocumentation: testCase.hasDocumentation == true,
        group: testCase.group,
        specReference: testCase.specReference,
        specDescription: testCase.specDescription,
        specLink: testCase.specLink
      })
    })
    return testCaseToReturn;
  }

  loadAvailableSpecificationsForMove() {
    return this.testSuiteService.getAvailableSpecificationsForMove(this.testSuiteId)
  }

  moveSelectionChanged(event: FilterUpdate<Specification>) {
    this.clearAlerts()
    const specificationId = event.values.active[0].id
    this.movePending = true
    this.testSuiteService.moveTestSuiteToSpecification(this.testSuiteId, specificationId).subscribe((result) => {
      if (this.isErrorDescription(result)) {
        this.addAlertError(this.i18n.errorText(result))
      } else {
        this.popupService.success(this.i18n.t('testSuite.moved'))
        void this.routingService.toTestSuite(this.domainId, specificationId, this.testSuiteId).then(() => {
          // Reset breadcrumbs and loaded IDs
          this.specificationId = specificationId
          this.routingService.testSuiteBreadcrumbs(this.domainId, this.specificationId, this.testSuiteId, this.testSuite.identifier!)
        })
      }
    }).add(() => {
      this.movePending = false
    })
  }

  convertToShared() {
    this.clearAlerts()
    this.convertPending = true
    this.testSuiteService.convertNonSharedTestSuiteToShared(this.testSuiteId).subscribe((result) => {
      if (this.isErrorDescription(result)) {
        this.addAlertError(this.i18n.errorText(result))
      } else {
        this.popupService.success(this.i18n.t('testSuite.converted'))
        void this.routingService.toSharedTestSuite(this.domainId, this.testSuiteId)
      }
    }).add(() => {
      this.convertPending = false
    })
  }

  convertToNonShared() {
    this.clearAlerts()
    this.convertPending = true
    this.testSuiteService.convertSharedTestSuiteToNonShared(this.testSuiteId).subscribe((result) => {
      if (this.isErrorDescription(result)) {
        this.addAlertError(this.i18n.errorText(result))
      } else {
        this.popupService.success(this.i18n.t('testSuite.converted'))
        void this.routingService.toTestSuite(this.domainId, result.id, this.testSuiteId)
      }
    }).add(() => {
      this.convertPending = false
    })
  }

  applySearchFilter() {
    this.loadTestCases()
  }

  toggleTestCaseExpand(expand: boolean) {
    this.testCaseDisplayComponents?.forEach((component) => {
      component.expandAll(expand)
    })
  }

  @HostListener('document:click', ['$event'])
  clickRegistered(event: Event) {
    this.testCaseDisplayComponents?.forEach((item) => item.documentClick(event))
  }

  @HostListener('document:keyup.escape')
  escapeRegistered() {
    this.testCaseDisplayComponents?.forEach((item) => item.documentEscape())
  }

}
