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

import config.Configurations
import controllers.util.{ParameterExtractor, RequestWithAttributes}
import models.Enums.LabelType.LabelType
import models.{CommunityLabels, Enums}
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class CommunityLabelManager @Inject() (dbConfigProvider: DatabaseConfigProvider, i18nManager: I18nManager)
                                      (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  def getLabel(request: RequestWithAttributes[_], labelType: LabelType): Future[String] = {
    getLabelsByUserId(ParameterExtractor.extractUserId(request)).map { labels =>
      getLabel(labels, labelType, single = true, lowercase = false)
    }
  }

  def getLabel(labels: Map[Short, CommunityLabels], labelType: LabelType): String = {
    getLabel(labels, labelType, single = true, lowercase = false)
  }

  def getLabel(request: RequestWithAttributes[_], labelType: LabelType, single: Boolean, lowercase: Boolean): Future[String] = {
    getLabelsByUserId(ParameterExtractor.extractUserId(request)).map { labels =>
      getLabel(labels, labelType, single, lowercase)
    }
  }

  def getLabel(labels: Map[Short, CommunityLabels], labelType: LabelType, single: Boolean, lowercase: Boolean): String = {
    val label = labels(labelType.id.toShort)
    var labelText: String = null
    if (single) {
      labelText = label.singularForm
    } else {
      labelText = label.pluralForm
    }
    if (lowercase && label.fixedCase || !lowercase) {
      labelText
    } else {
      labelText.toLowerCase
    }
  }

  def getLabelsByUserId(userId: Long): Future[Map[Short, CommunityLabels]]  = {
    getLabelsByUserId(userId, i18nManager.defaultLanguage())
  }

  def getLabelsByUserId(userId: Long, language: String): Future[Map[Short, CommunityLabels]]  = {
    DB.run(getLabelsByUserIdInternal(userId, language))
  }

  private def getLabelsByUserIdInternal(userId: Long, language: String): DBIO[Map[Short, CommunityLabels]]  = {
    for {
      communityId <- PersistenceSchema.users
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .filter(_._1.id === userId)
        .map(x => x._2.community)
        .result
        .head
      labels <- getLabelsInternal(communityId, language)
    } yield labels
  }

  def getLabelsInternal(communityId: Long): DBIO[Map[Short, CommunityLabels]] = {
    getLabelsInternal(communityId, i18nManager.defaultLanguage())
  }

  /**
   * The labels of a community in a language. For each type of label this is, in order of precedence: the label defined
   * for the language, the label defined for all languages, and the built-in term in the language.
   */
  def getLabelsInternal(communityId: Long, language: String): DBIO[Map[Short, CommunityLabels]] = {
    PersistenceSchema.communityLabels
      .filter(_.community === communityId)
      .filter(x => x.language === "" || x.language === language)
      .result
      .map { labels =>
        val labelMap: scala.collection.mutable.Map[Short, CommunityLabels] = scala.collection.mutable.Map.empty[Short, CommunityLabels]
        // Labels for all languages first, so that the labels specific to the language replace them.
        labels.filter(_.language == "").foreach { label => labelMap += (label.labelType -> label) }
        labels.filter(_.language != "").foreach { label => labelMap += (label.labelType -> label) }
        BuiltInLabelKeys.foreach { case (labelType, keyPart) =>
          if (!labelMap.contains(labelType.id.toShort)) {
            labelMap += (labelType.id.toShort -> CommunityLabels(
              -1, labelType.id.toShort,
              i18nManager.text(language, "label.%s.singular".formatted(keyPart)),
              i18nManager.text(language, "label.%s.plural".formatted(keyPart)),
              Configurations.FIXED_CASE_LANGUAGES.contains(language)
            ))
          }
        }
        labelMap.toMap
      }
  }

  def getLabels(communityId: Long): Future[Map[Short, CommunityLabels]] = {
    getLabels(communityId, i18nManager.defaultLanguage())
  }

  def getLabels(communityId: Long, language: String): Future[Map[Short, CommunityLabels]] = {
    DB.run(getLabelsInternal(communityId, language))
  }

  // The keys (label.[name].singular|plural|fixedCase) of the built-in terms of each type of label.
  private val BuiltInLabelKeys: List[(LabelType, String)] = List(
    Enums.LabelType.Domain -> "domain",
    Enums.LabelType.Specification -> "specification",
    Enums.LabelType.Actor -> "actor",
    Enums.LabelType.Endpoint -> "endpoint",
    Enums.LabelType.Organisation -> "organisation",
    Enums.LabelType.System -> "system",
    Enums.LabelType.SpecificationInGroup -> "specificationInGroup",
    Enums.LabelType.SpecificationGroup -> "specificationGroup"
  )

}
