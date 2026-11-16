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

import { Injectable } from '@angular/core';
import { DataService } from './data.service';
import { I18nService } from './i18n.service';
import { Constants } from '../common/constants';
import { TableColumnDefinition } from '../types/table-column-definition.type';
import { CheckboxOption } from '../components/checkbox-option-panel/checkbox-option';

/**
 * Each value is also the preference key stored in the database, so the enum can be used directly
 * as a key for DataService.getSessionColumnPreference / setSessionColumnPreference.
 */
export enum SessionColumnCase {
  Own = 'own_sessions',
  All = 'all_sessions',
}

/** Column state for a given context. MUST = always shown. NA = never shown. ON/OFF = user-adaptable. */
type ColState = 'MUST' | 'ON' | 'OFF' | 'NA'

/** Column IDs for the adaptable column groups (WHAT, WHO, and the optional EXTRA columns). */
export const WHAT_COLUMNS = ['domain', 'specification', 'actor', 'testSuite', 'testCase'] as const
export const WHO_COLUMNS  = ['community', 'organization', 'system'] as const
/** "Start time" and "Flag" - kept separate from WHAT/WHO since neither is part of either group's "at
 * least one selected" requirement.*/
export const EXTRA_COLUMNS = ['startTime', 'flag'] as const
export type ColumnId = typeof WHAT_COLUMNS[number] | typeof WHO_COLUMNS[number] | typeof EXTRA_COLUMNS[number]
/** Order used by the flat user-preferences editor (session-column-preferences), matching the actual
 * left-to-right order these two columns render with. */
export const EXTRA_COLUMNS_FORM_ORDER: readonly ColumnId[] = ['flag', 'startTime']

export function isOwnCase(c: SessionColumnCase): boolean {
  return c === SessionColumnCase.Own
}

@Injectable({ providedIn: 'root' })
export class SessionColumnsService {

  constructor(private readonly dataService: DataService, private readonly i18n: I18nService) {}

  /** Resolve the state of a column given context. */
  getColumnState(colId: ColumnId, columnCase: SessionColumnCase, isSystemAdmin: boolean): ColState {
    const own = isOwnCase(columnCase)
    switch (colId) {
      // WHAT group - identical regardless of case or role.
      case 'domain':        return 'OFF'
      case 'specification': return 'ON'
      case 'actor':         return 'OFF'
      case 'testSuite':     return 'OFF'
      case 'testCase':      return 'ON'
      // WHO group
      case 'community':     return (!own && isSystemAdmin) ? 'OFF' : 'NA'
      case 'organization':  return own ? 'NA' : 'ON'
      case 'system':        return own ? 'ON' : 'OFF'
      // Flag - always offered as a toggle, off by default (niche feature).
      case 'flag':           return 'OFF'
      // Start time - only adaptable for the completed-sessions table.
      case 'startTime':      return 'OFF'
    }
  }

  /** Returns the set of adaptable column IDs applicable for the given context (state ON or OFF). */
  adaptableColumns(columnCase: SessionColumnCase, isSystemAdmin: boolean): ColumnId[] {
    const all: ColumnId[] = [...WHAT_COLUMNS, ...WHO_COLUMNS, ...EXTRA_COLUMNS]
    return all.filter(id => {
      const s = this.getColumnState(id, columnCase, isSystemAdmin)
      return s === 'ON' || s === 'OFF'
    })
  }

  /**
   * Parse a stored value string into the set of active column IDs.
   * Empty string → use the ON-by-default columns.
   */
  activeIds(storedValue: string, columnCase: SessionColumnCase, isSystemAdmin: boolean): string[] {
    if (!storedValue) {
      return this.adaptableColumns(columnCase, isSystemAdmin)
        .filter(id => this.getColumnState(id, columnCase, isSystemAdmin) === 'ON')
    }
    const stored = storedValue.split(',').filter(s => s.length > 0)
    const applicable = new Set(this.adaptableColumns(columnCase, isSystemAdmin))
    return stored.filter(id => applicable.has(id as ColumnId))
  }

  /** Serialise a list of active column IDs to a preference string. */
  serialize(ids: string[]): string {
    return ids.join(',')
  }

