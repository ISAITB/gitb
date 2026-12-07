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

package managers.export

import managers.DataTranslationRegistry
import managers.translations.Translations.FieldTranslations
import org.slf4j.LoggerFactory

import scala.jdk.CollectionConverters._

/**
 * Conversion of the translations of user-entered data (field to language to text) to and from the `dataTranslations`
 * element of the export XML.
 */
object ExportTranslations {

  private val logger = LoggerFactory.getLogger(ExportTranslations.getClass)

  /**
   * The XML element for the translations of an entity.
   *
   * @return None if there are no (non-blank) translations to export.
   */
  def toXml(translations: FieldTranslations): Option[com.gitb.xml.export.DataTranslations] = {
    val fields = translations.toList.sortBy(_._1).flatMap { case (fieldName, values) =>
      val texts = values.toList.filter(_._2.trim.nonEmpty).sortBy(_._1)
      if (texts.isEmpty) {
        None
      } else {
        val field = new com.gitb.xml.export.DataTranslationField
        field.setName(fieldName)
        texts.foreach { case (language, text) =>
          val translation = new com.gitb.xml.export.FieldTranslation
          translation.setLanguage(language)
          translation.setValue(text)
          field.getTranslation.add(translation)
        }
        Some(field)
      }
    }
    if (fields.isEmpty) {
      None
    } else {
      val element = new com.gitb.xml.export.DataTranslations
      fields.foreach(element.getField.add)
      Some(element)
    }
  }

  /**
   * The translations of an entity (field to language to text) read from the XML element. Fields and languages that are
   * not valid for the entity type are skipped (never failing the import), and texts are sanitised according to the
   * kind of field.
   *
   * @param element The XML element (null if the entity has none).
   * @return The translations to record, empty if the entity has none.
   */
  def fromXml(entityType: String, element: com.gitb.xml.export.DataTranslations): FieldTranslations = {
    if (element == null) {
      Map.empty
    } else {
      element.getField.asScala.toList.flatMap { field =>
        val values = field.getTranslation.asScala
          .map(translation => Option(translation.getLanguage).map(_.trim.toLowerCase).getOrElse("") -> Option(translation.getValue).getOrElse(""))
          .filter(_._2.trim.nonEmpty)
          .toMap
        if (values.isEmpty) {
          None
        } else {
          DataTranslationRegistry.prepare(entityType, Map(field.getName -> values)) match {
            case Right(prepared) => Some(prepared.toList)
            case Left(error) =>
              logger.warn("Skipping the translations of field [{}] of a [{}] in the imported archive ({})", field.getName, entityType, error)
              None
          }
        }
      }.flatten.toMap
    }
  }

}
