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

import {Directive, HostListener, inject} from '@angular/core';
import {NgbTooltip} from '@ng-bootstrap/ng-bootstrap';
import {Constants} from '../common/constants';

/**
 * The single place that defines how tooltips of buttons and other (icon) controls are displayed. Usage:
 *
 *   <button type="button" class="btn btn-secondary" [appButtonTooltip]="'common.button.open' | t">...</button>
 *
 * This applies the common configuration (style, container, display delay and hover triggers). The placement and tooltip
 * class can still be overridden by setting the respective inputs (e.g. placement="left").
 *
 * Clicking the control dismisses its tooltip if displayed, and cancels it if its display is still pending (i.e. the
 * delay has not yet elapsed). The tooltip remains suppressed until the pointer leaves the control.
 */
@Directive({
  selector: '[appButtonTooltip]',
  standalone: true,
  hostDirectives: [{
    directive: NgbTooltip,
    inputs: ['ngbTooltip: appButtonTooltip', 'placement', 'tooltipClass', 'container', 'tooltipContext']
  }]
})
export class ButtonTooltipDirective {

  private readonly tooltip = inject(NgbTooltip)

  constructor() {
    // Host directives are created before this directive and before their inputs are set, so explicit inputs take precedence.
    this.tooltip.tooltipClass = 'shortTooltip'
    this.tooltip.container = 'body'
    this.tooltip.openDelay = Constants.TOOLTIP_DELAY
    this.tooltip.triggers = 'mouseover:mouseout'
  }

  // The mouse down is included as it precedes both a click and the start of a drag (e.g. of a drag handle).
  @HostListener('mousedown')
  @HostListener('click')
  protected onActivation() {
    // A pending (delayed) open checks this flag when it fires, so it is cancelled.
    this.tooltip.disableTooltip = true
    this.tooltip.close(false)
  }

  @HostListener('mouseenter')
  @HostListener('mouseleave')
  protected onPointerBoundary() {
    this.tooltip.disableTooltip = false
  }

}
