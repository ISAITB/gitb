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

import {Component, Input, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {SystemFormData} from './system-form-data';
import {OptionalCustomPropertyFormData} from 'src/app/components/optional-custom-property-form/optional-custom-property-form-data.type';
import {DataService} from 'src/app/services/data.service';
import {SystemService} from 'src/app/services/system.service';
import {System} from 'src/app/types/system';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {PopupService} from 'src/app/services/popup.service';
import {MultiSelectConfig} from '../../../../../components/multi-select-filter/multi-select-config';
import {map, Observable, of} from 'rxjs';
import {FilterUpdate} from '../../../../../components/test-filter/filter-update';
import {Constants} from '../../../../../common/constants';
import {noTestSetupCopyOptions} from '../../../../../types/test-setup-copy-options';

@Component({
    selector: 'app-system-form',
    templateUrl: './system-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SystemFormComponent implements OnInit {

  @Input() system!: Partial<SystemFormData>
  @Input() communityId!: number
  @Input() organisationId!: number
  @Input() propertyData!: OptionalCustomPropertyFormData
  @Input() showAdminInfo = true
  @Input() readonly = false

  otherSystems?: System[]
  apiKeyUpdatePending = false
  copySelectionConfig!: MultiSelectConfig<System>
  copyOptionsVisible = false
  private readonly i18n = inject(I18nService)

  constructor(
    public readonly dataService: DataService,
    private readonly systemService: SystemService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    private readonly popupService: PopupService
  ) { }

  ngOnInit(): void {
    this.system.copyOptions = noTestSetupCopyOptions()
    this.copySelectionConfig = {
      name: "otherSystem",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.testSetupCopy.selectSystem'),
      loader: () => this.loadOtherSystems()
    }
  }

  private loadOtherSystems(): Observable<System[]> {
    if (this.otherSystems == undefined) {
      return this.systemService.getSystemsByOrganisation(this.organisationId).pipe(
        map((data) => {
          this.otherSystems = data
          return data
        })
      )
    } else {
      return of(this.otherSystems)
    }
  }

  otherSystemSelected(event: FilterUpdate<System>) {
    if (this.system) {
      const firstSelection = this.system.otherSystems == undefined
      if (event.values.active.length != 0) {
        this.system.otherSystems = event.values.active[0].id
        if (firstSelection) {
          // By default the conformance statements are copied.
          this.system.copyOptions = { ...noTestSetupCopyOptions(), statements: true }
        }
        // Displayed once the options are rendered, so that the animation uses their final height.
        setTimeout(() => this.copyOptionsVisible = this.system.otherSystems != undefined)
      } else {
        this.system.otherSystems = undefined
        this.copyOptionsVisible = false
        // The other options are left as they are while being hidden (they are reset upon the next selection).
        this.system.copyOptions!.systemProperties = false
      }
    }
  }

  updateApiKey(): void {
    this.confirmationDialogService.confirmed(this.i18n.t('common.dialog.confirmUpdate'), this.i18n.t('admin.systems.apiKeyUpdateConfirmMessage'), this.i18n.t('common.button.update'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.RESET)
    .subscribe(() => {
      this.apiKeyUpdatePending = true
      this.systemService.updateSystemApiKey(this.system.id!)
      .subscribe((newApiKey) => {
        this.system.apiKey = newApiKey
        this.popupService.success(this.i18n.t('admin.systems.apiKeyUpdated'))
      }).add(() => {
        this.apiKeyUpdatePending = false
      })
    })
  }

}
