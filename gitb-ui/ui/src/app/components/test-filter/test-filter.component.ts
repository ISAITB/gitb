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

import {inject, AfterViewInit, Component, EventEmitter, Input, OnInit, Output, ViewChild, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {DataService} from 'src/app/services/data.service';
import {FilterState} from 'src/app/types/filter-state';
import {forkJoin, Observable, of} from 'rxjs';
import {mergeMap} from 'rxjs/operators';
import {formatDate} from '@angular/common';
import {Domain} from 'src/app/types/domain';
import {Specification} from 'src/app/types/specification';
import {Actor} from 'src/app/types/actor';
import {TestCase} from 'src/app/types/test-case';
import {TestSuiteWithTestCases} from 'src/app/types/test-suite-with-test-cases';
import {Community} from 'src/app/types/community';
import {Organisation} from 'src/app/types/organisation.type';
import {System} from 'src/app/types/system';
import {OrganisationParameter} from 'src/app/types/organisation-parameter';
import {SystemParameter} from 'src/app/types/system-parameter';
import {CustomProperty} from '../custom-property-filter/custom-property';
import {MultiSelectConfig} from '../multi-select-filter/multi-select-config';
import {IdLabel} from 'src/app/types/id-label';
import {NumberSet} from 'src/app/types/number-set';
import {ConformanceService} from 'src/app/services/conformance.service';
import {TestSuiteService} from 'src/app/services/test-suite.service';
import {ReportService} from 'src/app/services/report.service';
import {CommunityService} from 'src/app/services/community.service';
import {OrganisationService} from 'src/app/services/organisation.service';
import {SystemService} from 'src/app/services/system.service';
import {SpecificationGroup} from 'src/app/types/specification-group';
import {SpecificationService} from 'src/app/services/specification.service';
import {FilterValues} from './filter-values';
import {FilterUpdate} from './filter-update';
import {EntityWithId} from 'src/app/types/entity-with-id';
import {Utils} from '../../common/utils';
import {DateRange} from '../date-range/date-range';
import {TextFilterComponentApi} from '../text-filter/text-filter-component-api';
import {TestFlagForUser} from 'src/app/types/test-flag-for-user';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-test-filter',
    templateUrl: './test-filter.component.html',
    styleUrls: ['./test-filter.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TestFilterComponent implements OnInit, AfterViewInit {
  private readonly i18n = inject(I18nService)

  @Input() filterState!: FilterState
  @Input() communityId?: number
  @Input() organisationId?: number
  @Input() embedded = false
  @Input() commands?: EventEmitter<number>
  @Input() initialSessionId?: string
  @Input() initialTestCaseId?: number
  @Input() initialSystemId?: number
  @Input() snapshotId?: number
  /** Whether the result filter also offers to include archived (conformance statement) entries. */
  @Input() archivedResultOption = false
  /** The result of a previous currentFilters() call (e.g. saved when leaving this page), used to
   * fully restore the filter selections - including custom properties and dates - on arrival. */
  @Input() initialFilters?: {[key: string]: any}

  @Input() loadDomainsFn?: () => Observable<Domain[]>
  @Input() loadSpecificationsFn?: () => Observable<Specification[]>
  @Input() loadSpecificationGroupsFn?: () => Observable<SpecificationGroup[]>
  @Input() loadActorsFn?: () => Observable<Actor[]>
  @Input() loadTestSuitesFn?: () => Observable<TestSuiteWithTestCases[]>
  @Input() loadTestCasesFn?: () => Observable<TestCase[]>
  @Input() loadCommunitiesFn?: () => Observable<Community[]>
  @Input() loadOrganisationsFn?: () => Observable<Organisation[]>
  @Input() loadSystemsFn?: () => Observable<System[]>
  @Input() loadOrganisationPropertiesFn?: (_: number) => Observable<OrganisationParameter[]>
  @Input() loadSystemPropertiesFn?: (_: number) => Observable<SystemParameter[]>

  /** Whether the "Copy API payload" option is offered (REST API available to the current user). */
  @Input() showCopyApiPayload = false
  /** Whether the REST API payload is being prepared and copied (the control is shown as pending meanwhile). */
  @Input() copyApiPayloadPending = false

  @Output() onApply = new EventEmitter<any>()
  /** Emitted when the user asks to copy the REST API search payload matching the current filters. */
  @Output() copyApiPayload = new EventEmitter<void>()
  /** Emitted while the organisation/system custom properties (needed before the panel can
   * expand) are being loaded - lets an embedding parent (e.g. the conformance dashboard's
   * external "Filter..." button) show its own loading feedback, given that in embedded mode
   * this component's own header (and pending icon) isn't rendered. */
  @Output() loadingStatus = new EventEmitter<boolean>()

  @ViewChild("commentFilter") commentFilterComponent?: TextFilterComponentApi

  Constants = Constants
  filterValues: { [key: string]: FilterValues<EntityWithId> } = {}
  organisationProperties: Array<CustomProperty> = []
  systemProperties: Array<{id?: number, value?: string, uuid?: number}> = []
  definedFilters: { [key: string]: boolean } = {}
  showFiltering = false
  sessionId?: string
  uuidCounter = 0
  cachedOrganisationProperties: { [key: string]: OrganisationParameter[] } = {}
  cachedSystemProperties: { [key: string]: SystemParameter[] } = {}
  availableOrganisationProperties: OrganisationParameter[] = []
  availableSystemProperties: SystemParameter[] = []
  filterDropdownSettings: {[key: string]: MultiSelectConfig<EntityWithId>} = {}

  startDateModel?: DateRange
  endDateModel?: DateRange
  withComments = false
  commentText?: string
  addingOrganisationProperty = false
  addingSystemProperty = false
  loadingOrganisationProperties = false
  loadingSystemProperties = false
  applicableCommunityId?: number
  names: {[key: string]: string} = {}

  /** Sentinel id for the "Unflagged" filter entry - safely outside real (positive, auto-increment) flag ids. */
  private static readonly UNFLAGGED_ID = -1
  /** Maps a flag filter option's id to the real flag ids it represents - for organisation users this
   * groups flags that resolve to the same (name, colour) presentation under one representative id
   * (the first flag in the group); for administrators it's always a single-element identity mapping. */
  flagGroupMap: {[id: number]: number[]} = {}
  showFlagFilter = false

  initialised = false
  showOrganisationProperties = false
  showSystemProperties = false
  filterCollapsedFinished = false

  constructor(
    public readonly dataService: DataService,
    private readonly conformanceService: ConformanceService,
    private readonly testSuiteService: TestSuiteService,
    private readonly reportService: ReportService,
    private readonly communityService: CommunityService,
    private readonly organisationService: OrganisationService,
    private readonly systemService: SystemService,
    private readonly specificationService: SpecificationService
  ) { }

  ngOnInit(): void {
    // Set up filter title names
    this.names[Constants.FILTER_TYPE.ACTOR] = this.dataService.labelActor()
    this.names[Constants.FILTER_TYPE.COMMUNITY] = this.i18n.t('common.term.community')
    this.names[Constants.FILTER_TYPE.DOMAIN] = this.dataService.labelDomain()
    this.names[Constants.FILTER_TYPE.END_TIME] = this.i18n.t('common.term.endTime')
    this.names[Constants.FILTER_TYPE.ORGANISATION] = this.dataService.labelOrganisation()
    this.names[Constants.FILTER_TYPE.ORGANISATION_PROPERTY] = this.i18n.t('testFilter.organisationProperties')
    this.names[Constants.FILTER_TYPE.RESULT] = this.i18n.t('common.term.result')
    this.names[Constants.FILTER_TYPE.SESSION] = this.i18n.t('common.term.session')
    this.names[Constants.FILTER_TYPE.COMMENTS] = this.i18n.t('testFilter.comment')
    this.names[Constants.FILTER_TYPE.SPECIFICATION] = this.dataService.labelSpecification()
    this.names[Constants.FILTER_TYPE.SPECIFICATION_GROUP] = this.dataService.labelSpecificationGroup()
    this.names[Constants.FILTER_TYPE.START_TIME] = this.i18n.t('common.term.startTime')
    this.names[Constants.FILTER_TYPE.SYSTEM] = this.dataService.labelSystem()
    this.names[Constants.FILTER_TYPE.SYSTEM_PROPERTY] = this.i18n.t('testFilter.systemProperties')
    this.names[Constants.FILTER_TYPE.TEST_CASE] = this.i18n.t('common.term.testCase')
    this.names[Constants.FILTER_TYPE.TEST_SUITE] = this.i18n.t('common.term.testSuite')
    this.names[Constants.FILTER_TYPE.FLAG] = this.i18n.t('common.term.flag')
    if (this.filterState.names != undefined) {
      for (let filter in this.filterState.names) {
        if (this.filterState.names[filter] != undefined) {
          this.names[filter] = this.filterState.names[filter]
        }
      }
    }
    this.resetApplicableCommunityId()
    this.filterState.filterData = this.currentFilters.bind(this)
    for (let filterType of this.filterState.filters) {
      this.definedFilters[filterType] = true
    }
    this.setupDefaultLoadFunctions()
    this.initialiseIfDefined(Constants.FILTER_TYPE.DOMAIN, { name: Constants.FILTER_TYPE.DOMAIN, textField: 'sname', loader: this.loadDomainsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.SPECIFICATION, { name: Constants.FILTER_TYPE.SPECIFICATION, textField: 'sname', loader: this.loadSpecificationsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.SPECIFICATION_GROUP, { name: Constants.FILTER_TYPE.SPECIFICATION_GROUP, textField: 'sname', loader: this.loadSpecificationGroupsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.ACTOR, { name: Constants.FILTER_TYPE.ACTOR, textField: 'name', loader: this.loadActorsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.TEST_SUITE, { name: Constants.FILTER_TYPE.TEST_SUITE, textField: 'sname', loader: this.loadTestSuitesFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.TEST_CASE, { name: Constants.FILTER_TYPE.TEST_CASE, textField: 'sname', loader: this.loadTestCasesFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.COMMUNITY, { name: Constants.FILTER_TYPE.COMMUNITY, textField: 'sname', loader: this.loadCommunitiesFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.ORGANISATION, { name: Constants.FILTER_TYPE.ORGANISATION, textField: 'sname', loader: this.loadOrganisationsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.SYSTEM, { name: Constants.FILTER_TYPE.SYSTEM, textField: 'sname', loader: this.loadSystemsFn, sortAvailableItems: true,clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true })
    this.initialiseIfDefined(Constants.FILTER_TYPE.RESULT, { name: Constants.FILTER_TYPE.RESULT, textField: 'label', iconField: 'icon', loader: this.loadTestResults.bind(this), clearItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true } )
    this.initialiseIfDefined(Constants.FILTER_TYPE.FLAG, { name: Constants.FILTER_TYPE.FLAG, textField: 'label', iconField: 'icon', iconColourField: 'iconColour', loader: this.loadTestFlags.bind(this), clearItems: new EventEmitter(), replaceItems: new EventEmitter(), replaceSelectedItems: new EventEmitter(), showAsFormControl: true } )
    this.refreshFlagFilter()
    if (this.commands) {
      this.commands.subscribe((command) => {
        this.handleCommand(command)
      })
    }
    this.filterCollapsedFinished = !this.showFiltering || !this.initialised
    this.sessionId = this.initialSessionId
    if (this.initialTestCaseId != undefined) {
      const initialTestCase: TestCase = { id: this.initialTestCaseId, identifier: '', sname: '' } // This will be replaced on load
      this.filterDropdownSettings[Constants.FILTER_TYPE.TEST_CASE].initialValues = [ initialTestCase ]
    }
    if (this.initialSystemId != undefined) {
      const initialSystem: System = { id: this.initialSystemId, identifier: '', sname: '', fname: '', apiKey: '', owner: -1 } // This will be replaced on load
      this.filterDropdownSettings[Constants.FILTER_TYPE.SYSTEM].initialValues = [ initialSystem ]
    }
    if (this.initialFilters != undefined) {
      this.restoreFromInitialFilters(this.initialFilters)
    }
  }

  ngAfterViewInit(): void {
    if (this.initialFilters?.hasComments === true) {
      // The comment toggle's checked state is local UI state on the child component - sync it
      // explicitly (the comment text itself is restored via the [(ngModel)] binding to commentText).
      this.commentFilterComponent?.setToggleValue(true)
    }
  }

  /** Restores every applicable filter selection (dropdown ids, dates, session id, comments, custom
   * properties) from a previously captured currentFilters() object - each dropdown's placeholder
   * initial values get replaced with the full entity once its loader runs, matching the existing
   * initialTestCaseId/initialSystemId pattern above. */
  private restoreFromInitialFilters(filters: {[key: string]: any}) {
    this.setInitialValuesForIds(Constants.FILTER_TYPE.DOMAIN, filters[Constants.FILTER_TYPE.DOMAIN])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.SPECIFICATION_GROUP, filters[Constants.FILTER_TYPE.SPECIFICATION_GROUP])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.SPECIFICATION, filters[Constants.FILTER_TYPE.SPECIFICATION])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.ACTOR, filters[Constants.FILTER_TYPE.ACTOR])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.TEST_SUITE, filters[Constants.FILTER_TYPE.TEST_SUITE])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.TEST_CASE, filters[Constants.FILTER_TYPE.TEST_CASE])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.COMMUNITY, filters[Constants.FILTER_TYPE.COMMUNITY])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.ORGANISATION, filters[Constants.FILTER_TYPE.ORGANISATION])
    this.setInitialValuesForIds(Constants.FILTER_TYPE.SYSTEM, filters[Constants.FILTER_TYPE.SYSTEM])
    if (this.filterDefined(Constants.FILTER_TYPE.RESULT) && filters[Constants.FILTER_TYPE.RESULT] != undefined) {
      // Result values are stored as result codes (SUCCESS/FAILURE/UNDEFINED) - map back to the 0/1/2
      // ids used by loadTestResults().
      const resultIds = (filters[Constants.FILTER_TYPE.RESULT] as string[]).map((code) => {
        if (code == Constants.TEST_CASE_RESULT.SUCCESS) return 0
        else if (code == Constants.TEST_CASE_RESULT.FAILURE) return 1
        else if (code == Constants.ARCHIVED_STATUS) return 3
        else return 2
      })
      this.filterDropdownSettings[Constants.FILTER_TYPE.RESULT].initialValues = resultIds.map((id) => ({ id: id, label: '' }) as IdLabel)
    }
    if (this.filterDefined(Constants.FILTER_TYPE.START_TIME) && (filters.startTimeBegin != undefined || filters.startTimeEnd != undefined)) {
      this.startDateModel = {
        start: filters.startTimeBegin != undefined ? new Date(filters.startTimeBegin) : undefined,
        end: filters.startTimeEnd != undefined ? new Date(filters.startTimeEnd) : undefined
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.END_TIME) && (filters.endTimeBegin != undefined || filters.endTimeEnd != undefined)) {
      this.endDateModel = {
        start: filters.endTimeBegin != undefined ? new Date(filters.endTimeBegin) : undefined,
        end: filters.endTimeEnd != undefined ? new Date(filters.endTimeEnd) : undefined
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SESSION) && filters.sessionId != undefined) {
      this.sessionId = filters.sessionId
    }
    if (this.filterDefined(Constants.FILTER_TYPE.COMMENTS)) {
      this.withComments = filters.hasComments === true
      this.commentText = filters.commentText
    }
    if (this.filterDefined(Constants.FILTER_TYPE.ORGANISATION_PROPERTY) && filters.organisationProperties?.length > 0) {
      this.organisationProperties = (filters.organisationProperties as {id: number, value: string}[]).map((p) => {
        this.uuidCounter += 1
        return { id: p.id, value: p.value, uuid: this.uuidCounter }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SYSTEM_PROPERTY) && filters.systemProperties?.length > 0) {
      this.systemProperties = (filters.systemProperties as {id: number, value: string}[]).map((p) => {
        this.uuidCounter += 1
        return { id: p.id, value: p.value, uuid: this.uuidCounter }
      })
    }
  }

  private setInitialValuesForIds(filterType: string, ids: number[]|undefined) {
    if (this.filterDefined(filterType) && ids != undefined && ids.length > 0) {
      // The text field must be set to '' (rather than left undefined) so that isSelected() in
      // MultiSelectFilterComponent recognises this as a placeholder to replace once real data loads.
      const textField = this.filterDropdownSettings[filterType].textField
      this.filterDropdownSettings[filterType].initialValues = ids.map((id) => ({ id: id, [textField]: '' }) as EntityWithId)
    }
  }

  private handleCommand(command: number) {
    if (command == Constants.FILTER_COMMAND.TOGGLE) {
      this.clickedHeader()
    } else if (command == Constants.FILTER_COMMAND.REFRESH) {
      this.applyFilters()
    } else if (command == Constants.FILTER_COMMAND.CLEAR) {
      this.clearFilters()
    } else if (command == Constants.FILTER_COMMAND.CLEAR_WITHOUT_RELOAD) {
      this.clearFilters(true)
    }
  }

  private setupDefaultLoadFunctions() {
    if (this.filterDefined(Constants.FILTER_TYPE.DOMAIN) && this.loadDomainsFn == undefined) {
      this.loadDomainsFn = (() => {
        return this.conformanceService.getDomains(undefined, undefined, this.snapshotId, true)
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION) && this.loadSpecificationsFn == undefined) {
      this.loadSpecificationsFn = (() => {
        if (this.dataService.isSystemAdmin || this.dataService.community!.domainId == undefined) {
          return this.conformanceService.getSpecificationsWithIds(undefined, this.filterValue(Constants.FILTER_TYPE.DOMAIN), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.snapshotId, true)
        } else {
          return this.conformanceService.getSpecificationsWithIds(undefined, [this.dataService.community!.domainId], this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.snapshotId, true)
        }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION_GROUP) && this.loadSpecificationGroupsFn == undefined) {
      this.loadSpecificationGroupsFn = (() => {
        if (this.dataService.isSystemAdmin || this.dataService.community!.domainId == undefined) {
          return this.specificationService.getSpecificationGroupsOfDomains(this.filterValue(Constants.FILTER_TYPE.DOMAIN), this.snapshotId, true)
        } else {
          return this.specificationService.getSpecificationGroups(this.dataService.community!.domainId, this.snapshotId, true)
        }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.ACTOR) && this.loadActorsFn == undefined) {
      this.loadActorsFn = (() => {
        if (this.dataService.isSystemAdmin || this.dataService.community!.domainId == undefined) {
          return this.conformanceService.searchActors(this.filterValue(Constants.FILTER_TYPE.DOMAIN), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.snapshotId, true)
        } else {
          return this.conformanceService.searchActorsInDomain(this.dataService.community!.domainId, this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.snapshotId, true)
        }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.TEST_SUITE) && this.loadTestSuitesFn == undefined) {
      this.loadTestSuitesFn = (() => {
        if (this.dataService.isSystemAdmin || this.dataService.community!.domainId == undefined) {
          return this.testSuiteService.searchTestSuites(this.filterValue(Constants.FILTER_TYPE.DOMAIN), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.filterValue(Constants.FILTER_TYPE.ACTOR), true)
        } else {
          return this.testSuiteService.searchTestSuitesInDomain(this.dataService.community!.domainId, this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.filterValue(Constants.FILTER_TYPE.ACTOR), true)
        }

      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.TEST_CASE) && this.loadTestCasesFn == undefined) {
      this.loadTestCasesFn = (() => {
        if (this.dataService.isSystemAdmin || this.dataService.community!.domainId == undefined) {
          return this.reportService.searchTestCases(this.filterValue(Constants.FILTER_TYPE.DOMAIN), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.filterValue(Constants.FILTER_TYPE.ACTOR), this.filterValue(Constants.FILTER_TYPE.TEST_SUITE), true)
        } else {
          return this.reportService.searchTestCasesInDomain(this.dataService.community!.domainId, this.filterValue(Constants.FILTER_TYPE.SPECIFICATION), this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP), this.filterValue(Constants.FILTER_TYPE.ACTOR), this.filterValue(Constants.FILTER_TYPE.TEST_SUITE), true)
        }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.COMMUNITY) && this.loadCommunitiesFn == undefined) {
      this.loadCommunitiesFn = (() => {
        return this.communityService.getCommunities(undefined, undefined, true)
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.ORGANISATION) && this.loadOrganisationsFn == undefined) {
      this.loadOrganisationsFn = (() => {
        if (this.dataService.isSystemAdmin) {
          return this.organisationService.searchOrganizations(this.filterValue(Constants.FILTER_TYPE.COMMUNITY))
        } else {
          return this.organisationService.getOrganisationsByCommunity(this.dataService.community!.id)
        }
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SYSTEM) && this.loadSystemsFn == undefined) {
      this.loadSystemsFn = (() => {
        if (this.organisationId != undefined) {
          return this.systemService.getSystemsByOrganisation(this.organisationId, this.snapshotId)
        } else {
          if (this.dataService.isSystemAdmin) {
            return this.systemService.searchSystems(this.filterValue(Constants.FILTER_TYPE.COMMUNITY), this.filterValue(Constants.FILTER_TYPE.ORGANISATION), this.snapshotId)
          } else {
            return this.systemService.searchSystemsInCommunity(this.dataService.community!.id, this.filterValue(Constants.FILTER_TYPE.ORGANISATION), this.snapshotId)
          }
        }
      })
    }
    // Custom properties
    const onlyPublicProperties = !this.dataService.isSystemAdmin && !this.dataService.isCommunityAdmin
    if (this.filterDefined(Constants.FILTER_TYPE.ORGANISATION_PROPERTY) && this.loadOrganisationPropertiesFn == undefined) {
      this.loadOrganisationPropertiesFn = (() => {
        return this.communityService.getOrganisationParameters(this.applicableCommunityId!, true, onlyPublicProperties)
      })
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SYSTEM_PROPERTY) && this.loadSystemPropertiesFn == undefined) {
      this.loadSystemPropertiesFn = (() => {
        return this.communityService.getSystemParameters(this.applicableCommunityId!, true, onlyPublicProperties)
      })
    }
  }

  private getRemainingFilterValues<T extends EntityWithId>(currentValues: FilterValues<T>, filterFunctionActive: (item: T) => boolean, filterFunctionOther: (item: T) => boolean): FilterValues<T> {
    if (currentValues) {
      // Active downstream items that match parent active items
      const active = currentValues.active.filter((itemToCheck) => { return filterFunctionActive(itemToCheck) })
      // Inactive downstream items that match parent active items
      const newlyActive = currentValues.other.filter((itemToCheck) => { return filterFunctionActive(itemToCheck) })
      // Inactive downstream items that match parent inactive items
      const inactive = currentValues.other.filter((itemToCheck) => { return filterFunctionOther(itemToCheck) })
      // Active downstream items that match parent inactive items
      const newlyInactive = currentValues.active.filter((itemToCheck) => { return filterFunctionOther(itemToCheck) })
      return { active: active.concat(newlyActive), other: inactive.concat(newlyInactive) }
    } else {
      return { active: [], other: [] }
    }
  }

  private squashFilterValues<T extends EntityWithId>(values: FilterValues<T>) {
    return values.active.concat(values.other)
  }

  domainsChanged(update: FilterUpdate<Domain>) {
    this.filterValues[Constants.FILTER_TYPE.DOMAIN] = update.values
    if (update.values.active.length > 0 && (this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION) || this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION_GROUP))) {
      const ids = this.dataService.asIdSet(update.values.active)
      const otherIds = this.dataService.asIdSet(update.values.other)
      if (this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION_GROUP)) {
        const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.SPECIFICATION_GROUP] as FilterValues<SpecificationGroup>, (s) => { return ids[s.domain] }, (s) => { return otherIds[s.domain] })
        this.filterDropdownSettings[Constants.FILTER_TYPE.SPECIFICATION_GROUP].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
      }
      if (this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION)) {
        const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.SPECIFICATION] as FilterValues<Specification>, (s) => { return ids[s.domain] }, (s) => { return otherIds[s.domain] })
        this.filterDropdownSettings[Constants.FILTER_TYPE.SPECIFICATION].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
      }
    }
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  specificationGroupsChanged(update: FilterUpdate<SpecificationGroup>) {
    this.filterValues[Constants.FILTER_TYPE.SPECIFICATION_GROUP] = update.values
    if ((update.values.active.length > 0 || update.values.other.length > 0) && this.filterDefined(Constants.FILTER_TYPE.SPECIFICATION) && update.applyFilters) {
      const ids = this.dataService.asIdSet(update.values.active)
      const otherIds = this.dataService.asIdSet(update.values.other)
      const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.SPECIFICATION] as FilterValues<Specification>, (s) => { return s.group == undefined || ids[s.group] }, (s) => { return s.group == undefined || otherIds[s.group] })
      this.filterDropdownSettings[Constants.FILTER_TYPE.SPECIFICATION].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
    }
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  specificationsChanged(update: FilterUpdate<Specification>) {
    this.filterValues[Constants.FILTER_TYPE.SPECIFICATION] = update.values
    if ((update.values.active.length > 0 || update.values.other.length > 0) && (this.filterDefined(Constants.FILTER_TYPE.ACTOR) || this.filterDefined(Constants.FILTER_TYPE.TEST_SUITE))) {
      const ids = this.dataService.asIdSet(update.values.active)
      const otherIds = this.dataService.asIdSet(update.values.other)
      if (this.filterDefined(Constants.FILTER_TYPE.ACTOR)) {
        const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.ACTOR] as FilterValues<Actor>, (a) => { return ids[a.specification] }, (a) => { return otherIds[a.specification] })
        this.filterDropdownSettings[Constants.FILTER_TYPE.ACTOR].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
      }
      if (this.filterDefined(Constants.FILTER_TYPE.TEST_SUITE)) {
        const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.TEST_SUITE] as FilterValues<TestSuiteWithTestCases>,
          // One of the test suite's specifications must be in the set of selected IDs.
          (ts) => {
            for (let tsSpecification of ts.specifications!) {
              if (ids[tsSpecification]) {
                return true
              }
            }
            return false
          },
          (ts) => {
            for (let tsSpecification of ts.specifications!) {
              if (otherIds[tsSpecification]) {
                return true
              }
            }
            return false
          }
        )
        this.filterDropdownSettings[Constants.FILTER_TYPE.TEST_SUITE].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
      }
    }
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  actorsChanged(update: FilterUpdate<Actor>) {
    this.filterValues[Constants.FILTER_TYPE.ACTOR] = update.values
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  testSuitesChanged(update: FilterUpdate<TestSuiteWithTestCases>) {
    this.filterValues[Constants.FILTER_TYPE.TEST_SUITE] = update.values
    if ((update.values.active.length > 0 || update.values.other.length > 0) && this.filterDefined(Constants.FILTER_TYPE.TEST_CASE)) {
      const validTestCaseIds: NumberSet = {}
      for (let testSuite of update.values.active) {
        for (let testCase of testSuite.testCases) {
          validTestCaseIds[testCase.id] = true
        }
      }
      const validOtherTestCaseIds: NumberSet = {}
      for (let testSuite of update.values.other) {
        for (let testCase of testSuite.testCases) {
          validOtherTestCaseIds[testCase.id] = true
        }
      }
      const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.TEST_CASE] as FilterValues<TestCase>, (tc) => { return validTestCaseIds[tc.id] }, (tc) => { return validOtherTestCaseIds[tc.id] })
      this.filterDropdownSettings[Constants.FILTER_TYPE.TEST_CASE].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
    }
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  testCasesChanged(update: FilterUpdate<TestCase>) {
    this.filterValues[Constants.FILTER_TYPE.TEST_CASE] = update.values
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  communitiesChanged(update: FilterUpdate<Community>) {
    this.filterValues[Constants.FILTER_TYPE.COMMUNITY] = update.values
    if ((update.values.active.length > 0 || update.values.other.length > 0) && this.filterDefined(Constants.FILTER_TYPE.ORGANISATION)) {
      const ids = this.dataService.asIdSet(update.values.active)
      const otherIds = this.dataService.asIdSet(update.values.other)
      const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.ORGANISATION] as FilterValues<Organisation>, (o) => { return ids[o.community] }, (o) => { return otherIds[o.community] })
      this.filterDropdownSettings[Constants.FILTER_TYPE.ORGANISATION].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
    }
    // Custom properties
    this.organisationProperties = []
    this.systemProperties = []
    if (update.values.active.length == 1) {
      this.applicableCommunityId = update.values.active[0].id
    } else {
      this.applicableCommunityId = undefined
    }
    this.refreshFlagFilter()
    this.loadingStatus.emit(true)
    this.resetCustomProperties().subscribe(() => {
      this.completeInitialisation()
    })
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  organisationsChanged(update: FilterUpdate<Organisation>) {
    this.filterValues[Constants.FILTER_TYPE.ORGANISATION] = update.values
    if ((update.values.active.length > 0 || update.values.other.length > 0) && this.filterDefined(Constants.FILTER_TYPE.SYSTEM)) {
      const ids = this.dataService.asIdSet(update.values.active)
      const otherIds = this.dataService.asIdSet(update.values.other)
      const remaining = this.getRemainingFilterValues(this.filterValues[Constants.FILTER_TYPE.SYSTEM] as FilterValues<System>, (s) => { return ids[s.owner] }, (s) => { return otherIds[s.owner] })
      this.filterDropdownSettings[Constants.FILTER_TYPE.SYSTEM].replaceSelectedItems!.emit(this.squashFilterValues(remaining))
    }
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  systemsChanged(update: FilterUpdate<System>) {
    this.filterValues[Constants.FILTER_TYPE.SYSTEM] = update.values
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  resultsChanged(update: FilterUpdate<IdLabel>) {
    this.filterValues[Constants.FILTER_TYPE.RESULT] = update.values
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  private resetApplicableCommunityId() {
    if (this.communityId != undefined) {
      this.applicableCommunityId = this.communityId
    } else {
      this.applicableCommunityId = undefined
    }
  }

  private initialiseIfDefined(filterType: string, config: MultiSelectConfig<EntityWithId>) {
    if (this.filterDefined(filterType)) {
      this.filterDropdownSettings[filterType] = config
    }
  }

  filterDefined(filterType: string) {
    return this.definedFilters[filterType] !== undefined
  }

  filterValue(filterType: string) {
    let values: number[]|undefined
    if (this.filterDefined(filterType) && this.filterValues[filterType] && this.filterValues[filterType].active) {
      values = this.filterValues[filterType].active.map((item) => {return item.id})
    }
    return values
  }

  currentFilters() {
    const filters: { [key: string]: any } = {}
    filters[Constants.FILTER_TYPE.DOMAIN] = this.filterValue(Constants.FILTER_TYPE.DOMAIN)
    filters[Constants.FILTER_TYPE.SPECIFICATION] = this.filterValue(Constants.FILTER_TYPE.SPECIFICATION)
    filters[Constants.FILTER_TYPE.SPECIFICATION_GROUP] = this.filterValue(Constants.FILTER_TYPE.SPECIFICATION_GROUP)
    filters[Constants.FILTER_TYPE.ACTOR] = this.filterValue(Constants.FILTER_TYPE.ACTOR)
    filters[Constants.FILTER_TYPE.TEST_SUITE] = this.filterValue(Constants.FILTER_TYPE.TEST_SUITE)
    filters[Constants.FILTER_TYPE.TEST_CASE] = this.filterValue(Constants.FILTER_TYPE.TEST_CASE)
    filters[Constants.FILTER_TYPE.COMMUNITY] = this.filterValue(Constants.FILTER_TYPE.COMMUNITY)
    filters[Constants.FILTER_TYPE.ORGANISATION] = this.filterValue(Constants.FILTER_TYPE.ORGANISATION)
    filters[Constants.FILTER_TYPE.SYSTEM] = this.filterValue(Constants.FILTER_TYPE.SYSTEM)
    const resultValues = this.filterValue(Constants.FILTER_TYPE.RESULT)
    if (resultValues) {
      filters[Constants.FILTER_TYPE.RESULT] = resultValues.map((value: number) => {
        if (value == 0) return Constants.TEST_CASE_RESULT.SUCCESS
        else if (value == 1) return Constants.TEST_CASE_RESULT.FAILURE
        else if (value == 3) return Constants.ARCHIVED_STATUS
        else return Constants.TEST_CASE_RESULT.UNDEFINED
      })
    }
    const flagValues = this.filterValue(Constants.FILTER_TYPE.FLAG)
    if (flagValues) {
      const realFlagIds: number[] = []
      let includeUnflagged = false
      for (const value of flagValues) {
        if (value == TestFilterComponent.UNFLAGGED_ID) {
          includeUnflagged = true
        } else {
          realFlagIds.push(...(this.flagGroupMap[value] ?? [value]))
        }
      }
      filters[Constants.FILTER_TYPE.FLAG] = realFlagIds
      filters.includeUnflagged = includeUnflagged
    }
    if (this.filterDefined(Constants.FILTER_TYPE.START_TIME)) {
      if (this.startDateModel !== undefined) {
        if (this.startDateModel.start !== undefined) {
          filters.startTimeBegin = this.startDateModel.start
          // These texts are sent to the server (which parses them) and so are always formatted in English.
          filters.startTimeBeginStr = formatDate(filters.startTimeBegin, this.dataService.configuration.dateTimeFormat, 'en')
        }
        if (this.startDateModel.end !== undefined) {
          filters.startTimeEnd = this.startDateModel.end
          filters.startTimeEndStr = formatDate(filters.startTimeEnd, this.dataService.configuration.dateTimeFormat, 'en')
        }
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.END_TIME)) {
      if (this.endDateModel !== undefined) {
        if (this.endDateModel.start !== undefined) {
          filters.endTimeBegin = this.endDateModel.start
          filters.endTimeBeginStr = formatDate(filters.endTimeBegin, this.dataService.configuration.dateTimeFormat, 'en')
        }
        if (this.endDateModel.end !== undefined) {
          filters.endTimeEnd = this.endDateModel.end
          filters.endTimeEndStr = formatDate(filters.endTimeEnd, this.dataService.configuration.dateTimeFormat, 'en')
        }
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SESSION)) {
      filters.sessionId = this.sessionId
    }
    if (this.filterDefined(Constants.FILTER_TYPE.COMMENTS)) {
      filters.hasComments = this.withComments
      filters.commentText = (this.withComments && this.commentText) ? this.commentText : undefined
    }
    if (this.filterDefined(Constants.FILTER_TYPE.ORGANISATION_PROPERTY)) {
      filters.organisationProperties = []
      for (let p of this.organisationProperties) {
        if (p.id !== undefined && p.value !== undefined) {
          filters.organisationProperties.push({
            id: p.id,
            value: p.value
          })
        }
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SYSTEM_PROPERTY)) {
      filters.systemProperties = []
      for (let p of this.systemProperties) {
        if (p.id !== undefined && p.value !== undefined)
          filters.systemProperties.push({
            id: p.id,
            value: p.value
          })
      }
    }
    return filters
  }

  /** Whether any filter currently has a value (used to enable the clear and copy options). */
  hasActiveFilters(): boolean {
    for (const filterType of Object.keys(this.filterValues)) {
      if (this.filterDefined(filterType) && (this.filterValues[filterType]?.active?.length ?? 0) > 0) {
        return true
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.START_TIME) && (this.startDateModel?.start != undefined || this.startDateModel?.end != undefined)) return true
    if (this.filterDefined(Constants.FILTER_TYPE.END_TIME) && (this.endDateModel?.start != undefined || this.endDateModel?.end != undefined)) return true
    if (this.filterDefined(Constants.FILTER_TYPE.SESSION) && this.sessionId != undefined && this.sessionId.trim().length > 0) return true
    if (this.filterDefined(Constants.FILTER_TYPE.COMMENTS) && this.withComments) return true
    if (this.filterDefined(Constants.FILTER_TYPE.ORGANISATION_PROPERTY) && this.organisationProperties.some(p => p.id != undefined && p.value != undefined)) return true
    if (this.filterDefined(Constants.FILTER_TYPE.SYSTEM_PROPERTY) && this.systemProperties.some(p => p.id != undefined && p.value != undefined)) return true
    return false
  }

  applyFilters() {
    this.filterState.updatePending = true
    this.onApply.emit(this.currentFilters())
  }

  clearFilter(filterType: string) {
    if (this.filterDefined(filterType)) {
      if (this.filterValues[filterType]) {
        this.filterValues[filterType].active = []
        this.filterValues[filterType].other = []
      }
      this.filterDropdownSettings[filterType].clearItems!.emit()
    }
  }

  clearFilters(skipReload?: boolean) {
    this.showFiltering = false
    this.clearFilter(Constants.FILTER_TYPE.DOMAIN)
    this.clearFilter(Constants.FILTER_TYPE.SPECIFICATION)
    this.clearFilter(Constants.FILTER_TYPE.SPECIFICATION_GROUP)
    this.clearFilter(Constants.FILTER_TYPE.ACTOR)
    this.clearFilter(Constants.FILTER_TYPE.TEST_SUITE)
    this.clearFilter(Constants.FILTER_TYPE.TEST_CASE)
    this.clearFilter(Constants.FILTER_TYPE.COMMUNITY)
    this.clearFilter(Constants.FILTER_TYPE.ORGANISATION)
    this.clearFilter(Constants.FILTER_TYPE.SYSTEM)
    this.clearFilter(Constants.FILTER_TYPE.RESULT)
    this.clearFilter(Constants.FILTER_TYPE.FLAG)
    if (this.filterDefined(Constants.FILTER_TYPE.START_TIME)) {
      this.startDateModel = undefined
    }
    if (this.filterDefined(Constants.FILTER_TYPE.END_TIME)) {
      this.endDateModel = undefined
    }
    this.resetApplicableCommunityId()
    this.refreshFlagFilter()
    this.organisationProperties = []
    this.systemProperties = []
    this.availableOrganisationProperties = []
    this.availableSystemProperties = []
    this.addingOrganisationProperty = false
    this.addingSystemProperty = false
    this.loadingOrganisationProperties = false
    this.loadingSystemProperties = false
    this.resetFilters()
    if (skipReload !== true) {
      this.applyFilters()
    }
  }

  clickedHeader() {
    this.showFiltering = !this.showFiltering
    if (this.showFiltering && this.initialised) {
      // Already loaded - the panel expands right away, so drop the header's "collapsed"
      // (rounded-corner) styling in step with it. If not yet initialised, this is instead
      // done from completeInitialisation() once the panel is actually about to expand -
      // see the comment there for why this must not happen earlier.
      this.toggleFilterCollapsedFinished(false)
    }
    if (!this.initialised) {
      this.loadingStatus.emit(true)
      this.resetCustomProperties().subscribe(() => {
        this.completeInitialisation()
      })
    }
  }

  /** Marks the panel as ready to expand, deferred to a follow-up macrotask so that the
   * organisation/system property fields (whose visibility is set by resetCustomProperties(),
   * just completed) have already rendered into the still-collapsed panel on this tick.
   * Flipping "initialised" (and so [ngbCollapse]) in the same cycle as their first render
   * makes ngbCollapse measure a stale (too short) target height, so the fields pop in
   * mid-animation instead of the panel expanding in one smooth motion. The header's
   * "collapsed" styling (filterCollapsedFinished) must flip in this same step rather than
   * immediately on click - otherwise the header's rounded corners change well before the
   * panel actually starts expanding, which is its own visible pop disconnected from the
   * expand animation. */
  private completeInitialisation() {
    setTimeout(() => {
      this.initialised = true
      this.loadingStatus.emit(false)
      if (this.showFiltering) {
        this.toggleFilterCollapsedFinished(false)
      }
    })
  }

  private resetCustomProperties(): Observable<boolean> {
    if (this.applicableCommunityId != undefined && this.filterDefined(Constants.FILTER_TYPE.ORGANISATION_PROPERTY) && this.filterDefined(Constants.FILTER_TYPE.SYSTEM_PROPERTY)) {
      const obs1 = this.loadOrganisationProperties(this.applicableCommunityId)
      const obs2 = this.loadSystemProperties(this.applicableCommunityId)
      return forkJoin([obs1, obs2]).pipe(
        mergeMap((data) => {
          this.showOrganisationProperties = data[0].length > 0
          this.showSystemProperties = data[1].length > 0
          // Populate the available property definitions up front (rather than only on "Add") so that
          // any already-applied property filters (e.g. restored from a saved state) can immediately
          // resolve their display labels.
          this.availableOrganisationProperties = data[0]
          this.availableSystemProperties = data[1]
          return of(true)
        })
      )
    } else {
      this.showOrganisationProperties = false
      this.showSystemProperties = false
      return of(false)
    }
  }

  applyTimeFiltering() {
    setTimeout(() => {
      this.applyFilters()
    })
  }

  resetFilters() {
    for (let filterType of this.filterState.filters) {
      const filterConfig = this.filterDropdownSettings[filterType]
      if (filterConfig && filterConfig.clearItems) {
        filterConfig.clearItems.emit()
      }
    }
    if (this.filterDefined(Constants.FILTER_TYPE.SESSION)) {
      this.sessionId = undefined
    }
    if (this.filterDefined(Constants.FILTER_TYPE.COMMENTS)) {
      this.commentFilterComponent?.clearToggle()
      this.withComments = false
      this.commentText = undefined
    }
    this.organisationProperties = []
    this.systemProperties = []
    this.startDateModel = undefined
    this.endDateModel = undefined
  }

  private loadTestResults(): Observable<IdLabel[]> {
    const options = [
      { id: 0, label: this.i18n.t('enum.testResult.success'), icon: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.SUCCESS) },
      { id: 1, label: this.i18n.t('enum.testResult.failure'), icon: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.FAILURE) },
      { id: 2, label: this.i18n.t('enum.testResult.incomplete'), icon: this.dataService.iconForTestResult(Constants.TEST_CASE_RESULT.UNDEFINED) }
    ]
    if (this.archivedResultOption) {
      options.push({ id: 3, label: this.i18n.t('common.term.archived'), icon: Constants.BUTTON_ICON.ARCHIVE })
    }
    return of(options)
  }

  /** Recomputes flag filter visibility and options for the current applicableCommunityId - called
   * whenever that changes (initial setup, and the Community filter narrowing to a single community
   * for the Test Bed administrator). Only visible if the user has any (settable or admin-set) flags
   * applicable in that community - matching the same DataService.getApplicableTestFlags used
   * elsewhere for the flag assignment control and column. */
  private refreshFlagFilter() {
    const wasVisible = this.showFlagFilter
    this.showFlagFilter = this.dataService.getApplicableTestFlags(this.applicableCommunityId).length > 0
    if (this.filterDefined(Constants.FILTER_TYPE.FLAG) && (this.showFlagFilter || wasVisible)) {
      this.filterDropdownSettings[Constants.FILTER_TYPE.FLAG].replaceItems!.emit(this.buildFlagFilterOptions())
    }
  }

  private buildFlagFilterOptions(): IdLabel[] {
    this.flagGroupMap = {}
    // getApplicableTestFlags() returns flags already ordered by their configured display order (the
    // server sorts by displayOrder then name) - preserved here rather than re-sorted, so the filter
    // options follow that same order (grouping below uses a Map, which preserves first-occurrence
    // insertion order too).
    const flags = this.dataService.getApplicableTestFlags(this.applicableCommunityId)
    const isAdminView = this.dataService.isSystemAdmin || this.dataService.isCommunityAdmin
    const options: IdLabel[] = []
    if (isAdminView) {
      for (const flag of flags) {
        this.flagGroupMap[flag.id] = [flag.id]
        options.push({ id: flag.id, label: flag.name, icon: Constants.BUTTON_ICON.FLAG, iconColour: flag.colour })
      }
    } else {
      // Group flags resolving to the same (name, colour) presentation under one representative entry.
      const groupsByPresentation = new Map<string, TestFlagForUser[]>()
      for (const flag of flags) {
        const key = flag.name + '|' + flag.colour
        const group = groupsByPresentation.get(key)
        if (group) group.push(flag)
        else groupsByPresentation.set(key, [flag])
      }
      for (const group of groupsByPresentation.values()) {
        const representative = group[0]
        this.flagGroupMap[representative.id] = group.map(f => f.id)
        options.push({ id: representative.id, label: representative.name, icon: Constants.BUTTON_ICON.FLAG, iconColour: representative.colour })
      }
    }
    options.push({ id: TestFilterComponent.UNFLAGGED_ID, label: this.i18n.t('testFilter.unflagged'), icon: Constants.BUTTON_ICON.UNFLAGGED })
    return options
  }

  private loadTestFlags(): Observable<IdLabel[]> {
    return of(this.buildFlagFilterOptions())
  }

  flagsChanged(update: FilterUpdate<IdLabel>) {
    this.filterValues[Constants.FILTER_TYPE.FLAG] = update.values
    if (update.applyFilters) {
      this.applyFilters()
    }
  }

  addOrganisationProperty() {
    if (this.applicableCommunityId !== undefined) {
      this.addingOrganisationProperty = true
      this.loadOrganisationProperties(this.applicableCommunityId)
      .subscribe((properties: OrganisationParameter[]) => {
        this.availableOrganisationProperties = properties
        if (properties !== undefined && properties.length > 0) {
          this.uuidCounter = this.uuidCounter + 1
          this.organisationProperties.push({
            uuid: this.uuidCounter
          })
        } else {
          this.addingOrganisationProperty = false
        }
      })
    }
  }

  addSystemProperty() {
    if (this.applicableCommunityId !== undefined) {
      this.addingSystemProperty = true
      this.loadSystemProperties(this.applicableCommunityId)
      .subscribe((properties) => {
        this.availableSystemProperties = properties
        if (properties !== undefined && properties.length > 0) {
          this.uuidCounter = this.uuidCounter + 1
          this.systemProperties.push({
            uuid: this.uuidCounter
          })
        } else {
          this.addingSystemProperty = false
        }
      })
    }
  }

  applyOrganisationProperty() {
    this.addingOrganisationProperty = false
    this.applyFilters()
  }

  applySystemProperty() {
    this.addingSystemProperty = false
    this.applyFilters()
  }

  clearOrganisationProperty(propertyDefinition: CustomProperty) {
    Utils.removeFromArray(this.organisationProperties, (prop) => prop.uuid == propertyDefinition.uuid)
    this.applyFilters()
  }

  clearSystemProperty(propertyDefinition: CustomProperty) {
    Utils.removeFromArray(this.systemProperties, (prop) => prop.uuid == propertyDefinition.uuid)
    this.applyFilters()
  }

  cancelOrganisationProperty() {
    this.addingOrganisationProperty = false
    return this.organisationProperties.pop()
  }

  cancelSystemProperty() {
    this.addingSystemProperty = false
    return this.systemProperties.pop()
  }

  loadOrganisationProperties(communityId: number): Observable<OrganisationParameter[]> {
    const cacheKey = 'org_'+communityId
    const cachedData = this.cachedOrganisationProperties[cacheKey]
    if (cachedData !== undefined) {
      return of(cachedData)
    } else {
      this.loadingOrganisationProperties = true
      const result = this.loadOrganisationPropertiesFn!(communityId)
      return result.pipe(
        mergeMap((data) => {
          for (let p of data) {
            if (p.allowedValues !== undefined) {
              p.presetValues = JSON.parse(p.allowedValues)
            }
          }
          this.cachedOrganisationProperties![cacheKey] = data
          this.loadingOrganisationProperties = false
          return of(data)
        })
      )
    }
  }

  loadSystemProperties(communityId: number): Observable<SystemParameter[]> {
    const cacheKey = 'sys_'+communityId
    const cachedData = this.cachedSystemProperties[cacheKey]
    if (cachedData !== undefined) {
      return of(cachedData)
    } else {
      this.loadingSystemProperties = true
      const result = this.loadSystemPropertiesFn!(communityId)
      return result.pipe(
        mergeMap((data) => {
          for (let p of data) {
            if (p.allowedValues !== undefined) {
              p.presetValues = JSON.parse(p.allowedValues)
            }
          }
          this.cachedSystemProperties![cacheKey] = data
          this.loadingSystemProperties = false
          return of(data)
        })
      )
    }
  }

  toggleFilterCollapsedFinished(value: boolean) {
    setTimeout(() => {
      this.filterCollapsedFinished = value
    }, 1)
  }

}
