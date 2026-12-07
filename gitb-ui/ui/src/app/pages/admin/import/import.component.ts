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

import {AfterViewInit, Component, EventEmitter, Input, OnDestroy, OnInit, ChangeDetectionStrategy} from '@angular/core';
import { forkJoin, mergeMap, Observable, of } from 'rxjs';
import { Constants } from 'src/app/common/constants';
import { CommunityService } from 'src/app/services/community.service';
import { ConformanceService } from 'src/app/services/conformance.service';
import { DataService } from 'src/app/services/data.service';
import { PopupService } from 'src/app/services/popup.service';
import { Community } from 'src/app/types/community';
import { Domain } from 'src/app/types/domain';
import { FileData } from 'src/app/types/file-data.type';
import { ImportItem } from 'src/app/types/import-item';
import { ImportPreview } from 'src/app/types/import-preview';
import { ImportSettings } from 'src/app/types/import-settings';
import { BaseComponent } from '../../base-component.component';
import { ImportItemState } from './import-item-state';
import { ImportItemStateGroup } from './import-item-state-group';
import { RoutingService } from 'src/app/services/routing.service';
import { ValidationState } from 'src/app/types/validation-state';
import { ErrorDescription } from 'src/app/types/error-description';
import {MultiSelectConfig} from '../../../components/multi-select-filter/multi-select-config';
import {FilterUpdate} from '../../../components/test-filter/filter-update';
import {languageNameIn} from '../../../common/languages';
import {currentLanguage} from '../../../services/i18n.service';

