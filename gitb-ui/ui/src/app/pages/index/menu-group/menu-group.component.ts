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

import { Component, Input, OnInit, ChangeDetectionStrategy } from '@angular/core';
import { currentLanguage } from 'src/app/services/i18n.service';
import { upperCase } from 'src/app/common/languages';

@Component({
    selector: 'app-menu-group',
    templateUrl: './menu-group.component.html',
    styleUrls: ['./menu-group.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class MenuGroupComponent implements OnInit {

  @Input() label?: string
  @Input() expanded = false

  constructor() { }

  ngOnInit(): void {
    if (this.label) {
      this.label = upperCase(this.label, currentLanguage())
    }
  }

}
