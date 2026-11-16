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

import {Component, Input, OnDestroy, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {RoutingService} from 'src/app/services/routing.service';
import {BreadcrumbItem} from './breadcrumb-item';
import {DataService} from 'src/app/services/data.service';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {BreadcrumbService} from 'src/app/services/breadcrumb.service';
import {BreadcrumbLabelRequest} from 'src/app/types/breadcrumb-label-request';
import {Subscription} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {Utils} from 'src/app/common/utils';

@Component({
    selector: 'app-breadcrumb',
    templateUrl: './breadcrumb.component.html',
    styleUrls: ['./breadcrumb.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class BreadcrumbComponent implements OnInit, OnDestroy {

  @Input() logoutInProgress: boolean = false

  breadcrumbs?: BreadcrumbItem[]
  breadcrumbsToShow?: BreadcrumbItem[]
  homeCrumb!: BreadcrumbItem
  breadcrumbSubscription?: Subscription
  hasOverflow = false
  private readonly i18n = inject(I18nService)

  Constants = Constants

  constructor(
    private readonly routingService: RoutingService,
    public readonly dataService: DataService,
    private readonly breadcrumbService: BreadcrumbService
  ) { }

  ngOnInit(): void {
    this.homeCrumb = {
      label: this.i18n.t('common.term.home'),
      type: BreadcrumbType.home,
      action: () => this.routingService.toHome(),
      target: this.routingService.linkToHome()
    }
    this.breadcrumbSubscription = this.dataService.onBreadcrumbChange$.subscribe((info) => {
      setTimeout(() => {
        if (info.breadcrumbs) {
          this.updateBreadcrumbs(info.breadcrumbs)
        }
        if (info.id != undefined && info.type != undefined && info.label != undefined && this.breadcrumbs) {
          this.updateBreadcrumbLabel(this.breadcrumbs, info.id, info.type, info.label)
        }
      })
    })
  }

  ngOnDestroy(): void {
    if (this.breadcrumbSubscription) this.breadcrumbSubscription.unsubscribe()
  }

  private updateBreadcrumbLabel(crumbs: BreadcrumbItem[], id: number|string, type: BreadcrumbType, label: string) {
    const locatedCrumb = crumbs.find((crumb) => crumb.type == type && crumb.typeId == id)
    if (locatedCrumb) {
      locatedCrumb.label = label
    }
  }

  private completeBreadcrumbs(breadcrumbs: BreadcrumbItem[]) {
    return [this.homeCrumb].concat(breadcrumbs)
  }

  private updateBreadcrumbs(newCrumbs: BreadcrumbItem[]) {
    const crumbsToLookup: BreadcrumbItem[] = []
    for (let newCrumb of newCrumbs) {
      if (newCrumb.label == undefined && newCrumb.typeId != undefined) {
        if (this.breadcrumbs) {
          const previousCrumbs = this.breadcrumbs
          const locatedCrumb = previousCrumbs.find((crumb) => crumb.type == newCrumb.type && crumb.typeId == newCrumb.typeId)
          if (locatedCrumb) {
            newCrumb.label = locatedCrumb.label
          } else {
            crumbsToLookup.push(newCrumb)
          }
        } else {
          crumbsToLookup.push(newCrumb)
        }
      }
    }
    if (crumbsToLookup.length == 0) {
      this.breadcrumbs = newCrumbs
      this.breadcrumbsToShow = this.completeBreadcrumbs(this.breadcrumbs)
    } else {
      // Lookup missing breadcrumb labels.
      const request: BreadcrumbLabelRequest = {}
      for (let missingCrumb of crumbsToLookup) {
        switch (missingCrumb.type) {
          case BreadcrumbType.domain:
          case BreadcrumbType.myDomain: request.domain = missingCrumb.typeId! as number; break;
          case BreadcrumbType.specificationGroup: request.specificationGroup = missingCrumb.typeId! as number; break;
          case BreadcrumbType.specification: request.specification = missingCrumb.typeId! as number; break;
          case BreadcrumbType.actor: request.actor = missingCrumb.typeId! as number; break;
          case BreadcrumbType.community:
          case BreadcrumbType.myCommunity: request.community = missingCrumb.typeId! as number; break;
          case BreadcrumbType.ownOrganisation:
          case BreadcrumbType.organisation: request.organisation = missingCrumb.typeId! as number; break;
          case BreadcrumbType.ownSystem:
          case BreadcrumbType.system: request.system = missingCrumb.typeId! as number; break;
        }
      }
      this.breadcrumbService.getBreadcrumbLabels(request)
      .subscribe((data) => {
        if (data.domain) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.domain || crumb.type == BreadcrumbType.myDomain)
          if (crumb) {
            crumb.label = data.domain
          }
        }
        if (data.specificationGroup) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.specificationGroup)
          if (crumb) {
            crumb.label = data.specificationGroup
          }
        }
        if (data.specification) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.specification)
          if (crumb) {
            crumb.label = data.specification
          }
        }
        if (data.actor) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.actor)
          if (crumb) {
            crumb.label = data.actor
          }
        }
        if (data.community) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.community || crumb.type == BreadcrumbType.myCommunity)
          if (crumb) {
            crumb.label = data.community
          }
        }
        if (data.organisation) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.organisation || crumb.type == BreadcrumbType.ownOrganisation)
          if (crumb) {
            crumb.label = data.organisation
          }
        }
        if (data.system) {
          const crumb = crumbsToLookup.find((crumb) => crumb.type == BreadcrumbType.system || crumb.type == BreadcrumbType.ownSystem)
          if (crumb) {
            crumb.label = data.system
          }
        }
        this.breadcrumbs = newCrumbs
        this.breadcrumbsToShow = this.completeBreadcrumbs(newCrumbs)
      })
    }
  }

  /**
   * Navigation itself is now handled by the crumb's own [navTarget] (a real router link) - this
   * only clears display state, and only for a plain (unmodified, primary-button) click: a
   * ctrl/cmd/shift/alt click or middle-click still fires this "click" handler even though the
   * crumb opens in a new tab/window rather than navigating away from the current one.
   */
  breadcrumbClicked(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.dataService.clearAllDisplayStates()
    }
  }

  mouseOver(element: MouseEvent) {
    if ((element.target as HTMLElement).offsetWidth &&
        (element.target as HTMLElement).scrollWidth &&
        (element.target as HTMLElement).offsetWidth < (element.target as HTMLElement).scrollWidth) {
      this.hasOverflow = true
    } else {
      this.hasOverflow = false
    }
  }

}
