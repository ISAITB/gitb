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

import {Injectable} from '@angular/core';
import {ROUTES} from '../common/global';
import {PendingTestSuiteUploadChoice} from '../modals/test-suite-upload-modal/pending-test-suite-upload-choice';
import {TestSuiteUploadResult} from '../modals/test-suite-upload-modal/test-suite-upload-result';
import {ExportSettings} from '../types/export-settings';
import {Actor} from '../types/actor';
import {ConformanceCertificateSettings} from '../types/conformance-certificate-settings';
import {ConformanceStatementDocumentationReportSettings} from '../types/conformance-statement-documentation-report-settings';
import {ConformanceResultFullList} from '../types/conformance-result-full-list';
import {Domain} from '../types/domain';
import {DataTranslations} from '../types/data-translations';
import {Endpoint} from '../types/endpoint';
import {EndpointParameter} from '../types/endpoint-parameter';
import {FileData} from '../types/file-data.type';
import {ImportItem} from '../types/import-item';
import {ImportPreview} from '../types/import-preview';
import {ImportSettings} from '../types/import-settings';
import {Specification} from '../types/specification';
import {TestResultSearchCriteria} from '../types/test-result-search-criteria';
import {TestSuite} from '../types/test-suite';
import {DataService} from './data.service';
import {RestService} from './rest.service';
import {JobService} from './job.service';
import {SystemConfigurationEndpoint} from '../types/system-configuration-endpoint';
import {TestCase} from '../types/test-case';
import {ConformanceStatus} from '../types/conformance-status';
import {FileParam} from '../types/file-param.type';
import {StatementParameterMinimal} from '../types/statement-parameter-minimal';
import {ConformanceSnapshot} from '../types/conformance-snapshot';
import {BadgesInfo} from '../components/manage-badges/badges-info';
import {HttpResponse} from '@angular/common/http';
import {ConformanceStatementWithResults} from '../types/conformance-statement-with-results';
import {ConformanceSnapshotList} from '../types/conformance-snapshot-list';
import {CommunityKeystore} from '../types/community-keystore';
import {ConformanceOverviewCertificateSettings} from '../types/conformance-overview-certificate-settings';
import {OverviewCertificateLevels} from '../types/overview-certificate-levels';
import {BadgePlaceholderInfo} from '../modals/conformance-certificate-modal/badge-placeholder-info';
import {Constants} from '../common/constants';
import {SystemParameter} from '../types/system-parameter';
import {OrganisationParameter} from '../types/organisation-parameter';
import {ErrorDescription} from '../types/error-description';
import {SearchResult} from '../types/search-result';
import {ConformanceStatementSearchCriteria} from '../types/conformance-statement-search-criteria';
import {ConformanceStatementSearchResult} from '../types/conformance-statement-search-result';
import {DomainSpecification} from '../types/domain-specification';
import {CreateConformanceStatementSearchResult} from '../types/create-conformance-statement-search-result';
import {CreateStatementSearchCriteria} from '../pages/organisation/create-conformance-statement/create-statement-search-criteria';
import {TestCaseSearchCriteria} from '../types/test-case-search-criteria';
import {TestSuiteMinimalInfo} from '../types/test-suite-minimal-info';
import {TestCaseTagsForFiltering} from '../types/test-case-tag-filter-info';
import {map, mergeMap, Observable, of, tap} from 'rxjs';
import {share} from 'rxjs/operators';
import {PopupService} from './popup.service';
import {I18nService} from './i18n.service';
import {TagData} from '../types/tag-data';

@Injectable({
  providedIn: 'root'
})
export class ConformanceService {

  constructor(
    private readonly restService: RestService,
    private readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly i18n: I18nService,
    private readonly jobService: JobService
  ) { }

  getDomainTags(domainId: number) {
    return this.restService.get<TagData[]>({
      path: ROUTES.controllers.ConformanceService.getDomainTags(domainId).url,
      authenticate: true
    })
  }

  getDomain(domainId: number) {
    return this.restService.get<Domain>({
      path: ROUTES.controllers.ConformanceService.getDomain(domainId).url,
      authenticate: true
    })
  }

  getDomains(ids?: number[], withApiKeys?: boolean, snapshotId?: number, translate?: boolean) {
    let params:any = {}
    if (translate) {
      params['translate'] = true
    }
    if (ids !== undefined && ids.length > 0) {
      params['ids'] = ids.join(',')
    }
    if (withApiKeys != undefined) {
      params['keys'] = withApiKeys == true
    }
    if (snapshotId != undefined) {
      params['snapshot'] = snapshotId
    }
    return this.restService.get<Domain[]>({
      path: ROUTES.controllers.ConformanceService.getDomains().url,
      authenticate: true,
      params: params
    })
  }

  getDomainForSpecification(specId: number) {
    return this.restService.get<Domain>({
      path: ROUTES.controllers.ConformanceService.getDomainOfSpecification(specId).url,
      authenticate: true
    })
  }

  getDomainOfActor(actorId: number) {
    return this.restService.get<Domain>({
      path: ROUTES.controllers.ConformanceService.getDomainOfActor(actorId).url,
      authenticate: true
    })
  }

  getCommunityDomain(communityId: number) {
    return this.restService.get<Domain|undefined>({
      path: ROUTES.controllers.ConformanceService.getCommunityDomain().url,
      authenticate: true,
      params: {
        community_id: communityId
      }
    })
  }

  getCommunityDomains(communityId: number) {
    return this.restService.get<{ linkedDomain: number|undefined, domains: Domain[] }>({
      path: ROUTES.controllers.ConformanceService.getCommunityDomains().url,
      authenticate: true,
      params: {
        community_id: communityId
      }
    })
  }

  searchDomains(filter: string|undefined, page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<Domain>>({
      path: ROUTES.controllers.ConformanceService.searchDomains().url,
      authenticate: true,
      params: {
        filter: filter,
        page: page,
        limit: limit,
      }
    })
  }

  searchCommunityDomains(communityId: number, filter: string|undefined, page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<Domain>>({
      path: ROUTES.controllers.ConformanceService.searchCommunityDomains().url,
      authenticate: true,
      params: {
        community_id: communityId,
        filter: filter,
        page: page,
        limit: limit,
      }
    })
  }

