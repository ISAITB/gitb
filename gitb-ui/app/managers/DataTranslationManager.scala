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

import com.github.benmanes.caffeine.cache.{Cache, Caffeine}
import config.Configurations
import managers.translations.Translations.{EntityFieldTexts, EntityTranslations, FieldTranslations}
import managers.testsuite.TdlTexts
import managers.translations.{AllowedValueTranslations, TagTranslations}
import models.{Actor, Communities, DataTranslations, Domain, OrganisationParameters, SpecificationGroups, Specifications, SystemParameters, TestCases, TestSuite}
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider

import java.util.concurrent.atomic.AtomicLong
import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

object DataTranslationManager {

  /** The entity type of the user-defined languages (the identifier is the language code). */
  val EntityLanguage = "language"
  /** Entity types whose translations are always loaded for editing, even if translations are not enabled. */
  val AlwaysEditableTypes: Set[String] = Set(EntityLanguage)
  /** The field of a language entity with its name (in the language of each translation). */
  val FieldName = "name"
  /** The entity type of the domains. */
  val EntityDomain = "domain"
  /** The field of a domain with its description. */
  val FieldDescription = "description"
  /** The field of an entity with its short name. */
  val FieldShortName = "shortName"
  /** The field of an entity with its full name. */
  val FieldFullName = "fullName"
  /** The entity type of the domains as recorded in conformance snapshots (the identifier is built by `snapshotEntityId`). */
  val EntitySnapshotDomain = "snapshotDomain"
  /**
   * The identifier of an entity in a conformance snapshot. Snapshot entities keep the identifier of the live entity (negated
   * if the live entity is deleted), so the absolute value is used: identifiers are never reused.
   */
  def snapshotEntityId(snapshotId: Long, id: Long): String = s"${snapshotId}_${math.abs(id)}"
  /** The field of an entity with its (rich text) documentation. */
  val FieldDocumentation = "documentation"
  /** The entity type of the specification groups. */
  val EntitySpecificationGroup = "specificationGroup"
  /** The entity type of the specification groups as recorded in conformance snapshots (see `snapshotEntityId`). */
  val EntitySnapshotSpecificationGroup = "snapshotSpecificationGroup"
  /** The entity type of the specifications. */
  val EntitySpecification = "specification"
  /** The entity type of the specifications as recorded in conformance snapshots (see `snapshotEntityId`). */
  val EntitySnapshotSpecification = "snapshotSpecification"
  /** The entity type of the actors. */
  val EntityActor = "actor"
  /** The entity type of the actors as recorded in conformance snapshots (see `snapshotEntityId`). */
  val EntitySnapshotActor = "snapshotActor"
  /** The field of an actor with the (rich text) documentation of its properties. */
  val FieldPropertyDocumentation = "propertyDocumentation"
  /** The entity type of the parameters of endpoints. */
  val EntityEndpointParameter = "endpointParameter"
  /** The entity type of the organisation property definitions of communities. */
  val EntityOrganisationParameter = "organisationParameter"
  /** The entity type of the system property definitions of communities. */
  val EntitySystemParameter = "systemParameter"
  /** The fields of a community with the (rich text) documentation of its organisation and system properties. */
  val FieldOrganisationPropertyDocumentation = "organisationPropertyDocumentation"
  val FieldSystemPropertyDocumentation = "systemPropertyDocumentation"
  /** The entity type of the test suites. */
  val EntityTestSuite = "testSuite"
  /** The entity type of the test suites as recorded in conformance snapshots (see `snapshotEntityId`). */
  val EntitySnapshotTestSuite = "snapshotTestSuite"
  /** The entity type of the test cases (their tags are recorded as fields, see `TagTranslations`). */
  val EntityTestCase = "testCase"
  /** The entity type of the test cases as recorded in conformance snapshots (see `snapshotEntityId`). */
  val EntitySnapshotTestCase = "snapshotTestCase"
  /**
   * The entity type of test case groups. Groups are only defined in test suites (TDL) and are created again, with new
   * identifiers, every time a test suite is deployed. Their translations come exclusively from the TDL.
   */
  val EntityTestCaseGroup = "testCaseGroup"
  /** The entity type of test case groups as recorded in conformance snapshots (the identifier is built by `snapshotEntityId`). */
  val EntitySnapshotTestCaseGroup = "snapshotTestCaseGroup"
  /** The field of an entity with the description of its specification reference. */
  val FieldSpecDescription = "specDescription"
  /** The entity type of the system-wide welcome page texts (a single entity). */
  val EntityWelcomePage = "welcomePage"
  /** The identifier of the welcome page entity. */
  val WelcomePageId = "system"
  /** The field of the welcome page entity with the welcome message (the other fields are the keys of the welcome texts). */
  val FieldWelcomeMessage = "message"
  /** The entity type of the communities. */
  val EntityCommunity = "community"
  /** The field of a community with the (rich text) help text for the token of self-registration. */
  val FieldSelfRegTokenHelpText = "selfRegTokenHelpText"
  /** The field of a community with the label of the latest conformance status (the "snapshot" of live data). */
  val FieldLatestStatusLabel = "latestStatusLabel"
  /** The entity type of the organisations that are templates for self-registration (the identifier is the organisation ID). */
  val EntityOrganisationTemplate = "organisationTemplate"
  /** The field of an organisation template with the name of the template. */
  val FieldTemplateName = "templateName"
  /** The entity type of the custom content (landing pages, legal notices and error templates). */
  val EntityCustomContent = "customContent"
  /** The field of a custom content with its (rich text) content. */
  val FieldContent = "content"
  /** The entity type of the conformance snapshots (the identifier is the snapshot ID). */
  val EntityConformanceSnapshot = "conformanceSnapshot"
  /** The field of a conformance snapshot with its (base) label, shown to users when it has no public label. */
  val FieldLabel = "label"
  /** The field of a conformance snapshot with its public label. */
  val FieldPublicLabel = "publicLabel"
  /** The entity type of the test flags. */
  val EntityTestFlag = "testFlag"
  /** The field of a test flag with its public name (the name is the field `name`). */
  val FieldPublicName = "publicName"
  /** The entity type of the conformance statement certificate settings (the identifier is the community ID; fields `title` and `message`). */
  val EntityConformanceCertificate = "conformanceCertificate"
  /** The entity type of the snapshot copies of the statement certificate message (the identifier is the snapshot ID; field `message`). */
  val EntitySnapshotConformanceCertificate = "snapshotConformanceCertificate"
  /** The entity type of the conformance overview certificate settings (the identifier is the community ID; field `title`). */
  val EntityConformanceOverviewCertificate = "conformanceOverviewCertificate"
  /** The entity type of the overview certificate messages (the identifier is the message ID; field `message`). */
  val EntityConformanceOverviewCertificateMessage = "conformanceOverviewCertificateMessage"
  /** The entity type of the snapshot copies of the overview certificate messages (the identifier is `snapshotEntityId(snapshotId, snapshot message ID)`; field `message`). */
  val EntitySnapshotConformanceOverviewCertificateMessage = "snapshotConformanceOverviewCertificateMessage"
  /** The field of a certificate with its title. */
  val FieldTitle = "title"
  /** The field of a certificate (message) with its message. */
  val FieldMessage = "message"

