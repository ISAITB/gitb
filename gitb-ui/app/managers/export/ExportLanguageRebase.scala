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

import com.gitb.xml.export.{DataTranslations, Export}
import managers.DataTranslationManager._
import managers.DataTranslationRegistry
import managers.translations.{AllowedValueTranslations, TagTranslations, TranslationValidator}
import models.{Constants, LanguageSettings, TestCaseTag, WelcomeTexts}
import org.slf4j.LoggerFactory
import play.api.libs.json.{JsObject, JsString, Json}
import utils.JsonUtil

import scala.collection.mutable
import scala.jdk.CollectionConverters._
import scala.util.Try

/** An export whose texts are all in a language other than the default one of the instance importing it. */
case class ImportLanguageMismatch(archiveLanguage: String, targetLanguage: String)

/**
 * Adapts the texts of an export to the default language of the instance importing it. An export records in its entities
 * the texts in the default language of the exporting instance, and as translations those in the other languages. If the
 * importing instance has a different default language, then wherever a translation in that language exists it becomes the
 * entity's own text, and the replaced text becomes the translation of the exporting instance's default language.
 * Without this the translation in the importing instance's default language would be recorded but never presented.
 *
 * Texts without a translation in the importing instance's default language remain the entity's own text, and are also
 * recorded as translations of the exporting instance's default language. Their language is therefore not lost when they
 * are replaced.
 *
 * An export that doesn't record its default language (as those of older releases) is in English, which was the only
 * language before the default one could be configured.
 */
object ExportLanguageRebase {

  private val logger = LoggerFactory.getLogger(ExportLanguageRebase.getClass)

  /** The translations of an entity being rebased (field to language to text). */
  private class Entity(entityType: String, source: String, target: String, element: Option[DataTranslations]) {

    val fields: mutable.LinkedHashMap[String, mutable.LinkedHashMap[String, String]] = mutable.LinkedHashMap.from(
      element.toList.flatMap(_.getField.asScala).map { field =>
        field.getName -> mutable.LinkedHashMap.from(field.getTranslation.asScala.map { translation =>
          Option(translation.getLanguage).map(_.trim.toLowerCase).getOrElse("") -> Option(translation.getValue).getOrElse("")
        })
      }
    )

    /** Whether the export includes any text of the entity in the target language. */
    val hasTargetTexts: Boolean = fields.values.exists(_.get(target).exists(_.trim.nonEmpty))

    /** Whether the entity has any text that may be translated. */
    var hasTexts = false
    var changed = false

    /** The other languages in which (at least some of) the entity's texts are translated. */
    private val otherLanguages: Set[String] = fields.values.flatMap(_.keys).toSet - source - target

    /** The translation of a field in the target language, if there is a usable one. */
    def targetText(field: String): Option[String] = {
      fields.get(field).flatMap(_.get(target)).filter(_.trim.nonEmpty).flatMap { text =>
        DataTranslationRegistry.prepare(entityType, Map(field -> Map(target -> text))).toOption.map(_(field)(target))
      }
    }

    /** Move the translation in the target language to the entity's own text (read and written by the given functions). */
    def swap(field: String, current: String, update: String => Unit): Unit = {
      targetText(field) match {
        case Some(text) =>
          hasTexts = true
          update(text)
          recordReplacedText(field, current)
        case None => recordSourceText(field, current)
      }
    }

    /** Record the text of a field that remains the entity's own one also as that of the source language. */
    def recordSourceText(field: String, current: String): Unit = {
      if (current != null && current.trim.nonEmpty) {
        hasTexts = true
        // Texts that would not be accepted as translations (e.g. being too long) are skipped, as one would discard the others of the field.
        if (!fields.get(field).exists(_.contains(source)) && DataTranslationRegistry.prepare(entityType, Map(field -> Map(source -> current))).isRight) {
          fields.getOrElseUpdate(field, mutable.LinkedHashMap.empty).put(source, current)
          changed = true
        }
      }
    }

