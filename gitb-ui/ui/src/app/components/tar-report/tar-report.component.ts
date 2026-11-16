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

import { Component, EventEmitter, Input, OnInit, Output, ChangeDetectionStrategy, ViewChild, inject } from '@angular/core';
import { AssertionReport } from '../diagram/assertion-report';
import {Constants} from '../../common/constants';
import {DataService} from '../../services/data.service';
import {PagingEvent} from '../paging-controls/paging-event';
import {PagingControlsApi} from '../paging-controls/paging-controls-api';
import {PagingPlacement} from '../paging-controls/paging-placement';

@Component({
    selector: 'app-tar-report',
    templateUrl: './tar-report.component.html',
    styleUrls: ['./tar-report.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TarReportComponent implements OnInit {

  @Input() reports: AssertionReport[] = []
  @Input() selectable = false
  /** Whether the items are presented in pages (with the paging controls in the footer of the panel). */
  @Input() supportPaging = false
  @ViewChild('pagingControls') pagingControls?: PagingControlsApi
  private readonly dataService = inject(DataService)
  private pageSize = this.dataService.defaultPagingTableSize
  @Output() selected = new EventEmitter<AssertionReport>();
  errors = 0
  warnings = 0
  messages = 0
  collapsed = false
  withSummaryBorder = true
  showErrors = true
  showWarnings = true
  showMessages = true
  reportsToShow: AssertionReport[] = []
  private filteredReports: AssertionReport[] = []

  ngOnInit(): void {
    for (let report of this.reports) {
      if (report.type == 'info') {
        this.messages += 1
      } else if (report.type == 'warning') {
        this.warnings += 1
      } else {
        this.errors += 1
      }
    }
    let trackingId = 0
    this.reports.forEach(report => {
      report.trackingId = trackingId++
    })
    this.filterReports()
  }

  selectedItem(item: AssertionReport) {
    this.selected.emit(item)
  }

  expanding() {
    setTimeout(() => {
      this.withSummaryBorder = true
    }, 1)
  }
  errorsToggled(on: boolean) {
    this.showErrors = on
    this.filterReports()
  }

  warningsToggled(on: boolean) {
    this.showWarnings = on
    this.filterReports()
  }

  messagesToggled(on: boolean) {
    this.showMessages = on
    this.filterReports()
  }

  filterReports() {
    this.filteredReports = this.reports.filter(report => {
      return (report.type == 'info' && this.showMessages)
        || (report.type == 'error' && this.showErrors)
        || (report.type == 'warning' && this.showWarnings)
    })
    this.showPage({ targetPage: 1, targetPageSize: this.pageSize })
  }

  showPage(event: PagingEvent) {
    this.pageSize = event.targetPageSize
    if (this.supportPaging) {
      const start = (event.targetPage - 1) * event.targetPageSize
      this.reportsToShow = this.filteredReports.slice(start, start + event.targetPageSize)
      // The controls are only available once the view was initialised.
      setTimeout(() => this.pagingControls?.updateStatus(event.targetPage, this.filteredReports.length))
    } else {
      this.reportsToShow = this.filteredReports
    }
  }

  protected readonly Constants = Constants;
  protected readonly PagingPlacement = PagingPlacement;
}
