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

import {Directive, EmbeddedViewRef, Input, OnChanges, OnDestroy, SimpleChanges, TemplateRef, ViewContainerRef} from '@angular/core';

/**
 * Renders the content of a settings entry (a template). While the entry is not the selected one its view stays alive (so
 * that the state of its controls is preserved) but is detached from change detection: otherwise every event in the
 * selected entry would also check all the entries visited before, which made simple interactions sluggish.
 */
@Directive({
  selector: '[appSettingsPaneOutlet]',
  standalone: false
})
export class SettingsPaneOutletDirective implements OnChanges, OnDestroy {

  @Input('appSettingsPaneOutlet') template: TemplateRef<unknown>|null = null
  @Input('appSettingsPaneOutletActive') active = true

  private view?: EmbeddedViewRef<unknown>

  constructor(private readonly container: ViewContainerRef) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['template']) {
      this.view?.destroy()
      this.view = this.template ? this.container.createEmbeddedView(this.template) : undefined
    }
    if (this.view) {
      if (this.active) {
        this.view.reattach()
      } else {
        this.view.detach()
      }
    }
  }

  ngOnDestroy(): void {
    this.view?.destroy()
  }

}
