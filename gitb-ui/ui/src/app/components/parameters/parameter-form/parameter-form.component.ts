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

import {CdkDragDrop} from '@angular/cdk/drag-drop';
import {Component, Input, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {Constants} from 'src/app/common/constants';
import {Utils} from 'src/app/common/utils';
import {DataService} from 'src/app/services/data.service';
import {Parameter} from 'src/app/types/parameter';
import {ParameterReference} from 'src/app/types/parameter-reference';
import {ValidationState} from 'src/app/types/validation-state';

@Component({
    selector: 'app-parameter-form',
    templateUrl: './parameter-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ParameterFormComponent implements OnInit {

  @Input() nameLabel!: string
  @Input() parameter!: Partial<Parameter>
  @Input() hasKey!: boolean
  @Input() hideInExport!: boolean
  @Input() hideInRegistration!: boolean
  @Input() existingValues!: ParameterReference[]
  @Input() validation!: ValidationState
  /** Whether the name, description and labels of allowed values can be provided in other languages. */
  @Input() translatable = false

  Constants = Constants
  Utils = Utils
  defaultValues: string[] = []
  private readonly i18n = inject(I18nService)

  dependsOnTargets: ParameterReference[] = []
  dependsOnTargetsMap: {[key: string]: ParameterReference} = {}
  draggingPreset = false
  private pendingLastRowRemoval = false
  private pendingFocusAfterExpand = false

  constructor(
    public readonly dataService: DataService
  ) { }

  ngOnInit(): void {
		for (let v of this.existingValues) {
      if ((this.parameter.id == undefined || this.parameter.id != v.id) && Utils.isSimpleLikeKind(v.kind)) {
        this.dependsOnTargets.push(v)
        this.dependsOnTargetsMap[v.key] = v
      }
    }
    this.defaultValues = Utils.checkboxPropertyValues(this.parameter.defaultValue)
  }

  /**
   * Radio buttons always have preset values.
   */
  radioButtonSelected() {
    if (this.parameter.hasPresetValues && !this.parameter.presetValues?.length) {
      // Already expanded: only the first row is missing.
      this.parameter.presetValues = []
      this.addPresetValue()
    } else {
      this.presetValuesToggled(true)
    }
  }

  presetValuesTooltip(): string {
    if (this.parameter.kind == 'RADIO_BUTTON') {
      return this.i18n.t('parameters.presetValuesTooltipRadioButton')
    } else if (this.parameter.kind == 'CHECKBOX') {
      return this.i18n.t('parameters.presetValuesTooltipCheckbox')
    } else {
      return this.i18n.t('parameters.presetValuesTooltip')
    }
  }

  /**
   * A single checkbox (a checkbox property without preset values) has a true/false value.
   */
  get loneCheckbox(): boolean {
    return this.parameter.kind == 'CHECKBOX' && !this.parameter.hasPresetValues
  }

  loneCheckboxDefaultChanged(checked: boolean) {
    this.parameter.defaultValue = checked ? 'true' : undefined
  }

  get defaultValuesListSize(): number {
    return Math.min(Math.max(this.parameter.presetValues?.length ?? 0, 2), 5)
  }

  get defaultValueTooltipText(): string {
    if (this.parameter.kind == 'CHECKBOX' && this.parameter.hasPresetValues) {
      return this.i18n.t('parameters.defaultValueTooltipCheckbox')
    }
    return this.i18n.t('parameters.defaultValueTooltip')
  }

  checkboxDefaultsChanged(values: string[]) {
    this.defaultValues = values
    this.parameter.defaultValue = values.length > 0 ? values.join(',') : undefined
  }

  /**
   * A single checkbox target is expected to be true or false.
   */
  isLoneCheckboxTarget(target: ParameterReference): boolean {
    return target.kind == 'CHECKBOX' && !target.hasPresetValues
  }

  get nameTranslations(): Record<string, string> {
    return this.parameter.translations?.['name'] ?? {}
  }

  set nameTranslations(translations: Record<string, string>) {
    this.parameter.translations = { ...(this.parameter.translations ?? {}), name: translations }
  }

  get descriptionTranslations(): Record<string, string> {
    return this.parameter.translations?.['description'] ?? {}
  }

  set descriptionTranslations(translations: Record<string, string>) {
    this.parameter.translations = { ...(this.parameter.translations ?? {}), description: translations }
  }

  addPresetValue(focus = true) {
    this.parameter.presetValues!.push({value: '', label:'', translations: {}})
    if (focus) {
      this.dataService.focus('presetValue-'+(this.parameter.presetValues!.length - 1))
    }
  }

  presetValuesShown() {
    if (this.pendingFocusAfterExpand) {
      this.pendingFocusAfterExpand = false
      this.dataService.focus('presetValue-0')
    }
  }

  presetValuesToggled(checked: boolean) {
    if (checked) {
      if (this.parameter.presetValues == undefined) {
        this.parameter.presetValues = []
      }
      this.pendingLastRowRemoval = false
      if (this.parameter.presetValues.length == 0) {
        // Add the row first and expand once it is rendered.
        this.addPresetValue(false)
        this.pendingFocusAfterExpand = true
        setTimeout(() => this.parameter.hasPresetValues = true)
      } else {
        this.parameter.hasPresetValues = true
      }
    } else {
      this.parameter.hasPresetValues = false
    }
  }

  removePresetValue(index: number) {
    if (this.parameter.presetValues!.length == 1 && this.parameter.kind != 'RADIO_BUTTON' && this.parameter.hasPresetValues) {
      // Uncheck first and remove the row once the collapse has completed.
      this.pendingLastRowRemoval = true
      this.parameter.hasPresetValues = false
    } else {
      this.parameter.presetValues!.splice(index, 1)
    }
  }

  presetValuesHidden() {
    if (this.pendingLastRowRemoval) {
      this.pendingLastRowRemoval = false
      if (!this.parameter.hasPresetValues) {
        this.parameter.presetValues = []
      }
    }
  }

  dependsOnChanged() {
    if (this.parameter.dependsOn == undefined || this.parameter.dependsOn == '') {
      delete this.parameter.dependsOnValue
    }
  }

  dropPreset(event: CdkDragDrop<any>) {
    if (event.currentIndex != event.previousIndex && this.parameter.presetValues) {
      this.parameter.presetValues.splice(event.currentIndex, 0, this.parameter.presetValues.splice(event.previousIndex, 1)[0]);
    }
  }

}
