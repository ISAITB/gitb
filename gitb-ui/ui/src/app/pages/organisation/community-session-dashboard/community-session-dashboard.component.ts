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

import { Component, ChangeDetectionStrategy } from '@angular/core';
import {BaseSessionDashboardComponent} from '../../sessions/base-session-dashboard.component';

@Component({
  selector: 'app-community-session-dashboard',
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './../../sessions/base-session-dashboard.component.html'
})
export class CommunitySessionDashboardComponent extends BaseSessionDashboardComponent {

  protected showActiveTestSessions(): boolean {
    return false
  }

  protected showTestSessionNavigationControls(): boolean {
    return false
  }

  protected showTestSessionDeleteControls() {
    return false
  }

  protected setBreadcrumbs() {
    this.routingService.communitySessionsBreadcrumbs()
  }

  protected includeCustomPropertyFilters(): boolean {
    return false
  }

  protected includeOrganisationFilter(): boolean {
    return true
  }

  protected showDeleteObsolete() {
    return false
  }

  protected showCopyApiPayload(): boolean {
    // An organisation's API key cannot be used to search the sessions of the whole community.
    return false
  }

}
