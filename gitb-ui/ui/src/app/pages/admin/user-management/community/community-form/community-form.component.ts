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

import {Component, EventEmitter, Input, OnInit, Output, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {Community} from 'src/app/types/community';
import {Domain} from 'src/app/types/domain';
import {RoutingService} from 'src/app/services/routing.service';
import {ValidationState} from 'src/app/types/validation-state';
import {MultiSelectConfig} from '../../../../../components/multi-select-filter/multi-select-config';
import {of} from 'rxjs';
import {FilterUpdate} from '../../../../../components/test-filter/filter-update';
import {Organisation} from '../../../../../types/organisation.type';
import {OrganisationService} from '../../../../../services/organisation.service';
import {ConfirmationDialogService} from '../../../../../services/confirmation-dialog.service';
import {SessionColumnCase} from 'src/app/services/session-columns.service';
import {NavigationTarget} from 'src/app/types/navigation-target';
import {Utils} from 'src/app/common/utils';
import {LanguageItem} from 'src/app/types/language-item';
import {languageOption} from 'src/app/common/languages';

@Component({
    selector: 'app-community-form',
    templateUrl: './community-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CommunityFormComponent extends BaseComponent implements OnInit {

  @Input() community!: Partial<Community>
  @Input() domains: Partial<Domain>[] = []
  @Input() admin = false
  @Input() validation!: ValidationState
  @Input() animationsEnabled = true
  @Output() validityChange = new EventEmitter<boolean>()
  protected readonly SessionColumnCase = SessionColumnCase
  selfRegEnabled = false
  ssoEnabled = false
  emailEnabled = false
  selfRegOptionsCollapsed = false
  userPermissionsCollapsed = false
  userPreferencesCollapsed = false
  ownSessionsValid = true
  allSessionsValid = true
  selfRegDefaultOrganisationSelectionConfig!: MultiSelectConfig<Organisation>
  // The languages to enable for the community (only shown if the Test Bed has more than one language).
  languageSelectionPossible = false
  languageSelectConfig!: MultiSelectConfig<LanguageItem>

  protected readonly OWN_SESSIONS_TOOLTIP = this.i18n.t('admin.community.sessionColumnsOwnTooltip')
  protected readonly ALL_SESSIONS_TOOLTIP = this.i18n.t('admin.community.sessionColumnsDashboardTooltip')

  domainSelectionConfig: MultiSelectConfig<Domain> = {
    name: "domainChoice",
    singleSelection: true,
    singleSelectionClearable: true,
    singleSelectionPersistent: true,
    showAsFormControl: true,
    textField: "fname",
    filterLabel: this.i18n.t('common.placeholder.optional'),
    loader: () => of((this.domains as Domain[]))
  }

  constructor(
    public readonly dataService: DataService,
    public readonly routingService: RoutingService,
    private readonly organisationService: OrganisationService,
    private readonly confirmationDialogService: ConfirmationDialogService
  ) { super() }

  ngOnInit(): void {
    if (this.community.id != undefined) {
      // Update case.
      if (this.community.selfRegType != Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED) {
        // If not support we want the self-reg options to be collapsed to avoid a double expand if selected.
        // The options are anyway not displayed as the whole self-reg block is hidden.
        this.selfRegOptionsCollapsed = true
      }
      this.userPermissionsCollapsed = true
      this.userPreferencesCollapsed = true
    }
    this.selfRegEnabled = this.dataService.configuration.registrationEnabled
    this.ssoEnabled = this.dataService.configuration.ssoEnabled
    this.emailEnabled = this.dataService.configuration.emailEnabled
    this.community.selfRegEnabled = this.community.selfRegType != Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED
    this.community.selfRegTokenEnabled = this.community.selfRegType == Constants.SELF_REGISTRATION_TYPE.PUBLIC_LISTING_WITH_TOKEN
    if (this.community.selfRegToken == undefined) {
      this.community.selfRegToken = this.dataService.generateApiKeyValue()
    }
    this.community.selfRegInstructionsEnabled = this.community.selfRegTokenHelpText != undefined && this.community.selfRegTokenHelpText.length > 0
    this.community.sameDescriptionAsDomain = this.community.domain != undefined && !(this.textProvided(this.community.description))
    if (this.community.sameDescriptionAsDomain) {
      this.community.activeDescription = this.community.domain!.description
    } else {
      this.community.activeDescription = this.community.description
    }
    this.selfRegDefaultOrganisationSelectionConfig = {
      name: "selfRegDefaultOrganisation",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      singleSelectionClearable: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.community.selectOrganisationPlaceholder'),
      replaceSelectedItems: new EventEmitter(),
      loader: () => this.organisationService.getOrganisationsByCommunity(this.community.id!)
    }
    if (this.community.selfRegJoinAsAdmin == undefined) {
      this.community.selfRegJoinAsAdmin = true
    }
    if (this.community.selfRegDefaultOrganisation) {
      setTimeout(() => {
        this.selfRegDefaultOrganisationSelectionConfig.replaceSelectedItems!.emit([this.community.selfRegDefaultOrganisation!])
      })
    }
    this.initialiseLanguages()
  }

  private initialiseLanguages() {
    const defaultLanguage = this.dataService.configuration.defaultLanguage
    const instanceLanguages = this.dataService.configuration.availableLanguages
    this.languageSelectionPossible = instanceLanguages.length > 1
    if (this.community.languages == undefined) {
      this.community.languages = []
    }
    if (this.languageSelectionPossible) {
      const currentLanguage = this.i18n.language
      const items: LanguageItem[] = [...new Set([defaultLanguage, ...instanceLanguages])].map(code => {
        const option = languageOption(code, currentLanguage)
        return { id: 0, code: code, label: option.text, ownName: option.hint }
      }).sort((a, b) => a.label.localeCompare(b.label, currentLanguage)).map((item, index) => ({ ...item, id: index }))
      const defaultItem = items.find(item => item.code == defaultLanguage)!
      this.languageSelectConfig = {
        name: 'communityLanguages',
        textField: 'label',
        // The language's own name and, for the default language, a note that it is the Test Bed default.
        textDecorator: (item) => item.code == defaultLanguage ? [item.ownName, this.i18n.t('admin.community.languagesDefaultHint')].filter(x => x.length > 0).join(' ') : item.ownName,
        showAsFormControl: true,
        filterLabel: this.i18n.t('admin.community.languagesSummary', { count: 1 }),
        selectionLabel: (count) => this.i18n.t('admin.community.languagesSummary', { count: count }),
        searchPlaceholder: this.i18n.t('admin.systemSettings.searchLanguages'),
        noItemsMessage: this.i18n.t('admin.systemSettings.noLanguagesAvailableMessage'),
        lockedItemIds: [defaultItem.id],
        initialValues: items.filter(item => item.code == defaultLanguage || this.community.languages!.includes(item.code)),
        loader: () => of(items)
      }
    }
  }

  languagesSelected(event: FilterUpdate<LanguageItem>) {
    // The default language always applies and is not recorded.
    this.community.languages = event.values.active.map(item => item.code).filter(code => code != this.dataService.configuration.defaultLanguage)
  }

  translationsOf(field: string): Record<string, string> {
    return this.community.translations?.[field] ?? {}
  }

  setTranslations(field: string, translations: Record<string, string>) {
    this.community.translations = { ...(this.community.translations ?? {}), [field]: translations }
  }

  selfRegEnabledChanged() {
    if (this.community.selfRegEnabled) {
      if (this.community.selfRegTokenEnabled) {
        this.community.selfRegType = Constants.SELF_REGISTRATION_TYPE.PUBLIC_LISTING_WITH_TOKEN
      } else {
        this.community.selfRegType = Constants.SELF_REGISTRATION_TYPE.PUBLIC_LISTING
      }
    } else {
      this.community.selfRegType = Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED
    }
  }

  selfRegTypeChanged(newValue: number) {
    if (newValue != this.community.selfRegType) {
      if (this.community.selfRegType == Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED) {
        // From not supported to supported
        this.community.selfRegEnabled = true
        this.selfRegOptionsCollapsed = false
      } else if (newValue == Constants.SELF_REGISTRATION_TYPE.NOT_SUPPORTED) {
        // From supported to not supported
        this.community.selfRegEnabled = false
        this.selfRegOptionsCollapsed = false
      } else {
        // One supported type to another
        this.selfRegOptionsCollapsed = false
      }
      this.community.selfRegTokenEnabled = this.community.selfRegEnabled && (newValue == Constants.SELF_REGISTRATION_TYPE.TOKEN || newValue == Constants.SELF_REGISTRATION_TYPE.PUBLIC_LISTING_WITH_TOKEN)
    }
  }

  domainChanged() {
    if (this.community.domain?.id != undefined) {
      if (this.community.sameDescriptionAsDomain) {
        this.community.activeDescription = this.community.domain?.description
      }
    } else {
      if (this.community.sameDescriptionAsDomain) {
        this.community.activeDescription = ''
        this.community.sameDescriptionAsDomain = false
      }
    }
  }

  descriptionCheckChanged() {
    if (this.community.sameDescriptionAsDomain) {
      this.community.activeDescription = this.community.domain?.description
    }
  }

  setSameDescription() {
    this.community.sameDescriptionAsDomain = this.community.domainId != undefined && !(this.textProvided(this.community.activeDescription))
    if (this.community.sameDescriptionAsDomain) {
      this.community.activeDescription = this.community.domain?.description
    }
  }

  viewDomainTarget(): NavigationTarget|undefined {
    if (this.community.domainId != undefined) {
      return this.routingService.linkToDomain(this.community.domainId)
    }
    return undefined
  }

  viewSelfRegDefaultOrganisationTarget(): NavigationTarget|undefined {
    if (this.community.id != undefined && this.community.selfRegDefaultOrganisation != undefined) {
      return this.routingService.linkToOrganisationDetails(this.community.id, this.community.selfRegDefaultOrganisation.id)
    }
    return undefined
  }

  /**
   * Called on click of the "View" links above (which navigate via their own [navTarget]) so the
   * "return to source" location can still be recorded before leaving this page - guarded to a plain
   * (unmodified, primary-button) click since a modified click opens the destination in a new
   * tab/window rather than navigating away from this one.
   */
  optionNavigating(event: MouseEvent) {
    if (Utils.isPlainNavigationClick(event)) {
      this.routingService.recordViewReturnTarget()
    }
  }

  selfRegDefaultOrganisationSelected(event: FilterUpdate<Organisation>) {
    if (event.values.active.length != 0) {
      this.community.selfRegDefaultOrganisation = event.values.active[0]
    } else {
      this.community.selfRegDefaultOrganisation = undefined
    }
  }

  updateSelfRegistrationToken() {
    this.confirmationDialogService.confirmed(this.i18n.t('common.dialog.confirmUpdate'), this.i18n.t('admin.community.selfRegTokenUpdateConfirmMessage'), this.i18n.t('common.button.update'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.RESET).subscribe(() => {
      this.community.selfRegToken = this.dataService.generateApiKeyValue()
    })
  }

  editedSelfRegistrationToken(token: string) {
    this.community.selfRegToken = token
  }

  tagAdded(): void {
    this.community.tagForCommunityAdmin = true
    this.community.tagForTestBedAdmin = true
  }

  onOwnSessionsValidityChange(valid: boolean): void {
    this.ownSessionsValid = valid
    this.validityChange.emit(this.ownSessionsValid && this.allSessionsValid)
  }

  onAllSessionsValidityChange(valid: boolean): void {
    this.allSessionsValid = valid
    this.validityChange.emit(this.ownSessionsValid && this.allSessionsValid)
  }

}
