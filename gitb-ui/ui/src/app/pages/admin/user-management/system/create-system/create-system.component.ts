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
import {ActivatedRoute} from '@angular/router';
import {OptionalCustomPropertyFormData} from 'src/app/components/optional-custom-property-form/optional-custom-property-form-data.type';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {RoutingService} from 'src/app/services/routing.service';
import {SystemService} from 'src/app/services/system.service';
import {SystemFormData} from '../system-form/system-form-data';
import {Constants} from 'src/app/common/constants';
import {CommunityService} from 'src/app/services/community.service';
import {UsageTipService} from 'src/app/services/usage-tip.service';
import {forkJoin} from 'rxjs';

@Component({
    selector: 'app-create-system',
    templateUrl: './create-system.component.html',
    styles: [],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class CreateSystemComponent extends BaseComponent implements OnInit, AfterViewInit {

  organisationId!: number
  communityId!: number
  fromCommunityManagement!: boolean
  system: Partial<SystemFormData> = {}
  propertyData: OptionalCustomPropertyFormData = {
    properties: [],
    edit: false,
    propertyType: 'system'
  }
  savePending = false
  loaded = false

  constructor(
    public readonly dataService: DataService,
    private readonly systemService: SystemService,
    private readonly route: ActivatedRoute,
    private readonly popupService: PopupService,
    private readonly routingService: RoutingService,
    private readonly communityService: CommunityService,
    private readonly usageTipService: UsageTipService
  ) { super() }

  ngOnInit(): void {
    this.fromCommunityManagement = this.route.snapshot.paramMap.has(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID)
    if (this.fromCommunityManagement) {
      this.organisationId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.ORGANISATION_ID))
      this.communityId = Number(this.route.snapshot.paramMap.get(Constants.NAVIGATION_PATH_PARAM.COMMUNITY_ID))
      this.routingService.organisationChildBreadcrumbs(this.communityId, this.organisationId)
    } else {
      this.organisationId = this.dataService.vendor!.id
      this.communityId = this.dataService.community!.id
      this.routingService.ownOrganisationBreadcrumbs()
    }
    const onlyPublicProperties = !this.dataService.isSystemAdmin && !this.dataService.isCommunityAdmin
    const properties$ = this.communityService.getSystemParameters(this.communityId, false, onlyPublicProperties)
    const documentation$ = this.communityService.getPropertyDocumentation(this.communityId, 'system')
    forkJoin([properties$, documentation$]).subscribe((data) => {
      this.propertyData.properties = data[0]
      this.propertyData.documentation = data[1].system
    }).add(() => {
      this.loaded = true
    })
  }

  ngAfterViewInit() {
    if (this.dataService.isSystemAdmin && this.dataService.vendor?.id === this.organisationId) {
      this.usageTipService.showUsageTip(Constants.USAGE_TIP.TEST_BED_ADMIN_CREATE_SYSTEM)
    }
  }

  saveEnabled() {
    return !this.savePending && this.loaded && this.textProvided(this.system.sname) && this.textProvided(this.system.fname)
  }

  create() {
    if (this.saveEnabled()) {
      this.savePending = true
      // Entered property values are only considered if they are not copied from another system.
      const propertiesEdited = this.propertyData.edit && this.system.copyOptions?.systemProperties !== true
      this.systemService.registerSystemWithOrganisation(this.system.sname!, this.system.fname!, this.system.description, this.system.version, this.organisationId, this.system.otherSystems, propertiesEdited,this.propertyData.properties, this.system.copyOptions!)
      .subscribe(() => {
        this.cancel()
        this.popupService.success(this.i18n.t('admin.systems.created'))
      }).add(() => {
        this.savePending = false
      })
    }
  }

  cancel() {
    if (this.fromCommunityManagement) {
      void this.routingService.toOrganisationDetails(this.communityId, this.organisationId, Constants.TAB.ORGANISATION.SYSTEMS)
    } else {
      void this.routingService.toOwnOrganisationDetails(Constants.TAB.ORGANISATION.SYSTEMS)
    }
  }

}
