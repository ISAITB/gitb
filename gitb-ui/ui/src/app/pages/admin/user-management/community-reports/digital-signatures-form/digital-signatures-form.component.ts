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

import {ChangeDetectionStrategy, Component, inject, Input, OnInit} from '@angular/core';
import {saveAs} from 'file-saver';
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {CommunityKeystoreStatusService} from 'src/app/services/community-keystore-status.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {PopupService} from 'src/app/services/popup.service';
import {CommunityKeystore} from 'src/app/types/community-keystore';
import {FileData} from 'src/app/types/file-data.type';

/** The keystore with the signing certificate used to sign the PDF reports of a community. */
@Component({
    selector: 'app-digital-signatures-form',
    templateUrl: './digital-signatures-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class DigitalSignaturesFormComponent extends BaseComponent implements OnInit {

  @Input() communityId!: number

  private readonly confirmationDialogService = inject(ConfirmationDialogService)
  private readonly conformanceService = inject(ConformanceService)
  private readonly popupService = inject(PopupService)
  private readonly keystoreStatus = inject(CommunityKeystoreStatusService)

  loaded = false
  settings: Partial<CommunityKeystore> = {}
  keystoreExists = false
  keystoreDefined = false
  savePending = false
  testPending = false
  deletePending = false
  downloadPending = false
  updatePasswords = false

  /** The form is created when its entry is first selected: the keystore information is loaded then. */
  ngOnInit(): void {
    this.conformanceService.getCommunityKeystoreInfo(this.communityId).subscribe((data) => {
      this.applyKeystore(data)
    }).add(() => {
      this.loaded = true
    })
  }

  private applyKeystore(keystore?: CommunityKeystore) {
    this.clearAlerts()
    if (keystore) {
      this.settings = keystore
      this.keystoreDefined = true
      this.keystoreExists = true
      this.updatePasswords = false
    } else {
      this.settings = {}
      this.keystoreDefined = false
      this.keystoreExists = false
      this.updatePasswords = true
    }
    this.keystoreStatus.set(this.communityId, this.keystoreExists)
  }

  keystoreSettingsOk() {
    return this.settings != undefined && this.settings.keystoreType != undefined && this.keystoreDefined && (!this.updatePasswords || (this.textProvided(this.settings.keystorePassword) && this.textProvided(this.settings.keyPassword)))
  }

  getKeystoreName() {
    if (this.settings.keystoreFile != undefined) {
      return this.settings.keystoreFile.name
    } else if (this.keystoreDefined) {
      let fileName = 'keystore'
      if (this.settings.keystoreType == 'JKS') {
        fileName += '.jks'
      } else if (this.settings.keystoreType == 'JCEKS') {
        fileName += '.jceks'
      } else if (this.settings.keystoreType == 'PKCS12') {
        fileName += '.p12'
      }
      return fileName
    } else {
      return undefined
    }
  }

  uploadKeystore(file: FileData) {
    if (file != undefined) {
      this.settings.keystoreFile = file.file
      this.keystoreDefined = true
    }
  }

  downloadKeystore() {
    this.clearAlerts()
    const fileName = this.getKeystoreName()
    if (this.settings.keystoreFile != undefined) {
      // Uploaded now.
      saveAs(this.settings.keystoreFile, fileName)
    } else {
      // Download from server.
      this.downloadPending = true
      this.conformanceService.downloadCommunityKeystore(this.communityId)
      .subscribe((data) => {
        const blobData = new Blob([data], {type: 'application/octet-stream'})
        saveAs(blobData, fileName)
      }).add(() => {
        this.downloadPending = false
      })
    }
  }

  deleteKeystore() {
    this.clearAlerts()
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.keystore.deleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE).subscribe(() => {
      this.deletePending = true
      this.conformanceService.deleteCommunityKeystore(this.communityId).subscribe(() => {
        this.applyKeystore(undefined)
        this.popupService.success(this.i18n.t('admin.keystore.deleted'))
      }).add(() => {
        this.deletePending = false
      })
    })
  }

  testKeystore() {
    this.clearAlerts()
    this.testPending = true
    this.conformanceService.testCommunityKeystore(this.communityId, this.settings)
    .subscribe((result) => {
      if (result?.level == "warning") {
        this.addAlertWarning(result.problem)
      } else if (result?.level == "error") {
        this.addAlertError(result.problem)
      } else {
        this.addAlertSuccess(this.i18n.t('admin.keystore.configurationCorrect'))
      }
    }).add(() => {
      this.testPending = false
    })
  }

  save() {
    this.clearAlerts()
    this.savePending = true
    this.conformanceService.saveCommunityKeystore(this.communityId, this.settings).subscribe(() => {
      // Reload to show the saved state (the uploaded file and the passwords are no longer pending).
      this.keystoreStatus.set(this.communityId, true)
      this.popupService.success(this.i18n.t('admin.keystore.updated'))
      this.conformanceService.getCommunityKeystoreInfo(this.communityId).subscribe((data) => {
        this.applyKeystore(data)
      })
    }).add(() => {
      this.savePending = false
    })
  }

  protected readonly Constants = Constants;

}