  /**
   * Validate that a selection includes at least one WHAT column, and (for the "all sessions" case)
   * at least one WHO column. In the "own sessions" case the WHO group (just the system column) can
   * be fully unchecked, since the owning organisation is implicit in those tables.
   */
  validate(ids: string[], columnCase: SessionColumnCase, isSystemAdmin: boolean): boolean {
    const set = new Set(ids)
    const hasWhat = (WHAT_COLUMNS as readonly string[])
      .some(id => set.has(id) && this.getColumnState(id as ColumnId, columnCase, isSystemAdmin) !== 'NA')
    if (!hasWhat) return false
    if (isOwnCase(columnCase)) return true
    return (WHO_COLUMNS as readonly string[])
      .some(id => set.has(id) && this.getColumnState(id as ColumnId, columnCase, isSystemAdmin) !== 'NA')
  }

  /**
   * Build the TableColumnDefinition array for a session table.
   * Inserts adaptable columns in matrix order then appends the fixed/adaptable trailing columns.
   */
  buildTableColumns(columnCase: SessionColumnCase, storedValue: string, isSystemAdmin: boolean, completed: boolean): TableColumnDefinition[] {
    const active = new Set(this.activeIds(storedValue, columnCase, isSystemAdmin))
    const cols: TableColumnDefinition[] = []

    const allAdaptable: ColumnId[] = [...WHAT_COLUMNS, ...WHO_COLUMNS, ...EXTRA_COLUMNS]
    for (const id of allAdaptable) {
      // "Start time" is positioned explicitly below, immediately left of "End time", rather than in matrix order.
      if (id === 'startTime') continue
      if (id === 'flag' && !completed) continue // flags only ever apply to completed sessions
      const state = this.getColumnState(id, columnCase, isSystemAdmin)
      if (state === 'NA' || state === 'MUST') continue
      if (!active.has(id)) continue
      cols.push(this.buildColumnDef(id))
    }

    if (!completed) {
      cols.push({ field: 'startTime', title: this.i18n.t('common.term.startTime'), sortable: true, order: 'asc', tag: true, tagIcon: Constants.BUTTON_ICON.TIME, headerClass: 'th-min centered', cellClass: 'td-min centered' })
    } else {
      // "Start time" is adaptable (off by default) for the completed table only, rendered immediately left of "End time".
      if (active.has('startTime')) {
        cols.push({ field: 'startTime', title: this.i18n.t('common.term.startTime'), sortable: true, tag: true, tagIcon: Constants.BUTTON_ICON.TIME, headerClass: 'th-min centered', cellClass: 'td-min centered' })
      }
      cols.push({ field: 'endTime', title: this.i18n.t('common.term.endTime'), sortable: true, order: 'desc', tag: true, tagIcon: Constants.BUTTON_ICON.TIME, headerClass: 'th-min centered', cellClass: 'td-min centered' })
      cols.push({ field: 'result', title: this.i18n.t('common.term.result'), sortable: true, iconFn: this.dataService.iconForTestResult, iconTooltipFn: (result?: string) => this.dataService.tooltipForTestResult(result), headerClass: 'th-min centered', cellClass: 'td-min centered' })
    }

    return cols
  }

