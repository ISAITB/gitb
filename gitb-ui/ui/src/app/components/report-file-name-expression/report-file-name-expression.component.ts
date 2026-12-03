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

import {Component, EventEmitter, inject, Input, OnChanges, Output, SimpleChanges, ChangeDetectionStrategy} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {KeyValue} from 'src/app/types/key-value';

/**
 * The input control used to define the naming expression for a report's file name. Used both in
 * the system administration report settings and in the community report settings. Encapsulates
 * only the input group itself - the surrounding label and tooltip are left to the consumer.
 */
@Component({
    selector: 'app-report-file-name-expression',
    templateUrl: './report-file-name-expression.component.html',
    styleUrl: './report-file-name-expression.component.less',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ReportFileNameExpressionComponent implements OnChanges {

  private readonly i18n = inject(I18nService)

  @Input() reportType!: number
  @Input() value?: string
  @Input() readonly = false
  @Output() valueChange = new EventEmitter<string>()

  placeholders: KeyValue[] = []
  extension = ''

  constructor(
    private readonly dataService: DataService,
    private readonly popupService: PopupService
  ) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['reportType'] != undefined) {
      this.placeholders = this.placeholdersFor(this.reportType)
      this.extension = this.extensionFor(this.reportType)
    }
  }

  onValueChange(newValue: string) {
    this.value = newValue
    this.valueChange.emit(newValue)
  }

  selectPlaceholder(placeholder: KeyValue) {
    this.dataService.copyToClipboard(placeholder.key).subscribe(() => {
      this.popupService.success(this.i18n.t('placeholders.copied'))
    })
  }

  private placeholdersFor(reportType: number): KeyValue[] {
    const organisationPlaceholder: KeyValue = { key: '${ORGANISATION}', value: this.i18n.t('placeholders.fileNameOrganisation') }
    const systemPlaceholder: KeyValue = { key: '${SYSTEM}', value: this.i18n.t('placeholders.fileNameSystem') }
    const datePlaceholder: KeyValue = { key: '${DATE}', value: this.i18n.t('placeholders.fileNameDate') }
    const testCasePlaceholder: KeyValue = { key: '${TEST_CASE}', value: this.i18n.t('placeholders.fileNameTestCase') }
    const testSuitePlaceholder: KeyValue = { key: '${TEST_SUITE}', value: this.i18n.t('placeholders.fileNameTestSuite') }
    const conformanceTarget = (messageKey: string): KeyValue => (
      { key: '${CONFORMANCE_TARGET}', value: this.i18n.t(messageKey) }
    )
    switch (reportType) {
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT:
        return [organisationPlaceholder, systemPlaceholder, conformanceTarget('placeholders.fileNameTargetStatement'), datePlaceholder]
      case Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT:
        return [organisationPlaceholder, systemPlaceholder, conformanceTarget('placeholders.fileNameTargetStatements'), datePlaceholder]
      case Constants.REPORT_TYPE.TEST_CASE_REPORT:
        return [organisationPlaceholder, systemPlaceholder, testCasePlaceholder, datePlaceholder]
      case Constants.REPORT_TYPE.TEST_STEP_REPORT:
        return [datePlaceholder]
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE:
      case Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE:
        return [organisationPlaceholder, systemPlaceholder, conformanceTarget('placeholders.fileNameTargetCertificate'), datePlaceholder]
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_DOCUMENTATION_REPORT:
        return [conformanceTarget('placeholders.fileNameTargetStatement'), datePlaceholder]
      case Constants.REPORT_TYPE.TEST_SUITE_DOCUMENTATION_REPORT:
        return [testSuitePlaceholder, datePlaceholder]
      case Constants.REPORT_TYPE.TEST_CASE_DOCUMENTATION_REPORT:
        return [testCasePlaceholder, datePlaceholder]
      case Constants.REPORT_TYPE.TEST_DATA_ARCHIVE:
        return [organisationPlaceholder, systemPlaceholder, testCasePlaceholder, datePlaceholder]
      case Constants.REPORT_TYPE.ACTIVE_SESSIONS_EXPORT:
      case Constants.REPORT_TYPE.COMPLETED_SESSIONS_EXPORT:
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENTS_EXPORT:
        return [datePlaceholder]
      default:
        return []
    }
  }

  private extensionFor(reportType: number): string {
    switch (reportType) {
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT:
      case Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT:
      case Constants.REPORT_TYPE.TEST_CASE_REPORT:
      case Constants.REPORT_TYPE.TEST_STEP_REPORT:
        return '.pdf | .xml'
      case Constants.REPORT_TYPE.TEST_DATA_ARCHIVE:
        return '.zip'
      case Constants.REPORT_TYPE.ACTIVE_SESSIONS_EXPORT:
      case Constants.REPORT_TYPE.COMPLETED_SESSIONS_EXPORT:
      case Constants.REPORT_TYPE.CONFORMANCE_STATEMENTS_EXPORT:
        return '.csv'
      default:
        return '.pdf'
    }
  }

  protected readonly Constants = Constants;
}
