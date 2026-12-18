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

import { EventEmitter } from "@angular/core";
import { Observable } from "rxjs";
import { EntityWithId } from "../../types/entity-with-id";

export interface MultiSelectConfig<T extends EntityWithId> {

  id?: string
  name: string
  textField: string
  loader?: () => Observable<T[]>
  clearItems?: EventEmitter<void>
  replaceItems?: EventEmitter<T[]>
  replaceSelectedItems?: EventEmitter<T[]>
  singleSelection?: boolean
  singleSelectionPersistent?: boolean
  singleSelectionClearable?: boolean
  showAsFormControl?: boolean
  filterLabelIcon?: string
  filterLabel?: string
  noItemsMessage?: string
  searchPlaceholder?: string
  eventsDisabled?: boolean
  initialValues?: T[]
  maxWidth?: number
  squashItemsWithSameText?: boolean
  /** Sort the available (and selected) items by their displayed text when translated texts are presented (non-default language), as the loader's order then follows the stored texts. */
  sortAvailableItems?: boolean
  enableSelectAll?: boolean
  textDecorator?: (item: T) => string
  /** Single selection only. Presents the text decoration (hint) on its own line below the item's text, and wraps long texts without spaces. */
  decorationOnNewLine?: boolean
  /** Multi-selection only. Decoration of the selected items, used instead of textDecorator (e.g. to also present the group that available items are listed under). */
  selectedTextDecorator?: (item: T) => string
  iconField?: string
  /** Optional field name for a per-item colour override applied to `iconField`'s icon. */
  iconColourField?: string
  // Ids of available items that should be followed by a separator (unless the item is the last visible one).
  placeholderItemIds?: Set<number>
  /** Multi-selection only, off by default (existing filter callers keep the plain "(N)" summary). When
   *  set, a single selected item shows its own text instead of "(1)", and more than one shows
   *  "(N <countLabel>)" instead of "(N)" - e.g. countLabel: 'recipients' -> "(3 recipients)". */
  countLabel?: string
  /** Multi-selection only. When set, it provides the full label to display for the current (non-empty) selection, given the
   *  number of selected items (e.g. "Available: 2"). It takes precedence over countLabel. */
  selectionLabel?: (count: number) => string
  /** Multi-selection only. When set, a single selected item shows its own text and more than one show the label provided
   *  for the number of selected items (e.g. "10 languages"). It takes precedence over countLabel. */
  multipleSelectionLabel?: (count: number) => string
  /** Multi-selection only. Ids of items that are always selected: they are displayed as checked and disabled, and cannot be
   *  removed by the user (not even by clearing the selection). They need to be part of the initial or replaced selection. */
  lockedItemIds?: number[]
  /** Name of the item field with the text of the group the item belongs to. A (non-selectable) heading is shown before the
   *  first visible item of each group, so items are expected to be ordered by group. */
  groupField?: string

}