    /**
     * The target language translation of a field has become the entity's text: record the replaced one, which is the
     * one of the source language. It also applied to the other languages without a translation of the field (e.g. as
     * texts identical to the one of the default language are not recorded), which keep presenting it.
     */
    def recordReplacedText(field: String, replaced: String): Unit = {
      val values = fields.getOrElseUpdate(field, mutable.LinkedHashMap.empty)
      values.remove(target)
      if (replaced != null && replaced.trim.nonEmpty) {
        values.put(source, replaced)
        otherLanguages.toList.sorted.filterNot(values.contains).foreach(values.put(_, replaced))
      }
      changed = true
    }

    def result: DataTranslations = {
      ExportTranslations.toXml(fields.view.mapValues(_.toMap).toMap).orNull
    }

  }

  private case class Languages(source: String, target: String) {

    var rebasedEntities = 0
    var hasTexts = false
    var hasTargetTexts = false

    def entity(entityType: String, element: DataTranslations, update: DataTranslations => Unit)(fnProcess: Entity => Unit): Unit = {
      val entity = new Entity(entityType, source, target, Option(element))
      fnProcess(entity)
      hasTexts = hasTexts || entity.hasTexts
      hasTargetTexts = hasTargetTexts || entity.hasTargetTexts
      if (entity.changed) {
        update(entity.result)
        rebasedEntities += 1
      }
    }

  }

  /**
   * Adapt the texts of an export to the given default language. The export is modified in place.
   *
   * @param importsLanguageSettings Whether language settings included in the export are to be applied by the import. Such
   *                                an export brings its default language with it, so its texts are kept as they are.
   * @return The mismatch to warn about, if the export has texts but none in the given language.
   */
  def apply(data: Export, targetLanguage: String, importsLanguageSettings: Boolean): Option[ImportLanguageMismatch] = {
    Some(Option(data.getDefaultLanguage).map(_.trim.toLowerCase).filter(_.nonEmpty).getOrElse(LanguageSettings.BuiltInDefaultLanguage))
      .filter(source => TranslationValidator.isValidLanguage(source) && source != targetLanguage && !(importsLanguageSettings && definesLanguageSettings(data)))
      .flatMap { source =>
        val languages = Languages(source, targetLanguage)
        list(data.getDomains)(_.getDomain).foreach(rebaseDomain(languages, _))
        list(data.getCommunities)(_.getCommunity).foreach(rebaseCommunity(languages, _))
        Option(data.getSettings).foreach(rebaseSettings(languages, _))
        data.setDefaultLanguage(targetLanguage)
        if (languages.rebasedEntities > 0) {
          logger.debug("Adapted the texts of {} entities of the imported data from the default language [{}] to [{}]", languages.rebasedEntities, source, targetLanguage)
        }
        Option.when(languages.hasTexts && !languages.hasTargetTexts)(ImportLanguageMismatch(source, targetLanguage))
      }
  }

  private def definesLanguageSettings(data: Export): Boolean = {
    Option(data.getSettings).exists(settings => list(settings.getSystemConfigurations)(_.getConfig).exists(_.getName == Constants.LanguageSettings))
  }

  private def list[A, B](wrapper: A)(fnItems: A => java.util.List[B]): List[B] = {
    Option(wrapper).map(fnItems(_).asScala.toList).getOrElse(List.empty)
  }

