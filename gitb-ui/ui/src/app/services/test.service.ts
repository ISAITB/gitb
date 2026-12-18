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

import {Injectable} from '@angular/core';
import {map, mergeMap, Observable, of, share} from 'rxjs';
import {ROUTES} from '../common/global';
import {Actor} from '../types/actor';
import {FileParam} from '../types/file-param.type';
import {TestCaseDefinition} from '../types/test-case-definition';
import {UserInteractionInput} from '../types/user-interaction-input';
import {RestService} from './rest.service';
import {TestCaseDefinitionActors} from '../types/test-case-definition-actors';
import {ErrorDescription} from '../types/error-description';
import {Value} from '../types/value';
import {TestResultComments} from '../types/test-result-comments';
import {TestResultMinimal} from '../types/test-result-minimal';

@Injectable({
  providedIn: 'root'
})
export class TestService {

  constructor(
    private readonly restService: RestService
  ) { }

  subscribeToSessionUpdates(session: string, channelId: string) {
    return this.restService.post<void>({
        path: ROUTES.controllers.ServerEventService.subscribeToTestSession(session).url,
        params: {
            channel: channelId
        },
        authenticate: true
    })
  }

  unsubscribeFromSessionUpdates(session: string, channelId: string) {
    return this.restService.delete<void>({
        path: ROUTES.controllers.ServerEventService.unsubscribeFromTestSession(session).url,
        params: {
            channel: channelId
        },
        authenticate: true
    })
  }

