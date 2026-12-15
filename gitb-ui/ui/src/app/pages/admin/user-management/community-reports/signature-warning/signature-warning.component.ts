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

import {ChangeDetectionStrategy, Component, inject, Input, OnInit} from '@angular/core';
import {Constants} from 'src/app/common/constants';
import {CommunityKeystoreStatusService} from 'src/app/services/community-keystore-status.service';
import {CommunityReportsComponent} from '../community-reports.component';

/**
 * Warns, in the settings of a report that can be signed, that signatures will not be included as no signing certificate
 * is configured for the community, and links to the settings to do so. It is based on the saved settings of the report.
 */
@Component({
    selector: 'app-signature-warning',
    templateUrl: './signature-warning.component.html',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SignatureWarningComponent implements OnInit {

  /** Whether signing is enabled in the saved settings of the report. */
  @Input() signing = false
  @Input() communityId!: number

  protected readonly status = inject(CommunityKeystoreStatusService)
  private readonly reports = inject(CommunityReportsComponent)

  ngOnInit(): void {
    this.status.ensureLoaded(this.communityId)
  }

  visible(): boolean {
    return this.signing &&this.status.exists(this.communityId) === false
  }

  open(event: Event) {
    event.preventDefault()
    this.reports.entrySelected(Constants.COMMUNITY_REPORT_ENTRY.DIGITAL_SIGNATURES)
  }

}
