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

import { ROUTES } from '../common/global';
import { Injectable } from '@angular/core';
import { RestService } from './rest.service';
import { JobService } from './job.service';
import { SpecificationGroup } from '../types/specification-group';
import { Specification } from '../types/specification';
import { BadgesInfo } from '../components/manage-badges/badges-info';
import { DataService } from './data.service';
import { DataTranslations } from '../types/data-translations';

@Injectable({
  providedIn: 'root'
})
export class SpecificationService {

  constructor(
    private readonly restService: RestService,
    private readonly dataService: DataService,
    private readonly jobService: JobService
  ) { }

  deleteSpecification(specId: number) {
    return this.jobService.deleteJob<void>({
      path: ROUTES.controllers.SpecificationService.deleteSpecification(specId).url,
      authenticate: true
    }, JobService.ADMIN_ACTION_JOB)
  }

  updateSpecification(specId: number, shortName: string, fullName: string, description: string|undefined, documentation: string|undefined, reportMetadata: string|undefined, hidden: boolean|undefined, groupId: number|undefined, badges: BadgesInfo, translations?: DataTranslations, archived?: boolean) {
    const params:any = {
      sname: shortName,
      fname: fullName,
      hidden: false,
      archived: archived == true,
      group_id: groupId
    }
    if (translations != undefined) {
      params.translations = JSON.stringify(translations)
    }
    if (hidden != undefined) {
      params.hidden = hidden
    }
    if (description != undefined) {
      params.description = description
    }
    if (documentation != undefined) {
      params.documentation = documentation
    }
    if (reportMetadata != undefined) {
      params.metadata = reportMetadata
    }
    const files = this.dataService.parametersForBadgeUpdate(badges, params)
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.updateSpecification(specId).url,
      data: params,
      authenticate: true,
      files: files
    })
  }

  getSpecificationIdOfActor(actorId: number) {
    return this.restService.get<{id: number}>({
      path: ROUTES.controllers.SpecificationService.getSpecificationOfActor(actorId).url,
      authenticate: true
    })
  }

  getSpecificationOfActor(actorId: number) {
    return this.restService.get<Specification>({
      path: ROUTES.controllers.SpecificationService.getSpecificationOfActor(actorId).url,
      authenticate: true
    })
  }

  getSpecificationGroupsOfDomains(domainIds: number[]|undefined, snapshotId?: number, translate?: boolean) {
    let params: any = {}
    if (translate) {
      params['translate'] = true
    }
    if (domainIds != undefined && domainIds.length > 0) {
      params['domain_ids'] = domainIds.join(',')
    }
    if (snapshotId != undefined) {
      params['snapshot'] = snapshotId
    }
    return this.restService.post<SpecificationGroup[]>({
      path: ROUTES.controllers.SpecificationService.getSpecificationGroupsOfDomains().url,
      data: params,
      authenticate: true
    })
  }

  getDomainSpecificationGroups(domainId: number) {
    return this.restService.get<SpecificationGroup[]>({
      path: ROUTES.controllers.SpecificationService.getDomainSpecificationGroups(domainId).url,
      authenticate: true
    })
  }

  getSpecificationGroups(domainId: number, snapshotId?: number, translate?: boolean) {
    const params: any = {
      domain_id: domainId
    }
    if (translate) {
      params.translate = true
    }
    if (snapshotId != undefined) {
      params.snapshot = snapshotId
    }
    return this.restService.get<SpecificationGroup[]>({
      path: ROUTES.controllers.SpecificationService.getSpecificationGroups().url,
      params: params,
      authenticate: true
    })
  }

  getSpecificationGroup(groupId: number) {
    return this.restService.get<SpecificationGroup>({
      path: ROUTES.controllers.SpecificationService.getSpecificationGroup(groupId).url,
      authenticate: true
    })
  }

  createSpecificationGroup(shortName: string, fullName: string, description: string|undefined, reportMetadata: string|undefined, domainId: number, translations?: DataTranslations) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.createSpecificationGroup().url,
      data: {
        sname: shortName,
        fname: fullName,
        description: description,
        metadata: reportMetadata,
        domain_id: domainId,
        translations: translations ? JSON.stringify(translations) : undefined
      },
      authenticate: true
    })
  }

  updateSpecificationGroup(groupId: number, shortName: string, fullName: string, description: string|undefined, reportMetadata: string|undefined, translations?: DataTranslations) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.updateSpecificationGroup(groupId).url,
      data: {
        sname: shortName,
        fname: fullName,
        description: description,
        metadata: reportMetadata,
        translations: translations ? JSON.stringify(translations) : undefined
      },
      authenticate: true
    })
  }

  deleteSpecificationGroup(groupId: number, alsoSpecs: boolean) {
    return this.jobService.postJob<void>({
      path: ROUTES.controllers.SpecificationService.deleteSpecificationGroup(groupId).url,
      data: {
        specs: alsoSpecs
      },
      authenticate: true
    }, JobService.ADMIN_ACTION_JOB)
  }

  addSpecificationToGroup(groupId: number, specificationId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.addSpecificationToGroup(groupId).url,
      data: {
        spec: specificationId
      },
      authenticate: true
    })
  }

  copySpecificationToGroup(groupId: number, specificationId: number) {
    return this.jobService.postJob<{id: number}>({
      path: ROUTES.controllers.SpecificationService.copySpecificationToGroup(groupId).url,
      data: {
        spec: specificationId
      },
      authenticate: true
    }, JobService.ADMIN_ACTION_JSON_JOB)
  }

  removeSpecificationFromGroup(specificationId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.removeSpecificationFromGroup(specificationId).url,
      authenticate: true
    })
  }

  saveSpecificationOrder(domainId: number, groupIds: number[], groupOrders: number[], specIds: number[], specOrders: number[]) {
    const data: any = {
      domain_id: domainId
    }
    if (groupIds.length > 0) {
      data.group_ids = groupIds.join(',')
      data.group_orders = groupOrders.join(',')
    }
    if (specIds.length > 0) {
      data.specification_ids = specIds.join(',')
      data.specification_orders = specOrders.join(',')
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.saveSpecificationOrder().url,
      data: data,
      authenticate: true
    })
  }

  resetSpecificationOrder(domainId: number) {
    return this.restService.post<void>({
      path: ROUTES.controllers.SpecificationService.resetSpecificationOrder().url,
      data: {
        domain_id: domainId
      },
      authenticate: true
    })
  }

}
