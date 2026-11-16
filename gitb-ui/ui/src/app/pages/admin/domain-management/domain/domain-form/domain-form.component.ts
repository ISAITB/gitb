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
import {Domain} from 'src/app/types/domain';

@Component({
    selector: 'app-domain-form',
    templateUrl: './domain-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class DomainFormComponent {

  @Input() domain!: Partial<Domain>
  @Input() animationsEnabled = true

  constructor(public readonly dataService: DataService) { }

  get shortNameTranslations(): Record<string, string> {
    return this.domain.translations?.['shortName'] ?? {}
  }

  set shortNameTranslations(translations: Record<string, string>) {
    this.domain.translations = { ...(this.domain.translations ?? {}), shortName: translations }
  }

  get fullNameTranslations(): Record<string, string> {
    return this.domain.translations?.['fullName'] ?? {}
  }

  set fullNameTranslations(translations: Record<string, string>) {
    this.domain.translations = { ...(this.domain.translations ?? {}), fullName: translations }
  }

  get descriptionTranslations(): Record<string, string> {
    return this.domain.translations?.['description'] ?? {}
  }

  set descriptionTranslations(translations: Record<string, string>) {
    this.domain.translations = { ...(this.domain.translations ?? {}), description: translations }
  }

  tagAdded(): void {
    this.domain.tagForCommunityAdmin = true
    this.domain.tagForTestBedAdmin = true
  }

}