  /**
   * Build the options for the column chooser panel, reflecting the current active column set.
   * When disableLastRemaining is true (the default, used by the live table popup) the last
   * remaining WHAT is rendered disabled so it cannot be unchecked, and likewise for the last
   * remaining WHO - except in the "own sessions" case, where the WHO group (just the system
   * column) can always be fully unchecked since the owning organisation is implicit in those
   * tables. Editors that show inline validation instead (rather than disabling checkboxes) pass
   * disableLastRemaining=false.
   * When forActiveTable is true (the active table's own popup) "Start time" is rendered as a
   * checked, disabled entry regardless of the stored preference, since the active table always
   * shows that column - the toggle only ever governs the completed table's own "Start time" column.
   * "Flag" is omitted entirely in that case, as it never applies to active sessions.
   * extraColumnsOrder controls the display order of the "Start time"/"Flag" group - defaults to the
   * Columns selector's own order (EXTRA_COLUMNS); pass EXTRA_COLUMNS_FORM_ORDER for the flat
   * user-preferences editor, which mirrors the table's actual column order instead.
   */
  buildChooserOptions(
    columnCase: SessionColumnCase,
    currentActiveIds: string[],
    isSystemAdmin: boolean,
    disableLastRemaining = true,
    forActiveTable = false,
    extraColumnsOrder: readonly ColumnId[] = EXTRA_COLUMNS
  ): CheckboxOption[][] {
    const activeSet = new Set(currentActiveIds)

    const whatOptions:  CheckboxOption[] = []
    const whoOptions:   CheckboxOption[] = []
    const extraOptions: CheckboxOption[] = []

    for (const id of WHAT_COLUMNS) {
      const state = this.getColumnState(id, columnCase, isSystemAdmin)
      if (state === 'NA' || state === 'MUST') continue
      whatOptions.push({ key: id, label: this.columnLabel(id), default: activeSet.has(id) })
    }
    for (const id of WHO_COLUMNS) {
      const state = this.getColumnState(id, columnCase, isSystemAdmin)
      if (state === 'NA' || state === 'MUST') continue
      whoOptions.push({ key: id, label: this.columnLabel(id), default: activeSet.has(id) })
    }
    for (const id of extraColumnsOrder) {
      if (id === 'flag' && forActiveTable) continue // Flag never applies to active sessions
      const state = this.getColumnState(id, columnCase, isSystemAdmin)
      if (state === 'NA' || state === 'MUST') continue
      if (id === 'startTime' && forActiveTable) {
        extraOptions.push({ key: id, label: this.columnLabel(id), default: true, disabled: true })
      } else {
        extraOptions.push({ key: id, label: this.columnLabel(id), default: activeSet.has(id) })
      }
    }

    // Disabled-last-in-group: if only one WHAT/WHO is checked, that one cannot be unchecked.
    if (disableLastRemaining) {
      const checkedWhat = whatOptions.filter(o => o.default)
      if (checkedWhat.length === 1) {
        checkedWhat[0].disabled = true
      }
      if (!isOwnCase(columnCase)) {
        const checkedWho = whoOptions.filter(o => o.default)
        if (checkedWho.length === 1) {
          checkedWho[0].disabled = true
        }
      }
    }

    const groups: CheckboxOption[][] = []
    if (whatOptions.length > 0) groups.push(whatOptions)
    if (whoOptions.length > 0) groups.push(whoOptions)
    if (extraOptions.length > 0) groups.push(extraOptions)
    return groups
  }

  /** Human-readable label for a column id. Uses DataService helpers for community-customisable terms. */
  columnLabel(id: string): string {
    switch (id) {
      case 'domain':        return this.dataService.labelDomain()
      case 'specification': return this.dataService.labelSpecification()
      case 'actor':         return this.dataService.labelActor()
      case 'testSuite':     return this.i18n.t('common.term.testSuite')
      case 'testCase':      return this.i18n.t('common.term.testCase')
      case 'community':     return this.i18n.t('common.term.community')
      case 'organization':  return this.dataService.labelOrganisation()
      case 'system':        return this.dataService.labelSystem()
      case 'flag':          return this.i18n.t('common.term.flag')
      case 'startTime':     return this.i18n.t('common.term.startTime')
      default:              return id
    }
  }

  private buildColumnDef(id: ColumnId): TableColumnDefinition {
    switch (id) {
      case 'domain':
        return { field: 'domain', title: this.dataService.labelDomain(), sortable: true }
      case 'specification':
        return { field: 'specification', title: this.dataService.labelSpecification(), sortable: true }
      case 'actor':
        return { field: 'actor', title: this.dataService.labelActor(), sortable: true }
      case 'testSuite':
        return { field: 'testSuite', title: this.i18n.t('common.term.testSuite'), sortable: true }
      case 'testCase':
        return { field: 'testCase', title: this.i18n.t('common.term.testCase'), sortable: true }
      case 'community':
        return { field: 'community', title: this.i18n.t('common.term.community'), sortable: true }
      case 'organization':
        return { field: 'organization', title: this.dataService.labelOrganisation(), sortable: true }
      case 'system':
        return { field: 'system', title: this.dataService.labelSystem(), sortable: true }
      case 'flag':
        // The row's flagDisplay is precomputed (colour + name) since iconFn/iconColourFn/iconTooltipFn
        // only ever receive this one column's field value, not the whole row (see
        // BaseSessionDashboardComponent.applyCompletedDataToTestSession).
        return {
          field: 'flagDisplay', title: this.i18n.t('common.term.flag'), headerClass: 'th-min centered', cellClass: 'td-min centered',
          iconFn: (data?: {colour: string, name: string}) => data ? Constants.BUTTON_ICON.FLAG : '',
          iconColourFn: (data?: {colour: string, name: string}) => data?.colour ?? '',
          iconTooltipFn: (data?: {colour: string, name: string}) => data?.name ?? ''
        }
      case 'startTime':
        // Never actually reached - buildTableColumns positions "Start time" explicitly rather than
        // via this generic lookup (see the "id === 'startTime'" skip there).
        throw new Error("'startTime' is positioned explicitly, not built via buildColumnDef")
    }
  }

}
