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

import {Component, Input, ChangeDetectionStrategy} from '@angular/core';
import {DataService} from 'src/app/services/data.service';
import {Actor} from 'src/app/types/actor';

@Component({
    selector: 'app-actor-form',
    templateUrl: './actor-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ActorFormComponent {

  @Input() actor!: Partial<Actor>
  @Input() communityId?: number

  constructor(
    public readonly dataService: DataService
  ) { }

  /** Whether the actor is archived, because of its own setting or that of its specification. */
  get archived(): boolean {
    return this.actor.specificationArchived == true || this.actor.actorArchived == true
  }

  get nameTranslations(): Record<string, string> {
    return this.actor.translations?.['name'] ?? {}
  }

  set nameTranslations(translations: Record<string, string>) {
    this.actor.translations = { ...(this.actor.translations ?? {}), name: translations }
  }

  get descriptionTranslations(): Record<string, string> {
    return this.actor.translations?.['description'] ?? {}
  }

  set descriptionTranslations(translations: Record<string, string>) {
    this.actor.translations = { ...(this.actor.translations ?? {}), description: translations }
  }

  get documentationTranslations(): Record<string, string> {
    return this.actor.translations?.['documentation'] ?? {}
  }

  set documentationTranslations(translations: Record<string, string>) {
    this.actor.translations = { ...(this.actor.translations ?? {}), documentation: translations }
  }

}
