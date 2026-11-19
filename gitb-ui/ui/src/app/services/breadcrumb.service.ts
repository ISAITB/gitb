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

import { Injectable } from '@angular/core';
import { RestService } from './rest.service';
import { ROUTES } from '../common/global';
import { BreadcrumbLabelRequest } from '../types/breadcrumb-label-request';
import { BreadcrumbLabelResponse } from '../types/breadcrumb-label-response';
import { BreadcrumbType } from '../types/breadcrumb-type';
import { DataService } from './data.service';

@Injectable({
  providedIn: 'root'
})
export class BreadcrumbService {

  constructor(private readonly restService: RestService, private readonly dataService: DataService) { }

  /**
   * Looks up the label of a single (translatable) crumb from the server, in the language in use, and updates the displayed crumb.
   */
  refreshLabel(type: BreadcrumbType, id: number) {
    const ids: BreadcrumbLabelRequest = {}
    switch (type) {
      case BreadcrumbType.domain: ids.domain = id; break
      case BreadcrumbType.specificationGroup: ids.specificationGroup = id; break
      case BreadcrumbType.specification: ids.specification = id; break
      case BreadcrumbType.community: ids.community = id; break
    }
    this.getBreadcrumbLabels(ids).subscribe((data) => {
      const label = data.domain ?? data.specificationGroup ?? data.specification ?? data.community
      if (label) {
        this.dataService.breadcrumbUpdate({ id: id, type: type, label: label })
      }
    })
  }

  getBreadcrumbLabels(ids: BreadcrumbLabelRequest) {
    let data: any = {}
    if (ids.domain != undefined) data.domain_id = ids.domain
    if (ids.specificationGroup != undefined) data.group_id = ids.specificationGroup
    if (ids.specification != undefined) data.spec_id = ids.specification
    if (ids.actor != undefined) data.actor_id = ids.actor
    if (ids.community != undefined) data.community_id = ids.community
    if (ids.organisation != undefined) data.organization_id = ids.organisation
    if (ids.system != undefined) data.system_id = ids.system
    return this.restService.post<BreadcrumbLabelResponse>({
      path: ROUTES.controllers.BreadcrumbService.getBreadcrumbLabels().url,
      authenticate: true,
      data: data
    })
  }





}
