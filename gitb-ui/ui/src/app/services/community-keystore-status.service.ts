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

import {inject, Injectable, signal} from '@angular/core';
import {ConformanceService} from './conformance.service';

/**
 * Whether communities have a signing keystore configured. The report settings forms use it to warn that signatures will
 * not be included, and the digital signatures form keeps it up to date when the keystore is saved or deleted.
 */
@Injectable({
  providedIn: 'root'
})
export class CommunityKeystoreStatusService {

  private readonly conformanceService = inject(ConformanceService)
  private readonly status = signal<Record<number, boolean>>({})
  private readonly loading = new Set<number>()

  /** Whether the community has a keystore, or undefined while this is not yet known. */
  exists(communityId: number): boolean|undefined {
    return this.status()[communityId]
  }

  /** Loads the status of the community (once) unless it is already known. */
  ensureLoaded(communityId: number) {
    if (this.status()[communityId] === undefined && !this.loading.has(communityId)) {
      this.loading.add(communityId)
      this.conformanceService.getCommunityKeystoreInfo(communityId).subscribe((data) => {
        this.set(communityId, data != undefined)
      }).add(() => {
        this.loading.delete(communityId)
      })
    }
  }

  set(communityId: number, exists: boolean) {
    this.status.update(current => ({ ...current, [communityId]: exists }))
  }

}
