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

import {Component, EventEmitter, ChangeDetectionStrategy} from '@angular/core';
import {BaseCertificateSettingsFormComponent} from '../base-certificate-settings-form.component';
import {ConformanceOverviewCertificateSettings} from 'src/app/types/conformance-overview-certificate-settings';
import {forkJoin, map, Observable, of, share} from 'rxjs';
import {PlaceholderInfo} from 'src/app/components/placeholder-selector/placeholder-info';
import {Constants} from 'src/app/common/constants';
import {ConformanceService} from 'src/app/services/conformance.service';
import {PopupService} from 'src/app/services/popup.service';
import {DataService} from 'src/app/services/data.service';
import {Domain} from 'src/app/types/domain';
import {SpecificationService} from 'src/app/services/specification.service';
import {SpecificationGroup} from 'src/app/types/specification-group';
import {Specification} from 'src/app/types/specification';
import {ConformanceOverviewMessage} from '../conformance-overview-message';
import {ReportService} from 'src/app/services/report.service';
import {HttpResponse} from '@angular/common/http';
import {ErrorService} from 'src/app/services/error.service';
import {MultiSelectConfig} from '../../../../../components/multi-select-filter/multi-select-config';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-conformance-overview-certificate-form',
    templateUrl: './conformance-overview-certificate-form.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceOverviewCertificateFormComponent extends BaseCertificateSettingsFormComponent<ConformanceOverviewCertificateSettings> {

  specificMessageSetting = false
  anyLevelEnabled = false
  messageBlockAnimated = true
  levelAnimated = false

  messageLevel: 'all'|'domain'|'group'|'specification' = 'all'
  domains?: Domain[]
  groups?: SpecificationGroup[]
  specifications?: Specification[]
  selectedDomain?: Domain
  selectedGroup?: SpecificationGroup
  selectedSpecification?: Specification
  noGroupEntry: Partial<SpecificationGroup> = { id: -1, fname: this.i18n.t('common.term.none') }

  allDomains?: Domain[]
  communityDomainId?: number
  allGroups?: SpecificationGroup[]
  allSpecifications?: Specification[]
  groupsPerDomain = new Map<number, SpecificationGroup[]>()
  specsPerDomain = new Map<number, Specification[]>()
  specsPerGroup = new Map<number, Specification[]>()
  specificationSelectLabel?: string
  domainChangedEmitter = new EventEmitter<number>()

  aggregateMessage?: ConformanceOverviewMessage
  defaultDomainMessage?: ConformanceOverviewMessage
  defaultGroupMessage?: ConformanceOverviewMessage
  defaultSpecificationMessage?: ConformanceOverviewMessage
  specificDomainMessages = new Map<number, ConformanceOverviewMessage>()
  specificGroupMessages = new Map<number, ConformanceOverviewMessage>()
  specificSpecificationMessages = new Map<number, ConformanceOverviewMessage>()

  currentMessageKey?: ConformanceOverviewMessage
  currentMessageContent?: string
  // The translations of the message being edited (language to text).
  currentMessageTranslations: Record<string, string> = {}

  domainSelectionConfig: MultiSelectConfig<Domain> = {
    name: "domainMessage",
    singleSelection: true,
    singleSelectionPersistent: true,
    singleSelectionClearable: false,
    showAsFormControl: true,
    textField: "fname",
    loader: () => of(this.domains!)
  }
  groupSelectionConfig: MultiSelectConfig<SpecificationGroup> = {
    name: "groupMessage",
    singleSelection: true,
    singleSelectionPersistent: true,
    singleSelectionClearable: false,
    showAsFormControl: true,
    textField: "fname",
    loader: () => {
      if (this.messageLevel == "specification" && this.specsPerDomain.has(this.selectedDomain!.id)) {
        return of([(this.noGroupEntry as SpecificationGroup), ...this.groups!])
      } else {
        return of(this.groups!)
      }
    }
  }
  specificationSelectionConfig: MultiSelectConfig<Specification> = {
    name: "specMessage",
    singleSelection: true,
    singleSelectionPersistent: true,
    singleSelectionClearable: false,
    showAsFormControl: true,
    textField: "fname",
    loader: () => of(this.specifications!)
  }


  constructor(
    reportService: ReportService,
    conformanceService: ConformanceService,
    modalService: NgbModal,
    popupService: PopupService,
    public readonly dataService: DataService,
    private readonly specificationService: SpecificationService,
    errorService: ErrorService
  ) { super(conformanceService, modalService, popupService, reportService, errorService) }

  getSettings(): Observable<ConformanceOverviewCertificateSettings | undefined> {
    return this.conformanceService.getConformanceOverviewCertificateSettings(this.communityId)
  }

  prepareSettingsForUse(): ConformanceOverviewCertificateSettings {
    this.applyMessage(this.currentMessageKey, this.currentMessageContent, this.currentMessageTranslations)
    const settingsToUse: ConformanceOverviewCertificateSettings = {
      title: this.settings!.title,
      translations: this.settings!.translations,
      includeTitle: this.settings!.includeTitle == true,
      includeDetails: this.settings!.includeDetails == true,
      includeMessage: this.settings!.includeMessage == true,
      includePageNumbers: this.settings!.includePageNumbers == true,
      includeSignature: this.settings!.includeSignature == true,
      includeTestCases: this.settings!.includeTestCases == true,
      includeTestCaseDetails: this.settings!.includeTestCaseDetails == true,
      includeTestDetails: this.settings!.includeTestCaseDetails == true && this.settings!.includeTestDetails == true,
      includeTestStatus: this.settings!.includeTestStatus == true,
      includeOptionalTests: this.settings!.includeOptionalTests == true,
      enableAllLevel: this.settings!.enableAllLevel == true,
      enableDomainLevel: this.settings!.enableDomainLevel == true && this.communityDomainId == undefined,
      enableGroupLevel: this.settings!.enableGroupLevel == true,
      enableSpecificationLevel: this.settings!.enableSpecificationLevel == true,
      community: this.communityId
    }
    // Include custom messages
    if (settingsToUse.includeMessage) {
      settingsToUse.messages = []
      // Aggregate level
      if (this.settings?.enableAllLevel && this.textProvided(this.aggregateMessage?.message)) {
        settingsToUse.messages.push({ id: this.aggregateMessage?.id, level: "all", message: this.aggregateMessage?.message, translations: this.aggregateMessage?.translations })
      }
      // Domain level
      if (this.settings?.enableDomainLevel) {
        if (this.textProvided(this.defaultDomainMessage?.message)) {
          settingsToUse.messages.push({ id: this.defaultDomainMessage?.id, level: "domain", message: this.defaultDomainMessage?.message, translations: this.defaultDomainMessage?.translations })
        }
        for (let entry of this.specificDomainMessages.entries()) {
          if (this.textProvided(entry[1].message)) settingsToUse.messages.push({ id: entry[1].id, level: "domain", identifier: entry[0], message: entry[1].message, translations: entry[1].translations })
        }
      }
      // Group level
      if (this.settings?.enableGroupLevel) {
        if (this.textProvided(this.defaultGroupMessage?.message)) {
          settingsToUse.messages.push({ id: this.defaultGroupMessage?.id, level: "group", message: this.defaultGroupMessage?.message, translations: this.defaultGroupMessage?.translations })
        }
        for (let entry of this.specificGroupMessages.entries()) {
          if (this.textProvided(entry[1].message)) settingsToUse.messages.push({ id: entry[1].id, level: "group", identifier: entry[0], message: entry[1].message, translations: entry[1].translations })
        }
      }
      // Specification level
      if (this.settings?.enableSpecificationLevel) {
        if (this.textProvided(this.defaultSpecificationMessage?.message)) {
          settingsToUse.messages.push({ id: this.defaultSpecificationMessage?.id, level: "specification", message: this.defaultSpecificationMessage?.message, translations: this.defaultSpecificationMessage?.translations })
        }
        for (let entry of this.specificSpecificationMessages.entries()) {
          if (this.textProvided(entry[1].message)) settingsToUse.messages.push({ id: entry[1].id, level: "specification", identifier: entry[0], message: entry[1].message, translations: entry[1].translations })
        }
      }
    }
    return settingsToUse
  }

  exportDemoReport(level: string): Observable<HttpResponse<ArrayBuffer>> {
    let identifier: number|undefined
    if (this.currentMessageKey?.level == level) {
      identifier = this.currentMessageKey.identifier
    }
    return this.reportService.exportDemoConformanceOverviewCertificateReport(this.communityId, this.reportSettings!, this.prepareSettingsForUse(), level, identifier, this.uploadedStylesheet)
  }

  updateSettings(): Observable<any> {
    return this.reportService.updateConformanceOverviewCertificateSettings(this.communityId, this.reportSettings!, this.prepareSettingsForUse(), this.uploadedStylesheet)
  }

  private placeholderForDomain(indexed?: boolean) {
    if (indexed == true) {
      return { key: Constants.PLACEHOLDER__DOMAIN+'{index}', value: this.i18n.t('placeholders.domainNameIndexed'), select: () => Constants.PLACEHOLDER__DOMAIN+'{0}' }
    } else {
      return { key: Constants.PLACEHOLDER__DOMAIN, value: this.i18n.t('placeholders.domainName') }
    }
  }

  private placeholderForSpecificationGroup(indexed?: boolean) {
    if (indexed == true) {
      return { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP+'{index}', value: this.i18n.t('placeholders.specificationGroupNameIndexed'), select: () => Constants.PLACEHOLDER__SPECIFICATION_GROUP+'{0}' }
    } else {
      return { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP, value: this.i18n.t('placeholders.specificationGroupName') }
    }
  }

  private placeholderForSpecification(indexed?: boolean) {
    if (indexed == true) {
      return { key: Constants.PLACEHOLDER__SPECIFICATION+'{index}', value: this.i18n.t('placeholders.specificationNameIndexed'), select: () => Constants.PLACEHOLDER__SPECIFICATION+'{0}' }
    } else {
      return { key: Constants.PLACEHOLDER__SPECIFICATION, value: this.i18n.t('placeholders.specificationName') }
    }
  }

  private placeholderForSpecificationGroupOption(indexed?: boolean) {
    if (indexed == true) {
      return { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP_OPTION+'{index}', value: this.i18n.t('placeholders.specificationInGroupNameIndexed'), select: () => Constants.PLACEHOLDER__SPECIFICATION_GROUP_OPTION+'{0}' }
    } else {
      return { key: Constants.PLACEHOLDER__SPECIFICATION_GROUP_OPTION, value: this.i18n.t('placeholders.specificationInGroupName') }
    }
  }

  private placeholderForActor(indexed?: boolean) {
    if (indexed == true) {
      return { key: Constants.PLACEHOLDER__ACTOR+'{index}', value: this.i18n.t('placeholders.actorNameIndexed'), select: () => Constants.PLACEHOLDER__ACTOR+'{0}' }
    } else {
      return { key: Constants.PLACEHOLDER__ACTOR, value: this.i18n.t('placeholders.actorName') }
    }
  }

  getPlaceholders(): PlaceholderInfo[] {
    const placeholders: PlaceholderInfo[] = []
    if (this.messageLevel == "all") {
      if (this.communityDomainId != undefined) {
        placeholders.push(this.placeholderForDomain())
      } else {
        placeholders.push(this.placeholderForDomain(true))
      }
      placeholders.push(this.placeholderForSpecification(true))
      placeholders.push(this.placeholderForSpecificationGroup(true))
    } else if (this.messageLevel == "domain") {
      // We have a specific domain.
      placeholders.push(this.placeholderForDomain())
      placeholders.push(this.placeholderForSpecification(true))
      placeholders.push(this.placeholderForSpecificationGroup(true))
    } else if (this.messageLevel == "group") {
      placeholders.push(this.placeholderForDomain())
      placeholders.push(this.placeholderForSpecificationGroup())
      placeholders.push(this.placeholderForSpecificationGroupOption(true))
    } else if (this.messageLevel == "specification") {
      placeholders.push(this.placeholderForDomain())
      if (!this.specificMessageSetting) {
        placeholders.push(this.placeholderForSpecification())
        placeholders.push(this.placeholderForSpecificationGroup())
        placeholders.push(this.placeholderForSpecificationGroupOption())
      } else {
        // Specific specification.
        if (this.selectedGroup == undefined || this.selectedGroup.id == this.noGroupEntry.id) {
          // Specification without a group.
          placeholders.push(this.placeholderForSpecification())
        } else {
          // Specification group option.
          placeholders.push(this.placeholderForSpecificationGroup())
          placeholders.push(this.placeholderForSpecificationGroupOption())
        }
      }
    }
    placeholders.push(this.placeholderForActor(true))
    placeholders.push({ key: Constants.PLACEHOLDER__ORGANISATION, value: this.i18n.t('placeholders.organisationName') })
    placeholders.push({ key: Constants.PLACEHOLDER__SYSTEM, value: this.i18n.t('placeholders.systemName') })
    placeholders.push({ key: Constants.PLACEHOLDER__SNAPSHOT, value: this.i18n.t('placeholders.snapshot') })
    placeholders.push({ key: Constants.PLACEHOLDER__BADGE+'{index}', value: this.i18n.t('placeholders.badgeIndexed'), select: () => Constants.PLACEHOLDER__BADGE+'{0}'})
    placeholders.push({ key: Constants.PLACEHOLDER__BADGE+'{index|width}', value: this.i18n.t('placeholders.badgeIndexedWidth'), select: () => Constants.PLACEHOLDER__BADGE+'{0|100}'})
    placeholders.push({ key: Constants.PLACEHOLDER__BADGES+'{layout}', value: this.i18n.t('placeholders.badgesLayout'), select: () => Constants.PLACEHOLDER__BADGES+'{horizontal}'})
    placeholders.push({ key: Constants.PLACEHOLDER__BADGES+'{layout|width}', value: this.i18n.t('placeholders.badgesLayoutWidth'), select: () => Constants.PLACEHOLDER__BADGES+'{horizontal|100}'})
    placeholders.push({ key: Constants.PLACEHOLDER__REPORT_DATE+'{format}', value: this.i18n.t('placeholders.reportDate'), select: () => Constants.PLACEHOLDER__REPORT_DATE+'{dd/MM/yyyy}' })
    placeholders.push({ key: Constants.PLACEHOLDER__LAST_UPDATE_DATE+'{format}', value: this.i18n.t('placeholders.lastUpdateDate'), select: () => Constants.PLACEHOLDER__LAST_UPDATE_DATE+'{dd/MM/yyyy}' })
    placeholders.push({ key: Constants.PLACEHOLDER__PAGE_BREAK, value: this.i18n.t('placeholders.pageBreak') })
    return placeholders
  }

  loadAdditionalData(): Observable<any> {
    return this.conformanceService.getCommunityDomains(this.communityId)
    .pipe(
      map((data) => {
        this.communityDomainId = data.linkedDomain
        this.allDomains = data.domains
        if (this.settings?.includeMessage) {
          this.cacheMessages()
          this.includeMessageChanged()
          if (this.settings.enableDomainLevel) {
            this.settings.enableDomainLevel = this.communityDomainId == undefined
          }
          if (!this.settings.enableAllLevel) {
            if (this.settings.enableDomainLevel) this.messageLevel = "domain"
            if (this.settings.enableGroupLevel) this.messageLevel = "group"
            if (this.settings.enableSpecificationLevel) this.messageLevel = "specification"
          }
        }
        this.messageBlockAnimated = false
        this.reportEnabledOptionChanged()
      })
      , share()
    )
  }

  private cacheMessages() {
    if (this.settings?.messages) {
      for (let messageDefinition of this.settings.messages) {
        this.applyMessage(messageDefinition, messageDefinition.message, messageDefinition.translations?.['message'] ?? {})
      }
    }
  }

  levelBlockExpanded() {
    this.messageBlockAnimated = true
    this.focusFirstTextField()
  }

  reportEnabledOptionChanged() {
    setTimeout(() => {
      if (this.settings) {
        if ((!this.settings.enableAllLevel && this.messageLevel == "all") ||
              (!this.settings.enableDomainLevel && this.messageLevel == "domain") ||
              (!this.settings.enableGroupLevel && this.messageLevel == "group") ||
              (!this.settings.enableSpecificationLevel && this.messageLevel == "specification")) {
          if (this.settings.enableAllLevel) this.messageLevel = "all"
          if (this.settings.enableDomainLevel) this.messageLevel = "domain"
          if (this.settings.enableGroupLevel) this.messageLevel = "group"
          if (this.settings.enableSpecificationLevel) this.messageLevel = "specification"
          this.messageLevelChanged()
        }
      }
      const newValue = this.settings != undefined && (this.settings.enableAllLevel! || this.settings.enableDomainLevel! || this.settings.enableGroupLevel! || this.settings.enableSpecificationLevel!)
      this.messageBlockAnimated = newValue == this.anyLevelEnabled
      this.anyLevelEnabled = newValue
      if (this.anyLevelEnabled) {
        this.messageBlockAnimated = false
      }
      this.levelAnimated = true
    }, 1)
  }

  includeMessageChanged() {
    if (this.allDomains && this.allGroups == undefined) {
      // Load also groups and specs.
      const domainIds = this.allDomains.map((domain) => domain.id)
      const groupsObservable = this.specificationService.getSpecificationGroupsOfDomains(domainIds)
      const specsObservable = this.conformanceService.getSpecificationsWithIds(undefined, domainIds, undefined)
      forkJoin([groupsObservable, specsObservable]).subscribe((results) => {
        this.allGroups = results[0]
        for (let group of this.allGroups) {
          if (!this.groupsPerDomain.has(group.domain)) {
            this.groupsPerDomain.set(group.domain, [])
          }
          this.groupsPerDomain.get(group.domain)!.push(group)
        }
        this.allSpecifications = results[1]
        for (let spec of this.allSpecifications) {
          if (spec.group != undefined) {
            if (!this.specsPerGroup.has(spec.group)) {
              this.specsPerGroup.set(spec.group, [])
            }
            this.specsPerGroup.get(spec.group)!.push(spec)
          } else {
            if (!this.specsPerDomain.has(spec.domain)) {
              this.specsPerDomain.set(spec.domain, [])
            }
            this.specsPerDomain.get(spec.domain)!.push(spec)
          }
        }
        this.domains = this.allDomains
        if (this.domains && this.domains.length > 0) {
          this.selectedDomain = this.domains[0]
          this.domainChanged()
        }
      })
    }
  }

  messageLevelChanged() {
    setTimeout(() => {
      if (this.messageLevel == "domain") {
        this.domains = this.allDomains
        this.selectedGroup = undefined
        this.selectedSpecification = undefined
      } else if (this.messageLevel == "group") {
        this.domains = this.allDomains?.filter((domain) => this.groupsPerDomain.has(domain.id))
        this.selectedSpecification = undefined
      } else if (this.messageLevel == "specification") {
        this.domains = this.allDomains?.filter((domain) => this.groupsPerDomain.has(domain.id) || this.specsPerDomain.has(domain.id))
      } else {
        this.domains = []
        this.selectedDomain = undefined
        this.selectedGroup = undefined
        this.selectedSpecification = undefined
      }
      this.specificMessageSetting = false
      this.toggleSpecificMessageSetting()
    }, 1)
  }

  toggleSpecificMessageSetting() {
    if (this.specificMessageSetting && this.domains && this.domains.length > 0) {
      if (this.selectedDomain != undefined) {
        this.selectedDomain = this.domains.find((domain) => domain.id == this.selectedDomain!.id)
      }
      if (this.selectedDomain == undefined) {
        this.selectedDomain = this.domains[0]
      }
    } else {
      this.selectedDomain = undefined
    }
    this.domainChanged()
  }

  domainChanged() {
    if (this.selectedDomain != undefined) {
      if (this.groupsPerDomain.has(this.selectedDomain.id)) {
        // The selected domain has groups.
        if (this.messageLevel == "group") {
          this.groups = this.groupsPerDomain.get(this.selectedDomain.id)
          if (this.groups != undefined) {
            if (this.selectedGroup != undefined) {
              this.selectedGroup = this.groups.find((group) => group.id == this.selectedGroup!.id)
            }
            if (this.selectedGroup == undefined && this.groups.length > 0) {
              this.selectedGroup = this.groups[0]
            }
          }
        } else if (this.messageLevel == "specification") {
          this.groups = this.groupsPerDomain.get(this.selectedDomain.id)?.filter((group) => this.specsPerGroup.has(group.id))
          if (this.groups != undefined) {
            if (this.selectedGroup != undefined) {
              this.selectedGroup = this.groups.find((group) => group.id == this.selectedGroup!.id)
            }
            if (this.selectedGroup == undefined) {
              if (this.specsPerDomain.has(this.selectedDomain.id)) {
                this.selectedGroup = (this.noGroupEntry as SpecificationGroup)
              } else if (this.groups.length > 0) {
                this.selectedGroup = this.groups[0]
              }
            }
          }
        }
      } else if (this.specsPerDomain.has(this.selectedDomain.id)) {
        // The selected domain has specifications.
        this.groups = []
        this.selectedGroup = (this.noGroupEntry as SpecificationGroup)
      }
    }
    if (this.communityDomainId != undefined) {
      this.domainChangedEmitter.emit(this.communityDomainId)
    } else {
      if (this.messageLevel == "all" || this.messageLevel == "domain" && !this.specificMessageSetting) {
        this.domainChangedEmitter.emit(undefined)
      } else {
        this.domainChangedEmitter.emit(this.selectedDomain?.id)
      }
    }
    this.groupChanged(true)
    this.prepareMessage()
  }

  groupChanged(skipMessageUpdate?: boolean) {
    if (this.selectedGroup != undefined && this.messageLevel == "specification") {
      if (this.selectedGroup.id == this.noGroupEntry.id) {
        if (this.selectedDomain != undefined) {
          this.specifications = this.specsPerDomain.get(this.selectedDomain.id)
          this.specificationSelectLabel = this.i18n.t('admin.reports.specificationLabel')
        }
      } else {
        if (this.specsPerGroup.has(this.selectedGroup.id)) {
          this.specifications = this.specsPerGroup.get(this.selectedGroup.id)
          this.specificationSelectLabel = this.i18n.t('admin.reports.specificationInGroupLabel')
        }
      }
      if (this.specifications && this.specifications.length > 0) {
        this.selectedSpecification = this.specifications[0]
        this.specificationChanged(true)
      }
    }
    if (skipMessageUpdate != true) {
      this.prepareMessage()
    }
  }

  specificationChanged(skipMessageUpdate?: boolean) {
    if (skipMessageUpdate != true) {
      this.prepareMessage()
    }
  }

  clearCurrentMessage() {
    this.currentMessageContent = undefined
    this.currentMessageTranslations = {}
    this.applyMessage(this.currentMessageKey, this.currentMessageContent, this.currentMessageTranslations)
  }

  /** The message recorded for a message definition (by level and identifier), if any. */
  private storedMessage(messageInfo: ConformanceOverviewMessage|undefined): ConformanceOverviewMessage|undefined {
    if (messageInfo) {
      if (messageInfo.level == "all") return this.aggregateMessage
      if (messageInfo.level == "domain") return messageInfo.identifier == undefined ? this.defaultDomainMessage : this.specificDomainMessages.get(messageInfo.identifier)
      if (messageInfo.level == "group") return messageInfo.identifier == undefined ? this.defaultGroupMessage : this.specificGroupMessages.get(messageInfo.identifier)
      return messageInfo.identifier == undefined ? this.defaultSpecificationMessage : this.specificSpecificationMessages.get(messageInfo.identifier)
    }
    return undefined
  }

  applyMessage(messageInfo: ConformanceOverviewMessage|undefined, messageContent: string|undefined, translations?: Record<string, string>) {
    this.applyMessageContent(messageInfo, messageContent)
    if (translations != undefined) {
      const stored = this.storedMessage(messageInfo)
      if (stored) {
        stored.translations = { message: translations }
      }
    }
  }

  private applyMessageContent(messageInfo: ConformanceOverviewMessage|undefined, messageContent: string|undefined) {
    if (messageInfo) {
      if (messageInfo.level == "all") {
        if (this.aggregateMessage) {
          this.aggregateMessage.message = messageContent
        } else {
          this.aggregateMessage = { id: messageInfo.id, level: "all", message: messageContent }
        }
      } else if (messageInfo.level == "domain" && messageInfo.identifier == undefined) {
        if (this.defaultDomainMessage) {
          this.defaultDomainMessage.message = messageContent
        } else {
          this.defaultDomainMessage = { id: messageInfo.id, level: "domain", message: messageContent }
        }
      } else if (messageInfo.level == "domain" && messageInfo.identifier != undefined) {
        if (this.specificDomainMessages.has(messageInfo.identifier)) {
          this.specificDomainMessages.get(messageInfo.identifier)!.message = messageContent
        } else {
          this.specificDomainMessages.set(messageInfo.identifier, { id: messageInfo.id, level: "domain", identifier: messageInfo.identifier, message: messageContent })
        }
      } else if (messageInfo.level == "group" && messageInfo.identifier == undefined) {
        if (this.defaultGroupMessage) {
          this.defaultGroupMessage.message = messageContent
        } else {
          this.defaultGroupMessage = { id: messageInfo.id, level: "group", message: messageContent }
        }
      } else if (messageInfo.level == "group" && messageInfo.identifier != undefined) {
        if (this.specificGroupMessages.has(messageInfo.identifier)) {
          this.specificGroupMessages.get(messageInfo.identifier)!.message = messageContent
        } else {
          this.specificGroupMessages.set(messageInfo.identifier, { id: messageInfo.id, level: "group", identifier: messageInfo.identifier, message: messageContent })
        }
      } else if (messageInfo.level == "specification" && messageInfo.identifier == undefined) {
        if (this.defaultSpecificationMessage) {
          this.defaultSpecificationMessage.message = messageContent
        } else {
          this.defaultSpecificationMessage = { id: messageInfo.id, level: "specification", message: messageContent }
        }
      } else if (messageInfo.level == "specification" && messageInfo.identifier != undefined) {
        if (this.specificSpecificationMessages.has(messageInfo.identifier)) {
          this.specificSpecificationMessages.get(messageInfo.identifier)!.message = messageContent
        } else {
          this.specificSpecificationMessages.set(messageInfo.identifier, { id: messageInfo.id, level: "specification", identifier: messageInfo.identifier, message: messageContent })
        }
      }
    }
  }

  prepareMessage() {
    this.placeholders = this.getPlaceholders()
    this.applyMessage(this.currentMessageKey, this.currentMessageContent, this.currentMessageTranslations)
    if (this.messageLevel == "all") {
      this.currentMessageContent = this.aggregateMessage?.message
      this.currentMessageKey = { level: "all" }
    } else if (this.messageLevel == "domain" && !this.specificMessageSetting) {
      this.currentMessageContent = this.defaultDomainMessage?.message
      this.currentMessageKey = { level: "domain" }
    } else if (this.messageLevel == "domain" && this.selectedDomain != undefined) {
      this.currentMessageContent = this.specificDomainMessages.get(this.selectedDomain.id)?.message
      this.currentMessageKey = { level: "domain", identifier: this.selectedDomain.id }
    } else if (this.messageLevel == "group" && !this.specificMessageSetting) {
      this.currentMessageContent = this.defaultGroupMessage?.message
      this.currentMessageKey = { level: "group" }
    } else if (this.messageLevel == "group" && this.selectedGroup != undefined) {
      this.currentMessageContent = this.specificGroupMessages.get(this.selectedGroup.id)?.message
      this.currentMessageKey = { level: "group", identifier: this.selectedGroup.id }
    } else if (this.messageLevel == "specification" && !this.specificMessageSetting) {
      this.currentMessageContent = this.defaultSpecificationMessage?.message
      this.currentMessageKey = { level: "specification" }
    } else if (this.messageLevel == "specification" && this.selectedSpecification != undefined) {
      this.currentMessageContent = this.specificSpecificationMessages.get(this.selectedSpecification.id)?.message
      this.currentMessageKey = { level: "specification", identifier: this.selectedSpecification.id }
    } else {
      this.currentMessageKey = undefined
      this.currentMessageContent = undefined
    }
    this.currentMessageTranslations = this.storedMessage(this.currentMessageKey)?.translations?.['message'] ?? {}
  }

  getReportType(): number {
    return Constants.REPORT_TYPE.CONFORMANCE_OVERVIEW_CERTIFICATE
  }

}
