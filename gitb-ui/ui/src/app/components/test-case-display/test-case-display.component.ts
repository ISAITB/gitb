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

import {Component, EventEmitter, Input, OnInit, Output, QueryList, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {of, tap} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {ConformanceTestCase} from 'src/app/pages/organisation/conformance-statement/conformance-test-case';
import {ReportService} from 'src/app/services/report.service';
import {saveAs} from 'file-saver';
import {ConformanceService} from 'src/app/services/conformance.service';
import {HtmlService} from 'src/app/services/html.service';
import {SpecificationReferenceInfo} from 'src/app/types/specification-reference-info';
import {ConformanceTestCaseGroup} from '../../pages/organisation/conformance-statement/conformance-test-case-group';
import {BaseComponent} from '../../pages/base-component.component';
import {DataService} from '../../services/data.service';
import {CloseEvent} from '../test-result-status-display/close-event';
import {TestCaseDisplayComponentApi} from './test-case-display-component-api';
import {TestResultStatusDisplayComponentApi} from '../test-result-status-display/test-result-status-display-component-api';
import {CheckBoxOptionPanelComponentApi} from '../checkbox-option-panel/check-box-option-panel-component-api';
import {CheckboxOption} from '../checkbox-option-panel/checkbox-option';
import {CheckboxOptionState} from '../checkbox-option-panel/checkbox-option-state';
import {Utils} from 'src/app/common/utils';
import {NavigationTarget} from '../../types/navigation-target';

@Component({
    selector: 'app-test-case-display',
    templateUrl: './test-case-display.component.html',
    styleUrls: ['./test-case-display.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestCaseDisplayComponent extends BaseComponent implements TestCaseDisplayComponentApi, OnInit {

  @Input() testCases!: ConformanceTestCase[]
  @Input() testCaseGroups?: Map<number, ConformanceTestCaseGroup>
  @Input() testSuiteSpecificationReference?: SpecificationReferenceInfo
  @Input() hasOptional? = false
  @Input() hasDisabled? = false
  @Input() showExecute? = true
  @Input() showExport? = false
  @Input() showViewDocumentation? = true
  @Input() showResults? = true
  /** When set, the edit control is rendered as a real link to the given test case's own details page. */
  @Input() editTarget?: (testCase: ConformanceTestCase) => NavigationTarget
  /** When set, the "View test sessions" option is rendered as a real link to the given test case's sessions. */
  @Input() viewSessionsTarget?: (testCase: ConformanceTestCase) => NavigationTarget
  @Input() shaded = true
  @Input() communityId?: number

  @Output() execute = new EventEmitter<ConformanceTestCase>()
  @Output() optionsOpened = new EventEmitter<ConformanceTestCase>()
  /** Emitted when a link-based option (e.g. "View test sessions") is clicked, so a root consumer can still run a pre-navigation side effect (e.g. recording a "return to source" location). */
  @Output() navigating = new EventEmitter<MouseEvent>()

  @ViewChildren("testResultStatusDisplayComponent") testResultStatusDisplayComponents?: QueryList<TestResultStatusDisplayComponentApi>
  @ViewChildren("optionButton") optionButtons?: QueryList<CheckBoxOptionPanelComponentApi>

  protected static EXPORT_XML = '0'
  protected static EXPORT_PDF = '1'
  protected static VIEW_SESSIONS = '2'
  protected static EXPORT_DATA = '3'

  Constants = Constants
  operationPending: {[key:number]: boolean } = {}
  viewDocumentationPending: {[key:number]: boolean } = {}

  hasDescriptions = false
  hasDescription: {[key:number]: boolean } = {}
  descriptionVisible: {[key:number]: boolean } = {}
  statusCloseEmitter = new EventEmitter<CloseEvent>()
  animated = true

  constructor(
    private readonly reportService: ReportService,
    private readonly htmlService: HtmlService,
    private readonly conformanceService: ConformanceService,
    private readonly dataService: DataService
  ) { super() }

  ngOnInit(): void {
    this.resetPresentation()
  }

  refresh() {
    this.resetPresentation()
    this.testResultStatusDisplayComponents?.forEach((component) => {
      component.refresh()
    })
  }

  documentEscape(): void {
    this.optionButtons?.forEach((item) => item.documentEscape())
  }

  documentClick(event: Event): void {
    this.optionButtons?.forEach((item) => item.documentClick(event))
  }

  /** The test case's current flag, resolved (with the role-appropriate name/colour) from the login-time
   * cache - `undefined` if the test case has none, or the flag is no longer known. */
  flagFor(testCase: ConformanceTestCase) {
    return this.dataService.findTestFlag(this.communityId, testCase.flagId)
  }

  closeOptions(source: ConformanceTestCase) {
    this.optionButtons?.forEach((optionButton) => {
      if (optionButton.getReferenceItem() !== source) {
        optionButton.close()
      }
    })
  }

  loadOptions(testCase: ConformanceTestCase) {
    return () => {
      const options: CheckboxOption[][] = []
      if (testCase.sessionId != undefined) {
        options.push([
          { key: TestCaseDisplayComponent.VIEW_SESSIONS, label: this.i18n.t('testResults.viewTestSessions'), default: true, iconClass: Constants.BUTTON_ICON.VIEW, target: this.viewSessionsTarget?.(testCase)},
        ])
      }
      if (this.showExportTestCase(testCase)) {
        const reportOptions = [
          { key: TestCaseDisplayComponent.EXPORT_PDF, label: this.i18n.t('common.button.downloadReport'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_PDF}
        ]
        if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.community?.allowXmlReports === true) {
          reportOptions.push({ key: TestCaseDisplayComponent.EXPORT_XML, label: this.i18n.t('common.button.downloadReportXml'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_XML})
        }
        options.push(reportOptions)
        if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
          options.push([{ key: TestCaseDisplayComponent.EXPORT_DATA, label: this.i18n.t('testExecution.downloadTestData'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_ZIP}])
        }
      }
      return of(options)
    }
  }

  handleOption(event: CheckboxOptionState, testCase: ConformanceTestCase) {
    if (event[TestCaseDisplayComponent.EXPORT_PDF]) {
      this.onExportTestCasePdf(testCase)
    } else if (event[TestCaseDisplayComponent.EXPORT_XML]) {
      this.onExportTestCaseXml(testCase)
    } else if (event[TestCaseDisplayComponent.EXPORT_DATA]) {
      this.onExportTestData(testCase)
    }
  }

  optionNavigating(event: MouseEvent) {
    this.navigating.emit(event)
  }

  optionsOpening(testCase: ConformanceTestCase) {
    this.optionsOpened.emit(testCase)
  }

  private resetPresentation() {
    this.animated = false
    setTimeout(() => {
      for (let testCase of this.testCases) {
        this.hasDescription[testCase.id] = testCase.description != undefined && testCase.description != ''
        if (this.hasDescription[testCase.id] && !this.hasDescriptions) {
          this.hasDescriptions = true
        }
        this.descriptionVisible[testCase.id] = false
      }
      setTimeout(() => {
        this.dataService.prepareTestCaseGroupPresentation(this.testCases, this.testCaseGroups)
        this.animated = true
      })
    })
  }

  showTestCaseDocumentation(testCase: ConformanceTestCase) {
    this.viewDocumentationPending[testCase.id] = true
    this.dataService.setImplicitCommunity(this.communityId)
    this.conformanceService.getTestCaseDocumentation(testCase.id)
    .subscribe((data) => {
      this.htmlService.showHtml(this.i18n.t('testExecution.testCaseDocumentationTitle'), data, undefined, () => {
        return this.reportService.exportTestCaseDocumentationReport(testCase.id).pipe(
          tap((response) => {
            const blobData = new Blob([response.body as ArrayBuffer], {type: 'application/pdf'});
            saveAs(blobData, Utils.fileNameFromContentDisposition(response, "test_case_documentation.pdf"));
          })
        )
      })
    }).add(() => {
      this.viewDocumentationPending[testCase.id] = false
    })
  }

  onTestSelect(testCase: ConformanceTestCase) {
    this.execute.emit(testCase)
  }

  showExportTestCase(testCase: ConformanceTestCase) {
    return this.showExport && testCase.sessionId != undefined && testCase.sessionId != ""
  }

	onExportTestCaseXml(testCase: ConformanceTestCase) {
    if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.community?.allowXmlReports === true) {
      this.onExportTestCase(testCase, 'application/xml', 'test_case_report.xml')
    }
  }

  onExportTestData(testCase: ConformanceTestCase) {
    this.operationPending[testCase.id] = true
    return this.reportService.exportTestSessionData(testCase.sessionId!).subscribe((response) => {
      const blobData = new Blob([response.body as ArrayBuffer], {type: 'application/zip'});
      saveAs(blobData, Utils.fileNameFromContentDisposition(response, 'test_data.zip'));
    }).add(() => {
      this.operationPending[testCase.id] = false
    })
  }

  onExportTestCasePdf(testCase: ConformanceTestCase) {
    this.onExportTestCase(testCase, 'application/pdf', 'test_case_report.pdf')
  }

	private onExportTestCase(testCase: ConformanceTestCase, contentType: string, fallbackFileName: string) {
    this.operationPending[testCase.id] = true
    this.reportService.exportTestCaseReport(testCase.sessionId!, testCase.id, contentType).subscribe((response) => {
      const blobData = new Blob([response.body as ArrayBuffer], {type: contentType});
      saveAs(blobData, Utils.fileNameFromContentDisposition(response, fallbackFileName));
    }).add(() => {
      this.operationPending[testCase.id] = false
    })
  }

  groupTooltip(resultToShow: string | undefined): string {
    let tooltip
    if (resultToShow == Constants.TEST_CASE_RESULT.SUCCESS) {
      tooltip = this.i18n.t('testResults.group.success')
    } else if (resultToShow == Constants.TEST_CASE_RESULT.FAILURE) {
      tooltip = this.i18n.t('testResults.group.failure')
    } else if (resultToShow == Constants.TEST_CASE_RESULT.WARNING) {
      tooltip = this.i18n.t('testResults.group.warning')
    } else if (resultToShow == Constants.TEST_CASE_RESULT.UNDEFINED) {
      tooltip = this.i18n.t('testResults.group.incomplete')
    } else {
      tooltip = this.i18n.t('testResults.group.ignored')
    }
    return tooltip;
  }

  testCaseClicked(testCaseId: number) {
    this.descriptionVisible[testCaseId] = !this.descriptionVisible[testCaseId]
    // Make sure that any status display messages are closed
    this.statusCloseEmitter.emit({})
  }

  expandAll(expand: boolean) {
    this.animated = false
    setTimeout(() => {
      for (let testCase of this.testCases) {
        if (this.hasDescription[testCase.id]) {
          this.descriptionVisible[testCase.id] = expand
        }
      }
      this.statusCloseEmitter.emit({})
      setTimeout(() => {
        this.animated = true
      })
    })
  }

  statusPopupOpened(openedTestCaseId: number) {
    this.statusCloseEmitter.emit({idToSkip: openedTestCaseId})
  }
}
