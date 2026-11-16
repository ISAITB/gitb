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

package managers

import managers.DataTranslationManager.{FieldMessage, FieldTitle, EntityConformanceCertificate, EntitySnapshotConformanceCertificate, EntityConformanceOverviewCertificate, EntityConformanceOverviewCertificateMessage, EntitySnapshotConformanceOverviewCertificateMessage, FieldLabel, EntityCommunity, EntityConformanceSnapshot, EntityCustomContent, EntityOrganisationTemplate, EntityTestFlag, FieldContent, FieldLatestStatusLabel, FieldPublicLabel, FieldPublicName, FieldSelfRegTokenHelpText, FieldTemplateName, EntityActor, EntityDomain, EntityEndpointParameter, EntityOrganisationParameter, EntitySystemParameter, FieldOrganisationPropertyDocumentation, FieldSystemPropertyDocumentation, EntityLanguage, EntitySnapshotActor, EntitySnapshotDomain, EntitySnapshotSpecification, EntitySnapshotSpecificationGroup, EntitySnapshotTestCase, EntitySnapshotTestSuite, EntitySpecification, EntitySpecificationGroup, EntityTestCase, EntityTestSuite, EntityWelcomePage, FieldDescription, FieldDocumentation, FieldFullName, FieldName, FieldPropertyDocumentation, FieldShortName, FieldSpecDescription, FieldWelcomeMessage}
import managers.DataTranslationManager.{EntitySnapshotTestCaseGroup, EntityTestCaseGroup}
import managers.translations.Translations.FieldTranslations
import managers.translations.{AllowedValueTranslations, TagTranslations, TranslationValidator}
import models.WelcomeTexts
import utils.HtmlUtil

/**
 * The entities and fields for which translations can be recorded. Translations are always validated against this
 * description before they are recorded.
 */
object DataTranslationRegistry {

  sealed trait Kind
  /** A text on a single line. */
  case object Plain extends Kind
  /** A text that can span several lines. */
  case object Multiline extends Kind
  /** HTML (sanitised before it is recorded). */
  case object Rich extends Kind
  /** HTML limited to the minimal editor content (sanitised before it is recorded). */
  case object RichMinimal extends Kind
  /** HTML for PDF reports (sanitised before it is recorded). */
  case object RichPdf extends Kind

  case class Field(kind: Kind, maxLength: Int)

  private val actorFields: Map[String, Field] = Map(
    FieldName -> Field(Plain, 254),
    FieldDescription -> Field(Multiline, 10000),
    FieldDocumentation -> Field(Rich, 100000),
    FieldPropertyDocumentation -> Field(RichMinimal, 100000)
  )

  private val endpointParameterFields: Map[String, Field] = Map(
    FieldName -> Field(Plain, 254),
    FieldDescription -> Field(Multiline, 10000)
  )

  /** The entity types whose translations include the labels of values (fields `allowedValue:<value>`, Plain 254). */
  private val allowedValueEntities: Set[String] = Set(EntityEndpointParameter, EntityOrganisationParameter, EntitySystemParameter)

  private val testSuiteFields: Map[String, Field] = Map(
    FieldName -> Field(Plain, 254),
    FieldDescription -> Field(Multiline, 10000),
    FieldDocumentation -> Field(Rich, 100000),
    FieldSpecDescription -> Field(Multiline, 10000)
  )

  private val testCaseGroupFields: Map[String, Field] = Map(
    FieldName -> Field(Plain, 254),
    FieldDescription -> Field(Multiline, 10000)
  )

  /** The entity types whose translations include the names and descriptions of tags (fields `tagName:<name>` and `tagDescription:<name>`). */
  private val tagEntities: Set[String] = Set(EntityTestCase)

  private def specificationGroupFields: Map[String, Field] =
    Map(FieldShortName -> Field(Plain, 254), FieldFullName -> Field(Plain, 254), FieldDescription -> Field(Multiline, 10000))

  private def specificationFields: Map[String, Field] =
    specificationGroupFields + (FieldDocumentation -> Field(Rich, 100000))

