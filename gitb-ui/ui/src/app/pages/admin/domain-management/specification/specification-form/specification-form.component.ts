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

import {Component, Input, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {DataService} from 'src/app/services/data.service';
import {Specification} from 'src/app/types/specification';

import {MultiSelectConfig} from '../../../../../components/multi-select-filter/multi-select-config';
import {SpecificationGroup} from '../../../../../types/specification-group';
import {of} from 'rxjs';
import {FilterUpdate} from '../../../../../components/test-filter/filter-update';

@Component({
    selector: 'app-specification-form',
    templateUrl: './specification-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SpecificationFormComponent implements OnInit {

  private readonly i18n = inject(I18nService)

  @Input() specification!: Partial<Specification>
  @Input() communityId?: number

  groupSelectionConfig!: MultiSelectConfig<SpecificationGroup>

  constructor(
    public readonly dataService: DataService
  ) { }

  ngOnInit(): void {
    this.groupSelectionConfig = {
      name: "groupChoice",
      singleSelection: true,
      singleSelectionClearable: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      textField: "fname",
      filterLabel: this.i18n.t('common.term.optionalChoice'),
      loader: () => of(this.specification.groups!)
    }
  }

  get shortNameTranslations(): Record<string, string> {
    return this.specification.translations?.['shortName'] ?? {}
  }

  set shortNameTranslations(translations: Record<string, string>) {
    this.specification.translations = { ...(this.specification.translations ?? {}), shortName: translations }
  }

  get fullNameTranslations(): Record<string, string> {
    return this.specification.translations?.['fullName'] ?? {}
  }

  set fullNameTranslations(translations: Record<string, string>) {
    this.specification.translations = { ...(this.specification.translations ?? {}), fullName: translations }
  }

  get descriptionTranslations(): Record<string, string> {
    return this.specification.translations?.['description'] ?? {}
  }

  set descriptionTranslations(translations: Record<string, string>) {
    this.specification.translations = { ...(this.specification.translations ?? {}), description: translations }
  }

  get documentationTranslations(): Record<string, string> {
    return this.specification.translations?.['documentation'] ?? {}
  }

  set documentationTranslations(translations: Record<string, string>) {
    this.specification.translations = { ...(this.specification.translations ?? {}), documentation: translations }
  }

  groupChanged(event: FilterUpdate<SpecificationGroup>) {
    if (event.values.active.length == 0) {
      this.specification.group = undefined
    } else {
      this.specification.group = event.values.active[0].id
    }
  }

}
