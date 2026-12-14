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

import {ChangeDetectionStrategy, Component, ElementRef, EventEmitter, forwardRef, Input, Output, ViewChild} from '@angular/core';
import {ControlValueAccessor, NG_VALUE_ACCESSOR} from '@angular/forms';

/**
 * A text field for searching (type-ahead). It shows a search icon when empty and a (easy to click) clear button once text
 * has been entered. It is used through ngModel. Key events (e.g. Enter, Escape, arrows) bubble from the field to the
 * component's element, so hosts can listen to (keydown) on it.
 */
@Component({
  selector: 'app-search-input',
  templateUrl: './search-input.component.html',
  styleUrls: ['./search-input.component.less'],
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => SearchInputComponent),
      multi: true
    }
  ],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class SearchInputComponent implements ControlValueAccessor {

  @Input() placeholder = ''
  @Input() inputName?: string
  @Output() inputFocus = new EventEmitter<void>()
  @ViewChild('field') field?: ElementRef<HTMLInputElement>

  value = ''
  private onChange = (_: string) => {}
  private onTouched = () => {}

  writeValue(value: string|undefined|null): void {
    this.value = value ?? ''
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn
  }

  textEntered(event: Event) {
    this.value = (event.target as HTMLInputElement).value
    this.onChange(this.value)
  }

  clear(event: Event) {
    // The button is removed when the text is cleared: without this, popups containing the field (that close on clicks
    // outside of them) would consider the click to have been made outside.
    event.stopPropagation()
    this.value = ''
    this.onChange(this.value)
    this.focus()
  }

  focus() {
    this.field?.nativeElement.focus()
  }

  blur() {
    this.field?.nativeElement.blur()
  }

  fieldBlurred() {
    this.onTouched()
  }

}
