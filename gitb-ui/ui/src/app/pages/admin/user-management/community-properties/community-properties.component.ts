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

import {Component, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {ActivatedRoute} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {CreateParameterModalComponent} from 'src/app/components/parameters/create-parameter-modal/create-parameter-modal.component';
import {CommunityService} from 'src/app/services/community.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {CustomProperty} from 'src/app/types/custom-property.type';
import {OrganisationParameter} from 'src/app/types/organisation-parameter';
import {DataTranslations} from 'src/app/types/data-translations';
import {Parameter} from 'src/app/types/parameter';
import {ParameterPresetValue} from 'src/app/types/parameter-preset-value';
import {ParameterReference} from 'src/app/types/parameter-reference';
import {SystemParameter} from 'src/app/types/system-parameter';
import {ParameterDetailsModalComponent} from 'src/app/components/parameters/parameter-details-modal/parameter-details-modal.component';
import {ActionMethods} from './action-methods';
import {PreviewParametersModalComponent} from 'src/app/modals/preview-parameters-modal/preview-parameters-modal.component';
import {RoutingService} from 'src/app/services/routing.service';
import {CdkDragDrop} from '@angular/cdk/drag-drop';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Utils} from 'src/app/common/utils';
import {ConfigurationDocumentationModalComponent} from 'src/app/modals/configuration-documentation-modal/configuration-documentation-modal.component';
import {LanguageService} from 'src/app/services/language.service';
import {Community} from 'src/app/types/community';
import {Observable, of, tap} from 'rxjs';

