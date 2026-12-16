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

import {Component, ElementRef, EventEmitter, forwardRef, HostListener, Input, OnDestroy, OnInit, Output, ViewChild, ChangeDetectionStrategy, inject} from '@angular/core';
import {compareText, currentLanguage, I18nService} from 'src/app/services/i18n.service';
import {DataService} from 'src/app/services/data.service';
import {ItemMap} from './item-map';
import {MultiSelectConfig} from './multi-select-config';
import {EntityWithId} from '../../types/entity-with-id';
import {FilterValues} from '../test-filter/filter-values';
import {FilterUpdate} from '../test-filter/filter-update';
import {map, Observable, of, share, Subscription} from 'rxjs';
import {Constants} from '../../common/constants';
import {ControlValueAccessor, NG_VALUE_ACCESSOR} from '@angular/forms';
import {MultiSelectFilterComponentApi} from './multi-select-filter-component-api';
import {SearchInputComponent} from '../search-input/search-input.component';

@Component({
  selector: 'app-multi-select-filter',
  templateUrl: './multi-select-filter.component.html',
  styleUrls: ['./multi-select-filter.component.less'],
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => MultiSelectFilterComponent),
      multi: true
    }
  ],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class MultiSelectFilterComponent<T extends EntityWithId> implements OnInit, OnDestroy, ControlValueAccessor, MultiSelectFilterComponentApi<T> {

  @Input() config!: MultiSelectConfig<T>
  @Input() typeahead = true
  @Input() pending = false
  @Input() disable = false
  @Output() apply = new EventEmitter<FilterUpdate<any>>()
  @Output() ready = new EventEmitter<string>()
  @ViewChild('filterText') filterTextElement?: SearchInputComponent
  @ViewChild('filterControl') filterControlElement?: ElementRef
  @ViewChild('filterForm') filterFormElement?: ElementRef

  selectedItemIds: number[] = []
  selectedItems: T[] = []
  availableItems: T[] = []
  private allItems: T[] = []
  visibleAvailableItems: T[] = []
  selectedAvailableItems: ItemMap<T> = {}
  selectedSelectedItems: ItemMap<T> = {}
  formVisible = false
  formPositioned = false
  hasCheckedSelectedItem = false
  showClearIcon = false
  private readonly i18n = inject(I18nService)
  defaultFilterLabel = this.i18n.t('common.term.all')
  filterLabel = this.i18n.t('common.term.all')
  openToLeft = false
  loadPending = false
  textValue = ''
  noItemsMessage!: string
  searchPlaceholder!: string
  id!: string
  formWidth!: number
  formTop!: number
  availableItemsHeight!: number

  replaceItemsSubscription?: Subscription
  replaceSelectedItemsSubscription?: Subscription
  clearItemsSubscription?: Subscription
  popupSubscription?: Subscription
  private resizeTimer?: ReturnType<typeof setTimeout>

  focusedSelectedItemIndex?: number
  focusedAvailableItemIndex?: number
  onChange = (_: any) => {}
  onTouched = () => {}
  _value: T|T[]|undefined

  /*
   * ID of the displayed item to array of the hidden items.
   * The 'applicable' flag is used to cover the case of items with the same name that
   * are hidden and should not be returned as part of the filter's values.
   * This is needed when we change the values of upstream selections (e.g. a specification of a test suite).
   */
  itemsWithSameValue: { [key: number]: {applicable: boolean, item: T}[] } = {}

  constructor(
    private readonly eRef: ElementRef,
    private readonly dataService: DataService
  ) { }

  ngOnInit(): void {
    document.addEventListener('keydown', this.escapeCaptureListener, true)
    if (this.config.singleSelection == undefined) {
      this.config.singleSelection = false
    }
    if (this.config.filterLabel != undefined) {
      this.filterLabel = this.config.filterLabel
      this.defaultFilterLabel = this.config.filterLabel
    }
    if (this.config.noItemsMessage != undefined) {
      this.noItemsMessage = this.config.noItemsMessage
    } else {
      this.noItemsMessage = this.i18n.t('filter.noItemsFound')
    }
    if (this.config.searchPlaceholder != undefined) {
      this.searchPlaceholder = this.config.searchPlaceholder
    } else {
      this.searchPlaceholder = this.i18n.t('filter.searchItems')
    }
    if (this.config.id != undefined) {
      this.id = this.config.id
    } else {
      this.id = this.config.name
    }
    if (this.config.clearItems) {
      this.clearItemsSubscription = this.config.clearItems.subscribe(() => {
        this.clearItems()
      })
    }
    if (this.config.replaceItems) {
      this.replaceItemsSubscription = this.config.replaceItems.subscribe((newItems) => {
        this.replaceItems(newItems)
      })
    }
    if (this.config.replaceSelectedItems) {
      this.replaceSelectedItemsSubscription = this.config.replaceSelectedItems.subscribe((newItems) => {
        this.replaceSelectedItems(newItems)
      })
    }
    if (this.config.initialValues != undefined) {
      this.replaceSelectedItems(this.config.initialValues)
      // Resolve the real item data (and squash same-named duplicates - see
      // squashSelectedItemsWithSameText()) immediately, rather than waiting for the user to open the
      // dropdown, so the summary label/count is correct as soon as the page loads.
      this.loadData().subscribe()
    }
    this.popupSubscription = this.dataService.onButtonPopupOpen$.subscribe((source => {
      if (source !== this && this.formVisible) {
        this.close()
      }
    }))
    this.ready.emit(this.config.name)
  }

  clearItems(): void {
    this.selectedSelectedItems = {}
    this.selectedItems = []
    this.selectedItemIds = []
    this.updateCheckFlag(false)
    this.updateLabel()
  }

  replaceItems(items: T[]): void {
    this.selectedSelectedItems = {}
    this.updateCheckFlag(false)
    this.updateLabel()
    this.selectedItems = []
    this.selectedItemIds = []
    this.allItems = items
    this.availableItems = items
    this.visibleAvailableItems = this.availableItems
  }

  writeValue(v: T|T[]|undefined): void {
    if (this.config.singleSelection) {
      if (v == undefined) {
      } else if (Array.isArray(v)) {
        if (v.length == 0) {
          this.clearSingleSelection()
        } else {
          this.selectAvailableItem(v[0])
        }
      } else {
        this.selectAvailableItem(v)
      }
    } else {
      if (v == undefined) {
        this.replaceSelectedItems([])
      } else if (Array.isArray(v)) {
        this.replaceSelectedItems(v)
      } else {
        this.replaceSelectedItems([v])
      }
    }
  }

  registerOnChange(fn: any): void {
    this.onChange = fn
  }

  registerOnTouched(fn: any): void {
    this.onTouched = fn
  }

  emitChanges() {
    this.onChange(this._value)
    this.onTouched()
  }

  replaceSelectedItems(newItems: T[], skipApply?: boolean) {
    if (this.config.singleSelection == true) {
      for (let item of newItems) {
        this.selectedSelectedItems[item.id] = { selected: true, item: item }
      }
    } else {
      const allowedIdSet = this.dataService.asIdSet(newItems)
      const previousIdSet = this.selectedSelectedItems
      let hasPrevious = false
      for (let id in previousIdSet) {
        hasPrevious = true
        if (this.itemsWithSameValue[id]) {
          // We have other items with the same text value - mark as applicable only the ones we are supposed to keep.
          // The other values are maintained to allow switching upstream values (e.g. the specification of a test suite).
          for (let similarItem of this.itemsWithSameValue[id]) {
            similarItem.applicable = allowedIdSet[similarItem.item.id] != undefined
          }
        }
        if (!allowedIdSet[id] && this.selectedSelectedItems[id]) {
          // The currently selected item no longer applies.
          const previouslySelectedItem = this.selectedSelectedItems[id].item
          if (this.itemsWithSameValue[id]) {
            // Other similarly valued items exist.
            let otherApplicableItemWithSameTextValue = this.itemsWithSameValue[id].find((entry) => { return entry.applicable })
            if (otherApplicableItemWithSameTextValue != undefined) {
              const newSelectedItemId = otherApplicableItemWithSameTextValue.item.id
              // A previously hidden similarly valued item still applies - replace the visible one with it.
              const otherHiddenItems = this.itemsWithSameValue[id].filter((entry) => { return entry.item.id != newSelectedItemId })
              // Add the previously selected item as a hidden, non-applicable one and the remaining ones.
              this.itemsWithSameValue[newSelectedItemId] = [{applicable: false, item: previouslySelectedItem}].concat(otherHiddenItems)
              this.selectedSelectedItems[newSelectedItemId] = { selected: true, item: otherApplicableItemWithSameTextValue.item }
            }
            delete this.itemsWithSameValue[id]
          }
          delete this.selectedSelectedItems[id]
        }
      }
      if (!hasPrevious) {
        for (let item of newItems) {
          this.selectedSelectedItems[item.id] = { selected: true, item: item }
        }
      }
    }
    const newItemsToSet: T[] = []
    for (let key in this.selectedSelectedItems) {
      if (this.selectedSelectedItems[key].selected) {
        newItemsToSet.push(this.selectedSelectedItems[key].item)
      }
    }
    this.selectedItems = this.sortItems(newItemsToSet)
    this.selectedItemIds = this.selectedItems.map(item => item.id)
    this.updateCheckFlag()
    this.updateLabel()
    this.applyItems(true, skipApply)
  }

  ngOnDestroy(): void {
    document.removeEventListener('keydown', this.escapeCaptureListener, true)
    if (this.replaceItemsSubscription) this.replaceItemsSubscription.unsubscribe()
    if (this.replaceSelectedItemsSubscription) this.replaceSelectedItemsSubscription.unsubscribe()
    if (this.clearItemsSubscription) this.clearItemsSubscription.unsubscribe()
    if (this.popupSubscription) this.popupSubscription.unsubscribe()
    clearTimeout(this.resizeTimer)
  }

  @HostListener('window:resize')
  onWindowResize() {
    if (this.formVisible) {
      clearTimeout(this.resizeTimer)
      this.resizeTimer = setTimeout(() => {
        this.resizeTimer = undefined
        this.calculateSizeAndPosition()
      }, 100)
    }
  }

  @HostListener('window:scroll')
  onWindowScroll() {
    if (this.formVisible) {
      this.calculateSizeAndPosition()
    }
  }

  @HostListener('document:click', ['$event'])
  clickRegistered(event: Event) {
    if (!this.eRef.nativeElement.contains(event.target)) {
      this.close()
    }
  }

  filterTextFocused() {
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
  }

  private textFieldVisible(): boolean {
    return this.searchPossible && this.filterTextElement != undefined
  }

  /**
   * Escape is handled in the capture phase (registered in ngOnInit) and the event is stopped, so that while the panel
   * is open Escape only closes (or steps back in) the panel, and is not also seen by a modal containing this control
   * (whose window handles the key before it would reach a bubbling listener on the document).
   */
  private readonly escapeCaptureListener = (event: KeyboardEvent) => {
    if (this.formVisible && event.key === 'Escape') {
      event.stopPropagation()
      event.preventDefault()
      this.escapePressed()
    }
  }

  private escapePressed() {
    if (this.focusedSelectedItemIndex != undefined || this.focusedAvailableItemIndex != undefined) {
      this.focusedSelectedItemIndex = undefined
      this.focusedAvailableItemIndex = undefined
      if (this.textFieldVisible()) {
        this.filterTextElement!.focus()
      }
    } else {
      if (this.typeahead) {
        if (this.textValue == '') {
          this.close()
        } else {
          this.textValue = ''
        }
        this.searchApplied()
      } else {
        this.close()
      }
    }
  }

  @HostListener('document:keydown', ['$event'])
  keyUpRegistered(event: KeyboardEvent) {
    if (this.formVisible) {
      switch (event.key) {
        case 'Enter': {
          if (this.config.singleSelection) {
            if (this.focusedAvailableItemIndex != undefined) {
              const item = this.visibleAvailableItems[this.focusedAvailableItemIndex]
              this.selectAvailableItem(item)
            } else if (this.focusedSelectedItemIndex != undefined) {
              const item = this.selectedItems[this.focusedSelectedItemIndex]
              this.selectSelectedItem(item)
            } else if (this.visibleAvailableItems.length == 1) {
              this.selectAvailableItem(this.visibleAvailableItems[0])
            }
          } else {
            if (this.visibleAvailableItems.length == 1 && this.visibleSelectedItems.length == 0) {
              this.selectAvailableItem(this.visibleAvailableItems[0])
            }
            this.applyItems()
            setTimeout(() => {
              this.close()
            })
          }
          break;
        }
        case 'ArrowDown': {
          event.preventDefault()
          if (this.visibleSelectedItems.length > 0 || this.visibleAvailableItems.length > 0) {
            if (this.textFieldVisible()) {
              this.filterTextElement!.blur()
            }
            if (this.focusedSelectedItemIndex != undefined) {
              if (this.focusedSelectedItemIndex + 1 < this.visibleSelectedItems.length) {
                this.focusedSelectedItemIndex += 1
              } else if (this.visibleAvailableItems.length > 0) {
                this.focusedSelectedItemIndex = undefined
                this.focusedAvailableItemIndex = 0
              }
            } else if (this.focusedAvailableItemIndex != undefined) {
              if (this.focusedAvailableItemIndex + 1 < this.visibleAvailableItems.length) {
                this.focusedAvailableItemIndex += 1
              }
            } else if (!this.config.singleSelection && this.visibleSelectedItems.length > 0) {
              this.focusedSelectedItemIndex = 0
            } else if (this.visibleAvailableItems.length > 0) {
              this.focusedAvailableItemIndex = 0
            }
            this.ensureFocusedItemIsVisible()
          }
          break;
        }
        case 'ArrowUp': {
          event.preventDefault()
          if (this.focusedSelectedItemIndex != undefined) {
            if (this.focusedSelectedItemIndex > 0) {
              this.focusedSelectedItemIndex -= 1
            } else {
              if (this.textFieldVisible()) {
                this.focusedSelectedItemIndex = undefined
                this.filterTextElement!.focus()
              }
            }
          } else if (this.focusedAvailableItemIndex != undefined) {
            if (this.focusedAvailableItemIndex > 0) {
              this.focusedAvailableItemIndex -= 1
            } else if (!this.config.singleSelection && this.visibleSelectedItems.length > 0) {
              this.focusedSelectedItemIndex = this.visibleSelectedItems.length - 1
              this.focusedAvailableItemIndex = undefined
            } else {
              this.focusedAvailableItemIndex = undefined
              if (this.textFieldVisible()) {
                this.filterTextElement!.focus()
              }
            }
          }
          this.ensureFocusedItemIsVisible()
        }
        break;
        case ' ': {
          if (this.focusedSelectedItemIndex != undefined) {
            event.preventDefault()
            this.selectSelectedItem(this.visibleSelectedItems[this.focusedSelectedItemIndex])
          } else if (this.focusedAvailableItemIndex != undefined) {
            event.preventDefault()
            this.selectAvailableItem(this.visibleAvailableItems[this.focusedAvailableItemIndex])
          }
          break;
        }
      }
    }
  }

  private updateLabel() {
    // These texts may be changed by the owner along with the items.
    this.searchPlaceholder = this.config.searchPlaceholder ?? this.searchPlaceholder
    this.noItemsMessage = this.config.noItemsMessage ?? this.noItemsMessage
    if (this.selectedItemIds.length == 0) {
      this.filterLabel = this.config.filterLabel ?? this.defaultFilterLabel
    } else {
      if (this.config.singleSelection == true) {
        if (this.config.singleSelectionPersistent == true) {
          if (this.selectedItems.length > 0) {
            this.filterLabel = this.selectedItems[0][this.config.textField]
          } else {
            this.filterLabel = ""
          }
        }
      } else if (this.config.selectionLabel != undefined) {
        this.filterLabel = this.config.selectionLabel(this.selectedItemIds.length)
      } else if (this.config.multipleSelectionLabel != undefined) {
        if (this.selectedItems.length == 1) {
          this.filterLabel = this.selectedItems[0][this.config.textField]
        } else {
          this.filterLabel = this.config.multipleSelectionLabel(this.selectedItemIds.length)
        }
      } else if (this.config.countLabel != undefined && this.selectedItems.length == 1) {
        this.filterLabel = this.selectedItems[0][this.config.textField]
      } else if (this.config.countLabel != undefined) {
        this.filterLabel = this.i18n.t('filter.countWithLabel', {count: this.selectedItemIds.length, label: this.config.countLabel})
      } else {
        this.filterLabel = "("+this.selectedItemIds.length+")"
      }
    }
  }

  private hasCheckedItems(itemMap: ItemMap<T>) {
    for (let itemId in itemMap) {
      if (itemMap[itemId].selected && !this.isLocked(itemMap[itemId].item)) {
        return true
      }
    }
    return false
  }

  controlMouseDown(event: MouseEvent) {
    if (!this.formVisible) {
      // Prevent the focus when clicking the mouse
      event.preventDefault()
    }
  }

  controlClicked() {
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
    if (this.formVisible) {
      this.close()
    } else {
      this.dataService.signalButtonPopup(this)
      this.formVisible = true
      this.formPositioned = false
      this.updateCheckFlag()
      this.updateSingleSelectionClearFlag()
      const load$ = this.loadData()
      if (this.loadPending) {
        // Async loader in flight: reveal the pending-spinner popup immediately (it is fine
        // to show this below; only the loaded popup must appear in its final position directly)
        this.calculateSizeAndPosition()
      }
      load$.subscribe(() => {
        // Hide while re-measuring with the fully loaded content, then reveal in final position
        this.formPositioned = false
        this.calculateSizeAndPosition(() => {
          if (this.typeahead) {
            setTimeout(() => {
              if (this.filterTextElement) {
                this.filterTextElement.focus()
              }
            })
          }
        })
      })
    }
  }

  private calculateSizeAndPosition(onPositioned?: () => void) {
    this.openToLeft = this.shouldOpenToLeft()
    const buffer = 20;
    const minWidth = 400;
    if (this.filterControlElement) {
      // Width calculation
      const triggerRect = this.filterControlElement.nativeElement.getBoundingClientRect();
      const viewportWidth = window.innerWidth;
      let availableWidth: number;
      if (this.openToLeft) {
        availableWidth = triggerRect.right - buffer;
      } else {
        availableWidth = viewportWidth - triggerRect.left - buffer;
      }
      // Start with element's natural width
      let desiredWidth = this.filterControlElement.nativeElement.offsetWidth;
      // Clamp to min width
      if (desiredWidth < minWidth) {
        desiredWidth = minWidth;
      }
      // Clamp to available space
      this.formWidth = Math.min(desiredWidth, availableWidth);
      // Height calculation
    } else {
      this.formWidth = minWidth;
    }
    // A common maximum height applies to each of the selected and available items: 6 rows if both are listed, otherwise 8.
    const bothListed = !this.config.singleSelection && this.selectedItems.length > 0 && this.availableItems.length > 0
    this.adjustHeight(MultiSelectFilterComponent.heightForRows(bothListed ? 6 : 8), onPositioned)
  }

  // An item row is 37px: 2 x 8px padding + 21px line (14px text at a line height of 1.5, which is fixed in px so it is
  // the same in all browsers). Maximum heights are whole rows (so that a row is never clipped) plus the 1px top border of
  // the list and 3px of tolerance for the sub-pixel rounding of rows when zooming (i.e. 226px for 6 rows, 300px for 8).
  private static readonly ITEM_ROW_HEIGHT = 37
  private static readonly ITEMS_HEIGHT_EXTRA = 4
  private static readonly MIN_ROWS = 2

  private static heightForRows(rows: number): number {
    return rows * MultiSelectFilterComponent.ITEM_ROW_HEIGHT + MultiSelectFilterComponent.ITEMS_HEIGHT_EXTRA
  }

  private adjustHeight(minHeight: number, onPositioned?: () => void) {
    // The 2px gap matches ng-bootstrap's dropdown default Popper offset, and the same gap used
    // by the checkbox-option-panel component's popup positioning.
    const gap = 2;
    this.availableItemsHeight = minHeight;
    setTimeout(() => {
      if (this.filterFormElement && this.filterControlElement) {
        let fitsBottom: boolean
        let fitsTop: boolean
        let formHeight = this.filterFormElement.nativeElement.offsetHeight
        const coords = this.filterControlElement.nativeElement.getBoundingClientRect()
        const controlHeight = this.filterControlElement.nativeElement.offsetHeight
        let controlBottom: number|undefined
        if (coords.bottom != undefined) {
          controlBottom = coords.bottom
        } else if (coords.y != undefined) {
          controlBottom = coords.y
        } else {
          controlBottom = 0
        }
        let controlTop: number
        if (coords.top != undefined) {
          controlTop = coords.top
        } else if (coords.y != undefined) {
          controlTop = coords.y - controlHeight
        } else {
          controlTop = 0
        }
        const maxHeight = window.innerHeight
        const formBottom = (controlBottom??0) + gap + formHeight
        const formTop = controlTop - gap - formHeight
        fitsBottom = formBottom <= maxHeight
        fitsTop = formTop > 0
        if (fitsBottom) {
          this.formTop = controlHeight + gap
          this.formPositioned = true
          onPositioned?.()
        } else if (fitsTop) {
          this.formTop = (formHeight + gap) * -1
          this.formPositioned = true
          onPositioned?.()
        } else {
          if (minHeight > MultiSelectFilterComponent.heightForRows(MultiSelectFilterComponent.MIN_ROWS)) {
            // Shrink by a whole row.
            const reducedHeight = minHeight - MultiSelectFilterComponent.ITEM_ROW_HEIGHT
            this.availableItemsHeight = reducedHeight
            this.adjustHeight(reducedHeight, onPositioned)
          } else {
            // Cannot shrink further; display below and allow the viewport to scroll
            this.formTop = controlHeight
            this.formPositioned = true
            onPositioned?.()
          }
        }
      } else {
        // Cannot measure element refs; reveal anyway so the popup is never stuck hidden
        this.formPositioned = true
        onPositioned?.()
      }
    })
  }

  private updateSingleSelectionClearFlag() {
    this.showClearIcon = this.config.singleSelection === true && this.config.singleSelectionClearable === true && this.selectedItems.length > 0
  }

  private shouldOpenToLeft() {
    let result = false
    const coords = this.eRef.nativeElement.getBoundingClientRect()
    if (coords) {
      let x: number|undefined
      if (coords.left != undefined) {
        x = coords.left
      } else if (coords.x != undefined) {
        x = coords.x
      }
      if (x != undefined) {
        const maxWidth = window.innerWidth
        if (maxWidth != undefined) {
          result = x + 400 > maxWidth
        }
      }
    }
    return result
  }

  private isSelected(item: T): boolean {
    const selectedItem = this.selectedSelectedItems[item.id]
    if (selectedItem) {
      if (selectedItem.item[this.config.textField] === '') {
        selectedItem.item = item
        const itemIndex = this.selectedItems.findIndex(item => item.id === selectedItem.item.id)
        this.selectedItems[itemIndex] = item
      }
      return true
    } else if (this.itemsWithSameValue[item.id]) {
      return this.itemsWithSameValue[item.id].find((entry) => {
        return entry.applicable && entry.item.id == item.id
      }) != undefined
    }
    return false
  }

  private findItemWithSameTextValue(items: T[], item: T) {
    let itemWithSameTextValue: T|undefined
    if (items != undefined && (this.config.squashItemsWithSameText == undefined || this.config.squashItemsWithSameText)) {
      itemWithSameTextValue = items.find((existingItem) => {
        return existingItem[this.config.textField] == item[this.config.textField]
      })
    }
    return itemWithSameTextValue
  }

  private recordItemWithSameTextValue(visibleItem: T, itemToHide: T) {
    if (this.itemsWithSameValue[visibleItem.id] == undefined) {
      this.itemsWithSameValue[visibleItem.id] = []
    }
    this.itemsWithSameValue[visibleItem.id].push({ applicable: true, item: itemToHide })
  }

  private loadData(): Observable<any> {
    this.selectedAvailableItems = {}
    this.itemsWithSameValue = {}
    let loadObservable: Observable<T[]>
    if (this.config.loader) {
      this.loadPending = true
      this.availableItems = []
      loadObservable = this.config.loader()
    } else {
      // The full universe (allItems), not the previously computed availableItems - see the field
      // comment on allItems for why: availableItems only ever holds the currently unselected subset.
      loadObservable = of(this.allItems)
    }
    return loadObservable.pipe(
      map((items) => {
        this.loadPending = false
        const newSelectedAvailableItems: ItemMap<T> = {}
        const newAvailableItems: T[] = []
        const existingSelectedItemIds = this.dataService.asIdSetFromIds(this.selectedItemIds)
        for (let item of items) {
          if (this.config.singleSelection == true) {
            newAvailableItems.push(item)
            newSelectedAvailableItems[item.id] = { selected: false, item: item }
            newSelectedAvailableItems[item.id].selected = this.selectedItemIds.find((id) => id == item.id) != undefined
          } else {
            if (!this.isSelected(item)) {
              let matchingItem = this.findItemWithSameTextValue(newAvailableItems, item)
              if (matchingItem) {
                this.recordItemWithSameTextValue(matchingItem, item)
              } else {
                matchingItem = this.findItemWithSameTextValue(this.selectedItems, item)
                if (matchingItem) {
                  this.recordItemWithSameTextValue(matchingItem, item)
                } else {
                  if (existingSelectedItemIds[item.id]) {
                    this.selectedItems.push(item)
                    this.selectedSelectedItems[item.id] = { selected: true, item: item }
                  } else {
                    newAvailableItems.push(item)
                    newSelectedAvailableItems[item.id] = { selected: false, item: item }
                  }
                }
              }
            }
          }
        }
        if (this.config.singleSelection != true) {
          // Restoring several ids individually (e.g. via initialValues) does not go through the
          // squashing above, since each restored id already counts as "selected" before its real data
          // is known - so two ids that turn out to share the same display text can end up as two
          // separate selected entries. Reconcile that here, now that real data has been loaded.
          this.squashSelectedItemsWithSameText()
        }
        this.selectedAvailableItems = newSelectedAvailableItems
        if (this.sortingForTranslations()) {
          // The loader's order follows the stored texts: sort the available and selected items by the displayed ones.
          this.selectedItems = this.sortItems(this.selectedItems)
          this.availableItems = this.sortItems(newAvailableItems)
        } else {
          this.availableItems = newAvailableItems
        }
        this.visibleAvailableItems = this.availableItems
      }),
      share()
    )
  }

  private squashSelectedItemsWithSameText() {
    if (this.config.squashItemsWithSameText != undefined && !this.config.squashItemsWithSameText) {
      return
    }
    const seenByText: {[text: string]: T} = {}
    const idsToRemove: number[] = []
    for (let item of this.selectedItems) {
      const text = item[this.config.textField] as unknown as string
      const existingItem = seenByText[text]
      if (existingItem == undefined) {
        seenByText[text] = item
      } else {
        this.recordItemWithSameTextValue(existingItem, item)
        delete this.selectedSelectedItems[item.id]
        idsToRemove.push(item.id)
      }
    }
    if (idsToRemove.length > 0) {
      this.selectedItems = this.selectedItems.filter((item) => !idsToRemove.includes(item.id))
      this.selectedItemIds = this.selectedItems.map((item) => item.id)
      this.updateLabel()
      this.updateCheckFlag()
    }
  }

  searchApplied() {
    if (this.textValue.length == 0) {
      this.visibleAvailableItems = this.availableItems
    } else {
      const textForSearch = this.textValue.trim().toLowerCase()
      this.visibleAvailableItems = this.availableItems.filter((item) => this.matchesSearch(item, textForSearch))
    }
  }

  /**
   * The selected items shown. The search also applies to these (e.g. to find an item in a long list to deselect it). Hidden
   * selected items keep their state and are considered when the selection is applied.
   */
  get visibleSelectedItems(): T[] {
    if (this.textValue.length == 0) {
      return this.selectedItems
    }
    const textForSearch = this.textValue.trim().toLowerCase()
    return this.selectedItems.filter((item) => this.matchesSearch(item, textForSearch))
  }

  /** The search matches anywhere in the option's text, including its decoration (hint) if any. */
  private matchesSearch(item: T, textForSearch: string): boolean {
    const text = (<string>item[this.config.textField]) + ' ' + (this.config.textDecorator ? this.config.textDecorator(item) : '')
    return text.toLowerCase().indexOf(textForSearch) >= 0
  }

  /** Whether there are items to search in: the available ones and, for multiple selection, the selected ones. */
  get searchPossible(): boolean {
    return this.typeahead && (this.availableItems.length > 0 || (!this.config.singleSelection && this.selectedItems.length > 0))
  }

  availableItemClicked(item: T) {
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
    this.selectAvailableItem(item)
  }

  selectAvailableItem(item: T) {
    if (this.config.singleSelection) {
      this.selectedItems = [item]
      this.selectedItemIds = [item.id]
      const itemToReport: FilterValues<T> = { active: [], other: [] }
      itemToReport.active = this.getItemsToSignalForItem(item)
      this._value = item
      this.emitChanges()
      if (this.config.eventsDisabled != true) {
        this.apply.emit({ values: itemToReport, applyFilters: false })
      }
      this.updateLabel()
      this.close()
    } else {
      this.itemClicked(this.selectedAvailableItems, item)
    }
  }

  selectedItemClicked(item: T) {
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
    this.selectSelectedItem(item)
  }

  selectSelectedItem(item: T) {
    this.itemClicked(this.selectedSelectedItems, item)
  }

  isLocked(item: T): boolean {
    return this.config.lockedItemIds?.includes(item.id) ?? false
  }

  private itemClicked(itemMap: ItemMap<T>, item: T) {
    if (itemMap === this.selectedSelectedItems && this.isLocked(item)) {
      // Locked items are always selected.
      return
    }
    itemMap[item.id].selected = !itemMap[item.id].selected
    if (itemMap[item.id].selected) {
      this.updateCheckFlag(true)
    } else {
      this.updateCheckFlag()
    }
  }

  /** Sorting by displayed text is needed only if translated texts are presented (not for the default language, whose texts are the stored ones). */
  private sortingForTranslations(): boolean {
    return this.config.sortAvailableItems == true && this.dataService.dataTranslationsSupported && currentLanguage() != (this.dataService.configuration?.defaultLanguage ?? 'en')
  }

  private sortItems(items: T[]) {
    // Placeholder items (e.g. restored via initialValues, before their loader resolves) may have an
    // undefined text field - fall back to '' rather than letting localeCompare throw on undefined.
    return items.sort((a, b) => { return compareText(<string>(a[this.config.textField] ?? ''), <string>(b[this.config.textField] ?? ''))})
  }

  private getItemsToSignalForItem(item: T): T[] {
    return [item].concat(this.getHiddenItemsForItem(item, true))
  }

  private getHiddenItemsForItem(item: T, applicable: boolean): T[] {
    let items: T[] = []
    if (this.itemsWithSameValue[item.id]) {
      items = this.itemsWithSameValue[item.id].filter((otherItem) => { return otherItem.applicable == applicable }).map((otherItem) => otherItem.item)
    }
    if (items == undefined) {
      items = []
    }
    return items
  }

  applyAllItems() {
    this.visibleAvailableItems.forEach((item: T) => {
      this.selectAvailableItem(item)
    })
    this.applyItems()
  }

  applyItems(skipRefresh?: boolean, skipApply?: boolean) {
    this.formVisible = false
    // Remove previously selected items that were unchecked.
    for (let itemId in this.selectedSelectedItems) {
      if (!this.selectedSelectedItems[itemId].selected) {
        delete this.selectedSelectedItems[itemId]
      }
    }
    let newSelectedItems: T[] = []
    let selectedItemsToReport: FilterValues<T> = { active: [], other: [] }
    for (let item of this.selectedItems) {
      if (this.selectedSelectedItems[item.id] != undefined) {
        newSelectedItems.push(item)
        selectedItemsToReport.active = selectedItemsToReport.active.concat(this.getItemsToSignalForItem(item))
      }
    }
    // Add available items that have been checked.
    for (let itemId in this.selectedAvailableItems) {
      if (this.selectedAvailableItems[itemId].selected) {
        const item = this.selectedAvailableItems[itemId].item
        newSelectedItems.push(item)
        selectedItemsToReport.active = selectedItemsToReport.active.concat(this.getItemsToSignalForItem(item))
        this.selectedSelectedItems[itemId] = { selected: true, item: item }
        delete this.selectedAvailableItems[itemId]
      }
    }
    for (let item of newSelectedItems) {
      selectedItemsToReport.other = selectedItemsToReport.other.concat(this.getHiddenItemsForItem(item, false))
    }
    this.selectedItems = this.sortItems(newSelectedItems)
    this.selectedItemIds = this.selectedItems.map(item => item.id)
    this.updateCheckFlag()
    this.updateLabel()
    if (this.config.singleSelection) {
      if (selectedItemsToReport.active.length == 0) {
        this._value = undefined
      } else {
        this._value = selectedItemsToReport.active[0]
      }
    } else {
      this._value = selectedItemsToReport.active
    }
    this.emitChanges()
    if (this.config.eventsDisabled != true && (skipApply == undefined || !skipApply)) {
      this.apply.emit({ values: selectedItemsToReport, applyFilters: skipRefresh == undefined || !skipRefresh })
    }
  }

  clearSingleSelection() {
    this.clearSelectedItems()
    this.applyItems()
  }

  clearSelectedItems() {
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
    this.clearSelectedItemMap(this.selectedSelectedItems)
    this.clearSelectedItemMap(this.selectedAvailableItems)
    this.updateCheckFlag()
  }

  private clearSelectedItemMap(itemMap: ItemMap<T>) {
    for (let itemId in itemMap) {
      if (!this.isLocked(itemMap[itemId].item)) {
        itemMap[itemId].selected = false
      }
    }
  }

  updateCheckFlag(forcedValue?: boolean) {
    if (forcedValue == undefined) {
      this.hasCheckedSelectedItem = this.hasCheckedItems(this.selectedSelectedItems) || this.hasCheckedItems(this.selectedAvailableItems) || this.selectedItemIds.some(id => !this.config.lockedItemIds?.includes(id))
    } else {
      this.hasCheckedSelectedItem = forcedValue
    }
  }

  close() {
    this.formVisible = false
    this.focusedSelectedItemIndex = undefined
    this.focusedAvailableItemIndex = undefined
    this.textValue = ''
    // Make sure that previously selected items that have been unchecked but not applied are undone.
    for (let itemId in this.selectedSelectedItems) {
      this.selectedSelectedItems[itemId].selected = true
    }
    for (let itemId in this.selectedAvailableItems) {
      this.selectedAvailableItems[itemId].selected = false
    }
  }

  selectedItemCheckFocused(event: FocusEvent) {
    (event.target as HTMLElement).blur();
  }

  availableItemCheckFocused(event: FocusEvent) {
    (event.target as HTMLElement).blur();
  }

  private ensureFocusedItemIsVisible() {
    let element: HTMLElement|null = null
    if (this.focusedSelectedItemIndex != undefined) {
      element = document.querySelector('.itemContainer.selected-item-'+this.focusedSelectedItemIndex)
    } else if (this.focusedAvailableItemIndex != undefined) {
      element = document.querySelector('.itemContainer.available-item-'+this.focusedAvailableItemIndex)
    }
    if (element) {
      element.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  }

  getSelectedItems(): T[] {
    return [...this.selectedItems];
  }

  getSelectedItemIds(): number[] {
    return [...this.selectedItemIds];
  }

  setSelectedItemIdsBeforeLoad(ids: number[]) {
    this.selectedItemIds = [...ids]
    this.updateLabel()
    this.updateCheckFlag(this.selectedItemIds.length > 0)
  }

  protected readonly Constants = Constants;
}
