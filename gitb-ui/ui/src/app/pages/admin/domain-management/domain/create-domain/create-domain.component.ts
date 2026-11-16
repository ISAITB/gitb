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

import {AfterViewInit, Component, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {Domain} from 'src/app/types/domain';
import {Constants} from '../../../../../common/constants';

@Component({
    selector: 'app-create-domain',
    templateUrl: './create-domain.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CreateDomainComponent extends BaseComponent implements OnInit, AfterViewInit {

  domain: Partial<Domain> = {
    tags: []
  }
  pending = false

  constructor(
    public readonly dataService: DataService,
    private readonly conformanceService: ConformanceService,
    private readonly popupService: PopupService,
    private readonly routingService: RoutingService
  ) { super() }

  ngOnInit(): void {
    this.routingService.domainsBreadcrumbs()
  }

  ngAfterViewInit(): void {
    this.dataService.focus('shortName')
  }

	saveDisabled() {
    return !this.textProvided(this.domain.sname) || !this.textProvided(this.domain.fname)
  }

	createDomain() {
		if (!this.saveDisabled()) {
      this.pending = true
      if (this.domain.tags && this.domain.tags.length > 0) {
        this.domain.tags[0].flag1 = this.domain.tagForCommunityAdmin
        this.domain.tags[0].flag2 = this.domain.tagForTestBedAdmin
      }
			this.conformanceService.createDomain(this.domain.sname!, this.domain.fname!, this.domain.description, this.domain.reportMetadata, this.dataService.serializeTags(this.domain.tags), this.dataService.dataTranslationsSupported ? this.domain.translations : undefined)
      .subscribe(() => {
        this.popupService.success(this.i18n.t('admin.domain.created'))
        void this.routingService.toDomains()
      }).add(() => {
        this.pending = false
      })
    }
  }

	cancel() {
    void this.routingService.toDomains()
  }

  protected readonly Constants = Constants;
}