  private def rebaseDomain(languages: Languages, domain: com.gitb.xml.export.Domain): Unit = {
    languages.entity(EntityDomain, domain.getDataTranslations, domain.setDataTranslations) { entity =>
      entity.swap(FieldShortName, domain.getShortName, domain.setShortName)
      entity.swap(FieldFullName, domain.getFullName, domain.setFullName)
      entity.swap(FieldDescription, domain.getDescription, domain.setDescription)
    }
    list(domain.getSharedTestSuites)(_.getTestSuite).foreach(rebaseTestSuite(languages, _))
    list(domain.getSpecificationGroups)(_.getGroup).foreach { group =>
      languages.entity(EntitySpecificationGroup, group.getDataTranslations, group.setDataTranslations) { entity =>
        entity.swap(FieldShortName, group.getShortName, group.setShortName)
        entity.swap(FieldFullName, group.getFullName, group.setFullName)
        entity.swap(FieldDescription, group.getDescription, group.setDescription)
      }
    }
    list(domain.getSpecifications)(_.getSpecification).foreach { specification =>
      languages.entity(EntitySpecification, specification.getDataTranslations, specification.setDataTranslations) { entity =>
        entity.swap(FieldShortName, specification.getShortName, specification.setShortName)
        entity.swap(FieldFullName, specification.getFullName, specification.setFullName)
        entity.swap(FieldDescription, specification.getDescription, specification.setDescription)
        entity.swap(FieldDocumentation, specification.getDocumentation, specification.setDocumentation)
      }
      list(specification.getActors)(_.getActor).foreach(rebaseActor(languages, _))
      list(specification.getTestSuites)(_.getTestSuite).foreach(rebaseTestSuite(languages, _))
    }
  }

  private def rebaseActor(languages: Languages, actor: com.gitb.xml.export.Actor): Unit = {
    languages.entity(EntityActor, actor.getDataTranslations, actor.setDataTranslations) { entity =>
      entity.swap(FieldName, actor.getName, actor.setName)
      entity.swap(FieldDescription, actor.getDescription, actor.setDescription)
      entity.swap(FieldDocumentation, actor.getDocumentation, actor.setDocumentation)
      entity.swap(FieldPropertyDocumentation, actor.getEndpointDocumentation, actor.setEndpointDocumentation)
    }
    list(actor.getEndpoints)(_.getEndpoint).flatMap(endpoint => list(endpoint.getParameters)(_.getParameter)).foreach(rebaseProperty(languages, EntityEndpointParameter, _))
  }

  private def rebaseProperty(languages: Languages, entityType: String, property: com.gitb.xml.export.BaseProperty): Unit = {
    languages.entity(entityType, property.getDataTranslations, property.setDataTranslations) { entity =>
      // The presented name of a property is exported as its label (its name is the key used in tests).
      entity.swap(FieldName, property.getLabel, property.setLabel)
      entity.swap(FieldDescription, property.getDescription, property.setDescription)
      rebaseAllowedValues(entity, property)
    }
  }

  private def rebaseAllowedValues(entity: Entity, property: com.gitb.xml.export.BaseProperty): Unit = {
    val allowedValues = AllowedValueTranslations.parseAllowedValues(Option(property.getAllowedValues))
    var updated = false
    val newValues = allowedValues.map { allowedValue =>
      val field = AllowedValueTranslations.editField(allowedValue.key)
      entity.targetText(field) match {
        case Some(label) =>
          entity.hasTexts = true
          entity.recordReplacedText(field, allowedValue.value)
          updated = true
          allowedValue.copy(value = label)
        case None =>
          entity.recordSourceText(field, allowedValue.value)
          allowedValue
      }
    }
    if (updated) {
      property.setAllowedValues(JsonUtil.jsAllowedPropertyValues(newValues).toString())
    }
  }

  private def rebaseTestSuite(languages: Languages, testSuite: com.gitb.xml.export.TestSuite): Unit = {
    languages.entity(EntityTestSuite, testSuite.getDataTranslations, testSuite.setDataTranslations) { entity =>
      entity.swap(FieldName, testSuite.getShortName, name => { testSuite.setShortName(name); testSuite.setFullName(name) })
      entity.swap(FieldDescription, testSuite.getDescription, testSuite.setDescription)
      entity.swap(FieldDocumentation, testSuite.getDocumentation, testSuite.setDocumentation)
      entity.swap(FieldSpecDescription, testSuite.getSpecDescription, testSuite.setSpecDescription)
    }
    list(testSuite.getTestCaseGroups)(_.getTestCaseGroup).foreach { group =>
      languages.entity(EntityTestCaseGroup, group.getDataTranslations, group.setDataTranslations) { entity =>
        entity.swap(FieldName, group.getName, group.setName)
        entity.swap(FieldDescription, group.getDescription, group.setDescription)
      }
    }
    list(testSuite.getTestCases)(_.getTestCase).foreach { testCase =>
      languages.entity(EntityTestCase, testCase.getDataTranslations, testCase.setDataTranslations) { entity =>
        entity.swap(FieldName, testCase.getShortName, name => { testCase.setShortName(name); testCase.setFullName(name) })
        entity.swap(FieldDescription, testCase.getDescription, testCase.setDescription)
        entity.swap(FieldDocumentation, testCase.getDocumentation, testCase.setDocumentation)
        entity.swap(FieldSpecDescription, testCase.getSpecDescription, testCase.setSpecDescription)
        rebaseTags(entity, testCase)
      }
    }
  }

