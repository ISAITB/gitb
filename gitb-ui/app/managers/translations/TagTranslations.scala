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

import models.TestCaseTag
import utils.JsonUtil

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import scala.util.Try

/**
 * The translation of the names and descriptions of the tags of a test case. A tag is identified by its name, so (as for
 * the labels of allowed values, see `AllowedValueTranslations`) a translation is recorded under a field derived from the
 * SHA-256 digest of the tag name: `tn.<digest>` for its name and `td.<digest>` for its description. Clients use the
 * edit fields `tagName:<name>` and `tagDescription:<name>`.
 */
object TagTranslations {

  val NameEditPrefix = "tagName:"
  val DescriptionEditPrefix = "tagDescription:"
  val NameStoredPrefix = "tn."
  val DescriptionStoredPrefix = "td."

  private def digest(value: String): String = {
    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)).map(b => f"${b & 0xff}%02x").mkString
  }

  def storedNameField(tagName: String): String = NameStoredPrefix + digest(tagName)

  def storedDescriptionField(tagName: String): String = DescriptionStoredPrefix + digest(tagName)

  def isEditField(field: String): Boolean = field.startsWith(NameEditPrefix) || field.startsWith(DescriptionEditPrefix)

  def isStoredField(field: String): Boolean = field.startsWith(NameStoredPrefix) || field.startsWith(DescriptionStoredPrefix)

  /** Convert the edit fields of translations to the fields under which they are recorded (other fields stay as they are). */
  def toStored(translations: FieldTranslations): FieldTranslations = {
    translations.map { case (field, values) =>
      val stored = if (field.startsWith(NameEditPrefix)) {
        storedNameField(field.substring(NameEditPrefix.length))
      } else if (field.startsWith(DescriptionEditPrefix)) {
        storedDescriptionField(field.substring(DescriptionEditPrefix.length))
      } else {
        field
      }
      stored -> values
    }
  }

  /** Convert recorded translations to the form used by clients, dropping those of tags that are not among the given ones. */
  def toEditable(translations: FieldTranslations, tags: Iterable[TestCaseTag]): FieldTranslations = {
    val fieldToEdit = tags.flatMap { tag =>
      List(storedNameField(tag.name) -> (NameEditPrefix + tag.name), storedDescriptionField(tag.name) -> (DescriptionEditPrefix + tag.name))
    }.toMap
    translations.flatMap { case (field, values) =>
      if (isStoredField(field)) fieldToEdit.get(field).map(_ -> values) else Some(field -> values)
    }
  }

  /** The tags as recorded (a JSON array). */
  def parseTags(json: Option[String]): List[TestCaseTag] = {
    json.filter(_.trim.nonEmpty).flatMap(content => Try(JsonUtil.parseJsTags(content)).toOption).getOrElse(List.empty)
  }

  /** The recorded fields to look up for the given tags. */
  def fieldsFor(tags: Iterable[TestCaseTag]): List[String] = {
    tags.flatMap(tag => List(storedNameField(tag.name), storedDescriptionField(tag.name))).toList
  }

  /**
   * The tags (as recorded) with their names and descriptions replaced by the given translations (a map from the recorded
   * field to the text).
   */
  def translateTags(json: Option[String], translations: Map[String, String]): Option[String] = {
    if (translations.isEmpty) {
      json
    } else {
      val tags = parseTags(json)
      if (tags.isEmpty) {
        json
      } else {
        Some(JsonUtil.jsTags(tags.map { tag =>
          tag.copy(
            name = translations.getOrElse(storedNameField(tag.name), tag.name),
            description = translations.get(storedDescriptionField(tag.name)).orElse(tag.description)
          )
        }).toString())
      }
    }
  }

}