@Component({
    selector: 'app-community-properties',
    templateUrl: './community-properties.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityPropertiesComponent implements OnInit {

  organisationParameterStatus = {status: Constants.STATUS.PENDING}
  systemParameterStatus = {status: Constants.STATUS.PENDING}
  communityId!:number
  orderOrganisationParametersDisabled = true
  orderSystemParametersDisabled = true
  organisationReservedKeys = ['fullName', 'shortName']
  systemReservedKeys = ['fullName', 'shortName', 'version']
  organisationParameters: OrganisationParameter[] = []
  organisationParameterValues: ParameterReference[] = []
  systemParameters: SystemParameter[] = []
  systemParameterValues: ParameterReference[] = []
  orderOrganisationParametersPending = false
  orderSystemParametersPending = false
  draggingOrganisationParameter = false
  draggingSystemParameter = false

  organisationPropertiesCollapsed = false
  organisationPropertiesCollapseFinished = false
  systemPropertiesCollapsed = false
  systemPropertiesCollapseFinished = false
  previewOrganisationParametersPending = false
  previewSystemParametersPending = false
  propertiesRequiredInRegistration: boolean|undefined = undefined
  private previewCommunity?: Community
  organisationPropertyDocumentation?: string
  systemPropertyDocumentation?: string
  organisationPropertyDocumentationTranslations: Record<string, string> = {}
  systemPropertyDocumentationTranslations: Record<string, string> = {}

  Constants = Constants
  private readonly i18n = inject(I18nService)

  organisationPropertyMethods: ActionMethods = {
    create: this.communityService.createOrganisationParameter.bind(this.communityService),
    update: this.communityService.updateOrganisationParameter.bind(this.communityService),
    delete: this.communityService.deleteOrganisationParameter.bind(this.communityService),
    reload: this.loadOrganisationParameters.bind(this)
  }
  systemPropertyMethods: ActionMethods = {
    create: this.communityService.createSystemParameter.bind(this.communityService),
    update: this.communityService.updateSystemParameter.bind(this.communityService),
    delete: this.communityService.deleteSystemParameter.bind(this.communityService),
    reload: this.loadSystemParameters.bind(this)
  }

  constructor(
    public readonly dataService: DataService,
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    private readonly communityService: CommunityService,
    private readonly modalService: NgbModal,
    private readonly popupService: PopupService,
    private readonly languageService: LanguageService
  ) { }

  ngOnInit(): void {
    this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    this.loadOrganisationParameters()
    this.loadSystemParameters()
    this.loadPropertyDocumentation()
    this.routingService.communityParametersBreadcrumbs(this.communityId)
  }

  loadPropertyDocumentation() {
    // The documentation is loaded as recorded (not translated) with its translations.
    this.communityService.getPropertyDocumentationForEdit(this.communityId, 'organisation').subscribe((data) => {
      this.organisationPropertyDocumentation = data.documentation ? data.documentation : undefined
      this.organisationPropertyDocumentationTranslations = data.translations?.['organisationPropertyDocumentation'] ?? {}
    })
    this.communityService.getPropertyDocumentationForEdit(this.communityId, 'system').subscribe((data) => {
      this.systemPropertyDocumentation = data.documentation ? data.documentation : undefined
      this.systemPropertyDocumentationTranslations = data.translations?.['systemPropertyDocumentation'] ?? {}
    })
  }

  private manageDocumentation(documentation: string|undefined, translations: Record<string, string>, propertyType: 'organisation'|'system', onUpdate: (documentation?: string) => void, onTranslationsUpdate: (translations: Record<string, string>) => void) {
    const translatable = this.dataService.dataTranslationsSupported
    const modal = this.modalService.open(ConfigurationDocumentationModalComponent,{ modalDialogClass: 'modal-lg' })
    const modalInstance = modal.componentInstance as ConfigurationDocumentationModalComponent
    modalInstance.documentation = documentation
    modalInstance.translatable = translatable
    modalInstance.translations = { ...translations }
    modalInstance.saveFn = (newDocumentation: string, newTranslations: Record<string, string>) => this.communityService.updatePropertyDocumentation(this.communityId, propertyType, newDocumentation, translatable ? newTranslations : undefined)
    modalInstance.deleteFn = () => this.communityService.updatePropertyDocumentation(this.communityId, propertyType, undefined, translatable ? {} : undefined)
    modalInstance.documentationUpdate.subscribe((newDocumentation?: string) => {
      onUpdate(newDocumentation)
    })
    modalInstance.translationsUpdate.subscribe((newTranslations: Record<string, string>) => {
      onTranslationsUpdate(newTranslations)
    })
  }

  manageOrganisationDocumentation() {
    this.manageDocumentation(this.organisationPropertyDocumentation, this.organisationPropertyDocumentationTranslations, 'organisation',
      (doc) => this.organisationPropertyDocumentation = doc,
      (translations) => this.organisationPropertyDocumentationTranslations = translations)
  }

  manageSystemDocumentation() {
    this.manageDocumentation(this.systemPropertyDocumentation, this.systemPropertyDocumentationTranslations, 'system',
      (doc) => this.systemPropertyDocumentation = doc,
      (translations) => this.systemPropertyDocumentationTranslations = translations)
  }

  loadOrganisationParameters() {
    this.organisationParameters = []
    this.organisationParameterStatus.status = Constants.STATUS.PENDING
    this.communityService.getOrganisationParameters(this.communityId, undefined, undefined, true)
    .subscribe((data) => {
      this.organisationParameters = data
      this.organisationParameterValues = this.extractParameterReferences(data)
    }).add(() => {
      this.organisationParameterStatus.status = Constants.STATUS.FINISHED
    })
  }

  loadSystemParameters() {
    this.systemParameters = []
    this.systemParameterStatus.status = Constants.STATUS.PENDING
    this.communityService.getSystemParameters(this.communityId, undefined, undefined, true)
    .subscribe((data) => {
      this.systemParameters = data
      this.systemParameterValues = this.extractParameterReferences(data)
    }).add(() => {
      this.systemParameterStatus.status = Constants.STATUS.FINISHED
    })
  }

  kindLabel(property: CustomProperty) {
    return Utils.propertyKindLabel(property.kind)
  }

  extractParameterReferences<T extends CustomProperty>(properties: T[]): ParameterReference[] {
    const references: ParameterReference[] = []
    for (let item of properties) {
      const itemRef: Partial<ParameterReference> = {
        id: item.id, name: item.name, key: item.testKey, kind: item.kind
      }
      itemRef.hasPresetValues = false
      if (item.allowedValues != undefined) {
        itemRef.presetValues = JSON.parse(item.allowedValues)
        itemRef.hasPresetValues = itemRef.presetValues != undefined && itemRef.presetValues.length > 0
      }
      references.push(itemRef as ParameterReference)
    }
    return references
  }

  previewParameters<T extends CustomProperty>(title: string, parameters: T[], hasRegistrationCase: boolean, parameterType: 'organisation'|'system', documentation: string|undefined, documentationTranslations: Record<string, string>) {
    const modal = this.modalService.open(PreviewParametersModalComponent, { size: 'xl' })
    const modalInstance = modal.componentInstance as PreviewParametersModalComponent
    modalInstance.modalTitle = title
    modalInstance.parameters = parameters
    modalInstance.hasRegistrationCase = hasRegistrationCase
    modalInstance.parameterType = parameterType
    modalInstance.propertiesRequiredInRegistration = this.propertiesRequiredInRegistration === true
    modalInstance.documentation = documentation
    modalInstance.documentationTranslations = documentationTranslations
    modalInstance.communityId = this.communityId
    // The texts of the properties can be previewed in the languages of the community (by default in the language of the application).
    const languages = this.dataService.dataTranslationsSupported ? this.languageService.languagesForCommunity(this.previewCommunity) : []
    modalInstance.languages = languages
    modalInstance.language = languages.includes(this.i18n.language) ? this.i18n.language : this.languageService.defaultLanguage
  }

  private loadPreviewCommunity(): Observable<Community> {
    if (this.previewCommunity) {
      return of(this.previewCommunity)
    }
    return this.communityService.getCommunityById(this.communityId, false, false).pipe(
      tap((data) => {
        this.previewCommunity = data
        this.propertiesRequiredInRegistration = data.selfRegForceRequiredProperties
      })
    )
  }

  previewOrganisationParameters() {
    this.previewOrganisationParametersPending = true
    this.loadPreviewCommunity().subscribe(() => {
      this.previewParameters(this.i18n.t('admin.properties.organisationPreviewTitle'), this.organisationParameters, true, 'organisation', this.organisationPropertyDocumentation, this.organisationPropertyDocumentationTranslations)
    }).add(() => {
      this.previewOrganisationParametersPending = false
    })
  }

  previewSystemParameters() {
    this.previewSystemParametersPending = true
    this.loadPreviewCommunity().subscribe(() => {
      this.previewParameters(this.i18n.t('admin.properties.systemPreviewTitle'), this.systemParameters, false, 'system', this.systemPropertyDocumentation, this.systemPropertyDocumentationTranslations)
    }).add(() => {
      this.previewSystemParametersPending = false
    })
  }

  orderOrganisationParameters() {
    const ids: number[] = []
    for (let param of this.organisationParameters) {
      ids.push(param.id)
    }
    this.orderOrganisationParametersPending = true
    this.communityService.orderOrganisationParameters(this.communityId, ids)
    .subscribe(() => {
      this.popupService.success(this.i18n.t('admin.properties.orderSaved'))
    }).add(() => {
      this.orderOrganisationParametersDisabled = true
      this.orderOrganisationParametersPending = false
    })
  }

  orderSystemParameters() {
    const ids: number[] = []
    for (let param of this.systemParameters) {
      ids.push(param.id)
    }
    this.orderSystemParametersPending = true
    this.communityService.orderSystemParameters(this.communityId, ids)
    .subscribe(() => {
      this.popupService.success(this.i18n.t('admin.properties.orderSaved'))
    }).add(() => {
      this.orderSystemParametersDisabled = true
      this.orderSystemParametersPending = false
    })
  }

  addParameter(modalTitle: string, existingValues: ParameterReference[], reservedKeys: string[], methods: ActionMethods, propertyType: 'organisation'|'system', hideInRegistration: boolean) {
    const modalRef = this.modalService.open(CreateParameterModalComponent, { size: 'lg' })
    const modalInstance = modalRef.componentInstance as CreateParameterModalComponent
    modalInstance.options = {
      nameLabel: this.i18n.t('common.term.label'),
      notForTests: true,
      adminOnly: false,
      hasKey: true,
      hideInRegistration: hideInRegistration,
      translatable: true,
      modalTitle: modalTitle,
      confirmMessage: this.i18n.t('admin.properties.deleteConfirmMessage'),
      existingValues: existingValues,
      reservedKeys: reservedKeys
    }
    modalRef.closed.subscribe((parameter: Parameter) => {
      this.preparePresetValues(parameter)
      methods.create(parameter, this.communityId).subscribe(() => {
        methods.reload()
        this.popupService.success(this.i18n.t(propertyType == 'organisation' ? 'admin.properties.organisationCreated' : 'admin.properties.systemCreated'))
      })
    })
  }

  preparePresetValues(parameter: Parameter) {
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
      if (parameter.presetValues != undefined) {
        for (let value of parameter.presetValues) {
          const existingValue = checkedValues.find((v) => v.value == value.value)
          if (existingValue == undefined) {
            checkedValues.push({value: value.value, label: value.label})
            translations[Constants.ALLOWED_VALUE_TRANSLATION_PREFIX + value.value] = value.translations ?? {}
          }
        }
      }
      if (checkedValues.length > 0) {
        parameter.allowedValues = JSON.stringify(checkedValues)
        if (parameter.kind == 'CHECKBOX' && parameter.defaultValue != undefined) {
          // Keep only the default selections that are still defined as preset values.
          const defaults = Utils.checkboxPropertyValues(parameter.defaultValue).filter(d => checkedValues.some(v => v.value == d))
          parameter.defaultValue = defaults.length > 0 ? defaults.join(',') : undefined
        }
      }
    }
    parameter.translations = translations
  }

  addOrganisationParameter() {
    this.addParameter(this.i18n.t('admin.properties.createOrganisationTitle'), this.organisationParameterValues, this.organisationReservedKeys, this.organisationPropertyMethods, 'organisation', false)
  }

  addSystemParameter() {
    this.addParameter(this.i18n.t('admin.properties.createSystemTitle'), this.systemParameterValues, this.systemReservedKeys, this.systemPropertyMethods, 'system', true)
  }

  onParameterSelect(parameter: Parameter, existingValues: ParameterReference[], reservedKeys: string[], methods: ActionMethods, propertyType: 'organisation'|'system', hideInRegistration: boolean) {
    const parameterId = parameter.id
    const modalRef = this.modalService.open(ParameterDetailsModalComponent, { size: 'lg' })
    const modalInstance = modalRef.componentInstance as ParameterDetailsModalComponent
    modalInstance.parameter = parameter
    modalInstance.options = {
      nameLabel: this.i18n.t('common.term.label'),
      hasKey: true,
      hideInRegistration: hideInRegistration,
      translatable: true,
      modalTitle: this.i18n.t(propertyType == 'organisation' ? 'admin.properties.organisationDetailsTitle' : 'admin.properties.systemDetailsTitle'),
      confirmMessage: this.i18n.t('admin.properties.deleteConfirmMessage'),
      existingValues: existingValues,
      reservedKeys: reservedKeys
    }
    modalRef.closed.subscribe((parameter?: Parameter) => {
      if (parameter) {
        // Update
        this.preparePresetValues(parameter)
        methods.update(parameter, this.communityId).subscribe(() => {
          methods.reload()
          this.popupService.success(this.i18n.t(propertyType == 'organisation' ? 'admin.properties.organisationUpdated' : 'admin.properties.systemUpdated'))
        })
      } else {
        // Delete
        methods.delete(parameterId).subscribe(() => {
          methods.reload()
          this.popupService.success(this.i18n.t(propertyType == 'organisation' ? 'admin.properties.organisationDeleted' : 'admin.properties.systemDeleted'))
        })
      }
    })
  }

  onOrganisationParameterSelect(parameter: OrganisationParameter) {
    this.onParameterSelect(parameter, this.organisationParameterValues, this.organisationReservedKeys, this.organisationPropertyMethods, 'organisation', false)
  }

  onSystemParameterSelect(parameter: SystemParameter)  {
    this.onParameterSelect(parameter, this.systemParameterValues, this.systemReservedKeys, this.systemPropertyMethods, 'system', true)
  }

  cancel() {
    void this.routingService.toCommunity(this.communityId)
  }

  dropOrganisationParameter(event: CdkDragDrop<any>) {
    if (event.currentIndex != event.previousIndex) {
      this.organisationParameters.splice(event.currentIndex, 0, this.organisationParameters.splice(event.previousIndex, 1)[0]);
      this.orderOrganisationParametersDisabled = false
    }
  }

  dropSystemParameter(event: CdkDragDrop<any>) {
    if (event.currentIndex != event.previousIndex) {
      this.systemParameters.splice(event.currentIndex, 0, this.systemParameters.splice(event.previousIndex, 1)[0]);
      this.orderSystemParametersDisabled = false
    }
  }

  toggleOrganisationPropertiesCollapsed(value: boolean) {
    setTimeout(() => {
      this.organisationPropertiesCollapseFinished = value
    }, 1)
  }

  toggleSystemPropertiesCollapsed(value: boolean) {
    setTimeout(() => {
      this.systemPropertiesCollapseFinished = value
    }, 1)
  }
}
