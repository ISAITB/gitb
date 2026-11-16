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

package managers.translations

import managers.translations.Translations.FieldTranslations

import models.automation.KeyValueRequired
import utils.JsonUtil

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import scala.util.Try

/**
 * Support for the translation of labels that are identified by a value (the labels of the allowed values of a property
 * or the names and descriptions of tags). The value is not a usable field name (it is unbounded, and the field name is
 * compared ignoring case and accents), so a translation is recorded under a field derived from the SHA-256 digest of
 * the value. Clients never see this field: they use the field `allowedValue:<value>` ("edit field") that is converted
 * to and from the recorded field here.
 */
object AllowedValueTranslations {

  /** The prefix of the fields used by clients to refer to the label of a value. */
  val EditPrefix = "allowedValue:"
  /** The prefix of the fields as recorded. */
  val StoredPrefix = "av."

  def isEditField(field: String): Boolean = field.startsWith(EditPrefix)

  def isStoredField(field: String): Boolean = field.startsWith(StoredPrefix)

  /** The field under which the label translations of a value are recorded. */
  def storedField(value: String): String = {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))
    StoredPrefix + digest.map(b => f"${b & 0xff}%02x").mkString
  }

  /** The edit field for a value. */
  def editField(value: String): String = EditPrefix + value

  /** Convert the edit fields of translations to the fields under which they are recorded (other fields stay as they are). */
  def toStored(translations: FieldTranslations): FieldTranslations = {
    translations.map { case (field, values) =>
      (if (isEditField(field)) storedField(field.substring(EditPrefix.length)) else field) -> values
    }
  }

  /**
   * Convert recorded translations to the form used by clients. The recorded fields of values that are not allowed
   * (any more) are dropped.
   */
  def toEditable(translations: FieldTranslations, allowedValues: Iterable[String]): FieldTranslations = {
    val fieldToValue = allowedValues.map(value => storedField(value) -> value).toMap
    translations.flatMap { case (field, values) =>
      if (isStoredField(field)) {
        fieldToValue.get(field).map(value => editField(value) -> values)
      } else {
        Some(field -> values)
      }
    }
  }

  /** The recorded label fields of values that are not among the allowed ones (to be removed). */
  def orphanedFields(recordedFields: Iterable[String], allowedValues: Iterable[String]): Set[String] = {
    val current = allowedValues.map(storedField).toSet
    recordedFields.filter(field => isStoredField(field) && !current.contains(field)).toSet
  }

  /** The allowed values of a property as recorded (a JSON array of value and label). */
  def parseAllowedValues(json: Option[String]): List[KeyValueRequired] = {
    json.filter(_.trim.nonEmpty).flatMap(content => Try(JsonUtil.parseJsAllowedPropertyValues(content)).toOption).getOrElse(List.empty)
  }

  /**
   * The allowed values of a property (as recorded) with their labels replaced by the given translations (a map from the
   * recorded field to the label).
   */
  def translateAllowedValues(json: Option[String], labelsByField: Map[String, String]): Option[String] = {
    if (labelsByField.isEmpty) {
      json
    } else {
      json.filter(_.trim.nonEmpty).map { content =>
        val values = JsonUtil.parseJsAllowedPropertyValues(content).map { entry =>
          KeyValueRequired(entry.key, labelsByField.getOrElse(storedField(entry.key), entry.value))
        }
        JsonUtil.jsAllowedPropertyValues(values).toString()
      }.orElse(json)
    }
  }

}
