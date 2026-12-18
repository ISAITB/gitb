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

import { HttpResponse } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { catchError, forkJoin, map, Observable, of, throwError } from 'rxjs';
import { UserInteraction } from '../types/user-interaction';
import { ROUTES } from '../common/global';
import { StepReport } from '../components/diagram/report/step-report';
import { TestCase } from '../types/test-case';
import { TestResult } from '../types/test-result';
import { TestResultData } from '../types/test-result-data';
import { TestResultReport } from '../types/test-result-report';
import { TestResultSearchCriteria } from '../types/test-result-search-criteria';
import { TestStepResult } from '../types/test-step-result';
import { RestService } from './rest.service';
import { FileReference } from '../types/file-reference';
import { DataService } from './data.service';
import { currentLanguage } from './i18n.service';
import { TestInteractionData } from '../types/test-interaction-data';
import { FileData } from '../types/file-data.type';
import { FileParam } from '../types/file-param.type';
import { Constants } from '../common/constants';
import { ConformanceCertificateSettings } from '../types/conformance-certificate-settings';
import { ConformanceOverviewCertificateSettings } from '../types/conformance-overview-certificate-settings';
import { CommunityReportSettings } from '../types/community-report-settings';
import { ConformanceStatementDocumentationReportSettings } from '../types/conformance-statement-documentation-report-settings';
import { JobOptions, JobService } from './job.service';
import { HttpRequestConfig } from '../types/http-request-config.type';
import { JobReference } from '../types/job-reference';

@Injectable({
  providedIn: 'root'
})
export class ReportService {

  // Reports are generated as background jobs (see JobService).
  private static readonly REPORT_JOB: JobOptions = {
    type: 'file',
    leaveKey: 'jobs.pending.report',
    doneKey: 'jobs.ready.report',
    failedKey: 'jobs.failed.report'
  }

  constructor(
    private readonly restService: RestService,
    private readonly dataService: DataService,
    private readonly jobService: JobService
  ) { }

  private reportGet(config: HttpRequestConfig) {
    return this.jobService.getJob<HttpResponse<ArrayBuffer>>(config, ReportService.REPORT_JOB)
  }

  private reportPost(config: HttpRequestConfig) {
    return this.jobService.postJob<HttpResponse<ArrayBuffer>>(config, ReportService.REPORT_JOB)
  }

  searchTestCasesInDomain(domainId: number, specificationIds: number[]|undefined, specificationGroupIds: number[]|undefined, actorIds: number[]|undefined, testSuiteIds: number[]|undefined, translate?: boolean) {
		const data: any = {
			domain_id: domainId
		}
		if (translate) {
			data['translate'] = true
		}
		if (specificationIds && specificationIds.length > 0) {
		  data["specification_ids"] = specificationIds.join(',')
		}
		if (specificationGroupIds != undefined && specificationGroupIds.length > 0) {
			data['group_ids'] = specificationGroupIds.join(',')
		}
		if (actorIds && actorIds.length > 0) {
			data["actor_ids"] = actorIds.join(',')
		}
		if (testSuiteIds && testSuiteIds.length > 0) {
			data["test_suite_ids"] = testSuiteIds.join(',')
		}
		return this.restService.post<TestCase[]>({
			path: ROUTES.controllers.RepositoryService.searchTestCasesInDomain().url,
			authenticate: true,
			data: data
		})
  }

  searchTestCases(domainIds: number[]|undefined, specificationIds: number[]|undefined, specificationGroupIds: number[]|undefined, actorIds: number[]|undefined, testSuiteIds: number[]|undefined, translate?: boolean) {
		const data: any = {}
		if (translate) {
			data['translate'] = true
		}
		if (domainIds && domainIds.length > 0) {
		  data["domain_ids"] = domainIds.join(',')
		}
		if (specificationIds && specificationIds.length > 0) {
		  data["specification_ids"] = specificationIds.join(',')
		}
		if (specificationGroupIds != undefined && specificationGroupIds.length > 0) {
			data['group_ids'] = specificationGroupIds.join(',')
		}
		if (actorIds && actorIds.length > 0) {
			data["actor_ids"] = actorIds.join(',')
		}
		if (testSuiteIds && testSuiteIds.length > 0) {
			data["test_suite_ids"] = testSuiteIds.join(',')
		}
		return this.restService.post<TestCase[]>({
			path: ROUTES.controllers.RepositoryService.searchTestCases().url,
			authenticate: true,
			data: data
		})
  }

