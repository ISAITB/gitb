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

import {ChangeDetectionStrategy, Component, ContentChildren, DoCheck, Directive, Input, QueryList, TemplateRef} from '@angular/core';
import {I18nParams, I18nService, RichPart} from '../../services/i18n.service';

/**
 * Marks a template as the rendering of a rich text tag of a translated message (see TRichComponent).
 */
@Directive({
  selector: 'ng-template[tTag]',
  standalone: false
})
export class TTagDirective {

  @Input('tTag') name!: string

  constructor(public readonly template: TemplateRef<{ $implicit: string }>) {}

}

/**
 * Renders a translated message that embeds elements that cannot be part of an HTML text (e.g. a link with bindings).
 * The message marks the text to be rendered by an element with a tag, and the template provides the element:
 *
 *   ui_en:    organisation.conformanceStatements.noSystemsCreate=No {systemsLower} defined. You must
 *             <create>create a {systemLower}</create> before defining its conformance statements.
 *   template: <app-t-rich key="organisation.conformanceStatements.noSystemsCreate">
 *               <ng-template tTag="create" let-text><a [navTarget]="target">{{ text }}</a></ng-template>
 *             </app-t-rich>
 *
 * Tags cannot be nested. Translators can freely reorder the text and the tags. Messages that only contain simple
 * markup without bindings should instead be .html keys bound with [innerHTML].
 */
@Component({
  selector: 'app-t-rich',
  // Intentionally without whitespace between the parts, so that the message is rendered exactly as translated.
  template: `@for (part of parts; track $index) {@if (part.tag === undefined || !template(part.tag)) {{{ part.text }}} @else {<ng-container [ngTemplateOutlet]="template(part.tag)!" [ngTemplateOutletContext]="{ $implicit: part.text }"></ng-container>}}`,
  changeDetection: ChangeDetectionStrategy.Eager,
  standalone: false
})
export class TRichComponent implements DoCheck {

  @Input() key!: string
  @Input() params?: I18nParams
  @ContentChildren(TTagDirective) tags?: QueryList<TTagDirective>

  parts: RichPart[] = []
  private lastKey?: string
  private lastParams?: I18nParams
  private lastVersion = -1

  constructor(private readonly i18n: I18nService) {}

  ngDoCheck() {
    if (this.key !== this.lastKey || this.i18n.version !== this.lastVersion || !I18nService.sameParams(this.lastParams, this.params)) {
      this.parts = this.i18n.tRich(this.key, this.params)
      this.lastKey = this.key
      this.lastParams = this.params ? {...this.params} : undefined
      this.lastVersion = this.i18n.version
    }
  }

  template(tag: string): TemplateRef<{ $implicit: string }>|undefined {
    return this.tags?.find(t => t.name === tag)?.template
  }

}