  /** The translated texts of a community (those that are absent apply as stored). */
  case class CommunityTexts(shortName: Option[String], fullName: Option[String], description: Option[String], selfRegTokenHelpText: Option[String])

  /** The translated title and message of a certificate (those that are absent apply as stored). */
  case class CertificateTexts(title: Option[String], message: Option[String]) {

    /** The title to use given the stored one: a translation applies only if there is a stored (custom) title. */
    def titleFor(stored: Option[String]): Option[String] = {
      if (stored.exists(_.trim.nonEmpty)) title.orElse(stored) else stored
    }

    /** The message to use given the stored one: a translation applies only if there is a stored message. */
    def messageFor(stored: Option[String]): Option[String] = {
      if (stored.exists(_.trim.nonEmpty)) message.orElse(stored) else stored
    }

  }

  /** The translated texts of a test flag (those that are absent apply as stored). */
  case class TestFlagTexts(name: Option[String], publicName: Option[String])

  /** The translated texts of a conformance snapshot (those that are absent apply as stored). */
  case class SnapshotTexts(label: Option[String], publicLabel: Option[String])

  /** The translated texts of a domain (those that are absent apply as stored). */
  case class DomainTexts(shortName: Option[String], fullName: Option[String], description: Option[String])

  /** The translated texts of a specification group (those that are absent apply as stored). */
  case class SpecificationGroupTexts(shortName: Option[String], fullName: Option[String], description: Option[String])

  /** The translated texts of a specification (those that are absent apply as stored). */
  case class SpecificationTexts(shortName: Option[String], fullName: Option[String], description: Option[String], documentation: Option[String])

  /** The translated texts of an actor (those that are absent apply as stored). */
  case class ActorTexts(name: Option[String], description: Option[String], documentation: Option[String])

  /** The translated texts of a parameter: absent texts apply as stored; labels are by the recorded field of the allowed value. */
  case class ParameterTexts(name: Option[String], description: Option[String], allowedValueLabels: Map[String, String])

  /** The translated texts of a test suite (those that are absent apply as stored). */
  case class TestSuiteTexts(name: Option[String], description: Option[String], documentation: Option[String], specDescription: Option[String])

  /** The translated texts of a test case group (those that are absent apply as stored). */
  case class TestCaseGroupTexts(name: Option[String], description: Option[String])

  /** The translated texts of a test case: absent texts apply as stored; tag texts are by the recorded field of the tag. */
  case class TestCaseTexts(name: Option[String], description: Option[String], documentation: Option[String], specDescription: Option[String], tagTexts: Map[String, String])

  // The cache is bounded by the total length of the cached texts (rich texts can be large).
  private val MaxCacheWeight = 4000000
  private val EntryOverhead = 64

  private case class Key(entityType: String, entityId: String, field: String, language: String)

  /** The translations found in the cache and the keys (of translations or the fact that there are none) that are not cached. */
  private case class CachedLookup(found: EntityFieldTexts, missing: List[Key])

  /** What to look up for test cases and how to build their texts from the translations found. */
  private case class TestCaseTextsRequest(entityType: String, keyOf: Long => String, fields: List[String], build: EntityFieldTexts => Map[Long, TestCaseTexts])

  private val DomainFields = List(FieldShortName, FieldFullName, FieldDescription)
  private val SpecificationGroupFields = List(FieldShortName, FieldFullName, FieldDescription)
  private val SpecificationFields = List(FieldShortName, FieldFullName, FieldDescription, FieldDocumentation)
  private val ActorFields = List(FieldName, FieldDescription, FieldDocumentation)
  private val TestSuiteFields = List(FieldName, FieldDescription, FieldDocumentation, FieldSpecDescription)
  private val TestCaseGroupFields = List(FieldName, FieldDescription)

}

/**
 * Manages the translations of texts entered by users. The text of an entity is stored with it (in the default language)
 * and the translations in other languages are recorded here. Translations are looked up in bulk and recorded in a
 * bounded cache (including the fact that no translation exists), so that no queries are needed to present an entity
 * for which the translations are already known.
 *
 * A text is presented in a language as its translation to this language if there is one, otherwise as the stored text.
 * Callers present entities by means of the translations of a request's language ("overlay") at the manager layer, but
 * never when the entity is loaded for editing as the stored text would then be replaced by a translation when saved.
 *
 * Lookups are available as futures and, for callers that compose them in their own transaction, as actions (`...Action`).
 * The caches of the sets of translated texts that are recorded with test sessions are not kept here: they are immutable
 * (never invalidated by `changed`) and tied to the recording and cleanup of the sets, see `TestResultTextsManager`.
 */
