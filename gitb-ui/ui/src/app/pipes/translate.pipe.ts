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

import {Pipe, PipeTransform} from '@angular/core';
import {I18nParams, I18nService} from '../services/i18n.service';

/**
 * Translates a key, e.g. {{ 'common.button.save' | t }}. Message parameters are passed as an object after the pipe's
 * name (e.g. | t:{name: value}).
 *
 * The pipe is pure: it is evaluated again only when the key or the parameters change. This means that a view that is
 * already displayed does not reflect changes to the community labels (which are available to all messages) or to the
 * language until it is created again (e.g. upon navigation). Both change very rarely and a language change reloads
 * the application.
 */
@Pipe({
  name: 't',
  standalone: false
})
export class TranslatePipe implements PipeTransform {

  constructor(private readonly i18n: I18nService) {}

  transform(key: string|undefined|null, params?: I18nParams): string {
    if (key == undefined) {
      return ''
    }
    return this.i18n.t(key, params)
  }

}
