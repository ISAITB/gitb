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

import {ChangeDetectionStrategy, Component, Input} from '@angular/core';
import {TestSetupCopyOptions} from '../../types/test-setup-copy-options';

/** The checkboxes to select the parts of an organisation's or system's test setup to copy. */
@Component({
  selector: 'app-test-setup-copy-options',
  standalone: false,
  templateUrl: './test-setup-copy-options.component.html',
  changeDetection: ChangeDetectionStrategy.Eager
})
export class TestSetupCopyOptionsComponent {

  @Input() options!: TestSetupCopyOptions
  @Input() forOrganisation = false
  /** Whether the target is being created, in which case it has nothing that a copy would replace. */
  @Input() creating = false

  optionChanged() {
    // Options that are no longer displayed must not remain selected.
    if (this.forOrganisation && !this.options.systems) {
      this.options.systemProperties = false
      this.options.statements = false
    }
    if (!this.options.statements) {
      this.options.statementConfigurations = false
    }
  }

}
