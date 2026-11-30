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

import {Component, EventEmitter, Output, ChangeDetectionStrategy} from '@angular/core';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-html',
    templateUrl: './html.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class HtmlComponent {

  headerText?: string
  html: string = ''
  showDownload = false
  downloadPending = false
  @Output() download = new EventEmitter<void>()
  showViewOriginal = false
  @Output() viewOriginal = new EventEmitter<void>()

  constructor(
    public readonly modalRef: NgbActiveModal
  ) { }

  close() {
    this.modalRef.dismiss()
  }

  protected readonly Constants = Constants;
}
