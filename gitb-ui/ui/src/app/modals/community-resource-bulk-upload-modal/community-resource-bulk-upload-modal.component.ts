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

import {Component, inject, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {PopupService} from 'src/app/services/popup.service';
import {FileData} from 'src/app/types/file-data.type';
import {ResourceActions} from '../../components/resource-management-tab/resource-actions';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-community-resource-bulk-upload-modal',
    templateUrl: './community-resource-bulk-upload-modal.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityResourceBulkUploadModalComponent implements OnInit {

  private readonly i18n = inject(I18nService)

  @Input() actions!: ResourceActions

  title!: string
  uploadPending = false
  updateMatching = true
  file?: FileData

  constructor(
    private readonly modalInstance: NgbActiveModal,
    private readonly popupService: PopupService
  ) { }

  ngOnInit(): void {
    this.title = this.i18n.t(this.actions.systemScope ? 'resources.bulkUploadTitleSystem' : 'resources.bulkUploadTitleCommunity')
  }

  uploadEnabled() {
    return this.file != undefined && this.updateMatching != undefined
  }

  selectFile(file: FileData) {
    this.file = file
  }

  upload() {
    if (this.uploadEnabled()) {
      this.uploadPending = true
      this.actions.uploadBulk(this.file!, this.updateMatching)
      .subscribe((result) => {
        if (result.created == 0 && result.updated == 0) {
          this.popupService.warning(this.i18n.t('resources.bulkUploadNothingChanged'))
          this.modalInstance.close(false)
        } else {
          this.popupService.success(this.i18n.t('resources.bulkUploaded', {created: result.created, updated: result.updated}))
          this.modalInstance.close(true)
        }
      }).add(() => {
        this.uploadPending = false
      })
    }
  }

  cancel() {
    this.modalInstance.dismiss()
  }

  protected readonly Constants = Constants;
}
