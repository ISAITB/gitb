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

import {Component, EventEmitter, Input, OnInit, Output, QueryList, ViewChildren, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {ConformanceStatementItem} from 'src/app/types/conformance-statement-item';
import {ExportReportEvent} from 'src/app/types/export-report-event';
import {OverviewCertificateLevels} from 'src/app/types/overview-certificate-levels';
import {ConformanceStatementItemsDisplayComponentApi} from './conformance-statement-items-display-component-api';
import {
  ConformanceStatementItemDisplayComponentApi
} from '../conformance-statement-item-display/conformance-statement-item-display-component-api';
import {TestStatusBaseApi} from '../test-status-base/test-status-base-api';

@Component({
    selector: 'app-conformance-statement-items-display',
    templateUrl: './conformance-statement-items-display.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceStatementItemsDisplayComponent implements OnInit, ConformanceStatementItemsDisplayComponentApi {

  @Input() items: ConformanceStatementItem[] = []
  @Input() shade = false
  @Input() animated = false
  @Input() expandable = true
  @Input() wrapDescriptions = false
  @Input() withCheck = true
  @Input() withExport = false
  @Input() withResults = false
  @Input() filtering = true
  @Input() withOptions = false

  // Inputs needed when showing options
  @Input() communityId?: number
  @Input() organisationId?: number
  @Input() systemId?: number
  @Input() domainId?: number
  @Input() parentItem?: ConformanceStatementItem
  @Input() snapshotId?: number
  /** The overview levels for which overview certificates are enabled in the community (if known). */
  @Input() overviewCertificateLevels?: OverviewCertificateLevels

  @Output() selectionChanged = new EventEmitter<ConformanceStatementItem>()
  @Output() export = new EventEmitter<ExportReportEvent>()
  @Output() selected = new EventEmitter<number>()
  @Output() testStatusOpened = new EventEmitter<TestStatusBaseApi>()
  @Output() navigating = new EventEmitter<MouseEvent>()

  @ViewChildren('itemComponent') itemComponents?: QueryList<ConformanceStatementItemDisplayComponentApi>

  hidden = false
  domainIdsToUse!: Array<number|undefined>

  constructor() { }

  ngOnInit(): void {
    // If we have only one domain then we don't show it.
    this.hidden = (this.items.length == 1 && this.items[0].itemType == Constants.CONFORMANCE_STATEMENT_ITEM_TYPE.DOMAIN)
    this.domainIdsToUse = []
    if (this.domainId != undefined) {
      for (let i = 0; i < this.items.length; i++) {
        this.domainIdsToUse.push(this.domainId)
      }
    } else {
      // This would happen only if this is the root element (which always has domain children)
      this.items.forEach((item) => {
        this.domainIdsToUse!.push(item.id)
      })
    }
  }

  childSelectionChanged(childItem: ConformanceStatementItem) {
    this.selectionChanged.emit(childItem)
  }

  childExported(event: ExportReportEvent) {
    this.export.emit(event)
  }

  childSelected(event: number) {
    this.selected.emit(event)
  }

  reset() {
    this.ngOnInit()
    this.itemComponents?.forEach(item => item.reset())
  }

  documentEscape(): void {
    this.itemComponents?.forEach(item => item.documentEscape())
  }

  documentClick(event: Event): void {
    this.itemComponents?.forEach(item => item.documentClick(event))
  }

  manageTestStatusOpened(source: TestStatusBaseApi) {
    this.itemComponents?.forEach(item => item.manageTestStatusOpened(source))
  }

  propagateTestStatusOpened(source: TestStatusBaseApi) {
    this.testStatusOpened.emit(source)
  }

  propagateNavigating(event: MouseEvent) {
    this.navigating.emit(event)
  }
}
