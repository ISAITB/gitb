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
import {HttpResponse} from '@angular/common/http';
import {ConformanceCertificateModalComponent} from '../modals/conformance-certificate-modal/conformance-certificate-modal.component';
import {ConformanceStatementReportModalComponent} from '../modals/conformance-statement-report-modal/conformance-statement-report-modal.component';
import {ConformanceCertificateSettings} from '../types/conformance-certificate-settings';
import {ConformanceService} from './conformance.service';
import {map, mergeMap, Observable, of} from 'rxjs';
import {OverviewCertificateLevels} from '../types/overview-certificate-levels';
import {
  ConformanceOverviewCertificateModalComponent
} from '../modals/conformance-overview-certificate-modal/conformance-overview-certificate-modal.component';
import {ConformanceOverviewCertificateSettings} from '../types/conformance-overview-certificate-settings';
import {ReportService} from './report.service';
import {saveAs} from 'file-saver';
import {DataService} from './data.service';
import {Constants} from '../common/constants';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from '../common/utils';
import {currentLanguage} from './i18n.service';
import {LanguageService} from './language.service';
import {CommunityService} from './community.service';

export type OverviewReportLevel = 'all'|'domain'|'specification'|'group'

@Injectable({
  providedIn: 'root'
})
export class ReportSupportService {

  constructor(
    private readonly conformanceService: ConformanceService,
    private readonly modalService: NgbModal,
    private readonly reportService: ReportService,
    private readonly dataService: DataService,
    private readonly languageService: LanguageService,
    private readonly communityService: CommunityService
  ) {}

  private isAdministrator(): boolean {
    return this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin
  }

  /**
   * Whether the current user may download a certificate for a conformance statement or overview with the provided
   * status. Administrators always can, whereas other users can only if the community allows it and the status is
   * successful (or the community allows certificates for any status). Certificates may also need to be enabled for
   * the specific overview level (see overviewCertificateAvailable).
   */
  canDownloadCertificate(status: string|undefined): boolean {
    if (this.isAdministrator()) {
      return true
    }
    const community = this.dataService.community
    return community?.allowCertificateDownload == true && (community.allowCertificateDownloadAnyStatus == true || status == Constants.TEST_CASE_RESULT.SUCCESS)
  }

  /**
   * Whether the current user can download an overview certificate for the level and status (considering the user's
   * role and permissions, the status and the levels for which certificates are enabled in the community).
   */
  overviewCertificateAvailable(levels: OverviewCertificateLevels|undefined, level: OverviewReportLevel, status: string|undefined): boolean {
    return levels != undefined && levels[level] && this.canDownloadCertificate(status)
  }

  private saveReport(response: HttpResponse<ArrayBuffer>, contentType: string, fallbackFileName: string) {
    const blobData = new Blob([response.body as ArrayBuffer], {type: contentType})
    saveAs(blobData, Utils.fileNameFromContentDisposition(response, fallbackFileName))
  }

  /**
   * The languages in which a certificate can be generated for the community: the ones available to the community
   * (and all those of the Test Bed for the Test Bed's own statements).
   */
  private certificateLanguages(communityId: number): Observable<string[]> {
    if (communityId == Constants.DEFAULT_COMMUNITY_ID) {
      return of(this.languageService.languagesForCommunity(undefined))
    }
    const ownCommunity = this.dataService.community
    if (ownCommunity?.id == communityId) {
      return of(this.languageService.languagesForCommunity(ownCommunity))
    }
    return this.communityService.getCommunityById(communityId, false, false).pipe(
      map((community) => this.languageService.languagesForCommunity(community))
    )
  }

  /**
   * The language to select initially: the one of the user interface if it is among the available ones, otherwise the default.
   */
  private initialCertificateLanguage(languages: string[]): string {
    const uiLanguage = currentLanguage()
    return languages.includes(uiLanguage) ? uiLanguage : this.languageService.defaultLanguage
  }

