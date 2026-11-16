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

import {Injectable} from '@angular/core';
import {NgbDatepickerI18n, NgbDateStruct} from '@ng-bootstrap/ng-bootstrap';
import {currentLanguage} from './i18n.service';

/**
 * Presents the month and weekday names of the date pickers in the current language of the application (rather than
 * the fixed locale of the application build).
 */
@Injectable()
export class CustomDatepickerI18n extends NgbDatepickerI18n {

  private language = ''
  private weekdayFormats = new Map<string, Intl.DateTimeFormat>()
  private monthFormats = new Map<string, Intl.DateTimeFormat>()

  private formatter(cache: Map<string, Intl.DateTimeFormat>, options: Intl.DateTimeFormatOptions): Intl.DateTimeFormat {
    const language = currentLanguage()
    if (language != this.language) {
      this.language = language
      this.weekdayFormats.clear()
      this.monthFormats.clear()
    }
    const key = JSON.stringify(options)
    let format = cache.get(key)
    if (!format) {
      format = new Intl.DateTimeFormat(language, {...options, timeZone: 'UTC'})
      cache.set(key, format)
    }
    return format
  }

  getWeekdayLabel(weekday: number, width: Exclude<Intl.DateTimeFormatOptions['weekday'], undefined> = 'short'): string {
    // 2 January 2017 is a Monday (weekday 1).
    return this.formatter(this.weekdayFormats, {weekday: width}).format(new Date(Date.UTC(2017, 0, 1 + weekday)))
  }

  getMonthShortName(month: number): string {
    return this.formatter(this.monthFormats, {month: 'short'}).format(new Date(Date.UTC(2017, month - 1, 1)))
  }

  getMonthFullName(month: number): string {
    return this.formatter(this.monthFormats, {month: 'long'}).format(new Date(Date.UTC(2017, month - 1, 1)))
  }

  getDayAriaLabel(date: NgbDateStruct): string {
    return this.formatter(this.monthFormats, {dateStyle: 'full'}).format(new Date(Date.UTC(date.year, date.month - 1, date.day)))
  }

}
