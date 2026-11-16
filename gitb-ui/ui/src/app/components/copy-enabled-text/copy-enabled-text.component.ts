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

import {Component, HostListener, Input, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {Constants} from '../../common/constants';

@Component({
    selector: 'app-copy-enabled-text',
    templateUrl: './copy-enabled-text.component.html',
    styleUrls: ['./copy-enabled-text.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CopyEnabledTextComponent {

  private readonly i18n = inject(I18nService)

  @Input() value: string|undefined
  hovering = false

  constructor(
    private readonly dataService: DataService,
    private readonly popupService: PopupService
  ) { }

  @HostListener('mouseenter')
  onMouseEnter() {
    this.hovering = true
  }

  @HostListener('mouseleave')
  onMouseLeave() {
    this.hovering = false
  }

  copy() {
    this.dataService.copyToClipboard(this.value).subscribe(() => {
      this.popupService.success(this.i18n.t('common.valueCopied'))
    })
  }

    protected readonly Constants = Constants;
}
