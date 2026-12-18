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

import {Component, EventEmitter, inject, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {compareText, I18nService} from 'src/app/services/i18n.service';
import {forkJoin, map, mergeMap, Observable, of, share} from 'rxjs';
import {CommunityService} from 'src/app/services/community.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {CommunityResource} from 'src/app/types/community-resource';
import {KeyValue} from 'src/app/types/key-value';
import {FilterUpdate} from '../test-filter/filter-update';
import {MultiSelectConfig} from '../multi-select-filter/multi-select-config';
import {PlaceholderInfo} from './placeholder-info';
import {PlaceholderOption} from './placeholder-option';
import {OrganisationParameter} from 'src/app/types/organisation-parameter';
import {SystemParameter} from 'src/app/types/system-parameter';
import {Constants} from 'src/app/common/constants';
import {CommunityResourceService} from '../../services/community-resource.service';
import {DomainParameterService} from '../../services/domain-parameter.service';

@Component({
    selector: 'app-placeholder-selector',
    templateUrl: './placeholder-selector.component.html',
    styleUrls: ['./placeholder-selector.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class PlaceholderSelectorComponent implements OnInit {

  private readonly i18n = inject(I18nService)

  @Input() placeholders: PlaceholderInfo[] = []
  @Input() domainParameters: boolean = false
  @Input() domainId?: number
  @Input() organisationParameters: boolean = false
  @Input() systemParameters: boolean = false
  @Input() resources: boolean = false
  @Input() systemResources: boolean = false
  @Input() community?: number
  @Input() domainChanged?: EventEmitter<number>

  domainParameterCache = new Map<number, KeyValue[]>()
  domainParameterPlaceholders?: KeyValue[]
  organisationParameterPlaceholders?: KeyValue[]
  systemParameterPlaceholders?: KeyValue[]
  placeholderConfig?: MultiSelectConfig<PlaceholderOption>
  resourceConfig?: MultiSelectConfig<CommunityResource>
  resourceTooltipKey = 'placeholders.communityResourcesTooltip'

  constructor(
    private readonly dataService: DataService,
    private readonly popupService: PopupService,
    private readonly domainParameterService: DomainParameterService,
    private readonly communityService: CommunityService,
    private readonly communityResourceService: CommunityResourceService
  ) { }

  ngOnInit(): void {
    // Determine community ID
    let communityIdToUse: number|undefined;
    if (this.dataService.isCommunityAdmin) {
      communityIdToUse = this.dataService.community?.id
    } else {
      communityIdToUse = this.community
    }
    // Domain parameters
    const domainParameterObservable = this.updateDomainParameters(this.domainId)
    // Organisation properties
    let organisationParameterObservable: Observable<OrganisationParameter[]>
    if (this.organisationParameters && communityIdToUse) {
      organisationParameterObservable = this.communityService.getOrganisationParameters(communityIdToUse, true)
    } else {
      organisationParameterObservable = of([])
    }
    // System properties
    let systemParameterObservable: Observable<SystemParameter[]>
    if (this.systemParameters && communityIdToUse) {
      systemParameterObservable = this.communityService.getSystemParameters(communityIdToUse, true)
    } else {
      systemParameterObservable = of([])
    }
    // Placeholders and parameters in a single control
    this.placeholderConfig = {
      name: 'placeholders',
      textField: 'key',
      filterLabel: this.i18n.t('placeholders.copyPlaceholderText'),
      filterLabelIcon: Constants.BUTTON_ICON.CLIPBOARD,
      singleSelection: true,
      decorationOnNewLine: true,
      squashItemsWithSameText: false,
      textDecorator: (item) => item.description,
      loader: () => this.loadOptions()
    }
    // Retrieve all results
    forkJoin([domainParameterObservable, organisationParameterObservable, systemParameterObservable]).subscribe((data) => {
      // Domain parameters
      this.domainParameterPlaceholders = data[0]
      // Organisation parameters
      if (data[1].length > 0) {
        this.organisationParameterPlaceholders = []
        for (let parameter of data[1]) {
          let description = parameter.desc
          if (description == undefined) description = ''
          this.organisationParameterPlaceholders.push({
            key: '$ORGANISATION{'+parameter.testKey+'}',
            value: description
          })
        }
      }
      // System parameters
      if (data[2].length > 0) {
        this.systemParameterPlaceholders = []
        for (let parameter of data[2]) {
          let description = parameter.desc
          if (description == undefined) description = ''
          this.systemParameterPlaceholders.push({
            key: '$SYSTEM{'+parameter.testKey+'}',
            value: description
          })
        }
      }
    })
    // Resources (community and/or system-wide) in a single control
    const withCommunityResources = this.resources && communityIdToUse != undefined
    const withSystemResources = this.systemResources
    if (withCommunityResources || withSystemResources) {
      const both = withCommunityResources && withSystemResources
      if (both) {
        this.resourceTooltipKey = 'placeholders.resourcesTooltip'
      } else if (withCommunityResources) {
        this.resourceTooltipKey = 'placeholders.communityResourcesTooltip'
      } else {
        this.resourceTooltipKey = 'placeholders.systemResourcesTooltip'
      }
      this.resourceConfig = {
        name: 'resources',
        textField: 'name',
        filterLabel: this.i18n.t('placeholders.copyResourceReference'),
        filterLabelIcon: Constants.BUTTON_ICON.CLIPBOARD,
        singleSelection: true,
        // The hint distinguishes system-wide resources only when both kinds are listed.
        textDecorator: both ? (item) => item.community == Constants.DEFAULT_COMMUNITY_ID ? this.i18n.t('placeholders.systemWideHint') : '' : undefined,
        loader: () => {
          return forkJoin([
            withCommunityResources ? this.communityResourceService.getCommunityResources(communityIdToUse!) : of([] as CommunityResource[]),
            withSystemResources ? this.communityResourceService.getSystemResources() : of([] as CommunityResource[])
          ]).pipe(
            map(([communityResources, systemResources]) => {
              // Community resources are listed first so that they come first when names are equal (the sort is stable).
              return [...communityResources, ...systemResources].sort((a, b) => compareText(a.name, b.name))
            })
          )
        }
      }
    }
    // Listen for domain changes
    if (this.domainChanged) {
      this.domainChanged.subscribe((newDomainId) => {
        if (this.domainId != newDomainId) {
          this.domainId = newDomainId
          this.updateDomainParameters(newDomainId).subscribe((data) =>{
            this.domainParameterPlaceholders = data
          })
        }
      })
    }
  }

  updateDomainParameters(domainId: number|undefined): Observable<KeyValue[]> {
    if (this.domainParameters && domainId != undefined) {
      if (this.domainParameterCache.has(domainId)) {
        return of(this.domainParameterCache.get(domainId)!)
      } else {
        return this.domainParameterService.getDomainParameters(domainId, false, true)
          .pipe(
            mergeMap((data) => {
              const domainParameterPlaceholders = []
              for (let parameter of data) {
                let description = parameter.description
                if (description == undefined) description = ''
                domainParameterPlaceholders.push({
                  key: Constants.PLACEHOLDER__DOMAIN+'{'+parameter.name+'}',
                  value: description
                })
              }
              this.domainParameterCache.set(domainId, domainParameterPlaceholders)
              return of(domainParameterPlaceholders)
            }), share()
          )
      }
    } else {
      return of([])
    }
  }

  get hasPlaceholders(): boolean {
    return this.placeholders.length > 0
      || (this.domainParameters && (this.domainParameterPlaceholders?.length ?? 0) > 0)
      || (this.organisationParameters && (this.organisationParameterPlaceholders?.length ?? 0) > 0)
      || (this.systemParameters && (this.systemParameterPlaceholders?.length ?? 0) > 0)
  }

  /**
   * The options are determined whenever the control is opened, as the available placeholders can change while the page
   * is displayed (e.g. the domain's parameters or the placeholders for the selected message level).
   */
  private loadOptions(): Observable<PlaceholderOption[]> {
    const groups: { label: string, placeholders: KeyValue[]|PlaceholderInfo[] }[] = [
      { label: this.i18n.t('placeholders.groupPlaceholders'), placeholders: this.placeholders },
      { label: this.i18n.t('placeholders.groupDomainParameters'), placeholders: this.domainParameters ? (this.domainParameterPlaceholders ?? []) : [] },
      { label: this.i18n.t('placeholders.groupOrganisationProperties'), placeholders: this.organisationParameters ? (this.organisationParameterPlaceholders ?? []) : [] },
      { label: this.i18n.t('placeholders.groupSystemProperties'), placeholders: this.systemParameters ? (this.systemParameterPlaceholders ?? []) : [] }
    ].filter((group) => group.placeholders.length > 0)
    const options: PlaceholderOption[] = []
    let id = 0
    for (const group of groups) {
      for (const placeholder of group.placeholders as PlaceholderInfo[]) {
        options.push({
          id: id++,
          key: placeholder.key,
          description: placeholder.value,
          group: group.label,
          valueToCopy: placeholder.select ? placeholder.select() : placeholder.key
        })
      }
    }
    // Group headings are only useful if there is more than one group.
    this.placeholderConfig!.groupField = groups.length > 1 ? 'group' : undefined
    return of(options)
  }

  placeholderSelected(update: FilterUpdate<PlaceholderOption>) {
    if (update.values.active.length > 0) {
      this.copyValue(update.values.active[0].valueToCopy, this.i18n.t('placeholders.copied'))
    }
  }

  private copyValue(value: string, message: string) {
    this.dataService.copyToClipboard(value).subscribe(() => {
      this.popupService.success(message)
    })
  }

  resourceSelected(update: FilterUpdate<CommunityResource>) {
    if (update.values.active.length > 0) {
      // The reference (resources/... or systemResources/...) is determined by the server according to the resource's type.
      this.copyValue(update.values.active[0].reference, this.i18n.t('placeholders.resourceReferenceCopied'))
    }
  }

  protected readonly Constants = Constants;
}
