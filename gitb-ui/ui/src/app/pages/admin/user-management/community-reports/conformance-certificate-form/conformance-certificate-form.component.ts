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

import {Component, EventEmitter, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {PlaceholderInfo} from 'src/app/components/placeholder-selector/placeholder-info';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConformanceCertificateSettings} from 'src/app/types/conformance-certificate-settings';
import {DataTranslations} from 'src/app/types/data-translations';
import {map, Observable, of, share} from 'rxjs';
import {BaseCertificateSettingsFormComponent} from '../base-certificate-settings-form.component';
import {ReportService} from 'src/app/services/report.service';
import {HttpResponse} from '@angular/common/http';
import {ErrorService} from 'src/app/services/error.service';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-conformance-certificate-form',
    templateUrl: './conformance-certificate-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceCertificateFormComponent extends BaseCertificateSettingsFormComponent<ConformanceCertificateSettings> {

  placeholders: PlaceholderInfo[] = []
  updatePending = false
  exportPending = false
  domainId?: number
  domainChangedEmitter = new EventEmitter<number>()

  constructor(
    reportService: ReportService,
    conformanceService: ConformanceService,
    modalService: NgbModal,
    popupService: PopupService,
    public readonly dataService: DataService,
    errorService: ErrorService
  ) { super(conformanceService, modalService, popupService, reportService, errorService) }

  getPlaceholders(): PlaceholderInfo[] {
    return [
      { key: Constants.PLACEHOLDER__DOMAIN, value: this.i18n.t('placeholders.domainName') },
      { key: Constants.PLACEHOLDER__SPECIFICATION, value: this.i18n.t('placeholders.specificationName') },
      { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP, value: this.i18n.t('placeholders.specificationGroupName') },
      { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP_OPTION, value: this.i18n.t('placeholders.specificationInGroupName') },
      { key: Constants.PLACEHOLDER__ACTOR, value: this.i18n.t('placeholders.actorNameStatement') },
      { key: Constants.PLACEHOLDER__ORGANISATION, value: this.i18n.t('placeholders.organisationName') },
      { key: Constants.PLACEHOLDER__SYSTEM, value: this.i18n.t('placeholders.systemName') },
      { key: Constants.PLACEHOLDER__SNAPSHOT, value: this.i18n.t('placeholders.snapshot') },
      { key: Constants.PLACEHOLDER__BADGE, value: this.i18n.t('placeholders.badge')},
      { key: Constants.PLACEHOLDER__BADGE+'{width}', value: this.i18n.t('placeholders.badgeWidth'), select: () => Constants.PLACEHOLDER__BADGE+'{100}' },
      { key: Constants.PLACEHOLDER__REPORT_DATE+'{format}', value: this.i18n.t('placeholders.reportDate'), select: () => Constants.PLACEHOLDER__REPORT_DATE+'{dd/MM/yyyy}' },
      { key: Constants.PLACEHOLDER__LAST_UPDATE_DATE+'{format}', value: this.i18n.t('placeholders.lastUpdateDate'), select: () => Constants.PLACEHOLDER__LAST_UPDATE_DATE+'{dd/MM/yyyy}' },
      { key: Constants.PLACEHOLDER__PAGE_BREAK, value: this.i18n.t('placeholders.pageBreak') }
    ]
  }

  loadAdditionalData(): Observable<any> {
    if (this.dataService.isCommunityAdmin && this.dataService.community!.domainId != undefined) {
      this.domainId = this.dataService.community!.domainId
      this.domainChangedEmitter.emit(this.domainId)
      return of(true)
    } else {
      return this.conformanceService.getCommunityDomain(this.communityId)
      .pipe(
        map((data) => {
          this.domainId = data?.id
          this.domainChangedEmitter.emit(this.domainId)
        }), share()
      )
    }
  }

  getSettings(): Observable<ConformanceCertificateSettings|undefined> {
    return this.conformanceService.getConformanceCertificateSettings(this.communityId, true)
  }

  prepareSettingsForUse(): ConformanceCertificateSettings {
    const settingsToUse: ConformanceCertificateSettings = {
      title: this.settings!.title,
      translations: this.preparedTranslations(),
      includeTitle: this.settings!.includeTitle == true,
      includeDetails: this.settings!.includeDetails == true,
      includeMessage: this.settings!.includeMessage == true,
      includePageNumbers: this.settings!.includePageNumbers == true,
      includeSignature: this.settings!.includeSignature == true,
      includeTestCases: this.settings!.includeTestCases == true,
      includeTestDetails: this.settings!.includeTestDetails == true,
      includeTestStatus: this.settings!.includeTestStatus == true,
      includeOptionalTests: this.settings!.includeOptionalTests == true,
      community: this.communityId
    }
    if (this.settings!.includeMessage) {
      settingsToUse.message = this.settings!.message
    }
    return settingsToUse
  }

  /** The translations to send: those of the message only count if the message is included. */
  private preparedTranslations(): DataTranslations|undefined {
    const translations = this.settings!.translations
    if (translations && !this.settings!.includeMessage) {
      const { message, ...withoutMessage } = translations
      return withoutMessage
    }
    return translations
  }

  exportDemoReport(): Observable<HttpResponse<ArrayBuffer>> {
    return this.reportService.exportDemoConformanceCertificateReport(this.communityId, this.reportSettings!, this.prepareSettingsForUse(), this.uploadedStylesheet)
  }

  updateSettings(): Observable<any> {
    return this.reportService.updateConformanceCertificateSettings(this.communityId, this.reportSettings!, this.prepareSettingsForUse(), this.uploadedStylesheet)
  }

  getReportType(): number {
    return Constants.REPORT_TYPE.CONFORMANCE_STATEMENT_CERTIFICATE
  }

}