  /** A tag is identified by its name, so the translations of a renamed tag move to the fields of its new name. */
  private def rebaseTags(entity: Entity, testCase: com.gitb.xml.export.TestCase): Unit = {
    val tags = TagTranslations.parseTags(Option(testCase.getTags))
    var updated = false
    val usedNames = mutable.HashSet.from(tags.map(_.name))
    val newTags: List[TestCaseTag] = tags.map { tag =>
      val oldNameField = TagTranslations.NameEditPrefix + tag.name
      val oldDescriptionField = TagTranslations.DescriptionEditPrefix + tag.name
      // A name that would clash with that of another tag is not applied.
      val newName = entity.targetText(oldNameField).filter(name => name == tag.name || usedNames.add(name))
      val newDescription = entity.targetText(oldDescriptionField)
      if (newName.isEmpty) entity.recordSourceText(oldNameField, tag.name)
      if (newDescription.isEmpty) entity.recordSourceText(oldDescriptionField, tag.description.orNull)
      if (newName.isEmpty && newDescription.isEmpty) {
        tag
      } else {
        updated = true
        entity.hasTexts = true
        if (newName.isDefined) entity.recordReplacedText(oldNameField, tag.name)
        if (newDescription.isDefined) entity.recordReplacedText(oldDescriptionField, tag.description.orNull)
        val name = newName.getOrElse(tag.name)
        if (name != tag.name) {
          entity.fields.remove(oldNameField).foreach(entity.fields.put(TagTranslations.NameEditPrefix + name, _))
          entity.fields.remove(oldDescriptionField).foreach(entity.fields.put(TagTranslations.DescriptionEditPrefix + name, _))
        }
        tag.copy(name = name, description = newDescription.orElse(tag.description))
      }
    }
    if (updated) {
      testCase.setTags(JsonUtil.jsTags(newTags).toString())
    }
  }

  private def rebaseContent(languages: Languages, content: com.gitb.xml.export.RichCommunityContent): Unit = {
    languages.entity(EntityCustomContent, content.getDataTranslations, content.setDataTranslations) { entity =>
      entity.swap(FieldContent, content.getContent, content.setContent)
    }
  }

