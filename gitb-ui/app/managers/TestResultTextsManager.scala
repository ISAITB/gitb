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
import models.TestResult
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import play.api.libs.json.{JsObject, JsString, Json}
import utils.TimeUtil

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.sql.Timestamp
import java.util.concurrent.TimeUnit
import javax.inject.{Inject, Singleton}
import scala.concurrent.duration._
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

object TestResultTextsManager {

  /** The field of a set of texts with the (translated) name of the domain. */
  val FieldDomain = "domain"
  /** The field of a set of texts with the (translated) name of the specification (prefixed with that of its group if it has one). */
  val FieldSpecification = "specification"
  /** The field of a set of texts with the (translated) name of the actor. */
  val FieldActor = "actor"
  /** The field of a set of texts with the (translated) name of the test suite. */
  val FieldTestSuite = "testSuite"
  /** The field of a set of texts with the (translated) name of the test case. */
  val FieldTestCase = "testCase"

  /** The recorded texts of a test session: a map from the language to the translated texts by field. */
  type Texts = Map[String, Map[String, String]]

  /** A set of texts that was recorded: its hash (the key of the cache of IDs) and ID. */
  case class RecordedTexts(hash: String, id: Long)

  private val MaxCachedEntries = 5000
  /** How long the ID of a set is cached, i.e. how often a set that keeps being used is marked as used. */
  private val TouchInterval = 12.hours
  /** The time for which a set must be unused before it is considered for deletion (much longer than `TouchInterval`). */
  private val GracePeriod = 30.days
  /** The number of candidate sets checked at a time (each check scans the test sessions). */
  private val ChunkSize = 5000

}

/**
 * Manages the translations of the names that are cached in the records of test sessions (the "what" that was tested).
 * These names (domain, specification, actor, test suite and test case) are deliberately not updated when the entities are
 * changed, so that a test session always reflects what was tested at the time. Their translations are recorded in the
 * same way: when a session is created, the translations that exist at this time are recorded as a "set of texts" that
 * is referred to by the session. Sets are immutable and shared by all sessions with the same texts (identified by a hash
 * of their content), so that a session needs only a single additional value and the table of sessions needs no joins to
 * be presented.
 *
 * A name is presented in a language as its recorded translation to this language if there is one, otherwise as the
 * name cached with the session. As the recorded name is in the language that was the default when the session was
 * created, the translations to the current default language are applied as well (they would otherwise be ignored if the
 * default language is changed). Sessions without a set (e.g. created while translations were not enabled or when there
 * were none) show their cached names. The name of the community is kept in line with the community (it is updated when
 * it changes) and is therefore translated live.
 */
