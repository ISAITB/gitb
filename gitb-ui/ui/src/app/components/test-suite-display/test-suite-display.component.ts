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

import {inject, Component, EventEmitter, Input, OnInit, Output, QueryList, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {tap} from 'rxjs';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {ConformanceTestCase} from 'src/app/pages/organisation/conformance-statement/conformance-test-case';
import {ConformanceTestSuite} from 'src/app/pages/organisation/conformance-statement/conformance-test-suite';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {HtmlService} from 'src/app/services/html.service';
import {ReportService} from 'src/app/services/report.service';
import {TestSuiteDisplayComponentApi} from './test-suite-display-component-api';
import {TestCaseDisplayComponentApi} from '../test-case-display/test-case-display-component-api';
import {Utils} from 'src/app/common/utils';
import {NavigationTarget} from 'src/app/types/navigation-target';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-test-suite-display',
    templateUrl: './test-suite-display.component.html',
    styleUrls: ['./test-suite-display.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestSuiteDisplayComponent implements OnInit, TestSuiteDisplayComponentApi {
  private readonly i18n = inject(I18nService)

  @Input() testSuites?: ConformanceTestSuite[] = []
  @Input() showExecute? = true
  @Input() showExport? = false
  @Input() showViewDocumentation? = true
  @Input() shaded = false
  @Input() communityId?: number
  /** When set, the "View test sessions" option is rendered as a real link to the given test case's sessions. */
  @Input() viewSessionsTarget?: (testCase: ConformanceTestCase) => NavigationTarget

  @Output() viewTestCaseDocumentation = new EventEmitter<number>()
  @Output() executeTestCase = new EventEmitter<ConformanceTestCase>()
  @Output() executeTestSuite = new EventEmitter<ConformanceTestSuite>()
  @Output() toggleExpand = new EventEmitter<boolean>()
  @Output() optionsOpened = new EventEmitter<ConformanceTestCase>()
  /** Forwarded from the nested app-test-case-display (see its own "navigating" output). */
  @Output() navigating = new EventEmitter<MouseEvent>()

  @ViewChildren("testCaseDisplayComponent") testCaseDisplayComponents?: QueryList<TestCaseDisplayComponentApi>

  hovering: {[key:number]: boolean } = {}
  viewDocumentationPending: {[key:number]: boolean } = {}
  animated = true

  protected readonly Constants = Constants

  constructor(
    private readonly conformanceService: ConformanceService,
    private readonly htmlService: HtmlService,
    private readonly reportService: ReportService,
    public readonly dataService: DataService
  ) { }

  ngOnInit(): void {
    this.prepareTestCaseGroupMaps()
  }

  closeOptions(source: ConformanceTestCase): void {
    this.testCaseDisplayComponents?.forEach((testCaseDisplayComponent) => {
      testCaseDisplayComponent.closeOptions(source)
    })
  }

  refresh() {
    this.animated = false
    setTimeout(() => {
      this.prepareTestCaseGroupMaps()
      this.testCaseDisplayComponents?.forEach((testCaseDisplayComponent) => {
        testCaseDisplayComponent.refresh()
      })
      setTimeout(() => {
        this.animated = true
      })
    })
  }

  private prepareTestCaseGroupMaps(): void {
    if (this.testSuites) {
      for (let testSuite of this.testSuites) {
        if (testSuite.testCaseGroups) {
          if (!testSuite.testCaseGroupMap) {
            testSuite.testCaseGroupMap = this.dataService.toTestCaseGroupMap(testSuite.testCaseGroups)
          }
        }
      }
    }
  }

  onExpand(testSuite: ConformanceTestSuite) {
    testSuite.expanded = !testSuite.expanded
    this.toggleExpand.emit(testSuite.expanded)
  }

  expandAll(expand: boolean) {
    this.animated = false
    setTimeout(() => {
      if (expand && this.testSuites) {
        for (let testSuite of this.testSuites) {
          testSuite.expanded = true
        }
      }
      this.testCaseDisplayComponents?.forEach((testCaseDisplayComponent) => {
        testCaseDisplayComponent.expandAll(expand)
      })
      setTimeout(() => {
        this.animated = true
      })
    })
  }

  propagateNavigating(event: MouseEvent) {
    this.navigating.emit(event)
  }

  propagateExecuteTestSession(testCase: ConformanceTestCase) {
    this.executeTestCase.emit(testCase)
  }

  propagateOptionsOpened(testCase: ConformanceTestCase) {
    this.optionsOpened.emit(testCase)
  }

  showTestSuiteDocumentation(testSuite: ConformanceTestSuite) {
    this.viewDocumentationPending[testSuite.id] = true
    this.dataService.setImplicitCommunity(this.communityId)
    this.conformanceService.getTestSuiteDocumentation(testSuite.id)
    .subscribe((data) => {
      this.htmlService.showHtml(this.i18n.t('testResults.testSuiteDocumentationTitle'), data, undefined, () => {
        return this.reportService.exportTestSuiteDocumentationReport(testSuite.id).pipe(
          tap((response) => {
            const blobData = new Blob([response.body as ArrayBuffer], {type: 'application/pdf'});
            saveAs(blobData, Utils.fileNameFromContentDisposition(response, "test_suite_documentation.pdf"));
          })
        )
      })
    }).add(() => {
      this.viewDocumentationPending[testSuite.id] = false
    })
  }

  onTestSuiteSelect(testSuite: ConformanceTestSuite) {
    this.executeTestSuite.emit(testSuite)
  }

  documentEscape(): void {
    this.testCaseDisplayComponents?.forEach((item) => item.documentEscape())
  }
  documentClick(event: Event): void {
    this.testCaseDisplayComponents?.forEach((item) => item.documentClick(event))
  }

}
