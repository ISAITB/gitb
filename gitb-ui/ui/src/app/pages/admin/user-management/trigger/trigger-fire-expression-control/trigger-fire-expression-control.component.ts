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

import {Component, EventEmitter, inject, Input, OnInit, Output, ChangeDetectionStrategy} from '@angular/core';
import {I18nService} from '../../../../../services/i18n.service';
import {TriggerFireExpression} from '../../../../../types/trigger-fire-expression';
import {DataService} from '../../../../../services/data.service';
import {Constants} from '../../../../../common/constants';

@Component({
    selector: 'app-trigger-fire-expression-control',
    templateUrl: './trigger-fire-expression-control.component.html',
    styleUrl: './trigger-fire-expression-control.component.less',
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class TriggerFireExpressionControlComponent implements OnInit {

  private readonly i18n = inject(I18nService)

  @Input() fireExpression!: TriggerFireExpression;
  @Input() updateEmitter!: EventEmitter<void>;
  @Input() expressionTypes!: number[]
  @Input() first: boolean = false
  @Output() edit = new EventEmitter<TriggerFireExpression>();
  @Output() delete = new EventEmitter<TriggerFireExpression>();
  expressionDescription!: string

  constructor(private readonly dataService: DataService) {
  }

  ngOnInit(): void {
    this.updateDescription()
    this.updateEmitter.subscribe(() => {
      this.updateDescription()
    })
  }

  private updateDescription(): void {
    this.expressionDescription = this.i18n.t(this.fireExpression.notMatch ? 'admin.triggers.expressionNotMatching' : 'admin.triggers.expressionMatching', {expressionType: this.dataService.triggerExpressionTypeLabel(this.fireExpression.expressionType)})
  }

  doEdit() {
    this.edit.emit(this.fireExpression)
  }

  doDelete() {
    this.delete.emit(this.fireExpression)
  }

  protected readonly Constants = Constants;
}
