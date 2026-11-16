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

import {AfterViewInit, Component, ElementRef, EventEmitter, Input, NgZone, OnDestroy, OnInit, Output, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import {currentLanguage, I18nService} from 'src/app/services/i18n.service';
import {PagingStatus} from './paging-status';
import {PagingEvent} from './paging-event';
import {PagingPlacement} from './paging-placement';
import {PagingControlsApi} from './paging-controls-api';
import {DataService} from '../../services/data.service';
import {Subscription} from 'rxjs';
import {Constants} from '../../common/constants';

@Component({
  selector: 'app-paging-controls',
  standalone: false,
  templateUrl: './paging-controls.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './paging-controls.component.less'
})
export class PagingControlsComponent implements OnInit, OnDestroy, AfterViewInit, PagingControlsApi {

  @Input() refreshing = false
  @Input() placement: PagingPlacement = PagingPlacement.table
  @Output() navigation = new EventEmitter<PagingEvent>();
  @ViewChild("pagingContainer") pagingContainer?: ElementRef
  @ViewChild("lastButton") lastButton?: ElementRef
  @ViewChild("pageControlsContainer") pageControlsContainer?: ElementRef
  @ViewChild("pageSizeContainer") pageSizeContainer?: ElementRef
  @ViewChild("summaryContainer") summaryContainer?: ElementRef

  status!: PagingStatus
  summaryMessage?: string
  private readonly i18n = inject(I18nService)
  pageLinks!: Array<number|undefined>
  resizeObserver!: ResizeObserver
  controlsWrapped = false
  wrapWidth?: number
  // Whether the page-size/columns group, the paging links, and the summary label no longer fit on a
  // single line: instead of letting the browser wrap them across an arbitrary (and visually messy)
  // number of lines, groups-stacked CSS forces exactly two rows once this is set (paging links on
  // their own row, page-size/columns + summary sharing the other). Uses the same wrap/un-wrap
  // hysteresis as controlsWrapped/wrapWidth above, to avoid oscillating right at the boundary width.
  groupsStacked = false
  groupsWrapWidth?: number
  numberFormat = new Intl.NumberFormat(currentLanguage())
  protected readonly PagingPlacement = PagingPlacement;
  pageSizeChangeSubscription?: Subscription;

  constructor(
    private readonly zone: NgZone,
    protected readonly dataService: DataService) {
  }

  ngOnInit(): void {
    this.status = new PagingStatus(this.dataService.defaultPagingTableSize);
    this.updateStatus()
    this.pageSizeChangeSubscription = this.dataService.onPageSizeChange$.subscribe((newSize: number) => this.updatePageSize(newSize))
  }

  ngAfterViewInit(): void {
    this.resizeObserver = new ResizeObserver(() => {
      // Run in two separate zone.run calls rather than one: calculateWrapping() may flip
      // controlsWrapped, which only takes effect in the DOM once Angular's change detection has run
      // (i.e. once this zone.run call returns). Measuring calculateGroupStacking() in the same
      // zone.run would read the paging-controls box before that DOM update (still showing the numeric
      // page links), producing a stacking decision based on stale (wider) content.
      this.zone.run(() => {
        this.calculateWrapping()
      })
      this.zone.run(() => {
        this.calculateGroupStacking()
      })
    })
    if (this.pagingContainer) {
      this.resizeObserver.observe(this.pagingContainer.nativeElement)
    }
  }

  ngOnDestroy(): void {
    if (this.pageSizeChangeSubscription) {
      this.pageSizeChangeSubscription.unsubscribe();
    }
  }

  getCurrentStatus(): PagingStatus {
    return this.status;
  }

  updateStatus(currentPage?: number, totalCount?: number): PagingStatus {
    if (currentPage != undefined) {
      this.status.currentPage = currentPage;
    }
    if (totalCount != undefined) {
      this.status.totalCount = totalCount;
    }
    if (this.status.currentPage == 1) {
      this.status.nextDisabled = this.status.totalCount <= this.status.pageSize
      this.status.previousDisabled = true
    } else if (this.status.currentPage == Math.ceil(this.status.totalCount / this.status.pageSize)) {
      this.status.nextDisabled = true
      this.status.previousDisabled = false
    } else {
      this.status.nextDisabled = false
      this.status.previousDisabled = false
    }

    const lastPage = this.status.getLastPage()
    const totalPageLinks = 9
    let linksAround = (totalPageLinks - 1) / 2
    let minPage = this.status.currentPage - linksAround - 1
    let maxPage = this.status.currentPage + linksAround + 1
    if (minPage < 1) {
      maxPage += (1 - minPage) - 1
      minPage = 1
    }
    if (maxPage > lastPage) {
      minPage -= (maxPage - lastPage) - 1
      if (minPage < 1) {
        minPage = 1
      }
      maxPage = lastPage
    }
    this.pageLinks = []
    for (let i = minPage; i <=  maxPage; i++) {
      this.pageLinks.push(i)
    }
    if (this.pageLinks[0]! > 1) {
      this.pageLinks[0] = undefined
    }
    if (this.pageLinks[this.pageLinks.length - 1]! < lastPage) {
      this.pageLinks[this.pageLinks.length - 1] = undefined
    }

    this.updateSummaryMessage()
    return this.status;
  }

  hide(): void {
    this.updateStatus(0, 0)
  }

  private updateSummaryMessage() {
    if (this.status.totalCount > 0) {
      let minItemsOnPage = ((this.status.currentPage - 1) * this.status.pageSize) + 1
      let maxItemsOnPage = minItemsOnPage + this.status.pageSize - 1
      if (maxItemsOnPage > this.status.totalCount) {
        maxItemsOnPage = this.status.totalCount
      }
      if (this.status.totalCount < this.status.pageSize) {
        if (this.status.totalCount == 1) {
          this.summaryMessage = this.i18n.t('paging.itemCount', {count: 1})
        } else {
          this.summaryMessage = this.i18n.t('paging.itemCount', {count: this.status.totalCount})
        }
      } else {
        this.summaryMessage = this.i18n.t('paging.range', {from: String(minItemsOnPage), to: String(maxItemsOnPage), total: this.numberFormat.format(this.status.totalCount)})
      }
    } else {
      this.summaryMessage = ""
    }
  }

  doFirstPage() {
    this.navigation.emit({
      targetPage: 1,
      targetPageSize: this.status.pageSize
    })
  }

  doPrevPage() {
    this.navigation.emit({
      targetPage: this.status.currentPage - 1,
      targetPageSize: this.status.pageSize
    })
  }

  doNextPage() {
    this.navigation.emit({
      targetPage: this.status.currentPage + 1,
      targetPageSize: this.status.pageSize
    })
  }

  doLastPage() {
    this.navigation.emit({
      targetPage: this.status.getLastPage(),
      targetPageSize: this.status.pageSize
    })
  }

  navigateToPage(page?: number) {
    if (page != undefined && page != this.status.currentPage) {
      this.navigation.emit({
        targetPage: page,
        targetPageSize: this.status.pageSize
      })
    }
  }

  protected calculateWrapping() {
    if (this.pagingContainer && this.pageControlsContainer && this.lastButton) {
      if (!this.controlsWrapped) {
        if (this.pageControlsContainer!.nativeElement.getBoundingClientRect().top < this.lastButton!.nativeElement.getBoundingClientRect().top) {
          this.wrapWidth = this.pagingContainer!.nativeElement.getBoundingClientRect().right
          this.controlsWrapped = true
        }
      } else {
        if (this.wrapWidth != undefined && this.pagingContainer!.nativeElement.getBoundingClientRect().right > this.wrapWidth) {
          this.wrapWidth = undefined
          this.controlsWrapped = false
        }
      }
    }
  }

  protected calculateGroupStacking() {
    // Only relevant when the paging links group is actually visible: with a single page it drops out
    // of the flex flow entirely, leaving just the page-size and summary groups which the browser's
    // default wrap already handles fine on their own.
    if (this.status.totalCount <= this.status.pageSize) {
      return
    }
    if (this.pagingContainer && this.pageSizeContainer && this.pageControlsContainer && this.summaryContainer) {
      if (!this.groupsStacked) {
        // Compare vertical centers rather than tops: with align-items:center, differently-sized
        // siblings (buttons vs. plain text) share the same line center when on the same flex line,
        // but their tops differ even then - so comparing tops would (almost) always look "wrapped".
        const centerY = (rect: DOMRect) => rect.top + rect.height / 2
        const pageSizeCenter = centerY(this.pageSizeContainer.nativeElement.getBoundingClientRect())
        const controlsCenter = centerY(this.pageControlsContainer.nativeElement.getBoundingClientRect())
        const summaryCenter = centerY(this.summaryContainer.nativeElement.getBoundingClientRect())
        const tolerance = 1
        if (Math.abs(pageSizeCenter - controlsCenter) > tolerance || Math.abs(controlsCenter - summaryCenter) > tolerance) {
          this.groupsWrapWidth = this.pagingContainer.nativeElement.getBoundingClientRect().right
          this.groupsStacked = true
        }
      } else {
        if (this.groupsWrapWidth != undefined && this.pagingContainer.nativeElement.getBoundingClientRect().right > this.groupsWrapWidth) {
          this.groupsWrapWidth = undefined
          this.groupsStacked = false
        }
      }
    }
  }

  setPageSize(pageSize: number) {
    if (pageSize != this.dataService.defaultPagingTableSize) {
      this.dataService.setDefaultPageSize(pageSize)
    }
  }

  private updatePageSize(newSize: number) {
    this.status.pageSize = newSize
    this.navigation.emit({
      targetPage: 1,
      targetPageSize: this.status.pageSize,
      pageSizeChanged: true
    })
  }

  protected readonly Constants = Constants;
}