  getUnlinkedDomainSpecs(domainId: number, testSuiteId: number) {
    return this.restService.get<Specification[]>({
      path: ROUTES.controllers.ConformanceService.getUnlinkedDomainSpecs(domainId).url,
      authenticate: true,
      params: {
        test_suite_id: testSuiteId
      }
    })
  }

  getDomainSpecificationsPaged(domainId: number, page: number, limit: number, filter: string|undefined, includeHidden: boolean, includeArchived: boolean) {
    let params: any = {
      page: page,
      limit: limit,
      hidden: includeHidden,
      archived: includeArchived
    }
    if (filter != undefined) params.filter = filter
    return this.restService.get<SearchResult<DomainSpecification>>({
      path: ROUTES.controllers.ConformanceService.getDomainSpecsWithPaging(domainId).url,
      authenticate: true,
      params: params
    })
  }

  getSpecification(id: number) {
    return this.restService.get<Specification>({
      path: ROUTES.controllers.ConformanceService.getSpecification(id).url,
      authenticate: true
    })
  }

  getSpecificationsWithIds(ids?: number[], domainIds?: number[], groupIds?: number[], snapshotId?: number, translate?: boolean) {
    let params: any = {}
    if (translate) {
      params['translate'] = true
    }
    if (ids != undefined && ids.length > 0) {
      params['ids'] = ids.join(',')
    }
    if (domainIds != undefined && domainIds.length > 0) {
      params['domain_ids'] = domainIds.join(',')
    }
    if (groupIds != undefined && groupIds.length > 0) {
      params['group_ids'] = groupIds.join(',')
    }
    if (snapshotId != undefined) {
      params['snapshot'] = snapshotId
    }
    return this.restService.post<Specification[]>({
      path: ROUTES.controllers.ConformanceService.getSpecs().url,
      authenticate: true,
      data: params
    })
  }

  searchActors(domainIds: number[]|undefined, specificationIds: number[]|undefined, specificationGroupIds: number[]|undefined, snapshotId?: number, translate?: boolean) {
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
    if (snapshotId != undefined) {
      data['snapshot'] = snapshotId
    }
    return this.restService.post<Actor[]>({
      path: ROUTES.controllers.ConformanceService.searchActors().url,
      authenticate: true,
      data: data
    })
  }

  searchActorsInDomain(domainId: number, specificationIds: number[]|undefined, specificationGroupIds: number[]|undefined, snapshotId?: number, translate?: boolean) {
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
    if (snapshotId != undefined) {
      data['snapshot'] = snapshotId
    }
    return this.restService.post<Actor[]>({
      path: ROUTES.controllers.ConformanceService.searchActorsInDomain().url,
      authenticate: true,
      data: data
    })
  }

  getActorsWithIds(ids?: number[], specificationIds?: number[]) {
    let params: any = {}
    if (ids != undefined && ids.length > 0) {
      params['ids'] = ids.join(',')
    }
    if (specificationIds != undefined && specificationIds.length > 0) {
      params['specification_ids'] = specificationIds.join(',')
    }
    return this.restService.post<Actor[]>({
      path: ROUTES.controllers.ConformanceService.getActors().url,
      authenticate: true,
      data: params
    })
  }

  getActor(actorId: number, specificationId: number) {
    return this.restService.get<Actor>({
      path: ROUTES.controllers.ConformanceService.getActor(actorId).url,
      authenticate: true,
      params: {
        spec: specificationId
      }
    })
  }

  deleteTestResults(sessionIds: string[]) {
    const data: any = {
        session_ids: JSON.stringify(sessionIds)
    }
    if (this.dataService.isCommunityAdmin) {
      data.community_id = this.dataService.community!.id
    }
    return this.restService.post<{scheduled?: boolean}|undefined>({
      path: ROUTES.controllers.ConformanceService.deleteTestResults().url,
      authenticate: true,
      data: data
    })
  }

  deleteObsoleteTestResultsForCommunity(communityId: number) {
    return this.restService.delete<void>({
      path: ROUTES.controllers.ConformanceService.deleteObsoleteTestResultsForCommunity().url,
      authenticate: true,
      params: {
        community_id: communityId
      }
    })
  }

  deleteObsoleteTestResults() {
    return this.restService.delete<void>({
      path: ROUTES.controllers.ConformanceService.deleteAllObsoleteTestResults().url,
      authenticate: true
    })
  }

  deleteObsoleteTestResultsForOrganisation(organisationId: number) {
    return this.restService.delete<void>({
      path: ROUTES.controllers.ConformanceService.deleteObsoleteTestResultsForOrganisation().url,
      authenticate: true,
      params: {
        organization_id: organisationId
      }
    })
  }