  private showConformanceCertificateModal(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined, settings: ConformanceCertificateSettings|undefined, languages: string[], language: string) {
    this.dataService.setImplicitCommunity(communityId)
    const modal = this.modalService.open(ConformanceCertificateModalComponent, { size: 'xl' })
    const modalInstance = modal.componentInstance as ConformanceCertificateModalComponent
    modal.hidden.subscribe(() => {
      this.dataService.clearImplicitCommunity()
    })
    modalInstance.settings = settings
    modalInstance.communityId = communityId
    modalInstance.actorId = actorId
    modalInstance.systemId = systemId
    modalInstance.snapshotId = snapshotId
    modalInstance.languages = languages
    modalInstance.language = language
  }

  private showConformanceOverviewCertificateModal(communityId: number, systemId: number, identifier: number|undefined, reportLevel: OverviewReportLevel, snapshotId: number|undefined, settings: ConformanceOverviewCertificateSettings|undefined, message: string|undefined, languages: string[], language: string) {
    this.dataService.setImplicitCommunity(communityId)
    const modal = this.modalService.open(ConformanceOverviewCertificateModalComponent, { size: 'xl' })
    const modalInstance = modal.componentInstance as ConformanceOverviewCertificateModalComponent
    modal.hidden.subscribe(() => {
      this.dataService.clearImplicitCommunity()
    })
    modalInstance.settings = settings
    modalInstance.message = message
    modalInstance.communityId = communityId
    modalInstance.systemId = systemId
    modalInstance.identifier = identifier
    modalInstance.snapshotId = snapshotId
    modalInstance.reportLevel = reportLevel
    modalInstance.languages = languages
    modalInstance.language = language
  }

