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

import {AfterViewInit, Component, ElementRef, Input, OnInit, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {BaseComponent} from '../../pages/base-component.component';
import {TestServiceWithParameter} from '../../types/test-service-with-parameter';
import {ConfirmationDialogService} from '../../services/confirmation-dialog.service';
import {DomainParameterService} from '../../services/domain-parameter.service';
import {PopupService} from '../../services/popup.service';
import {Constants} from '../../common/constants';
import {ValidationState} from '../../types/validation-state';
import {Id} from '../../types/id';
import {DataService} from '../../services/data.service';
import {ServiceCallResultHandlerService} from '../../services/service-call-result-handler.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
  selector: 'app-create-edit-test-service-modal',
  standalone: false,
  changeDetection: ChangeDetectionStrategy.Eager,
  templateUrl: './create-edit-test-service-modal.component.html'
})
export class CreateEditTestServiceModalComponent extends BaseComponent implements OnInit, AfterViewInit {

  @Input() testService!: Partial<TestServiceWithParameter>
  @Input() domainId!: number
  @Input() updateMatching = false

  @ViewChild("nameField") nameField?: ElementRef;
  title!: string
  pending = false
  savePending = false
  testPending = false
  deletePending = false
  endpointSectionCollapsed = false
  additionalInfoSectionCollapsed = false
  validation = new ValidationState()
  hasBasicAuthentication!: boolean
  hasTokenAuthentication!: boolean
  hasHttpHeaderAuthentication!: boolean
  hasExistingBasicAuthentication!: boolean
  hasExistingTokenAuthentication!: boolean
  hasExistingHttpHeaderAuthentication!: boolean
  isUpdate!: boolean
  updateBasicAuthPassword!: boolean
  updateTokenAuthPassword!: boolean
  updateHttpHeaderAuthValue!: boolean
  basicAuthPasswordMask!: string
  tokenAuthPasswordMask!: string
  httpHeaderAuthName?: string
  httpHeaderAuthValueMask!: string
  apiKeyUpdatePending = false

  constructor(
    private readonly modalInstance: NgbActiveModal,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly domainParameterService: DomainParameterService,
    private readonly popupService: PopupService,
    public readonly dataService: DataService,
    private readonly serviceCallResultHandlerService: ServiceCallResultHandlerService
  ) { super(); }

  ngAfterViewInit(): void {
    setTimeout(() => {
      if (this.nameField != undefined) {
        this.nameField.nativeElement.focus();
      }
    })
  }

  ngOnInit(): void {
    this.testService = structuredClone(this.testService)
    if (this.testService.service == undefined) {
      this.testService.service = {
        id: 0,
        serviceType: Constants.TEST_SERVICE_TYPE.VALIDATION,
        apiType: Constants.TEST_SERVICE_API_TYPE.REST,
        parameter: 0,
        monitor: true
      }
    }
    this.isUpdate = this.testService.service?.id != 0
    this.hasBasicAuthentication = this.isUpdate && this.textProvided(this.testService.service.authBasicUsername)
    this.hasTokenAuthentication = this.isUpdate && this.textProvided(this.testService.service.authTokenUsername)
    this.hasHttpHeaderAuthentication = this.isUpdate && this.textProvided(this.testService.service.authHttpHeaderName)
    this.hasExistingBasicAuthentication = this.hasBasicAuthentication
    this.hasExistingTokenAuthentication = this.hasTokenAuthentication
    this.hasExistingHttpHeaderAuthentication = this.hasHttpHeaderAuthentication
    this.basicAuthPasswordMask = this.hasBasicAuthentication?'*****':''
    this.tokenAuthPasswordMask = this.hasTokenAuthentication?'*****':''
    this.httpHeaderAuthValueMask = this.httpHeaderAuthValueMask?'*****':''
    this.updateBasicAuthPassword = !this.isUpdate || !this.hasExistingBasicAuthentication
    this.updateTokenAuthPassword = !this.isUpdate || !this.hasExistingTokenAuthentication
    this.updateHttpHeaderAuthValue = !this.isUpdate || !this.hasExistingHttpHeaderAuthentication
    this.httpHeaderAuthName = this.testService.service?.authHttpHeaderName
    if (this.testService.service.authTokenPasswordType == undefined) {
      this.testService.service.authTokenPasswordType = Constants.TEST_SERVICE_AUTH_TOKEN_PASSWORD_TYPE.DIGEST
    }
    if (this.testService.parameter == undefined) {
      this.testService.parameter = {
        id: 0,
        name: "",
        inTests: true,
        isTestService: true,
        kind: "SIMPLE",
        value: ""
      }
    }
    if (this.testService.service?.id! != 0) {
      this.title = this.i18n.t('testService.updateTitle')
    } else {
      this.title = this.i18n.t('testService.registerTitle')
    }
  }

  saveAllowed() {
    return !this.pending && this.textProvided(this.testService.parameter!.name) && this.serviceSettingsOk()
  }

  serviceSettingsOk() {
    return this.textProvided(this.testService.parameter?.value) && this.authSettingsOk()
  }

  validateData(serviceData: Partial<TestServiceWithParameter>): boolean {
    let nameCheck = Constants.VARIABLE_NAME_REGEX.test(serviceData.parameter!.name!)
    if (!nameCheck) {
      this.validation.invalid('name', this.i18n.t('testService.identifierInvalid'))
    }
    let addressCheck = this.validateServiceData(serviceData)
    return nameCheck && addressCheck
  }

  validateServiceData(serviceData: Partial<TestServiceWithParameter>): boolean {
    if (!this.isValidAbsoluteHttpUrl(serviceData.parameter?.value)) {
      this.validation.invalid("value", this.i18n.t('testService.addressInvalid'))
      return false
    }
    return true
  }

