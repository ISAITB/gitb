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

import {Constants} from 'src/app/common/constants';
import {translate} from 'src/app/services/i18n.service';

export interface ReportTypeInfo {
  type: number
  label: string
  /** The tooltip of the report's file name in the system settings (if not the generic one). */
  fileNameTooltip?: string
}

/**
 * The report types manageable both in the system administration report settings and the community
 * report settings, in display order. The label matches the corresponding community report settings panel title.
 */
export const REPORT_TYPE_INFOS: ReportTypeInfo[] = [
  { type: Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE, get label() { return translate('reportType.conformanceStatementCertificate') } },
  { type: Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE, get label() { return translate('reportType.conformanceOverviewCertificate') } },
  { type: Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT, get label() { return translate('reportType.conformanceStatementReport') } },
  { type: Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT, get label() { return translate('reportType.conformanceOverviewReport') } },
  { type: Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_DOCUMENTATION_REPORT, get label() { return translate('reportType.conformanceStatementDocumentation') } },
  { type: Constants.REPORT_TYPE.TEST_SUITE_DOCUMENTATION_REPORT, get label() { return translate('reportType.testSuiteDocumentation') } },
  { type: Constants.REPORT_TYPE.TEST_CASE_DOCUMENTATION_REPORT, get label() { return translate('reportType.testCaseDocumentation') } },
  { type: Constants.REPORT_TYPE.TEST_CASE_REPORT, get label() { return translate('reportType.testCaseReport') } },
  { type: Constants.REPORT_TYPE.TEST_STEP_REPORT, get label() { return translate('reportType.testStepReport') } },
  { type: Constants.REPORT_TYPE.TEST_DATA_ARCHIVE, get label() { return translate('reportType.testDataArchive') } },
  { type: Constants.REPORT_TYPE.ACTIVE_SESSIONS_EXPORT, get label() { return translate('reportType.activeSessionsExport') }, get fileNameTooltip() { return translate('admin.systemSettings.exportFileNameTooltip') } },
  { type: Constants.REPORT_TYPE.COMPLETED_SESSIONS_EXPORT, get label() { return translate('reportType.completedSessionsExport') }, get fileNameTooltip() { return translate('admin.systemSettings.exportFileNameTooltip') } },
  { type: Constants.REPORT_TYPE.CONFORMANCE_STATEMENTS_EXPORT, get label() { return translate('reportType.conformanceStatementsExport') }, get fileNameTooltip() { return translate('admin.systemSettings.exportFileNameTooltip') } }
]
