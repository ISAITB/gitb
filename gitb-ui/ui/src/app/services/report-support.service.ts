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
import {ConformanceCertificateSettings} from '../types/conformance-certificate-settings';
import {ConformanceService} from './conformance.service';
import {forkJoin, mergeMap, Observable, of} from 'rxjs';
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

@Injectable({
  providedIn: 'root'
})
export class ReportSupportService {

  constructor(
    private readonly conformanceService: ConformanceService,
    private readonly modalService: NgbModal,
    private readonly reportService: ReportService,
    private readonly dataService: DataService
  ) {}

  private showConformanceOverviewModal(communityId: number, systemId: number, identifier: number|undefined, reportLevel: 'all'|'domain'|'specification'|'group', snapshotId: number|undefined, settings: ConformanceOverviewCertificateSettings|undefined) {
    this.dataService.setImplicitCommunity(communityId)
    const modal = this.modalService.open(ConformanceOverviewCertificateModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as ConformanceOverviewCertificateModalComponent
    modal.hidden.subscribe(() => {
      this.dataService.clearImplicitCommunity()
    })
    modalInstance.settings = settings
    modalInstance.communityId = communityId
    modalInstance.systemId = systemId
    modalInstance.identifier = identifier
    modalInstance.snapshotId = snapshotId
    modalInstance.reportLevel = reportLevel
  }

  private showConformanceStatementModal(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined, format: 'xml'|'pdf', settings: ConformanceCertificateSettings|undefined, certificateEnabled: boolean, testCaseCount: number|undefined) {
    this.dataService.setImplicitCommunity(communityId)
    const modal = this.modalService.open(ConformanceCertificateModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as ConformanceCertificateModalComponent
    modal.hidden.subscribe(() => {
      this.dataService.clearImplicitCommunity()
    })
    modalInstance.settings = settings
    modalInstance.communityId = communityId
    modalInstance.actorId = actorId
    modalInstance.systemId = systemId
    modalInstance.snapshotId = snapshotId
    modalInstance.format = format
    modalInstance.certificateEnabled = certificateEnabled
    modalInstance.testCaseCount = testCaseCount
  }

  handleConformanceStatementReport(communityId: number, actorId: number, systemId: number, snapshotId: number|undefined, format: 'xml'|'pdf', certificateEnabled: boolean, testCaseCount: number|undefined): Observable<any> {
    if (format == 'xml') {
      this.showConformanceStatementModal(communityId, actorId, systemId, snapshotId, 'xml', undefined, false, testCaseCount)
      return of(true)
    } else {
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        const $reportSettings = this.reportService.loadReportSettings(communityId, Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE)
        const $certificateSettings = this.conformanceService.getConformanceCertificateSettings(communityId, false, currentLanguage())
        return forkJoin([$reportSettings, $certificateSettings]).pipe(
          mergeMap((data) => {
            let certificateSettingsToUse = data[1]
            if (data[0].customPdfs) {
              // Don't present settings to override as we're using a custom generation service.
              certificateSettingsToUse = undefined
            }
            this.showConformanceStatementModal(communityId, actorId, systemId, snapshotId, 'pdf', certificateSettingsToUse, true, testCaseCount)
            return of(true)
          })
        )
      } else {
        this.showConformanceStatementModal(communityId, actorId, systemId, snapshotId, 'pdf', undefined, certificateEnabled, testCaseCount)
        return of(true)
      }
    }
  }

  handleConformanceOverviewReport(communityId: number, systemId: number, identifier: number|undefined, reportLevel: 'all'|'domain'|'specification'|'group', snapshotId: number|undefined, format: 'xml'|'pdf', status: string): Observable<any> {
    let domainId: number|undefined
    let groupId: number|undefined
    let specId: number|undefined
    if (reportLevel == 'domain') domainId = identifier
    if (reportLevel == 'group') groupId = identifier
    if (reportLevel == 'specification') specId = identifier
    if (format == 'xml') {
      let observable: Observable<HttpResponse<ArrayBuffer>>
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        observable = this.reportService.exportConformanceOverviewReportInXML(communityId, systemId, domainId, groupId, specId, snapshotId)
      } else {
        observable = this.reportService.exportOwnConformanceOverviewReportInXML(systemId, domainId, groupId, specId, snapshotId)
      }
      return observable.pipe(
          mergeMap((response) => {
            const blobData = new Blob([response.body as ArrayBuffer], {type: "application/xml"})
            saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_overview_report.xml"))
            return of(true)
          })
        )
    } else {
      if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
        // Get the overview certificate settings for the admin to verify before producing a certificate (if that choice is selected)
        const $reportSettings = this.reportService.loadReportSettings(communityId, Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE)
        const $certificateSettings = this.conformanceService.getConformanceOverviewCertificateSettingsWithApplicableMessage(communityId, reportLevel, identifier, snapshotId, currentLanguage())
        return forkJoin([$reportSettings, $certificateSettings])
          .pipe(
            mergeMap((data) => {
              if (data[1]) {
                if ((reportLevel == 'all' && data[1].enableAllLevel) ||
                  (reportLevel == 'domain' && data[1].enableDomainLevel) ||
                  (reportLevel == 'group' && data[1].enableGroupLevel) ||
                  (reportLevel == 'specification' && data[1].enableSpecificationLevel)) {
                    let certificateSettingsToUse: ConformanceOverviewCertificateSettings|undefined = data[1]
                    if (data[0].customPdfs) {
                      // Don't present settings to override as we're using a custom generation service.
                      certificateSettingsToUse = undefined
                    }
                    // This can either be a report or a certificate
                    this.showConformanceOverviewModal(communityId, systemId, identifier, reportLevel, snapshotId, certificateSettingsToUse)
                    return of(true)
                } else {
                  // This can only be a report as the certificate settings don't foresee support for the requested reporting level
                  return this.reportService.exportConformanceOverviewReport(systemId, domainId, groupId, specId, snapshotId)
                    .pipe(mergeMap((response) => {
                      const blobData = new Blob([response.body as ArrayBuffer], {type: "application/pdf"})
                      saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_overview_report.pdf"))
                      return of(true)
                    }))
                }
              } else {
                return of(true)
              }
            })
          )
      } else {
        const certificateEnabled = status == Constants.TEST_CASE_RESULT.SUCCESS && this.dataService.community?.allowCertificateDownload == true
        if (certificateEnabled) {
          return this.conformanceService.conformanceOverviewCertificateEnabled(communityId, reportLevel)
          .pipe(
            mergeMap((result) => {
              if (result.exists) {
                // This can either be a report or a certificate
                this.showConformanceOverviewModal(communityId, systemId, identifier, reportLevel, snapshotId, undefined)
                return of(true)
              } else {
                // This is a report
                return this.reportService.exportConformanceOverviewReport(systemId, domainId, groupId, specId, snapshotId)
                  .pipe(mergeMap((response) => {
                    const blobData = new Blob([response.body as ArrayBuffer], {type: "application/pdf"})
                    saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_overview_report.pdf"))
                    return of(true)
                  }))
              }
            })
          )
        } else {
          // This is a report
          return this.reportService.exportConformanceOverviewReport(systemId, domainId, groupId, specId, snapshotId)
            .pipe(mergeMap((response) => {
              const blobData = new Blob([response.body as ArrayBuffer], {type: "application/pdf"})
              saveAs(blobData, Utils.fileNameFromContentDisposition(response, "conformance_overview_report.pdf"))
              return of(true)
            }))
        }
      }
    }
  }

}
