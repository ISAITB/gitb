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
import {ActivatedRoute} from '@angular/router';
import {map, mergeMap, Observable, share} from 'rxjs';
import {DiagramEvents} from 'src/app/components/diagram/diagram-events';
import {StepData} from 'src/app/components/diagram/step-data';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ReportService} from 'src/app/services/report.service';
import {RoutingService} from 'src/app/services/routing.service';
import {TestSuiteService} from 'src/app/services/test-suite.service';
import {TestService} from 'src/app/services/test.service';
import {TestCase} from 'src/app/types/test-case';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {TestCaseDefinitionActors} from '../../../../../types/test-case-definition-actors';
import {TagTranslations} from '../../../../../common/tag-translations';

@Component({
    selector: 'app-test-case-details',
    templateUrl: './test-case-details.component.html',
    styleUrls: ['./test-case-details.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestCaseDetailsComponent extends BaseComponent implements OnInit {

  testCase: Partial<TestCase> = {}
  domainId!: number
  specificationId?:number
  testSuiteId!:number
  testCaseId!:number
  loaded = false
  pending = false
  diagramLoaded = false
  steps: {[key: string]: StepData[]} = {}
  actorInfo: {[key: string]: TestCaseDefinitionActors} = {}
  testEvents: {[key: number]: DiagramEvents} = {}
  previewPending = false
  communityId?: number
  private viewReturnTarget?: string

  constructor(
    public readonly dataService: DataService,
    private readonly testSuiteService: TestSuiteService,
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    private readonly popupService: PopupService,
    private readonly testService: TestService,
    private readonly reportService: ReportService
  ) { super() }

  ngOnInit(): void {
    this.viewReturnTarget = this.routingService.consumeViewReturnTarget()
    this.domainId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.DOMAIN_ID))
    const specificationIdParam = this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SPECIFICATION_ID)
    if (specificationIdParam) {
      this.specificationId = Number(specificationIdParam)
    }
    this.testSuiteId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.TEST_SUITE_ID))
    this.testCaseId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.TEST_CASE_ID))
    if (this.dataService.isCommunityAdmin) {
      this.communityId = this.dataService.vendor?.community
    } else {
      this.communityId = this.route.snapshot.data[Constants.NAVIGATION_DATA.IMPLICIT_COMMUNITY_ID] as number|undefined
    }
		this.testSuiteService.getTestCase(this.testCaseId)
    .subscribe((data) => {
			this.testCase = data
      // The tags carry their own translations.
      this.testCase.translations = TagTranslations.attach(this.testCase.tags, this.testCase.translations)
      if (this.specificationId) {
        this.routingService.testCaseBreadcrumbs(this.domainId, this.specificationId, this.testSuiteId, this.testCaseId, this.testCase.identifier!)
      } else {
        this.routingService.sharedTestCaseBreadcrumbs(this.domainId, this.testSuiteId, this.testCaseId, this.testCase.identifier!)
      }
    }).add(() => {
      this.loaded = true
    })
    this.testEvents[this.testCaseId] = new DiagramEvents()
    this.getTestCaseDefinition(this.testCaseId).subscribe(() => {}).add(() => {
      this.diagramLoaded = true
    })
  }

  /** The translations of a field of the test case itself (see the getters below). */
  private translationsOf(field: string): Record<string, string> {
    return this.testCase.translations?.[field] ?? {}
  }

  private setTranslationsOf(field: string, translations: Record<string, string>) {
    this.testCase.translations = { ...(this.testCase.translations ?? {}), [field]: translations }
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
		this.reportService.exportTestCaseDocumentationPreviewReport(this.testCase.documentation!)
    .subscribe((data) => {
      const blobData = new Blob([data], {type: 'application/pdf'});
      saveAs(blobData, "report_preview.pdf");
    }).add(() => {
      this.previewPending = false
    })
  }

	saveChanges() {
    if (!this.saveDisabled()) {
      this.pending = true
      this.testSuiteService.updateTestCaseMetadata(this.testCase.id!, this.testCase.sname!, this.testCase.description, this.testCase.documentation, this.testCase.optional, this.testCase.disabled, this.dataService.serializeTags(this.testCase.tags), this.testCase.specReference, this.testCase.specDescription, this.testCase.specLink, this.dataService.dataTranslationsSupported ? TagTranslations.collect(this.testCase.tags, this.testCase.translations) : undefined)
        .subscribe(() => {
          this.popupService.success(this.i18n.t('admin.domain.testCaseUpdated'))
        }).add(() => {
        this.pending = false
      })
    }
  }

	back() {
    this.routingService.returnToSource(this.viewReturnTarget, () => {
      if (this.specificationId != undefined) {
        void this.routingService.toTestSuite(this.domainId, this.specificationId, this.testSuiteId)
      } else {
        // Shared test suite.
        void this.routingService.toSharedTestSuite(this.domainId, this.testSuiteId)
      }
    })
  }

	saveDisabled() {
		return !this.loaded || this.pending || !this.textProvided(this.testCase?.sname)
  }

  getTestCaseDefinition(testCaseToLookup: number): Observable<void> {
    return this.testService.getTestCaseDefinitionByDomain(testCaseToLookup, this.domainId).pipe(
      mergeMap((testCase) => {
        return this.testService.prepareTestCaseDisplayActors(testCase, this.specificationId).pipe(
          map((actorData) => {
            this.actorInfo[testCaseToLookup] = actorData
            this.steps[testCaseToLookup] = testCase.steps
            this.testEvents[testCaseToLookup].signalTestLoad({ testId: testCaseToLookup })
          })
        )
      }), share()
    )
  }

}
