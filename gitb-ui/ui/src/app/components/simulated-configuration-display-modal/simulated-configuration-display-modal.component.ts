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

import {inject, Component, Input, OnInit, ChangeDetectionStrategy} from '@angular/core';
import {DataService} from 'src/app/services/data.service';
import {SUTConfiguration} from 'src/app/types/sutconfiguration';
import {AnyContent} from 'src/app/components/diagram/any-content';
import {ActorInfo} from '../diagram/actor-info';
import {Constants} from '../../common/constants';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';
import {I18nService} from 'src/app/services/i18n.service';

@Component({
    selector: 'app-simulated-configuration-display-modal',
    templateUrl: './simulated-configuration-display-modal.component.html',
    styleUrls: ['./simulated-configuration-display-modal.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class SimulatedConfigurationDisplayModalComponent implements OnInit {
  private readonly i18n = inject(I18nService)

  @Input() configurations!: SUTConfiguration[]
  @Input() actorInfo!: ActorInfo[]

  items: AnyContent[] = []

  constructor(
    private readonly dataService: DataService,
    private readonly modalRef: NgbActiveModal
  ) { }

  ngOnInit(): void {
    for (let config of this.configurations) {
      this.items.push(this.configToAnyContent(config))
    }
  }

  private configToAnyContent(config: SUTConfiguration) {
    const actorContent: AnyContent = {name: this.i18n.t('testExecution.configurationsFor', {name: this.getActorName(config.actor)})}
    actorContent.item = []
    for (let configActor of config.configs) {
      const configActorContent: AnyContent = {name: this.getActorName(configActor.actor)}
      configActorContent.item = []
      for (let parameter of configActor.config) {
        const parameterContent: AnyContent = {
          name: parameter.name,
          valueToUse: parameter.value
        }
        if (this.dataService.isDataURL(parameter.value)) {
          parameterContent.embeddingMethod = "BASE64"
        } else {
          parameterContent.embeddingMethod = "STRING"
        }
        configActorContent.item.push(parameterContent)
      }
      actorContent.item.push(configActorContent)
    }
    return actorContent
  }

  getActorName(actorId: string) {
    let actorName = actorId
    for (let info of this.actorInfo) {
      if (actorId == info.id) {
        if (info.name != undefined) {
          actorName = info.name
        } else {
          actorName = info.id
        }
        break
      }
    }
    return actorName
  }

  close() {
    this.modalRef.dismiss()
  }

  protected readonly Constants = Constants;
}