  getConformanceBadgeStatus(specificationId: number, actorId: number, snapshotId: number|undefined) {
    const params: any = {
      spec_id: specificationId,
    }
    if (snapshotId != undefined) params.snapshot = snapshotId
    return this.restService.get<boolean>({
      path: ROUTES.controllers.ConformanceService.getConformanceBadgeStatus(actorId).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceOverview(criteria: TestResultSearchCriteria, snapshotId: number|undefined, fullResults: boolean, sortColumn: string, sortOrder: string, page: number, limit: number, organisationId: number|undefined) {
    const params = this.conformanceOverviewParams(criteria, snapshotId, sortColumn, sortOrder)
    params.full = fullResults
    params.page = page
    params.limit = limit
    return this.restService.post<ConformanceResultFullList>({
      path: this.conformanceOverviewPath(organisationId),
      authenticate: true,
      data: params
    })
  }

  exportConformanceOverviewAsCsv(criteria: TestResultSearchCriteria, snapshotId: number|undefined, sortColumn: string, sortOrder: string, organisationId: number|undefined) {
    return this.jobService.exportCsv(this.conformanceOverviewPath(organisationId), this.conformanceOverviewParams(criteria, snapshotId, sortColumn, sortOrder))
  }

  private conformanceOverviewPath(organisationId: number|undefined) {
    if (organisationId == undefined) {
      return ROUTES.controllers.ConformanceService.getConformanceOverview().url
    } else {
      return ROUTES.controllers.ConformanceService.getConformanceOverviewForOrganisation(organisationId).url
    }
  }

  private conformanceOverviewParams(criteria: TestResultSearchCriteria, snapshotId: number|undefined, sortColumn: string, sortOrder: string) {
    const params: any = {}
    if (snapshotId != undefined) {
      params.snapshot = snapshotId
    }
    if (criteria.domainIds != undefined && criteria.domainIds.length > 0) {
      params.domain_ids = criteria.domainIds.join(',')
    }
    if (criteria.specIds != undefined && criteria.specIds.length > 0) {
      params.specification_ids = criteria.specIds.join(',')
    }
    if (criteria.specGroupIds !== undefined && criteria.specGroupIds.length > 0) {
      params.group_ids = criteria.specGroupIds.join(',')
    }
    if (criteria.actorIds != undefined && criteria.actorIds.length > 0) {
      params.actor_ids = criteria.actorIds.join(',')
    }
    if (criteria.communityIds != undefined && criteria.communityIds.length > 0) {
      params.community_ids = criteria.communityIds.join(',')
    }
    if (criteria.organisationIds != undefined && criteria.organisationIds.length > 0) {
      params.organization_ids = criteria.organisationIds.join(',')
    }
    if (criteria.systemIds != undefined && criteria.systemIds.length > 0) {
      params.system_ids = criteria.systemIds.join(',')
    }
    if (criteria.organisationProperties && criteria.organisationProperties.length > 0) {
      params.org_params = JSON.stringify(criteria.organisationProperties)
    }
    if (criteria.systemProperties && criteria.systemProperties.length > 0) {
      params.sys_params = JSON.stringify(criteria.systemProperties)
    }
    if (criteria.results !== undefined && criteria.results.length > 0) {
      params.status = criteria.results.join(',')
    }
    if (criteria.endTimeBeginStr !== undefined) {
      params.update_time_begin = criteria.endTimeBeginStr
    }
    if (criteria.endTimeEndStr !== undefined) {
      params.update_time_end = criteria.endTimeEndStr
    }
    params.sort_column = sortColumn
    params.sort_order = sortOrder
    return params
  }

  getConformanceStatus(actorId: number, sutId: number, snapshotId?: number) {
    let params: any = undefined
    if (snapshotId != undefined) {
      params = {
        snapshot: snapshotId
      }
    }
    return this.restService.get<ConformanceStatus|undefined>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatus(actorId, sutId).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceStatusForTestSuiteExecution(actorId: number, sutId: number, testSuiteId: number) {
    return this.restService.get<ConformanceStatus>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatusForTestSuiteExecution(actorId, sutId, testSuiteId).url,
      authenticate: true
    })
  }

  getCommunityKeystoreInfo(communityId: number) {
    return this.restService.get<CommunityKeystore|undefined>({
      path: ROUTES.controllers.ConformanceService.getCommunityKeystoreInfo(communityId).url,
      authenticate: true
    })
  }

  /**
   * The certificate settings either for editing (with their translations) or, otherwise, with the title and message in
   * the given report language.
   */
  getConformanceCertificateSettings(communityId: number, forEditing: boolean, language?: string) {
    const params: any = {}
    if (forEditing) {
      params.edit = true
    } else if (language != undefined) {
      params.locale = language
    }
    return this.restService.get<ConformanceCertificateSettings|undefined>({
      path: ROUTES.controllers.ConformanceService.getConformanceCertificateSettings(communityId).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceOverviewCertificateSettings(communityId: number) {
    return this.restService.get<ConformanceOverviewCertificateSettings|undefined>({
      path: ROUTES.controllers.ConformanceService.getConformanceOverviewCertificateSettings(communityId).url,
      authenticate: true
    })
  }

  getConformanceOverviewCertificateSettingsWithApplicableMessage(communityId: number, level: 'all'|'domain'|'group'|'specification', identifier: number|undefined, snapshotId: number|undefined, language?: string) {
    const params:any = {
      level: level
    }
    if (language != undefined) params.locale = language
    if (identifier != undefined) params.id = identifier
    if (snapshotId != undefined) params.snapshot = snapshotId
    return this.restService.get<ConformanceOverviewCertificateSettings|undefined>({
      path: ROUTES.controllers.ConformanceService.getConformanceOverviewCertificateSettingsWithApplicableMessage(communityId).url,
      authenticate: true,
      params: params
    })
  }

  getResolvedMessageForConformanceOverviewCertificate(communityId: number, messageId: number, systemId: number, domainId: number|undefined, groupId: number|undefined, specificationId: number|undefined, snapshotId: number|undefined, language?: string) {
    const params:any = {
      id: messageId,
      system_id: systemId
    }
    if (language != undefined) params.locale = language
    if (domainId != undefined) params.domain_id = domainId
    if (groupId != undefined) params.group_id = groupId
    if (specificationId != undefined) params.spec_id = specificationId
    if (snapshotId != undefined) params.snapshot = snapshotId
    return this.restService.get<string|undefined>({
      path: ROUTES.controllers.ConformanceService.getResolvedMessageForConformanceOverviewCertificate(communityId).url,
      authenticate: true,
      text: true,
      params: params
    })
  }

  getResolvedMessageForConformanceStatementCertificate(communityId: number, systemId: number, actorId: number, snapshotId: number|undefined, language?: string) {
    const params:any = {
      system_id: systemId,
      actor_id: actorId
    }
    if (language != undefined) params.locale = language
    if (snapshotId != undefined) params.snapshot = snapshotId
    return this.restService.get<string|undefined>({
      path: ROUTES.controllers.ConformanceService.getResolvedMessageForConformanceStatementCertificate(communityId).url,
      authenticate: true,
      text: true,
      params: params
    })
  }

  /**
   * Get the conformance statement certificate settings in the provided language, with the message having its
   * placeholders resolved for the statement.
   */
  getConformanceCertificateSettingsWithResolvedMessage(communityId: number, systemId: number, actorId: number, snapshotId: number|undefined, language: string): Observable<ConformanceCertificateSettings|undefined> {
    return this.getConformanceCertificateSettings(communityId, false, language).pipe(
      mergeMap((settings) => {
        if (settings == undefined) {
          return of(undefined)
        }
        return this.getResolvedMessageForConformanceStatementCertificate(communityId, systemId, actorId, snapshotId, language).pipe(
          map((message) => {
            if (message) {
              settings.message = this.replaceBadgePlaceholdersInCertificateMessage(message)
            }
            return settings
          })
        )
      })
    )
  }

  /**
   * Get the conformance overview certificate settings in the provided language, along with the message (having its
   * placeholders resolved) that applies to the report level and identifier (if any).
   */
  getConformanceOverviewCertificateSettingsWithResolvedMessage(communityId: number, systemId: number, level: 'all'|'domain'|'group'|'specification', identifier: number|undefined, snapshotId: number|undefined, language: string): Observable<{settings: ConformanceOverviewCertificateSettings, message?: string}|undefined> {
    return this.getConformanceOverviewCertificateSettingsWithApplicableMessage(communityId, level, identifier, snapshotId, language).pipe(
      mergeMap((settings) => {
        if (settings == undefined) {
          return of(undefined)
        }
        if (settings.messages && settings.messages.length == 1) {
          const domainId = level == 'domain' ? identifier : undefined
          const groupId = level == 'group' ? identifier : undefined
          const specificationId = level == 'specification' ? identifier : undefined
          return this.getResolvedMessageForConformanceOverviewCertificate(communityId, settings.messages[0].id!, systemId, domainId, groupId, specificationId, snapshotId, language).pipe(
            map((message) => ({settings: settings, message: message ? this.replaceBadgePlaceholdersInCertificateMessage(message) : undefined}))
          )
        }
        return of({settings: settings, message: undefined})
      })
    )
  }

  deleteCommunityKeystore(communityId: number) {
    return this.restService.delete<void>({
      path: ROUTES.controllers.ConformanceService.deleteCommunityKeystore(communityId).url,
      authenticate: true,
    })
  }

  downloadCommunityKeystore(communityId: number) {
		return this.restService.get<ArrayBuffer>({
			path: ROUTES.controllers.ConformanceService.downloadCommunityKeystore(communityId).url,
			authenticate: true,
			arrayBuffer: true
		})
  }

  /**
   * Get the overview levels for which overview certificates are enabled in the community.
   */
  conformanceOverviewCertificateEnabledLevels(communityId: number) {
    return this.restService.get<OverviewCertificateLevels>({
      path: ROUTES.controllers.ConformanceService.conformanceOverviewCertificateEnabled(communityId).url,
      authenticate: true
    })
  }

  getConformanceStatementDocumentationReportSettings(communityId: number) {
    return this.restService.get<ConformanceStatementDocumentationReportSettings|undefined>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatementDocumentationReportSettings(communityId).url,
      authenticate: true
    })
  }

  conformanceStatementDocumentationReportEnabled(communityId: number) {
    return this.restService.get<{exists: boolean}>({
      path: ROUTES.controllers.ConformanceService.conformanceStatementDocumentationReportEnabled(communityId).url,
      authenticate: true
    })
  }

  testCommunityKeystore(communityId: number, settings: Partial<CommunityKeystore>) {
    let data: any
    let files: FileParam[]|undefined
    if (settings != undefined) {
      data = {}
      data.type = settings.keystoreType
      data.keystore_pass = settings.keystorePassword
      data.key_pass = settings.keyPassword
      if (settings.keystoreFile != undefined) {
        files = [{param: 'file', data: settings.keystoreFile}]
      }
    }
    return this.restService.post<{problem: string, level: string}|undefined>({
      path: ROUTES.controllers.ConformanceService.testCommunityKeystore(communityId).url,
      authenticate: true,
      files: files,
      data: data
    })
  }

  saveCommunityKeystore(communityId: number, settings: Partial<CommunityKeystore>) {
    let data: any
    let files: FileParam[]|undefined
    if (settings != undefined) {
      data = {}
      data.type = settings.keystoreType
      data.keystore_pass = settings.keystorePassword
      data.key_pass = settings.keyPassword
      if (settings.keystoreFile != undefined) {
        files = [{param: 'file', data: settings.keystoreFile}]
      }
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.saveCommunityKeystore(communityId).url,
      authenticate: true,
      files: files,
      data: data
    })
  }


  deleteDomain(domainId: number) {
    return this.jobService.deleteJob<void>({
      path: ROUTES.controllers.ConformanceService.deleteDomain(domainId).url,
      authenticate: true
    }, JobService.ADMIN_ACTION_JOB)
  }

  updateDomain(domainId: number, shortName: string, fullName: string, description?: string, reportMetadata?: string, tags?: string, translations?: DataTranslations) {
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.updateDomain(domainId).url,
      data: {
        sname: shortName,
        fname: fullName,
        description: description,
        metadata: reportMetadata,
        tags: tags,
        translations: translations ? JSON.stringify(translations) : undefined
      },
      authenticate: true
    })
  }