@Component({
    selector: 'app-import',
    templateUrl: './import.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ImportComponent extends BaseComponent implements OnInit, OnDestroy, AfterViewInit {

  @Input() collapsed = true
  @Input() animated = true

  itemId = 0
  pending = false
  cancelPending = false
  confirming = false
  community?: Community
  domain?: Domain
  exportType?: string
  communities: Community[] = []
  domains: Domain[] = []
  pendingImportId?: string
  showDomainOption = true
  importStep1 = true
  importStep2 = false
  settings: ImportSettings = {}
  importItemGroups?: ImportItemStateGroup[]
  languageWarning?: string
  archiveData?: FileData
  importItemActionLabels: {[key: number]: string} = {}
  importItemTypeLabels: {[key: number]: string} = {}
  newTarget = false
  replaceName = false
  formCollapsed = true
  newTargetAnimated = false
  formAnimated = false
  validation = new ValidationState()
  resetEmitter = new EventEmitter<void>()
  loaded = false

  domainSelectionConfig!: MultiSelectConfig<Domain>
  communitySelectionConfig!: MultiSelectConfig<Community>

  constructor(
    private readonly communityService: CommunityService,
    private readonly conformanceService: ConformanceService,
    public readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly routingService: RoutingService
  ) { super() }

  ngOnInit(): void {
    this.resetSettings(true)
    // Initialise selection configs
    this.domainSelectionConfig = {
      name: "domain",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.import.selectDomain'),
      loader: () => of(this.domains)
    }
    this.communitySelectionConfig = {
      name: "community",
      textField: "fname",
      singleSelection: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      filterLabel: this.i18n.t('admin.import.selectCommunity'),
      loader: () => of(this.communities)
    }
    // Get communities and domains
    let communities$: Observable<Community[]>
    if (this.dataService.isSystemAdmin) {
      communities$ = this.communityService.getCommunities([], true)
    } else {
      communities$ = of([this.dataService.community!])
    }
    let domains$: Observable<Domain[]>
    if (this.dataService.isSystemAdmin) {
      domains$ = this.conformanceService.getDomains([], true)
    } else {
      domains$ = this.conformanceService.getCommunityDomains(this.dataService.community!.id)
        .pipe(
          mergeMap((data) => {
            return of(data.domains)
          })
        )
    }
    forkJoin([communities$, domains$]).subscribe((data) => {
      this.communities = data[0]
      this.domains = data[1]
      this.loaded = true
    })
  }

  ngAfterViewInit() {
    setTimeout(() => {
      this.collapsed = false
    })
  }

  ngOnDestroy(): void {
    // A confirmed import continues in the background (it uses and then removes the pending import itself).
    if (this.pendingImportId != undefined && !this.confirming) {
      this.cancel()
    }
  }

  resetSettings(full?: boolean) {
    this.validation.clearErrors()
    this.formAnimated = false
    this.itemId = 0
    this.importStep1 = true
    this.importStep2 = false
    // Clear data
    this.archiveData = undefined
    this.pendingImportId = undefined
    this.importItemGroups = undefined
    this.languageWarning = undefined
    this.settings = {}
    this.settings.encryptionKey = undefined
    this.settings.createNewData = true
    this.settings.deleteUnmatchedData = true
    this.settings.updateMatchingData = true
    this.settings.shortNameReplacement = undefined
    this.settings.fullNameReplacement = undefined
    this.resetEmitter.emit()
    if (this.dataService.isSystemAdmin) {
      this.domain = undefined
      this.community = undefined
    } else {
      this.community = this.dataService.community
      if (this.dataService.community?.domain == undefined) {
        this.domain = undefined
      } else {
        this.domain = this.dataService.community.domain
      }
    }
    this.newTarget = false
    this.replaceName = false
    if (full) {
      this.exportType = undefined
    }
    if (this.exportType == 'domain' && this.domains.length == 0 || this.exportType == 'community' && this.communities.length == 0) {
      this.newTarget = true
    }
    this.formAnimated = true
    setTimeout(() => {
      this.formCollapsed = this.exportType == undefined
    })
  }

  domainSelected(event: FilterUpdate<Domain>) {
    this.domain = event.values.active[0]
  }

  communitySelected(event: FilterUpdate<Community>) {
    this.community = event.values.active[0]
  }

  uploadArchive(file: FileData) {
    this.archiveData = file
  }

  setupImportItemLabels() {
    this.importItemActionLabels = {}
    this.importItemActionLabels[Constants.IMPORT_ITEM_MATCH.ARCHIVE_ONLY] = this.i18n.t('admin.import.actionNew')
    this.importItemActionLabels[Constants.IMPORT_ITEM_MATCH.BOTH] = this.i18n.t('common.button.update')
    this.importItemActionLabels[Constants.IMPORT_ITEM_MATCH.DB_ONLY] = this.i18n.t('common.button.delete')
    this.importItemTypeLabels = {}
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.DOMAIN] = this.dataService.labelDomains()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.DOMAIN_PARAMETER] = this.i18n.t('admin.import.itemType.domainParameters')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.TEST_SERVICE] = this.i18n.t('admin.import.itemType.testServices')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SPECIFICATION] = this.dataService.labelSpecifications()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SPECIFICATION_GROUP] = this.dataService.labelSpecificationGroups()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ACTOR] = this.dataService.labelActors()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ENDPOINT] = this.dataService.labelEndpoints()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ENDPOINT_PARAMETER] = this.i18n.t('admin.import.itemType.endpointParameters')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.TEST_SUITE] = this.i18n.t('admin.import.itemType.testSuites')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.COMMUNITY] = this.i18n.t('admin.import.itemType.communities')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ADMINISTRATOR] = this.i18n.t('admin.import.itemType.administrators')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.CUSTOM_LABEL] = this.i18n.t('admin.import.itemType.customLabels')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ORGANISATION_PROPERTY] = this.i18n.t('admin.import.itemType.organisationProperties')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_PROPERTY] = this.i18n.t('admin.import.itemType.systemProperties')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.LANDING_PAGE] = this.i18n.t('admin.import.itemType.landingPages')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.LEGAL_NOTICE] = this.i18n.t('admin.import.itemType.legalNotices')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ERROR_TEMPLATE] = this.i18n.t('admin.import.itemType.errorTemplates')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.TRIGGER] = this.i18n.t('admin.import.itemType.webhooks')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.RESOURCE] = this.i18n.t('admin.import.itemType.resources')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.TEST_FLAG] = this.i18n.t('admin.import.itemType.testFlags')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ORGANISATION] = this.dataService.labelOrganisations()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ORGANISATION_USER] = this.i18n.t('admin.import.itemType.users')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.ORGANISATION_PROPERTY_VALUE] = this.i18n.t('admin.import.itemType.organisationPropertyValues')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM] = this.dataService.labelSystems()
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_PROPERTY_VALUE] = this.i18n.t('admin.import.itemType.systemPropertyValues')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.STATEMENT] = this.i18n.t('admin.import.itemType.statements')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.STATEMENT_CONFIGURATION] = this.i18n.t('admin.import.itemType.statementConfigurations')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_SETTINGS] = this.i18n.t('admin.import.itemType.systemSettings')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_RESOURCE] = this.i18n.t('admin.import.itemType.resources')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.THEME] = this.i18n.t('admin.import.itemType.themes')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.DEFAULT_LANDING_PAGE] = this.i18n.t('admin.import.itemType.defaultLandingPages')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.DEFAULT_LEGAL_NOTICE] = this.i18n.t('admin.import.itemType.defaultLegalNotices')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.DEFAULT_ERROR_TEMPLATE] = this.i18n.t('admin.import.itemType.errorTemplates')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_ADMINISTRATOR] = this.i18n.t('admin.import.itemType.administrators')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.SYSTEM_CONFIGURATION] = this.i18n.t('admin.import.itemType.configurationSettings')
    this.importItemTypeLabels[Constants.IMPORT_ITEM_TYPE.TRANSLATION_OVERRIDE] = this.i18n.t('admin.import.itemType.translations')
  }

  typeDescription(type: number) {
    return this.importItemTypeLabels[type]
  }

  defaultAction(matchType: number) {
    if (matchType == Constants.IMPORT_ITEM_MATCH.ARCHIVE_ONLY) {
      if (this.settings.createNewData) {
        return Constants.IMPORT_ITEM_CHOICE.PROCEED
      } else {
        return Constants.IMPORT_ITEM_CHOICE.SKIP
      }
    } else if (matchType == Constants.IMPORT_ITEM_MATCH.BOTH) {
      if (this.settings.updateMatchingData) {
          return Constants.IMPORT_ITEM_CHOICE.PROCEED
      } else {
          return Constants.IMPORT_ITEM_CHOICE.SKIP_PROCESS_CHILDREN
      }
    } else {
      if (this.settings.deleteUnmatchedData)
        return Constants.IMPORT_ITEM_CHOICE.PROCEED
      else
        return Constants.IMPORT_ITEM_CHOICE.SKIP
    }
  }

  importDisabled() {
    return this.importStep1 && !(
      this.archiveData?.file != undefined
        && this.textProvided(this.settings.encryptionKey)
        && (
          this.exportType == 'domain' && (
              (this.newTarget && (!this.replaceName || (this.textProvided(this.settings.shortNameReplacement) && this.textProvided(this.settings.fullNameReplacement))))
              || (!this.newTarget && this.domain != undefined)
          ) ||
          this.exportType == 'community' && (
              (this.newTarget && (!this.replaceName || (this.textProvided(this.settings.shortNameReplacement) && this.textProvided(this.settings.fullNameReplacement))))
              || (!this.newTarget && this.community != undefined)
          ) ||
          this.exportType == 'settings' ||
          this.exportType == 'deletions'
        )
    )
  }

  private getTargetDomainId() {
    let domainId = -1
    if (this.domain && (this.dataService.isCommunityAdmin || !this.newTarget)) {
      domainId = this.domain.id
    }
    return domainId
  }

  private getTargetCommunityId() {
    let communityId = -1
    if (this.community && (this.dataService.isCommunityAdmin || !this.newTarget)) {
      communityId = this.community.id
    }
    return communityId
  }

  import() {
    this.validation.clearErrors()
    this.pending = true
    let result: Observable<ImportPreview|ErrorDescription>
    if (!this.replaceName) {
      this.settings.shortNameReplacement = undefined
      this.settings.fullNameReplacement = undefined
    }
    if (this.exportType == 'domain') {
      result = this.conformanceService.uploadDomainExport(this.getTargetDomainId(), this.settings, this.archiveData!)
    } else if (this.exportType == 'community') {
      result = this.communityService.uploadCommunityExport(this.getTargetCommunityId(), this.settings, this.archiveData!)
    } else if (this.exportType == 'settings') {
      result = this.communityService.uploadSystemSettingsExport(this.settings, this.archiveData!)
    } else {
      result = this.conformanceService.uploadDeletionsExport(this.settings, this.archiveData!)
    }
    result.subscribe((data) => {
      if (this.isErrorDescription(data)) {
        this.validation.applyError(data)
      } else {
        this.setupImportItemLabels()
        this.pendingImportId = data.pendingImportId
        let importItemStates: ImportItemStateGroup[]|undefined
        if (data.importItems != undefined) {
          importItemStates = []
          const groupMap:{[key: number]: ImportItemStateGroup} = {}
          for (let item of data.importItems) {
            const state = this.toImportItemState(item)
            if (groupMap[item.type] == undefined) {
              groupMap[item.type] = {
                type: item.type,
                typeLabel: this.typeDescription(item.type),
                open: false,
                items: []
              }
              importItemStates.push(groupMap[item.type])
            }
            groupMap[item.type].items.push(state)

            importItemStates.push()
          }
        }
        this.importItemGroups = importItemStates
        if (data.languageMismatch) {
          this.languageWarning = this.i18n.t('admin.import.languageMismatch', {
            archiveLanguage: languageNameIn(data.languageMismatch.archiveLanguage, currentLanguage()),
            targetLanguage: languageNameIn(data.languageMismatch.targetLanguage, currentLanguage())
          })
        }
        this.archiveData = undefined
        this.importStep1 = false
        this.importStep2 = true
      }
    }).add(() => {
      this.pending = false
    })
  }

  toImportItemState(item: ImportItem): ImportItemState {
    this.itemId += 1
    const state: Partial<ImportItemState> = {
      id: this.itemId,
      name: item.name,
      type: item.type,
      match: item.match,
      target: item.target,
      source: item.source,
      process: item.process,
      disableProcessChoice: false,
      hasGroups: false,
      open: false
    }
    if (item.children != undefined && item.children.length > 0) {
      state.children = []
      state.groups = []
      state.hasGroups = true
      const childGroupMap:{[key: number]: ImportItemStateGroup} = {}
      for (let child of item.children) {
        const childAsState = this.toImportItemState(child)
        state.children.push(childAsState)
        if (childGroupMap[child.type] == undefined) {
          childGroupMap[child.type] = {
            type: child.type,
            typeLabel: this.typeDescription(child.type),
            open: false,
            items: []
          }
          state.groups.push(childGroupMap[child.type])
        }
        childGroupMap[child.type].items.push(childAsState)
      }
    }
    if (item.process == undefined) {
      let defaultAction = this.defaultAction(item.match)
      // Don't allow a community admin to add or delete a domain.
      if (this.dataService.isCommunityAdmin && item.type == Constants.IMPORT_ITEM_TYPE.DOMAIN && item.match != Constants.IMPORT_ITEM_MATCH.BOTH) {
        defaultAction = Constants.IMPORT_ITEM_CHOICE.SKIP
        state.disableProcessChoice = true
      }
      if (!state.hasGroups && defaultAction == Constants.IMPORT_ITEM_CHOICE.SKIP_PROCESS_CHILDREN) {
        defaultAction = Constants.IMPORT_ITEM_CHOICE.SKIP
      }
      if (state.selectedProcessOption != undefined) {
        state.process = state.selectedProcessOption
        if (state.selectedProcessOption == Constants.IMPORT_ITEM_CHOICE.SKIP_DUE_TO_PARENT) {
          state.previousOption = defaultAction
        }
      } else {
        state.process = defaultAction
      }
    }
    if (state.previousOption == undefined) {
      state.previousOption = state.process
    }
    if (state.selectedProcessOption == undefined) {
      state.selectedProcessOption = state.process
    }
    return state as ImportItemState
  }

  toImportItem(state: ImportItemState): ImportItem {
    const item: ImportItem = {
      name: state.name,
      type: state.type,
      match: state.match,
      target: state.target,
      source: state.source,
      process: state.process,
      children: []
    }
    if (state.children != undefined && state.children.length > 0) {
      for (let childItem of state.children) {
        item.children.push(this.toImportItem(childItem))
      }
    }
    return item
  }

  cancel() {
    let result: Observable<void>
    if (this.exportType == 'domain') {
      result = this.conformanceService.cancelDomainImport(this.getTargetDomainId(), this.pendingImportId!)
    } else if (this.exportType == 'community') {
      result = this.communityService.cancelCommunityImport(this.getTargetCommunityId(), this.pendingImportId!)
    } else if (this.exportType == 'settings') {
      result = this.communityService.cancelSystemSettingsImport(this.pendingImportId!)
    } else {
      result = this.conformanceService.cancelDeletionsImport(this.pendingImportId!)
    }
    this.cancelPending = true
    result.subscribe(() => {
      this.resetSettings(true)
      this.popupService.success(this.i18n.t('admin.import.importCancelled'))
    }).add(() => {
      this.cancelPending = false
    })
  }

  cleanImportItems() {
    const cleanItems: ImportItem[] = []
    if (this.importItemGroups != undefined) {
      for (let itemGroup of this.importItemGroups) {
        for (let item of itemGroup.items) {
          cleanItems.push(this.toImportItem(item))
        }
      }
    }
    return cleanItems
  }

  confirm() {
    this.pending = true
    this.confirming = true
    let result: Observable<void>
    if (this.exportType == 'domain') {
      result = this.conformanceService.confirmDomainImport(this.getTargetDomainId(), this.pendingImportId!, this.settings!, this.cleanImportItems())
    } else if (this.exportType == 'community') {
      result = this.communityService.confirmCommunityImport(this.getTargetCommunityId(), this.pendingImportId!, this.settings!, this.cleanImportItems())
    } else if (this.exportType == 'settings') {
      result = this.communityService.confirmSystemSettingsImport(this.pendingImportId!, this.settings!, this.cleanImportItems())
    } else {
      result = this.conformanceService.confirmDeletionsImport(this.pendingImportId!, this.settings!, this.cleanImportItems())
    }
    result.subscribe(() => {
      this.resetSettings(true)
      this.popupService.success(this.i18n.t('admin.import.importSuccessful'))
    }).add(() => {
      this.pending = false
      this.confirming = false
    })
  }

}
