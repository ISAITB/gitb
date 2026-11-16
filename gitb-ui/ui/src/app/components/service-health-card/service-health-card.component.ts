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

import {Component, EventEmitter, Input, Output, ChangeDetectionStrategy, inject} from '@angular/core';
import {HealthCardInfo} from '../../types/health-card-info';
import {HealthStatus} from '../../types/health-status';
import {ServiceHealthCardComponentApi} from './service-health-card-component-api';
import {map, Subject} from 'rxjs';
import {ServiceHealthModalComponent} from '../../modals/service-health-modal/service-health-modal.component';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Constants} from '../../common/constants';
import {I18nService} from '../../services/i18n.service';

@Component({
  selector: 'app-service-health-card',
  standalone: false,
  templateUrl: './service-health-card.component.html',
  changeDetection: ChangeDetectionStrategy.Eager,
  styleUrl: './service-health-card.component.less'
})
export class ServiceHealthCardComponent implements ServiceHealthCardComponentApi {

  @Input() info!: HealthCardInfo
  @Output() updated = new EventEmitter<void>();

  private readonly i18n = inject(I18nService)

  hovering = false

  constructor(private readonly modalService: NgbModal) {
  }

  showDetails() {
    if (this.info.info != undefined) {
      const modal = this.modalService.open(ServiceHealthModalComponent, { size: 'lg' });
      const modalInstance = modal.componentInstance as ServiceHealthModalComponent;
      modalInstance.serviceInfo = this.info
      modalInstance.updated = new EventEmitter<void>();
      modalInstance.updated.subscribe(() => {
        this.updated.emit()
      })
    }
  }

  checkStatus() {
    if (this.info.info) {
      // Replaced rather than modified: a details modal may be displaying the current result.
      this.info.info = { ...this.info.info, status: HealthStatus.PENDING }
    }
    const finished$ = new Subject<void>();
    this.info.checkFunction().pipe(
      map((result) => {
        this.info.info = result;
      })
    ).subscribe({
      next: () => finished$.next(),
      error: (error) => finished$.error(error),
      complete: () => finished$.complete()
    }).add(() => {
      if (this.info.info == undefined) {
        this.info.info = {
          status: HealthStatus.UNABLE,
          summary: this.i18n.t('health.dashboard.unableToCheck'),
          details: this.i18n.t('health.dashboard.unableToCheckDetails')
        }
      }
    })
    return finished$.asObservable()
  }

  protected readonly HealthStatus = HealthStatus;
  protected readonly Constants = Constants;
}
