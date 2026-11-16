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

import {Component, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {DomainParameter} from 'src/app/types/domain-parameter';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {FileData} from 'src/app/types/file-data.type';
import {ParameterFormData} from './parameter-form-data';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {ValidationState} from 'src/app/types/validation-state';
import {DomainParameterService} from '../../services/domain-parameter.service';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-create-edit-domain-parameter-modal',
    templateUrl: './create-edit-domain-parameter-modal.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CreateEditDomainParameterModalComponent extends BaseComponent implements OnInit {

  @Input() domainParameter!: Partial<DomainParameter>
  @Input() domainId!: number

  pending = false
  savePending = false
  deletePending = false
  initialFileName?: string
  formData: ParameterFormData = {
    showUpdateValue: false,
    updateValue: false
  }
  title!: string
  fileName?: string
  validation = new ValidationState()

  constructor(
    private readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly modalInstance: NgbActiveModal,
    private readonly domainParameterService: DomainParameterService,
    private readonly confirmationDialogService: ConfirmationDialogService
  ) { super() }

  ngOnInit(): void {
		this.domainParameter = structuredClone(this.domainParameter)
		if (this.domainParameter.id == undefined) {
			this.domainParameter.inTests = true
    }
		this.formData.initialKind = this.domainParameter.kind
		this.formData.showUpdateValue = this.domainParameter.id != undefined && this.formData.initialKind == 'HIDDEN'
		this.formData.updateValue = this.formData.initialKind != 'HIDDEN'

		if (this.domainParameter.id != undefined && this.domainParameter.kind == 'BINARY') {
			delete this.domainParameter.value
			const extension = this.dataService.extensionFromMimeType(this.domainParameter.contentType)
			this.initialFileName =  this.domainParameter.name+extension
    }

		if (this.domainParameter.id != undefined) {
			this.title = this.i18n.t('parameters.update')
    } else {
			this.title = this.i18n.t('parameters.create')
    }
  }

  saveAllowed() {
    return !this.pending && this.textProvided(this.domainParameter.name) && this.domainParameter.kind != undefined && (
      (this.domainParameter.kind == 'SIMPLE' && this.textProvided(this.domainParameter.value)) ||
      (this.domainParameter.kind == 'BINARY' && (this.formData.file != undefined || (this.domainParameter.id != undefined && this.initialFileName != undefined))) ||
      (this.domainParameter.kind == 'HIDDEN' && (!this.formData.updateValue || this.textProvided(this.formData.hiddenValue)))
    )
  }

  save() {
    if (this.saveAllowed()) {
      this.validation.clearErrors()
      if (!Constants.VARIABLE_NAME_REGEX.test(this.domainParameter.name!)) {
        this.validation.invalid('name', this.i18n.t('parameters.nameInvalid'))
      } else {
        this.pending = true
        this.savePending = true
        if (this.domainParameter.id != undefined) {
          // Update
          let valueToSave: string|File|undefined
          if (this.domainParameter.kind == 'HIDDEN' && this.formData.updateValue) {
            valueToSave = this.formData.hiddenValue!
          } else if (this.domainParameter.kind == 'BINARY' && this.formData.file != undefined) {
            valueToSave = this.formData.file
          } else if (this.domainParameter.kind == 'SIMPLE') {
            valueToSave = this.domainParameter.value!
          }
          this.domainParameterService.updateDomainParameter(this.domainParameter.id, this.domainParameter.name!, this.domainParameter.description, valueToSave, this.domainParameter.kind!, this.domainParameter.inTests, this.domainId)
          .subscribe((data) => {
            if (this.isErrorDescription(data)) {
              this.validation.applyError(data)
            } else {
              this.modalInstance.close()
              this.popupService.success(this.i18n.t('parameters.updated'))
            }
          }).add(() => {
            this.pending = false
            this.savePending = false
          })
        } else {
          // Create
          let valueToSave: string|File
          if (this.domainParameter.kind == 'HIDDEN') {
            valueToSave = this.formData.hiddenValue!
          } else if (this.domainParameter.kind == 'BINARY') {
            valueToSave = this.formData.file!
          } else {
            valueToSave = this.domainParameter.value!
          }
          this.domainParameterService.createDomainParameter(this.domainParameter.name!, this.domainParameter.description, valueToSave, this.domainParameter.kind!, this.domainParameter.inTests, this.domainId)
          .subscribe((data) => {
            if (this.isErrorDescription(data)) {
              this.validation.applyError(data)
            } else {
              this.modalInstance.close()
              this.popupService.success(this.i18n.t('parameters.created'))
            }
          }).add(() => {
            this.pending = false
            this.savePending = false
          })
        }
      }
    }
  }

  delete() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('parameters.deleteConfirm'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      this.pending = true
      this.deletePending = true
      this.domainParameterService.deleteDomainParameter(this.domainParameter.id!, this.domainId)
      .subscribe(() => {
        this.modalInstance.close()
        this.popupService.success(this.i18n.t('parameters.deleted'))
      }).add(() => {
        this.pending = false
        this.deletePending = false
      })
    })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  onFileSelect(file: FileData) {
    this.fileName = file.name
    this.formData.file = file.file
  }

  showFileName() {
    return this.fileName != undefined || this.initialFileName != undefined
  }

  getFileName() {
    let name = ''
    if (this.fileName != undefined) {
      name = this.fileName
    } else if (this.initialFileName != undefined) {
      name = this.initialFileName!
    }
    return name
  }

  download() {
    if (this.formData.file) {
      saveAs(this.formData.file, this.getFileName())
    } else {
      this.domainParameterService.downloadDomainParameterFile(this.domainId, this.domainParameter.id!)
      .subscribe((data) => {
        const blobData = new Blob([data], {type: this.domainParameter.contentType})
        saveAs(blobData, this.getFileName())
      })
    }
  }

}
