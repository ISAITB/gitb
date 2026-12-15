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

import { Component, OnInit, ChangeDetectionStrategy, inject } from '@angular/core';
import { Location } from '@angular/common';
import { ActivatedRoute, Router } from '@angular/router';
import { Constants } from 'src/app/common/constants';
import { RoutingService } from 'src/app/services/routing.service';
import { I18nService } from 'src/app/services/i18n.service';
import { SettingsEntry, SettingsGroup } from 'src/app/components/settings-browser/settings-entry';

const ENTRY = Constants.COMMUNITY_REPORT_ENTRY
const GROUP = Constants.COMMUNITY_REPORT_GROUP

/** The entries of the settings list: their group, title and description keys, and the keys of their field labels (searched). */
interface CommunityReportEntryDefinition {
  id: string
  group: string
  titleKey: string
  descriptionKey: string
  searchKeys: string[]
}

// Field labels of the forms (searched in addition to the titles and descriptions).
const FILE_NAME = ['admin.reports.fileName', 'admin.reports.customise']
const CUSTOM_PDF = ['admin.reports.customPdfReports', 'admin.reports.delegatePdf', 'admin.reports.serviceAddress', 'admin.reports.applyStylesheetBeforeService']
const STYLESHEET = ['admin.reports.stylesheetLabel']
const SIGNATURES = ['admin.reports.pdfSignatures', 'admin.reports.addSignaturePdfs']
const KEYSTORE = [...SIGNATURES, 'admin.keystore.keystoreLabel', 'admin.keystore.typeLabel', 'admin.keystore.passwordsLabel', 'admin.keystore.updatePasswords', 'admin.keystore.keystorePasswordLabel', 'admin.keystore.keyPasswordLabel']
const XML_REPORT = [...FILE_NAME, 'admin.reports.customXmlReports', 'admin.reports.applyStylesheet', ...STYLESHEET, ...CUSTOM_PDF, ...SIGNATURES]
const CERTIFICATE = [...FILE_NAME, 'admin.reports.reportConfiguration', 'admin.reports.configureDefaultReport', 'admin.reports.useExternalService', 'admin.reports.serviceAddress', ...STYLESHEET, 'common.label.title', 'admin.reports.includedSections', 'admin.reports.messageConfiguration', ...SIGNATURES]

