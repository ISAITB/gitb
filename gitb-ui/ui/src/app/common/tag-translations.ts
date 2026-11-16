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

import {Constants} from './constants';
import {DataTranslations} from '../types/data-translations';
import {TagData} from '../types/tag-data';

/**
 * The translations of the names and descriptions of the tags of a test case travel with the test case's translations
 * as the fields `tagName:<tag name>` and `tagDescription:<tag name>`. In the client each tag carries its own
 * translations (`name` and `description`).
 */
export class TagTranslations {

  /**
   * Move the tag fields of the translations of a test case to the tags that own them. The translations that remain
   * (those of the test case itself) are returned.
   */
  static attach(tags: TagData[]|undefined, translations: DataTranslations|undefined): DataTranslations {
    const remaining: DataTranslations = {}
    for (const field of Object.keys(translations ?? {})) {
      if (!field.startsWith(Constants.TAG_NAME_TRANSLATION_PREFIX) && !field.startsWith(Constants.TAG_DESCRIPTION_TRANSLATION_PREFIX)) {
        remaining[field] = translations![field]
      }
    }
    for (const tag of tags ?? []) {
      tag.translations = {
        name: translations?.[Constants.TAG_NAME_TRANSLATION_PREFIX + tag.name] ?? {},
        description: translations?.[Constants.TAG_DESCRIPTION_TRANSLATION_PREFIX + tag.name] ?? {}
      }
    }
    return remaining
  }

  /**
   * The translations of a test case to save: those of the test case itself and those of its tags. The fields of all
   * tags are included (empty if a tag has no translations) so that translations that were removed are cleared.
   */
  static collect(tags: TagData[]|undefined, translations: DataTranslations|undefined): DataTranslations {
    const result: DataTranslations = { ...(translations ?? {}) }
    for (const tag of tags ?? []) {
      result[Constants.TAG_NAME_TRANSLATION_PREFIX + tag.name] = tag.translations?.['name'] ?? {}
      result[Constants.TAG_DESCRIPTION_TRANSLATION_PREFIX + tag.name] = tag.translations?.['description'] ?? {}
    }
    return result
  }

}
