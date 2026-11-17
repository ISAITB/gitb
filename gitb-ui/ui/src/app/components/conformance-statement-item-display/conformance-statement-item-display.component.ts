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

import {Component, EventEmitter, Input, OnInit, Output, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {ConformanceStatementItem} from 'src/app/types/conformance-statement-item';
import {ConformanceStatementResult} from 'src/app/types/conformance-statement-result';
import {Counters} from '../test-status-base/counters';
import {DataService} from 'src/app/services/data.service';
import {ExportReportEvent} from 'src/app/types/export-report-event';
import {BaseComponent} from '../../pages/base-component.component';
import {ConformanceStatementItemDisplayComponentApi} from './conformance-statement-item-display-component-api';
import {
  ConformanceStatementItemsDisplayComponentApi
} from '../conformance-statement-items-display/conformance-statement-items-display-component-api';
import {CheckboxOptionState} from '../checkbox-option-panel/checkbox-option-state';
import {CheckboxOption} from '../checkbox-option-panel/checkbox-option';
import {Constants} from '../../common/constants';
import {ConformanceIds} from '../../types/conformance-ids';
import {TestStatusBaseApi} from '../test-status-base/test-status-base-api';
import {CheckBoxOptionPanelComponentApi} from '../checkbox-option-panel/check-box-option-panel-component-api';
import {StatementOptionsButtonApi} from '../statement-options-button/statement-options-button-api';
import {RoutingService} from '../../services/routing.service';
import {NavigationTarget} from '../../types/navigation-target';
import {OverviewReportLevel, ReportSupportService} from '../../services/report-support.service';
import {OverviewCertificateLevels} from '../../types/overview-certificate-levels';

@Component({
    selector: 'app-conformance-statement-item-display',
    templateUrl: './conformance-statement-item-display.component.html',
    styleUrls: ['./conformance-statement-item-display.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceStatementItemDisplayComponent extends BaseComponent implements OnInit, ConformanceStatementItemDisplayComponentApi {

  @Input() item!: ConformanceStatementItem
  @Input() shade = false
  @Input() hideSelf = false
  @Input() animated = true
  @Input() expandable = true
  @Input() wrapDescriptions = false
  @Input() withCheck = true
  @Input() withExport = false
  @Input() withResults = false
  @Input() withOptions = false
  @Input() filtering = true

  // Inputs needed when showing options
  @Input() communityId?: number
  @Input() organisationId?: number
  @Input() systemId?: number
  @Input() domainId?: number
  @Input() parentItem?: ConformanceStatementItem
  @Input() snapshotId?: number

  @Output() selectionChanged = new EventEmitter<ConformanceStatementItem>()
  @Output() export = new EventEmitter<ExportReportEvent>()
  @Output() selected = new EventEmitter<number>()
  @Output() testStatusOpened = new EventEmitter<TestStatusBaseApi>()
  /** Emitted when a leaf item's link is clicked (see leafTarget()), so a root consumer can still run a pre-navigation side effect (e.g. recording a "return to source" location). */
  @Output() navigating = new EventEmitter<MouseEvent>()

  @ViewChild('itemsComponent') itemsComponents?: ConformanceStatementItemsDisplayComponentApi
  @ViewChild("testStatusDisplay") testStatusDisplay?: TestStatusBaseApi
  @ViewChild("testStatusDisplayRatio") testStatusDisplayRatio?: TestStatusBaseApi
  @ViewChild("optionButton") optionButton?: CheckBoxOptionPanelComponentApi
  @ViewChild("ownOptionsButton") ownOptionsButton?: StatementOptionsButtonApi<ConformanceIds>

  protected static EXPORT_XML_OVERVIEW = '0'
  protected static EXPORT_PDF_OVERVIEW = '1'
  protected static EXPORT_CERTIFICATE_OVERVIEW = '2'

  optionPending = false
  hasChildren = false
  allChildrenHidden = false
  showCheck = false
  showResults = false
  results?: ConformanceStatementResult
  counters?: Counters
  status?: string
  updateTime?: string
  pending = false
  actorId?: number
  specificationId?: number
  conformanceIds?: ConformanceIds

  /** Whether the current user can download an overview certificate for this item. */
  overviewCertificateAvailable = false
  parentItemOptions?: CheckboxOption[][]
  private levels?: OverviewCertificateLevels

  /** The overview levels for which overview certificates are enabled in the community (set by the page once known). */
  @Input() set overviewCertificateLevels(levels: OverviewCertificateLevels|undefined) {
    this.levels = levels
    this.refreshOverviewOptions()
  }

  get overviewCertificateLevels(): OverviewCertificateLevels|undefined {
    return this.levels
  }

  constructor(
    public readonly dataService: DataService,
    private readonly routingService: RoutingService,
    private readonly reportSupportService: ReportSupportService
  ) { super() }

  /** The overview report level that corresponds to the item. */
  private overviewReportLevel(): OverviewReportLevel {
    if (this.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN) {
      return 'domain'
    } else if (this.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION_GROUP) {
      return 'group'
    } else if (this.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION) {
      return 'specification'
    } else {
      return 'all'
    }
  }

  /**
   * (Re)build the options to present for the item's overview. This is repeated when the levels for which overview
   * certificates are enabled become known (the item may be displayed before that).
   */
  private refreshOverviewOptions() {
    if (this.item == undefined || !this.hasChildren || this.item.hidden || !this.withExport) {
      return
    }
    this.overviewCertificateAvailable = this.reportSupportService.overviewCertificateAvailable(this.levels, this.overviewReportLevel(), this.dataService.conformanceStatusForConformanceItem(this.item))
    const reportOptions: CheckboxOption[] = [
      {key: ConformanceStatementItemDisplayComponent.EXPORT_PDF_OVERVIEW, label: this.i18n.t('statements.item.downloadOverviewReport'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_PDF}
    ]
    if (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.community?.allowXmlReports === true) {
      reportOptions.push({key: ConformanceStatementItemDisplayComponent.EXPORT_XML_OVERVIEW, label: this.i18n.t('statements.item.downloadOverviewReportXml'), default: true, iconClass: Constants.BUTTON_ICON.REPORT_XML})
    }
    if (this.overviewCertificateAvailable) {
      reportOptions.push({key: ConformanceStatementItemDisplayComponent.EXPORT_CERTIFICATE_OVERVIEW, label: this.i18n.t('statements.item.downloadOverviewCertificate'), default: true, iconClass: Constants.BUTTON_ICON.CONFORMANCE_CERTIFICATE})
    }
    this.parentItemOptions = [reportOptions]
  }

  documentEscape(): void {
    this.itemsComponents?.documentEscape()
    this.testStatusDisplay?.documentEscape()
    this.testStatusDisplayRatio?.documentEscape()
    this.optionButton?.documentEscape()
    this.ownOptionsButton?.documentEscape()
  }

  documentClick(event: Event): void {
    this.itemsComponents?.documentClick(event)
    this.testStatusDisplay?.documentClick(event)
    this.testStatusDisplayRatio?.documentClick(event)
    this.optionButton?.documentClick(event)
    this.ownOptionsButton?.documentClick(event)
  }

  reset() {
    this.ngOnInit()
    this.itemsComponents?.reset()
    if (this.counters) {
      this.testStatusDisplay?.refresh(this.counters)
      this.testStatusDisplayRatio?.refresh(this.counters)
    }
  }

  ngOnInit(): void {
    this.hasChildren = this.item.items != undefined && this.item.items.length > 0
    this.allChildrenHidden = false
    if (this.hasChildren) {
      const hiddenChildren = this.item.items!.filter((item) => {
        return item.hidden == true
      })
      this.allChildrenHidden = this.item.items!.length == hiddenChildren.length
    } else {
      this.allChildrenHidden = true
    }
    this.showCheck = this.withCheck && (!this.hasChildren || this.allChildrenHidden)
    this.showResults = false
    this.results = undefined
    this.counters = undefined
    this.status = undefined
    this.updateTime = undefined
    this.pending = false
    if (this.withResults && this.allChildrenHidden) {
      this.results = this.findResults(this.item)
      if (this.results) {
        this.showResults = true
        this.updateResults(false)
      }
    }
    if (this.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.SPECIFICATION && this.item.items && this.item.items.length > 0) {
      this.actorId = this.item.items[0].id
      this.specificationId = this.item.id
    } else if (this.item.itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.ACTOR) {
      this.actorId = this.item.id
      this.specificationId = this.parentItem?.id
    }
    this.overviewCertificateAvailable = false
    this.parentItemOptions = undefined
    this.refreshOverviewOptions()
    if (this.withOptions) {
      this.conformanceIds = {
        systemId: this.systemId!,
        actorId: this.actorId!,
        specificationId: this.specificationId!,
        domainId: this.domainId!,
      }
    }
  }

  updateResults(signalUpdate: boolean) {
    if (this.results) {
      this.counters = {
        completed: this.results.completed,
        failed: this.results.failed,
        other: this.results.undefined,
        completedOptional: this.results.completedOptional,
        failedOptional: this.results.failedOptional,
        otherOptional: this.results.undefinedOptional,
        completedToConsider: this.results.completedToConsider,
        failedToConsider: this.results.failedToConsider,
        otherToConsider: this.results.undefinedToConsider,
      }
      this.updateTime = this.results.updateTime
      this.status = this.dataService.conformanceStatusForTests(this.results.completedToConsider, this.results.failedToConsider, this.results.undefinedToConsider)
      if (signalUpdate) {
        setTimeout(() => {
          this.testStatusDisplay?.refresh(this.counters!)
          this.testStatusDisplayRatio?.refresh(this.counters!)
        })
      }
    }
  }

  findResults(item: ConformanceStatementItem):ConformanceStatementResult|undefined  {
    if (item.results) {
      return item.results
    } else if (item.items) {
      for (let child of item.items) {
        if (child.results) {
          return child.results
        }
      }
    }
    return undefined
  }

  /**
   * A leaf item (no children, or a group whose children are all hidden - see clickHeader()) whose
   * click currently navigates to the conformance statement detail page (as opposed to toggling a
   * bulk-selection checkbox - see the withCheck input, e.g. used when picking actors to create
   * statements for) is rendered as a real link, with this as its target. Returns undefined for
   * group/parent entries (which expand/collapse instead) and whenever this component is used in a
   * bulk-selection context (withCheck), matching the two branches of clickHeader().
   */
  leafTarget(): NavigationTarget|undefined {
    if (this.withCheck || (this.hasChildren && !this.allChildrenHidden)) {
      return undefined
    }
    if (this.organisationId == undefined || this.systemId == undefined || this.actorId == undefined) {
      return undefined
    }
    if (this.communityId == undefined) {
      return this.routingService.linkToOwnConformanceStatement(this.organisationId, this.systemId, this.actorId, this.snapshotId)
    } else {
      return this.routingService.linkToConformanceStatement(this.organisationId, this.systemId, this.actorId, this.communityId, this.snapshotId)
    }
  }

  leafClicked(event: MouseEvent) {
    this.dataService.signalButtonPopup(undefined) // Call to make sure an open options popup is always closed
    this.navigating.emit(event)
  }

  propagateNavigating(event: MouseEvent) {
    this.navigating.emit(event)
  }

  clickHeader() {
    if (this.hasChildren && !this.allChildrenHidden) {
      this.item.collapsed = this.expandable && !this.item.collapsed
    } else {
      if (this.showCheck) {
        this.item.checked = !this.item.checked
      }
      if (this.hasChildren) {
        this.itemSelected(this.item.items![0])
      } else {
        this.itemSelected()
      }
    }
    this.dataService.signalButtonPopup(undefined) // Call to make sure an open options popup is always closed
  }

  itemSelected(otherItem?: ConformanceStatementItem) {
    this.notifyForSelectionChange(otherItem)
  }

  notifyForSelectionChange(otherItem?: ConformanceStatementItem) {
    if (otherItem) {
      this.selectionChanged.emit(otherItem)
    } else {
      this.selectionChanged.emit(this.item)
    }
  }

  updateChecked() {
    if (this.hasChildren) {
      this.itemSelected(this.item.items![0])
    } else {
      this.itemSelected()
    }
  }

  expanded() {
    setTimeout(() => {
      if (this.item.items && this.item.items.length == 1) {
        this.item.items[0].collapsed = false
      }
    })
  }

  collapses() {
    setTimeout(() => {
      if (this.item.items) {
        for (let child of this.item.items) {
          child.collapsed = true
        }
      }
    })
  }

  childSelectionChanged(item: ConformanceStatementItem) {
    this.notifyForSelectionChange(item)
  }

  childSelected(event: number) {
    this.selected.emit(event)
  }

  onExport(event: ExportReportEvent) {
    this.export.emit(event)
  }

  exportPdfClicked() {
    this.onExport({statementReport: false, item: this.item, format: 'pdf'})
  }

  handleOption(event: CheckboxOptionState) {
    if (event[ConformanceStatementItemDisplayComponent.EXPORT_XML_OVERVIEW]) {
      this.onExport({statementReport: false, item: this.item, format: 'xml'})
    } else if (event[ConformanceStatementItemDisplayComponent.EXPORT_PDF_OVERVIEW]) {
      this.onExport({statementReport: false, item: this.item, format: 'pdf'})
    } else if (event[ConformanceStatementItemDisplayComponent.EXPORT_CERTIFICATE_OVERVIEW]) {
      this.onExport({statementReport: false, item: this.item, format: 'certificate'})
    }
  }

  optionsOpening() {
    this.selected.emit(this.item.id)
  }

  manageTestStatusOpened(source: TestStatusBaseApi) {
    if (source !== this.testStatusDisplay) this.testStatusDisplay?.close()
    if (source !== this.testStatusDisplayRatio) this.testStatusDisplayRatio?.close()
    this.itemsComponents?.manageTestStatusOpened(source)
  }

  manageAndPropagateTestStatusOpened(source: TestStatusBaseApi) {
    this.manageTestStatusOpened(source)
    this.testStatusOpened.emit(source)
  }
}
