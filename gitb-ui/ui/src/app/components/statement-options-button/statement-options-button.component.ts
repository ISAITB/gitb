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

import {inject, Component, EventEmitter, Input, Output, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {map, Observable, of} from 'rxjs';
import {CheckboxOption} from '../checkbox-option-panel/checkbox-option';
import {ConformanceService} from '../../services/conformance.service';
import {DataService} from '../../services/data.service';
import {CheckboxOptionState} from '../checkbox-option-panel/checkbox-option-state';
import {PreviewBadgeModalComponent} from '../../modals/preview-badge-modal/preview-badge-modal.component';
import {ConformanceIds} from '../../types/conformance-ids';
import {RoutingService} from '../../services/routing.service';
import {StatementOptionsButtonApi} from './statement-options-button-api';
import {CheckBoxOptionPanelComponentApi} from '../checkbox-option-panel/check-box-option-panel-component-api';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Constants} from '../../common/constants';
import {NavigationTarget} from '../../types/navigation-target';
import {Utils} from '../../common/utils';
import {I18nService} from '../../services/i18n.service';
import {ReportSupportService} from '../../services/report-support.service';

@Component({
  selector: 'app-statement-options-button',
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './statement-options-button.component.html'
})
export class StatementOptionsButtonComponent<T extends ConformanceIds> implements StatementOptionsButtonApi<T> {
  private readonly i18n = inject(I18nService)

  @Input() item!: T
  @Input() organisationId?: number
  @Input() communityId?: number
  @Input() snapshotId?: number
  @Input() pending?: boolean
  @Input() inTable? = false
  /** The overall status of the statement (used to determine whether a certificate can be downloaded). */
  @Input() status?: string
  @Output() opening = new EventEmitter<T>()
  @Output() export = new EventEmitter<{ item: T, format: 'xml'|'pdf'|'certificate' }>()

  @ViewChild('optionButton') optionButton?: CheckBoxOptionPanelComponentApi

  protected static EXPORT_XML = '0'
  protected static EXPORT_PDF = '1'
  protected static VIEW_COMMUNITY = '2'
  protected static VIEW_ORGANISATION = '3'
  protected static VIEW_SYSTEM = '4'
  protected static VIEW_SPECIFICATION = '5'
  protected static VIEW_ACTOR = '6'
  protected static VIEW_DOMAIN = '7'
  protected static PREVIEW_BADGE = '8'
  protected static COPY_BADGE_URL = '9'
  protected static EXPORT_CERTIFICATE = '10'

  showBadgeOptions?: boolean

  constructor(
    private readonly conformanceService: ConformanceService,
    private readonly dataService: DataService,
    private readonly modalService: NgbModal,
    private readonly routingService: RoutingService,
    private readonly reportSupportService: ReportSupportService
  ) {}

  optionsOpening() {
    this.opening.emit(this.item)
  }

  close(source?: T): void {
    if ((source == undefined || (this.item.systemId != source.systemId || this.item.actorId != source.actorId)) && this.optionButton) {
      this.optionButton.close()
    }
  }

  documentEscape(): void {
    this.optionButton?.documentEscape()
  }

  documentClick(event: Event): void {
    this.optionButton?.documentClick(event)
  }

  loadAvailableOptionsFactory() {
    return this.loadAvailableOptions.bind(this)
  }