  private showConformanceStatementReportModal(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined, format: 'xml'|'pdf', testCaseCount: number|undefined) {
    this.dataService.setImplicitCommunity(communityId)
    const modal = this.modalService.open(ConformanceStatementReportModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as ConformanceStatementReportModalComponent
    modal.hidden.subscribe(() => {
      this.dataService.clearImplicitCommunity()
    })
    modalInstance.communityId = communityId
    modalInstance.actorId = actorId
    modalInstance.systemId = systemId
    modalInstance.snapshotId = snapshotId
    modalInstance.format = format
    modalInstance.testCaseCount = testCaseCount
  }

  /**
   * Generate a conformance statement report (PDF or XML) after selecting its type (with or without test case results).
   */
  handleConformanceStatementReport(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined, format: 'xml'|'pdf', testCaseCount: number|undefined): Observable<any> {
    this.showConformanceStatementReportModal(communityId, actorId, systemId, snapshotId, format, testCaseCount)
    return of(true)
  }

  /**
   * Generate a conformance statement certificate. Non-administrators get the certificate directly (in the language of
   * the user interface), whereas administrators can override the certificate's settings and language (unless there is
   * nothing to select).
   */
  handleConformanceStatementCertificate(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined): Observable<any> {
    if (!this.isAdministrator()) {
      return this.reportService.exportOwnConformanceCertificateReport(actorId, systemId, snapshotId).pipe(
        map((response) => {
          this.saveReport(response, 'application/pdf', 'conformance_certificate.pdf')
          return true
        })
      )
    }
    // Everything needed by the modal is loaded before opening it.
    return this.certificateLanguages(communityId).pipe(
      mergeMap((languages) => {
        const language = this.initialCertificateLanguage(languages)
        return this.reportService.loadReportSettings(communityId, Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE).pipe(
          mergeMap((reportSettings) => {
            // Don't present settings to override if we're using a custom generation service.
            const $settings = reportSettings.customPdfs ? of(undefined) : this.conformanceService.getConformanceCertificateSettingsWithResolvedMessage(communityId, systemId, actorId, snapshotId, language)
            return $settings.pipe(
              mergeMap((settings) => {
                if (settings == undefined && languages.length <= 1) {
                  // Nothing to select: generate the certificate directly.
                  return this.reportService.exportConformanceCertificate(communityId, actorId, systemId, undefined, snapshotId, language).pipe(
                    map((response) => {
                      this.saveReport(response, 'application/pdf', 'conformance_certificate.pdf')
                      return true
                    })
                  )
                } else {
                  this.showConformanceCertificateModal(communityId, actorId, systemId, snapshotId, settings, languages, language)
                  return of(true)
                }
              })
            )
          })
        )
      })
    )
  }

  private overviewIds(reportLevel: OverviewReportLevel, identifier: number|undefined) {
    return {
      domainId: reportLevel == 'domain' ? identifier : undefined,
      groupId: reportLevel == 'group' ? identifier : undefined,
      specId: reportLevel == 'specification' ? identifier : undefined
    }
  }

  /**
   * Generate a conformance overview report (PDF or XML) directly.
   */
  handleConformanceOverviewReport(communityId: number, systemId: number, identifier: number|undefined, reportLevel: OverviewReportLevel, snapshotId: number|undefined, format: 'xml'|'pdf'): Observable<any> {
    const ids = this.overviewIds(reportLevel, identifier)
    if (format == 'xml') {
      let observable: Observable<HttpResponse<ArrayBuffer>>
      if (this.isAdministrator()) {
        observable = this.reportService.exportConformanceOverviewReportInXML(communityId, systemId, ids.domainId, ids.groupId, ids.specId, snapshotId)
      } else {
        observable = this.reportService.exportOwnConformanceOverviewReportInXML(systemId, ids.domainId, ids.groupId, ids.specId, snapshotId)
      }
      return observable.pipe(
        map((response) => {
          this.saveReport(response, 'application/xml', 'conformance_overview_report.xml')
          return true
        })
      )
    } else {
      return this.reportService.exportConformanceOverviewReport(systemId, ids.domainId, ids.groupId, ids.specId, snapshotId).pipe(
        map((response) => {
          this.saveReport(response, 'application/pdf', 'conformance_overview_report.pdf')
          return true
        })
      )
    }
  }

  /**
   * Generate a conformance overview certificate. Non-administrators get the certificate directly (in the language of
   * the user interface), whereas administrators can override the certificate's settings and language (unless there is
   * nothing to select).
   */
  handleConformanceOverviewCertificate(communityId: number, systemId: number, identifier: number|undefined, reportLevel: OverviewReportLevel, snapshotId: number|undefined): Observable<any> {
    const ids = this.overviewIds(reportLevel, identifier)
    if (!this.isAdministrator()) {
      return this.reportService.exportOwnConformanceOverviewCertificateReport(systemId, ids.domainId, ids.groupId, ids.specId, snapshotId).pipe(
        map((response) => {
          this.saveReport(response, 'application/pdf', 'conformance_overview_certificate.pdf')
          return true
        })
      )
    }
    // Everything needed by the modal is loaded before opening it.
    return this.certificateLanguages(communityId).pipe(
      mergeMap((languages) => {
        const language = this.initialCertificateLanguage(languages)
        return this.reportService.loadReportSettings(communityId, Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE).pipe(
          mergeMap((reportSettings) => {
            // Don't present settings to override if we're using a custom generation service.
            const $settings = reportSettings.customPdfs ? of(undefined) : this.conformanceService.getConformanceOverviewCertificateSettingsWithResolvedMessage(communityId, systemId, reportLevel, identifier, snapshotId, language)
            return $settings.pipe(
              mergeMap((settingsWithMessage) => {
                if (settingsWithMessage == undefined && languages.length <= 1) {
                  // Nothing to select: generate the certificate directly.
                  return this.reportService.exportConformanceOverviewCertificate(communityId, systemId, ids.domainId, ids.groupId, ids.specId, undefined, snapshotId, language).pipe(
                    map((response) => {
                      this.saveReport(response, 'application/pdf', 'conformance_overview_certificate.pdf')
                      return true
                    })
                  )
                } else {
                  this.showConformanceOverviewCertificateModal(communityId, systemId, identifier, reportLevel, snapshotId, settingsWithMessage?.settings, settingsWithMessage?.message, languages, language)
                  return of(true)
                }
              })
            )
          })
        )
      })
    )
  }

}
