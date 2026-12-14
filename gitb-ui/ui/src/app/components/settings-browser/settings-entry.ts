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

/**
 * A group of entries in the list of a settings browser.
 */
export interface SettingsGroup {

  id: string
  /** The (translated) title of the group, displayed in capitals. */
  title: string

}

/**
 * The source of an entry's current value, presented as a pill next to its title.
 */
export interface SettingsEntrySource {

  /** The current value comes from an environment variable. */
  fromEnv?: boolean

}

/**
 * An entry (a setting or a data screen) of a settings browser. Its content is provided as a template with the
 * appSettingsEntry directive (matched by id).
 */
export interface SettingsEntry {

  id: string
  /** The id of the group the entry belongs to. */
  group: string
  /** The (translated) title. */
  title: string
  /** The (translated) description. */
  description?: string
  /** The source of the current value (read every time it is displayed, so the referenced object can be updated). */
  source?: SettingsEntrySource
  /** Whether the content can be displayed (false while it is being loaded). Content is displayed if not set. */
  ready?: () => boolean
  /** Additional (translated) texts the search matches, typically the labels of the entry's fields. */
  searchTexts?: string[]

}
