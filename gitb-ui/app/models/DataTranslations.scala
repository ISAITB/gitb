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

package models

/**
 * The translation of a text entered by users (stored with its entity in the default language) in another language.
 *
 * @param id         The ID of the record.
 * @param entityType The type of entity the translated field belongs to.
 * @param entityId   The identifier of the entity (as text, as this is not always numeric).
 * @param fieldName  The translated field of the entity.
 * @param language   The language of the translation.
 * @param value      The translated text.
 */
case class DataTranslations(id: Long, entityType: String, entityId: String, fieldName: String, language: String, value: String)