  getAllTestCases() {
    return this.restService.get<TestCase[]>({
      path: ROUTES.controllers.RepositoryService.getAllTestCases().url,
      authenticate: true
    })
  }

  private criteriaToRequestParams(criteria: TestResultSearchCriteria, activeResults: boolean, organisationId?: number) {
    const params: any = {}
    if (criteria.specIds !== undefined && criteria.specIds.length > 0) {
      params.specification_ids = criteria.specIds.join(',')
    }
    if (criteria.specGroupIds !== undefined && criteria.specGroupIds.length > 0) {
      params.group_ids = criteria.specGroupIds.join(',')
    }
    if (criteria.actorIds !== undefined && criteria.actorIds.length > 0) {
      params.actor_ids = criteria.actorIds.join(',')
    }
    if (criteria.testSuiteIds !== undefined && criteria.testSuiteIds.length > 0) {
      params.test_suite_ids = criteria.testSuiteIds.join(',')
    }
    if (criteria.testCaseIds !== undefined && criteria.testCaseIds.length > 0) {
      params.test_case_ids = criteria.testCaseIds.join(',')
    }
    if (criteria.domainIds !== undefined && criteria.domainIds.length > 0) {
      params.domain_ids = criteria.domainIds.join(',')
    }
    if (criteria.startTimeBeginStr !== undefined) {
      params.start_time_begin = criteria.startTimeBeginStr
    }
    if (criteria.startTimeEndStr !== undefined) {
      params.start_time_end = criteria.startTimeEndStr
    }
    if (criteria.sessionId !== undefined) {
      params.session_id = criteria.sessionId
    }
    if (criteria.systemIds !== undefined && criteria.systemIds.length > 0) {
      params.system_ids = criteria.systemIds.join(',')
    }
    if (organisationId !== undefined) {
      // Organisation-specific parameters
      params.organization_id = organisationId
    } else {
      // General parameters
      if (criteria.communityIds !== undefined && criteria.communityIds.length > 0) {
        params.community_ids = criteria.communityIds.join(',')
      }
      if (criteria.organisationIds !== undefined && criteria.organisationIds.length > 0) {
        params.organization_ids = criteria.organisationIds.join(',')
      }
      if (criteria.organisationProperties !== undefined && criteria.organisationProperties.length > 0) {
        params.org_params = JSON.stringify(criteria.organisationProperties)
      }
      if (criteria.systemProperties !== undefined && criteria.systemProperties.length > 0) {
        params.sys_params = JSON.stringify(criteria.systemProperties)
      }
    }
    if (activeResults) {
      // Parameters specific for active test sessions
      if (criteria.activeSortColumn !== undefined) {
        params.sort_column = criteria.activeSortColumn
      }
      if (criteria.activeSortOrder !== undefined) {
        params.sort_order = criteria.activeSortOrder
      }
    } else {
      // Parameters specific for completed test sessions
      if (criteria.results !== undefined && criteria.results.length > 0) {
        params.results = criteria.results.join(',')
      }
      if (criteria.endTimeBeginStr !== undefined) {
        params.end_time_begin = criteria.endTimeBeginStr
      }
      if (criteria.endTimeEndStr !== undefined) {
        params.end_time_end = criteria.endTimeEndStr
      }
      if (criteria.completedSortColumn !== undefined) {
        params.sort_column = criteria.completedSortColumn
      }
      if (criteria.completedSortOrder !== undefined) {
        params.sort_order = criteria.completedSortOrder
      }
      if (criteria.hasComments !== undefined) {
        params.has_comments = criteria.hasComments
      }
      if (criteria.commentText !== undefined) {
        params.comment_text = criteria.commentText
      }
      if (criteria.flagIds !== undefined && criteria.flagIds.length > 0) {
        params.flag_ids = criteria.flagIds.join(',')
      }
      if (criteria.includeUnflagged !== undefined) {
        params.include_unflagged = criteria.includeUnflagged
      }
    }
    return params
  }