@Singleton
class DataTranslationManager @Inject() (dbConfigProvider: DatabaseConfigProvider,
                                        i18nManager: I18nManager)
                                       (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import DataTranslationManager._
  import dbConfig.profile.api._

  private val logger = LoggerFactory.getLogger(classOf[DataTranslationManager])

  private val cache: Cache[Key, Option[String]] = Caffeine.newBuilder()
    .maximumWeight(MaxCacheWeight)
    .weigher[Key, Option[String]]((_, value) => EntryOverhead + value.map(_.length).getOrElse(0))
    .build[Key, Option[String]]()
  // Incremented on every change so that the outcome of a query that started before a change is not cached.
  private val generation = new AtomicLong()

  /**
   * The translations in a language of the given fields of several entities of a type, as a map from the entity ID and
   * the field to the translation. Texts without a translation are absent. All translations missing in the cache are
   * loaded with a single query.
   */
  def get(entityType: String, entityIds: Iterable[String], fields: Iterable[String], language: String): Future[EntityFieldTexts] = {
    val cached = lookupCached(entityType, entityIds, fields, language)
    if (cached.missing.isEmpty) {
      Future.successful(cached.found)
    } else {
      DB.run(loadAction(entityType, language, cached))
    }
  }

  /**
   * The same as `get` but as an action, to be composed in the transaction of a caller (without taking another connection).
   */
  def getAction(entityType: String, entityIds: Iterable[String], fields: Iterable[String], language: String): DBIO[EntityFieldTexts] = {
    val cached = lookupCached(entityType, entityIds, fields, language)
    if (cached.missing.isEmpty) {
      DBIO.successful(cached.found)
    } else {
      loadAction(entityType, language, cached)
    }
  }

  private def lookupCached(entityType: String, entityIds: Iterable[String], fields: Iterable[String], language: String): CachedLookup = {
    val keys = (for (id <- entityIds.toSet[String]; field <- fields.toSet[String]) yield Key(entityType, id, field, language)).toList
    val known = keys.map(key => key -> Option(cache.getIfPresent(key)))
    CachedLookup(
      known.collect { case (key, Some(Some(value))) => (key.entityId, key.field) -> value }.toMap,
      known.collect { case (key, None) => key }
    )
  }

  /** Loads the translations that are missing in the cache with a single query, recording them in the cache. */
  private def loadAction(entityType: String, language: String, cached: CachedLookup): DBIO[EntityFieldTexts] = {
    val missingIds = cached.missing.map(_.entityId).toSet
    val missingFields = cached.missing.map(_.field).toSet
    DBIO.successful(()).flatMap { _ =>
      val startedAt = generation.get()
      PersistenceSchema.dataTranslations
        .filter(_.entityType === entityType)
        .filter(_.language === language)
        .filter(_.entityId inSet missingIds)
        .filter(_.fieldName inSet missingFields)
        .result
        .map { rows =>
          val loaded = rows.map(row => Key(entityType, row.entityId, row.fieldName, language) -> row.value).toMap
          if (generation.get() == startedAt) {
            cached.missing.foreach(key => cache.put(key, loaded.get(key)))
          }
          cached.found ++ cached.missing.flatMap(key => loaded.get(key).map(value => (key.entityId, key.field) -> value))
        }
    }
  }

  /**
   * Whether translations are to be presented and applied: they must be supported and there must be more than one
   * available language. When off, recorded translations are kept but neither shown nor applied.
   */
  def enabled: Boolean = {
    Configurations.LANGUAGE_SETTINGS.supportDataTranslations && Configurations.LANGUAGE_SETTINGS.availableLanguages.size > 1
  }

  /**
   * The language if translated texts apply to it (translations are enabled and it is not the default language), otherwise
   * none, in which case the stored texts are presented and no language-specific behaviour (e.g. sorting) is needed.
   */
  def translationLanguage(language: Option[String]): Option[String] = {
    language.filter(x => enabled && x != Configurations.LANGUAGE_SETTINGS.defaultLanguage)
  }

  /**
   * The translations to present in a language ("overlay"): a map from the entity ID and the field to the translation.
   * The result is empty (without any query) if translations are not enabled or the language is the default one, in which
   * case the stored texts apply.
   */
  def overlay(entityType: String, entityIds: Iterable[String], fields: Iterable[String], language: String): Future[EntityFieldTexts] = {
    if (overlayNotNeeded(entityIds, language)) {
      Future.successful(Map.empty)
    } else {
      get(entityType, entityIds, fields, language)
    }
  }

  /** The same as `overlay` but as an action, to be composed in the transaction of a caller. */
  def overlayAction(entityType: String, entityIds: Iterable[String], fields: Iterable[String], language: String): DBIO[EntityFieldTexts] = {
    if (overlayNotNeeded(entityIds, language)) {
      DBIO.successful(Map.empty)
    } else {
      getAction(entityType, entityIds, fields, language)
    }
  }

  private def overlayNotNeeded(entityIds: Iterable[String], language: String): Boolean = {
    !enabled || language == Configurations.LANGUAGE_SETTINGS.defaultLanguage || entityIds.isEmpty
  }

  /**
   * The translated texts to present for domains, by domain ID. Domains without any translation are absent. Live domains
   * are translated from their own translations and, for a conformance snapshot, from the copies recorded with it.
   * Nothing is returned (and no query made) if no language is given.
   */
  def domainTexts(domainIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, DomainTexts]] = {
    entityTexts(domainIds, snapshotId, language, EntityDomain, EntitySnapshotDomain, DomainFields)(domainTextsOf)
  }

  /** The same as `domainTexts` but as an action, to be composed in the transaction of a caller. */
  def domainTextsAction(domainIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, DomainTexts]] = {
    entityTextsAction(domainIds, snapshotId, language, EntityDomain, EntitySnapshotDomain, DomainFields)(domainTextsOf)
  }

  private def domainTextsOf(translations: EntityFieldTexts, key: String): Option[DomainTexts] = {
    val texts = DomainTexts(translations.get((key, FieldShortName)), translations.get((key, FieldFullName)), translations.get((key, FieldDescription)))
    if (texts.shortName.isEmpty && texts.fullName.isEmpty && texts.description.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for communities, by community ID (see `domainTexts`; communities are not part of
   * conformance snapshots).
   */
  def communityTexts(communityIds: Iterable[Long], language: Option[String]): Future[Map[Long, CommunityTexts]] = {
    entityTexts(communityIds, None, language, EntityCommunity, EntityCommunity, List(FieldShortName, FieldFullName, FieldDescription, FieldSelfRegTokenHelpText)) { (translations, key) =>
      val texts = CommunityTexts(translations.get((key, FieldShortName)), translations.get((key, FieldFullName)), translations.get((key, FieldDescription)), translations.get((key, FieldSelfRegTokenHelpText)))
      if (texts.shortName.isEmpty && texts.fullName.isEmpty && texts.description.isEmpty && texts.selfRegTokenHelpText.isEmpty) None else Some(texts)
    }
  }

  /** The translated single-field texts to present for an entity type, by entity ID (absent if not translated). */
  def fieldTexts(entityType: String, ids: Iterable[Long], field: String, language: Option[String]): Future[Map[Long, String]] = {
    entityTexts(ids, None, language, entityType, entityType, List(field)) { (translations, key) =>
      translations.get((key, field))
    }
  }

  /**
   * The translated texts to present for conformance snapshots, by snapshot ID (see `communityTexts`). The resolution of
   * the label to show is up to the caller (see `SnapshotTexts`).
   */
  def snapshotTexts(snapshotIds: Iterable[Long], language: Option[String]): Future[Map[Long, SnapshotTexts]] = {
    entityTexts(snapshotIds, None, language, EntityConformanceSnapshot, EntityConformanceSnapshot, List(FieldLabel, FieldPublicLabel)) { (translations, key) =>
      val texts = SnapshotTexts(translations.get((key, FieldLabel)), translations.get((key, FieldPublicLabel)))
      if (texts.label.isEmpty && texts.publicLabel.isEmpty) None else Some(texts)
    }
  }

  /**
   * The translated texts to present for test flags, by test flag ID (see `communityTexts`). The resolution of the text to
   * show is up to the caller (see `TestFlagTexts`).
   */
  def testFlagTexts(testFlagIds: Iterable[Long], language: Option[String]): Future[Map[Long, TestFlagTexts]] = {
    entityTexts(testFlagIds, None, language, EntityTestFlag, EntityTestFlag, List(FieldName, FieldPublicName)) { (translations, key) =>
      val texts = TestFlagTexts(translations.get((key, FieldName)), translations.get((key, FieldPublicName)))
      if (texts.name.isEmpty && texts.publicName.isEmpty) None else Some(texts)
    }
  }

  /**
   * The translated title and message to present for a conformance statement certificate of a community (those that are
   * absent apply as stored). The title is always that of the live settings. The message is that of the live settings
   * unless a snapshot is given, in which case it is the copy recorded with the snapshot. Nothing is queried if
   * translations are not enabled or the language is the default one.
   */
  def statementCertificateTexts(communityId: Long, snapshotId: Option[Long], language: String): Future[CertificateTexts] = {
    val communityKey = communityId.toString
    for {
      live <- overlay(EntityConformanceCertificate, List(communityKey), List(FieldTitle, FieldMessage), language)
      message <- snapshotId match {
        case Some(id) => overlay(EntitySnapshotConformanceCertificate, List(id.toString), List(FieldMessage), language).map(_.get((id.toString, FieldMessage)))
        case None => Future.successful(live.get((communityKey, FieldMessage)))
      }
    } yield CertificateTexts(live.get((communityKey, FieldTitle)), message)
  }

  /**
   * The translated title and message to present for a conformance overview certificate of a community (see
   * `statementCertificateTexts`). The message is that of the given message ID (of a live message or, if a snapshot is
   * given, of a message of the snapshot).
   */
  def overviewCertificateTexts(communityId: Long, messageId: Option[Long], snapshotId: Option[Long], language: String): Future[CertificateTexts] = {
    val communityKey = communityId.toString
    for {
      title <- overlay(EntityConformanceOverviewCertificate, List(communityKey), List(FieldTitle), language).map(_.get((communityKey, FieldTitle)))
      message <- messageId match {
        case Some(id) =>
          snapshotId match {
            case Some(snapshot) =>
              val key = snapshotEntityId(snapshot, id)
              overlay(EntitySnapshotConformanceOverviewCertificateMessage, List(key), List(FieldMessage), language).map(_.get((key, FieldMessage)))
            case None =>
              overlay(EntityConformanceOverviewCertificateMessage, List(id.toString), List(FieldMessage), language).map(_.get((id.toString, FieldMessage)))
          }
        case None => Future.successful(None)
      }
    } yield CertificateTexts(title, message)
  }

  /**
   * The translated texts to present for specification groups, by group ID (see `domainTexts`).
   */
  def specificationGroupTexts(groupIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, SpecificationGroupTexts]] = {
    entityTexts(groupIds, snapshotId, language, EntitySpecificationGroup, EntitySnapshotSpecificationGroup, SpecificationGroupFields)(specificationGroupTextsOf)
  }

  /** The same as `specificationGroupTexts` but as an action, to be composed in the transaction of a caller. */
  def specificationGroupTextsAction(groupIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, SpecificationGroupTexts]] = {
    entityTextsAction(groupIds, snapshotId, language, EntitySpecificationGroup, EntitySnapshotSpecificationGroup, SpecificationGroupFields)(specificationGroupTextsOf)
  }

  private def specificationGroupTextsOf(translations: EntityFieldTexts, key: String): Option[SpecificationGroupTexts] = {
    val texts = SpecificationGroupTexts(translations.get((key, FieldShortName)), translations.get((key, FieldFullName)), translations.get((key, FieldDescription)))
    if (texts.shortName.isEmpty && texts.fullName.isEmpty && texts.description.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for specifications, by specification ID (see `domainTexts`).
   */
  def specificationTexts(specificationIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, SpecificationTexts]] = {
    entityTexts(specificationIds, snapshotId, language, EntitySpecification, EntitySnapshotSpecification, SpecificationFields)(specificationTextsOf)
  }

  /** The same as `specificationTexts` but as an action, to be composed in the transaction of a caller. */
  def specificationTextsAction(specificationIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, SpecificationTexts]] = {
    entityTextsAction(specificationIds, snapshotId, language, EntitySpecification, EntitySnapshotSpecification, SpecificationFields)(specificationTextsOf)
  }

  private def specificationTextsOf(translations: EntityFieldTexts, key: String): Option[SpecificationTexts] = {
    val texts = SpecificationTexts(translations.get((key, FieldShortName)), translations.get((key, FieldFullName)), translations.get((key, FieldDescription)), translations.get((key, FieldDocumentation)))
    if (texts.shortName.isEmpty && texts.fullName.isEmpty && texts.description.isEmpty && texts.documentation.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for actors, by actor ID (see `domainTexts`).
   */
  def actorTexts(actorIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, ActorTexts]] = {
    entityTexts(actorIds, snapshotId, language, EntityActor, EntitySnapshotActor, ActorFields)(actorTextsOf)
  }

  /** The same as `actorTexts` but as an action, to be composed in the transaction of a caller. */
  def actorTextsAction(actorIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, ActorTexts]] = {
    entityTextsAction(actorIds, snapshotId, language, EntityActor, EntitySnapshotActor, ActorFields)(actorTextsOf)
  }

  private def actorTextsOf(translations: EntityFieldTexts, key: String): Option[ActorTexts] = {
    val texts = ActorTexts(translations.get((key, FieldName)), translations.get((key, FieldDescription)), translations.get((key, FieldDocumentation)))
    if (texts.name.isEmpty && texts.description.isEmpty && texts.documentation.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for endpoint parameters, by parameter ID. The allowed values of each parameter are
   * needed to look up the translations of their labels (a map from parameter ID to the values).
   */
  def parameterTexts(allowedValuesByParameter: Map[Long, List[String]], language: Option[String], entityType: String = EntityEndpointParameter): Future[Map[Long, ParameterTexts]] = {
    if (language.isEmpty || allowedValuesByParameter.isEmpty) {
      Future.successful(Map.empty)
    } else {
      val fields = List(FieldName, FieldDescription) ++ allowedValuesByParameter.values.flatten.map(AllowedValueTranslations.storedField)
      overlay(entityType, allowedValuesByParameter.keys.map(_.toString), fields, language.get).map { translations =>
        allowedValuesByParameter.flatMap { case (id, values) =>
          val key = id.toString
          val labels = values.flatMap { value =>
            val field = AllowedValueTranslations.storedField(value)
            translations.get((key, field)).map(field -> _)
          }.toMap
          val texts = ParameterTexts(translations.get((key, FieldName)), translations.get((key, FieldDescription)), labels)
          if (texts.name.isEmpty && texts.description.isEmpty && texts.allowedValueLabels.isEmpty) None else Some(id -> texts)
        }
      }
    }
  }

  /**
   * Present organisation property definitions in a language: the definitions for which there are translations (name,
   * description and labels of allowed values) are returned, translated, by their ID. Definitions without any
   * translation are not returned. Keys (used for prerequisites and tests) are never translated.
   */
  def translateOrganisationParameters(parameters: Iterable[OrganisationParameters], language: Option[String]): Future[Map[Long, OrganisationParameters]] = {
    val allowedValuesById = parameters.map(p => p.id -> AllowedValueTranslations.parseAllowedValues(p.allowedValues).map(_.key)).toMap
    parameterTexts(allowedValuesById, language, EntityOrganisationParameter).map { texts =>
      parameters.flatMap { parameter =>
        texts.get(parameter.id).map { parameterTexts =>
          parameter.id -> parameter.copy(
            name = parameterTexts.name.getOrElse(parameter.name),
            description = parameterTexts.description.orElse(parameter.description),
            allowedValues = AllowedValueTranslations.translateAllowedValues(parameter.allowedValues, parameterTexts.allowedValueLabels)
          )
        }
      }.toMap
    }
  }

  /**
   * Present system property definitions in a language (see `translateOrganisationParameters`).
   */
  def translateSystemParameters(parameters: Iterable[SystemParameters], language: Option[String]): Future[Map[Long, SystemParameters]] = {
    val allowedValuesById = parameters.map(p => p.id -> AllowedValueTranslations.parseAllowedValues(p.allowedValues).map(_.key)).toMap
    parameterTexts(allowedValuesById, language, EntitySystemParameter).map { texts =>
      parameters.flatMap { parameter =>
        texts.get(parameter.id).map { parameterTexts =>
          parameter.id -> parameter.copy(
            name = parameterTexts.name.getOrElse(parameter.name),
            description = parameterTexts.description.orElse(parameter.description),
            allowedValues = AllowedValueTranslations.translateAllowedValues(parameter.allowedValues, parameterTexts.allowedValueLabels)
          )
        }
      }.toMap
    }
  }

  /**
   * The translated texts to present for test suites, by test suite ID (see `domainTexts`).
   */
  def testSuiteTexts(testSuiteIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, TestSuiteTexts]] = {
    entityTexts(testSuiteIds, snapshotId, language, EntityTestSuite, EntitySnapshotTestSuite, TestSuiteFields)(testSuiteTextsOf)
  }

  /** The same as `testSuiteTexts` but as an action, to be composed in the transaction of a caller. */
  def testSuiteTextsAction(testSuiteIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, TestSuiteTexts]] = {
    entityTextsAction(testSuiteIds, snapshotId, language, EntityTestSuite, EntitySnapshotTestSuite, TestSuiteFields)(testSuiteTextsOf)
  }

  private def testSuiteTextsOf(translations: EntityFieldTexts, key: String): Option[TestSuiteTexts] = {
    val texts = TestSuiteTexts(translations.get((key, FieldName)), translations.get((key, FieldDescription)), translations.get((key, FieldDocumentation)), translations.get((key, FieldSpecDescription)))
    if (texts.name.isEmpty && texts.description.isEmpty && texts.documentation.isEmpty && texts.specDescription.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for test case groups, by group ID (for the groups of a conformance snapshot, the
   * ID in the snapshot). Texts that are absent apply as stored.
   */
  def groupTexts(groupIds: Iterable[Long], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, TestCaseGroupTexts]] = {
    entityTexts(groupIds, snapshotId, language, EntityTestCaseGroup, EntitySnapshotTestCaseGroup, TestCaseGroupFields)(testCaseGroupTextsOf)
  }

  private def testCaseGroupTextsOf(translations: EntityFieldTexts, key: String): Option[TestCaseGroupTexts] = {
    val texts = TestCaseGroupTexts(translations.get((key, FieldName)), translations.get((key, FieldDescription)))
    if (texts.name.isEmpty && texts.description.isEmpty) None else Some(texts)
  }

  /**
   * The translated texts to present for test cases, by test case ID. The tags of each test case (as recorded) are needed
   * to look up the translations of their names and descriptions (a map from test case ID to the tags).
   */
  def testCaseTexts(tagsByTestCase: Map[Long, Option[String]], snapshotId: Option[Long], language: Option[String]): Future[Map[Long, TestCaseTexts]] = {
    if (language.isEmpty || tagsByTestCase.isEmpty) {
      Future.successful(Map.empty)
    } else {
      val request = testCaseTextsRequest(tagsByTestCase, snapshotId)
      overlay(request.entityType, tagsByTestCase.keys.map(request.keyOf), request.fields, language.get).map(request.build)
    }
  }

  /** The same as `testCaseTexts` but as an action, to be composed in the transaction of a caller. */
  def testCaseTextsAction(tagsByTestCase: Map[Long, Option[String]], snapshotId: Option[Long], language: Option[String]): DBIO[Map[Long, TestCaseTexts]] = {
    if (language.isEmpty || tagsByTestCase.isEmpty) {
      DBIO.successful(Map.empty)
    } else {
      val request = testCaseTextsRequest(tagsByTestCase, snapshotId)
      overlayAction(request.entityType, tagsByTestCase.keys.map(request.keyOf), request.fields, language.get).map(request.build)
    }
  }

  private def testCaseTextsRequest(tagsByTestCase: Map[Long, Option[String]], snapshotId: Option[Long]): TestCaseTextsRequest = {
    val (entityType, keyOf) = snapshotId match {
      case Some(snapshot) => (EntitySnapshotTestCase, (id: Long) => snapshotEntityId(snapshot, id))
      case None => (EntityTestCase, (id: Long) => id.toString)
    }
    val tagFields = tagsByTestCase.map { case (id, tags) => id -> TagTranslations.fieldsFor(TagTranslations.parseTags(tags)) }
    val fields = List(FieldName, FieldDescription, FieldDocumentation, FieldSpecDescription) ++ tagFields.values.flatten
    TestCaseTextsRequest(entityType, keyOf, fields, translations => {
      tagsByTestCase.keys.flatMap { id =>
        val key = keyOf(id)
        val tagTexts = tagFields(id).flatMap(field => translations.get((key, field)).map(field -> _)).toMap
        val texts = TestCaseTexts(translations.get((key, FieldName)), translations.get((key, FieldDescription)), translations.get((key, FieldDocumentation)), translations.get((key, FieldSpecDescription)), tagTexts)
        if (texts.name.isEmpty && texts.description.isEmpty && texts.documentation.isEmpty && texts.specDescription.isEmpty && texts.tagTexts.isEmpty) None else Some(id -> texts)
      }.toMap
    })
  }

  /**
   * Presents lists of entities in a language, replacing their names and descriptions with the translations (if any). These
   * are meant for lists that are presented as options (e.g. the filters of test sessions) and keep the order of the
   * input. Nothing is changed (and no query made) if no language is given.
   */
  def translateDomains(domains: List[Domain], snapshotId: Option[Long], language: Option[String]): Future[List[Domain]] = {
    domainTexts(domains.map(_.id), snapshotId, language).map { texts =>
      domains.map { domain =>
        texts.get(domain.id).map { t =>
          domain.copy(shortname = t.shortName.getOrElse(domain.shortname), fullname = t.fullName.getOrElse(domain.fullname), description = t.description.orElse(domain.description))
        }.getOrElse(domain)
      }
    }
  }

  def translateSpecificationGroups(groups: List[SpecificationGroups], snapshotId: Option[Long], language: Option[String]): Future[List[SpecificationGroups]] = {
    specificationGroupTexts(groups.map(_.id), snapshotId, language).map { texts =>
      groups.map { group =>
        texts.get(group.id).map { t =>
          group.copy(shortname = t.shortName.getOrElse(group.shortname), fullname = t.fullName.getOrElse(group.fullname), description = t.description.orElse(group.description))
        }.getOrElse(group)
      }
    }
  }

  /**
   * Presents specifications with the given translated texts (see `specificationTexts`): the order is kept and the
   * specifications without translations are returned as they are.
   */
  def translateSpecifications(specifications: Seq[Specifications], texts: Map[Long, SpecificationTexts]): Seq[Specifications] = {
    if (texts.isEmpty) {
      specifications
    } else {
      specifications.map { specification =>
        texts.get(specification.id).map { t =>
          specification.copy(shortname = t.shortName.getOrElse(specification.shortname), fullname = t.fullName.getOrElse(specification.fullname), description = t.description.orElse(specification.description))
        }.getOrElse(specification)
      }
    }
  }

  /** The same as `translateSpecifications` but looking up the texts, as an action to be composed in the transaction of a caller. */
  def translateSpecificationsAction(specifications: Seq[Specifications], snapshotId: Option[Long], language: Option[String]): DBIO[Seq[Specifications]] = {
    specificationTextsAction(specifications.map(_.id), snapshotId, language).map(translateSpecifications(specifications, _))
  }

  /** Presents the actors in a language (the actors are changed in place, so they must not be shared). */
  def translateActors(actors: List[Actor], snapshotId: Option[Long], language: Option[String]): Future[List[Actor]] = {
    actorTexts(actors.map(_.id), snapshotId, language).map { texts =>
      actors.foreach { actor =>
        texts.get(actor.id).foreach { t =>
          t.name.foreach(actor.name = _)
          t.description.foreach(description => actor.description = Some(description))
        }
      }
      actors
    }
  }

  /** Presents the test suites in a language (the test suites are changed in place, so they must not be shared). */
  def translateTestSuites(testSuites: Iterable[TestSuite], language: Option[String]): Future[Iterable[TestSuite]] = {
    testSuiteTexts(testSuites.map(_.id), None, language).map { texts =>
      testSuites.foreach { testSuite =>
        texts.get(testSuite.id).foreach { t =>
          t.name.foreach { name =>
            testSuite.shortname = name
            testSuite.fullname = name
          }
          t.description.foreach(description => testSuite.description = Some(description))
        }
      }
      testSuites
    }
  }

  def translateTestCases(testCases: List[TestCases], language: Option[String]): Future[List[TestCases]] = {
    testCaseTexts(testCases.map(_.id -> Option.empty[String]).toMap, None, language).map { texts =>
      testCases.map { testCase =>
        texts.get(testCase.id).map { t =>
          testCase.copy(shortname = t.name.getOrElse(testCase.shortname), fullname = t.name.getOrElse(testCase.fullname), description = t.description.orElse(testCase.description))
        }.getOrElse(testCase)
      }
    }
  }

  def translateCommunities(communities: List[Communities], language: Option[String]): Future[List[Communities]] = {
    communityTexts(communities.map(_.id), language).map { texts =>
      communities.map { community =>
        texts.get(community.id).map { t =>
          community.copy(shortname = t.shortName.getOrElse(community.shortname), fullname = t.fullName.getOrElse(community.fullname), description = t.description.orElse(community.description))
        }.getOrElse(community)
      }
    }
  }

  /**
   * The action to delete the recorded translations of tags that a test case no longer has (the result is the number of
   * translations deleted). Call `changed` once the action was committed if any were deleted.
   */
  def pruneTagTranslationsAction(testCaseId: Long, tagsJson: Option[String]): DBIO[Int] = {
    val current = TagTranslations.fieldsFor(TagTranslations.parseTags(tagsJson)).toSet
    PersistenceSchema.dataTranslations
      .filter(_.entityType === EntityTestCase)
      .filter(_.entityId === testCaseId.toString)
      .filter(x => (x.fieldName like (TagTranslations.NameStoredPrefix + "%")) || (x.fieldName like (TagTranslations.DescriptionStoredPrefix + "%")))
      .filterNot(_.fieldName inSet current)
      .delete
  }

  private def entityTexts[T](ids: Iterable[Long], snapshotId: Option[Long], language: Option[String], liveType: String, snapshotType: String, fields: List[String])
                            (build: (EntityFieldTexts, String) => Option[T]): Future[Map[Long, T]] = {
    if (language.isEmpty) {
      Future.successful(Map.empty)
    } else {
      val idSet = ids.toSet
      val (entityType, keyOf) = snapshotId match {
        case Some(snapshot) => (snapshotType, (id: Long) => snapshotEntityId(snapshot, id))
        case None => (liveType, (id: Long) => id.toString)
      }
      overlay(entityType, idSet.map(keyOf), fields, language.get).map { translations =>
        idSet.flatMap(id => build(translations, keyOf(id)).map(id -> _)).toMap
      }
    }
  }

  /** The same as `entityTexts` but as an action, to be composed in the transaction of a caller. */
  private def entityTextsAction[T](ids: Iterable[Long], snapshotId: Option[Long], language: Option[String], liveType: String, snapshotType: String, fields: List[String])
                                  (build: (EntityFieldTexts, String) => Option[T]): DBIO[Map[Long, T]] = {
    if (language.isEmpty) {
      DBIO.successful(Map.empty)
    } else {
      val idSet = ids.toSet
      val (entityType, keyOf) = snapshotId match {
        case Some(snapshot) => (snapshotType, (id: Long) => snapshotEntityId(snapshot, id))
        case None => (liveType, (id: Long) => id.toString)
      }
      overlayAction(entityType, idSet.map(keyOf), fields, language.get).map { translations =>
        idSet.flatMap(id => build(translations, keyOf(id)).map(id -> _)).toMap
      }
    }
  }

  /**
   * The action to delete all translations of several entities of a type. Call `changed` once the action was committed.
   */
  def deleteAction(entityType: String, entityIds: Iterable[String]): DBIO[_] = {
    PersistenceSchema.dataTranslations
      .filter(_.entityType === entityType)
      .filter(_.entityId inSet entityIds.toSet)
      .delete
  }

  /**
   * The action to delete the recorded label translations of values that are no longer allowed for an entity (the result
   * is the number of translations deleted). Call `changed` once the action was committed if any were deleted.
   */
  def pruneAllowedValueLabelsAction(entityType: String, entityId: String, allowedValues: Iterable[String]): DBIO[Int] = {
    val current = allowedValues.map(AllowedValueTranslations.storedField).toSet
    PersistenceSchema.dataTranslations
      .filter(_.entityType === entityType)
      .filter(_.entityId === entityId)
      .filter(_.fieldName like (AllowedValueTranslations.StoredPrefix + "%"))
      .filterNot(_.fieldName inSet current)
      .delete
  }

  /**
   * The action to copy the translations of live entities to entities of another type (e.g. for a conformance snapshot).
   * The mapping is from the live entity ID to the ID of the copy. Call `changed` for the target type once committed.
   */
  def copyAction(fromType: String, toType: String, idMapping: Map[String, String], excludeFields: Set[String] = Set.empty): DBIO[_] = {
    if (idMapping.isEmpty) {
      DBIO.successful(())
    } else {
      for {
        rows <- PersistenceSchema.dataTranslations
          .filter(_.entityType === fromType)
          .filter(_.entityId inSet idMapping.keySet)
          .result
        _ <- PersistenceSchema.dataTranslations ++= rows.filterNot(row => excludeFields.contains(row.fieldName)).map(row => DataTranslations(0L, toType, idMapping(row.entityId), row.fieldName, row.language, row.value))
      } yield ()
    }
  }

  /**
   * The action to delete the translations of all entities of a type whose ID starts with a prefix (e.g. those of a
   * conformance snapshot). Call `changed` once the action was committed.
   */
  def deleteByPrefixAction(entityType: String, prefix: String): DBIO[_] = {
    PersistenceSchema.dataTranslations
      .filter(_.entityType === entityType)
      .filter(_.entityId like (prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"))
      .delete
  }

  /**
   * Whether the recorded translations of an entity type are to be loaded for editing: only if translations are enabled,
   * except for types that are always editable (language names).
   */
  private def editable(entityType: String): Boolean = {
    enabled || DataTranslationManager.AlwaysEditableTypes.contains(entityType)
  }

  /**
   * All translations of an entity (field to language to text), for editing. Empty (without any query) if translations
   * are not enabled: recorded translations are kept but neither shown nor exposed.
   */
  def getAll(entityType: String, entityId: String): Future[FieldTranslations] = {
    if (!editable(entityType)) {
      Future.successful(Map.empty)
    } else DB.run(
      PersistenceSchema.dataTranslations
        .filter(_.entityType === entityType)
        .filter(_.entityId === entityId)
        .result
    ).map { rows =>
      rows.groupBy(_.fieldName).map(entry => entry._1 -> entry._2.map(row => row.language -> row.value).toMap)
    }
  }

  /**
   * The translations of several entities of a type: entity ID to field to language to text. Entities without
   * translations are absent. Empty (without any query) if translations are not enabled.
   */
  def getAllOf(entityType: String, entityIds: Iterable[String]): Future[EntityTranslations[String]] = {
    if (!editable(entityType)) {
      Future.successful(Map.empty)
    } else {
      getAllOfForExport(entityType, entityIds)
    }
  }

  /**
   * The translations of several entities of a type as recorded, whether translations are enabled or not. For export
   * only: the archive is authoritative on import, so an export made while translations are off must keep them.
   */
  def getAllOfForExport(entityType: String, entityIds: Iterable[String]): Future[EntityTranslations[String]] = {
    if (entityIds.isEmpty) {
      Future.successful(Map.empty)
    } else {
      DB.run(
        PersistenceSchema.dataTranslations
          .filter(_.entityType === entityType)
          .filter(_.entityId inSet entityIds.toSet)
          .result
      ).map { rows =>
        rows.groupBy(_.entityId).map(entity =>
          entity._1 -> entity._2.groupBy(_.fieldName).map(field => field._1 -> field._2.map(row => row.language -> row.value).toMap)
        )
      }
    }
  }

  /**
   * The translations of all entities of a type: entity ID to field to language to text. Empty (without any query) if
   * translations are not enabled.
   */
  def getAllOfType(entityType: String): Future[EntityTranslations[String]] = {
    if (!editable(entityType)) {
      Future.successful(Map.empty)
    } else DB.run(
      PersistenceSchema.dataTranslations
        .filter(_.entityType === entityType)
        .result
    ).map { rows =>
      rows.groupBy(_.entityId).map(entity =>
        entity._1 -> entity._2.groupBy(_.fieldName).map(field => field._1 -> field._2.map(row => row.language -> row.value).toMap)
      )
    }
  }

  /**
   * The action to replace the translations of the given fields of an entity (field to language to text). The
   * translations of a field are replaced as a whole and fields that are not listed are not touched. Blank texts are
   * not recorded. Call `changed` once the action was committed.
   */
  def replaceAction(entityType: String, entityId: String, translations: FieldTranslations): DBIO[_] = {
    val actions = translations.toList.map { case (field, values) =>
      for {
        _ <- PersistenceSchema.dataTranslations
          .filter(_.entityType === entityType)
          .filter(_.entityId === entityId)
          .filter(_.fieldName === field)
          .delete
        _ <- PersistenceSchema.dataTranslations ++= values.toList.filter(_._2.trim.nonEmpty).map(entry => DataTranslations(0L, entityType, entityId, field, entry._1, entry._2))
      } yield ()
    }
    DBIO.seq(actions: _*).transactionally
  }

  /**
   * The action to record the texts of an entity that are managed by a TDL (references to translation bundles or localised
   * files): the translations of each of these fields are replaced as a whole (they are deleted if there are none anymore)
   * whereas those of other fields (e.g. added by users) are not touched. Translations that are not valid (e.g. too long)
   * are not recorded. Call `changed` once the action was committed.
   */
  def replaceManagedAction(entityType: String, entityId: String, texts: TdlTexts): DBIO[_] = {
    if (texts.isEmpty) {
      DBIO.successful(())
    } else {
      val toRecord: FieldTranslations = texts.managedFields.toList.flatMap { field =>
        val values = texts.translations.getOrElse(field, Map.empty[String, String])
        DataTranslationRegistry.prepare(entityType, Map(field -> values)) match {
          case Right(prepared) => prepared.toList
          case Left(error) =>
            logger.warn("Translations of field [" + field + "] of an entity of type [" + entityType + "] were not recorded (" + error + ")")
            List(field -> Map.empty[String, String])
        }
      }.toMap
      // Tag fields are given in their edit form and recorded in their stored form.
      replaceAction(entityType, entityId, TagTranslations.toStored(toRecord))
    }
  }

  /**
   * The action to make the given translations (field to language to text) the only ones of an entity (e.g. on import,
   * where the archive is authoritative): the translations of all other fields are deleted, except those of the fields
   * to keep. Fields for allowed value labels and test case tags are accepted in their edit form (`allowedValue:<value>`,
   * `tagName:<name>`, `tagDescription:<name>`) and recorded in their stored form. Call `changed` once the action was
   * committed.
   */
  def setAllAction(entityType: String, entityId: String, translations: FieldTranslations, keepFields: Set[String] = Set.empty): DBIO[_] = {
    val stored = TagTranslations.toStored(AllowedValueTranslations.toStored(translations))
    for {
      _ <- PersistenceSchema.dataTranslations
        .filter(_.entityType === entityType)
        .filter(_.entityId === entityId)
        .filterNot(_.fieldName inSet keepFields)
        .delete
      _ <- replaceAction(entityType, entityId, stored.filterNot(entry => keepFields.contains(entry._1)))
    } yield ()
  }

  /**
   * Replace the translations of the given fields of an entity.
   */
  def replace(entityType: String, entityId: String, translations: FieldTranslations): Future[Unit] = {
    DB.run(replaceAction(entityType, entityId, translations)).flatMap(_ => changed(entityType, Some(entityId)))
  }

  /**
   * Delete all translations of an entity (e.g. because the entity was deleted).
   */
  def deleteFor(entityType: String, entityId: String): Future[Unit] = {
    DB.run(
      PersistenceSchema.dataTranslations
        .filter(_.entityType === entityType)
        .filter(_.entityId === entityId)
        .delete
    ).flatMap(_ => changed(entityType, Some(entityId)))
  }

  /**
   * Record that translations changed: cached translations are dropped and, for the user-defined languages, the names
   * of the languages in use are loaded again.
   */
  def changed(entityType: String, entityId: Option[String]): Future[Unit] = {
    generation.incrementAndGet()
    cache.asMap().keySet().removeIf(key => key.entityType == entityType && entityId.forall(_ == key.entityId))
    if (entityType == EntityLanguage) reloadLanguageNames() else Future.successful(())
  }

  /**
   * Load the names of the user-defined languages and make them part of the texts of every language. This is to be called
   * at startup and is done after every change.
   */
  def reloadLanguageNames(): Future[Unit] = {
    DB.run(
      PersistenceSchema.dataTranslations
        .filter(_.entityType === EntityLanguage)
        .filter(_.fieldName === FieldName)
        .result
    ).map { rows =>
      i18nManager.setLanguageNames(rows.map(row => (row.entityId, row.language, row.value)).toList)
    }
  }

}
