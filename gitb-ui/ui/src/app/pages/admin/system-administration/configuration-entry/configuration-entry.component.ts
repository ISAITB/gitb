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

import {Component, EventEmitter, inject, Input, Output, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {ConfigStatus} from '../config-status';
import {ConfigurationEntryComponentApi} from './configuration-entry-component-api';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-configuration-entry',
    templateUrl: './configuration-entry.component.html',
    styleUrls: ['./configuration-entry.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConfigurationEntryComponent implements ConfigurationEntryComponentApi {

  @Input() configTitle!: string
  @Input() configDescription?: string
  @Input() status!: ConfigStatus
  @Output() beforeExpand = new EventEmitter<ConfigStatus>()
  @Output() afterExpand = new EventEmitter<ConfigStatus>()
  @Output() statusChange = new EventEmitter<ConfigStatus>()

  private readonly i18n = inject(I18nService)

  Constants = Constants
  hovering = false
  pendingExpand = false
  loaded = false

  constructor() { }

  expand() {
    this.pendingExpand = false
    setTimeout(() => {
      this.status.collapsed = false
      this.loaded = true
      this.statusChange.emit(this.status)
    }, 1)
  }

  headerClicked() {
    if (this.status.collapsed) {
      if (this.loaded) {
        this.status.collapsed = false
      } else {
        if (this.status.deferredExpand) {
          if (!this.pendingExpand) {
            this.pendingExpand = true
            this.beforeExpand.emit(this.status)
          }
        } else {
          this.status.collapsed = false
          this.statusChange.emit(this.status)
        }
      }
    } else {
      this.status.collapsed = true
    }
  }

  contentExpanded() {
    this.afterExpand.emit(this.status)
  }

  statusForeground() {
    if (this.status.enabled) {
      return "#428bca"
    } else {
      return "#c5c5c5"
    }
  }

  statusBackground() {
    return "#FFFFFF"
  }

  statusIcon() {
    if (this.status.enabled) {
      return Constants.BUTTON_ICON.ENABLED
    } else {
      return Constants.BUTTON_ICON.DISABLED
    }
  }

  statusText() {
    if (this.status.enabled && this.status.fromEnv) {
      return this.i18n.t('admin.systemSettings.statusEnabledEnvironment')
    } else if (this.status.enabled && this.status.fromDefault) {
      return this.i18n.t('admin.systemSettings.statusEnabledDefault')
    } else if (this.status.enabled) {
      return this.i18n.t('admin.systemSettings.statusEnabled')
    } else if (this.status.fromEnv) {
      return this.i18n.t('admin.systemSettings.statusDisabledEnvironment')
    } else if (this.status.fromDefault) {
      return this.i18n.t('admin.systemSettings.statusDisabledDefault')
    } else {
      return this.i18n.t('admin.systemSettings.statusDisabled')
    }
  }
}