  loadAvailableOptions(): Observable<CheckboxOption[][]> {
    let showBadgeOptions$: Observable<boolean>
    if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
      if (this.showBadgeOptions != undefined) {
        showBadgeOptions$ = of(this.showBadgeOptions)
      } else if (this.item.specificationId != undefined && this.item.actorId != undefined) {
        showBadgeOptions$ = this.conformanceService.getConformanceBadgeStatus(this.item.specificationId, this.item.actorId, this.snapshotId)
      } else {
        showBadgeOptions$ = of(false)
      }
    } else {
      showBadgeOptions$ = of(false)
    }
    return showBadgeOptions$.pipe(
      map((showBadgeOptions) => {
        this.showBadgeOptions = showBadgeOptions
        const optionState: CheckboxOption[][] = []
        const reportOptions: CheckboxOption[] = []
        reportOptions.push({key: StatementOptionsButtonComponent.EXPORT_PDF, label: this.i18n.t('common.button.downloadReport'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_PDF});
        if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.community?.allowXmlReports === true) {
          reportOptions.push({key: StatementOptionsButtonComponent.EXPORT_XML, label: this.i18n.t('common.button.downloadReportXml'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_XML});
        }
        if (this.reportSupportService.canDownloadCertificate(this.status)) {
          reportOptions.push({key: StatementOptionsButtonComponent.EXPORT_CERTIFICATE, label: this.i18n.t('statements.detail.downloadCertificate'), default: true, iconClass: Constants.BUTTON_ICON.CONFORMANCE_CERTIFICATE});
        }
        optionState.push(reportOptions)
        const viewOptions: CheckboxOption[] = []
        if (this.item.systemId != undefined && this.item.systemId >= 0) {
          viewOptions.push({key: StatementOptionsButtonComponent.VIEW_SYSTEM, label: this.i18n.t('common.button.viewSystem'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.systemTarget()})
        }
        if (this.organisationId != undefined && this.organisationId >= 0) {
          viewOptions.push({key: StatementOptionsButtonComponent.VIEW_ORGANISATION, label: this.i18n.t('common.button.viewOrganisation'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.organisationTarget()})
        }
        if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin) {
          if (this.communityId != undefined && this.communityId >= 0) {
            viewOptions.push({key: StatementOptionsButtonComponent.VIEW_COMMUNITY, label: this.i18n.t('common.button.viewCommunity'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.routingService.linkToCommunity(this.communityId)})
          }
          if (this.item.actorId != undefined && this.item.actorId >= 0) {
            viewOptions.push({key: StatementOptionsButtonComponent.VIEW_ACTOR, label: this.i18n.t('common.button.viewActor'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.routingService.linkToActor(this.item.domainId, this.item.specificationId, this.item.actorId)})
          }
          if (this.item.specificationId != undefined && this.item.specificationId >= 0) {
            viewOptions.push({key: StatementOptionsButtonComponent.VIEW_SPECIFICATION, label: this.i18n.t('common.button.viewSpecification'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.routingService.linkToSpecification(this.item.domainId, this.item.specificationId)})
          }
          if (this.item.domainId != undefined && this.item.domainId >= 0 && (this.dataService.isSystemAdmin || (this.dataService.isCommunityAdmin && this.dataService.community?.domain != undefined))) {
            viewOptions.push({key: StatementOptionsButtonComponent.VIEW_DOMAIN, label: this.i18n.t('common.button.viewDomain'), default: true, iconClass: Constants.BUTTON_ICON.GO, target: this.routingService.linkToDomain(this.item.domainId)})
          }
          if (viewOptions.length > 0) {
            optionState.push(viewOptions)
          }
          if (showBadgeOptions) {
            optionState.push([
              {key: StatementOptionsButtonComponent.COPY_BADGE_URL, label: this.i18n.t('statements.detail.copyBadgeUrl'), default: true, iconClass: Constants.BUTTON_ICON.COPY_LINK},
              {key: StatementOptionsButtonComponent.PREVIEW_BADGE, label: this.i18n.t('statements.detail.previewBadge'), default: true, iconClass: Constants.BUTTON_ICON.PREVIEW}
            ])
          }
        }
        return optionState
      })
    )
  }

  /**
   * The "View X" options are no longer reported here - they navigate via their own [navTarget]
   * link (see loadAvailableOptions()/organisationTarget()/systemTarget()), so only the remaining
   * (non-navigating) actions are handled.
   */
  handleOption(event: CheckboxOptionState) {
    if (event[StatementOptionsButtonComponent.EXPORT_XML]) {
      this.export.emit({ item: this.item, format: 'xml' })
    } else if (event[StatementOptionsButtonComponent.EXPORT_PDF]) {
      this.export.emit({ item: this.item, format: 'pdf' })
    } else if (event[StatementOptionsButtonComponent.EXPORT_CERTIFICATE]) {
      this.export.emit({ item: this.item, format: 'certificate' })
    } else if (event[StatementOptionsButtonComponent.COPY_BADGE_URL]) {
      this.pending = true
      this.conformanceService.copyBadgeURL(this.item.systemId, this.item.actorId, this.snapshotId).subscribe(() => {
        this.pending = false
      })
    } else if (event[StatementOptionsButtonComponent.PREVIEW_BADGE]) {
      const modal = this.modalService.open(PreviewBadgeModalComponent)
      const modalInstance = modal.componentInstance as PreviewBadgeModalComponent
      modalInstance.config = {
        systemId: this.item.systemId,
        actorId: this.item.actorId,
        snapshotId: this.snapshotId
      }
    }
  }

  /**
   * Called for the "View X" options (which navigate via their own [navTarget]) so the "return to
   * source" location can still be recorded before leaving this page - guarded to a plain
   * (unmodified, primary-button) click since a modified click opens the destination in a new
   * tab/window rather than navigating away from this one.
   */
  optionNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.routingService.recordViewReturnTarget()
    }
  }

  private organisationTarget(): NavigationTarget {
    if (this.organisationId == this.dataService.vendor!.id) {
      // Own organisation
      return this.routingService.linkToOwnOrganisationDetails()
    } else {
      return this.routingService.linkToOrganisationDetails(this.communityId!, this.organisationId!)
    }
  }

  private systemTarget(): NavigationTarget {
    if (this.organisationId == this.dataService.vendor!.id) {
      return this.routingService.linkToOwnSystemDetails(this.item.systemId)
    } else {
      return this.routingService.linkToSystemDetails(this.communityId!, this.organisationId!, this.item.systemId)
    }
  }

  protected readonly Constants = Constants;
}