  getTestResult(sessionId: string) {
    let path: string
    if (this.dataService.isCommunityAdmin || this.dataService.isSystemAdmin) {
      path = ROUTES.controllers.RepositoryService.getTestResultAdmin(sessionId).url
    } else {
      path = ROUTES.controllers.RepositoryService.getTestResult(sessionId).url
    }
    return this.restService.get<TestResultReport|undefined>({
      path: path,
      authenticate: true
    })
  }

  getActiveTestResults(page: number, limit: number, criteria: TestResultSearchCriteria, pendingAdminInteraction: boolean) {
    const params = this.criteriaToRequestParams(criteria, true)
    params.page = page
    params.limit = limit
    params.pending_admin_interaction = pendingAdminInteraction
    return this.restService.post<TestResultData>({
      path: ROUTES.controllers.ReportService.getActiveTestResults().url,
      authenticate: true,
      data: params
    })
  }

  exportActiveTestResultsAsCsv(criteria: TestResultSearchCriteria, pendingAdminInteraction: boolean) {
    const params = this.criteriaToRequestParams(criteria, true)
    params.pending_admin_interaction = pendingAdminInteraction
    return this.jobService.exportCsv(ROUTES.controllers.ReportService.getActiveTestResults().url, params)
  }

  getSystemActiveTestResults(page: number, limit: number, organisationId: number, criteria: TestResultSearchCriteria) {
    const params = this.criteriaToRequestParams(criteria, true, organisationId)
    params.page = page
    params.limit = limit
    return this.restService.post<TestResultData>({
      path: ROUTES.controllers.ReportService.getSystemActiveTestResults().url,
      authenticate: true,
      data: params
    })
  }

  exportSystemActiveTestResultsAsCsv(organisationId: number, criteria: TestResultSearchCriteria) {
    return this.jobService.exportCsv(ROUTES.controllers.ReportService.getSystemActiveTestResults().url, this.criteriaToRequestParams(criteria, true, organisationId))
  }

  getCompletedTestResults(page: number, limit: number, criteria: TestResultSearchCriteria) {
    const params = this.criteriaToRequestParams(criteria, false)
    params.page = page
    params.limit = limit
    return this.restService.post<TestResultData>({
      path: ROUTES.controllers.ReportService.getFinishedTestResults().url,
      authenticate: true,
      data: params
    })
  }

  exportCompletedTestResultsAsCsv(criteria: TestResultSearchCriteria) {
    return this.jobService.exportCsv(ROUTES.controllers.ReportService.getFinishedTestResults().url, this.criteriaToRequestParams(criteria, false))
  }

  getTestResults(organisationId: number, page: number, limit: number, criteria: TestResultSearchCriteria) {
    const params = this.criteriaToRequestParams(criteria, false, organisationId)
    params.page = page
    params.limit = limit
    return this.restService.post<TestResultData>({
      path: ROUTES.controllers.ReportService.getTestResults().url,
      authenticate: true,
      data: params
    })
  }

  /**
   * Gets the payload for the REST API operation to search test sessions that corresponds to the provided search criteria
   * (the criteria that have no REST API equivalent are not included).
   */
  getTestSessionSearchApiPayload(criteria: TestResultSearchCriteria, organisationId?: number) {
    return this.restService.post<{[key: string]: any}>({
      path: ROUTES.controllers.ReportService.getTestSessionSearchApiPayload().url,
      authenticate: true,
      data: this.criteriaToRequestParams(criteria, false, organisationId)
    })
  }

  exportTestResultsAsCsv(organisationId: number, criteria: TestResultSearchCriteria) {
    return this.jobService.exportCsv(ROUTES.controllers.ReportService.getTestResults().url, this.criteriaToRequestParams(criteria, false, organisationId))
  }

  getTestStepResults(sessionId: string) {
    return this.restService.get<TestStepResult[]>({
      path: ROUTES.controllers.ReportService.getTestStepResults(sessionId).url,
      authenticate: true
    })
  }

  getTestResultOfSession(sessionId: string) {
    return this.restService.get<TestResult>({
      path: ROUTES.controllers.ReportService.getTestResultOfSession(sessionId).url,
      authenticate: true
    })
  }

  getTestStepReport(session: string, reportPath?: string) {
    // Paths like 6[2].1.xml must be escaped
    if (reportPath != undefined) {
      reportPath = reportPath.replace(/\[/g, '__SQS__')
      reportPath = reportPath.replace(/\]/g, '__SQE__')
      reportPath = escape(reportPath)
    }
    return this.restService.get<StepReport>({
      path: ROUTES.controllers.RepositoryService.getTestStepReport(session, reportPath).url,
      authenticate: true
    })
  }

