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

import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  ContentChildren,
  EventEmitter,
  inject,
  Input,
  OnChanges,
  Output,
  QueryList,
  SimpleChanges,
  TemplateRef,
  ViewChild
} from '@angular/core';
import {compareText, currentLanguage, I18nService} from '../../services/i18n.service';
import {upperCase} from '../../common/languages';
import {SettingsEntry, SettingsGroup} from './settings-entry';
import {SettingsEntryDirective} from './settings-entry.directive';
import {MultiSelectFilterComponent} from '../multi-select-filter/multi-select-filter.component';
import {MultiSelectConfig} from '../multi-select-filter/multi-select-config';
import {FilterUpdate} from '../test-filter/filter-update';

/** An entry as an item of the dropdown shown instead of the list when there is little space. */
interface NarrowItem {
  id: number
  key: string
  title: string
  group: string
}

interface ListEntry {
  entry: SettingsEntry
  visible: boolean
}

interface ListGroup {
  id: string
  title: string
  entries: ListEntry[]
  visible: boolean
}

/**
 * A list of settings (and data screens), grouped and searchable, next to a panel with the selected entry.
 *
 * Entries are provided with [entries] (in [groups]) and their content as templates marked with appSettingsEntry. An
 * entry's content is created when it is first selected and kept (hidden) afterwards, so that the state of its controls
 * is preserved while other entries are viewed.
 */
@Component({
  selector: 'app-settings-browser',
  templateUrl: './settings-browser.component.html',
  styleUrls: ['./settings-browser.component.less'],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class SettingsBrowserComponent implements OnChanges, AfterViewInit {

  private readonly i18n = inject(I18nService)

  @Input() groups: SettingsGroup[] = []
  @Input() entries: SettingsEntry[] = []
  @Input() selectedId?: string
  /** The (translated) placeholder of the search box. */
  @Input() searchPlaceholder?: string
  /** Whether a footer follows the component in its card (then the bottom corners of the list and panel are not rounded). */
  @Input() hasFooter = false
  @Output() selectedIdChange = new EventEmitter<string>()

  @ContentChildren(SettingsEntryDirective) templates?: QueryList<SettingsEntryDirective>
  @ViewChild(MultiSelectFilterComponent) narrowSelect?: MultiSelectFilterComponent<NarrowItem>

  /** The dropdown that replaces the list when there is little space. */
  narrowConfig: MultiSelectConfig<NarrowItem> = {
    name: 'settingsSelect',
    textField: 'title',
    groupField: 'group',
    singleSelection: true,
    singleSelectionPersistent: true,
    showAsFormControl: true
  }
  private narrowItems: NarrowItem[] = []

  listGroups: ListGroup[] = []
  /** The entries in display order. */
  orderedEntries: SettingsEntry[] = []
  /** The entries whose content has been created. */
  visited = new Set<string>()
  query = ''
  visibleCount = 0

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['groups'] || changes['entries']) {
      this.buildList()
    }
    if (changes['groups'] || changes['entries'] || changes['selectedId']) {
      this.ensureSelection()
    }
    if (changes['searchPlaceholder']) {
      this.updateNarrowPlaceholder()
    }
    if (this.narrowSelect) {
      if (changes['groups'] || changes['entries']) {
        this.narrowSelect.replaceItems(this.narrowItems)
      }
      this.syncNarrowSelection()
    }
  }

  ngAfterViewInit(): void {
    this.updateNarrowPlaceholder()
    // Deferred, as the dropdown's state is changed after its view was checked.
    setTimeout(() => {
      this.narrowSelect?.replaceItems(this.narrowItems)
      this.syncNarrowSelection()
    })
  }

  private updateNarrowPlaceholder() {
    this.narrowConfig.searchPlaceholder = this.searchPlaceholder ?? this.i18n.t('settingsBrowser.searchPlaceholder')
  }

  private syncNarrowSelection() {
    const item = this.narrowItems.find(item => item.key == this.selectedId)
    if (item) {
      this.narrowSelect?.writeValue(item)
    }
  }

  narrowSelected(update: FilterUpdate<NarrowItem>) {
    const item = update.values.active[0]
    if (item) {
      this.select(item.key)
    }
  }

  private buildList() {
    this.listGroups = this.groups.map(group => {
      const entries = this.entries
        .filter(entry => entry.group == group.id)
        .sort((a, b) => compareText(a.title, b.title))
        .map(entry => ({ entry, visible: true }))
      return { id: group.id, title: upperCase(group.title, currentLanguage()), entries, visible: entries.length > 0 }
    })
    this.orderedEntries = this.listGroups.flatMap(group => group.entries.map(item => item.entry))
    this.narrowItems = this.listGroups.flatMap(group => group.entries.map(item => ({ id: 0, key: item.entry.id, title: item.entry.title, group: group.title })))
    this.narrowItems.forEach((item, index) => item.id = index + 1)
    this.applySearch()
  }

  private ensureSelection() {
    if (this.orderedEntries.length > 0) {
      if (this.selectedId == undefined || !this.orderedEntries.some(entry => entry.id == this.selectedId)) {
        this.selectedId = this.orderedEntries[0].id
        // Emitted asynchronously as this takes place during change detection.
        const id = this.selectedId
        setTimeout(() => this.selectedIdChange.emit(id))
      }
      this.visited.add(this.selectedId)
    }
  }

  select(id: string) {
    if (id != this.selectedId) {
      this.selectedId = id
      this.visited.add(id)
      this.syncNarrowSelection()
      this.selectedIdChange.emit(id)
    }
  }

  templateFor(id: string): TemplateRef<unknown>|null {
    return this.templates?.find(item => item.entryId == id)?.template ?? null
  }

  isReady(entry: SettingsEntry): boolean {
    return entry.ready == undefined || entry.ready()
  }

  // Search.

  applySearch() {
    const query = this.query.trim().toLocaleLowerCase()
    this.visibleCount = 0
    this.listGroups.forEach(group => {
      group.entries.forEach(item => {
        item.visible = query.length == 0 || this.matches(item.entry, query)
        if (item.visible) this.visibleCount += 1
      })
      group.visible = group.entries.some(item => item.visible)
    })
  }

  /** An entry matches if the text is in its title, its description or one of its field labels. */
  private matches(entry: SettingsEntry, query: string): boolean {
    return entry.title.toLocaleLowerCase().includes(query)
      || (entry.description?.toLocaleLowerCase().includes(query) ?? false)
      || (entry.searchTexts?.some(text => text.toLocaleLowerCase().includes(query)) ?? false)
  }

  searchKeydown(event: KeyboardEvent) {
    if (event.key == 'Enter') {
      event.preventDefault()
      const first = this.listGroups.flatMap(group => group.entries).find(item => item.visible)
      if (first) this.select(first.entry.id)
    } else if (event.key == 'Escape') {
      this.query = ''
      this.applySearch()
    }
  }

}