@Component({
    selector: 'app-community-reports',
    templateUrl: './community-reports.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityReportsComponent implements OnInit {

  private readonly i18n = inject(I18nService)
  private readonly location = inject(Location)
  private readonly router = inject(Router)
  private readonly route = inject(ActivatedRoute)
  private readonly routingService = inject(RoutingService)

  /** The query parameter with the id of the selected entry. */
  private static readonly SETTING_PARAM = 'setting'

  private static readonly ENTRY_DEFINITIONS: CommunityReportEntryDefinition[] = [
    { id: ENTRY.CONFORMANCE_STATEMENT_CERTIFICATE, group: GROUP.CERTIFICATES, titleKey: 'admin.reports.conformanceStatementCertificateTitle', descriptionKey: 'admin.reports.conformanceStatementCertificateDescription', searchKeys: CERTIFICATE },
    { id: ENTRY.CONFORMANCE_OVERVIEW_CERTIFICATE, group: GROUP.CERTIFICATES, titleKey: 'admin.reports.conformanceOverviewCertificateTitle', descriptionKey: 'admin.reports.conformanceOverviewCertificateDescription', searchKeys: CERTIFICATE },
    { id: ENTRY.CONFORMANCE_STATEMENT_REPORT, group: GROUP.REPORTS, titleKey: 'admin.reports.conformanceStatementReportTitle', descriptionKey: 'admin.reports.conformanceStatementReportDescription', searchKeys: [...XML_REPORT, 'admin.reports.includedTests'] },
    { id: ENTRY.CONFORMANCE_OVERVIEW_REPORT, group: GROUP.REPORTS, titleKey: 'admin.reports.conformanceOverviewReportTitle', descriptionKey: 'admin.reports.conformanceOverviewReportDescription', searchKeys: XML_REPORT },
    { id: ENTRY.CONFORMANCE_STATEMENT_DOCUMENTATION, group: GROUP.REPORTS, titleKey: 'admin.reports.conformanceStatementDocumentationTitle', descriptionKey: 'admin.reports.conformanceStatementDocumentationDescription', searchKeys: [...FILE_NAME, ...CUSTOM_PDF, ...STYLESHEET, ...SIGNATURES] },
    { id: ENTRY.TEST_SUITE_DOCUMENTATION, group: GROUP.REPORTS, titleKey: 'admin.reports.testSuiteDocumentationTitle', descriptionKey: 'admin.reports.testSuiteDocumentationDescription', searchKeys: [...FILE_NAME, 'admin.reports.pdfSignatures', 'admin.reports.addSignaturePdfs'] },
    { id: ENTRY.TEST_CASE_DOCUMENTATION, group: GROUP.REPORTS, titleKey: 'admin.reports.testCaseDocumentationTitle', descriptionKey: 'admin.reports.testCaseDocumentationDescription', searchKeys: [...FILE_NAME, 'admin.reports.pdfSignatures', 'admin.reports.addSignaturePdfs'] },
    { id: ENTRY.TEST_CASE_REPORT, group: GROUP.REPORTS, titleKey: 'admin.reports.testCaseReportTitle', descriptionKey: 'admin.reports.testCaseReportDescription', searchKeys: XML_REPORT },
    { id: ENTRY.TEST_STEP_REPORT, group: GROUP.REPORTS, titleKey: 'admin.reports.testStepReportTitle', descriptionKey: 'admin.reports.testStepReportDescription', searchKeys: XML_REPORT },
    { id: ENTRY.TEST_DATA_ARCHIVE, group: GROUP.EXPORTS, titleKey: 'admin.reports.testDataArchiveTitle', descriptionKey: 'admin.reports.testDataArchiveDescription', searchKeys: FILE_NAME },
    { id: ENTRY.ACTIVE_SESSIONS_EXPORT, group: GROUP.EXPORTS, titleKey: 'admin.reports.activeSessionsExportTitle', descriptionKey: 'admin.reports.activeSessionsExportDescription', searchKeys: FILE_NAME },
    { id: ENTRY.COMPLETED_SESSIONS_EXPORT, group: GROUP.EXPORTS, titleKey: 'admin.reports.completedSessionsExportTitle', descriptionKey: 'admin.reports.completedSessionsExportDescription', searchKeys: FILE_NAME },
    { id: ENTRY.CONFORMANCE_STATEMENTS_EXPORT, group: GROUP.EXPORTS, titleKey: 'admin.reports.conformanceStatementsExportTitle', descriptionKey: 'admin.reports.conformanceStatementsExportDescription', searchKeys: FILE_NAME },
    { id: ENTRY.DIGITAL_SIGNATURES, group: GROUP.GENERAL, titleKey: 'admin.keystore.entryTitle', descriptionKey: 'admin.keystore.entryDescription', searchKeys: KEYSTORE }
  ]

  communityId!: number
  settingsGroups: SettingsGroup[] = []
  settingsEntries: SettingsEntry[] = []
  selectedEntryId?: string

  ngOnInit(): void {
    this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    this.routingService.communityReportSettingsBreadcrumbs(this.communityId)
    this.settingsGroups = [
      { id: GROUP.CERTIFICATES, title: this.i18n.t('admin.reports.groupCertificates') },
      { id: GROUP.REPORTS, title: this.i18n.t('admin.reports.groupReports') },
      { id: GROUP.EXPORTS, title: this.i18n.t('admin.reports.groupExports') },
      { id: GROUP.GENERAL, title: this.i18n.t('admin.reports.groupGeneral') }
    ]
    this.settingsEntries = CommunityReportsComponent.ENTRY_DEFINITIONS.map(definition => ({
      id: definition.id,
      group: definition.group,
      title: this.i18n.t(definition.titleKey),
      description: this.i18n.t(definition.descriptionKey),
      searchTexts: definition.searchKeys.map(key => this.i18n.t(key))
    }))
    this.selectedEntryId = this.route.snapshot.queryParamMap.get(CommunityReportsComponent.SETTING_PARAM) ?? undefined
  }

  /** An entry was selected: keep its id in the URL (so that it is kept on refresh). */
  entrySelected(id: string) {
    this.selectedEntryId = id
    const urlTree = this.router.createUrlTree([], { relativeTo: this.route, queryParams: { [CommunityReportsComponent.SETTING_PARAM]: id } })
    this.location.replaceState(this.router.serializeUrl(urlTree))
  }

  back() {
    void this.routingService.toCommunity(this.communityId)
  }

  protected readonly Constants = Constants;
}
