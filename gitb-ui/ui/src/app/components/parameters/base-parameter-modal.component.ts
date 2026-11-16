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

import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {ParameterReference} from 'src/app/types/parameter-reference';
import {ParameterModalOptions} from './parameter-modal-options';
import {Parameter} from 'src/app/types/parameter';
import {Constants} from 'src/app/common/constants';
import {Utils} from 'src/app/common/utils';
import {Component, Input, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {ValidationState} from 'src/app/types/validation-state';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    template: '',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export abstract class BaseParameterModalComponent extends BaseComponent {

  @Input() parameter!: Partial<Parameter>
  @Input() options!: ParameterModalOptions

  protected readonly i18n = inject(I18nService)

  nameLabel = this.i18n.t('common.term.name')
  hasKey = false
  modalTitle!: string
  existingValues!: ParameterReference[]
  reservedKeys?: string[]
  hideInExport = false
  hideInRegistration!: boolean
  translatable = false
  validation = new ValidationState()

  constructor(
    private readonly dataService: DataService,
    protected readonly modalInstance: NgbActiveModal
  ) { super() }

  protected onInit(options: ParameterModalOptions) {
    if (options.nameLabel != undefined) this.nameLabel = options.nameLabel
    if (options.hasKey != undefined) this.hasKey = options.hasKey
    if (options.modalTitle != undefined) this.modalTitle = options.modalTitle
    this.existingValues = options.existingValues
		this.reservedKeys = options.reservedKeys
    this.translatable = options.translatable == true && this.dataService.dataTranslationsSupported
    if (options.hideInExport != undefined) this.hideInExport = options.hideInExport
		this.hideInRegistration = !this.dataService.configuration.registrationEnabled || (options.hideInRegistration != undefined && options.hideInRegistration)
  }

  saveDisabled() {
    return !(this.textProvided(this.parameter.name)
      && this.textProvided(this.parameter.kind)
      && (!this.hasKey || this.textProvided(this.parameter.testKey))
      && this.presetValuesValid()
      && this.dependencyValid()
    )
  }

	presetValuesValid() {
		if (Utils.isSimpleLikeKind(this.parameter.kind) && (this.parameter.hasPresetValues || this.parameter.kind == 'RADIO_BUTTON')) {
      if (this.parameter.presetValues == undefined || this.parameter.presetValues.length == 0) {
        return false
      } else {
        for (let v of this.parameter.presetValues!) {
          if (!this.textProvided(v.value) || !this.textProvided(v.label)) {
            return false
          }
        }
      }
    }
		return true
  }

	dependencyValid() {
    return !this.textProvided(this.parameter.dependsOn) || this.textProvided(this.parameter.dependsOnValue)
  }

	validName(nameValue: string) {
		const finder = (value: string) => {
			return this.existingValues.find((v) => {
				return (this.parameter.id == undefined || this.parameter.id != v.id) && v.name == value
      })
    }
		if (this.existingValues != undefined && finder.bind(this)(nameValue)) {
      this.validation.invalid('name', this.i18n.t('parameters.nameAlreadyDefined'))
			return false
    } else {
			return true
    }
  }

	validKey(keyValue: string) {
		let result = false
		if (this.hasKey) {
			if (this.existingValues != undefined && this.existingValues.find((param) => (this.parameter.id == undefined || this.parameter.id != param.id) && param.key == keyValue)) {
        this.validation.invalid('key', this.i18n.t('parameters.keyAlreadyDefined'))
      } else if (this.reservedKeys != undefined && this.reservedKeys.find((key) => key == keyValue)) {
        this.validation.invalid('key', this.i18n.t('parameters.keyReserved'))
      } else if (!Constants.VARIABLE_NAME_REGEX.test(keyValue)) {
        this.validation.invalid('key', this.i18n.t('parameters.keyInvalid'))
      } else {
				result = true
      }
    } else {
			result = true
    }
		return result
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  validate() {
    this.validation.clearErrors()
    if (!this.saveDisabled()) {
      const validName = this.validName(this.parameter.name!)
      const validKey = this.validKey(this.parameter.testKey!)
      return validName && validKey
    }
    return false
  }

}