  getTestStepReportDataAsDataUrl(sessionId: string, dataId: string, mimeType: string|undefined) {
    return this.restService.get<FileReference>({
      path: ROUTES.controllers.RepositoryService.getTestStepReportDataAsDataUrl(sessionId, dataId).url,
      authenticate: true,
      accept: mimeType
    })
  }

  getTestStepReportData(sessionId: string, dataId: string, mimeType: string|undefined, errorHandler?: (_:any) => Observable<any>) {
    return this.restService.get<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.getTestStepReportData(sessionId, dataId).url,
      errorHandler: errorHandler,
      authenticate: true,
      arrayBuffer: true,
      accept: mimeType,
      httpResponse: true
    })
  }

  /**
   * Large instruction values are replaced by file references. For instructions whose display is forced we load their
   * content before presenting them. If loading fails for an instruction its file reference is left in place.
   */
  loadForcedInstructionContents(sessionId: string, interactions: UserInteraction[]): Observable<void> {
    const loads = this.forcedInstructionsToLoad(interactions).map((instruction) => {
      const dataId = instruction.value!.slice(5, instruction.value!.length - 5)
      // No error popup at this point: the display of the interaction retries the load and reports a failure on top of it.
      return this.getTestStepReportData(sessionId, dataId, instruction.mimeType, (error) => throwError(() => error)).pipe(
        map((response) => {
          instruction.value = new TextDecoder('utf-8').decode(response.body as ArrayBuffer)
        }),
        catchError(() => of(undefined))
      )
    })
    if (loads.length == 0) {
      return of(undefined)
    } else {
      return forkJoin(loads).pipe(map(() => undefined))
    }
  }

  hasForcedInstructionsToLoad(interactions: UserInteraction[]) {
    return this.forcedInstructionsToLoad(interactions).length > 0
  }

  private forcedInstructionsToLoad(interactions: UserInteraction[]) {
    return interactions.filter((interaction) => interaction.type == 'instruction'
      && interaction.forceDisplay == true
      && interaction.variableType != 'binary' && interaction.variableType != 'schema' && interaction.variableType != 'object'
      && interaction.value != undefined && interaction.value.startsWith('___[[') && interaction.value.endsWith(']]___'))
  }

  createTestReport(sessionId: string, systemId: number, actorId: number, testId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.ReportService.createTestReport().url,
      data: {
        session_id: sessionId,
        system_id: systemId,
        actor_id: actorId,
        test_id: testId
      },
      authenticate: true
    })
  }

  getTestSessionLog(session: string) {
    return this.restService.get<string[]>({
      path: ROUTES.controllers.RepositoryService.getTestSessionLog(session).url,
      authenticate: true
    })
  }

  getPendingTestSessionInteractions(session: string) {
    let path: string
    if (this.dataService.isCommunityAdmin || this.dataService.isSystemAdmin) {
      path = ROUTES.controllers.RepositoryService.getPendingTestSessionInteractionsAdmin(session).url
    } else {
      path = ROUTES.controllers.RepositoryService.getPendingTestSessionInteractions(session).url
    }
    return this.restService.get<TestInteractionData[]>({
      path: path,
      authenticate: true
    })
  }

  loadReportSettings(communityId: number, reportType: number) {
    return this.restService.get<CommunityReportSettings>({
      path: ROUTES.controllers.RepositoryService.loadReportSettings(communityId).url,
      authenticate: true,
      params: {
        type: reportType
      }
    })
  }

  getReportStylesheet(communityId: number, reportType: number) {
    return this.restService.get<string>({
      path: ROUTES.controllers.RepositoryService.getReportStylesheet(communityId).url,
      authenticate: true,
      text: true,
      params: {
        type: reportType
      }
    })
  }

  /**
   * The language in which a report is requested: the one provided, otherwise the language of the user interface.
   */
  private reportLocale(language?: string): string {
    return language ?? currentLanguage()
  }

  /**
   * Add the certificate settings to the data to send. Translations are sent separately from the settings (the server
   * checks the settings' texts without them) and only if data translations are supported.
   */
  private addCertificateSettingsToData(data: any, settings: ConformanceCertificateSettings) {
    const { translations, ...settingsToSend } = settings
    data["settings"] = JSON.stringify(settingsToSend)
    if (translations && this.dataService.dataTranslationsSupported) {
      data["translations"] = JSON.stringify(translations)
    }
  }

  /**
   * Add the overview certificate settings to the data to send (see addCertificateSettingsToData). The translations of
   * the messages are sent in the order of the messages.
   */
  private addOverviewCertificateSettingsToData(data: any, settings: ConformanceOverviewCertificateSettings) {
    const { translations, ...settingsToSend } = settings
    if (settingsToSend.messages) {
      settingsToSend.messages = settingsToSend.messages.map(message => {
        const { translations: _messageTranslations, ...messageToSend } = message
        return messageToSend
      })
    }
    data["settings"] = JSON.stringify(settingsToSend)
    if (this.dataService.dataTranslationsSupported) {
      data["translations"] = JSON.stringify({
        settings: translations ?? {},
        messages: (settings.messages ?? []).map(message => message.translations ?? {})
      })
    }
  }

  private reportSettingsToData(reportType: number, useStylesheet: boolean, settings: CommunityReportSettings): any {
    let data: any = {
      locale: this.reportLocale(),
      type: reportType,
      useStylesheet: useStylesheet,
      signPdfReports: settings.signPdfs,
      useCustomPdfReports: settings.customPdfs,
      useCustomPdfReportsWithCustomXml: settings.customPdfsWithCustomXml,
      includeOptionalTests: settings.includeOptionalTests,
    }
    if (settings.customPdfService != undefined) {
      data.customPdfService = settings.customPdfService
    }
    if (settings.fileNameExpression != undefined) {
      data.fileNameExpression = settings.fileNameExpression
    }
    return data
  }

  updateReportSettings(communityId: number, reportType: number, useStylesheet: boolean, stylesheet: FileData|undefined, settings: CommunityReportSettings) {
    let files: FileParam[]|undefined
    const data = this.reportSettingsToData(reportType, useStylesheet, settings)
    if (useStylesheet && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.updateReportSettings(communityId).url,
      authenticate: true,
      files: files,
      data: data
    })
  }

  exportDemoReportPdf(communityId: number, reportType: number, reportSettings: CommunityReportSettings, useStyleSheet: boolean, file?: FileData, data?: {[key: string]: any}) {
    let path: string
    if (reportType == Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoConformanceOverviewReport(communityId).url
    } else if (reportType == Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoConformanceStatementReport(communityId).url
    } else if (reportType == Constants.REPORT_TYPE.TEST_CASE_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoTestCaseReport(communityId).url
    } else {
      path = ROUTES.controllers.RepositoryService.exportDemoTestStepReport(communityId).url
    }
    let files: FileParam[]|undefined
    if (useStyleSheet && file?.file) {
      files = [{ param: "file", data: file.file}]
    }
    let dataToUse = this.reportSettingsToData(reportType, useStyleSheet, reportSettings)
    if (data != undefined) {
      for (let dataItem in data) {
        // Add extra data items for specific report types.
        dataToUse[dataItem] = data[dataItem]
      }
    }
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: path,
      authenticate: true,
      files: files,
      data: dataToUse,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportDemoReportXml(communityId: number, reportType: number, enabled: boolean, file?: FileData, data?: {[key: string]: any}, fileNameExpression?: string) {
    let path: string
    if (reportType == Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoConformanceOverviewReportInXML(communityId).url
    } else if (reportType == Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoConformanceStatementReportInXML(communityId).url
    } else if (reportType == Constants.REPORT_TYPE.TEST_CASE_REPORT) {
      path = ROUTES.controllers.RepositoryService.exportDemoTestCaseReportInXML(communityId).url
    } else {
      path = ROUTES.controllers.RepositoryService.exportDemoTestStepReportInXML(communityId).url
    }
    let files: FileParam[]|undefined
    if (enabled && file?.file) {
      files = [{ param: "file", data: file.file}]
    }
    let dataToUse = data
    if (dataToUse == undefined) {
      dataToUse = {}
    }
    dataToUse.enable = enabled
    dataToUse.type = reportType
    if (fileNameExpression != undefined) {
      dataToUse.fileNameExpression = fileNameExpression
    }
    return this.restService.post<HttpResponse<string>>({
      path: path,
      authenticate: true,
      files: files,
      text: true,
      httpResponse: true,
      data: dataToUse
    })
  }

  updateConformanceCertificateSettings(communityId: number, reportSettings: CommunityReportSettings, certificateSettings: ConformanceCertificateSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE, reportSettings.customPdfsWithCustomXml, reportSettings)
    this.addCertificateSettingsToData(dataToUse, certificateSettings)
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.updateConformanceCertificateSettings(communityId).url,
      authenticate: true,
      data: dataToUse,
      files: files
    })
  }

  updateConformanceOverviewCertificateSettings(communityId: number, reportSettings: CommunityReportSettings, certificateSettings: ConformanceOverviewCertificateSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE, reportSettings.customPdfsWithCustomXml, reportSettings)
    this.addOverviewCertificateSettingsToData(dataToUse, certificateSettings)
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.updateConformanceOverviewCertificateSettings(communityId).url,
      authenticate: true,
      data: dataToUse,
      files: files
    })
  }

  exportDemoConformanceCertificateReport(communityId: number, reportSettings: CommunityReportSettings, certificateSettings: ConformanceCertificateSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE, reportSettings.customPdfsWithCustomXml, reportSettings)
    this.addCertificateSettingsToData(dataToUse, certificateSettings)
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.exportDemoConformanceCertificateReport(communityId).url,
      data: dataToUse,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true,
      files: files
    })
  }

  exportDemoConformanceOverviewCertificateReport(communityId: number, reportSettings: CommunityReportSettings, certificateSettings: ConformanceOverviewCertificateSettings, reportLevel: string, reportLevelIdentifier?: number, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE, reportSettings.customPdfsWithCustomXml, reportSettings)
    this.addOverviewCertificateSettingsToData(dataToUse, certificateSettings)
    dataToUse["level"] = reportLevel
    dataToUse["id"] = reportLevelIdentifier
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.exportDemoConformanceOverviewCertificateReport(communityId).url,
      data: dataToUse,
      files: files,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  updateConformanceStatementDocumentationReportSettings(communityId: number, reportSettings: CommunityReportSettings, settings: ConformanceStatementDocumentationReportSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_DOCUMENTATION_REPORT, reportSettings.customPdfsWithCustomXml, reportSettings)
    dataToUse["settings"] = JSON.stringify(settings)
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.updateConformanceStatementDocumentationReportSettings(communityId).url,
      authenticate: true,
      data: dataToUse,
      files: files
    })
  }

  exportDemoConformanceStatementDocumentationReport(communityId: number, reportSettings: CommunityReportSettings, settings: ConformanceStatementDocumentationReportSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse = this.reportSettingsToData(Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_DOCUMENTATION_REPORT, reportSettings.customPdfsWithCustomXml, reportSettings)
    dataToUse["settings"] = JSON.stringify(settings)
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.exportDemoConformanceStatementDocumentationReport(communityId).url,
      data: dataToUse,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true,
      files: files
    })
  }

  exportDemoConformanceStatementDocumentationReportInXML(communityId: number, reportSettings: CommunityReportSettings, settings: ConformanceStatementDocumentationReportSettings, stylesheet?: FileData) {
    let files: FileParam[]|undefined
    if (reportSettings.customPdfsWithCustomXml && stylesheet?.file) {
      files = [{ param: "file", data: stylesheet.file}]
    }
    let dataToUse: any = {
      enable: reportSettings.customPdfsWithCustomXml,
      settings: JSON.stringify(settings)
    }
    if (reportSettings.fileNameExpression != undefined) {
      dataToUse.fileNameExpression = reportSettings.fileNameExpression
    }
    return this.restService.post<HttpResponse<string>>({
      path: ROUTES.controllers.RepositoryService.exportDemoConformanceStatementDocumentationReportInXML(communityId).url,
      authenticate: true,
      files: files,
      text: true,
      httpResponse: true,
      data: dataToUse
    })
  }

  exportConformanceStatementDocumentationReport(actorId: number, systemId: number, language?: string) {
    const data: any = {
      actor_id: actorId,
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceStatementDocumentationReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportOwnConformanceOverviewCertificateReport(systemId: number, domainId: number|undefined, groupId: number|undefined, specificationId: number|undefined, snapshotId: number|undefined, language?: string) {
    let data: any = {
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (domainId != undefined) data.domain_id = domainId
    if (groupId != undefined) data.group_id = groupId
    if (specificationId != undefined) data.spec_id = specificationId
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportOwnConformanceOverviewCertificateReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportOwnConformanceCertificateReport(actorId: number, systemId: number, snapshotId?: number, language?: string) {
    let data: any = {
      actor_id: actorId,
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportOwnConformanceCertificateReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceOverviewCertificate(communityId: number, systemId: number, domainId: number|undefined, groupId: number|undefined, specId: number|undefined, settings: ConformanceOverviewCertificateSettings|undefined, snapshotId: number|undefined, language?: string) {
    let data: any = {
      system_id: systemId,
      community_id: communityId,
      locale: this.reportLocale(language)
    }
    if (settings != undefined) {
      let settingsData: any = {
        title: settings.title,
        includeTitle: settings.includeTitle == true,
        includeMessage: settings.includeMessage == true,
        includeTestStatus: settings.includeTestStatus == true,
        includeTestCases: settings.includeTestCases == true,
        includeTestCaseDetails: settings.includeTestCaseDetails == true,
        includeTestDetails: settings.includeTestDetails == true,
        includeDetails: settings.includeDetails == true,
        includeSignature: settings.includeSignature == true,
        includePageNumbers: settings.includePageNumbers == true,
        includeOptionalTests: settings.includeOptionalTests == true
      }
      if (settingsData.includeMessage) {
        settingsData.messages = settings.messages
      }
      data.settings = JSON.stringify(settingsData)
    }
    if (domainId != undefined) data.domain_id = domainId
    if (groupId != undefined) data.group_id = groupId
    if (specId != undefined) data.spec_id = specId
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceOverviewCertificateReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceOverviewReport(systemId: number, domainId: number|undefined, groupId: number|undefined, specId: number|undefined, snapshotId: number|undefined, language?: string) {
    let data: any = {
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (domainId != undefined) data.domain_id = domainId
    if (groupId != undefined) data.group_id = groupId
    if (specId != undefined) data.spec_id = specId
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceOverviewReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceCertificate(communityId: number, actorId: number, systemId: number, settings: ConformanceCertificateSettings|undefined, snapshotId?: number, language?: string) {
    let data: any = {
      community_id: communityId,
      actor_id: actorId,
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (settings != undefined) {
      let settingsData: any = {
        title: settings.title,
        includeTitle: settings.includeTitle == true,
        includeMessage: settings.includeMessage == true,
        includeTestStatus: settings.includeTestStatus == true,
        includeTestCases: settings.includeTestCases == true,
        includeTestDetails: settings.includeTestDetails == true,
        includeDetails: settings.includeDetails == true,
        includeSignature: settings.includeSignature == true,
        includePageNumbers: settings.includePageNumbers == true,
        includeOptionalTests: settings.includeOptionalTests == true
      }
      if (settingsData.includeMessage) {
        settingsData.message = settings.message
      }
      data.settings = JSON.stringify(settingsData)
    }
    if (snapshotId != undefined) {
      data.snapshot = snapshotId
    }
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceCertificateReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportTestStepReport(sessionId: string, reportPath: string, reportContentType: string) {
    return this.reportGet({
      path: ROUTES.controllers.RepositoryService.exportTestStepReport(sessionId, reportPath).url,
      params: {
        locale: this.reportLocale()
      },
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true,
      accept: reportContentType
    })
  }

  exportTestCaseDocumentationPreviewReport(documentation: string, language?: string) {
    return this.restService.post<ArrayBuffer>(({
      path: ROUTES.controllers.TestSuiteService.previewTestCaseDocumentationInReports().url,
      data: {
        documentation: documentation,
        locale: this.reportLocale(language)
      },
      authenticate: true,
      arrayBuffer: true
    }))
  }

  exportTestSuiteDocumentationPreviewReport(documentation: string, language?: string) {
    return this.restService.post<ArrayBuffer>(({
      path: ROUTES.controllers.TestSuiteService.previewTestSuiteDocumentationInReports().url,
      data: {
        documentation: documentation,
        locale: this.reportLocale(language)
      },
      authenticate: true,
      arrayBuffer: true
    }))
  }

  exportTestCaseDocumentationReport(testCaseId: number, language?: string) {
    return this.reportGet({
      path: ROUTES.controllers.RepositoryService.exportTestCaseDocumentationReport(testCaseId).url,
      params: {
        locale: this.reportLocale(language)
      },
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportTestSuiteDocumentationReport(testSuiteId: number, language?: string) {
    return this.reportGet({
      path: ROUTES.controllers.RepositoryService.exportTestSuiteDocumentationReport(testSuiteId).url,
      params: {
        locale: this.reportLocale(language)
      },
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportDemoTestCaseDocumentationReport(communityId: number, reportSettings: CommunityReportSettings) {
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.exportDemoTestCaseDocumentationReport(communityId).url,
      data: this.reportSettingsToData(Constants.REPORT_TYPE.TEST_CASE_DOCUMENTATION_REPORT, false, reportSettings),
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportDemoTestSuiteDocumentationReport(communityId: number, reportSettings: CommunityReportSettings) {
    return this.restService.post<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.RepositoryService.exportDemoTestSuiteDocumentationReport(communityId).url,
      data: this.reportSettingsToData(Constants.REPORT_TYPE.TEST_SUITE_DOCUMENTATION_REPORT, false, reportSettings),
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceOverviewReportInXML(communityId: number, systemId: number, domainId: number|undefined, groupId: number|undefined, specId: number|undefined, snapshotId: number|undefined, language?: string) {
    let data:any = {
      community_id: communityId,
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (domainId != undefined) data.domain_id = domainId
    if (groupId != undefined) data.group_id = groupId
    if (specId != undefined) data.spec_id = specId
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceOverviewReportInXML().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportOwnConformanceOverviewReportInXML(systemId: number, domainId: number|undefined, groupId: number|undefined, specId: number|undefined, snapshotId: number|undefined, language?: string) {
    let data:any = {
      system_id: systemId,
      locale: this.reportLocale(language)
    }
    if (domainId != undefined) data.domain_id = domainId
    if (groupId != undefined) data.group_id = groupId
    if (specId != undefined) data.spec_id = specId
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportOwnConformanceOverviewReportInXML().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceStatementReportInXML(actorId: number, systemId: number, communityId: number, includeTests: boolean, snapshotId?: number, language?: string) {
    let data:any = {
      community_id: communityId,
      actor_id: actorId,
      system_id: systemId,
      tests: includeTests,
      locale: this.reportLocale(language)
    }
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceStatementReportInXML().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportOwnConformanceStatementReportInXML(actorId: number, systemId: number, includeTests: boolean, snapshotId: number|undefined, language?: string) {
    let data:any = {
      actor_id: actorId,
      system_id: systemId,
      tests: includeTests,
      locale: this.reportLocale(language)
    }
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportOwnConformanceStatementReportInXML().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportConformanceStatementReport(actorId: number, systemId: number, includeTests: boolean, snapshotId?: number, language?: string) {
    let data:any = {
      actor_id: actorId,
      system_id: systemId,
      tests: includeTests,
      locale: this.reportLocale(language)
    }
    if (snapshotId != undefined) data.snapshot = snapshotId
    return this.reportPost({
      path: ROUTES.controllers.RepositoryService.exportConformanceStatementReport().url,
      data: data,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  exportTestCaseReport(session: string, testCaseId: number, contentType: string) {
    return this.reportGet(({
      path: ROUTES.controllers.RepositoryService.exportTestCaseReport().url,
      params: {
        session_id: session,
        test_id: testCaseId,
        locale: this.reportLocale()
      },
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true,
      accept: contentType
    }))
  }

  exportTestSessionData(session: string) {
    return this.jobService.run<HttpResponse<ArrayBuffer>>(this.restService.get<JobReference>({
      path: ROUTES.controllers.RepositoryService.exportTestSessionData().url,
      params: {
        session_id: session,
        locale: this.reportLocale()
      },
      authenticate: true
    }), {
      type: 'file',
      leaveKey: 'jobs.pending.archive',
      doneKey: 'jobs.ready.archive',
      failedKey: 'jobs.failed.archive',
      fallbackFileName: 'test_data.zip'
    })
  }

}
