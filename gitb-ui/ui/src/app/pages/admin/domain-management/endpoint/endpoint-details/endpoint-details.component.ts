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

import {Component, EventEmitter, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {ActivatedRoute, Router} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {EndpointService} from 'src/app/services/endpoint.service';
import {PopupService} from 'src/app/services/popup.service';
import {EndpointData} from './endpoint-data';
import {EndpointParameter} from 'src/app/types/endpoint-parameter';
import {RoutingService} from 'src/app/services/routing.service';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {BaseTabbedComponent} from '../../../../base-tabbed-component';

@Component({
    selector: 'app-endpoint-details',
    templateUrl: './endpoint-details.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class EndpointDetailsComponent extends BaseTabbedComponent implements OnInit {

  endpointId!: number
  actorId!: number
  domainId!: number
  specificationId!: number
  endpoint: Partial<EndpointData> = {}
  loaded = false
  /** Whether the endpoint's actor is archived (in which case no new parameters can be created). */
  actorArchived = false
  savePending = false
  deletePending = false
  parametersLoaded = new EventEmitter<EndpointParameter[]|undefined>

  constructor(
    private readonly conformanceService: ConformanceService,
    private readonly endpointService: EndpointService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly routingService: RoutingService,
    public readonly dataService: DataService,
    private readonly popupService: PopupService,
    router: Router,
    route: ActivatedRoute
  ) { super(router, route) }

  ngOnInit(): void {
		this.endpointId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ENDPOINT_ID))
		this.actorId  = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ACTOR_ID))
		this.domainId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.DOMAIN_ID))
		this.specificationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.SPECIFICATION_ID))
    this.loadEndpointData()
    this.conformanceService.getActor(this.actorId, this.specificationId).subscribe((actor) => {
      this.actorArchived = actor.archived == true
    })
  }

  loadTab(tabIndex: number): void {
    // Not needed - loaded by default.
  }

  private loadEndpointData() {
		this.conformanceService.getEndpoints([this.endpointId])
    .subscribe((data) => {
			this.endpoint = data[0]
      this.parametersLoaded.emit(this.endpoint.parameters)
      this.routingService.endpointBreadcrumbs(this.domainId, this.specificationId, this.actorId, this.endpointId, this.endpoint.name!)
    }).add(() => {
      this.loaded = true
    })
  }

	delete() {
		this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.domain.endpointDeleteConfirm'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.endpointService.deleteEndPoint(this.endpointId)
      .subscribe(() => {
        this.back()
        this.popupService.success(this.i18n.t('admin.domain.endpointDeleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

	saveChanges() {
    if (!this.saveDisabled()) {
      this.savePending = true
      this.endpointService.updateEndPoint(this.endpointId, this.endpoint.name!, this.endpoint.description, this.actorId)
        .subscribe(() => {
          this.popupService.success(this.i18n.t('admin.domain.endpointUpdated'))
          this.dataService.breadcrumbUpdate({id: this.endpointId, type: BreadcrumbType.endpoint, label: this.endpoint.name!})
        }).add(() => {
        this.savePending = false
      })
    }
  }

	saveDisabled() {
		return !this.loaded || this.deletePending || this.savePending || !this.textProvided(this.endpoint?.name)
  }

	back() {
    void this.routingService.toActor(this.domainId, this.specificationId, this.actorId)
  }

}