  stop(session: string) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.stop(session).url,
        authenticate: true
    })
  }

  stopSessions(sessionIds: string[]) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.stopSessions().url,
        authenticate: true,
        data: {
          session_ids: JSON.stringify(sessionIds)
        }
    })
  }

  stopAll() {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.stopAll().url,
        authenticate: true
    })
  }

  stopAllCommunitySessions(communityId: number) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.stopAllCommunitySessions(communityId).url,
        authenticate: true
    })
  }

  stopAllOrganisationSessions(organisationId: number) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.stopAllOrganisationSessions(organisationId).url,
        authenticate: true
    })
  }

  getBinaryMetadata(data: string, isBase64: boolean) {
    return this.restService.post<{mimeType: string, extension: string}>({
        path: ROUTES.controllers.TestResultService.getBinaryMetadata().url,
        authenticate: true,
        data: {
            data: data,
            is_base64: isBase64
        }
    })
  }

  startHeadlessTestSessions(testCaseIds: number[], specId: number, systemId: number, actorId: number, sequential: boolean) {
    const data: any = {
      spec_id: specId,
      system_id: systemId,
      actor_id: actorId,
      sequential: sequential
    }
    if (testCaseIds != undefined && testCaseIds.length > 0) {
        data.test_case_ids = testCaseIds.join(',')
    }
    return this.restService.post<ErrorDescription|void>({
        path: ROUTES.controllers.TestService.startHeadlessTestSessions().url,
        authenticate: true,
        data: data
    })
  }

  getTestCaseDefinitionByDomain(testCase: number, domainId: number) {
    return this.restService.get<TestCaseDefinition>({
      path: ROUTES.controllers.TestService.getTestCaseDefinitionByDomain(testCase).url,
      authenticate: true,
      params: {
        domain: domainId
      }
    })
  }

  getTestCaseDefinitionByStatement(testCase: number, actorId: number, systemId: number, errorHandler?: (_: any) => Observable<any>) {
    return this.restService.get<TestCaseDefinition>({
      path: ROUTES.controllers.TestService.getTestCaseDefinitionByStatement(testCase).url,
      authenticate: true,
      errorHandler: errorHandler,
      params: {
        actor: actorId,
        system: systemId
      }
    })
  }

  getActorDefinitions(specificationId: number) {
    return this.restService.get<Actor[]>({
        path: ROUTES.controllers.TestService.getActorDefinitions().url,
        authenticate: true,
        params: {
          spec_id: specificationId
        }
    })
  }

  initiate(testCase: number) {
    return this.restService.post<Value|ErrorDescription>({
        path: ROUTES.controllers.TestService.initiate(testCase).url,
        authenticate: true
    })
  }

  configure(specId: number, session: string, systemId: number, actorId: number) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.configure(session).url,
        params: {
            spec_id: specId,
            system_id: systemId,
            actor_id: actorId
        },
        authenticate: true
    })
  }

  initiatePreliminary(session: string) {
    return this.restService.post<void>({
        path: ROUTES.controllers.TestService.initiatePreliminary(session).url,
        authenticate: true
    })
  }

  start(session: string) {
    return this.restService.post<ErrorDescription|void>({
        path: ROUTES.controllers.TestService.start(session).url,
        authenticate: true
    })
  }

  provideInput(session: string, step: string, inputs: UserInteractionInput[], admin?: boolean) {
    const inputsToSend: any[] = []
    let files: FileParam[] = []
    for (let input of inputs) {
      if (input.file) {
        input.file.forEach((file, index) => {
          inputsToSend.push({
            id: input.id,
            name: input.name,
            type: input.type,
            embeddingMethod: input.embeddingMethod,
            value: input.value,
            counter: index
          })
          files.push({param: `file_${input.id}_${index}`, data: file})
        })
      } else if (input.values) {
        input.values.forEach((value, index) => {
          inputsToSend.push({
            id: input.id,
            name: input.name,
            type: input.type,
            embeddingMethod: input.embeddingMethod,
            value: value,
            counter: index
          })
        })
      } else {
        inputsToSend.push({
          id: input.id,
          name: input.name,
          type: input.type,
          embeddingMethod: input.embeddingMethod,
          value: input.value
        })
      }
    }
    let path: string
    if (admin) {
      path = ROUTES.controllers.TestService.provideInputAdmin(session).url
    } else {
      path = ROUTES.controllers.TestService.provideInput(session).url
    }
    return this.restService.post<void>({
        path: path,
        data: {
            teststep: step,
            inputs: JSON.stringify(inputsToSend)
        },
        files: files,
        authenticate: true
    })
  }

  prepareTestCaseDisplayActors(testCase: TestCaseDefinition, specificationId: number|undefined): Observable<TestCaseDefinitionActors> {
    let actorData: Observable<TestCaseDefinitionActors>
    if (specificationId == undefined) {
      actorData = of(testCase.actors)
    } else {
      actorData = this.getActorDefinitions(specificationId).pipe(map((domainActors) => {
        for (let testCaseActor of testCase.actors.actor) {
          if (testCaseActor.name == undefined || testCaseActor.displayOrder == undefined) {
            // Lookup name and display order from domain data.
            const relevantDomainActor = domainActors.find((actorDef) => actorDef.actorId == testCaseActor.id)
            if (relevantDomainActor != undefined) {
              if (testCaseActor.name == undefined) {
                testCaseActor.name = relevantDomainActor.name
              }
              if (testCaseActor.displayOrder == undefined && relevantDomainActor.displayOrder != undefined) {
                testCaseActor.displayOrder = relevantDomainActor.displayOrder
              }
            }
          }
        }
        return testCase.actors
      }), share())
    }
    return actorData.pipe(
      mergeMap((actorDataToUse) => {
        actorDataToUse.actor.sort((a, b) => {
          if (a.displayOrder == undefined && b.displayOrder == undefined) return 0
          else if (a.displayOrder != undefined && b.displayOrder == undefined) return -1
          else if (a.displayOrder == undefined && b.displayOrder != undefined) return 1
          else return Number(a.displayOrder) - Number(b.displayOrder)
        })
        return of(actorDataToUse)
      }), share()
    )
  }

  getTestSessionComments(sessionId: string) {
    return this.restService.get<TestResultComments|undefined>({
      path: ROUTES.controllers.TestService.getTestSessionComments(sessionId).url,
      authenticate: true
    })
  }

  getTestSessionResultMinimal(sessionId: string) {
    return this.restService.get<TestResultMinimal|undefined>({
      path: ROUTES.controllers.RepositoryService.getTestSessionResultMinimal(sessionId).url,
      authenticate: true
    })
  }

  updateTestSessionUserComment(sessionId: string, comment: string|undefined) {
    return this.restService.post<TestResultComments|undefined>({
      path: ROUTES.controllers.TestService.updateTestSessionUserComment(sessionId).url,
      data: {
        comment: comment
      },
      authenticate: true
    })
  }

  updateTestSessionAdminComment(sessionId: string, comment: string|undefined, forcedResult: string|undefined, forcedOutputMessage: string|undefined, userCommentAllowed: boolean|undefined) {
    return this.restService.post<TestResultComments|undefined>({
      path: ROUTES.controllers.TestService.updateTestSessionAdminComment(sessionId).url,
      data: {
        comment: comment,
        result: forcedResult,
        output: forcedOutputMessage,
        allowed: userCommentAllowed
      },
      authenticate: true
    })
  }

  /** Sets (or, with flagId undefined, clears) the flag on a completed test session. */
  setTestSessionFlag(sessionId: string, flagId: number|undefined) {
    return this.restService.post<void>({
      path: ROUTES.controllers.TestService.setTestSessionFlag(sessionId).url,
      data: {
        flag_id: flagId
      },
      authenticate: true
    })
  }

}