  private authSettingsOk() {
    return (!this.hasBasicAuthentication || (this.textProvided(this.testService.service!.authBasicUsername)
            && ((!this.updateBasicAuthPassword && this.hasExistingBasicAuthentication) || (this.updateBasicAuthPassword && this.textProvided(this.testService.service!.authBasicPassword)))))
        && (!this.hasTokenAuthentication || (this.textProvided(this.testService.service!.authTokenUsername)
            && ((!this.updateTokenAuthPassword && this.hasExistingTokenAuthentication) || (this.updateTokenAuthPassword && this.textProvided(this.testService.service!.authTokenPassword)))))
        && (!this.hasHttpHeaderAuthentication || (this.textProvided(this.testService.service!.authHttpHeaderName)
            && ((!this.updateHttpHeaderAuthValue && this.hasExistingHttpHeaderAuthentication) || (this.updateHttpHeaderAuthValue && this.textProvided(this.testService.service!.authHttpHeaderValue)))))
  }

  private doCreate(serviceData: TestServiceWithParameter, updateExistingParameter: boolean) {
    this.domainParameterService.createTestService(serviceData, this.domainId, updateExistingParameter)
      .subscribe((data) => {
        if (this.isErrorDescription(data)) {
          this.validation.applyError(data)
        } else if (this.isMatchingParameterId(data)) {
          this.confirmationDialogService.confirmed(this.i18n.t('testService.matchingParameterTitle'), this.i18n.t('testService.matchingParameterCreateMessage'), this.i18n.t('common.button.replace'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.REPLACE)
            .subscribe(() => {
              this.doCreate(serviceData, true)
            })
        } else {
          this.modalInstance.close()
          this.popupService.success(this.i18n.t('testService.registered'))
        }
      }).add(() => {
      this.pending = false
      this.savePending = false
    })
  }

  private doUpdate(serviceData: TestServiceWithParameter, updateExistingParameter: boolean) {
    this.domainParameterService.updateTestService(serviceData, this.domainId, updateExistingParameter)
      .subscribe((data) => {
        if (this.isErrorDescription(data)) {
          this.validation.applyError(data)
        } else if (this.isMatchingParameterId(data)) {
          this.confirmationDialogService.confirmed(this.i18n.t('testService.matchingParameterTitle'), this.i18n.t('testService.matchingParameterUpdateMessage'), this.i18n.t('common.button.replace'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.REPLACE)
            .subscribe(() => {
              this.doUpdate(serviceData, true)
            })
        } else {
          this.modalInstance.close()
          this.popupService.success(this.i18n.t('testService.updated'))
        }
      }).add(() => {
      this.pending = false
      this.savePending = false
    })
  }

  private prepareServiceDataForSubmission() {
    const serviceData = structuredClone(this.testService) as TestServiceWithParameter
    if (this.hasBasicAuthentication) {
      if (!this.updateBasicAuthPassword) {
        serviceData.service.authBasicPassword = undefined
      }
    } else {
      serviceData.service.authBasicUsername = undefined
      serviceData.service.authBasicPassword = undefined
    }
    if (this.hasTokenAuthentication) {
      if (!this.updateTokenAuthPassword) {
        serviceData.service.authTokenPassword = undefined
      }
    } else {
      serviceData.service.authTokenUsername = undefined
      serviceData.service.authTokenPassword = undefined
      serviceData.service.authTokenPasswordType = undefined
    }
    return serviceData
  }

  save() {
    if (this.saveAllowed()) {
      this.validation.clearErrors()
      if (this.validateData(this.testService)) {
        const serviceData = this.prepareServiceDataForSubmission()
        this.pending = true
        this.savePending = true
        if (this.testService.service!.id != 0) {
          // Update
          this.doUpdate(serviceData, this.updateMatching)
        } else {
          // Create
          this.doCreate(serviceData, this.updateMatching)
        }
      }
    }
  }

  delete() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('testService.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
      .subscribe(() => {
        this.pending = true
        this.deletePending = true
        this.domainParameterService.deleteTestService(this.domainId, this.testService.service?.id!)
          .subscribe(() => {
            this.modalInstance.close()
            this.popupService.success(this.i18n.t('testService.deleted'))
          }).add(() => {
          this.pending = false
          this.deletePending = false
        })
      })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  updateApiKey(): void {
    this.confirmationDialogService.confirmed(this.i18n.t('common.dialog.confirmUpdate'), this.i18n.t('testService.apiKeyUpdateConfirmMessage'), this.i18n.t('common.button.update'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.RESET)
    .subscribe(() => {
      this.apiKeyUpdatePending = true
      this.domainParameterService.updateTestServiceApiKey(this.domainId, this.testService.service!.id!)
      .subscribe((newApiKey) => {
        this.testService.service!.apiKey = newApiKey
        this.popupService.success(this.i18n.t('testService.apiKeyUpdated'))
      }).add(() => {
        this.apiKeyUpdatePending = false
      })
    })
  }

  private isMatchingParameterId(obj: Id|any): obj is Id {
    return obj != undefined && ((obj as Id).id != undefined)
  }

  test() {
    this.validation.clearErrors()
    if (this.serviceSettingsOk() && this.validateServiceData(this.testService)) {
      const serviceData = this.prepareServiceDataForSubmission()
      this.testPending = true
      this.domainParameterService.testTestService(serviceData, this.domainId).subscribe((result) => {
        this.serviceCallResultHandlerService.handleResult(result)
      }).add(() => {
        this.pending = false
        this.testPending = false
      })
    }
  }

}
