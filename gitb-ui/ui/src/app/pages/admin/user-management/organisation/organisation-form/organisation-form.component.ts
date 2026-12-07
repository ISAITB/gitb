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

import {ChangeDetectionStrategy, Component, EventEmitter, inject, Input, OnInit} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {OptionalCustomPropertyFormData} from 'src/app/components/optional-custom-property-form/optional-custom-property-form-data.type';
import {DataService} from 'src/app/services/data.service';
import {CustomContent} from 'src/app/types/custom-content';
import {Organisation} from 'src/app/types/organisation.type';
import {OrganisationFormData} from './organisation-form-data';
import {ValidationState} from 'src/app/types/validation-state';
import {MultiSelectConfig} from 'src/app/components/multi-select-filter/multi-select-config';
import {FilterUpdate} from 'src/app/components/test-filter/filter-update';
import {map, Observable, of} from 'rxjs';
import {OrganisationService} from 'src/app/services/organisation.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {Constants} from 'src/app/common/constants';
import {noTestSetupCopyOptions} from 'src/app/types/test-setup-copy-options';

@Component({
    selector: 'app-organisation-form',
    templateUrl: './organisation-form.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class OrganisationFormComponent implements OnInit {

  @Input() organisation!: Partial<OrganisationFormData>
  @Input() communityId!: number
  @Input() propertyData!: OptionalCustomPropertyFormData
  @Input() showAdminInfo = true
  @Input() showLandingPage = false
  @Input() readonly = false
  @Input() validation!: ValidationState
  @Input() landingPages: CustomContent[] = []
  @Input() legalNotices: CustomContent[] = []
  @Input() errorTemplates: CustomContent[] = []
  otherOrganisations?: Organisation[]

  selfRegEnabled = false
  selfRegTokenEnabled = false
  selfRegTokenUpdatable = false
  selfRegistrationTokenUpdatePending = false
  selfRegistrationTokenDeletePending = false
  landingPageSelectionConfig!: MultiSelectConfig<CustomContent>
  legalNoticeSelectionConfig!: MultiSelectConfig<CustomContent>
  errorTemplateSelectionConfig!: MultiSelectConfig<CustomContent>
  copySelectionConfig!: MultiSelectConfig<Organisation>
  copyOptionsVisible = false
  initialLoadComplete = false
  private readonly i18n = inject(I18nService)

  constructor(
    public readonly dataService: DataService,
    private readonly organisationService: OrganisationService,
    private readonly popupService: PopupService,
    private readonly confirmationDialogService: ConfirmationDialogService
  ) { }

  ngOnInit(): void {
    this.organisation.copyOptions = noTestSetupCopyOptions()
    this.selfRegEnabled = this.dataService.configuration.registrationEnabled
    this.selfRegTokenEnabled = this.selfRegEnabled && (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || this.dataService.community?.selfRegAllowOrganisationTokens === true)
    this.selfRegTokenUpdatable = this.selfRegTokenEnabled && (this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin || (this.dataService.isVendorAdmin && this.dataService.community?.selfRegAllowOrganisationTokenManagement === true))
    let defaultLabel = this.i18n.t('admin.organisation.useCommunityDefault')
    if (this.communityId == Constants.DEFAULT_COMMUNITY_ID) {
      defaultLabel = this.i18n.t('admin.organisation.useDefault')
    }
    this.landingPageSelectionConfig = {
      name: "landingPage",
      textField: "name",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: defaultLabel,
      replaceSelectedItems: new EventEmitter(),
      loader: () => of(this.landingPages)
    }
    this.legalNoticeSelectionConfig = {
      name: "legalNotice",
      textField: "name",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: defaultLabel,
      replaceSelectedItems: new EventEmitter(),
      loader: () => of(this.legalNotices)
    }
    this.errorTemplateSelectionConfig = {
      name: "template",
      textField: "name",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: defaultLabel,
      replaceSelectedItems: new EventEmitter(),
      loader: () => of(this.errorTemplates)
    }
    this.copySelectionConfig = {
      name: "otherOrganisation",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.testSetupCopy.selectOrganisation'),
      loader: () => this.loadOtherOrganisations()
    }
  }

  updateSelfRegistrationToken() {
    let proceed$: Observable<any>
    let isUpdate = true
    if (this.organisation.selfRegistrationToken != undefined) {
      proceed$ = this.confirmationDialogService.confirmed(this.i18n.t('common.dialog.confirmUpdate'), this.i18n.t('admin.organisation.tokenUpdateConfirmMessage'), this.i18n.t('common.button.update'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.RESET)
    } else {
      isUpdate = false
      proceed$ = of(true)
    }
    proceed$.subscribe(() => {
      if (this.organisation.id) {
        this.selfRegistrationTokenUpdatePending = true
        this.organisationService.updateSelfRegistrationToken(this.organisation.id).subscribe((data) => {
          this.organisation.selfRegistrationToken = data
          this.popupService.success(this.i18n.t(isUpdate ? 'admin.organisation.tokenUpdated' : 'admin.organisation.tokenCreated'))
        }).add(() => {
          this.selfRegistrationTokenUpdatePending = false
        })
      }
    })
  }

  deleteSelfRegistrationToken() {
      this.confirmationDialogService.confirmedDangerous(this.i18n.t('common.dialog.confirmDelete'), this.i18n.t('admin.organisation.tokenDeleteConfirmMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE).subscribe(() => {
        if (this.organisation.id) {
          this.selfRegistrationTokenDeletePending = true
          this.organisationService.deleteSelfRegistrationToken(this.organisation.id).subscribe(() => {
            this.organisation.selfRegistrationToken = undefined
            this.popupService.success(this.i18n.t('admin.organisation.tokenDeleted'))
          }).add(() => {
            this.selfRegistrationTokenDeletePending = false
          })
        }
      })
  }

  loadOtherOrganisations(): Observable<Organisation[]> {
    if (this.otherOrganisations == undefined) {
      return this.organisationService.getOrganisationsByCommunity(this.communityId).pipe(
        map((data) => {
          this.otherOrganisations = data
          return data
        })
      )
    } else {
      return of(this.otherOrganisations)
    }
  }

  dataLoaded() {
    setTimeout(() => {
      if (this.organisation.landingPage != undefined) {
        const item = this.landingPages.find(x => x.id == this.organisation.landingPage)
        if (item) {
          this.landingPageSelectionConfig.replaceSelectedItems!.emit([item]);
        }
      }
      if (this.organisation.legalNotice != undefined) {
        const item = this.legalNotices.find(x => x.id == this.organisation.legalNotice)
        if (item) {
          this.legalNoticeSelectionConfig.replaceSelectedItems!.emit([item])
        }
      }
      if (this.organisation.errorTemplate != undefined) {
        const item = this.errorTemplates.find(x => x.id == this.organisation.errorTemplate)
        if (item) {
          this.errorTemplateSelectionConfig.replaceSelectedItems!.emit([item])
        }
      }
      this.initialLoadComplete = true
    })
  }

  get templateNameTranslations(): Record<string, string> {
    return this.organisation.translations?.['templateName'] ?? {}
  }

  set templateNameTranslations(translations: Record<string, string>) {
    this.organisation.translations = { ...(this.organisation.translations ?? {}), templateName: translations }
  }

  templateChoiceChanged() {
    if (this.organisation.template && this.initialLoadComplete) {
      this.dataService.focus('templateName')
    }
  }

  landingPageSelected(event: FilterUpdate<CustomContent>) {
    if (this.organisation) {
      if (event.values.active.length != 0) {
        this.organisation.landingPage = event.values.active[0].id
      } else {
        this.organisation.landingPage = undefined
      }
    }
  }

  legalNoticeSelected(event: FilterUpdate<CustomContent>) {
    if (this.organisation) {
      if (event.values.active.length != 0) {
        this.organisation.legalNotice = event.values.active[0].id
      } else {
        this.organisation.legalNotice = undefined
      }
    }
  }

  errorTemplateSelected(event: FilterUpdate<CustomContent>) {
    if (this.organisation) {
      if (event.values.active.length != 0) {
        this.organisation.errorTemplate = event.values.active[0].id
      } else {
        this.organisation.errorTemplate = undefined
      }
    }
  }

  otherOrganisationSelected(event: FilterUpdate<Organisation>) {
    if (this.organisation) {
      const firstSelection = this.organisation.otherOrganisations == undefined
      if (event.values.active.length != 0) {
        this.organisation.otherOrganisations = event.values.active[0].id
        if (firstSelection) {
          // By default the systems and their conformance statements are copied.
          this.organisation.copyOptions = { ...noTestSetupCopyOptions(), systems: true, statements: true }
        }
        // Displayed once the options are rendered, so that the animation uses their final height.
        setTimeout(() => this.copyOptionsVisible = this.organisation.otherOrganisations != undefined)
      } else {
        this.organisation.otherOrganisations = undefined
        this.copyOptionsVisible = false
        // The other options are left as they are while being hidden (they are reset upon the next selection).
        this.organisation.copyOptions!.organisationProperties = false
      }
    }
  }

}
