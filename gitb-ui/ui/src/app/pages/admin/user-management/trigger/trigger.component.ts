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

import {AfterViewInit, Component, EventEmitter, OnInit, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {ActivatedRoute} from '@angular/router';
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {CommunityService} from 'src/app/services/community.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {TriggerService} from 'src/app/services/trigger.service';
import {IdLabel} from 'src/app/types/id-label';
import {OrganisationParameter} from 'src/app/types/organisation-parameter';
import {SystemParameter} from 'src/app/types/system-parameter';
import {Trigger} from 'src/app/types/trigger';
import {Observable, of} from 'rxjs';
import {DomainParameter} from 'src/app/types/domain-parameter';
import {TriggerDataItem} from 'src/app/types/trigger-data-item';
import {ErrorDescription} from 'src/app/types/error-description';
import {CustomProperty} from 'src/app/types/custom-property.type';
import {RoutingService} from 'src/app/services/routing.service';
import {StatementParameterMinimal} from 'src/app/types/statement-parameter-minimal';
import {TestTriggerModalComponent} from './test-trigger-modal/test-trigger-modal.component';
import {BreadcrumbType} from 'src/app/types/breadcrumb-type';
import {ErrorService} from 'src/app/services/error.service';
import {ValidationState} from 'src/app/types/validation-state';
import {TriggerInfo} from 'src/app/types/trigger-info';
import {TriggerFireExpression} from '../../../../types/trigger-fire-expression';
import {TriggerFireExpressionModalComponent} from './trigger-fire-expression-modal/trigger-fire-expression-modal.component';
import {DomainParameterService} from '../../../../services/domain-parameter.service';
import {ServiceCallResultHandlerService} from '../../../../services/service-call-result-handler.service';
import {Utils} from 'src/app/common/utils';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {MultiSelectConfig} from '../../../../components/multi-select-filter/multi-select-config';
import {MultiSelectFilterComponentApi} from '../../../../components/multi-select-filter/multi-select-filter-component-api';

@Component({
    selector: 'app-trigger',
    templateUrl: './trigger.component.html',
    styleUrls: ['./trigger.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TriggerComponent extends BaseComponent implements OnInit, AfterViewInit {

  @ViewChild("domainParameterSelect") domainParameterSelect?: MultiSelectFilterComponentApi<DomainParameter>
  @ViewChild("organisationParameterSelect") organisationParameterSelect?: MultiSelectFilterComponentApi<OrganisationParameter>
  @ViewChild("systemParameterSelect") systemParameterSelect?: MultiSelectFilterComponentApi<SystemParameter>
  @ViewChild("statementParameterSelect") statementParameterSelect?: MultiSelectFilterComponentApi<StatementParameterMinimal>

  communityId!: number

  triggerId?: number
  update = false
  savePending = false
  testPending = false
  deletePending = false
  previewPending = false
  clearStatusPending = false
  statusTextOk = {id: 1, msg: this.i18n.t('admin.triggers.statusSuccess')}
  statusTextError = {id: 2, msg: this.i18n.t('admin.triggers.statusError')}
  statusTextUnknown = {id: 0, msg: this.i18n.t('common.term.none')}

  trigger: Partial<Trigger> = {}
  fireExpressions: TriggerFireExpression[] = []
  fireExpressionEmitters: EventEmitter<void>[] = []
  fireExpressionTypes: number[] = []
  fireConditionsTooltip = this.i18n.t('admin.triggers.fireConditionsTooltip')
  testValueForFireCondition = ''
  testValueTypeForFireCondition?: number
  testFireCondition = false
  testedFireCondition = false
  testedFireConditionMatches = false
  dataTypes!: IdLabel[]
  dataTypeMap!: {[key: number]: string}

  triggerData = {
    community: {dataType: Constants.TRIGGER_DATA_TYPE.COMMUNITY, visible: true, selected: false},
    organisation: {dataType: Constants.TRIGGER_DATA_TYPE.ORGANISATION, visible: true, selected: false},
    system: {dataType: Constants.TRIGGER_DATA_TYPE.SYSTEM, visible: true, selected: false},
    specification: {dataType: Constants.TRIGGER_DATA_TYPE.SPECIFICATION, visible: true, selected: false},
    actor: {dataType: Constants.TRIGGER_DATA_TYPE.ACTOR, visible: true, selected: false},
    organisationParameter: {dataType: Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER, visible: true, selected: false},
    systemParameter: {dataType: Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER, visible: true, selected: false},
    domainParameter: {dataType: Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER, visible: true, selected: false},
    statementParameter: {dataType: Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER, visible: true, selected: false},
    testSession: {dataType: Constants.TRIGGER_DATA_TYPE.TEST_SESSION, visible: true, selected: false},
    testReport: {dataType: Constants.TRIGGER_DATA_TYPE.TEST_REPORT, visible: true, selected: false}
  }
  validFireExpressionTypes = new Map<number, number[]>()
  Constants = Constants
  validation = new ValidationState()
  loaded = false
  viewInitialised = false
  domainParameterDataConfig!: MultiSelectConfig<DomainParameter>
  organisationParameterDataConfig!: MultiSelectConfig<OrganisationParameter>
  systemParameterDataConfig!: MultiSelectConfig<SystemParameter>
  statementParameterDataConfig!: MultiSelectConfig<StatementParameterMinimal>

  constructor(
    private readonly routingService: RoutingService,
    private readonly route: ActivatedRoute,
    private readonly modalService: NgbModal,
    private readonly triggerService: TriggerService,
    private readonly domainParameterService: DomainParameterService,
    private readonly conformanceService: ConformanceService,
    private readonly communityService: CommunityService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly popupService: PopupService,
    public readonly dataService: DataService,
    private readonly errorService: ErrorService,
    private readonly serviceCallResultHandlerService: ServiceCallResultHandlerService
  ) {
    super();
  }

  ngOnInit(): void {
    this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
    let triggerIdParam = this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.TRIGGER_ID)
    if (triggerIdParam != undefined) {
      this.triggerId = Number(triggerIdParam)
      this.update = true
    } else {
      this.trigger.serviceType = Constants.TRIGGER_SERVICE_TYPE.GITB
    }
    this.dataTypes = this.dataService.triggerDataTypes()
    this.dataTypeMap = this.dataService.idToLabelMap(this.dataTypes)
    // Set up the valid fire expression types
    this.addValidFireExpressionTypes([Constants.TRIGGER_EVENT_TYPE.ORGANISATION_CREATED, Constants.TRIGGER_EVENT_TYPE.ORGANISATION_UPDATED], [
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ORGANISATION_NAME
    ])
    this.addValidFireExpressionTypes([Constants.TRIGGER_EVENT_TYPE.SYSTEM_CREATED, Constants.TRIGGER_EVENT_TYPE.SYSTEM_UPDATED], [
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ORGANISATION_NAME,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SYSTEM_NAME
    ])
    this.addValidFireExpressionTypes([Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_CREATED, Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_UPDATED, Constants.TRIGGER_EVENT_TYPE.CONFORMANCE_STATEMENT_SUCCEEDED], [
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SPECIFICATION_NAME,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ACTOR_IDENTIFIER,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ORGANISATION_NAME,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SYSTEM_NAME
    ])
    this.addValidFireExpressionTypes([Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_FAILED, Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_SUCCEEDED, Constants.TRIGGER_EVENT_TYPE.TEST_SESSION_STARTED], [
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.TEST_CASE_IDENTIFIER,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.TEST_SUITE_IDENTIFIER,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SPECIFICATION_NAME,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ACTOR_IDENTIFIER,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.ORGANISATION_NAME,
      Constants.TRIGGER_FIRE_EXPRESSION_TYPE.SYSTEM_NAME
    ])
    // Set up selection lists for configuration properties.
    this.domainParameterDataConfig = {
      name: "domainParameters",
      textField: "name",
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.triggers.selectDomainProperties'),
      textDecorator: (item) => `(${this.parameterType(item)})`,
      loader: () => this.loadDomainParameters()
    }
    this.organisationParameterDataConfig = {
      name: "organisationParameters",
      textField: "name",
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.triggers.selectOrganisationProperties'),
      textDecorator: (item) => `(${this.parameterType(item)})`,
      loader: () => this.loadOrganisationParameters()
    }
    this.systemParameterDataConfig = {
      name: "systemParameters",
      textField: "name",
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.triggers.selectSystemProperties'),
      textDecorator: (item) => `(${this.parameterType(item)})`,
      loader: () => this.loadSystemParameters()
    }
    this.statementParameterDataConfig = {
      name: "statementParameters",
      textField: "name",
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.triggers.selectStatementProperties'),
      textDecorator: (item) => `(${this.parameterType(item)})`,
      loader: () => this.loadStatementParameters()
    }
    // Load trigger data.
    let trigger$: Observable<TriggerInfo|undefined> = of(undefined)
    if (this.update) {
      trigger$ = this.triggerService.getTriggerById(this.triggerId!)
    }
    trigger$.subscribe((data) => {
      if (this.update) {
        if (data) {
          this.trigger = data.trigger
          if (data.fireExpressions) {
            this.fireExpressions = data.fireExpressions
            this.fireExpressions.forEach(() => {
              this.fireExpressionEmitters.push(new EventEmitter<void>())
            })
          }
        }
        this.routingService.triggerBreadcrumbs(this.communityId, this.triggerId!, this.trigger.name!)
        if (this.trigger.latestResultOk != undefined) {
          if (this.trigger.latestResultOk) {
            this.applyStatusValues(this.statusTextOk)
          } else {
            this.applyStatusValues(this.statusTextError)
          }
        } else {
          this.applyStatusValues(this.statusTextUnknown)
        }
        if (data?.data != undefined) {
          const domainParameterIds: number[] = []
          const organisationParameterIds: number[] = []
          const systemParameterIds: number[] = []
          const statementParameterIds: number[] = []
          for (let item of data.data) {
            if (item.dataType == Constants.TRIGGER_DATA_TYPE.COMMUNITY) {
              this.triggerData.community.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.ORGANISATION) {
              this.triggerData.organisation.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.SYSTEM) {
              this.triggerData.system.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.SPECIFICATION) {
              this.triggerData.specification.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.ACTOR) {
              this.triggerData.actor.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.TEST_SESSION) {
              this.triggerData.testSession.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.TEST_REPORT) {
              this.triggerData.testReport.selected = true
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER) {
              this.triggerData.organisationParameter.selected = true
              organisationParameterIds.push(item.dataId)
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER) {
              this.triggerData.systemParameter.selected = true
              systemParameterIds.push(item.dataId)
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER) {
              this.triggerData.domainParameter.selected = true
              domainParameterIds.push(item.dataId)
            } else if (item.dataType == Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER) {
              this.triggerData.statementParameter.selected = true
              statementParameterIds.push(item.dataId)
            }
          }
          this.domainParameterSelect?.setSelectedItemIdsBeforeLoad(domainParameterIds)
          this.organisationParameterSelect?.setSelectedItemIdsBeforeLoad(organisationParameterIds)
          this.systemParameterSelect?.setSelectedItemIdsBeforeLoad(systemParameterIds)
          this.statementParameterSelect?.setSelectedItemIdsBeforeLoad(statementParameterIds)
        }
      } else {
        this.routingService.communityChildBreadcrumbs(this.communityId)
      }
      this.eventTypeChanged()
    }).add(() => {
      this.loaded = true
    })
  }

  ngAfterViewInit() {
    this.viewInitialised = true
  }

  private loadDomainParameters(): Observable<DomainParameter[]> {
    if (this.dataService.isCommunityAdmin && this.dataService.community!.domainId != undefined) {
      return this.domainParameterService.getDomainParameters(this.dataService.community!.domainId, false, false)
    } else if (this.dataService.isSystemAdmin) {
      return this.domainParameterService.getDomainParametersOfCommunity(this.communityId, false, false)
    } else {
      return of([])
    }
  }

  private loadOrganisationParameters(): Observable<OrganisationParameter[]> {
    return this.communityService.getOrganisationParameters(this.communityId)
  }

  private loadSystemParameters(): Observable<SystemParameter[]> {
    return this.communityService.getSystemParameters(this.communityId)
  }

  private loadStatementParameters(): Observable<StatementParameterMinimal[]> {
    return this.conformanceService.getStatementParametersOfCommunity(this.communityId)
  }

  private addValidFireExpressionTypes(eventTypes: number[], expressionTypes: number[]): void {
    eventTypes.forEach((eventType) => {
      this.validFireExpressionTypes.set(eventType, expressionTypes)
    })
  }

  saveDisabled() {
    return !(
      this.loaded && !this.savePending && !this.deletePending && this.textProvided(this.trigger.name) && this.textProvided(this.trigger.url) && this.trigger.eventType != undefined && this.trigger.serviceType != undefined
    )
  }

  deleteDisabled() {
    return !(
      this.loaded && !this.savePending && !this.deletePending
    )
  }

  previewDisabled() {
    return this.trigger.eventType == undefined || this.previewPending
  }

  clearStatusDisabled() {
    return this.saveDisabled() || this.clearStatusPending
  }

  supportsFireCondition(): boolean {
    return this.trigger.eventType != undefined && this.validFireExpressionTypes.has(this.trigger.eventType)
  }

  fireExpressionsToSave(): TriggerFireExpression[]|undefined {
    if (this.supportsFireCondition()) {
      return this.fireExpressions
    } else {
      return undefined
    }
  }

  dataItemsToSave() {
    const dataItems: TriggerDataItem[] = []
    if (this.triggerData.community.visible && this.triggerData.community.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.COMMUNITY, dataId: -1})
    }
    if (this.triggerData.organisation.visible && this.triggerData.organisation.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.ORGANISATION, dataId: -1})
    }
    if (this.triggerData.system.visible && this.triggerData.system.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.SYSTEM, dataId: -1})
    }
    if (this.triggerData.specification.visible && this.triggerData.specification.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.SPECIFICATION, dataId: -1})
    }
    if (this.triggerData.actor.visible && this.triggerData.actor.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.ACTOR, dataId: -1})
    }
    if (this.triggerData.testSession.visible && this.triggerData.testSession.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.TEST_SESSION, dataId: -1})
    }
    if (this.triggerData.testReport.visible && this.triggerData.testReport.selected) {
      dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.TEST_REPORT, dataId: -1})
    }
    if (this.triggerData.organisationParameter.visible && this.triggerData.organisationParameter.selected) {
      this.organisationParameterSelect?.getSelectedItemIds().forEach(item => {
        dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.ORGANISATION_PARAMETER, dataId: item})
      })
    }
    if (this.triggerData.systemParameter.visible && this.triggerData.systemParameter.selected) {
      this.systemParameterSelect?.getSelectedItemIds().forEach(item => {
        dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.SYSTEM_PARAMETER, dataId: item})
      })
    }
    if (this.triggerData.domainParameter.visible && this.triggerData.domainParameter.selected) {
      this.domainParameterSelect?.getSelectedItemIds().forEach(item => {
        dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.DOMAIN_PARAMETER, dataId: item})
      })
    }
    if (this.triggerData.statementParameter.visible && this.triggerData.statementParameter.selected) {
      this.statementParameterSelect?.getSelectedItemIds().forEach(item => {
        dataItems.push({dataType: Constants.TRIGGER_DATA_TYPE.STATEMENT_PARAMETER, dataId: item})
      })
    }
    return dataItems
  }

  save() {
    if (!this.saveDisabled()) {
      this.validation.clearErrors()
      this.savePending = true
      let callResult: Observable<ErrorDescription|undefined>
      if (this.update) {
        callResult = this.triggerService.updateTrigger(this.triggerId!, this.trigger.name!, this.trigger.description, this.trigger.operation, this.trigger.active, this.trigger.url!, this.trigger.eventType!, this.trigger.serviceType!, this.communityId, this.dataItemsToSave(), this.fireExpressionsToSave())
      } else {
        callResult = this.triggerService.createTrigger(this.trigger.name!, this.trigger.description, this.trigger.operation, this.trigger.active, this.trigger.url!, this.trigger.eventType!, this.trigger.serviceType!, this.communityId, this.dataItemsToSave(), this.fireExpressionsToSave())
      }
      callResult.subscribe((data) => {
        if (this.isErrorDescription(data)) {
          this.validation.applyError(data)
        } else {
          if (this.update) {
            this.popupService.success(this.i18n.t('admin.triggers.updated'))
            this.dataService.breadcrumbUpdate({id: this.triggerId, type: BreadcrumbType.trigger, label: this.trigger.name})
          } else {
            this.back()
            this.popupService.success(this.i18n.t('admin.triggers.created'))
          }
        }
      }).add(() => {
        this.savePending = false
      })
    }
  }

  delete() {
    this.validation.clearErrors()
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.triggers.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.deletePending = true
      this.triggerService.deleteTrigger(this.triggerId!)
      .subscribe(() => {
        this.back()
        this.popupService.success(this.i18n.t('admin.triggers.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  back() {
    void this.routingService.toCommunity(this.communityId, Constants.TAB.COMMUNITY.TRIGGERS)
  }

  testEndpoint() {
    this.testPending = true
    this.triggerService.testTriggerEndpoint(this.trigger.url!, this.trigger.serviceType!, this.communityId)
    .subscribe((result) => {
      this.serviceCallResultHandlerService.handleResult(result)
    }).add(() => {
      this.testPending = false
    })
  }

  preview() {
    this.previewPending = true
    this.triggerService.preview(this.trigger.operation, this.trigger.serviceType!, this.dataItemsToSave(), this.communityId)
    .subscribe((result) => {
      const modal = this.modalService.open(TestTriggerModalComponent, { size: 'lg' })
      const modalInstance = modal.componentInstance as TestTriggerModalComponent
      modalInstance.request = result.message
      modalInstance.communityId = this.communityId
      modalInstance.url = this.trigger.url
      modalInstance.serviceType = this.trigger.serviceType!
    }).add(() => {
      this.previewPending = false
    })
  }

  clearStatus() {
    this.clearStatusPending = true
    this.triggerService.clearStatus(this.trigger.id!)
    .subscribe(() => {
      this.trigger.latestResultOk = undefined
      this.applyStatusValues(this.statusTextUnknown)
      this.popupService.success(this.i18n.t('admin.triggers.statusCleared'))
    }).add(() => {
      this.clearStatusPending = false
    })
  }

  popupErrors(errorJson: string|undefined) {
    let arrayToUse: string[]|undefined
    if (errorJson != undefined) {
      const output = JSON.parse(errorJson)
      arrayToUse = output.texts
    }
    this.errorService.popupErrorsArray(arrayToUse)
  }

  viewLatestErrors() {
    this.popupErrors(this.trigger.latestResultOutput)
  }

  applyStatusValues(statusToApply: {id: number, msg: string}) {
    this.trigger.status = statusToApply.id
    this.trigger.statusText = statusToApply.msg
  }

  eventTypeChanged() {
    let eventType: number|undefined
    this.fireExpressionTypes = []
    this.testValueTypeForFireCondition = undefined
    if (this.trigger.eventType != undefined) {
      eventType = this.trigger.eventType
      if (this.supportsFireCondition()) {
        this.fireExpressionTypes = this.validFireExpressionTypes.get(eventType)!
        this.testValueTypeForFireCondition = this.fireExpressionTypes[0]
        // Keep only the expressions that are valid for the new event type
        this.fireExpressions = this.fireExpressions.filter((expression) => this.fireExpressionTypes.find((type) => type == expression.expressionType) != undefined)
      } else {
        this.fireExpressions = []
      }
    } else {
      this.fireExpressions = []
    }
    this.triggerData.community.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.community.dataType)
    this.triggerData.organisation.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.organisation.dataType)
    this.triggerData.system.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.system.dataType)
    this.triggerData.specification.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.specification.dataType)
    this.triggerData.actor.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.actor.dataType)
    this.triggerData.testSession.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.testSession.dataType)
    this.triggerData.testReport.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.testReport.dataType)
    this.triggerData.organisationParameter.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.organisationParameter.dataType)
    this.triggerData.systemParameter.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.systemParameter.dataType)
    this.triggerData.domainParameter.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.domainParameter.dataType)
    this.triggerData.statementParameter.visible = eventType == undefined || this.dataService.triggerDataTypeAllowedForEvent(eventType, this.triggerData.statementParameter.dataType)
  }

  parameterType(parameter: CustomProperty|DomainParameter|StatementParameterMinimal) {
    // Domain parameters use "HIDDEN" rather than "SECRET" for the same kind of value.
    const kind = parameter.kind == 'HIDDEN' ? 'SECRET' : parameter.kind
    parameter.kindLabel = Utils.propertyKindLabel(kind).toLowerCase()
    return parameter.kindLabel
  }

  private showFireExpressionForm(fireExpression: TriggerFireExpression, existingIndex?: number) {
    const modal = this.modalService.open(TriggerFireExpressionModalComponent, { size: 'lg' })
    const modalInstance = modal.componentInstance as TriggerFireExpressionModalComponent
    modalInstance.fireExpression = fireExpression
    modalInstance.expressionTypes = this.fireExpressionTypes
    modal.closed.subscribe((expression: TriggerFireExpression) => {
      if (existingIndex != undefined) {
        // Update
        this.fireExpressions[existingIndex] = expression
        setTimeout(() => {
          this.fireExpressionEmitters[existingIndex].emit()
        }, 1)
      } else {
        this.fireExpressions.push(expression)
        this.fireExpressionEmitters.push(new EventEmitter<void>())
      }
      // Clear the test status (if any)
      this.testFireConditionWithSampleValue()
    })
  }

  addFireCondition() {
    const defaultFireExpression = {
      expression: '',
      expressionType: this.fireExpressionTypes[0],
      notMatch: false
    }
    this.showFireExpressionForm(defaultFireExpression)
  }

  editFireExpression(expressionIndex: number) {
    this.showFireExpressionForm(this.fireExpressions[expressionIndex], expressionIndex)
  }

  deleteFireExpression(expressionIndex: number) {
    this.fireExpressions.splice(expressionIndex, 1)
    this.fireExpressionEmitters.splice(expressionIndex, 1)
    if (this.fireExpressions.length == 0) {
      this.testFireCondition = false
      this.testedFireCondition = false
      this.testedFireConditionMatches = false
      this.testValueForFireCondition = ''
    }
    // Update the test status (if any)
    this.testFireConditionWithSampleValue()
  }

  testFireConditionWithSampleValue() {
    this.testedFireCondition = false
    this.testedFireConditionMatches = false
    if (this.testFireCondition && this.textProvided(this.testValueForFireCondition)) {
      let matches = true
      const applicableExpressions = this.fireExpressions.filter((v) => v.expressionType == this.testValueTypeForFireCondition)
      for (const expression of applicableExpressions) {
        const expressionMatches = new RegExp(expression.expression).test(this.testValueForFireCondition)
        if ((!expressionMatches && !expression.notMatch) || (expressionMatches && expression.notMatch)) {
          matches = false
          break
        }
      }
      this.testedFireCondition = true
      this.testedFireConditionMatches = matches
    }
  }

  selectTestExpressionType(index: number) {
    this.testValueTypeForFireCondition = this.fireExpressionTypes[index]
    this.testFireConditionWithSampleValue()
  }

}