  private def rebaseCommunity(languages: Languages, community: com.gitb.xml.export.Community): Unit = {
    // The languages enabled for a community are those in addition to the default one, which here includes the one of
    // the exporting instance (the importing instance's default language is removed when the community is saved).
    if (!community.getLanguages.isEmpty && !community.getLanguages.contains(languages.source)) {
      community.getLanguages.add(languages.source)
    }
    languages.entity(EntityCommunity, community.getDataTranslations, community.setDataTranslations) { entity =>
      entity.swap(FieldShortName, community.getShortName, community.setShortName)
      entity.swap(FieldFullName, community.getFullName, community.setFullName)
      entity.swap(FieldDescription, community.getDescription, community.setDescription)
      Option(community.getSelfRegistrationSettings).foreach { settings =>
        entity.swap(FieldSelfRegTokenHelpText, settings.getTokenHelpText, settings.setTokenHelpText)
      }
      entity.swap(FieldOrganisationPropertyDocumentation, community.getOrganisationPropertyDocumentation, community.setOrganisationPropertyDocumentation)
      entity.swap(FieldSystemPropertyDocumentation, community.getSystemPropertyDocumentation, community.setSystemPropertyDocumentation)
    }
    Option(community.getConformanceCertificateSettings).foreach { settings =>
      languages.entity(EntityConformanceCertificate, settings.getDataTranslations, settings.setDataTranslations) { entity =>
        entity.swap(FieldTitle, settings.getTitle, settings.setTitle)
        entity.swap(FieldMessage, settings.getMessage, settings.setMessage)
      }
    }
    Option(community.getConformanceOverviewCertificateSettings).foreach { settings =>
      languages.entity(EntityConformanceOverviewCertificate, settings.getDataTranslations, settings.setDataTranslations) { entity =>
        entity.swap(FieldTitle, settings.getTitle, settings.setTitle)
      }
      list(settings.getMessages)(_.getMessage).foreach { message =>
        languages.entity(EntityConformanceOverviewCertificateMessage, message.getDataTranslations, message.setDataTranslations) { entity =>
          entity.swap(FieldMessage, message.getMessage, message.setMessage)
        }
      }
    }
    list(community.getOrganisationProperties)(_.getProperty).foreach(rebaseProperty(languages, EntityOrganisationParameter, _))
    list(community.getSystemProperties)(_.getProperty).foreach(rebaseProperty(languages, EntitySystemParameter, _))
    list(community.getLandingPages)(_.getLandingPage).foreach(rebaseContent(languages, _))
    list(community.getLegalNotices)(_.getLegalNotice).foreach(rebaseContent(languages, _))
    list(community.getErrorTemplates)(_.getErrorTemplate).foreach(rebaseContent(languages, _))
    list(community.getTestFlags)(_.getTestFlag).foreach { flag =>
      languages.entity(EntityTestFlag, flag.getDataTranslations, flag.setDataTranslations) { entity =>
        entity.swap(FieldName, flag.getName, flag.setName)
        entity.swap(FieldPublicName, flag.getPublicName, flag.setPublicName)
      }
    }
    list(community.getOrganisations)(_.getOrganisation).foreach { organisation =>
      languages.entity(EntityOrganisationTemplate, organisation.getDataTranslations, organisation.setDataTranslations) { entity =>
        entity.swap(FieldTemplateName, organisation.getTemplateName, organisation.setTemplateName)
      }
    }
  }

  private def rebaseSettings(languages: Languages, settings: com.gitb.xml.export.Settings): Unit = {
    list(settings.getLandingPages)(_.getLandingPage).foreach(rebaseContent(languages, _))
    list(settings.getLegalNotices)(_.getLegalNotice).foreach(rebaseContent(languages, _))
    list(settings.getErrorTemplates)(_.getErrorTemplate).foreach(rebaseContent(languages, _))
    // The translations of the welcome page (its message and its texts) are carried by one of its configurations.
    val configurations = list(settings.getSystemConfigurations)(_.getConfig)
    val message = configurations.find(_.getName == Constants.WelcomeMessage)
    val texts = configurations.find(_.getName == Constants.WelcomeTexts)
    // The import reads the translations from the texts, or from the message if the export has no texts.
    val translationCarrier = (message ++ texts).find(_.getDataTranslations != null)
      .orElse(texts.filter(_.getValue != null))
      .orElse(message)
    translationCarrier.foreach { carrier =>
      languages.entity(EntityWelcomePage, carrier.getDataTranslations, carrier.setDataTranslations) { entity =>
        message.foreach { configuration =>
          entity.swap(FieldWelcomeMessage, configuration.getValue, configuration.setValue)
        }
        texts.foreach { configuration =>
          Option(configuration.getValue).flatMap(value => Try(Json.parse(value).as[JsObject]).toOption).foreach { original =>
            var json = original
            WelcomeTexts.Keys.foreach { key =>
              entity.swap(key, (json \ key).asOpt[String].orNull, text => json = json + (key -> JsString(text)))
            }
            configuration.setValue(json.toString())
          }
        }
      }
    }
  }

}
