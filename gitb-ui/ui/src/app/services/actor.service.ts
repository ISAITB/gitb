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
import { ROUTES } from '../common/global';
import { RestService } from './rest.service';
import { JobService } from './job.service';
import { BadgesInfo } from '../components/manage-badges/badges-info';
import { DataService } from './data.service';
import { DataTranslations } from '../types/data-translations';

@Injectable({
  providedIn: 'root'
})
export class ActorService {

  constructor(
    private readonly restService: RestService,
    private readonly dataService: DataService,
    private readonly jobService: JobService
  ) { }

  deleteActor(actorId: number) {
    return this.jobService.deleteJob<void>({
      path: ROUTES.controllers.ActorService.deleteActor(actorId).url,
      authenticate: true
    }, JobService.ADMIN_ACTION_JOB)
  }

  updateActor(id: number, actorId: string, name: string, description: string|undefined, documentation: string|undefined, reportMetadata: string|undefined, defaultActor: boolean|undefined, hiddenActor: boolean|undefined, displayOrder: number|undefined, domainId: number, specificationId: number, badges: BadgesInfo, translations?: DataTranslations, archived?: boolean) {
    if (hiddenActor == undefined) hiddenActor = false
    if (defaultActor == undefined) defaultActor = false
    const data: any = {
      actor_id: actorId,
      name: name,
      description: description,
      documentation: documentation,
      metadata: reportMetadata,
      default: defaultActor,
      hidden: hiddenActor,
      archived: archived == true,
      domain_id: domainId,
      spec_id: specificationId
    }
    if (displayOrder != undefined) data.displayOrder = Number(displayOrder)
    if (translations != undefined) data.translations = JSON.stringify(translations)
    const files = this.dataService.parametersForBadgeUpdate(badges, data)
    return this.restService.post<void>({
      path: ROUTES.controllers.ActorService.updateActor(id).url,
      authenticate: true,
      data: data,
      files: files
    })
  }

  getPropertyDocumentation(actorId: number) {
    return this.restService.get<string>({
      path: ROUTES.controllers.ActorService.getPropertyDocumentation(actorId).url,
      authenticate: true,
      text: true
    })
  }

  /**
   * The documentation of the properties as recorded (not translated), with its translations, for editing.
   */
  getPropertyDocumentationForEdit(actorId: number) {
    return this.restService.get<{documentation?: string, translations: DataTranslations}>({
      path: ROUTES.controllers.ActorService.getPropertyDocumentationForEdit(actorId).url,
      authenticate: true
    })
  }

  updatePropertyDocumentation(actorId: number, documentation: string|undefined, translations?: DataTranslations) {
    const data: any = {
      documentation: documentation
    }
    if (translations != undefined) {
      data.translations = JSON.stringify(translations)
    }
    return this.restService.post<void>({
      path: ROUTES.controllers.ActorService.updatePropertyDocumentation(actorId).url,
      data: data,
      authenticate: true
    })
  }

}