@Singleton
class TestResultTextsManager @Inject() (dbConfigProvider: DatabaseConfigProvider,
                                        dataTranslationManager: DataTranslationManager,
                                        i18nManager: I18nManager)
                                       (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import TestResultTextsManager._
  import dbConfig.profile.api._

  private val LOGGER = LoggerFactory.getLogger(classOf[TestResultTextsManager])

  // Sets are immutable, so the content of the caches never needs invalidation. The IDs of sets that are used expire so that
  // the sets are marked as used again (a set that is not used for a long time may be deleted by the cleanup of unused sets).
  private val idByHash: Cache[String, java.lang.Long] = Caffeine.newBuilder().maximumSize(MaxCachedEntries).expireAfterWrite(TouchInterval.toMillis, TimeUnit.MILLISECONDS).build[String, java.lang.Long]()
  private val textsById: Cache[java.lang.Long, Texts] = Caffeine.newBuilder().maximumSize(MaxCachedEntries).build[java.lang.Long, Texts]()

  /**
   * The action that records the translations that currently exist for the names of a test session, returning the set of
   * texts to refer to (none if there are no translations to record). It is meant to be composed in the transaction that
   * creates the test session, so that the set is only recorded if the session is (all lookups are actions, so that no other
   * connection is needed). After the transaction was committed, `cacheRecorded` must be called with the result. A failure to
   * record the texts never prevents a session from being created.
   *
   * @param groupName The (stored) short name of the specification's group, if it has one.
   * @param specificationName The (stored) short name of the specification itself (without its group).
   */
  def recordAction(domainId: Long, groupId: Option[Long], groupName: Option[String], specificationId: Long, specificationName: String, actorId: Long, testSuiteId: Long, testCaseId: Long): DBIO[Option[RecordedTexts]] = {
    if (!dataTranslationManager.enabled) {
      DBIO.successful(None)
    } else {
      // The texts of the default language are the stored ones, so only the other languages need to be looked up.
      val languages = i18nManager.availableLanguages().filter(_ != i18nManager.defaultLanguage()).sorted
      DBIO.sequence(languages.map { language =>
        val lang = Some(language)
        for {
          domain <- dataTranslationManager.domainTextsAction(List(domainId), None, lang)
          group <- groupId.map(id => dataTranslationManager.specificationGroupTextsAction(List(id), None, lang)).getOrElse(DBIO.successful(Map.empty[Long, DataTranslationManager.SpecificationGroupTexts]))
          specification <- dataTranslationManager.specificationTextsAction(List(specificationId), None, lang)
          actor <- dataTranslationManager.actorTextsAction(List(actorId), None, lang)
          testSuite <- dataTranslationManager.testSuiteTextsAction(List(testSuiteId), None, lang)
          testCase <- dataTranslationManager.testCaseTextsAction(Map(testCaseId -> None), None, lang)
        } yield {
          val groupTranslation = group.get(groupId.getOrElse(-1L)).flatMap(_.shortName)
          val specificationTranslation = specification.get(specificationId).flatMap(_.shortName)
          val translatedSpecification = if (groupTranslation.isEmpty && specificationTranslation.isEmpty) {
            None
          } else {
            val translatedName = specificationTranslation.getOrElse(specificationName)
            Some(groupName.map(name => groupTranslation.getOrElse(name) + " - " + translatedName).getOrElse(translatedName))
          }
          val fields = List(
            domain.get(domainId).flatMap(_.shortName).map(FieldDomain -> _),
            translatedSpecification.map(FieldSpecification -> _),
            actor.get(actorId).flatMap(_.name).map(FieldActor -> _),
            testSuite.get(testSuiteId).flatMap(_.name).map(FieldTestSuite -> _),
            testCase.get(testCaseId).flatMap(_.name).map(FieldTestCase -> _)
          ).flatten
          language -> fields.sortBy(_._1)
        }
      }).flatMap { translations =>
        val recorded = translations.filter(_._2.nonEmpty)
        if (recorded.isEmpty) {
          DBIO.successful(None)
        } else {
          // Canonical text (sorted languages and fields) so that equal texts have the same hash.
          val text = Json.stringify(JsObject(recorded.map { case (language, fields) =>
            language -> JsObject(fields.map { case (field, value) => field -> JsString(value) })
          }))
          idOfTextsAction(text).map(Some(_))
        }
      }.asTry.map {
        case Success(recorded) => recorded
        case Failure(e) =>
          LOGGER.warn("Unable to record the translated names of a test session", e)
          None
      }
    }
  }

  /**
   * Remembers the ID of a set that was recorded by `recordAction`. This must only be done once the transaction in which it
   * was recorded has been committed, so that the cache never refers to a set that was rolled back.
   */
  def cacheRecorded(recorded: RecordedTexts): Unit = {
    // An entry that is already cached must not be replaced as this would postpone its expiry, which is when the set is marked as used again.
    idByHash.asMap().putIfAbsent(recorded.hash, Long.box(recorded.id))
  }

  /**
   * Presents the names of test sessions in a language (see the class description). The sessions are returned as they are
   * if translations are not enabled.
   */
  def translate(results: List[TestResult], language: String): Future[List[TestResult]] = {
    if (!dataTranslationManager.enabled || results.isEmpty) {
      Future.successful(results)
    } else {
      for {
        sets <- loadTexts(results.flatMap(_.textsId).toSet)
        communities <- dataTranslationManager.communityTexts(results.flatMap(_.communityId), Some(language))
      } yield {
        results.map { result =>
          val texts = result.textsId.flatMap(sets.get).flatMap(_.get(language)).getOrElse(Map.empty)
          result.copy(
            community = result.communityId.flatMap(communities.get).flatMap(_.shortName).orElse(result.community),
            domain = texts.get(FieldDomain).orElse(result.domain),
            specification = texts.get(FieldSpecification).orElse(result.specification),
            actor = texts.get(FieldActor).orElse(result.actor),
            testSuite = texts.get(FieldTestSuite).orElse(result.testSuite),
            testCase = texts.get(FieldTestCase).orElse(result.testCase)
          )
        }
      }
    }
  }

  /** Presents the names of a single test session (see `translate`). */
  def translate(result: Option[TestResult], language: String): Future[Option[TestResult]] = {
    translate(result.toList, language).map(_.headOption)
  }

  /**
   * The ID of the set with the given texts, recording the set if it does not exist. Using a set marks it as used, which is
   * what protects it from the cleanup of unused sets (see `deleteUnusedTexts`): a set is only used by a session after having
   * been marked as used within the last `TouchInterval` (the lifetime of the cache of IDs), which is much shorter than the
   * period after which an unreferenced set may be deleted.
   */
  private def idOfTextsAction(text: String): DBIO[RecordedTexts] = {
    val hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)).map("%02x".format(_)).mkString
    Option(idByHash.getIfPresent(hash)).map(_.longValue()) match {
      case Some(id) => DBIO.successful(RecordedTexts(hash, id))
      case None =>
        // A single statement inserts the set or, if it exists, marks it as used. This is done in SQL as an upsert is the only
        // way to avoid deadlocks between concurrent transactions recording the same set (with a separate insert, the
        // transactions that fail on the unique key hold a shared lock on the existing row that they then need to upgrade).
        // Whether the set exists is also decided at the time of the statement, so a set that was deleted by the cleanup of
        // unused sets in the meantime is simply recorded again.
        val now = TimeUtil.getCurrentTimestamp()
        sqlu"""INSERT INTO testresulttexts (hash, texts, last_used) VALUES ($hash, $text, $now)
               ON DUPLICATE KEY UPDATE last_used = $now, id = LAST_INSERT_ID(id)"""
          .andThen(sql"SELECT LAST_INSERT_ID()".as[Long].head)
          .map(RecordedTexts(hash, _))
    }
  }

  /**
   * Deletes the sets of texts that are no longer referenced by any test session (the number deleted is returned).
   *
   * Only sets not used for `GracePeriod` are considered, so most of the time there is nothing to check and `testresults`
   * (which has no index on the reference) is not read. For these candidates a single scan of `testresults` finds the ones
   * that are still referenced: these are marked as used again (so as not to be checked again for a while) and the others
   * are deleted. The condition on the last used time is evaluated again by the database when deleting, so a set that is
   * used by a new session in the meantime is never deleted (see `idOfTextsAction`).
   */
  def deleteUnusedTexts(): Future[Int] = {
    val cutoff = new Timestamp(System.currentTimeMillis() - GracePeriod.toMillis)
    DB.run(PersistenceSchema.testResultTexts.filter(_.lastUsed < cutoff).map(_.id).result).flatMap { candidates =>
      candidates.grouped(ChunkSize).foldLeft(Future.successful(0)) { (previous, chunk) =>
        previous.flatMap(total => deleteUnusedTextsOfChunk(chunk, cutoff).map(total + _))
      }
    }
  }

  private def deleteUnusedTextsOfChunk(chunk: Seq[Long], cutoff: Timestamp): Future[Int] = {
    for {
      referenced <- DB.run(PersistenceSchema.testResults.filter(_.textsId inSet chunk).map(_.textsId).distinct.result)
      referencedIds = referenced.flatten.toSet
      unreferencedIds = chunk.filterNot(referencedIds.contains)
      // Marking the sets that are still used and deleting the others is done in a single transaction (the scan of the
      // test results above is not, so as not to keep a transaction open while reading a large table).
      deleted <- DB.run((for {
        _ <- if (referencedIds.nonEmpty) {
          PersistenceSchema.testResultTexts.filter(_.id inSet referencedIds).map(_.lastUsed).update(TimeUtil.getCurrentTimestamp())
        } else {
          DBIO.successful(0)
        }
        deleted <- if (unreferencedIds.nonEmpty) {
          PersistenceSchema.testResultTexts.filter(_.id inSet unreferencedIds).filter(_.lastUsed < cutoff).delete
        } else {
          DBIO.successful(0)
        }
      } yield deleted).transactionally)
    } yield {
      unreferencedIds.foreach(id => textsById.invalidate(Long.box(id)))
      deleted
    }
  }

  private def loadTexts(ids: Set[Long]): Future[Map[Long, Texts]] = {
    val known = ids.flatMap(id => Option(textsById.getIfPresent(Long.box(id))).map(id -> _)).toMap
    val missing = ids -- known.keys
    if (missing.isEmpty) {
      Future.successful(known)
    } else {
      DB.run(PersistenceSchema.testResultTexts.filter(_.id inSet missing).result).map { rows =>
        val loaded = rows.map { row =>
          // A set that cannot be read (e.g. one recorded in a format that is not supported) is presented as having no texts.
          val texts = Try(Json.parse(row.texts)).toOption.flatMap(_.validate[Texts].asOpt).getOrElse {
            LOGGER.warn("Ignoring the unreadable translated texts of test sessions with the set of texts [{}]", row.id)
            Map.empty[String, Map[String, String]]
          }
          textsById.put(Long.box(row.id), texts)
          row.id -> texts
        }.toMap
        known ++ loaded
      }
    }
  }

}
