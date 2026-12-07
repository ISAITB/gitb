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
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {map, Observable} from 'rxjs';
import {Constants} from '../../common/constants';
import {MultiSelectConfig} from '../../components/multi-select-filter/multi-select-config';
import {FilterUpdate} from '../../components/test-filter/filter-update';
import {ConfirmationDialogService} from '../../services/confirmation-dialog.service';
import {I18nService} from '../../services/i18n.service';
import {OrganisationService} from '../../services/organisation.service';
import {PopupService} from '../../services/popup.service';
import {SystemService} from '../../services/system.service';
import {noTestSetupCopyOptions} from '../../types/test-setup-copy-options';

/** An organisation or system that can serve as the source of a copy. */
interface CopySource {
  id: number
  fname: string
}

/**
 * Copies the test setup of another organisation or system to the one identified by the targetId input. The modal is
 * closed with the copied options once the copy completes.
 */
@Component({
  selector: 'app-copy-test-setup-modal',
  standalone: false,
  templateUrl: './copy-test-setup-modal.component.html',
  changeDetection: ChangeDetectionStrategy.Eager
})
export class CopyTestSetupModalComponent implements OnInit {

  /** The ID of the organisation or system to copy to. */
  @Input() targetId!: number
  /** Set when copying to an organisation: its community. */
  @Input() communityId?: number
  /** Set when copying to a system: its organisation. */
  @Input() organisationId?: number

  protected readonly Constants = Constants
  forOrganisation = false
  pending = false
  sourceId?: number
  options = noTestSetupCopyOptions()
  sourceConfig!: MultiSelectConfig<CopySource>
  private readonly i18n = inject(I18nService)

  constructor(
    private readonly modalInstance: NgbActiveModal,
    private readonly organisationService: OrganisationService,
    private readonly systemService: SystemService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly popupService: PopupService
  ) {
  }

  ngOnInit(): void {
    this.forOrganisation = this.organisationId == undefined
    this.sourceConfig = {
      name: 'copySource',
      textField: 'fname',
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t(this.forOrganisation ? 'admin.testSetupCopy.selectOrganisation' : 'admin.testSetupCopy.selectSystem'),
      loader: () => this.loadSources()
    }
  }

  private loadSources(): Observable<CopySource[]> {
    const sources$: Observable<{ id?: number, fname?: string }[]> = this.forOrganisation
      ? this.organisationService.getOrganisationsByCommunity(this.communityId!)
      : this.systemService.getSystemsByOrganisation(this.organisationId!)
    return sources$.pipe(
      map((data) => data.filter(x => Number(x.id) != this.targetId) as CopySource[])
    )
  }

  sourceSelected(event: FilterUpdate<CopySource>) {
    this.sourceId = event.values.active.length > 0 ? event.values.active[0].id : undefined
  }

  copyDisabled() {
    const nothingToCopy = this.forOrganisation
      ? !this.options.organisationProperties && !this.options.systems
      : !this.options.systemProperties && !this.options.statements
    return this.pending || this.sourceId == undefined || nothingToCopy
  }

  /** The confirmation warns about the data that will be removed, depending on what is being copied. */
  private confirmationMessage() {
    if (this.forOrganisation && this.options.systems) {
      return this.i18n.t('admin.testSetupCopy.confirmSystemsMessage')
    } else if (!this.forOrganisation && this.options.statements) {
      return this.i18n.t('admin.testSetupCopy.confirmStatementsMessage')
    } else {
      return this.i18n.t('admin.testSetupCopy.confirmMessage')
    }
  }

  copy() {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('admin.testSetupCopy.confirmTitle'), this.confirmationMessage(), this.i18n.t('common.button.copy'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.COPY)
      .subscribe(() => {
        this.pending = true
        const copy$ = this.forOrganisation
          ? this.organisationService.copyTestSetup(this.targetId, this.sourceId!, this.options)
          : this.systemService.copyTestSetup(this.targetId, this.sourceId!, this.options)
        copy$.subscribe(() => {
          this.popupService.success(this.i18n.t('admin.testSetupCopy.copied'))
          this.modalInstance.close(this.options)
        }).add(() => {
          this.pending = false
        })
      })
  }

  cancel() {
    this.modalInstance.dismiss()
  }

}
