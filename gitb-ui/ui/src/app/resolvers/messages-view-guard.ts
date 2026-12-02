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
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree } from '@angular/router';
import { mergeMap, Observable, of } from 'rxjs';
import { DataService } from '../services/data.service';
import { RoutingService } from '../services/routing.service';
import { ProfileResolver } from './profile-resolver';
import { ErrorService } from '../services/error.service';

/**
 * Guard for the "My messages" page, that is not available to organisation users of communities that don't allow
 * internal messages.
 */
@Injectable({
  providedIn: 'root'
})
export class MessagesViewGuard  {

  constructor(
    private readonly dataService: DataService,
    private readonly errorService: ErrorService,
    private readonly routingService: RoutingService,
    private readonly profileResolver: ProfileResolver
  ) {}

  canActivate(
    route: ActivatedRouteSnapshot,
    state: RouterStateSnapshot): Observable<boolean | UrlTree> | Promise<boolean | UrlTree> | boolean | UrlTree {
      return this.userLoaded(state).pipe(
        mergeMap(() => {
          if (this.dataService.internalMessagesAvailable()) {
            return of(true)
          } else {
            return this.errorService.showUnauthorisedAccessError().pipe(
              mergeMap(() => {
                return this.routingService.toHome()
              })
            )
          }
        })
      )
  }

  private userLoaded(state: RouterStateSnapshot): Observable<any> {
    if (this.dataService.user?.id && this.dataService.community) {
      // The ID property of the user is set only after all information on the user had been loaded.
      return of(true)
    } else {
      return this.profileResolver.resolveData(state)
    }
  }

}
