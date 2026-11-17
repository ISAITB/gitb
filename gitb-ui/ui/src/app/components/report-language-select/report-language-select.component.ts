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

import {ChangeDetectionStrategy, Component, EventEmitter, Input, OnInit, Output} from '@angular/core';
import {of} from 'rxjs';
import {MultiSelectConfig} from '../multi-select-filter/multi-select-config';
import {languageOptions} from '../../common/languages';

interface ReportLanguageItem {
  id: number
  code: string
  name: string
}

/**
 * Form row to select the language in which a report is to be generated (single selection). The row should be displayed
 * only if more than one language is available (see the "visible" getter).
 */
@Component({
  selector: 'app-report-language-select',
  templateUrl: './report-language-select.component.html',
  styleUrls: ['./report-language-select.component.less'],
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class ReportLanguageSelectComponent implements OnInit {

  /** The codes of the languages to offer. */
  @Input() languages: string[] = []
  /** The code of the selected language. */
  @Input() language!: string
  @Output() languageChange = new EventEmitter<string>()
  /** Whether the effect of a language change is being processed. */
  @Input() pending = false

  items: ReportLanguageItem[] = []
  selected?: ReportLanguageItem
  config!: MultiSelectConfig<ReportLanguageItem>

  get visible(): boolean {
    return this.items.length > 1
  }

  ngOnInit(): void {
    this.items = languageOptions(this.languages).map((option, index) => ({id: index, code: option.code, name: option.name}))
    this.selected = this.items.find(item => item.code == this.language) ?? this.items[0]
    this.config = {
      name: 'reportLanguage',
      singleSelection: true,
      singleSelectionPersistent: true,
      showAsFormControl: true,
      textField: 'name',
      loader: () => of(this.items)
    }
  }

  selectionApplied() {
    if (this.selected && this.selected.code != this.language) {
      this.language = this.selected.code
      this.languageChange.emit(this.language)
    }
  }

}