  private val entities: Map[String, Map[String, Field]] = Map(
    EntityLanguage -> Map(FieldName -> Field(Plain, 100)),
    EntityDomain -> Map(FieldShortName -> Field(Plain, 254), FieldFullName -> Field(Plain, 254), FieldDescription -> Field(Multiline, 10000)),
    EntitySnapshotDomain -> Map(FieldShortName -> Field(Plain, 254), FieldFullName -> Field(Plain, 254), FieldDescription -> Field(Multiline, 10000)),
    EntitySpecificationGroup -> specificationGroupFields,
    EntitySnapshotSpecificationGroup -> specificationGroupFields,
    EntitySpecification -> specificationFields,
    EntitySnapshotSpecification -> specificationFields,
    EntityActor -> actorFields,
    EntitySnapshotActor -> actorFields,
    EntityEndpointParameter -> endpointParameterFields,
    EntityOrganisationParameter -> endpointParameterFields,
    EntitySystemParameter -> endpointParameterFields,
    EntityTestSuite -> testSuiteFields,
    EntitySnapshotTestSuite -> testSuiteFields,
    EntityTestCase -> testSuiteFields,
    EntitySnapshotTestCase -> testSuiteFields,
    EntityTestCaseGroup -> testCaseGroupFields,
    EntitySnapshotTestCaseGroup -> testCaseGroupFields,
    EntityCommunity -> Map(
      FieldShortName -> Field(Plain, 254),
      FieldFullName -> Field(Plain, 254),
      FieldDescription -> Field(Multiline, 10000),
      FieldSelfRegTokenHelpText -> Field(Rich, 100000),
      FieldLatestStatusLabel -> Field(Plain, 254),
      FieldOrganisationPropertyDocumentation -> Field(RichMinimal, 100000),
      FieldSystemPropertyDocumentation -> Field(RichMinimal, 100000)
    ),
    EntityOrganisationTemplate -> Map(FieldTemplateName -> Field(Plain, 254)),
    EntityCustomContent -> Map(FieldContent -> Field(Rich, 100000)),
    EntityConformanceSnapshot -> Map(FieldLabel -> Field(Plain, 254), FieldPublicLabel -> Field(Plain, 254)),
    EntityTestFlag -> Map(FieldName -> Field(Plain, 254), FieldPublicName -> Field(Plain, 254)),
    EntityConformanceCertificate -> Map(FieldTitle -> Field(Plain, 254), FieldMessage -> Field(RichPdf, 100000)),
    EntitySnapshotConformanceCertificate -> Map(FieldMessage -> Field(RichPdf, 100000)),
    EntityConformanceOverviewCertificate -> Map(FieldTitle -> Field(Plain, 254)),
    EntityConformanceOverviewCertificateMessage -> Map(FieldMessage -> Field(RichPdf, 100000)),
    EntitySnapshotConformanceOverviewCertificateMessage -> Map(FieldMessage -> Field(RichPdf, 100000)),
    EntityWelcomePage -> (
      Map(FieldWelcomeMessage -> Field(Rich, 100000)) ++
      WelcomeTexts.Keys.map(_ -> Field(Plain, 2000)).toMap
    )
  )

  /** The language-independent description of the translatable fields of an entity type. */
  def fields(entityType: String): Map[String, Field] = entities.getOrElse(entityType, Map.empty)

  /**
   * Check translations (field to language to text) for an entity type and prepare them to be recorded.
   *
   * @return The key of the error found, otherwise the translations to record.
   */
  def prepare(entityType: String, translations: FieldTranslations): Either[String, FieldTranslations] = {
    entities.get(entityType) match {
      case None => Left("error.translations.invalidEntityType")
      case Some(fields) =>
        val results = translations.toList.map { case (fieldName, values) =>
          val field = fields.get(fieldName).orElse {
            if (allowedValueEntities.contains(entityType) && AllowedValueTranslations.isEditField(fieldName)) {
              Some(Field(Plain, 254))
            } else if (tagEntities.contains(entityType) && fieldName.startsWith(TagTranslations.NameEditPrefix)) {
              Some(Field(Plain, 254))
            } else if (tagEntities.contains(entityType) && fieldName.startsWith(TagTranslations.DescriptionEditPrefix)) {
              Some(Field(Multiline, 10000))
            } else {
              None
            }
          }
          field match {
            case None => Left("error.translations.invalidField")
            case Some(field) =>
              if (values.keys.exists(!TranslationValidator.isValidLanguage(_))) {
                Left("error.translations.invalidLanguage")
              } else if (values.values.exists(_.length > field.maxLength)) {
                Left("error.translations.valueTooLong")
              } else {
                Right(fieldName -> values.map { case (language, value) =>
                  language -> (field.kind match {
                    case Rich => HtmlUtil.sanitizeEditorContent(value)
                    case RichMinimal => HtmlUtil.sanitizeMinimalEditorContent(value)
                    case RichPdf => HtmlUtil.sanitizePdfContent(value)
                    case _ => value.trim
                  })
                })
              }
          }
        }
        results.collectFirst { case Left(error) => Left(error) }.getOrElse(Right(results.collect { case Right(entry) => entry }.toMap))
    }
  }

}