  createDomain(shortName: string, fullName: string, description?: string, reportMetadata?: string, tags?: string, translations?: DataTranslations) {
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.createDomain().url,
      authenticate: true,
      data: {
        sname: shortName,
        fname: fullName,
        description: description,
        metadata: reportMetadata,
        tags: tags,
        translations: translations ? JSON.stringify(translations) : undefined
      }
    })
  }


  deployTestSuite(domainId: number, specificationIds: number[], sharedTestSuite: boolean, file: File|undefined, uri?: string) {
    const data: any = {
      specification_ids: specificationIds.join(','),
      domain_id: domainId,
      shared: sharedTestSuite
    }
    if (uri !== undefined) {
      data.testSuiteUri = uri
    }
    const files: FileParam[]|undefined = (file !== undefined) ? [{param: 'file', data: file}] : undefined
    return this.restService.post<TestSuiteUploadResult|ErrorDescription>({
      path: ROUTES.controllers.ConformanceService.deployTestSuiteToSpecifications().url,
      data: data,
      files: files,
      authenticate: true
    })
  }

  resolvePendingTestSuite(pendingFolderId: string, overallAction: string, domainId: number, specificationIds: number[], specificationActions?: PendingTestSuiteUploadChoice[]) {
    const data: any = {
        pending_id: pendingFolderId,
        pending_action: overallAction,
        domain_id: domainId,
        specification_ids: specificationIds.join(',')
    }
    if (specificationActions != undefined) {
      data.actions = JSON.stringify(specificationActions)
    }
    return this.restService.post<TestSuiteUploadResult>({
      path: ROUTES.controllers.ConformanceService.resolvePendingTestSuites().url,
      authenticate: true,
      data: data
    })
  }

  createSpecification(shortName: string, fullName: string, description: string|undefined, documentation: string|undefined, reportMetadata: string|undefined, hidden: boolean|undefined, domainId: number, groupId: number|undefined, badges: BadgesInfo, translations?: DataTranslations, archived?: boolean) {
    const params:any = {
      sname: shortName,
      fname: fullName,
      hidden: false,
      archived: archived == true,
      domain_id: domainId
    }
    if (translations != undefined) {
      params.translations = JSON.stringify(translations)
    }
    if (hidden != undefined) {
      params.hidden = hidden
    }
    if (description != undefined) {
      params.description = description
    }
    if (documentation != undefined) {
      params.documentation = documentation
    }
    if (reportMetadata != undefined) {
      params.metadata = reportMetadata
    }
    if (groupId != undefined) {
      params.group_id = groupId
    }
    const files = this.dataService.parametersForBadgeUpdate(badges, params)
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.createSpecification().url,
      authenticate: true,
      data: params,
      files: files
    })
  }

  searchActorsWithSpecificationId(specId: number, page: number|undefined, limit: number|undefined, includeHidden: boolean, includeArchived: boolean) {
    return this.restService.get<SearchResult<Actor>>({
      path: ROUTES.controllers.ConformanceService.searchSpecActors(specId).url,
      authenticate: true,
      params: {
        page: page,
        limit: limit,
        hidden: includeHidden,
        archived: includeArchived,
      }
    })
  }

  getTestSuites(specificationId: number, filter: string|undefined, page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<TestSuite>>({
      path: ROUTES.controllers.ConformanceService.getSpecTestSuites(specificationId).url,
      authenticate: true,
      params: {
        filter: filter,
        page: page,
        limit: limit,
      }
    })
  }

  getSpecSharedTestSuites(specificationId: number) {
    return this.restService.get<TestSuite[]>({
      path: ROUTES.controllers.ConformanceService.getSpecSharedTestSuites(specificationId).url,
      authenticate: true
    })
  }

  getSharedTestSuites(domainId: number) {
    return this.restService.get<TestSuite[]>({
      path: ROUTES.controllers.ConformanceService.getSharedTestSuites(domainId).url,
      authenticate: true
    })
  }

  searchSharedTestSuites(domainId: number, filter: string|undefined, page: number|undefined, limit: number|undefined) {
    return this.restService.get<SearchResult<TestSuite>>({
      path: ROUTES.controllers.ConformanceService.searchSharedTestSuites(domainId).url,
      authenticate: true,
      params: {
        filter: filter,
        page: page,
        limit: limit,
      }
    })
  }

  getDocumentationForPreview(content: string) {
    return this.restService.post<string>({
      path: ROUTES.controllers.ConformanceService.getDocumentationForPreview().url,
      authenticate: true,
      data: {
        content: content
      },
      text: true
    })
  }

  createActor(shortName: string, fullName: string, description: string|undefined, documentation: string|undefined, reportMetadata: string|undefined,defaultActor: boolean|undefined, hiddenActor: boolean|undefined, displayOrder: number|undefined, domainId: number, specificationId: number, badges: BadgesInfo, translations?: DataTranslations, archived?: boolean) {
    if (hiddenActor == undefined) {
      hiddenActor = false
    }
    if (defaultActor == undefined) {
      defaultActor = false
    }
    const data: any = {
        actor_id: shortName,
        name: fullName,
        description: description,
        documentation: documentation,
        metadata: reportMetadata,
        default: defaultActor,
        hidden: hiddenActor,
        archived: archived == true,
        domain_id: domainId,
        spec_id: specificationId
    }
    if (displayOrder != undefined) {
      data.displayOrder = Number(displayOrder)
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    const files = this.dataService.parametersForBadgeUpdate(badges, data)
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.createActor().url,
      authenticate: true,
      data: data,
      files: files
    })
  }

  getEndpointsForActor(actorId: number) {
    return this.restService.get<Endpoint[]>({
      path: ROUTES.controllers.ConformanceService.getEndpointsForActor(actorId).url,
      authenticate: true,
      params: { edit: true } // The parameters are loaded for editing (with their translations).
    })
  }

  createEndpoint(name: string, description: string|undefined, actor: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.createEndpoint().url,
      authenticate: true,
      data: {
        name: name,
        description: description,
        actor_id: actor
      }
    })
  }

  getEndpoints(endpointIds: number[]) {
    const params: any = { edit: true } // The parameters are loaded for editing (with their translations).
    if (endpointIds != undefined) params["ids"] = endpointIds.join(",")
    return this.restService.get<Endpoint[]>({
      path: ROUTES.controllers.ConformanceService.getEndpoints().url,
      authenticate: true,
      params: params
    })
  }

  createParameter(name: string, testKey: string, description: string|undefined, use: string, kind: string, adminOnly: boolean, notForTests: boolean, hidden: boolean, allowedValues: string|undefined, dependsOn: string|undefined, dependsOnValue: string|undefined, defaultValue: string|undefined, endpointId: number|undefined, actorId: number, translations?: DataTranslations) {
    const data:any = {
      name: name,
      test_key: testKey,
      description: description,
      use: use,
      kind: kind,
      admin_only: adminOnly,
      not_for_tests: notForTests,
      hidden: hidden,
      allowedValues: allowedValues,
      dependsOn: dependsOn,
      dependsOnValue: dependsOnValue,
      defaultValue: defaultValue,
      actor_id: actorId
    }
    if (endpointId) {
      data.endpoint_id = endpointId
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    return this.restService.post<{endpoint: number}>({
      path: ROUTES.controllers.ConformanceService.createParameter().url,
      authenticate: true,
      data: data
    })
  }

  exportDomain(domainId: number, settings: ExportSettings) {
    let path
    if (settings.themes) {
      path = ROUTES.controllers.RepositoryService.exportDomainAndSettings(domainId).url
    } else {
      path = ROUTES.controllers.RepositoryService.exportDomain(domainId).url
    }
    return this.jobService.postJob<ArrayBuffer>({
      path: path,
      data: {
        values: JSON.stringify(settings)
      },
      authenticate: true
    }, JobService.DATA_EXPORT_JOB)
  }

  exportDeletions(settings: ExportSettings) {
    return this.jobService.postJob<ArrayBuffer>({
      path: ROUTES.controllers.RepositoryService.exportDeletions().url,
      data: {
        values: JSON.stringify(settings)
      },
      authenticate: true
    }, JobService.DATA_EXPORT_JOB)
  }

  uploadDomainExport(domainId: number, settings: ImportSettings, archiveData: FileData) {
    let pathToUse
    if (this.dataService.isSystemAdmin) {
      pathToUse = ROUTES.controllers.RepositoryService.uploadDomainExportTestBedAdmin(domainId).url
    } else {
      pathToUse = ROUTES.controllers.RepositoryService.uploadDomainExportCommunityAdmin(domainId).url
    }
    return this.jobService.postJob<ImportPreview|ErrorDescription>({
      path: pathToUse,
      files: [{param: 'file', data: archiveData.file!}],
      data: {
        settings: JSON.stringify(settings)
      },
      authenticate: true
    }, JobService.IMPORT_PREVIEW_JOB)
  }

  uploadDeletionsExport(settings: ImportSettings, archiveData: FileData) {
    return this.jobService.postJob<ImportPreview|ErrorDescription>({
      path: ROUTES.controllers.RepositoryService.uploadDeletionsExport().url,
      files: [{param: 'file', data: archiveData.file!}],
      data: {
        settings: JSON.stringify(settings)
      },
      authenticate: true
    }, JobService.IMPORT_PREVIEW_JOB)
  }

  cancelDeletionsImport(pendingImportId: string) {
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.cancelDeletionsImport().url,
      data: {
        pending_id: pendingImportId
      },
      authenticate: true
    })
  }

  cancelDomainImport(domainId: number, pendingImportId: string) {
    return this.restService.post<void>({
      path: ROUTES.controllers.RepositoryService.cancelDomainImport(domainId).url,
      data: {
        pending_id: pendingImportId
      },
      authenticate: true
    })
  }

  confirmDomainImport(domainId: number, pendingImportId: string, settings: ImportSettings, items: ImportItem[]) {
    let path: string
    if (this.dataService.isCommunityAdmin) {
      path = ROUTES.controllers.RepositoryService.confirmDomainImportCommunityAdmin(domainId).url
    } else {
      path = ROUTES.controllers.RepositoryService.confirmDomainImportTestBedAdmin(domainId).url
    }
    return this.jobService.postJob<void>({
      path: path,
      data: {
        settings: JSON.stringify(settings),
        pending_id: pendingImportId,
        items: JSON.stringify(items)
      },
      authenticate: true
    }, JobService.IMPORT_JOB)
  }

  confirmDeletionsImport(pendingImportId: string, settings: ImportSettings, items: ImportItem[]) {
    return this.jobService.postJob<void>({
      path: ROUTES.controllers.RepositoryService.confirmDeletionsImport().url,
      data: {
        settings: JSON.stringify(settings),
        pending_id: pendingImportId,
        items: JSON.stringify(items)
      },
      authenticate: true
    }, JobService.IMPORT_JOB)
  }

  getStatementParameterValues(actorId: number, systemId: number) {
    return this.restService.get<EndpointParameter[]>({
      path: ROUTES.controllers.ConformanceService.getStatementParameterValues().url,
      authenticate: true,
      params: {
        actor_id: actorId,
        system_id: systemId
      }
    })
  }

  checkConfigurations(actorId: number, systemId: number) {
    return this.restService.get<SystemConfigurationEndpoint[]>({
      path: ROUTES.controllers.ConformanceService.checkConfigurations().url,
      authenticate: true,
      params: {
        actor_id: actorId,
        system_id: systemId
      }
    })
  }

  getTestCaseDocumentation(id: number) {
    return this.restService.get<string>({
      path: ROUTES.controllers.ConformanceService.getTestCaseDocumentation(id).url,
      authenticate: true,
      text: true
    })
  }

  getTestSuiteDocumentation(id: number) {
    return this.restService.get<string>({
      path: ROUTES.controllers.ConformanceService.getTestSuiteDocumentation(id).url,
      authenticate: true,
      text: true
    })
  }

  getTestSuiteTestCaseForExecution(testCaseId: number) {
    return this.restService.get<TestCase>({
      path: ROUTES.controllers.ConformanceService.getTestSuiteTestCaseForExecution(testCaseId).url,
      authenticate: true
    })
  }

  getStatementParametersOfCommunity(communityId: number) {
    return this.restService.get<StatementParameterMinimal[]>({
      path: ROUTES.controllers.ConformanceService.getStatementParametersOfCommunity(communityId).url,
      authenticate: true
    })
  }

  linkSharedTestSuite(testSuiteId: number, specificationIds: number[]) {
    const data: any = {
      test_suite_id: testSuiteId
    }
    if (specificationIds.length > 0) {
      data["specification_ids"] = specificationIds.join(',')
    }
    return this.restService.post<TestSuiteUploadResult>({
      path: ROUTES.controllers.ConformanceService.linkSharedTestSuite().url,
      authenticate: true,
      data: data
    })
  }

  confirmLinkSharedTestSuite(testSuiteId: number, specificationIds: number[], specificationActions?: PendingTestSuiteUploadChoice[]) {
    const data: any = {
      test_suite_id: testSuiteId
    }
    if (specificationIds.length > 0) {
      data["specification_ids"] = specificationIds.join(',')
    }
    if (specificationActions != undefined) {
      data.actions = JSON.stringify(specificationActions)
    }
    return this.restService.post<TestSuiteUploadResult>({
      path: ROUTES.controllers.ConformanceService.confirmLinkSharedTestSuite().url,
      authenticate: true,
      data: data
    })
  }

  unlinkSharedTestSuite(testSuiteId: number, specificationIds: number[]) {
    const data: any = {
      test_suite_id: testSuiteId
    }
    if (specificationIds.length > 0) {
      data["specification_ids"] = specificationIds.join(',')
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.unlinkSharedTestSuite().url,
      authenticate: true,
      data: data
    })
  }

  private payloadFromCreateStatementSearchCriteria(domainId: number|undefined, searchCriteria: CreateStatementSearchCriteria) {
    let data: any = {}
    if (domainId != undefined) data.domain_id = domainId
    if (searchCriteria.filterText != undefined) data.filter = searchCriteria.filterText
    data.selected = searchCriteria.selected
    data.unselected = searchCriteria.unselected
    if (searchCriteria.selectedIds) data.ids = searchCriteria.selectedIds.join(",")
    return data
  }

  getAvailableConformanceStatementIds(domainId: number|undefined, systemId: number, searchCriteria: CreateStatementSearchCriteria) {
    return this.restService.post<number[]>({
      path: ROUTES.controllers.ConformanceService.getAvailableConformanceStatementIds(systemId).url,
      authenticate: true,
      data: this.payloadFromCreateStatementSearchCriteria(domainId, searchCriteria)
    })
  }

  getAvailableConformanceStatements(domainId: number|undefined, systemId: number, searchCriteria: CreateStatementSearchCriteria, page: number|undefined, limit: number|undefined) {
    let params: any = {}
    if (page != undefined) params.page = page
    if (limit != undefined) params.limit = limit
    return this.restService.post<CreateConformanceStatementSearchResult>({
      path: ROUTES.controllers.ConformanceService.getAvailableConformanceStatements(systemId).url,
      authenticate: true,
      data: this.payloadFromCreateStatementSearchCriteria(domainId, searchCriteria),
      params: params
    })
  }

  createConformanceSnapshot(communityId: number, label: string, publicLabel: string|undefined, isPublic: boolean, translations?: DataTranslations) {
    const data: any = {
      label: label,
      public: isPublic,
      community_id: communityId
    }
    if (publicLabel != undefined) {
      data.publicLabel = publicLabel
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    return this.jobService.postJob<void>({
      path: ROUTES.controllers.ConformanceService.createConformanceSnapshot().url,
      authenticate: true,
      data: data
    }, JobService.ADMIN_ACTION_JSON_JOB)
  }

  getConformanceSnapshots(communityId: number, withApiKeys?: boolean) {
    return this.restService.get<ConformanceSnapshotList>({
      path: ROUTES.controllers.ConformanceService.getConformanceSnapshots().url,
      authenticate: true,
      params: {
        community_id: communityId,
        public: !this.dataService.isSystemAdmin && !this.dataService.isCommunityAdmin,
        keys: withApiKeys == true
      }
    })
  }

  getConformanceSnapshot(snapshotId: number) {
    return this.restService.get<ConformanceSnapshot>({
      path: ROUTES.controllers.ConformanceService.getConformanceSnapshot(snapshotId).url,
      authenticate: true,
      params: {
        public: !this.dataService.isSystemAdmin && !this.dataService.isCommunityAdmin
      }
    })
  }

  setLatestConformanceStatusLabel(communityId: number, label: string|undefined, translations?: DataTranslations) {
    const data: any = {}
    if (label != undefined) {
      data.label = label
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.setLatestConformanceStatusLabel(communityId).url,
      authenticate: true,
      data: data
    })
  }

  editConformanceSnapshot(snapshotId: number, label: string, publicLabel: string|undefined, isPublic: boolean, translations?: DataTranslations) {
    const data: any = {
      label: label,
      public: isPublic
    }
    if (publicLabel != undefined) {
      data.publicLabel = publicLabel
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.ConformanceService.editConformanceSnapshot(snapshotId).url,
      authenticate: true,
      data: data
    })
  }

  deleteConformanceSnapshot(snapshotId: number) {
    return this.jobService.deleteJob<void>({
      path: ROUTES.controllers.ConformanceService.deleteConformanceSnapshot(snapshotId).url,
      authenticate: true
    }, JobService.ADMIN_ACTION_JOB)
  }

  getBadgeForStatus(specificationId: number, actorId: number|undefined, status: string, forReport?: boolean) {
    let params: any
    if (forReport != undefined) {
      params = {
        report: forReport
      }
    }
    let path: string
    if (actorId == undefined) {
      path = ROUTES.controllers.SpecificationService.getBadgeForStatus(specificationId, status).url
    } else {
      path = ROUTES.controllers.ActorService.getBadgeForStatus(specificationId, actorId, status).url
    }
    return this.restService.get<HttpResponse<ArrayBuffer>>({
      path: path,
      params: params,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  conformanceBadgeUrl(systemId: number, actorId: number, snapshotId?: number) {
    let params: any = undefined
    if (snapshotId != undefined) {
      params = {
        snapshot: snapshotId
      }
    }
    return this.restService.get<string|undefined>({
      path: ROUTES.controllers.ConformanceService.conformanceBadgeUrl(systemId, actorId).url,
      params: params,
      authenticate: true,
      text: true
    })
  }

  copyBadgeURL(systemId: number, actorId: number,snapshotId: number|undefined): Observable<any> {
    const obs$ = this.conformanceBadgeUrl(systemId, actorId, snapshotId).pipe(
      tap((data) => {
        if (data) {
          if (data.startsWith('/')) {
            // Relative URL.
            let prefix = window.location.origin
            if (prefix.endsWith('/')) {
              prefix = prefix.substring(0, prefix.length - 1)
            }
            data = prefix + data
          }
          this.dataService.copyToClipboard(data).subscribe(() => {
            this.popupService.success(this.i18n.t('service.conformance.badgeUrlCopied'))
          })
        }
      }),
      share()
    )
    obs$.subscribe()
    return obs$
  }

  replaceBadgePlaceholdersInCertificateMessage(message: string) {
    // Find placeholders.
    const placeholders: BadgePlaceholderInfo[] = []
    const matches = message.match(Constants.BADGE_PLACEHOLDER_REGEX)
    if (matches) {
      matches.forEach((match) => {
        // $com.gitb.placeholder.BadgeUrl{RESULT|SYSTEM|SPECIFICATION|ACTOR|SNAPSHOT}
        const openBracket = match.indexOf("{")
        const closeBracket = match.indexOf("}", openBracket)
        const parts = match.substring(openBracket+1, closeBracket).split("|")
        const placeholder: BadgePlaceholderInfo = {
          placeholder: match,
          status: parts[0],
          systemId: Number.parseInt(parts[1]),
          specificationId: Number.parseInt(parts[2]),
          actorId: Number.parseInt(parts[3])
        }
        if (parts[4] != "0") {
          placeholder.snapshotId = Number.parseInt(parts[4])
        }
        placeholders.push(placeholder)
      })
    }
    // Replace with images.
    for (let placeholder of placeholders) {
      let imageUrl: string
      if (placeholder.snapshotId == undefined) {
        imageUrl = ROUTES.controllers.ConformanceService.conformanceBadgeReportPreview(placeholder.status, placeholder.systemId, placeholder.specificationId, placeholder.actorId).url
      } else {
        imageUrl = ROUTES.controllers.ConformanceService.conformanceBadgeReportPreviewForSnapshot(placeholder.status, placeholder.systemId, placeholder.specificationId, placeholder.actorId, placeholder.snapshotId).url
      }
      message = message.split(placeholder.placeholder).join(this.dataService.completePath(imageUrl))
    }
    return message
  }

  conformanceBadgeByIds(systemId: number, actorId: number, snapshotId?: number, forReport?: boolean) {
    let params: any = undefined
    if (snapshotId != undefined || forReport != undefined) {
      params = {}
      if (snapshotId != undefined) params.snapshot = snapshotId
      if (forReport != undefined) params.report = forReport
    }
    return this.restService.get<HttpResponse<ArrayBuffer>>({
      path: ROUTES.controllers.ConformanceService.conformanceBadgeByIds(systemId, actorId).url,
      params: params,
      authenticate: true,
      arrayBuffer: true,
      httpResponse: true
    })
  }

  private toPayload(searchCriteria: ConformanceStatementSearchCriteria): any {
    const payload: any = {
      succeeded: searchCriteria.succeeded,
      failed: searchCriteria.failed,
      incomplete: searchCriteria.incomplete
    }
    if (searchCriteria.archived) {
      payload.archived = true
    }
    if (searchCriteria.filterText != undefined && searchCriteria.filterText.trim().length > 0) {
      payload.filter = searchCriteria.filterText
    }
    return payload
  }

  getConformanceStatementsForSystem(system: number, snapshotId: number|undefined, page: number|undefined, limit: number|undefined, searchCriteria: ConformanceStatementSearchCriteria) {
    const params = this.toPayload(searchCriteria)
    if (snapshotId != undefined) params.snapshot = snapshotId
    if (page != undefined) params.page = page
    if (limit != undefined) params.limit = limit
    return this.restService.get<ConformanceStatementSearchResult>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatementsForSystem(system).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceStatement(system: number, actor: number, snapshotId: number|undefined, page: number, limit: number) {
    let params: any = {}
    if (snapshotId != undefined) params.snapshot = snapshotId
    if (page != undefined) params.page = page
    if (limit != undefined) params.limit = limit
    return this.restService.get<ConformanceStatementWithResults>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatement(system, actor).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceStatementTestSuitesForFiltering(system: number, actor: number, snapshotId: number|undefined) {
    let params: any = undefined
    if (snapshotId != undefined) {
      params = {}
      params.snapshot = snapshotId
    }
    return this.restService.get<TestSuiteMinimalInfo[]>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatementTestSuitesForFiltering(system, actor).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceStatementTests(system: number, actor: number, snapshotId: number|undefined, searchCriteria: TestCaseSearchCriteria, page: number, limit: number) {
    let params: any = {
      succeeded: searchCriteria.succeeded,
      failed: searchCriteria.failed,
      incomplete: searchCriteria.incomplete,
      optional: searchCriteria.optional,
      disabled: searchCriteria.disabled,
      page: page,
      limit: limit
    }
    if (searchCriteria.testSuiteId != undefined) params.testSuite = searchCriteria.testSuiteId
    if (searchCriteria.testCaseFilterText != undefined) params.testCase = searchCriteria.testCaseFilterText
    if (searchCriteria.tagKeys != undefined) {
      params.tags = searchCriteria.tagKeys.join(',')
      params.untagged = searchCriteria.untagged ?? true
    }
    if (snapshotId != undefined) params.snapshot = snapshotId
    return this.restService.get<SearchResult<ConformanceStatus>>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatementTests(system, actor).url,
      authenticate: true,
      params: params
    })
  }

  getConformanceStatementTagsForFiltering(system: number, actor: number, snapshotId: number|undefined) {
    let params: any = undefined
    if (snapshotId != undefined) {
      params = {}
      params.snapshot = snapshotId
    }
    return this.restService.get<TestCaseTagsForFiltering>({
      path: ROUTES.controllers.ConformanceService.getConformanceStatementTagsForFiltering(system, actor).url,
      authenticate: true,
      params: params
    })
  }

  updateStatementConfiguration(systemId: number, actorId: number, organisationProperties: OrganisationParameter[]|undefined, systemProperties: SystemParameter[]|undefined, statementProperties: EndpointParameter[]|undefined) {
    const data: any = {
      system_id: systemId,
      actor_id: actorId
    }
    let files: FileParam[] = []
    if (organisationProperties != undefined) {
      const orgProps = this.dataService.customPropertiesForPost(organisationProperties, "org")
      data.org_params = orgProps.parameterJson
      files.push(...orgProps.files)
    }
    if (systemProperties != undefined) {
      const sysProps = this.dataService.customPropertiesForPost(systemProperties, "sys")
      data.sys_params = sysProps.parameterJson
      files.push(...sysProps.files)
    }
    if (statementProperties != undefined) {
      const stmProps = this.dataService.customPropertiesForPost(statementProperties, "stm")
      data.stm_params = stmProps.parameterJson
      files.push(...stmProps.files)
    }
    return this.restService.post<ErrorDescription|void>({
      path: ROUTES.controllers.ConformanceService.updateStatementConfiguration().url,
      data: data,
      files: files,
      authenticate: true
    })
  }

}
