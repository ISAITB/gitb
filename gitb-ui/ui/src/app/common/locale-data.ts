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

import {registerLocaleData} from '@angular/common';

/**
 * Loaders of Angular's locale data (used by date formatting) for the built-in languages. These are loaded lazily, so
 * that only the data of the language in use is downloaded. English is always available.
 */
const LOADERS: Record<string, () => Promise<any>> = {
  bg: () => import('@angular/common/locales/bg'),
  cs: () => import('@angular/common/locales/cs'),
  da: () => import('@angular/common/locales/da'),
  de: () => import('@angular/common/locales/de'),
  el: () => import('@angular/common/locales/el'),
  es: () => import('@angular/common/locales/es'),
  et: () => import('@angular/common/locales/et'),
  fi: () => import('@angular/common/locales/fi'),
  fr: () => import('@angular/common/locales/fr'),
  ga: () => import('@angular/common/locales/ga'),
  hr: () => import('@angular/common/locales/hr'),
  hu: () => import('@angular/common/locales/hu'),
  it: () => import('@angular/common/locales/it'),
  lt: () => import('@angular/common/locales/lt'),
  lv: () => import('@angular/common/locales/lv'),
  mt: () => import('@angular/common/locales/mt'),
  nl: () => import('@angular/common/locales/nl'),
  pl: () => import('@angular/common/locales/pl'),
  pt: () => import('@angular/common/locales/pt'),
  ro: () => import('@angular/common/locales/ro'),
  sk: () => import('@angular/common/locales/sk'),
  sl: () => import('@angular/common/locales/sl'),
  sv: () => import('@angular/common/locales/sv')
}

const registered = new Set<string>(['en'])

/**
 * Load the locale data of a language. Languages without locale data (e.g. languages added by administrators) use English.
 */
export async function loadLocaleData(language: string): Promise<void> {
  const loader = LOADERS[language]
  if (loader && !registered.has(language)) {
    try {
      const data = await loader()
      registerLocaleData(data.default, language)
      registered.add(language)
    } catch (error) {
      console.error(`Unable to load the locale data of language [${language}]`, error)
    }
  }
}

/**
 * The locale to use for formatting (dates, numbers) in the given language: the language itself if its locale data is
 * available, otherwise English.
 */
export function formatLocale(language: string): string {
  return registered.has(language) ? language : 'en'
}
