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

import {Component, EventEmitter, Input, OnInit, Output, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {ParameterData} from '../endpoint-details/parameter-data';
import {ParameterReference} from 'src/app/types/parameter-reference';
import {CdkDragDrop} from '@angular/cdk/drag-drop';
import {Parameter} from 'src/app/types/parameter';
import {DataTranslations} from 'src/app/types/data-translations';
import {ParameterPresetValue} from 'src/app/types/parameter-preset-value';
import {EndpointParameter} from 'src/app/types/endpoint-parameter';
import {ParameterDetailsModalComponent} from 'src/app/components/parameters/parameter-details-modal/parameter-details-modal.component';
import {ParameterService} from 'src/app/services/parameter.service';
import {PopupService} from 'src/app/services/popup.service';
import {Constants} from 'src/app/common/constants';
import {CreateParameterModalComponent} from 'src/app/components/parameters/create-parameter-modal/create-parameter-modal.component';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {NgbModal, NgbTooltip} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from 'src/app/common/utils';
import {ActorService} from 'src/app/services/actor.service';
import {ConfigurationDocumentationModalComponent} from 'src/app/modals/configuration-documentation-modal/configuration-documentation-modal.component';

@Component({
    selector: 'app-endpoint-parameter-tab-content',
    templateUrl: './endpoint-parameter-tab-content.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class EndpointParameterTabContentComponent implements OnInit {

  private readonly i18n = inject(I18nService)

  @Input() actorId!: number
  @Input() endpointId?: number
  @Input() parametersLoaded!: EventEmitter<EndpointParameter[]|undefined>
  @Input() manageEndpoints = false
  @Input() manageDocumentation = false

  @Output() createEndpoint = new EventEmitter<any>()

  dataStatus = {status: Constants.STATUS.PENDING}
  orderParametersDisabled = true
  orderPending = false
  draggingParameter = false
  parameters: ParameterData[] = []
  parameterValues: ParameterReference[] = []
  actorPropertyDocumentation?: string
  actorPropertyDocumentationTranslations: Record<string, string> = {}
  Constants = Constants

  constructor(
    private readonly modalService: NgbModal,
    private readonly parameterService: ParameterService,
    private readonly popupService: PopupService,
    private readonly conformanceService: ConformanceService,
    private readonly actorService: ActorService,
    public readonly dataService: DataService
  ) {
  }

  ngOnInit(): void {
    this.parametersLoaded.subscribe((endpointParameters) => {
      this.prepareParameters(endpointParameters)
    })
    if (this.manageDocumentation) {
      // The documentation is loaded as recorded (not translated) with its translations.
      this.actorService.getPropertyDocumentationForEdit(this.actorId).subscribe((data) => {
        this.actorPropertyDocumentation = data.documentation ? data.documentation : undefined
        this.actorPropertyDocumentationTranslations = data.translations?.['propertyDocumentation'] ?? {}
      })
    }
  }

  manageActorDocumentation() {
    const translatable = this.dataService.dataTranslationsSupported
    const modal = this.modalService.open(ConfigurationDocumentationModalComponent, { modalDialogClass: 'modal-lg' })
    const modalInstance = modal.componentInstance as ConfigurationDocumentationModalComponent
    modalInstance.documentation = this.actorPropertyDocumentation
    modalInstance.translatable = translatable
    modalInstance.translations = { ...this.actorPropertyDocumentationTranslations }
    modalInstance.saveFn = (documentation: string, translations: Record<string, string>) => this.actorService.updatePropertyDocumentation(this.actorId, documentation, translatable ? { propertyDocumentation: translations } : undefined)
    modalInstance.deleteFn = () => this.actorService.updatePropertyDocumentation(this.actorId, undefined, translatable ? { propertyDocumentation: {} } : undefined)
    modalInstance.documentationUpdate.subscribe((documentation?: string) => {
      this.actorPropertyDocumentation = documentation
    })
    modalInstance.translationsUpdate.subscribe((translations: Record<string, string>) => {
      this.actorPropertyDocumentationTranslations = translations
    })
  }

  private prepareParameters(endpointParameters: EndpointParameter[]|undefined) {
    this.dataStatus.status = Constants.STATUS.PENDING
    this.parameters = []
    this.parameterValues = []
    if (endpointParameters != undefined && endpointParameters.length > 0) {
      for (let e of endpointParameters) {
        const p: Partial<ParameterData> = e
        p.kindLabel = this.kindLabel(e.kind)
        p.useLabel = e.use == 'R'
        p.adminOnlyLabel = !e.adminOnly
        p.notForTestsLabel = !e.notForTests
        this.parameters.push(p as ParameterData)
        const itemRef: Partial<ParameterReference> = {id: e.id, name: e.name, key: e.testKey, kind: e.kind}
        itemRef.hasPresetValues = false
        if (p.allowedValues != undefined) {
          itemRef.presetValues = JSON.parse(p.allowedValues)
          itemRef.hasPresetValues = itemRef.presetValues != undefined && itemRef.presetValues.length > 0
        }
        this.parameterValues.push(itemRef as ParameterReference)
      }
    }
    this.dataStatus.status = Constants.STATUS.FINISHED
  }

  private loadEndpointData() {
    if (this.endpointId) {
      this.conformanceService.getEndpoints([this.endpointId])
      .subscribe((data) => {
        if (data && data.length > 0) {
          this.prepareParameters(data[0].parameters)
        }
      })
    }
  }

	addParameter() {
    const modal = this.modalService.open(CreateParameterModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as CreateParameterModalComponent
    modalInstance.options = {
      hideInExport: true,
      hideInRegistration: true,
      hasKey: true,
      translatable: true,
      existingValues: this.parameterValues
    }
    modal.closed.subscribe((parameter: Parameter) => {
      this.preparePresetValues(parameter)
      this.conformanceService.createParameter(parameter.name, parameter.testKey, parameter.desc, parameter.use, parameter.kind, parameter.adminOnly, parameter.notForTests, parameter.hidden, parameter.allowedValues, parameter.dependsOn, parameter.dependsOnValue, parameter.defaultValue, this.endpointId, this.actorId, this.dataService.dataTranslationsSupported ? parameter.translations : undefined)
      .subscribe((result) => {
        if (this.endpointId == undefined) {
          this.endpointId = result.endpoint
        }
        this.loadEndpointData()
        this.popupService.success(this.i18n.t('parameters.created'))
      })
    })
  }

	onParameterSelect(parameter: EndpointParameter) {
    const parameterId = parameter.id
    const modal = this.modalService.open(ParameterDetailsModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as ParameterDetailsModalComponent
    modalInstance.parameter = parameter
    modalInstance.options = {
      hideInExport: true,
      hideInRegistration: true,
      hasKey: true,
      translatable: true,
      existingValues: this.parameterValues
    }
    modal.closed.subscribe((parameter?: Parameter) => {
      if (parameter) {
        // Update
        if (this.endpointId) {
          this.preparePresetValues(parameter)
          this.parameterService.updateParameter(parameter.id, parameter.name, parameter.testKey, parameter.desc, parameter.use, parameter.kind, parameter.adminOnly, parameter.notForTests, parameter.hidden, parameter.allowedValues, parameter.dependsOn, parameter.dependsOnValue, parameter.defaultValue, this.endpointId, this.dataService.dataTranslationsSupported ? parameter.translations : undefined)
            .subscribe(() => {
              this.loadEndpointData()
              this.popupService.success(this.i18n.t('parameters.updated'))
            })
        }
      } else {
        // Delete
        this.parameterService.deleteParameter(parameterId)
          .subscribe(() => {
            this.loadEndpointData()
            this.popupService.success(this.i18n.t('parameters.deleted'))
          })
      }
    })
  }

	orderParameters() {
    if (this.endpointId) {
      this.orderPending = true
      const ids: number[] = []
      for (let param of this.parameters) {
        ids.push(param.id)
      }
      this.parameterService.orderParameters(this.endpointId, ids)
      .subscribe(() => {
        this.popupService.success(this.i18n.t('parameters.orderSaved'))
      }).add(() => {
        this.orderParametersDisabled = true
        this.orderPending = false
      })
    }
  }

  dropParameter(event: CdkDragDrop<any>) {
    if (event.currentIndex != event.previousIndex) {
      this.parameters.splice(event.currentIndex, 0, this.parameters.splice(event.previousIndex, 1)[0]);
      this.orderParametersDisabled = false
    }
  }

	private preparePresetValues(parameter: Parameter) {
		parameter.allowedValues = undefined
		// The translations of the labels of allowed values are provided by value (replacing those loaded).
		const translations: DataTranslations = {}
		for (const field of Object.keys(parameter.translations ?? {})) {
			if (!field.startsWith(Constants.ALLOWED_VALUE_TRANSLATION_PREFIX)) {
				translations[field] = parameter.translations![field]
			}
		}
		if (Utils.isSimpleLikeKind(parameter.kind) && parameter.hasPresetValues) {
			const checkedValues: ParameterPresetValue[] = []
			for (let value of parameter.presetValues!) {
				const existingValue = checkedValues.find((v) => v.value == value.value)
				if (existingValue == undefined) {
					checkedValues.push({value: value.value, label: value.label})
					translations[Constants.ALLOWED_VALUE_TRANSLATION_PREFIX + value.value] = value.translations ?? {}
        }
      }
			parameter.allowedValues = JSON.stringify(checkedValues)
			if (parameter.kind == 'CHECKBOX' && parameter.defaultValue != undefined) {
				// Keep only the default selections that are still defined as preset values.
				const defaults = Utils.checkboxPropertyValues(parameter.defaultValue).filter(d => checkedValues.some(v => v.value == d))
				parameter.defaultValue = defaults.length > 0 ? defaults.join(',') : undefined
			}
    }
		parameter.translations = translations
  }

  private kindLabel(kind: string) {
    return Utils.propertyKindLabel(kind)
  }

  addEndpoint() {
    if (this.manageEndpoints) {
      this.createEndpoint.emit()
    }
  }

  protected mouseDownOnDragButton(pop: NgbTooltip) {
    pop.close()
    pop.disableTooltip = true
  }

  protected mouseOutOnDragButton(pop: NgbTooltip) {
    setTimeout(() => {
      pop.disableTooltip = false
    }, 50)
  }
}
