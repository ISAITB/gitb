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

import actors.events.{ConformanceStatementSucceededEvent, ConformanceStatementUpdatedEvent}
import com.gitb.tr.TestResultType
import config.Configurations
import exceptions.{ErrorCodes, UserException}
import managers.ConformanceManager._
import managers.translations.TagTranslations
import managers.translations.Translations.{EntityTranslations, FieldTranslations}
import managers.triggers.TriggerHelper
import models.Enums.{ConformanceStatementItemType, OrganizationType, TestResultStatus, UserRole}
import models.snapshot._
import models.statement.{ArchivedStatements, AvailableStatementsSearchCriteria, ConformanceItemTreeData, ConformanceStatementResults, ConformanceStatementSearchCriteria, ConformanceStatementTestSearchCriteria, TestCaseTagInfo}
import models.{FileInfo, PagingStatus, _}
import org.apache.commons.lang3.Strings
import org.apache.pekko.NotUsed
import org.apache.pekko.stream.scaladsl.Source
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import play.api.libs.json.JsBoolean
import slick.jdbc.{ResultSetConcurrency, ResultSetType}
import slick.lifted.{Query, Rep}
import utils.TimeUtil.dateFromFilterString
import utils.{CryptoUtil, HtmlUtil, MimeUtil, RepositoryUtils, TimeUtil}

import java.io.File
import java.sql.Timestamp
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import models.statement.TestSuiteMinimalInformation

object ConformanceManager {

	// The number of streamed conformance statement results whose texts are translated together.
	private val StreamChunkSize = 500

	/**
	 * The snapshots of a community with its latest status label. For users the labels are those to present (see
	 * ConformanceManager.translateSnapshotLabels) and there are no translations. For administrators the labels are the
	 * stored ones, with their translations (snapshot ID to field to language to text) and those of the latest status label.
	 */
	case class SnapshotList(snapshots: Seq[ConformanceSnapshot], latestLabel: Option[String], translations: EntityTranslations[Long], latestTranslations: FieldTranslations)

	/** A snapshot with its translations (only for administrators, as for SnapshotList). */
	case class SnapshotWithTranslations(snapshot: ConformanceSnapshot, translations: FieldTranslations)


	private type ConformanceResultFullDbTuple = (
		(Rep[Long], Rep[String]), // Community
		(Rep[Long], Rep[String]), // Organisation
		(Rep[Long], Rep[String], Rep[String], Rep[Option[String]], Rep[Option[String]]), // System
		(Rep[Long], Rep[String], Rep[String], Rep[Option[String]], Rep[Option[String]]), // Domain
		(Rep[Long], Rep[String], Rep[String], Rep[String], Rep[Option[String]], Rep[Option[String]]), // Actor
		(Rep[Long], Rep[String], Rep[String], Rep[Short], Rep[Option[String]], Rep[Option[String]]), // Specification
		(Rep[String], Rep[Option[String]], Rep[Option[Timestamp]], Rep[Option[String]]), // Result
		(Rep[Option[String]], Rep[Option[String]], Rep[Option[Long]], Rep[Option[Short]], Rep[Option[String]], Rep[Option[String]]), // Specification group
		(Rep[Long], Rep[String], Rep[Option[String]], Rep[Boolean], Rep[Boolean], Rep[Option[String]], Rep[Short], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]], Rep[String]), // Test case
		(Rep[Long], Rep[String], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]], Rep[String], Rep[Short]), // Test suite
		(Rep[Option[Long]], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]]) // Test case group
	)
	private type ConformanceResultFullTuple = (
		(Long, String), // Community
		(Long, String), // Organisation
		(Long, String, String, Option[String], Option[String]), // System
		(Long, String, String, Option[String], Option[String]), // Domain
		(Long, String, String, String, Option[String], Option[String]), // Actor
		(Long, String, String, Short, Option[String], Option[String]), // Specification
		(String, Option[String], Option[Timestamp], Option[String]), // Result
		(Option[String], Option[String], Option[Long], Option[Short], Option[String], Option[String]), // Specification group
		(Long, String, Option[String], Boolean, Boolean, Option[String], Short, Option[String], Option[String], Option[String], String), // Test case
		(Long, String, Option[String], Option[String], Option[String], Option[String], String, Short), // Test suite
		(Option[Long], Option[String], Option[String], Option[String]) // Test case group
	)
	private type ConformanceResultFullDbQuery = Query[ConformanceResultFullDbTuple, ConformanceResultFullTuple, Seq]

	private type ConformanceResultDbTuple = (
		(Rep[Long], Rep[String]), // Community
		(Rep[Long], Rep[String]), // Organisation
		(Rep[Long], Rep[String]), // System
		(Rep[Long], Rep[String], Rep[String]), // Domain
		(Rep[Long], Rep[String], Rep[String]), // Actor
		(Rep[Long], Rep[String], Rep[String], Rep[Short]), // Specification
		(Rep[String], Rep[Option[String]], Rep[Option[Timestamp]]), // Result
		(Rep[Option[String]], Rep[Option[String]], Rep[Option[Long]], Rep[Option[Short]]), // Specification group
		(Rep[Boolean], Rep[Boolean], Rep[Option[Long]]) // Test case
	)
	private type ConformanceResultTuple = (
		(Long, String), // Community
		(Long, String), // Organisation
		(Long, String), // System
		(Long, String, String), // Domain
		(Long, String, String), // Actor
		(Long, String, String, Short), // Specification
		(String, Option[String], Option[Timestamp]), // Result
		(Option[String], Option[String], Option[Long], Option[Short]), // Specification group
		(Boolean, Boolean, Option[Long]) // Test case
	)
	private type ConformanceResultDbQuery = Query[ConformanceResultDbTuple, ConformanceResultTuple, Seq]

	private type ConformanceStatusDbTuple = (
		(Rep[Long], Rep[String], Rep[Option[String]], Rep[Boolean], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]], Rep[Short]), // Test suite
		(Rep[Long], Rep[String], Rep[Option[String]], Rep[Boolean], Rep[Boolean], Rep[Boolean], Rep[Option[String]], Rep[Short], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]]), // Test case
		(Rep[Option[Long]], Rep[Option[String]], Rep[Option[String]], Rep[Option[String]]), // Test case group
		(Rep[String], Rep[Option[String]], Rep[Option[String]], Rep[Option[Timestamp]], Rep[Option[Long]]) // Result
	)
	private type ConformanceStatusTuple = (
		(Long, String, Option[String], Boolean, Option[String], Option[String], Option[String], Short), // Test suite
		(Long, String, Option[String], Boolean, Boolean, Boolean, Option[String], Short, Option[String], Option[String], Option[String]), // Test case
		(Option[Long], Option[String], Option[String], Option[String]), // Test case group
		(String, Option[String], Option[String], Option[Timestamp], Option[Long]) // Result
	)
	private type ConformanceStatusDbQuery = Query[ConformanceStatusDbTuple, ConformanceStatusTuple, Seq]

	private type ConformanceStatementDbTuple = (
			(Rep[Long], Rep[String], Rep[Option[String]]), // Domain
			(Rep[Long], Rep[String], Rep[Short], Rep[Option[String]]), // Specification
			(Rep[Option[Long]], Rep[Option[String]], Rep[Option[Short]], Rep[Option[String]]), // Specification group
			(Rep[Long], Rep[String], Rep[String], Rep[Option[String]]),  // Actor
			(Rep[String], Rep[Option[Timestamp]]), // Result
			(Rep[Boolean], Rep[Boolean], Rep[Option[Long]]) // Test case
		)
	private type ConformanceStatementTuple = (
			(Long, String, Option[String]), // Domain
			(Long, String, Short, Option[String]), // Specification
			(Option[Long], Option[String], Option[Short], Option[String]), // Specification group
			(Long, String, String, Option[String]), // Actor
			(String, Option[Timestamp]), // Result
			(Boolean, Boolean, Option[Long]) // Test case
		)
	private type ConformanceStatementDbQuery = Query[ConformanceStatementDbTuple, ConformanceStatementTuple, Seq]

	private class ResultCounter(var failed: Int, var completed: Int, var undefined: Int)
  private case class AvailableConformanceStatementInfo(hasOtherStatements: Boolean, availableStatements: Iterable[ConformanceStatementItem])

	/**
	 * The identifiers of the entities (of conformance statements) whose texts can be translated.
	 */
	private class TranslatableIds {
		val domains = new mutable.LinkedHashSet[Long]()
		val groups = new mutable.LinkedHashSet[Long]()
		val specifications = new mutable.LinkedHashSet[Long]()
		val actors = new mutable.LinkedHashSet[Long]()
	}

	/**
	 * The translated texts of the entities of a set of identifiers.
	 */
	private case class TranslatedTexts(domains: Map[Long, DataTranslationManager.DomainTexts],
																		 groups: Map[Long, DataTranslationManager.SpecificationGroupTexts],
																		 specifications: Map[Long, DataTranslationManager.SpecificationTexts],
																		 actors: Map[Long, DataTranslationManager.ActorTexts]) {
		def isEmpty: Boolean = domains.isEmpty && groups.isEmpty && specifications.isEmpty && actors.isEmpty
	}
}

@Singleton
class ConformanceManager @Inject() (repositoryUtil: RepositoryUtils,
																		domainParameterManager: DomainParameterManager,
																		systemManager: SystemManager,
																		organisationManager: OrganizationManager,
																		repositoryUtils: RepositoryUtils,
																		triggerHelper: TriggerHelper,
																		communityHelper: CommunityHelper,
																		dataTranslationManager: DataTranslationManager,
																		dbConfigProvider: DatabaseConfigProvider)
																	 (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

	import dbConfig.profile.api._

  def getAvailableConformanceStatementIds(domainId: Option[Long], systemId: Long, searchCriteria: AvailableStatementsSearchCriteria, language: Option[String] = None): Future[Iterable[Long]] = {
    getAvailableConformanceStatementsInternal(domainId, systemId, language).map { results =>
      val filteredResults = if (searchCriteria.isApplicable()) {
        filterAvailableStatements(results.availableStatements, searchCriteria, onlyCheckStatus = false)
      } else {
        results.availableStatements
      }
      val collectedActorIds = ListBuffer[Long]()
      collectActorIds(filteredResults, collectedActorIds)
      collectedActorIds.toList
    }
  }

	def getAvailableConformanceStatements(domainId: Option[Long], systemId: Long, searchCriteria: AvailableStatementsSearchCriteria, page: Long, limit: Long, language: Option[String] = None): Future[SearchResult[ConformanceStatementItem]] = {
    getAvailableConformanceStatementsInternal(domainId, systemId, language).map { results =>
      var filteredResults = if (searchCriteria.isApplicable()) {
        filterAvailableStatements(results.availableStatements, searchCriteria, onlyCheckStatus = false)
      } else {
        results.availableStatements
      }
      filteredResults = sortConformanceStatementItems(filteredResults, language)
      val pagingInfo = new PagingStatus(page, limit)
      SearchResult(
        pageStatements(filteredResults, pagingInfo),
        pagingInfo.count,
        Some(() => {
          Map("hasOtherStatements" -> JsBoolean(results.hasOtherStatements))
        })
      )
    }
	}

  private def getAvailableConformanceStatementsInternal(domainId: Option[Long], systemId: Long, language: Option[String]): Future[AvailableConformanceStatementInfo] = {
    getAvailableConformanceStatementsForLanguage(domainId, systemId).flatMap { info =>
      // Present the domains, specification groups and specifications in the language of the request (live data only).
      val ids = new TranslatableIds()
      collectTranslatableIds(info.availableStatements, ids)
      loadTranslatedTexts(ids, None, language).map { texts =>
        if (texts.isEmpty) {
          info
        } else {
          AvailableConformanceStatementInfo(info.hasOtherStatements, info.availableStatements.map(translateAvailableStatementItem(_, texts)))
        }
      }
    }
  }

  /**
   * Collect, in a single pass, the identifiers of the domains, specification groups and specifications of a tree of items.
   */
  private def collectTranslatableIds(items: Iterable[ConformanceStatementItem], ids: TranslatableIds): Unit = {
    items.foreach { item =>
      item.itemType match {
        case ConformanceStatementItemType.DOMAIN => ids.domains += item.id
        case ConformanceStatementItemType.SPECIFICATION_GROUP => ids.groups += item.id
        case ConformanceStatementItemType.SPECIFICATION => ids.specifications += item.id
        case ConformanceStatementItemType.ACTOR => ids.actors += item.id
        case _ => // Nothing to translate.
      }
      item.items.foreach(collectTranslatableIds(_, ids))
    }
  }

  /**
   * Collect, in a single pass, the identifiers of the domains, specification groups and specifications of statements.
   */
  private def collectTranslatableIdsOfStatements(statements: Iterable[ConformanceStatement]): TranslatableIds = {
    val ids = new TranslatableIds()
    statements.foreach { statement =>
      ids.domains += statement.domainId
      ids.specifications += statement.specificationId
      ids.actors += statement.actorId
      statement.specificationGroupId.foreach(ids.groups += _)
    }
    ids
  }

  private def loadTranslatedTexts(ids: TranslatableIds, snapshotId: Option[Long], language: Option[String]): Future[TranslatedTexts] = {
    for {
      domains <- dataTranslationManager.domainTexts(ids.domains, snapshotId, language)
      groups <- dataTranslationManager.specificationGroupTexts(ids.groups, snapshotId, language)
      specifications <- dataTranslationManager.specificationTexts(ids.specifications, snapshotId, language)
      actors <- dataTranslationManager.actorTexts(ids.actors, snapshotId, language)
    } yield TranslatedTexts(domains, groups, specifications, actors)
  }

  private def translateAvailableStatementItem(item: ConformanceStatementItem, texts: TranslatedTexts): ConformanceStatementItem = {
    val children = item.items.map(_.map(translateAvailableStatementItem(_, texts)))
    val (name, description) = item.itemType match {
      case ConformanceStatementItemType.DOMAIN =>
        (texts.domains.get(item.id).flatMap(_.fullName).getOrElse(item.name), texts.domains.get(item.id).flatMap(_.description).orElse(item.description))
      case ConformanceStatementItemType.SPECIFICATION_GROUP =>
        (texts.groups.get(item.id).flatMap(_.fullName).getOrElse(item.name), texts.groups.get(item.id).flatMap(_.description).orElse(item.description))
      case ConformanceStatementItemType.SPECIFICATION =>
        (texts.specifications.get(item.id).flatMap(_.fullName).getOrElse(item.name), texts.specifications.get(item.id).flatMap(_.description).orElse(item.description))
      case ConformanceStatementItemType.ACTOR =>
        (texts.actors.get(item.id).flatMap(_.name).getOrElse(item.name), texts.actors.get(item.id).flatMap(_.description).orElse(item.description))
      case _ => (item.name, item.description)
    }
    ConformanceStatementItem(item.id, name, description, item.reportMetadata, item.itemType, children, item.displayOrder, item.results, item.actorToShow, storedName = storedNameIfTranslated(name, item.name))
  }

  /**
   * The stored name, if it was replaced by a different (translated) one.
   */
  private def storedNameIfTranslated(presented: String, stored: String): Option[String] = {
    if (presented != stored) Some(stored) else None
  }

  private def getAvailableConformanceStatementsForLanguage(domainId: Option[Long], systemId: Long): Future[AvailableConformanceStatementInfo] = {
    DB.run {
      for {
        // Load the actors for which the system already has statements (these will be later skipped).
        actorIdsInExistingStatements <- PersistenceSchema.systemImplementsActors
          .filter(_.systemId === systemId)
          .map(_.actorId)
          .result
          .map(_.toSet)
        // Load the relevant domains.
        domains <- PersistenceSchema.domains
          .filterOpt(domainId)((q, id) => q.id === id)
          .map(x => (x.id, x.fullname, x.description))
          .sortBy(_._2.asc)
          .result
        // Load the relevant specification groups.
        groups <- PersistenceSchema.specificationGroups
          .filterOpt(domainId)((q, id) => q.domain === id)
          .map(x => (x.id, x.fullname, x.description, x.domain, x.displayOrder))
          .sortBy(_._2.asc)
          .result
        // Load the relevant specifications.
        specifications <- PersistenceSchema.specifications
          .filterOpt(domainId)((q, id) => q.domain === id)
          .filter(x => x.hidden === false && x.archived === false)
          .map(x => (x.id, x.fullname, x.description, x.group, x.domain, x.displayOrder))
          .sortBy(_._2.asc)
          .result
        // Load the domain's relevant actors.
        actors <- PersistenceSchema.actors
          .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
          .filter(x => x._1.hidden === false && x._1.archived === false)
          .filterOpt(domainId)((q, id) => q._1.domain === id)
          .map(x => (x._1.id, x._1.name, x._1.desc, x._2.specId, x._1.default))
          .sortBy(_._2.asc)
          .result
        // For the relevant actors check which of them have defined test cases as SUTs.
        actorsWithTestCases <- PersistenceSchema.testCaseHasActors
          .filter(_.actor inSet actors.map(_._1))
          .filter(_.sut)
          .map(_.actor)
          .distinct
          .result
          .map(_.toSet)
        results <- {
          val specificationToVisibleSutActorMap = new mutable.HashMap[Long, mutable.HashSet[Long]]() // Specification ID to actor map (actors that are SUTs and are not set as hidden).
          // Map specifications to actors that are non-visible and SUTs.
          actors.foreach(x => {
            if (actorsWithTestCases.contains(x._1)) {
              var entry = specificationToVisibleSutActorMap.get(x._4)
              if (entry.isEmpty) {
                entry = Some(new mutable.HashSet[Long]())
                specificationToVisibleSutActorMap += (x._4 -> entry.get)
              }
              entry.get += x._1
            }
          })
          val actorMap = new mutable.HashMap[Long, ListBuffer[ConformanceStatementItem]]() // Specification ID to Actor data
          val defaultActorMap = new mutable.HashMap[Long, ConformanceStatementItem]() // Specification ID to default Actor data
          // Map actors using specification ID.
          actors.foreach(x => {
            if (actorsWithTestCases.contains(x._1) && !actorIdsInExistingStatements.contains(x._1)) {
              // Only keep the actors that have test cases in which they are the SUT and for which we don't already have a statement defined.
              // The actor will be shown if there are other SUT actors available for the same specification.
              val showActor = specificationToVisibleSutActorMap(x._4).size > 1
              val item = ConformanceStatementItem(x._1, x._2, x._3, None, ConformanceStatementItemType.ACTOR, None, 0, None, showActor)
              actorMap.getOrElseUpdate(x._4, new ListBuffer[ConformanceStatementItem]).append(item)
              if (x._5.getOrElse(false)) {
                defaultActorMap.put(x._4, item)
              }
            }
          })
          // If we have defaults, force them.
          defaultActorMap.foreach(x => actorMap.put(x._1, ListBuffer(x._2)))
          val specificationInGroupMap = new mutable.HashMap[Long, ListBuffer[ConformanceStatementItem]]() // Specification group ID to Specification data
          val specificationNotInGroupMap = new mutable.HashMap[Long, ListBuffer[ConformanceStatementItem]]() // Domain ID to Specification data
          specifications.foreach(x => {
            val childActors = actorMap.get(x._1).map(_.toList)
            if (childActors.nonEmpty) {
              // Only keep specifications with actors.
              if (x._4.nonEmpty) {
                // Map specifications using group ID.
                specificationInGroupMap.getOrElseUpdate(x._4.get, new ListBuffer[ConformanceStatementItem]).append(ConformanceStatementItem(x._1, x._2, x._3, None, ConformanceStatementItemType.SPECIFICATION, childActors, x._6))
              } else {
                // Map specifications using domain ID.
                specificationNotInGroupMap.getOrElseUpdate(x._5, new ListBuffer[ConformanceStatementItem]).append(ConformanceStatementItem(x._1, x._2, x._3, None, ConformanceStatementItemType.SPECIFICATION, childActors, x._6))
              }
            }
          })
          val specificationGroupMap = new mutable.HashMap[Long, ListBuffer[ConformanceStatementItem]]() // Domain ID to Specification group data
          // Map groups using domain ID.
          groups.foreach(x => {
            val childSpecifications = specificationInGroupMap.get(x._1).map(_.toList)
            if (childSpecifications.nonEmpty) {
              // Only keep groups with (non-empty) specifications.
              specificationGroupMap.getOrElseUpdate(x._4, new ListBuffer[ConformanceStatementItem]).append(ConformanceStatementItem(x._1, x._2, x._3, None, ConformanceStatementItemType.SPECIFICATION_GROUP, childSpecifications, x._5))
            }
          })
          // Process domain(s).
          val domainItems = new ListBuffer[ConformanceStatementItem]
          domains.foreach(x => {
            val children = specificationGroupMap.getOrElse(x._1, ListBuffer.empty) // Add groups to domain.
              .appendAll(specificationNotInGroupMap.getOrElse(x._1, ListBuffer.empty)) // Add specs (not in groups) to domain.
              .sortBy(_.name) // Sort everything by name
              .toList
            if (children.nonEmpty) {
              // Only keep domains with (non-empty) specifications or groups.
              domainItems.append(ConformanceStatementItem(x._1, x._2, x._3, None, ConformanceStatementItemType.DOMAIN, Some(children), 0))
            }
          })
          DBIO.successful(AvailableConformanceStatementInfo(actorIdsInExistingStatements.nonEmpty, domainItems.toList))
        }
      } yield results
    }
  }

  private def collectActorIds(statements: Iterable[ConformanceStatementItem], actorIds: ListBuffer[Long]): Unit = {
    statements.foreach { statement =>
      if (statement.items.exists(_.nonEmpty)) {
        collectActorIds(statement.items.get, actorIds)
      } else  {
        actorIds += statement.id
      }
    }
  }

  private def filterAvailableStatements(statements: Iterable[ConformanceStatementItem], criteria: AvailableStatementsSearchCriteria, onlyCheckStatus: Boolean): Iterable[ConformanceStatementItem] = {
    statements.filter { childItem =>
      filterAvailableStatement(childItem, criteria, onlyCheckStatus)
    }
  }

  private def filterAvailableStatement(statement: ConformanceStatementItem, criteria: AvailableStatementsSearchCriteria, onlyCheckStatus: Boolean): Boolean = {
    val matches = criteria.checkItem(statement, onlyCheckStatus)
    if (statement.items.isEmpty || statement.items.get.isEmpty) {
      // This is a leaf.
      matches
    } else {
      // This is a parent item.
      val retainedChildren = if (matches) {
        filterAvailableStatements(statement.items.get, criteria, onlyCheckStatus = true)
      } else {
        filterAvailableStatements(statement.items.get, criteria, onlyCheckStatus)
      }
      statement.withChildren(retainedChildren)
      retainedChildren.nonEmpty
    }
  }

  def fireConformanceStatementCompletionTriggers(communityId: Long, systemId: Long, sessionId: String): Future[Unit] = {
    getCompletedConformanceStatementsForTestSession(systemId, sessionId).map { completedActors =>
      completedActors.foreach { actorId =>
        triggerHelper.publishTriggerEvent(new ConformanceStatementSucceededEvent(communityId, systemId, actorId))
      }
    }
  }

	/**
	 * Fires the conformance statement completion triggers for conformance results that were re-linked to a successful session.
	 */
	def fireConformanceStatementCompletionTriggersForChanges(changes: Seq[ConformanceLinkChange]): Future[Unit] = {
		Future.sequence(
			changes
				.filter(x => x.communityId.isDefined && x.result == "SUCCESS")
				.distinctBy(_.sessionId)
				.map(x => fireConformanceStatementCompletionTriggers(x.communityId.get, x.systemId, x.sessionId))
		).map(_ => ())
	}

	def getCompletedConformanceStatementsForTestSession(systemId: Long, sessionId: String): Future[Option[Long]] = { // Actor ID considered as completed.
		DB.run(
			for {
				// Make sure we only do subsequent lookups if we have a non-optional, non-disabled test case that succeeded (otherwise the overall status will not have changed to be successful)
				actorIdToCheck <- PersistenceSchema.conformanceResults
					.join(PersistenceSchema.testCases).on(_.testcase === _.id)
					.filter(_._1.testsession === sessionId)
					.filter(_._2.isOptional === false)
					.filter(_._2.isDisabled === false)
					.filter(_._1.result === "SUCCESS")
					.map(_._1.actor)
					.result
					.headOption
				conformanceResults <- {
					if (actorIdToCheck.nonEmpty) {
						PersistenceSchema.conformanceResults
							.join(PersistenceSchema.testCases).on(_.testcase === _.id)
							.filter(_._1.sut === systemId)
							.filter(_._1.actor === actorIdToCheck.get)
							.map(x => (x._1.result, x._2.isOptional, x._2.isDisabled, x._2.group))
							.result
					} else {
						DBIO.successful(Seq.empty)
					}
				}
				completedActor <- {
					if (actorIdToCheck.isDefined && conformanceResults.nonEmpty) {
						val builder = new ConformanceStatusBuilder.ConformanceData[ConformanceStatementResultData](new ConformanceStatementResultData())
						conformanceResults.foreach { resultInfo =>
							builder.addConformanceResult(resultInfo._1, resultInfo._2, resultInfo._3, resultInfo._4)
						}
						if (builder.complete().overallResult.result == "SUCCESS") {
							DBIO.successful(actorIdToCheck)
						} else {
							DBIO.successful(None)
						}
					} else {
						DBIO.successful(None)
					}
				}
			} yield completedActor
		)
	}

  private def getConformanceStatusItemsInternal(actorId: Long, systemId: Long, snapshotId: Option[Long], testSuiteId: Option[Long], includeDisabled: Boolean): DBIO[Iterable[ConformanceStatusItem]] = {
    val query: ConformanceStatusDbQuery = if (snapshotId.isDefined) {
      PersistenceSchema.conformanceSnapshotResults
        .join(PersistenceSchema.conformanceSnapshotTestCases).on((q, tc) => q.snapshotId === tc.snapshotId && q.testCaseId === tc.id)
        .join(PersistenceSchema.conformanceSnapshotTestSuites).on((q, ts) => q._1.snapshotId === ts.snapshotId && q._1.testSuiteId === ts.id)
        .joinLeft(PersistenceSchema.conformanceSnapshotTestCaseGroups).on((q, tcg) => q._1._1.snapshotId === tcg.snapshotId && q._1._1.testCaseGroupId === tcg.id)
        .filter(_._1._1._1.snapshotId === snapshotId.get)
        .filter(_._1._1._1.actorId === actorId)
        .filter(_._1._1._1.systemId === systemId)
        .filterIf(!includeDisabled)(_._1._1._2.isDisabled === false)
        .filterOpt(testSuiteId)((q, id) => q._1._1._1.testSuiteId === id)
        // The flag shown is the session's *current* flag (flags are a live session attribute, not something
        // captured by the conformance snapshot itself).
        .joinLeft(PersistenceSchema.testResults).on((q, tr) => q._1._1._1.testSessionId === tr.testSessionId)
        .map { case (x, testResult) => (
          (x._1._2.id, x._1._2.shortname, x._1._2.description, false, x._1._2.specReference, x._1._2.specDescription, x._1._2.specLink, x._1._2.order), // Test suite
          (x._1._1._2.id, x._1._1._2.shortname, x._1._1._2.description, false, x._1._1._2.isOptional, x._1._1._2.isDisabled, x._1._1._2.tags, x._1._1._2.testSuiteOrder, x._1._1._2.specReference, x._1._1._2.specDescription, x._1._1._2.specLink), // Test case
          (x._2.map(_.id), x._2.map(_.identifier), x._2.map(_.name).flatten, x._2.map(_.description).flatten), // Test case group
          (x._1._1._1.result, x._1._1._1.outputMessage, x._1._1._1.testSessionId, x._1._1._1.updateTime, testResult.map(_.flagId).flatten) // Result
        )}
    } else {
      PersistenceSchema.conformanceResults
        .join(PersistenceSchema.testCases).on(_.testcase === _.id)
        .join(PersistenceSchema.testSuites).on(_._1.testsuite === _.id)
        .joinLeft(PersistenceSchema.testCaseGroups).on((q, g) => q._1._2.group === g.id)
        .filter(_._1._1._1.actor === actorId)
        .filter(_._1._1._1.sut === systemId)
        .filterIf(!includeDisabled)(_._1._1._2.isDisabled === false)
        .filterOpt(testSuiteId)((q, id) => q._1._1._1.testsuite === id)
        .joinLeft(PersistenceSchema.testResults).on((q, tr) => q._1._1._1.testsession === tr.testSessionId)
        .map { case (x, testResult) => (
          (x._1._2.id, x._1._2.shortname, x._1._2.description, x._1._2.hasDocumentation, x._1._2.specReference, x._1._2.specDescription, x._1._2.specLink, x._1._2.order), // Test suite
          (x._1._1._2.id, x._1._1._2.shortname, x._1._1._2.description, x._1._1._2.hasDocumentation, x._1._1._2.isOptional, x._1._1._2.isDisabled, x._1._1._2.tags, x._1._1._2.testSuiteOrder, x._1._1._2.specReference, x._1._1._2.specDescription, x._1._1._2.specLink), // Test case
          (x._2.map(_.id), x._2.map(_.identifier), x._2.map(_.name).flatten, x._2.map(_.description).flatten), // Test case group
          (x._1._1._1.result, x._1._1._1.outputMessage, x._1._1._1.testsession, x._1._1._1.updateTime, testResult.map(_.flagId).flatten) // Result
        )}
    }
    query.sortBy(x => (x._1._8, x._1._2, x._2._8)).result.map { results =>
      results.map { r =>
        ConformanceStatusItem(
          testSuiteId = r._1._1, testSuiteName = r._1._2, testSuiteDescription = r._1._3, testSuiteHasDocumentation = r._1._4, testSuiteSpecReference = r._1._5, testSuiteSpecDescription = r._1._6, testSuiteSpecLink = r._1._7,
          testCaseId = r._2._1, testCaseName = r._2._2, testCaseDescription = r._2._3, testCaseHasDocumentation = r._2._4, testCaseSpecReference = r._2._9, testCaseSpecDescription = r._2._10, testCaseSpecLink = r._2._11,
          testCaseGroup = r._3._1.map(TestCaseGroup(_, r._3._2.get, r._3._3, r._3._4, r._1._1)),
          result = r._4._1, outputMessage = r._4._2, sessionId = r._4._3, sessionTime = r._4._4, flagId = r._4._5,
          testCaseOptional = r._2._5, testCaseDisabled = r._2._6, testCaseTags = r._2._7
        )
      }
    }
  }

  private def conformanceStatusItemsToStatus(items: Iterable[ConformanceStatusItem], systemId: Long, actorId: Long, hasBadge: Option[Boolean], domainId: Option[Long], specificationId: Option[Long]): ConformanceStatus = {
    val status = new ConformanceStatus(systemId, domainId.getOrElse(-1), specificationId.getOrElse(-1), actorId, 0, 0, 0, 0, 0, 0, 0, 0, 0, TestResultType.UNDEFINED, None, hasBadge.getOrElse(false), hasDisabled = false, new ListBuffer[ConformanceTestSuite], 0)
    val testCaseGroups = new mutable.HashMap[Long, ResultCounter]() // Group ID to group status.
    val testSuiteMap = new mutable.LinkedHashMap[Long, ConformanceTestSuite]()
    items.foreach { item =>
      val testSuite = if (testSuiteMap.contains(item.testSuiteId)) {
        testSuiteMap(item.testSuiteId)
      } else {
        // New test suite.
        val newTestSuite = new ConformanceTestSuite(item.testSuiteId, item.testSuiteName, item.testSuiteDescription, None, item.testSuiteHasDocumentation, item.testSuiteSpecReference, item.testSuiteSpecDescription, item.testSuiteSpecLink, TestResultType.UNDEFINED, 0, 0, 0, 0, 0, 0, 0, 0, 0, hasDisabled = false, new ListBuffer[ConformanceTestCase], new mutable.HashSet[TestCaseGroup])
        testSuiteMap += (item.testSuiteId -> newTestSuite)
        newTestSuite
      }
      val testCase = new ConformanceTestCase(item.testCaseId, item.testCaseName, item.testCaseDescription, None, item.sessionId, item.sessionTime, item.outputMessage, item.testCaseHasDocumentation, item.testCaseOptional, item.testCaseDisabled, TestResultType.fromValue(item.result), item.testCaseTags, item.testCaseSpecReference, item.testCaseSpecDescription, item.testCaseSpecLink, item.testCaseGroup.map(_.id), item.flagId)
      testSuite.testCases.asInstanceOf[ListBuffer[ConformanceTestCase]].append(testCase)
      if (item.testCaseGroup.isDefined) {
        testSuite.testCaseGroups.asInstanceOf[mutable.HashSet[TestCaseGroup]].add(item.testCaseGroup.get)
      }
      if (testCase.disabled) {
        if (testCase.disabled) {
          status.hasDisabled = true
          testSuite.hasDisabled = true
        }
      } else {
        // Update time.
        if (testCase.updateTime.isDefined && (status.updateTime.isEmpty || status.updateTime.get.before(testCase.updateTime.get))) {
          status.updateTime = testCase.updateTime
        }
        // Counters and overall status.
        if (testCase.optional) {
          if (testCase.result == TestResultType.SUCCESS) {
            status.completedOptional += 1
            testSuite.completedOptional += 1
          } else if (testCase.result == TestResultType.FAILURE) {
            status.failedOptional += 1
            testSuite.failedOptional += 1
          } else {
            status.undefinedOptional += 1
            testSuite.undefinedOptional += 1
          }
        } else {
          if (testCase.result == TestResultType.SUCCESS) {
            status.completed += 1
            testSuite.completed += 1
            if (item.testCaseGroup.isEmpty) {
              status.completedToConsider += 1
              testSuite.completedToConsider += 1
            } else {
              groupResult(testCaseGroups, item.testCaseGroup.get).completed += 1
            }
          } else if (testCase.result == TestResultType.FAILURE) {
            status.failed += 1
            testSuite.failed += 1
            if (item.testCaseGroup.isEmpty) {
              status.failedToConsider += 1
              testSuite.failedToConsider += 1
            } else {
              groupResult(testCaseGroups, item.testCaseGroup.get).failed += 1
            }
          } else {
            status.undefined += 1
            testSuite.undefined += 1
            if (item.testCaseGroup.isEmpty) {
              status.undefinedToConsider += 1
              testSuite.undefinedToConsider += 1
            } else {
              groupResult(testCaseGroups, item.testCaseGroup.get).undefined += 1
            }
          }
        }
      }
    }
    // Now process the results from test case groups
    if (testCaseGroups.nonEmpty) {
      val processedGroups = mutable.HashSet[Long]()
      testSuiteMap.values.foreach { testSuite =>
        testSuite.testCases.foreach { testCase =>
          if (testCase.group.exists(!processedGroups.contains(_))) {
            val groupResults = testCaseGroups.get(testCase.group.get)
            if (groupResults.isDefined) {
              if (groupResults.get.completed > 0) {
                status.completedToConsider += 1
                testSuite.completedToConsider += 1
              } else if (groupResults.get.failed > 0) {
                status.failedToConsider += 1
                testSuite.failedToConsider += 1
              } else {
                status.undefinedToConsider += 1
                testSuite.undefinedToConsider += 1
              }
            }
            processedGroups += testCase.group.get
          }
        }
      }
    }
    // Complete test suite results
    testSuiteMap.values.foreach { testSuite =>
      testSuite.result = resultStatus(testSuite.completedToConsider, testSuite.failedToConsider, testSuite.undefinedToConsider)
    }
    // Return test suites
    status.testSuites = testSuiteMap.values
    status.testSuiteCount = testSuiteMap.size
    status.result = resultStatus(status.completedToConsider, status.failedToConsider, status.undefinedToConsider)
    status
  }

  /**
   * Replace the texts of the test suites and test cases of a status by their translations (nothing happens if there is no
   * language or translations are not enabled). The tags are not touched but returned with the other test case texts
   * to be applied by `translateStatusTags`, so that tag filtering can use the stored tags.
   */
  private def translateStatusTexts(status: ConformanceStatus, snapshotId: Option[Long], language: Option[String]): Future[Map[Long, DataTranslationManager.TestCaseTexts]] = {
    if (language.isEmpty || !dataTranslationManager.enabled) {
      Future.successful(Map.empty)
    } else {
      val testSuites = status.testSuites
      val testCases = testSuites.flatMap(_.testCases)
      for {
        suiteTexts <- dataTranslationManager.testSuiteTexts(testSuites.map(_.id), snapshotId, language)
        caseTexts <- dataTranslationManager.testCaseTexts(testCases.map(testCase => testCase.id -> testCase.tags).toMap, snapshotId, language)
        groupTexts <- dataTranslationManager.groupTexts(testSuites.flatMap(_.testCaseGroups.map(_.id)), snapshotId, language)
      } yield {
        testSuites.foreach { testSuite =>
          suiteTexts.get(testSuite.id).foreach { texts =>
            texts.name.foreach(testSuite.name = _)
            texts.description.foreach(x => testSuite.description = Some(x))
            texts.specDescription.foreach(x => testSuite.specDescription = Some(x))
          }
          if (groupTexts.nonEmpty) {
            testSuite.testCaseGroups = testSuite.testCaseGroups.map { group =>
              groupTexts.get(group.id).map(texts => group.copy(name = texts.name.orElse(group.name), description = texts.description.orElse(group.description))).getOrElse(group)
            }
          }
        }
        testCases.foreach { testCase =>
          caseTexts.get(testCase.id).foreach { texts =>
            texts.name.foreach(testCase.name = _)
            texts.description.foreach(x => testCase.description = Some(x))
            texts.specDescription.foreach(x => testCase.specDescription = Some(x))
          }
        }
        caseTexts
      }
    }
  }

  /** Replace the tags of the test cases of a status by their translations (see `translateStatusTexts`). */
  private def translateStatusTags(status: ConformanceStatus, caseTexts: Map[Long, DataTranslationManager.TestCaseTexts]): Unit = {
    if (caseTexts.nonEmpty) {
      status.testSuites.foreach { testSuite =>
        testSuite.testCases.foreach { testCase =>
          caseTexts.get(testCase.id).filter(_.tagTexts.nonEmpty).foreach { texts =>
            testCase.tags = TagTranslations.translateTags(testCase.tags, texts.tagTexts)
          }
        }
      }
    }
  }

  def getConformanceStatus(actorId: Long, sutId: Long, testSuiteId: Option[Long], includeDisabled: Boolean = true, snapshotId: Option[Long] = None, language: Option[String] = None): Future[Option[ConformanceStatus]] = {
		if (snapshotId.isEmpty && (actorId < 0 || sutId < 0 || testSuiteId.isDefined && testSuiteId.get < 0)) {
			Future.successful(None)
		} else {
			val specificationIdsQuery = if (snapshotId.isDefined) {
				PersistenceSchema.conformanceSnapshotResults
					.filter(_.actorId === actorId)
					.filter(_.systemId === sutId)
					.filter(_.snapshotId === snapshotId.get)
					.map(x => (x.specificationId, x.domainId)).result.head
			} else {
				PersistenceSchema.specificationHasActors
					.join(PersistenceSchema.specifications).on(_.specId === _.id)
					.filter(_._1.actorId === actorId)
					.map(x => (x._2.id, x._2.domain)).result.head
			}
			DB.run(
				for {
					results <- getConformanceStatusItemsInternal(actorId, sutId, snapshotId, testSuiteId, includeDisabled)
					specificationIds <- specificationIdsQuery
				} yield (results, specificationIds)
			).flatMap { statusItems =>
				// Check to see if we have badges. We use the SUCCESS badge as this will always be present if badges are defined.
				val hasBadge = repositoryUtil.getConformanceBadge(statusItems._2._1, Some(actorId), snapshotId, TestResultType.SUCCESS.toString, exactMatch = false, forReport = false).isDefined
        val status = conformanceStatusItemsToStatus(statusItems._1, sutId, actorId, Some(hasBadge), Some(statusItems._2._2), Some(statusItems._2._1))
				translateStatusTexts(status, snapshotId, language).map { caseTexts =>
					translateStatusTags(status, caseTexts)
					Some(status)
				}
			}
		}
	}

  def getConformanceStatusWithPagedTests(actorId: Long, sutId: Long, testSuiteId: Option[Long], snapshotId: Option[Long], page: Long, limit: Long, language: Option[String] = None): Future[Option[SearchResult[ConformanceStatus]]] = {
    getConformanceStatus(actorId, sutId, testSuiteId, includeDisabled = false, snapshotId, language).map {
      case Some(status) =>
        val pagingInfo = new PagingStatus(page, limit)
        status.testSuites = pageConformanceTestSuites(status.testSuites, pagingInfo)
        Some(SearchResult(
          List(status),
          pagingInfo.count
        ))
      case None => None
    }
  }

  def getConformanceStatementTests(actorId: Long, systemId: Long, snapshotId: Option[Long], criteria: ConformanceStatementTestSearchCriteria, page: Long, limit: Long, language: Option[String] = None): Future[SearchResult[ConformanceStatus]] = {
    DB.run(getConformanceStatusItemsInternal(actorId, systemId, snapshotId, None, includeDisabled = true)).flatMap { items =>
      val status = conformanceStatusItemsToStatus(items, systemId, actorId, None, None, None)
      // The text filter applies to the names as presented and as stored; tag filtering uses the stored tags.
      val storedNames = items.map(item => item.testCaseId -> item.testCaseName).toMap
      translateStatusTexts(status, snapshotId, language).map { caseTexts =>
        status.testSuites = filterConformanceTestSuites(status.testSuites, criteria, storedNames)
        val pagingInfo = new PagingStatus(page, limit)
        status.testSuites = pageConformanceTestSuites(status.testSuites, pagingInfo)
        translateStatusTags(status, caseTexts)
        SearchResult(
          List(status),
          pagingInfo.count
        )
      }
    }
  }

  private def filterConformanceTestSuites(testSuites: Iterable[ConformanceTestSuite], criteria: ConformanceStatementTestSearchCriteria, storedNames: Map[Long, String]): Iterable[ConformanceTestSuite] = {
		testSuites.filter { childItem =>
			filterConformanceTestSuite(childItem, criteria, storedNames)
		}
  }

	private def filterConformanceTestSuite(testSuite: ConformanceTestSuite, criteria: ConformanceStatementTestSearchCriteria, storedNames: Map[Long, String]): Boolean = {
		var matches = criteria.matchesTestSuite(testSuite)
		if (matches) {
			testSuite.testCases = testSuite.testCases.filter(testCase => criteria.matchesTestCase(testCase, storedNames.get(testCase.id)))
			matches = testSuite.testCases.nonEmpty
		}
		matches
	}

  private def pageConformanceTestSuites(testSuites: Iterable[ConformanceTestSuite], pagingInfo: PagingStatus): Iterable[ConformanceTestSuite] = {
    testSuites.filter { childItem =>
      pageConformanceTestSuite(childItem, pagingInfo)
    }
  }

  private def pageConformanceTestSuite(testSuite: ConformanceTestSuite, pagingInfo: PagingStatus): Boolean = {
    testSuite.testCases = testSuite.testCases.filter { testCase =>
      pagingInfo.count += 1
      pagingInfo.count >= pagingInfo.minIndex && pagingInfo.count <= pagingInfo.maxIndex
    }
    testSuite.testCases.nonEmpty
  }

	private def resultStatus(completed: Long, failed: Long, undefined: Long): TestResultType = {
		if (failed > 0) {
			TestResultType.FAILURE
		} else if (undefined > 0) {
			TestResultType.UNDEFINED
		} else if (completed > 0) {
			TestResultType.SUCCESS
		} else {
			TestResultType.UNDEFINED
		}
	}

	private def groupResult(groupMap: mutable.HashMap[Long, ResultCounter], group: TestCaseGroup): ResultCounter = {
		var groupResults = groupMap.get(group.id)
		if (groupResults.isEmpty) {
			groupResults = Some(new ResultCounter(0, 0, 0))
			groupMap += (group.id -> groupResults.get)
		}
		groupResults.get
	}

	def getSpecificationIdForTestCaseFromConformanceStatements(testCaseId: Long): Future[Option[Long]] = {
		DB.run(PersistenceSchema.conformanceResults.filter(_.testcase === testCaseId).map(c => {c.spec}).result.headOption)
	}

	def getSpecificationIdForTestSuiteFromConformanceStatements(testSuiteId: Long): Future[Option[Long]] = {
		DB.run(PersistenceSchema.conformanceResults.filter(_.testsuite === testSuiteId).map(c => {c.spec}).result.headOption)
	}

	def getConformanceStatementsResultBuilder(domainIds: Option[List[Long]], specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
																						communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
																						orgParameters: Option[Map[Long, Set[String]]], sysParameters: Option[Map[Long, Set[String]]],
																						sortColumn: Option[String], sortOrder: Option[String],
																						snapshotId: Option[Long], prefixSpecificationNameWithGroup: Boolean,
																						archived: ArchivedStatements.Value = ArchivedStatements.Include): Future[ConformanceStatusBuilder[ConformanceStatementFull]] = {
		getConformanceResultFullQuery(domainIds, specIds, specGroupIds, actorIds, communityIds, organizationIds, systemIds, orgParameters, sysParameters, sortColumn, sortOrder, snapshotId, archived)
			.flatMap(query => DB.run(query.result))
			.map { results =>
				val resultBuilder = new ConformanceStatusBuilder[ConformanceStatementFull](recordDetails = true)
				results.foreach { result =>
					resultBuilder.addConformanceResult(toConformanceStatementFull(result, prefixSpecificationNameWithGroup), result._9._4, result._9._5, result._11._1)
				}
				resultBuilder
			}
	}

	/**
	 * Stream the conformance statement results (one per test case) matching the provided criteria, translated in the
	 * given language. The results are read with a single streamed query (never all held in memory), in the same order
	 * as the details of getConformanceStatementsFull. As the status and update time criteria apply to complete
	 * statements, the statements matching them (if provided) are determined beforehand (one entry per statement).
	 */
	def streamConformanceStatementsFull(domainIds: Option[List[Long]], specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
																			communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
																			orgParameters: Option[Map[Long, Set[String]]], sysParameters: Option[Map[Long, Set[String]]], status: Option[List[String]],
																			updateTimeStart: Option[String], updateTimeEnd: Option[String], sortColumn: Option[String], sortOrder: Option[String],
																			snapshotId: Option[Long], language: String, archived: ArchivedStatements.Value): Future[Source[ConformanceStatementFull, NotUsed]] = {
		val statementsToInclude: Future[Option[Set[(Long, Long)]]] = if (status.isDefined || updateTimeStart.isDefined || updateTimeEnd.isDefined) {
			getConformanceStatements(domainIds, specIds, specGroupIds, actorIds, communityIds, organizationIds, systemIds, orgParameters, sysParameters,
				status, updateTimeStart, updateTimeEnd, sortColumn, sortOrder, snapshotId, archived
			).map(statements => Some(statements.map(statement => (statement.systemId, statement.actorId)).toSet))
		} else {
			Future.successful(None)
		}
		for {
			included <- statementsToInclude
			query <- getConformanceResultFullQuery(domainIds, specIds, specGroupIds, actorIds, communityIds, organizationIds, systemIds, orgParameters, sysParameters, sortColumn, sortOrder, snapshotId, archived)
		} yield {
			val action = query.result
				.withStatementParameters(rsType = ResultSetType.ForwardOnly, rsConcurrency = ResultSetConcurrency.ReadOnly, fetchSize = Int.MinValue)
				.transactionally
			Source.fromPublisher(DB.stream(action))
				.filter(result => included.forall(_.contains((result._3._1, result._5._1))))
				.map(result => toConformanceStatementFull(result, prefixSpecificationNameWithGroup = true))
				.grouped(ConformanceManager.StreamChunkSize)
				.mapAsync(1)(chunk => translateStatements(chunk.toList, snapshotId, language))
				.mapConcat(translatedChunk => translatedChunk)
		}
	}

	/**
	 * The (sorted) query for the conformance statement results (one per test case) matching the provided criteria. The
	 * results of each statement are contiguous (the IDs of the system and actor break any ties in the sorted names).
	 */
	private def getConformanceResultFullQuery(domainIds: Option[List[Long]], specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
																						communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
																						orgParameters: Option[Map[Long, Set[String]]], sysParameters: Option[Map[Long, Set[String]]],
																						sortColumn: Option[String], sortOrder: Option[String], snapshotId: Option[Long],
																						archived: ArchivedStatements.Value): Future[ConformanceResultFullDbQuery] = {
		communityHelper.memberIdsToUse(organizationIds, systemIds, orgParameters, sysParameters).map { memberIds =>
			val query: ConformanceResultFullDbQuery = if (snapshotId.isDefined) {
				PersistenceSchema.conformanceSnapshotResults
					.join(PersistenceSchema.conformanceSnapshots).on(_.snapshotId === _.id)
					.join(PersistenceSchema.conformanceSnapshotSpecifications).on((q, spec) => q._1.snapshotId === spec.snapshotId && q._1.specificationId === spec.id)
					.joinLeft(PersistenceSchema.conformanceSnapshotSpecificationGroups).on((q, sg) => q._1._1.snapshotId === sg.snapshotId && q._1._1.specificationGroupId === sg.id)
					.join(PersistenceSchema.conformanceSnapshotActors).on((q, act) => q._1._1._1.snapshotId === act.snapshotId && q._1._1._1.actorId === act.id)
					.join(PersistenceSchema.conformanceSnapshotDomains).on((q, dom) => q._1._1._1._1.snapshotId === dom.snapshotId && q._1._1._1._1.domainId === dom.id)
					.join(PersistenceSchema.conformanceSnapshotSystems).on((q, sys) => q._1._1._1._1._1.snapshotId === sys.snapshotId && q._1._1._1._1._1.systemId === sys.id)
					.join(PersistenceSchema.conformanceSnapshotOrganisations).on((q, org) => q._1._1._1._1._1._1.snapshotId === org.snapshotId && q._1._1._1._1._1._1.organisationId === org.id)
					.join(PersistenceSchema.communities).on(_._1._1._1._1._1._1._2.community === _.id)
					.join(PersistenceSchema.conformanceSnapshotTestSuites).on((q, ts) => q._1._1._1._1._1._1._1._1.snapshotId === ts.snapshotId && q._1._1._1._1._1._1._1._1.testSuiteId === ts.id)
					.join(PersistenceSchema.conformanceSnapshotTestCases).on((q, tc) => q._1._1._1._1._1._1._1._1._1.snapshotId === tc.snapshotId && q._1._1._1._1._1._1._1._1._1.testCaseId === tc.id)
					.joinLeft(PersistenceSchema.conformanceSnapshotTestCaseGroups).on((q, tcg) => q._1._1._1._1._1._1._1._1._1._1.snapshotId === tcg.snapshotId && q._1._1._1._1._1._1._1._1._1._1.testCaseGroupId === tcg.id)
					.filter(_._1._1._1._1._1._1._1._1._1._1._1.snapshotId === snapshotId.get)
					.filterOpt(domainIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.domainId inSet ids)
					.filterOpt(specIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.specificationId inSet ids)
					.filterOpt(specGroupIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.specificationGroupId inSet ids)
					.filterOpt(actorIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.actorId inSet ids)
					.filterOpt(communityIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._2.community inSet ids)
					.filterOpt(memberIds.organisationIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.organisationId inSet ids)
					.filterOpt(memberIds.systemIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1._1.systemId inSet ids)
					.filterOpt(archivedFlagFilter(archived))((q, value) => q._1._1._1._1._1._1._1._2.archived === value)
					.map(x => (
						(x._1._1._1._2.id, x._1._1._1._2.shortname), // 1.1: Community ID, 1.2: Community shortname
						(x._1._1._1._1._2.id, x._1._1._1._1._2.shortname), // 2.1: Organisation ID, 2.2: Organisation shortname
						(x._1._1._1._1._1._2.id, x._1._1._1._1._1._2.shortname, x._1._1._1._1._1._2.badgeKey, x._1._1._1._1._1._2.description, x._1._1._1._1._1._2.version), // 3.1: System ID, 3.2: System shortname, 3.3: System badge key, 3.4: System description, 3.5: System version
						(x._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._2.reportMetadata), // 4.1: Domain ID, 4.2: Domain shortname, 4.3: Domain fullname, 4.4: Domain description, 4.5: Domain report metadata
						(x._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._2.actorId, x._1._1._1._1._1._1._1._2.name, x._1._1._1._1._1._1._1._2.apiKey, x._1._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._1._2.reportMetadata), // 5.1: Actor ID, 5.2: Actor identifier, 5.3: Actor name, 5.4: Actor API key, 5.5: Actor description, 5.6: Actor report metadata
						(x._1._1._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._1._1._1._2.displayOrder, x._1._1._1._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._1._1._1._2.reportMetadata), // 6.1: Specification ID, 6.2: Specification shortname, 6.3: Specification fullname, 6.4: Specification order, 6.5: Specification description, 6.6: Specification report metadata
						(x._1._1._1._1._1._1._1._1._1._1._1.result, x._1._1._1._1._1._1._1._1._1._1._1.testSessionId, x._1._1._1._1._1._1._1._1._1._1._1.updateTime, x._1._1._1._1._1._1._1._1._1._1._1.outputMessage), // 7.1: Result, 7.2: Session ID, 7.3: Update time, 7.4: Output message
						(x._1._1._1._1._1._1._1._1._2.map(_.shortname), x._1._1._1._1._1._1._1._1._2.map(_.fullname), x._1._1._1._1._1._1._1._1._2.map(_.id), x._1._1._1._1._1._1._1._1._2.map(_.displayOrder), x._1._1._1._1._1._1._1._1._2.map(_.description).flatten, x._1._1._1._1._1._1._1._1._2.map(_.reportMetadata).flatten), // 8.1: Specification group shortname, 8.2: Specification group fullname, 8.3: Specification group ID, 8.4: Specification group order, 8.5: Specification group description, 8.6: Specification group report metadata
						(x._1._2.id, x._1._2.shortname, x._1._2.description, x._1._2.isOptional, x._1._2.isDisabled, x._1._2.tags, x._1._2.testSuiteOrder, x._1._2.specReference, x._1._2.specDescription, x._1._2.specLink, x._1._2.version), // 9.1: Test case ID, 9.2: Test case shortname, 9.3: Test case description, 9.4: Test case optional, 9.5: Test case disabled, 9.6: Test case tags, 9.7: Test case order
						(x._1._1._2.id, x._1._1._2.shortname, x._1._1._2.description, x._1._1._2.specReference, x._1._1._2.specDescription, x._1._1._2.specLink, x._1._1._2.version, x._1._1._2.order), // 10.1: Test suite ID, 10.2: Test suite shortname, 10.3: Test suite description, 10.4: Test suite spec reference, 10.5: Test suite spec description, 10.6: Test suite spec link, 10.7: Test suite version, , 10.8: Test suite order
						(x._2.map(_.id), x._2.map(_.identifier), x._2.map(_.name).flatten, x._2.map(_.description).flatten) // 11.1: Test case group ID, 11.2: Test case group identifier, 11.3: Test case group name, 11.4: Test case group description
					))
			} else {
				PersistenceSchema.conformanceResults
					.join(PersistenceSchema.specifications).on(_.spec === _.id)
					.joinLeft(PersistenceSchema.specificationGroups).on(_._2.group === _.id)
					.join(PersistenceSchema.actors).on(_._1._1.actor === _.id)
					.join(PersistenceSchema.domains).on(_._2.domain === _.id)
					.join(PersistenceSchema.systems).on(_._1._1._1._1.sut === _.id)
					.join(PersistenceSchema.organizations).on(_._2.owner === _.id)
					.join(PersistenceSchema.communities).on(_._2.community === _.id)
					.join(PersistenceSchema.testSuites).on(_._1._1._1._1._1._1._1.testsuite === _.id)
					.join(PersistenceSchema.testCases).on(_._1._1._1._1._1._1._1._1.testcase === _.id)
					.joinLeft(PersistenceSchema.testCaseGroups).on(_._2.group === _.id)
					.filterOpt(domainIds)((q, ids) => q._1._1._1._1._1._1._2.id inSet ids)
					.filterOpt(specIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1.spec inSet ids)
					.filterOpt(specGroupIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._2.group inSet ids)
					.filterOpt(actorIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1.actor inSet ids)
					.filterOpt(communityIds)((q, ids) => q._1._1._1._2.id inSet ids)
					.filterOpt(memberIds.organisationIds)((q, ids) => q._1._1._1._1._2.id inSet ids)
					.filterOpt(memberIds.systemIds)((q, ids) => q._1._1._1._1._1._1._1._1._1._1.sut inSet ids)
					.filterOpt(archivedFlagFilter(archived))((q, value) => q._1._1._1._1._1._1._1._2.archived === value)
					.map(x => (
						(x._1._1._1._2.id, x._1._1._1._2.shortname), // 1.1: Community ID, 1.2: Community shortname
						(x._1._1._1._1._2.id, x._1._1._1._1._2.shortname), // 2.1: Organisation ID, 2.2: Organisation shortname
						(x._1._1._1._1._1._2.id, x._1._1._1._1._1._2.shortname, x._1._1._1._1._1._2.badgeKey, x._1._1._1._1._1._2.description, x._1._1._1._1._1._2.version), // 3.1: System ID, 3.2: System shortname, 3.3: System badge key, 3.4: System description, 3.5: System version
						(x._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._2.reportMetadata), // 4.1: Domain ID, 4.2: Domain shortname, 4.3: Domain fullname, 4.4: Domain description, 4.5: Domain report metadata
						(x._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._2.actorId, x._1._1._1._1._1._1._1._2.name, x._1._1._1._1._1._1._1._2.apiKey, x._1._1._1._1._1._1._1._2.desc, x._1._1._1._1._1._1._1._2.reportMetadata), // 5.1: Actor ID, 5.2: Actor identifier, 5.3: Actor name, 5.4: Actor API key, 5.5: Actor description, 5.6: Actor report metadata
						(x._1._1._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._1._1._1._2.displayOrder, x._1._1._1._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._1._1._1._2.reportMetadata), // 6.1: Specification ID, 6.2: Specification shortname, 6.3: Specification fullname, 6.4: Specification order, 6.5: Specification description, 6.6: Specification report metadata
						(x._1._1._1._1._1._1._1._1._1._1.result, x._1._1._1._1._1._1._1._1._1._1.testsession, x._1._1._1._1._1._1._1._1._1._1.updateTime, x._1._1._1._1._1._1._1._1._1._1.outputMessage), // 7.1: Result, 7.2: Session ID, 7.3: Update time, 7.4: Output message
						(x._1._1._1._1._1._1._1._1._2.map(_.shortname), x._1._1._1._1._1._1._1._1._2.map(_.fullname), x._1._1._1._1._1._1._1._1._2.map(_.id), x._1._1._1._1._1._1._1._1._2.map(_.displayOrder), x._1._1._1._1._1._1._1._1._2.map(_.description).flatten, x._1._1._1._1._1._1._1._1._2.map(_.reportMetadata).flatten), // 8.1: Specification group shortname, 8.2: Specification group fullname, 8.3: Specification group ID, 8.4: Specification group order, 8.5: Specification group description, 8.6: Specification group report metadata
						(x._1._2.id, x._1._2.shortname, x._1._2.description, x._1._2.isOptional, x._1._2.isDisabled, x._1._2.tags, x._1._2.testSuiteOrder, x._1._2.specReference, x._1._2.specDescription, x._1._2.specLink, x._1._2.version), // 9.1: Test case ID, 9.2: Test case shortname, 9.3: Test case description, 9.4: Test case optional, 9.5: Test case disabled, 9.6: Test case tags, 9.7: Test case order
						(x._1._1._2.id, x._1._1._2.shortname, x._1._1._2.description, x._1._1._2.specReference, x._1._1._2.specDescription, x._1._1._2.specLink, x._1._1._2.version, x._1._1._2.order), // 10.1: Test suite ID, 10.2: Test suite shortname, 10.3: Test suite description, 10.4: Test suite spec reference, 10.5: Test suite spec description, 10.6: Test suite spec link, 10.7: Test suite version, , 10.8: Test suite order
						(x._2.map(_.id), x._2.map(_.identifier), x._2.map(_.name).flatten, x._2.map(_.description).flatten) // 11.1: Test case group ID, 11.2: Test case group identifier, 11.3: Test case group name, 11.4: Test case group description
					))
			}
			val sortColumnToApply = sortColumn.getOrElse("community")
			val sortOrderToApply = sortOrder.getOrElse("asc")
			// Apply sorting
			query.sortBy(x => {
					val community = x._1._2.asc
					val organisation = x._2._2.asc
					val system = x._3._2.asc
					val domain = x._4._2.asc
					val specification = x._6._2.asc
					val actor = x._5._2.asc
					val specificationGroup = x._8._2.getOrElse("").asc
					// Tie-breakers keeping the results of each statement together.
					val systemId = x._3._1.asc
					val actorId = x._5._1.asc
					val testSuiteOrder = x._10._8.asc
					val testSuite = x._10._2.asc
					val testCase = x._9._7.asc
					// Tie-breakers making the order of equally named and ordered test suites and test cases deterministic.
					val testSuiteId = x._10._1.asc
					val testCaseId = x._9._1.asc
					sortColumnToApply match {
						case "organisation" => (if (sortOrderToApply == "asc") organisation.asc else organisation.desc, community, system, domain, specificationGroup, specification, actor, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId)
						case "system" => (if (sortOrderToApply == "asc") system.asc else system.desc, community, organisation, domain, specificationGroup, specification, actor, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId)
						case "domain" => (if (sortOrderToApply == "asc") domain.asc else domain.desc, specificationGroup, specification, community, organisation, system, actor, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId)
						case "specification" => (if (sortOrderToApply == "asc") specificationGroup.asc else specificationGroup.desc, specification, community, organisation, system, domain, actor, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId)
						case "actor" => (if (sortOrderToApply == "asc") actor.asc else actor.desc, community, organisation, system, domain, specificationGroup, specification, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId)
						case _ => (if (sortOrderToApply == "asc") community.asc else community.desc, organisation, system, domain, specificationGroup, specification, actor, systemId, actorId, testSuiteOrder, testSuite, testSuiteId, testCase, testCaseId) // Community (or default)
					}
				})
		}
	}

	/**
	 * Convert a conformance statement result (for one test case) to a ConformanceStatementFull (without the statement's
	 * aggregated status).
	 */
	private def toConformanceStatementFull(result: ConformanceResultFullTuple, prefixSpecificationNameWithGroup: Boolean): ConformanceStatementFull = {
		var specName = result._6._2
		var specNameFull = result._6._3
		if (prefixSpecificationNameWithGroup) {
			if (result._8._1.nonEmpty) {
				specName = result._8._1.get + " - " + specName
			}
			if (result._8._2.nonEmpty) {
				specNameFull = result._8._2.get + " - " + specNameFull
			}
		}
		new ConformanceStatementFull(
			communityId = result._1._1, communityName = result._1._2, organizationId = result._2._1, organizationName = result._2._2,
			systemId = result._3._1, systemName = result._3._2, systemBadgeKey = result._3._3, systemDescription = result._3._4, systemVersion = result._3._5,
			domainId = result._4._1, domainName = result._4._2, domainNameFull = result._4._3, domainDescription = result._4._4, domainReportMetadata = result._4._5,
			actorId = result._5._1, actorName = result._5._2, actorFull = result._5._3, actorDescription = result._5._5, actorReportMetadata = result._5._6, actorApiKey = result._5._4,
			specificationId = result._6._1, specificationName = specName, specificationNameFull = specNameFull, specificationDescription = result._6._5, specificationReportMetadata = result._6._6, specificationDisplayOrder = result._6._4,
			specificationGroupId = result._8._3, specificationGroupName = result._8._1, specificationGroupDescription = result._8._5, specificationGroupReportMetadata = result._8._6, specificationGroupNameFull = result._8._1, specificationGroupDisplayOrder = result._8._4, specificationGroupOptionName = result._6._2, specificationGroupOptionNameFull = result._6._3,
			testSuiteId = Some(result._10._1), testSuiteName = Some(result._10._2), testSuiteDescription = result._10._3, testSuiteSpecReference = result._10._4, testSuiteSpecDescription = result._10._5, testSuiteSpecLink = result._10._6, testSuiteVersion = result._10._7, testSuiteOrder = Some(result._10._8),
			testCaseId = Some(result._9._1), testCaseName = Some(result._9._2), testCaseDescription = result._9._3,
			testCaseOptional = Some(result._9._4), testCaseDisabled = Some(result._9._5), testCaseTags = result._9._6, testCaseOrder = Some(result._9._7), testCaseSpecReference = result._9._8, testCaseSpecDescription = result._9._9, testCaseSpecLink = result._9._10, testCaseVersion = result._9._11,
			testCaseGroupId = result._11._1, testCaseGroupIdentifier = result._11._2, testCaseGroupName = result._11._3, testCaseGroupDescription = result._11._4,
			result = result._7._1, outputMessage = result._7._4, sessionId = result._7._2, updateTime = result._7._3,
			completedTests = 0L, failedTests = 0L, undefinedTests = 0L,
			completedOptionalTests = 0L, failedOptionalTests = 0L, undefinedOptionalTests = 0L,
			completedTestsToConsider = 0L, failedTestsToConsider = 0L, undefinedTestsToConsider = 0L)
	}

	def getConformanceStatementsFull(domainIds: Option[List[Long]], specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
																	 communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
																	 orgParameters: Option[Map[Long, Set[String]]], sysParameters: Option[Map[Long, Set[String]]], status: Option[List[String]],
																	 updateTimeStart: Option[String], updateTimeEnd: Option[String], sortColumn: Option[String], sortOrder: Option[String],
																	 snapshotId: Option[Long], archived: ArchivedStatements.Value): Future[List[ConformanceStatementFull]] = {
		// Collect results and calculate status.
		for {
			resultBuilder <- getConformanceStatementsResultBuilder(domainIds, specIds, specGroupIds, actorIds, communityIds, organizationIds, systemIds, orgParameters, sysParameters, sortColumn, sortOrder, snapshotId, prefixSpecificationNameWithGroup = true, archived)
			archivedActorIds <- getArchivedActorIdsForStatusCheck(snapshotId, status, archived)
		} yield {
			// Apply non-DB filtering.
			resultBuilder.getDetails(Some(new ConformanceStatusBuilder.FilterCriteria(
				dateFromFilterString(updateTimeStart),
				dateFromFilterString(updateTimeEnd),
				status, archivedActorIds))
			)
		}
	}

	private def archivedFlagFilter(archived: ArchivedStatements.Value): Option[Boolean] = {
		archived match {
			case ArchivedStatements.Exclude => Some(false)
			case ArchivedStatements.Only => Some(true)
			case _ => None
		}
	}

	/**
	 * The archived actors that need to be known to apply a status filter that also includes archived statements.
	 */
	private def getArchivedActorIdsForStatusCheck(snapshotId: Option[Long], status: Option[List[String]], archived: ArchivedStatements.Value): Future[Set[Long]] = {
		if (status.isDefined && archived == ArchivedStatements.Include) {
			val query = snapshotId match {
				case Some(id) => PersistenceSchema.conformanceSnapshotActors.filter(_.snapshotId === id).filter(_.archived === true).map(_.id)
				case None => PersistenceSchema.actors.filter(_.archived === true).map(_.id)
			}
			DB.run(query.result).map(_.toSet)
		} else {
			Future.successful(Set.empty)
		}
	}

	def isSpecificationArchived(specificationId: Long, snapshotId: Option[Long]): Future[Boolean] = {
		val query = snapshotId match {
			case Some(id) => PersistenceSchema.conformanceSnapshotSpecifications.filter(_.snapshotId === id).filter(_.id === specificationId).map(_.archived)
			case None => PersistenceSchema.specifications.filter(_.id === specificationId).map(_.archived)
		}
		DB.run(query.result.headOption).map(_.getOrElse(false))
	}

	/**
	 * Whether an actor (and hence its conformance statements) is archived, currently or in a conformance snapshot.
	 */
	def isActorArchived(actorId: Long, snapshotId: Option[Long]): Future[Boolean] = {
		val query = snapshotId match {
			case Some(id) => PersistenceSchema.conformanceSnapshotActors.filter(_.snapshotId === id).filter(_.id === actorId).map(_.archived)
			case None => PersistenceSchema.actors.filter(_.id === actorId).map(_.archived)
		}
		DB.run(query.result.headOption).map(_.getOrElse(false))
	}

	def getConformanceStatements(domainIds: Option[List[Long]], specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
															 communityIds: Option[List[Long]], organizationIds: Option[List[Long]], systemIds: Option[List[Long]],
															 orgParameters: Option[Map[Long, Set[String]]], sysParameters: Option[Map[Long, Set[String]]],
															 status: Option[List[String]], updateTimeStart: Option[String], updateTimeEnd: Option[String],
															 sortColumn: Option[String], sortOrder: Option[String], snapshotId: Option[Long], archived: ArchivedStatements.Value): Future[List[ConformanceStatementFull]] = {
		communityHelper.memberIdsToUse(organizationIds, systemIds, orgParameters, sysParameters).flatMap { memberIds =>
			val query: ConformanceResultDbQuery = if (snapshotId.isDefined) {
				PersistenceSchema.conformanceSnapshotResults
					.join(PersistenceSchema.conformanceSnapshots).on(_.snapshotId === _.id)
					.join(PersistenceSchema.conformanceSnapshotSpecifications).on((q, spec) => q._1.snapshotId === spec.snapshotId && q._1.specificationId === spec.id)
					.join(PersistenceSchema.conformanceSnapshotActors).on((q, act) => q._1._1.snapshotId === act.snapshotId && q._1._1.actorId === act.id)
					.join(PersistenceSchema.conformanceSnapshotDomains).on((q, dom) => q._1._1._1.snapshotId === dom.snapshotId && q._1._1._1.domainId === dom.id)
					.join(PersistenceSchema.conformanceSnapshotSystems).on((q, sys) => q._1._1._1._1.snapshotId === sys.snapshotId && q._1._1._1._1.systemId === sys.id)
					.join(PersistenceSchema.conformanceSnapshotOrganisations).on((q, org) => q._1._1._1._1._1.snapshotId === org.snapshotId && q._1._1._1._1._1.organisationId === org.id)
					.join(PersistenceSchema.communities).on(_._1._1._1._1._1._2.community === _.id)
					.join(PersistenceSchema.conformanceSnapshotTestCases).on((q, tc) => q._1._1._1._1._1._1._1.snapshotId === tc.snapshotId && q._1._1._1._1._1._1._1.testCaseId === tc.id)
					.joinLeft(PersistenceSchema.conformanceSnapshotSpecificationGroups).on((q, sg) => q._1._1._1._1._1._1._1._1.snapshotId === sg.snapshotId && q._1._1._1._1._1._1._1._1.specificationGroupId === sg.id)
					.filter(_._1._1._1._1._1._1._1._1._1.snapshotId === snapshotId.get)
					.filterOpt(domainIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.domainId inSet ids)
					.filterOpt(specIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.specificationId inSet ids)
					.filterOpt(specGroupIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.specificationGroupId inSet ids)
					.filterOpt(actorIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.actorId inSet ids)
					.filterOpt(communityIds)((q, ids) => q._1._1._1._1._1._1._1._1._2.community inSet ids)
					.filterOpt(memberIds.organisationIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.organisationId inSet ids)
					.filterOpt(memberIds.systemIds)((q, ids) => q._1._1._1._1._1._1._1._1._1.systemId inSet ids)
					.filterOpt(archivedFlagFilter(archived))((q, value) => q._1._1._1._1._1._1._2.archived === value)
					.map(x => (
						(x._1._1._2.id, x._1._1._2.shortname), // 1.1: Community ID, 1.2: Community shortname
						(x._1._1._1._2.id, x._1._1._1._2.shortname), // 2.1: Organisation ID, 2.2: Organisation shortname
						(x._1._1._1._1._2.id, x._1._1._1._1._2.shortname), // 3.1: System ID, 3.2: System shortname
						(x._1._1._1._1._1._2.id, x._1._1._1._1._1._2.shortname, x._1._1._1._1._1._2.fullname), // 4.1: Domain ID, 4.2: Domain shortname, 4.3: Domain fullname
						(x._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._2.actorId, x._1._1._1._1._1._1._2.name), // 5.1: Actor ID, 5.2: Actor identifier, 5.3: Actor name
						(x._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._1._2.displayOrder), // 6.1: Specification ID, 6.2: Specification shortname, 6.3: Specification fullname, 6.4: Specification order
						(x._1._1._1._1._1._1._1._1._1.result, x._1._1._1._1._1._1._1._1._1.testSessionId, x._1._1._1._1._1._1._1._1._1.updateTime), // 7.1: Result, 7.2: Session ID, 7.3: Update time
						(x._2.map(_.shortname), x._2.map(_.fullname), x._2.map(_.id), x._2.map(_.displayOrder)), // 8.1: Specification group shortname, 8.2: Specification group fullname, 8.3: Specification group ID, 8.4: Specification group order
						(x._1._2.isOptional, x._1._2.isDisabled, x._1._1._1._1._1._1._1._1._1.testCaseGroupId) // 9.1: Test case optional, 9.2: Test case disabled, 9.3: Test case group ID
					))
			} else {
				PersistenceSchema.conformanceResults
					.join(PersistenceSchema.specifications).on(_.spec === _.id)
					.join(PersistenceSchema.actors).on(_._1.actor === _.id)
					.join(PersistenceSchema.domains).on(_._2.domain === _.id)
					.join(PersistenceSchema.systems).on(_._1._1._1.sut === _.id)
					.join(PersistenceSchema.organizations).on(_._2.owner === _.id)
					.join(PersistenceSchema.communities).on(_._2.community === _.id)
					.join(PersistenceSchema.testCases).on(_._1._1._1._1._1._1.testcase === _.id)
					.joinLeft(PersistenceSchema.specificationGroups).on(_._1._1._1._1._1._1._2.group === _.id)
					.filterOpt(domainIds)((q, ids) => q._1._1._1._1._1._2.id inSet ids)
					.filterOpt(specIds)((q, ids) => q._1._1._1._1._1._1._1._1.spec inSet ids)
					.filterOpt(specGroupIds)((q, ids) => q._1._1._1._1._1._1._1._2.group inSet ids)
					.filterOpt(actorIds)((q, ids) => q._1._1._1._1._1._1._1._1.actor inSet ids)
					.filterOpt(communityIds)((q, ids) => q._1._1._2.id inSet ids)
					.filterOpt(memberIds.organisationIds)((q, ids) => q._1._1._1._2.id inSet ids)
					.filterOpt(memberIds.systemIds)((q, ids) => q._1._1._1._1._1._1._1._1.sut inSet ids)
					.filterOpt(archivedFlagFilter(archived))((q, value) => q._1._1._1._1._1._1._2.archived === value)
					.map(x => (
						(x._1._1._2.id, x._1._1._2.shortname), // 1.1: Community ID, 1.2: Community shortname
						(x._1._1._1._2.id, x._1._1._1._2.shortname), // 2.1: Organisation ID, 2.2: Organisation shortname
						(x._1._1._1._1._2.id, x._1._1._1._1._2.shortname), // 3.1: System ID, 3.2: System shortname
						(x._1._1._1._1._1._2.id, x._1._1._1._1._1._2.shortname, x._1._1._1._1._1._2.fullname), // 4.1: Domain ID, 4.2: Domain shortname, 4.3: Domain fullname
						(x._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._2.actorId, x._1._1._1._1._1._1._2.name), // 5.1: Actor ID, 5.2: Actor identifier, 5.3: Actor name
						(x._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._1._2.displayOrder), // 6.1: Specification ID, 6.2: Specification shortname, 6.3: Specification fullname, 6.4: Specification order
						(x._1._1._1._1._1._1._1._1.result, x._1._1._1._1._1._1._1._1.testsession, x._1._1._1._1._1._1._1._1.updateTime), // 7.1: Result, 7.2: Session ID, 7.3: Update time
						(x._2.map(_.shortname), x._2.map(_.fullname), x._2.map(_.id), x._2.map(_.displayOrder)), // 8.1: Specification group shortname, 8.2: Specification group fullname, 8.3: Specification group ID, 8.4: Specification group order
						(x._1._2.isOptional, x._1._2.isDisabled, x._1._2.group) // 9.1: Test case optional, 9.2: Test case disabled, 9.3: Test case group ID
					))
			}
			// Apply sorting
			val sortColumnToApply = sortColumn.getOrElse("community")
			val sortOrderToApply = sortOrder.getOrElse("asc")
			DB.run(
				query.sortBy(x => {
						val community = x._1._2.asc
						val organisation = x._2._2.asc
						val system = x._3._2.asc
						val domain = x._4._2.asc
						val specification = x._6._2.asc
						val actor = x._5._2.asc
						val specificationGroup = x._8._1.getOrElse("").asc
						sortColumnToApply match {
							case "organisation" => (if (sortOrderToApply == "asc") organisation.asc else organisation.desc, community, system, domain, specificationGroup, specification, actor)
							case "system" => (if (sortOrderToApply == "asc") system.asc else system.desc, community, organisation, domain, specificationGroup, specification, actor)
							case "domain" => (if (sortOrderToApply == "asc") domain.asc else domain.desc, specificationGroup, specification, community, organisation, system, actor)
							case "specification" => (if (sortOrderToApply == "asc") specificationGroup.asc else specificationGroup.desc, specification, community, organisation, system, domain, actor)
							case "actor" => (if (sortOrderToApply == "asc") actor.asc else actor.desc, community, organisation, system, domain, specificationGroup, specification)
							case _ => (if (sortOrderToApply == "asc") community.asc else community.desc, organisation, system, domain, specificationGroup, specification, actor) // Community (or default)
						}
					})
					.result.map(_.toList)
			)
		}.zip(getArchivedActorIdsForStatusCheck(snapshotId, status, archived)).map { case (results, archivedActorIds) =>
			val resultBuilder = new ConformanceStatusBuilder[ConformanceStatementFull](recordDetails = false)
			results.foreach { result =>
				var specName = result._6._2
				if (result._8._1.nonEmpty) {
					specName = result._8._1.get + " - " + specName
				}
				var specNameFull = result._6._3
				if (result._8._2.nonEmpty) {
					specNameFull = result._8._2.get + " - " + specNameFull
				}
				val conformanceStatement = new ConformanceStatementFull(
					communityId = result._1._1, communityName = result._1._2, organizationId = result._2._1, organizationName = result._2._2,
					systemId = result._3._1, systemName = result._3._2, systemBadgeKey = "", systemDescription = None, systemVersion = None,
					domainId = result._4._1, domainName = result._4._2, domainNameFull = result._4._3, domainDescription = None, domainReportMetadata = None,
					actorId = result._5._1, actorName = result._5._2, actorFull = result._5._3, actorDescription = None, actorReportMetadata = None, actorApiKey = "",
					specificationId = result._6._1, specificationName = specName, specificationNameFull = specNameFull, specificationDescription = None, specificationReportMetadata = None, specificationDisplayOrder = result._6._4,
					specificationGroupId = result._8._3, specificationGroupName = result._8._1, specificationGroupDescription = None, specificationGroupReportMetadata = None, specificationGroupNameFull = result._8._1, specificationGroupDisplayOrder = result._8._4, specificationGroupOptionName = result._6._2, specificationGroupOptionNameFull = result._6._3,
					testSuiteId = None, testSuiteName = None, testSuiteDescription = None, testSuiteSpecReference = None, testSuiteSpecDescription = None, testSuiteSpecLink = None, testSuiteVersion = "", testSuiteOrder = None,
					testCaseId = None, testCaseName = None, testCaseDescription = None,
					testCaseOptional = Some(result._9._1), testCaseDisabled = Some(result._9._2), testCaseTags = None, testCaseOrder = None, testCaseSpecReference = None, testCaseSpecDescription = None, testCaseSpecLink = None, testCaseVersion = "",
					testCaseGroupId = result._9._3, testCaseGroupIdentifier = None, testCaseGroupName = None, testCaseGroupDescription = None,
					result = result._7._1, outputMessage = None, sessionId = result._7._2, updateTime = result._7._3,
					completedTests = 0L, failedTests = 0L, undefinedTests = 0L,
					completedOptionalTests = 0L, failedOptionalTests = 0L, undefinedOptionalTests = 0L,
					completedTestsToConsider = 0L, failedTestsToConsider = 0L, undefinedTestsToConsider = 0L)
				resultBuilder.addConformanceResult(conformanceStatement, result._9._1, result._9._2, result._9._3)
			}
			resultBuilder.getOverview(Some(new ConformanceStatusBuilder.FilterCriteria(
				dateFromFilterString(updateTimeStart),
				dateFromFilterString(updateTimeEnd),
				status, archivedActorIds))
			)
		}
	}

	private def valueOrNone(result: Option[String], withValue: Boolean): Option[String] = {
		if (withValue) {
			result
		} else {
			None
		}
	}

	private def toConformanceResult(result: ConformanceStatementTuple, systemId: Long, withDescriptions: Boolean): ConformanceStatement = {
			new ConformanceStatement(
				result._1._1, result._1._2, result._1._2, valueOrNone(result._1._3, withDescriptions), None,
				result._4._1, result._4._2, result._4._3, valueOrNone(result._4._4, withDescriptions), None,
				result._2._1, result._2._2, result._2._2, valueOrNone(result._2._4, withDescriptions), None,
				systemId, result._5._1, result._5._2,
				0L, 0L, 0L,
				0L, 0L, 0L,
				0L, 0L, 0L,
				result._3._1, result._3._2, valueOrNone(result._3._4, withDescriptions), None,
				result._2._3, result._3._3
			)
	}

	def getSystemInfoFromConformanceSnapshot(systemId: Long, snapshotId: Long): Future[System] = {
		DB.run(
			PersistenceSchema.conformanceSnapshotResults
				.join(PersistenceSchema.conformanceSnapshotSystems).on((q, sys) => q.snapshotId === sys.snapshotId && q.systemId === sys.id)
				.join(PersistenceSchema.conformanceSnapshotOrganisations).on((q, org) => q._1.snapshotId === org.snapshotId && q._1.organisationId === org.id)
				.join(PersistenceSchema.conformanceSnapshots).on(_._1._1.snapshotId === _.id)
				.filter(_._2.id === snapshotId)
				.filter(_._1._1._1.systemId === systemId)
			.map(x => (
				x._1._1._2, // System info
				x._1._2, // Organisation info
				x._2.community // Community ID
			)).result.head
		).map { result =>
			new System(result._1.id, result._1.shortname, result._1.fullname, result._1.description, None, result._1.apiKey, result._1.badgeKey,
				Some(Organizations(result._2.id, result._2.shortname, result._2.fullname, OrganizationType.Vendor.id.toShort, adminOrganization = false, None, None, None, template = false, None, result._2.apiKey, None, selfRegDefault = false, result._3)),
				None
			)
		}
	}

  def getConformanceStatementsForSystemPaged(page: Long, limit: Long, searchCriteria: ConformanceStatementSearchCriteria, systemId: Long, isAdmin: Boolean, snapshotId: Option[Long] = None, language: Option[String] = None): Future[SearchResult[ConformanceStatementItem]] = {
    getConformanceStatementsForSystem(systemId, None, snapshotId, language = language, includeArchived = searchCriteria.archived).flatMap { statements =>
      // Administrators need to also know of archived statements to be able to request their display.
      val hasStatements = if (statements.isEmpty && isAdmin && !searchCriteria.archived) {
        getConformanceStatementsForSystem(systemId, None, snapshotId, withResults = false, includeArchived = true).map(_.nonEmpty)
      } else {
        Future.successful(statements.nonEmpty)
      }
      hasStatements.map((statements, _))
    }.map { case (statements, hasStatements) =>
      // Apply paging.
      val filteredResults = if (searchCriteria.filteringNeeded()) {
        filterStatements(statements, searchCriteria, onlyCheckStatus = false)
      } else {
        statements
      }
      val pagingInfo = new PagingStatus(page, limit)
      SearchResult(
        pageStatements(filteredResults, pagingInfo),
        pagingInfo.count,
        Some(() => {
          Map("hasStatements" -> JsBoolean(hasStatements))
        })
      )
    }
  }

  private def filterStatements(statements: Iterable[ConformanceStatementItem], criteria: ConformanceStatementSearchCriteria, onlyCheckStatus: Boolean): Iterable[ConformanceStatementItem] = {
    statements.filter { childItem =>
      filterStatement(childItem, criteria, onlyCheckStatus)
    }
  }

  private def filterStatement(statement: ConformanceStatementItem, criteria: ConformanceStatementSearchCriteria, onlyCheckStatus: Boolean): Boolean = {
    val matches = criteria.checkItem(statement, onlyCheckStatus)
    if (statement.items.isEmpty || statement.items.get.isEmpty) {
      // This is a leaf.
      matches
    } else {
      // This is a parent item.
      val retainedChildren = if (matches) {
        filterStatements(statement.items.get, criteria, onlyCheckStatus = true)
      } else {
        filterStatements(statement.items.get, criteria, onlyCheckStatus)
      }
      statement.withChildren(retainedChildren)
      retainedChildren.nonEmpty
    }
  }

  private def pageStatements(statements: Iterable[ConformanceStatementItem], pagingInfo: PagingStatus): Iterable[ConformanceStatementItem] = {
    statements.filter { childItem =>
      pageStatement(childItem, pagingInfo)
    }
  }

  private def pageStatement(statement: ConformanceStatementItem, pagingInfo: PagingStatus): Boolean = {
    if (statement.items.isEmpty || statement.items.get.isEmpty) {
      // This is a leaf.
      pagingInfo.count += 1
      // Keep if within range.
      pagingInfo.count >= pagingInfo.minIndex && pagingInfo.count <= pagingInfo.maxIndex
    } else {
      val retainedChildren = pageStatements(statement.items.get, pagingInfo)
      statement.withChildren(retainedChildren)
      retainedChildren.nonEmpty
    }
  }

  def getConformanceStatementsForSystem(systemId: Long, actorId: Option[Long] = None, snapshotId: Option[Long] = None, withDescriptions: Boolean = false, withResults: Boolean = true, language: Option[String] = None, includeArchived: Boolean = true): Future[Iterable[ConformanceStatementItem]] = {
		DB.run(
			for {
				statements <- {
					var query: ConformanceStatementDbQuery = if (snapshotId.isEmpty) {
						// Latest status.
						PersistenceSchema.conformanceResults
							.join(PersistenceSchema.specifications).on(_.spec === _.id)
							.join(PersistenceSchema.actors).on(_._1.actor === _.id)
							.join(PersistenceSchema.domains).on(_._1._2.domain === _.id)
							.join(PersistenceSchema.testCases).on(_._1._1._1.testcase === _.id)
							.joinLeft(PersistenceSchema.specificationGroups).on(_._1._1._1._2.group === _.id)
							.filter(_._1._1._1._1._1.sut === systemId)
							.filterOpt(actorId)((q, id) => q._1._1._1._1._1.actor === id)
							.filterOpt(Option.when(!includeArchived)(false))((q, value) => q._1._1._1._2.archived === value)
							.map(x => (
								(x._1._1._2.id, x._1._1._2.fullname, x._1._1._2.description), // 1.1: Domain ID, 1.2: Domain name, 1.3: Description
								(x._1._1._1._1._2.id, x._1._1._1._1._2.fullname, x._1._1._1._1._2.displayOrder, x._1._1._1._1._2.description), // 2.1: Specification ID, 2.2: Specification name, 2.3: Specification display order, 2.4: Specification description
								(x._1._1._1._1._2.group, x._2.map(_.fullname), x._2.map(_.displayOrder), x._2.map(_.description).flatten), // 3.1: Specification group ID, 3.2: Specification group name, 3.3: Specification group display order, 3.4: Specification group description
								(x._1._1._1._2.id, x._1._1._1._2.actorId, x._1._1._1._2.name, x._1._1._1._2.desc), // 4.1: Actor ID, 4.2: Actor identifier, 4.3: Actor name, 4.4: Actor description
								(x._1._1._1._1._1.result, x._1._1._1._1._1.updateTime), // 5.1: Result, 5.2: Update time
								(x._1._2.isOptional, x._1._2.isDisabled, x._1._2.group) // 6.1: Optional test case, 6.2: Disabled test case, 6.3: Test case group
							))
					} else {
						PersistenceSchema.conformanceSnapshotResults
							.join(PersistenceSchema.conformanceSnapshotSpecifications).on((q, spec) => q.snapshotId === spec.snapshotId && q.specificationId === spec.id)
							.join(PersistenceSchema.conformanceSnapshotActors).on((q, act) => q._1.snapshotId === act.snapshotId && q._1.actorId === act.id)
							.join(PersistenceSchema.conformanceSnapshotDomains).on((q, dom) => q._1._1.snapshotId === dom.snapshotId && q._1._1.domainId === dom.id)
							.join(PersistenceSchema.conformanceSnapshotTestCases).on((q, tc) => q._1._1._1.snapshotId === tc.snapshotId && q._1._1._1.testCaseId === tc.id)
							.joinLeft(PersistenceSchema.conformanceSnapshotSpecificationGroups).on((q, sg) => q._1._1._1._1.snapshotId === sg.snapshotId && q._1._1._1._1.specificationGroupId === sg.id)
							.filter(_._1._1._1._1._1.snapshotId === snapshotId.get)
							.filter(_._1._1._1._1._1.systemId === systemId)
							.filterOpt(actorId)((q, id) => q._1._1._1._1._1.actorId === id)
							.filterOpt(Option.when(!includeArchived)(false))((q, value) => q._1._1._1._2.archived === value)
							.map(x => (
								(x._1._1._2.id, x._1._1._2.fullname, x._1._1._2.description), // 1.1: Domain ID, 1.2: Domain name, 1.3: Description
								(x._1._1._1._1._2.id, x._1._1._1._1._2.fullname, x._1._1._1._1._2.displayOrder, x._1._1._1._1._2.description), // 2.1: Specification ID, 2.2: Specification name, 2.3: Specification display order, 2.4: Specification description
								(x._1._1._1._1._1.specificationGroupId, x._2.map(_.fullname), x._2.map(_.displayOrder), x._2.map(_.description).flatten), // 3.1: Specification group ID, 3.2: Specification group name, 3.3: Specification group display order, 3.4: Specification group description
								(x._1._1._1._2.id, x._1._1._1._2.actorId, x._1._1._1._2.name, x._1._1._1._2.description), // 4.1: Actor ID, 4.2: Actor identifier, 4.3: Actor name, 4.4: Actor description
								(x._1._1._1._1._1.result, x._1._1._1._1._1.updateTime), // 5.1: Result, 5.2: Update time
								(x._1._2.isOptional, x._1._2.isDisabled, x._1._1._1._1._1.testCaseGroupId) // 6.1: Optional test case, 6.2: Disabled test case, 6.3: Test case group
							))
					}
					if (!withResults) {
						query = query.take(1)
					}
					query
						.result
						.map(rawResults => {
							if (withResults) {
								val resultBuilder = new ConformanceStatusBuilder[ConformanceStatement](recordDetails = false)
								rawResults.foreach { result =>
									resultBuilder.addConformanceResult(toConformanceResult(result, systemId, withDescriptions), result._6._1, result._6._2, result._6._3)
								}
								resultBuilder.getOverview(None)
							} else {
								rawResults.map(toConformanceResult(_, systemId, withDescriptions))
							}
						})
				}
				actorIdsToDisplay <- getActorIdsToDisplayInStatements(statements, snapshotId)
			} yield (statements, actorIdsToDisplay)
		).flatMap { results =>
			createConformanceItemTree(ConformanceItemTreeData(results._1, Some(results._2)), withResults, snapshotId, language = language, withDescriptions = withDescriptions)
		}
	}

	/**
	 * Return the resolved HTML documentation for a conformance statement page.
	 * Actor documentation takes precedence; if absent, specification documentation is used.
	 * Queries live tables or snapshot tables depending on whether snapshotId is defined.
	 */
	def getConformanceStatementDocumentation(actorId: Long, snapshotId: Option[Long], language: Option[String] = None): Future[Option[String]] = {
		// The result includes the specification whose documentation applies (if the actor has none).
		DB.run[(Option[String], Option[Long])](
			if (snapshotId.isDefined) {
				for {
					actorDoc <- PersistenceSchema.conformanceSnapshotActorDocumentation
						.filter(d => d.id === actorId && d.snapshotId === snapshotId.get)
						.map(_.documentation).result.headOption
					result <- {
						if (actorDoc.isDefined) {
							DBIO.successful((actorDoc, None))
						} else {
							// Fall back to specification documentation from the snapshot.
							PersistenceSchema.conformanceSnapshotResults
								.filter(r => r.actorId === actorId && r.snapshotId === snapshotId.get)
								.map(_.specificationId)
								.result.headOption
								.flatMap {
									case Some(specId) =>
										PersistenceSchema.conformanceSnapshotSpecificationDocumentation
											.filter(d => d.id === specId && d.snapshotId === snapshotId.get)
											.map(_.documentation).result.headOption
											.map(doc => (doc, Some(specId)))
									case None => DBIO.successful((None, None))
								}
						}
					}
				} yield result
			} else {
				for {
					actorDoc <- PersistenceSchema.actorDocumentation.filter(_.id === actorId).map(_.documentation).result.headOption
					result <- {
						if (actorDoc.isDefined) {
							DBIO.successful((actorDoc, None))
						} else {
							// Fall back to specification documentation.
							PersistenceSchema.specificationHasActors.filter(_.actorId === actorId).map(_.specId).result.headOption
								.flatMap {
									case Some(specId) =>
										PersistenceSchema.specificationDocumentation.filter(_.id === specId).map(_.documentation).result.headOption
											.map(doc => (doc, Some(specId)))
									case None => DBIO.successful((None, None))
								}
						}
					}
				} yield result
			}
		).flatMap { case (documentation, specificationId) =>
			if (documentation.isDefined && specificationId.isEmpty && language.isDefined) {
				// The documentation of the actor applies.
				dataTranslationManager.actorTexts(List(actorId), snapshotId, language).map { translations =>
					translations.get(actorId).flatMap(_.documentation).orElse(documentation)
				}
			} else if (documentation.isDefined && specificationId.isDefined && language.isDefined) {
				dataTranslationManager.specificationTexts(List(specificationId.get), snapshotId, language).map { translations =>
					translations.get(specificationId.get).flatMap(_.documentation).orElse(documentation)
				}
			} else {
				Future.successful(documentation)
			}
		}
	}

	def getActorIdsToDisplayInStatementsWrapper(statements: Iterable[ConformanceStatement], snapshotId: Option[Long]): Future[Set[Long]] = {
		DB.run(getActorIdsToDisplayInStatements(statements, snapshotId))
	}

	private def getActorIdsToDisplayInStatementsByCommunity(communityId: Long): DBIO[Set[Long]] = {
		for {
			communityDomainId <- PersistenceSchema.communities.filter(_.id === communityId).map(_.domain).result.headOption
			actorIds <- PersistenceSchema.testCaseHasActors
				.join(PersistenceSchema.actors).on(_.actor === _.id)
				.filter(_._1.sut === true)
				.filter(_._2.hidden === false)
				.filterOpt(communityDomainId)((q, domainId) => q._2.domain === domainId)
				.map(x => (x._1.specification, x._1.actor))
				.distinct
				.result
				.map { actorResults =>
					// This map gives us the SUT actors IDs per specification.
					val specMap = new mutable.HashMap[Long, mutable.HashSet[Long]]() // Spec ID to set of actor IDs
					actorResults.foreach { actorResult =>
						if (!specMap.contains(actorResult._1)) {
							specMap += (actorResult._1 -> new mutable.HashSet[Long]())
						}
						specMap(actorResult._1).add(actorResult._2)
					}
					// Return the actor IDs of the specifications that have more than one SUT actor.
					val ids = mutable.HashSet[Long]()
					specMap.filter(entry => entry._2.size > 1).values.foreach { idSet =>
						idSet.foreach { id =>
							ids += id
						}
					}
					ids.toSet
				}
		} yield actorIds
	}

	private def getActorIdsToDisplayInStatements(statements: Iterable[ConformanceStatement], snapshotId: Option[Long]): DBIO[Set[Long]] = {
		if (snapshotId.isDefined) {
			PersistenceSchema.conformanceSnapshotActors
				.filter(_.snapshotId === snapshotId.get)
				.filter(_.visible === true)
				.map(_.id)
				.result
				.map(_.toSet)
		} else {
			PersistenceSchema.testCaseHasActors
				.join(PersistenceSchema.actors).on(_.actor === _.id)
				.filter(_._1.specification inSet statements.map(_.specificationId))
				.filter(_._1.sut === true)
				.filter(_._2.hidden === false)
				.map(x => (x._1.specification, x._1.actor))
				.distinct
				.result
				.map { actorResults =>
					// This map gives us the SUT actors IDs per specification.
					val specMap = new mutable.HashMap[Long, mutable.HashSet[Long]]() // Spec ID to set of actor IDs
					actorResults.foreach { actorResult =>
						if (!specMap.contains(actorResult._1)) {
							specMap += (actorResult._1 -> new mutable.HashSet[Long]())
						}
						specMap(actorResult._1).add(actorResult._2)
					}
					// Check to see if the actor IDs we loaded previously have also other SUT actors.
					// If yes these are actors we will want to display.
					val actorIdsToDisplay = statements.filter { statement =>
						specMap(statement.specificationId).size > 1 // We have more than one actor as a SUT
					}.map(_.actorId)
					actorIdsToDisplay.toSet
				}
		}
	}

	/**
	 * Present the domain, specification group and specification of statements in a language (for reports and
	 * overviews): their names and descriptions are replaced by their translations, if any.
	 */
	def translateStatements(statements: List[ConformanceStatementFull], snapshotId: Option[Long], language: String): Future[List[ConformanceStatementFull]] = {
		translateStatementsExceptTests(statements, snapshotId, language).flatMap { translatedStatements =>
			// Texts of the test suites and test cases.
			val testCases = translatedStatements.flatMap(statement => statement.testCaseId.map(_ -> statement.testCaseTags)).toMap
			val testSuiteIds = translatedStatements.flatMap(_.testSuiteId).toSet
			if (testCases.isEmpty && testSuiteIds.isEmpty) {
				Future.successful(translatedStatements)
			} else {
				for {
					suiteTexts <- dataTranslationManager.testSuiteTexts(testSuiteIds, snapshotId, Some(language))
					caseTexts <- dataTranslationManager.testCaseTexts(testCases, snapshotId, Some(language))
          groupTexts <- dataTranslationManager.groupTexts(translatedStatements.flatMap(_.testCaseGroupId).toSet, snapshotId, Some(language))
				} yield {
					if (suiteTexts.isEmpty && caseTexts.isEmpty && groupTexts.isEmpty) {
						translatedStatements
					} else {
						translatedStatements.map { statement =>
							val suite = statement.testSuiteId.flatMap(suiteTexts.get)
							val testCase = statement.testCaseId.flatMap(caseTexts.get)
							val group = statement.testCaseGroupId.flatMap(groupTexts.get)
							if (suite.isEmpty && testCase.isEmpty && group.isEmpty) {
								statement
							} else {
								statement.copyWithTests(
									suite.flatMap(_.name).orElse(statement.testSuiteName),
									suite.flatMap(_.description).orElse(statement.testSuiteDescription),
									suite.flatMap(_.specDescription).orElse(statement.testSuiteSpecDescription),
									testCase.flatMap(_.name).orElse(statement.testCaseName),
									testCase.flatMap(_.description).orElse(statement.testCaseDescription),
									testCase.filter(_.tagTexts.nonEmpty).map(x => TagTranslations.translateTags(statement.testCaseTags, x.tagTexts)).getOrElse(statement.testCaseTags),
									testCase.flatMap(_.specDescription).orElse(statement.testCaseSpecDescription),
                  group.flatMap(_.name).orElse(statement.testCaseGroupName),
                  group.flatMap(_.description).orElse(statement.testCaseGroupDescription)
								)
							}
						}
					}
				}
			}
		}
	}

	private def translateStatementsExceptTests(statements: List[ConformanceStatementFull], snapshotId: Option[Long], language: String): Future[List[ConformanceStatementFull]] = {
		loadTranslatedTexts(collectTranslatableIdsOfStatements(statements), snapshotId, Some(language)).map { translated =>
			if (translated.isEmpty) {
				statements
			} else {
				statements.map { statementWithoutActorTexts =>
					val statement = translated.actors.get(statementWithoutActorTexts.actorId).map { texts =>
						statementWithoutActorTexts.copyWithActor(texts.name.getOrElse(statementWithoutActorTexts.actorFull), texts.description.orElse(statementWithoutActorTexts.actorDescription))
					}.getOrElse(statementWithoutActorTexts)
					val withDomain = translated.domains.get(statement.domainId).map { texts =>
						statement.copyWithDomain(texts.shortName.getOrElse(statement.domainName), texts.fullName.getOrElse(statement.domainNameFull), texts.description.orElse(statement.domainDescription))
					}.getOrElse(statement)
					val group = statement.specificationGroupId.flatMap(translated.groups.get)
					val specification = translated.specifications.get(statement.specificationId)
					if (group.isEmpty && specification.isEmpty) {
						withDomain
					} else {
						// The names of the specification include the group's name if the statement was presented with it.
						val withGroupPrefix = statement.specificationGroupId.isDefined && statement.specificationName != statement.specificationGroupOptionName
						val optionName = specification.flatMap(_.shortName).getOrElse(statement.specificationGroupOptionName)
						val optionNameFull = specification.flatMap(_.fullName).getOrElse(statement.specificationGroupOptionNameFull)
						val groupName = group.flatMap(_.shortName).orElse(statement.specificationGroupName)
						val groupNameFull = if (withGroupPrefix) {
							group.flatMap(_.fullName).getOrElse(statement.specificationNameFull.stripSuffix(" - " + statement.specificationGroupOptionNameFull))
						} else {
							""
						}
						withDomain.copyWithSpecification(
							if (withGroupPrefix) groupName.getOrElse("") + " - " + optionName else optionName,
							if (withGroupPrefix) groupNameFull + " - " + optionNameFull else optionNameFull,
							specification.flatMap(_.description).orElse(statement.specificationDescription),
							groupName,
							group.flatMap(_.description).orElse(statement.specificationGroupDescription),
							group.flatMap(_.shortName).orElse(statement.specificationGroupNameFull),
							optionName,
							optionNameFull
						)
					}
				}
			}
		}
	}

	def createConformanceItemTree(data: ConformanceItemTreeData, withResults: Boolean, snapshotId: Option[Long], testSuiteMapper: Option[ConformanceStatement => List[ConformanceTestSuite]] = None, language: Option[String] = None, withDescriptions: Boolean = true): Future[List[ConformanceStatementItem]] = {
		val actorIdsToDisplay = if (data.actorIdsToDisplay.isDefined) {
			Future.successful(data.actorIdsToDisplay.get)
		} else {
			DB.run(getActorIdsToDisplayInStatements(data.statements, snapshotId))
		}
		// Translated texts (live ones, or the copies of a snapshot).
		val translatedTexts = loadTranslatedTexts(collectTranslatableIdsOfStatements(data.statements), snapshotId, language)
		(for {
			ids <- actorIdsToDisplay
			translated <- translatedTexts
		} yield (ids, translated.domains, translated.groups, translated.specifications, translated.actors)).map { case (actorIds, translatedDomains, translatedGroups, translatedSpecifications, translatedActors) =>
			// Descriptions (translated or not) are only included when requested.
			def descriptionToUse(translated: Option[String], stored: Option[String]): Option[String] = if (withDescriptions) translated.orElse(stored) else None
			// Convert to hierarchical item structure.
			val domainMap = new mutable.HashMap[Long, (ConformanceStatementItem,
				mutable.HashMap[Long, (ConformanceStatementItem, mutable.HashMap[Long, (ConformanceStatementItem, ListBuffer[ConformanceStatementItem])])], // Specification groups pointing to specifications
				mutable.HashMap[Long, (ConformanceStatementItem, ListBuffer[ConformanceStatementItem])], // Specifications not in groups
				)]()
			data.statements.foreach { statement =>
				val actorResults = if (withResults) {
					Some(ConformanceStatementResults(
						statement.updateTime,
						statement.completedTests, statement.failedTests, statement.undefinedTests,
						statement.completedOptionalTests, statement.failedOptionalTests, statement.undefinedOptionalTests,
						statement.completedTestsToConsider, statement.failedTestsToConsider, statement.undefinedTestsToConsider,
						// If a test suite mapper is defined we are interested in also recording the test suites and test cases per statement. This will be handled by the mapper.
						testSuiteMapper.map(_.apply(statement))
					))
				} else {
					None
				}
				val actorItem = ConformanceStatementItem(statement.actorId, translatedActors.get(statement.actorId).flatMap(_.name).getOrElse(statement.actorFull), descriptionToUse(translatedActors.get(statement.actorId).flatMap(_.description), statement.actorDescription), statement.actorReportMetadata, ConformanceStatementItemType.ACTOR, None, 0,
					actorResults, actorIds.contains(statement.actorId),
						storedNameIfTranslated(translatedActors.get(statement.actorId).flatMap(_.name).getOrElse(statement.actorFull), statement.actorFull)
				)
				if (!domainMap.contains(statement.domainId)) {
					domainMap += (statement.domainId -> (ConformanceStatementItem(statement.domainId, translatedDomains.get(statement.domainId).flatMap(_.fullName).getOrElse(statement.domainNameFull), descriptionToUse(translatedDomains.get(statement.domainId).flatMap(_.description), statement.domainDescription), statement.domainReportMetadata, ConformanceStatementItemType.DOMAIN, None, 0, storedName = storedNameIfTranslated(translatedDomains.get(statement.domainId).flatMap(_.fullName).getOrElse(statement.domainNameFull), statement.domainNameFull)), new mutable.HashMap(), new mutable.HashMap()))
				}
				val domainEntry = domainMap(statement.domainId)
				if (statement.specificationGroupId.isDefined) {
					// Specification group
					if (!domainEntry._2.contains(statement.specificationGroupId.get)) {
						// Record the specification group (its name is the short name for full statements and the full name otherwise).
						domainEntry._2 += (statement.specificationGroupId.get -> (
							ConformanceStatementItem(statement.specificationGroupId.get, translatedGroups.get(statement.specificationGroupId.get).flatMap(texts => if (statement.isInstanceOf[ConformanceStatementFull]) texts.shortName else texts.fullName).getOrElse(statement.specificationGroupName.get), descriptionToUse(translatedGroups.get(statement.specificationGroupId.get).flatMap(_.description), statement.specificationGroupDescription), statement.specificationGroupReportMetadata, ConformanceStatementItemType.SPECIFICATION_GROUP, None, statement.specificationGroupDisplayOrder.getOrElse(0),
									storedName = storedNameIfTranslated(translatedGroups.get(statement.specificationGroupId.get).flatMap(texts => if (statement.isInstanceOf[ConformanceStatementFull]) texts.shortName else texts.fullName).getOrElse(statement.specificationGroupName.get), statement.specificationGroupName.get)),
							new mutable.HashMap())
							)
					}
					val specificationGroupEntry = domainEntry._2(statement.specificationGroupId.get)
					if (!specificationGroupEntry._2.contains(statement.specificationId)) {
						// Record the specification
						specificationGroupEntry._2 += (statement.specificationId -> (ConformanceStatementItem(statement.specificationId, translatedSpecifications.get(statement.specificationId).flatMap(_.fullName).getOrElse(statement.specificationNameFull), descriptionToUse(translatedSpecifications.get(statement.specificationId).flatMap(_.description), statement.specificationDescription), statement.specificationReportMetadata, ConformanceStatementItemType.SPECIFICATION, None, statement.specificationDisplayOrder, storedName = storedNameIfTranslated(translatedSpecifications.get(statement.specificationId).flatMap(_.fullName).getOrElse(statement.specificationNameFull), statement.specificationNameFull)), new ListBuffer))
					}
					// Record the actor
					val specificationEntry = specificationGroupEntry._2(statement.specificationId)
					specificationEntry._2 += actorItem
				} else {
					// Specification not in group
					if (!domainEntry._3.contains(statement.specificationId)) {
						domainEntry._3 += (statement.specificationId -> (ConformanceStatementItem(statement.specificationId, translatedSpecifications.get(statement.specificationId).flatMap(_.fullName).getOrElse(statement.specificationNameFull), descriptionToUse(translatedSpecifications.get(statement.specificationId).flatMap(_.description), statement.specificationDescription), statement.specificationReportMetadata, ConformanceStatementItemType.SPECIFICATION, None, statement.specificationDisplayOrder, storedName = storedNameIfTranslated(translatedSpecifications.get(statement.specificationId).flatMap(_.fullName).getOrElse(statement.specificationNameFull), statement.specificationNameFull)), new ListBuffer))
					}
					// Record the actor
					val specificationEntry = domainEntry._3(statement.specificationId)
					specificationEntry._2 += actorItem
				}

			}
			// Now convert the collected children to their final form.
			val domains = domainMap.values.map { domainEntry =>
				val specificationGroups = domainEntry._2.values.map { specificationGroupEntry =>
					val specifications = specificationGroupEntry._2.values.map { specificationEntry =>
						specificationEntry._1.withChildren(specificationEntry._2.toList)
					}
					specificationGroupEntry._1.withChildren(specifications.toSeq)
				}
				val specifications = domainEntry._3.values.map { specificationEntry =>
					specificationEntry._1.withChildren(specificationEntry._2.toList)
				}
				domainEntry._1.withChildren(specificationGroups.toSeq ++ specifications.toSeq)
			}
			sortConformanceStatementItems(domains.toList, language).toList
		}
	}

	private def sortConformanceStatementItems(items: Iterable[ConformanceStatementItem], language: Option[String]): Iterable[ConformanceStatementItem] = {
		// Names are compared as presented, in the language of the request when there is one.
		// Only needed if translated names are presented (otherwise the stored names keep their usual order).
		val collator = dataTranslationManager.translationLanguage(language).map(x => java.text.Collator.getInstance(java.util.Locale.forLanguageTag(x)))
		sortConformanceStatementItems(items, (a: String, b: String) => collator.map(_.compare(a, b)).getOrElse(a.compareTo(b)))
	}

	private def sortConformanceStatementItems(items: Iterable[ConformanceStatementItem], compareNames: (String, String) => Int): Iterable[ConformanceStatementItem] = {
		val sortedItems = new ListBuffer[ConformanceStatementItem]()
		items.foreach { item =>
			if (item.items.isDefined && item.items.get.nonEmpty) {
				sortedItems += item.withChildren(sortConformanceStatementItems(item.items.get, compareNames))
			} else {
				sortedItems += item
			}
		}
		sortedItems.sortWith((a, b) => {
			(a.displayOrder < b.displayOrder) || (a.displayOrder == b.displayOrder && compareNames(a.name, b.name) < 0)
		}).toSeq
	}

	def updateStatementConfiguration(userId: Long, systemId: Long, actorId: Long,
																	 organisationPropertyValues: Option[List[OrganisationParameterValues]],
																	 systemPropertyValues: Option[List[SystemParameterValues]],
																	 statementPropertyValues: Option[List[Configs]],
																	 organisationPropertyFiles: Map[Long, FileInfo],
																	 systemPropertyFiles: Map[Long, FileInfo],
																	 statementPropertyFiles: Map[Long, FileInfo]
																	): Future[Unit] = {
		val onSuccessCalls = mutable.ListBuffer[() => _]()
		val dbAction = for {
			// The configuration of an archived statement cannot be updated.
			actorArchived <- PersistenceSchema.actors.filter(_.id === actorId).map(_.archived).result.head
			_ <- if (actorArchived) {
				DBIO.failed(UserException(ErrorCodes.API_ACTOR_ARCHIVED, I18nMessage("error.statement.archivedConfiguration")))
			} else {
				DBIO.successful(())
			}
			// Check if the user is the admin (to see if she can update admin-only properties).
			isAdmin <- PersistenceSchema.users.filter(_.id === userId).map(x => x.role).result.head.map(x => {
				x == UserRole.CommunityAdmin.id.toShort || x == UserRole.SystemAdmin.id.toShort
			})
			// Retrieve community ID.
			systemIds <- PersistenceSchema.systems
				.join(PersistenceSchema.organizations).on(_.owner === _.id)
				.filter(_._1.id === systemId)
				.map(x => (x._1.id, x._1.owner, x._2.community)) // (system ID, organisation ID, community ID)
				.result
				.head
			// Update organisation properties.
			_ <- {
				if (organisationPropertyValues.isDefined) {
					organisationManager.saveOrganisationParameterValues(systemIds._2, systemIds._3, isAdmin, organisationPropertyValues.get, organisationPropertyFiles, onSuccessCalls)
				} else {
					DBIO.successful(())
				}
			}
			// Update system properties.
			_ <- {
				if (systemPropertyValues.isDefined) {
					systemManager.saveSystemParameterValues(systemId, systemIds._3, isAdmin, systemPropertyValues.get, systemPropertyFiles, onSuccessCalls)
				} else {
					DBIO.successful(())
				}
			}
			// Update statement properties.
			_ <- {
				if (statementPropertyValues.isDefined) {
					saveStatementParameterValues(systemId, actorId, isAdmin, statementPropertyValues.get, statementPropertyFiles, onSuccessCalls)
				} else {
					DBIO.successful(())
				}
			}
		} yield systemIds._3 // communityID
		DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map { communityId =>
			triggerHelper.publishTriggerEvent(new ConformanceStatementUpdatedEvent(communityId, systemId, actorId))
		}.map(_ => ())
	}

	private def saveStatementParameterValues(systemId: Long, actorId: Long, isAdmin: Boolean, values: List[Configs], files: Map[Long, FileInfo], onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
		for {
			providedParameters <- {
				val tempMap = new mutable.HashMap[Long, Configs]()
				values.foreach{ v =>
					tempMap += (v.parameter -> v)
				}
				DBIO.successful(tempMap.toMap)
			}
			// Load parameter definitions for the actor
			parameterDefinitions <- PersistenceSchema.parameters
				.join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
				.filter(_._2.actor === actorId)
				.map(_._1)
				.result
			// Make updates
			_ <- {
				val actions = new ListBuffer[DBIO[_]]()
				parameterDefinitions.foreach { parameterDefinition =>
					if ((!parameterDefinition.adminOnly && !parameterDefinition.hidden) || isAdmin) {
						val matchedProvidedParameter = providedParameters.get(parameterDefinition.id)
						if (matchedProvidedParameter.isDefined) {
							// Create or update
							if (parameterDefinition.kind != PropertyKind.SECRET || (parameterDefinition.kind == PropertyKind.SECRET && matchedProvidedParameter.get.value != "")) {
								// Special case: No update for secret parameters that are defined but not updated.
								var valueToSet = matchedProvidedParameter.get.value
								var existingBinaryNotUpdated = false
								var contentTypeToSet: Option[String] = None
								if (parameterDefinition.kind == PropertyKind.SECRET) {
									// Encrypt secret value at rest.
									valueToSet = MimeUtil.encryptString(valueToSet)
								} else if (parameterDefinition.kind == PropertyKind.BINARY) {
									// Store file.
									if (files.contains(parameterDefinition.id)) {
										contentTypeToSet = files(parameterDefinition.id).contentType
										onSuccessCalls += (() => repositoryUtils.setStatementParameterFile(parameterDefinition.id, systemId, files(parameterDefinition.id).file))
									} else {
										existingBinaryNotUpdated = true
									}
								} else if (parameterDefinition.kind == PropertyKind.RICH_TEXT) {
									// Sanitise rich text content before storing it.
									valueToSet = HtmlUtil.sanitizeMinimalEditorContent(valueToSet)
								}
								if (!existingBinaryNotUpdated) {
									actions += PersistenceSchema.configs.filter(_.parameter === parameterDefinition.id).filter(_.system === systemId).delete
									actions += (PersistenceSchema.configs += Configs(systemId, matchedProvidedParameter.get.parameter, parameterDefinition.endpoint, valueToSet, contentTypeToSet))
								}
							}
						} else {
							// Delete existing (if present)
							onSuccessCalls += (() => repositoryUtils.deleteStatementParameterFile(parameterDefinition.id, systemId))
							actions += PersistenceSchema.configs.filter(_.parameter === parameterDefinition.id).filter(_.system === systemId).delete
						}
					}
				}
				if (actions.nonEmpty) {
					DBIO.seq(actions.toList.map(a => a): _*)
				} else {
					DBIO.successful(())
				}
			}
		} yield ()
	}

	def getStatementParameterValues(systemId: Long, actorId: Long): Future[List[ParametersWithValue]] = {
		DB.run(PersistenceSchema.parameters
			.join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
			.joinLeft(PersistenceSchema.configs).on((p, v) => p._1.id === v.parameter && v.system === systemId)
			.filter(_._1._2.actor === actorId)
			.sortBy(x => (x._1._2.id.asc, x._1._1.displayOrder.asc, x._1._1.name.asc))
			.map(x => (x._1._1, x._2))
			.result
		).map { results =>
			results.toList.map(r => new ParametersWithValue(r._1, r._2))
		}
	}

	def getSystemConfigurationStatus(systemId: Long, actorId: Long): Future[List[SystemConfigurationEndpoint]] = {
		val action = for {
			// Load the configured parameters for the system (mapped by parameter ID).
			configuredParameters <- PersistenceSchema.configs
				.join(PersistenceSchema.parameters).on(_.parameter === _.id)
				.join(PersistenceSchema.endpoints).on(_._2.endpoint === _.id)
				.filter(_._1._1.system === systemId)
				.filter(_._2.actor === actorId)
				.map(x => (
					x._1._2.id, // Parameter ID
					x._1._1.value, // Config value
					x._1._1.contentType, // Content type
				)).result
				.map { configuredParameters =>
					val configuredParametersMap = mutable.Map[Long, (String, Option[String])]()
					configuredParameters.foreach{ config =>
						configuredParametersMap += (config._1 -> (config._2, config._3))
					}
					configuredParametersMap.toMap
				}
			// Load the endpoints for the actor.
			expectedEndpoints <- PersistenceSchema.endpoints
				.filter(_.actor === actorId)
				.sortBy(_.name.asc)
				.result
			// Load a map pf endpoints to expected parameters.
			endpointParameters <- PersistenceSchema.parameters
				.filter(_.endpoint inSet expectedEndpoints.map(_.id))
				.sortBy(x => (x.endpoint.asc, x.displayOrder.asc, x.name.asc))
				.result
				.map { params =>
					val parameterMap = new mutable.HashMap[Long, ListBuffer[models.Parameters]]
					params.foreach { parameter =>
						val buffer = if (parameterMap.contains(parameter.endpoint)) {
							parameterMap(parameter.endpoint)
						} else {
							val temp = new ListBuffer[models.Parameters]
							parameterMap += (parameter.endpoint -> temp)
							temp
						}
						buffer += parameter
					}
					parameterMap.view.mapValues(_.toList).toMap
				}
			// Produce final results.
			results <- {
				val endpointList: List[SystemConfigurationEndpoint] = expectedEndpoints.map(expectedEndpoint => {
					val expectedParameters = endpointParameters.get(expectedEndpoint.id)
					var parameterList: Option[List[SystemConfigurationParameter]] = None
					if (expectedParameters.isDefined && expectedParameters.get.nonEmpty) {
						parameterList = Some(expectedParameters.get.map(expectedParameter => {
							val parameterValue = configuredParameters.get(expectedParameter.id)
							var config: Option[Configs] = None
							if (parameterValue.isDefined) {
								config = Some(Configs(systemId, expectedParameter.id, expectedParameter.endpoint, parameterValue.get._1, parameterValue.get._2))
							}
							new SystemConfigurationParameter(expectedParameter, config.isDefined, config)
						}))
					}
					new SystemConfigurationEndpoint(expectedEndpoint, parameterList)
				}).toList
				DBIO.successful(endpointList)
			}
		} yield results
		DB.run(action)
	}

	def deleteConformanceStatementsForDomainAndCommunity(domainId: Long, communityId: Long, onSuccess: mutable.ListBuffer[() => _]): DBIO[_] = {
		val action = for {
			actorIds <- PersistenceSchema.actors.filter(_.domain === domainId).map(x => x.id).result.map(_.toList)
			systemIds <- PersistenceSchema.systems.join(PersistenceSchema.organizations).on(_.owner === _.id).filter(_._2.community === communityId).map(x => x._1.id).result.map(_.toList)
			_ <- {
				val actions = ListBuffer[DBIO[_]]()
				systemIds.foreach { systemId =>
					actions += systemManager.deleteConformanceStatements(systemId, actorIds, onSuccess)
				}
				toDBIO(actions)
			}
		} yield ()
		action
	}

	def getStatementParametersByCommunityId(communityId: Long): Future[List[StatementParameterMinimal]] = {
		DB.run(
			for {
				domainId <- PersistenceSchema.communities.filter(_.id === communityId).map(_.domain).result.head
				parameters <- {
					if (domainId.isDefined) {
						PersistenceSchema.parameters
							.join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
							.join(PersistenceSchema.actors).on(_._2.actor === _.id)
							.filter(_._2.domain === domainId.get)
							.sortBy(_._1._1.name.asc)
							.map(x => (x._1._1.id, x._1._1.name, x._1._1.testKey, x._1._1.kind))
							.result
					} else {
						DBIO.successful(Seq.empty)
					}
				}
			} yield parameters
		).map { results =>
			// Keep only uniquely named parameters.
			val addedNames = new mutable.HashSet[String]()
			val parametersToUse = new ListBuffer[StatementParameterMinimal]()
			results.foreach { param =>
				if (!addedNames.contains(param._3)) {
					parametersToUse += StatementParameterMinimal(param._1, param._2, param._3, param._4)
					addedNames += param._3
				}
			}
			parametersToUse.toList
		}
	}

	def createConformanceSnapshot(communityId: Long, label: String, publicLabel: Option[String], isPublic: Boolean, translations: FieldTranslations = Map.empty): Future[ConformanceSnapshot] = {
		val snapshotTime = TimeUtil.getCurrentTimestamp()
		val apiKey = CryptoUtil.generateApiKey()
		val onSuccessCalls = mutable.ListBuffer[() => _]()
		val dbAction = for {
			// Load statement data
			communityResults <- {
				PersistenceSchema.conformanceResults
					.join(PersistenceSchema.specifications).on(_.spec === _.id)
					.joinLeft(PersistenceSchema.specificationGroups).on(_._2.group === _.id)
					.join(PersistenceSchema.actors).on(_._1._1.actor === _.id)
					.join(PersistenceSchema.domains).on(_._2.domain === _.id)
					.join(PersistenceSchema.systems).on(_._1._1._1._1.sut === _.id)
					.join(PersistenceSchema.organizations).on(_._2.owner === _.id)
					.join(PersistenceSchema.testSuites).on(_._1._1._1._1._1._1.testsuite === _.id)
					.join(PersistenceSchema.testCases).on(_._1._1._1._1._1._1._1.testcase === _.id)
					.joinLeft(PersistenceSchema.testCaseGroups).on(_._2.group === _.id)
					.filter(_._1._1._1._2.community === communityId)
					.filter(_._1._1._1._2.adminOrganization === false)
					.map(x => (
						(x._1._1._1._2.id, x._1._1._1._2.shortname, x._1._1._1._2.fullname, x._1._1._1._2.apiKey), // 1. Organisation
						(x._1._1._1._1._2.id, x._1._1._1._1._2.shortname, x._1._1._1._1._2.fullname, x._1._1._1._1._2.description, x._1._1._1._1._2.apiKey, x._1._1._1._1._2.badgeKey, x._1._1._1._1._2.version), // 2. System
						(x._1._1._1._1._1._2.id, x._1._1._1._1._1._2.shortname, x._1._1._1._1._1._2.fullname, x._1._1._1._1._1._2.description, x._1._1._1._1._1._2.reportMetadata), // 3. Domain
						(x._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._2.actorId, x._1._1._1._1._1._1._2.name, x._1._1._1._1._1._1._2.desc, x._1._1._1._1._1._1._2.apiKey, x._1._1._1._1._1._1._2.reportMetadata, x._1._1._1._1._1._1._2.archived), // 4. Actor
						(x._1._1._1._1._1._1._1._1._2.id, x._1._1._1._1._1._1._1._1._2.shortname, x._1._1._1._1._1._1._1._1._2.fullname, x._1._1._1._1._1._1._1._1._2.description, x._1._1._1._1._1._1._1._1._2.apiKey, x._1._1._1._1._1._1._1._1._2.displayOrder, x._1._1._1._1._1._1._1._1._2.reportMetadata, x._1._1._1._1._1._1._1._1._2.archived), // 5. Specification
						(x._1._1._1._1._1._1._1._2.map(_.id), x._1._1._1._1._1._1._1._2.map(_.shortname), x._1._1._1._1._1._1._1._2.map(_.fullname), x._1._1._1._1._1._1._1._2.map(_.description), x._1._1._1._1._1._1._1._2.map(_.displayOrder), x._1._1._1._1._1._1._1._2.map(_.reportMetadata)), // 6. Specification group
						(x._1._2.id, x._1._2.shortname, x._1._2.fullname, x._1._2.description, x._1._2.testSuiteOrder, x._1._2.identifier, x._1._2.isOptional, x._1._2.isDisabled, x._1._2.tags, x._1._2.specReference, x._1._2.specDescription, x._1._2.specLink, x._1._2.version), // 7. Test case
						(x._1._1._2.id, x._1._1._2.shortname, x._1._1._2.fullname, x._1._1._2.description, x._1._1._2.identifier, x._1._1._2.specReference, x._1._1._2.specDescription, x._1._1._2.specLink, x._1._1._2.version, x._1._1._2.order), // 8. Test suite
						(x._1._1._1._1._1._1._1._1._1.result, x._1._1._1._1._1._1._1._1._1.testsession, x._1._1._1._1._1._1._1._1._1.updateTime, x._1._1._1._1._1._1._1._1._1.outputMessage), // 9. Result
						(x._2.map(_.id), x._2.map(_.identifier), x._2.map(_.name).flatten, x._2.map(_.description).flatten) // 10. Test case group
					))
					.result
			}
			// Create snapshot
			snapshotId <- PersistenceSchema.insertConformanceSnapshot += ConformanceSnapshot(0L, label, publicLabel, snapshotTime, apiKey, isPublic, communityId)
			_ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceSnapshot, snapshotId.toString, translations)
			// Determine which actor IDs should be displayed when viewing conformance statements.
			visibleActorsIds <- getActorIdsToDisplayInStatementsByCommunity(communityId)
			// Populate snapshot
			_ <- {
				val dbActions = new ListBuffer[DBIO[_]]
				// Keep already processed data IDs in sets to avoid double processing errors.
				val addedOrganisations = new mutable.HashSet[Long]()
				val addedSystems = new mutable.HashSet[Long]()
				val addedDomains = new mutable.HashSet[Long]()
				val addedActors = new mutable.HashSet[Long]()
				val addedSpecifications = new mutable.HashSet[Long]()
				val addedSpecificationGroups = new mutable.HashSet[Long]()
				val addedTestCases = new mutable.HashSet[Long]()
				val addedTestCaseGroups = new mutable.HashSet[Long]()
				val addedTestSuites = new mutable.HashSet[Long]()
				communityResults.foreach { result =>
					// 1. Organisation
					dbActions += addIfNotProcessed(addedOrganisations, result._1._1, () => PersistenceSchema.conformanceSnapshotOrganisations += ConformanceSnapshotOrganisation(id = result._1._1, shortname = result._1._2, fullname = result._1._3, apiKey = result._1._4, snapshotId = snapshotId))
					// 2. System
					dbActions += addIfNotProcessed(addedSystems, result._2._1, () => PersistenceSchema.conformanceSnapshotSystems += ConformanceSnapshotSystem(id = result._2._1, shortname = result._2._2, fullname = result._2._3, version = result._2._7, description = result._2._4, apiKey = result._2._5, badgeKey = result._2._6, snapshotId = snapshotId))
					// 3. Domain
					dbActions += addIfNotProcessed(addedDomains, result._3._1, () => PersistenceSchema.conformanceSnapshotDomains += ConformanceSnapshotDomain(id = result._3._1, shortname = result._3._2, fullname = result._3._3, description = result._3._4, reportMetadata = result._3._5, snapshotId = snapshotId))
					// 4. Actor
					dbActions += addIfNotProcessed(addedActors, result._4._1, () => PersistenceSchema.conformanceSnapshotActors += ConformanceSnapshotActor(id = result._4._1, actorId = result._4._2, name = result._4._3, description = result._4._4, reportMetadata = result._4._6, visible = visibleActorsIds.contains(result._4._1), apiKey = result._4._5, snapshotId = snapshotId, archived = result._4._7))
					// 5. Specification
					dbActions += addIfNotProcessed(addedSpecifications, result._5._1, () => PersistenceSchema.conformanceSnapshotSpecifications += ConformanceSnapshotSpecification(id = result._5._1, shortname = result._5._2, fullname = result._5._3, description = result._5._4, reportMetadata = result._5._7, apiKey = result._5._5, displayOrder = result._5._6, snapshotId = snapshotId, archived = result._5._8))
					// 6. Specification group
					if (result._6._1.isDefined) {
						dbActions += addIfNotProcessed(addedSpecificationGroups, result._6._1.get, () => PersistenceSchema.conformanceSnapshotSpecificationGroups += ConformanceSnapshotSpecificationGroup(id = result._6._1.get, shortname = result._6._2.get, fullname = result._6._3.get, description = result._6._4.flatten, reportMetadata = result._6._6.flatten, displayOrder = result._6._5.get, snapshotId = snapshotId))
					}
					// 7. Test case
					dbActions += addIfNotProcessed(addedTestCases, result._7._1, () => PersistenceSchema.conformanceSnapshotTestCases += ConformanceSnapshotTestCase(id = result._7._1, shortname = result._7._2, fullname = result._7._3, description = result._7._4, version = result._7._13, testSuiteOrder = result._7._5, identifier = result._7._6, isOptional = result._7._7, isDisabled = result._7._8, tags = result._7._9, specReference = result._7._10, specDescription = result._7._11, specLink = result._7._12, snapshotId = snapshotId))
					// 8. Test case group
					if (result._10._1.isDefined) {
						dbActions += addIfNotProcessed(addedTestCaseGroups, result._10._1.get, () => PersistenceSchema.conformanceSnapshotTestCaseGroups += ConformanceSnapshotTestCaseGroup(id = result._10._1.get, identifier = result._10._2.get, name = result._10._3, description = result._10._4, snapshotId = snapshotId))
					}
					// 9. Test suite
					dbActions += addIfNotProcessed(addedTestSuites, result._8._1, () => PersistenceSchema.conformanceSnapshotTestSuites += ConformanceSnapshotTestSuite(id = result._8._1, shortname = result._8._2, fullname = result._8._3, description = result._8._4, version = result._8._9, identifier = result._8._5, order = result._8._10, specReference = result._8._6, specDescription = result._8._7, specLink = result._8._8, snapshotId = snapshotId))
					// 10. Result
					dbActions += (PersistenceSchema.insertConformanceSnapshotResult += ConformanceSnapshotResult(
						id = 0L, snapshotId = snapshotId, organisationId = result._1._1, systemId = result._2._1, domainId = result._3._1,
						actorId = result._4._1, specId = result._5._1, specGroupId = result._6._1,
						testCaseId = result._7._1, testCaseGroupId = result._10._1, testSuiteId = result._8._1,
						result = result._9._1, testSession = result._9._2, updateTime = result._9._3, outputMessage = result._9._4)
					)
				}
				toDBIO(dbActions)
			}
			// Copy specification and actor documentation to snapshot.
			_ <- {
				val specIds = communityResults.map(_._5._1).toSet
				val actorIds = communityResults.map(_._4._1).toSet
				for {
					specDocs <- PersistenceSchema.specificationDocumentation.filter(_.id inSet specIds).result
					_ <- DBIO.seq(specDocs.map(doc =>
						PersistenceSchema.conformanceSnapshotSpecificationDocumentation +=
							models.snapshot.ConformanceSnapshotSpecificationDocumentation(doc.id, snapshotId, doc.documentation)
					): _*)
					actorDocs <- PersistenceSchema.actorDocumentation.filter(_.id inSet actorIds).result
					_ <- DBIO.seq(actorDocs.map(doc =>
						PersistenceSchema.conformanceSnapshotActorDocumentation +=
							models.snapshot.ConformanceSnapshotActorDocumentation(doc.id, snapshotId, doc.documentation)
					): _*)
				} yield ()
			}
			// Copy the translations of the domains to the snapshot.
			_ <- {
				val domainIds = communityResults.map(_._3._1).toSet
				onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntitySnapshotDomain, None))
					onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntitySnapshotActor, None))
				dataTranslationManager.copyAction(DataTranslationManager.EntityDomain, DataTranslationManager.EntitySnapshotDomain, domainIds.map(id => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap)
			}
			// Copy the translations of the specifications and specification groups to the snapshot.
			_ <- {
				val specificationIds = communityResults.map(_._5._1).toSet
				val groupIds = communityResults.flatMap(_._6._1).toSet
				onSuccessCalls += (() => {
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotSpecification, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotSpecificationGroup, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotTestSuite, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotTestCase, None)
				})
				DBIO.seq(
					dataTranslationManager.copyAction(DataTranslationManager.EntitySpecification, DataTranslationManager.EntitySnapshotSpecification, specificationIds.map(id => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap),
					dataTranslationManager.copyAction(DataTranslationManager.EntitySpecificationGroup, DataTranslationManager.EntitySnapshotSpecificationGroup, groupIds.map(id => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap),
						// Actors (the documentation of the properties is not part of snapshots).
						dataTranslationManager.copyAction(DataTranslationManager.EntityActor, DataTranslationManager.EntitySnapshotActor, communityResults.map(_._4._1).toSet.map((id: Long) => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap, Set(DataTranslationManager.FieldPropertyDocumentation)),
						// Test suites and test cases (the documentation is not part of snapshots).
						dataTranslationManager.copyAction(DataTranslationManager.EntityTestSuite, DataTranslationManager.EntitySnapshotTestSuite, communityResults.map(_._8._1).toSet.map((id: Long) => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap, Set(DataTranslationManager.FieldDocumentation)),
						dataTranslationManager.copyAction(DataTranslationManager.EntityTestCase, DataTranslationManager.EntitySnapshotTestCase, communityResults.map(_._7._1).toSet.map((id: Long) => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap, Set(DataTranslationManager.FieldDocumentation)),
						// Test case groups.
						dataTranslationManager.copyAction(DataTranslationManager.EntityTestCaseGroup, DataTranslationManager.EntitySnapshotTestCaseGroup, communityResults.flatMap(_._10._1).toSet.map((id: Long) => id.toString -> DataTranslationManager.snapshotEntityId(snapshotId, id)).toMap)
				)
			}
			// Copy conformance and conformance overview certificate settings
			_ <- {
				onSuccessCalls += (() => {
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotConformanceCertificate, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotConformanceOverviewCertificateMessage, None)
				})
				copyConformanceCertificateSettingsToSnapshot(snapshotId, communityId)
			}
			// Copy badges
			_ <- {
				onSuccessCalls += (() => {
					communityResults.map(_._5._1).toSet.foreach { specificationId =>
						repositoryUtil.addBadgesToConformanceSnapshot(specificationId, snapshotId)
					}
				})
				DBIO.successful(())
			}
		} yield snapshotId
		DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map { snapshotId =>
			ConformanceSnapshot(snapshotId, label, publicLabel, snapshotTime, apiKey, isPublic, communityId)
		}
	}

	private def includesParameterPlaceholder(message: Option[String], messages: Iterable[ConformanceOverviewCertificateMessage], placeholderPrefix: String): Boolean = {
		(message.isDefined && message.get.contains(placeholderPrefix)) || (messages.nonEmpty && messages.exists(_.message.contains(placeholderPrefix)))
	}

	private def copyConformanceCertificateSettingsToSnapshot(snapshotId: Long, communityId: Long): DBIO[_] = {
		for {
			_ <- copyConformanceCertificateMessagesToSnapshot(snapshotId, communityId)
			// Copy the translations of the messages (the title is not part of snapshots). The snapshot messages were inserted in the order of the live messages (by ID), so their IDs follow the same order.
			statementMessage <- PersistenceSchema.conformanceCertificates.filter(_.community === communityId).filter(_.includeMessage === true).map(_.message).result.headOption
			liveMessageIds <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.community === communityId).sortBy(_.id).map(_.id).result
			snapshotMessageIds <- PersistenceSchema.conformanceSnapshotOverviewCertificateMessages.filter(_.snapshotId === snapshotId).sortBy(_.id).map(_.id).result
			_ <- {
				val overviewMessageMapping = liveMessageIds.zip(snapshotMessageIds).map { case (liveId, snapshotMessageId) =>
					liveId.toString -> DataTranslationManager.snapshotEntityId(snapshotId, snapshotMessageId)
				}.toMap
				DBIO.seq(
					if (statementMessage.flatten.isDefined) {
						dataTranslationManager.copyAction(DataTranslationManager.EntityConformanceCertificate, DataTranslationManager.EntitySnapshotConformanceCertificate, Map(communityId.toString -> snapshotId.toString), Set(DataTranslationManager.FieldTitle))
					} else {
						DBIO.successful(())
					},
					dataTranslationManager.copyAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, DataTranslationManager.EntitySnapshotConformanceOverviewCertificateMessage, overviewMessageMapping)
				)
			}
		} yield ()
	}

	private def copyConformanceCertificateMessagesToSnapshot(snapshotId: Long, communityId: Long): DBIO[_] = {
		for {
			messageForStatementCertificates <- PersistenceSchema.conformanceCertificates.filter(_.community === communityId).filter(_.includeMessage === true).map(_.message).result.headOption
			messagesForOverviewCertificates <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.community === communityId).sortBy(_.id).result
			_ <- {
				val dbActions = new ListBuffer[DBIO[_]]
				val messageForStatementCertificatesToCheck = messageForStatementCertificates.flatten
				if (messageForStatementCertificatesToCheck.isDefined || messagesForOverviewCertificates.nonEmpty) {
					// We might have references to domain/org/sys parameters in messages - copy them to the snapshot
					if (includesParameterPlaceholder(messageForStatementCertificatesToCheck, messagesForOverviewCertificates, Constants.PlaceholderDomain+"{")) {
						dbActions += createSnapshotDomainParameterValues(communityId, snapshotId)
					}
					if (includesParameterPlaceholder(messageForStatementCertificatesToCheck, messagesForOverviewCertificates, Constants.PlaceholderOrganisation+"{")) {
						dbActions += createSnapshotOrganisationParameterValues(communityId, snapshotId)
					}
					if (includesParameterPlaceholder(messageForStatementCertificatesToCheck, messagesForOverviewCertificates, Constants.PlaceholderSystem+"{")) {
						dbActions += createSnapshotSystemParameterValues(communityId, snapshotId)
					}
					if (messageForStatementCertificatesToCheck.isDefined) {
						dbActions += (PersistenceSchema.conformanceSnapshotCertificateMessages += ConformanceSnapshotCertificateMessage(messageForStatementCertificates.get.get, snapshotId))
					}
					if (messagesForOverviewCertificates.nonEmpty) {
						messagesForOverviewCertificates.foreach { message =>
							dbActions += (PersistenceSchema.conformanceSnapshotOverviewCertificateMessages += ConformanceSnapshotOverviewCertificateMessage(
								0L, message.message, message.messageType, message.domain, message.group, message.specification, message.actor, snapshotId
							))
						}
					}
				}
				toDBIO(dbActions)
			}
		} yield ()
	}

	private def addIfNotProcessed(processedSet: mutable.HashSet[Long], id: Long, action: () => DBIO[Any]) = {
		if (processedSet.contains(id)) {
			DBIO.successful(())
		} else {
			processedSet.add(id)
			action.apply()
		}
	}

	private def getLatestConformanceStatusLabelInternal(communityId: Long): DBIO[Option[String]] = {
		PersistenceSchema.communities.filter(_.id === communityId).map(_.latestStatusLabel).result.head
	}

	private def getLatestConformanceStatusLabel(communityId: Long): Future[Option[String]] = {
		DB.run(getLatestConformanceStatusLabelInternal(communityId))
	}

	def setLatestConformanceStatusLabel(communityId: Long, label: Option[String], translations: FieldTranslations = Map.empty): Future[Unit] = {
		DB.run((for {
			_ <- PersistenceSchema.communities.filter(_.id === communityId).map(_.latestStatusLabel).update(label)
			_ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, communityId.toString, translations)
		} yield ()).transactionally).flatMap { _ =>
			if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(communityId.toString)) else Future.successful(())
		}
	}

	/**
	 * The translations of the label of the latest conformance status of a community (for editing).
	 */
	def getLatestConformanceStatusLabelTranslations(communityId: Long): Future[FieldTranslations] = {
		dataTranslationManager.getAll(DataTranslationManager.EntityCommunity, communityId.toString).map { translations =>
			translations.view.filterKeys(_ == DataTranslationManager.FieldLatestStatusLabel).toMap
		}
	}

	/**
	 * The translations of the public labels of snapshots (for editing): snapshot ID to field to language to text.
	 */
	def getSnapshotTranslations(snapshotIds: Iterable[Long]): Future[Map[Long, FieldTranslations]] = {
		dataTranslationManager.getAllOf(DataTranslationManager.EntityConformanceSnapshot, snapshotIds.map(_.toString)).map { translations =>
			translations.map(entry => entry._1.toLong -> entry._2)
		}
	}

	/**
	 * Presents the labels of snapshots (and the label of the latest status) in a language. The label shown to users is the
	 * public label if there is one, otherwise the (base) label. A missing translation of the public label leaves the stored
	 * public label, never the translated base label (see `presentedSnapshot`).
	 */
	def translateSnapshotLabels(snapshots: Seq[ConformanceSnapshot], latestLabel: Option[String], communityId: Long, language: Option[String]): Future[(Seq[ConformanceSnapshot], Option[String])] = {
		for {
			snapshotTexts <- dataTranslationManager.snapshotTexts(snapshots.map(_.id), language)
			latestTexts <- if (latestLabel.isDefined) dataTranslationManager.fieldTexts(DataTranslationManager.EntityCommunity, List(communityId), DataTranslationManager.FieldLatestStatusLabel, language) else Future.successful(Map.empty[Long, String])
		} yield (
			snapshots.map(snapshot => snapshotTexts.get(snapshot.id).map(texts => presentedSnapshot(snapshot, texts)).getOrElse(snapshot)),
			latestTexts.get(communityId).orElse(latestLabel)
		)
	}

	/**
	 * The snapshot with the texts that users are shown in a language. If the snapshot has a public label, this is the one
	 * presented (its translation or else the stored public label), and the (base) label is left as is as it is not shown.
	 * Otherwise the (base) label is presented (its translation or else the stored label).
	 */
	private def presentedSnapshot(snapshot: ConformanceSnapshot, texts: DataTranslationManager.SnapshotTexts): ConformanceSnapshot = {
		val (label, publicLabel) = presentedLabels(snapshot.label, snapshot.publicLabel, texts)
		snapshot.copy(label = label, publicLabel = publicLabel)
	}

	/** The (base) label and public label of a snapshot as presented to users (see presentedSnapshot). */
	private def presentedLabels(label: String, publicLabel: Option[String], texts: DataTranslationManager.SnapshotTexts): (String, Option[String]) = {
		publicLabel match {
			case Some(value) => (label, Some(texts.publicLabel.getOrElse(value)))
			case None => (texts.label.getOrElse(label), None)
		}
	}

	/**
	 * The snapshots of a community as presented either to users (`forUsers`, only the public ones with the labels
	 * translated to the language) or to administrators (all of them with their translations).
	 */
	def getConformanceSnapshotList(communityId: Long, forUsers: Boolean, language: String): Future[SnapshotList] = {
		getConformanceSnapshotsWithLatest(communityId, forUsers).flatMap { case (snapshots, latestLabel) =>
			if (forUsers) {
				translateSnapshotLabels(snapshots, latestLabel, communityId, Some(language)).map { presented =>
					SnapshotList(presented._1, presented._2, Map.empty, Map.empty)
				}
			} else {
				for {
					translations <- getSnapshotTranslations(snapshots.map(_.id))
					latestTranslations <- getLatestConformanceStatusLabelTranslations(communityId)
				} yield SnapshotList(snapshots, latestLabel, translations, latestTranslations)
			}
		}
	}

	/** A snapshot as presented to users (`forUsers`, with the labels translated to the language) or to administrators (with its translations). */
	def getConformanceSnapshotForPresentation(snapshotId: Long, forUsers: Boolean, language: String): Future[SnapshotWithTranslations] = {
		getConformanceSnapshot(snapshotId).flatMap { snapshot =>
			if (forUsers) {
				translateSnapshotLabels(List(snapshot), None, snapshot.community, Some(language)).map(presented => SnapshotWithTranslations(presented._1.head, Map.empty))
			} else {
				getSnapshotTranslations(List(snapshotId)).map(translations => SnapshotWithTranslations(snapshot, translations.getOrElse(snapshotId, Map.empty)))
			}
		}
	}

	def getConformanceSnapshotsWithLatest(community: Long, onlyPublic: Boolean): Future[(Seq[ConformanceSnapshot], Option[String])] = {
		DB.run(for {
			snapshots <- getConformanceSnapshotsInternal(community, onlyPublic)
			latestLabel <- getLatestConformanceStatusLabelInternal(community)
		} yield (snapshots, latestLabel))
	}

	def getPublicSnapshotLabel(communityId: Long, snapshotId: Option[Long], language: Option[String] = None): Future[Option[String]] = {
		if (snapshotId.isEmpty) {
			getLatestConformanceStatusLabel(communityId).flatMap { label =>
				if (label.isDefined) {
					dataTranslationManager.fieldTexts(DataTranslationManager.EntityCommunity, List(communityId), DataTranslationManager.FieldLatestStatusLabel, language).map(_.get(communityId).orElse(label))
				} else {
					Future.successful(label)
				}
			}
		} else {
			DB.run(
				PersistenceSchema.conformanceSnapshots
				.filter(_.id === snapshotId.get)
				.filter(_.isPublic === true)
				.map(x => (x.label, x.publicLabel))
				.result.headOption
			).flatMap { labels =>
				labels match {
					case Some((label, publicLabel)) =>
						// The same texts as presented to users in lists (see presentedSnapshot).
						dataTranslationManager.snapshotTexts(List(snapshotId.get), language).map { texts =>
							val presented = presentedLabels(label, publicLabel, texts.getOrElse(snapshotId.get, DataTranslationManager.SnapshotTexts(None, None)))
							Some(presented._2.getOrElse(presented._1))
						}
					case None => Future.successful(None)
				}
			}
		}
	}

	private def getConformanceSnapshotsInternal(community: Long, onlyPublic: Boolean): DBIO[Seq[ConformanceSnapshot]] = {
		PersistenceSchema.conformanceSnapshots
			.filter(_.community === community)
			.filterIf(onlyPublic)(_.isPublic === true)
			.sortBy(_.snapshotTime.desc)
			.result
	}

	def getConformanceSnapshot(snapshot: Long): Future[ConformanceSnapshot] = {
		DB.run(PersistenceSchema.conformanceSnapshots
			.filter(_.id === snapshot)
			.result
			.head)
	}

	def existsOrganisationInConformanceSnapshot(snapshot: Long, organisationId: Long): Future[Boolean] = {
		DB.run(
			PersistenceSchema.conformanceSnapshotResults
				.filter(_.snapshotId === snapshot)
				.filter(_.organisationId === organisationId)
				.exists
				.result
		)
	}

	def existsInConformanceSnapshot(snapshot: Long, systemId: Long, organisationId: Long): Future[Boolean] = {
		DB.run(
			PersistenceSchema.conformanceSnapshotResults
				.filter(_.snapshotId === snapshot)
				.filter(_.systemId === systemId)
				.filter(_.organisationId === organisationId)
				.exists
				.result
		)
	}

	def editConformanceSnapshot(snapshot: Long, label: String, publicLabel: Option[String], isPublic: Boolean, translations: FieldTranslations = Map.empty): Future[Unit] = {
		DB.run((for {
			_ <- PersistenceSchema.conformanceSnapshots
				.filter(_.id === snapshot)
				.map(x => (x.label, x.publicLabel, x.isPublic))
				.update((label, publicLabel, isPublic))
			_ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceSnapshot, snapshot.toString, translations)
		} yield ()).transactionally).flatMap { _ =>
			if (translations.nonEmpty) dataTranslationManager.changed(DataTranslationManager.EntityConformanceSnapshot, Some(snapshot.toString)) else Future.successful(())
		}
	}

	def deleteConformanceSnapshotsOfCommunity(community: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
		for {
			snapshotIds <- PersistenceSchema.conformanceSnapshots.filter(_.community === community).map(_.id).result
			_ <- {
				val dbActions = new ListBuffer[DBIO[_]]
				snapshotIds.foreach { snapshotId =>
					dbActions += deleteConformanceSnapshotInternal(snapshotId, onSuccessCalls)
				}
				toDBIO(dbActions)
			}
		} yield ()
	}

	def deleteConformanceSnapshot(snapshot: Long): Future[Unit] = {
		val onSuccessCalls = mutable.ListBuffer[() => _]()
		val dbAction = deleteConformanceSnapshotInternal(snapshot, onSuccessCalls)
		DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).map(_ => ())
	}

	private def deleteConformanceSnapshotInternal(snapshot: Long, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
		for {
			// Delete results.
			_ <- PersistenceSchema.conformanceSnapshotResults.filter(_.snapshotId === snapshot).delete
			// Delete reference data.
			_ <- PersistenceSchema.conformanceSnapshotTestCaseGroups.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotTestCases.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotTestSuites.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotActors.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotActorDocumentation.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotSpecifications.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotSpecificationDocumentation.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotSpecificationGroups.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotDomains.filter(_.snapshotId === snapshot).delete
			_ <- dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceSnapshot, List(snapshot.toString))
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotDomain, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotSpecification, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotSpecificationGroup, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotActor, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotTestSuite, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotTestCase, s"${snapshot}_")
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotTestCaseGroup, s"${snapshot}_")
			_ <- dataTranslationManager.deleteAction(DataTranslationManager.EntitySnapshotConformanceCertificate, List(snapshot.toString))
			_ <- dataTranslationManager.deleteByPrefixAction(DataTranslationManager.EntitySnapshotConformanceOverviewCertificateMessage, s"${snapshot}_")
			_ <- PersistenceSchema.conformanceSnapshotSystems.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotOrganisations.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotDomainParameters.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotOrganisationProperties.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotSystemProperties.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotCertificateMessages.filter(_.snapshotId === snapshot).delete
			_ <- PersistenceSchema.conformanceSnapshotOverviewCertificateMessages.filter(_.snapshotId === snapshot).delete
			// Delete snapshot.
			_ <- PersistenceSchema.conformanceSnapshots.filter(_.id === snapshot).delete
			// Delete badges.
			_ <- {
				onSuccessCalls += (() => {
					repositoryUtil.deleteSnapshotBadges(snapshot)
					dataTranslationManager.changed(DataTranslationManager.EntityConformanceSnapshot, Some(snapshot.toString))
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotActor, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotDomain, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotSpecification, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotSpecificationGroup, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotTestSuite, None)
					dataTranslationManager.changed(DataTranslationManager.EntitySnapshotTestCase, None)
				})
				DBIO.successful(())
			}
		} yield ()
	}

	def getConformanceBadge(systemKey: String, actorKey: String, snapshotKey: Option[String], forReport: Boolean): Future[Option[File]] = {
		val query = if (snapshotKey.isDefined) {
			// Query conformance snapshot.
			for {
				snapshotId <- PersistenceSchema.conformanceSnapshots.filter(_.apiKey === snapshotKey.get).map(_.id).result.headOption
				statementIds <- {
					if (snapshotId.isDefined) {
						PersistenceSchema.conformanceSnapshotResults
							.join(PersistenceSchema.conformanceSnapshotSystems).on((q, sys) => q.snapshotId === sys.snapshotId && q.systemId === sys.id)
							.join(PersistenceSchema.conformanceSnapshotActors).on((q, act) => q._1.snapshotId === act.snapshotId && q._1.actorId === act.id)
							.filter(_._1._1.snapshotId === snapshotId.get)
							.filter(_._1._2.badgeKey === systemKey)
							.filter(_._2.apiKey === actorKey)
							.map(x => (x._1._1.systemId, x._1._1.specificationId, x._1._1.actorId))
							.result
							.headOption
					} else {
						DBIO.successful(None)
					}
				}
			} yield (statementIds.map(_._1), statementIds.map(_._2), statementIds.map(_._3), snapshotId)
		} else {
			// Query latest conformance status.
			for {
				systemId <- PersistenceSchema.systems.filter(_.badgeKey === systemKey).map(_.id).result.headOption
				specIds <- {
					if (systemId.isDefined) {
						PersistenceSchema.actors.filter(_.apiKey === actorKey)
							.join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
							.map(x => (x._2.specId, x._2.actorId))
							.result
							.headOption
					} else {
						DBIO.successful(None)
					}
				}
				snapshotId <- DBIO.successful(None)
			} yield (systemId, specIds.map(_._1), specIds.map(_._2), snapshotId)
		}
		DB.run(query).flatMap { ids => // 1: System ID, 2: Specification ID, 3: Actor ID, 4: Snapshot ID
			val systemId = ids._1
			val specificationId = ids._2
			val actorId = ids._3
			val snapshotId = ids._4
			if (systemId.isDefined && specificationId.isDefined && actorId.isDefined && (snapshotKey.isEmpty || snapshotId.isDefined)) {
				getConformanceStatus(actorId.get, systemId.get, testSuiteId = None, includeDisabled = false, snapshotId).map { status =>
					if (status.isDefined) {
						repositoryUtil.getConformanceBadge(specificationId.get, actorId, snapshotId, status = status.get.result.value(), exactMatch = false, forReport)
					} else {
						None
					}
				}
			} else {
				Future.successful(None)
			}
		}
	}

	def getConformanceBadgeByIds(systemId: Long, actorId: Long, snapshotId: Option[Long], forReport: Boolean): Future[Option[File]] = {
		getConformanceStatus(actorId, systemId, testSuiteId = None, includeDisabled = false, snapshotId).flatMap { status =>
			if (status.isDefined) {
				for {
					specificationId <- {
						if (snapshotId.isDefined) {
							DB.run(
								PersistenceSchema.conformanceSnapshotResults
									.filter(_.systemId === systemId)
									.filter(_.actorId === actorId)
									.filter(_.snapshotId === snapshotId)
									.map(_.specificationId)
									.result
									.head
							)
						} else {
							DB.run(
								PersistenceSchema.specificationHasActors.filter(_.actorId === actorId).map(_.specId).result.head
							)
						}
					}
					badge <- Future.successful {
						repositoryUtil.getConformanceBadge(specificationId, Some(actorId), snapshotId, status = status.get.result.value(), exactMatch = false, forReport)
					}
				} yield badge
			} else {
				Future.successful(None)
			}
		}
	}

	def getConformanceBadgeUrl(systemId: Long, actorId: Long, snapshotId: Option[Long]): Future[Option[String]] = {
		val query = if (snapshotId.isDefined) {
			// Snapshot.
			PersistenceSchema.conformanceSnapshotResults
				.join(PersistenceSchema.conformanceSnapshots).on(_.snapshotId === _.id)
				.join(PersistenceSchema.conformanceSnapshotSystems).on((q, sys) => q._1.snapshotId === sys.snapshotId && q._1.systemId === sys.id)
				.join(PersistenceSchema.conformanceSnapshotActors).on((q, act) => q._1._1.snapshotId === act.snapshotId && q._1._1.actorId === act.id)
				.filter(_._1._1._1.systemId === systemId)
				.filter(_._1._1._1.actorId === actorId)
				.filter(_._1._1._2.id === snapshotId.get)
				.map(x => (x._1._2.badgeKey, x._2.apiKey, x._1._1._2.apiKey))
				.result
				.headOption
				.map(_.map(x => (x._1, x._2, Some(x._3))))
		} else {
			// Latest status.
			PersistenceSchema.conformanceResults
				.join(PersistenceSchema.systems).on(_.sut === _.id)
				.join(PersistenceSchema.actors).on(_._1.actor === _.id)
				.filter(_._1._1.sut === systemId)
				.filter(_._1._1.actor === actorId)
				.map(x => (x._1._2.badgeKey, x._2.apiKey))
				.result
				.headOption
				.map(_.map(x => (x._1, x._2, None)))
		}
		DB.run(query).map { keys =>
			if (keys.isDefined) {
				Some(
					Strings.CS.appendIfMissing(Configurations.TESTBED_HOME_LINK, "/") // Base URL
						+ "badge/" // Badge API prefix
						+ keys.get._1 // System key
						+ "/" + keys.get._2 // Actor key
						+ keys.get._3.map(x => "/" + x).getOrElse("") // Snapshot key (optional)
				)
			} else {
				None
			}
		}
	}

	def getSnapshotDomainParameters(snapshotId: Long): Future[Iterable[ConformanceSnapshotDomainParameter]] = {
		DB.run(PersistenceSchema.conformanceSnapshotDomainParameters.filter(_.snapshotId === snapshotId).result)
	}

	def getSnapshotOrganisationProperties(snapshotId: Long, organisationId: Long): Future[Iterable[ConformanceSnapshotOrganisationProperty]] = {
		DB.run(PersistenceSchema.conformanceSnapshotOrganisationProperties.filter(_.snapshotId === snapshotId).filter(_.organisationId === organisationId).result)
	}

	def getSnapshotSystemProperties(snapshotId: Long, systemId: Long): Future[Iterable[ConformanceSnapshotSystemProperty]] = {
		DB.run(PersistenceSchema.conformanceSnapshotSystemProperties.filter(_.snapshotId === snapshotId).filter(_.systemId === systemId).result)
	}

	private def createSnapshotDomainParameterValues(communityId: Long, snapshotId: Long): DBIO[_] = {
		for {
			params <- domainParameterManager.getDomainParametersByCommunityIdInternal(communityId, onlySimple = true, loadValues = true)
			_ <- {
				val actions = ListBuffer[DBIO[_]]()
				params.foreach { param =>
					if (param.value.isDefined) {
						actions += (PersistenceSchema.conformanceSnapshotDomainParameters += ConformanceSnapshotDomainParameter(
							param.domain, param.name, param.value.get, snapshotId
						))
					}
				}
				toDBIO(actions)
			}
		} yield ()
	}

	private def createSnapshotOrganisationParameterValues(communityId: Long, snapshotId: Long): DBIO[_] = {
		for {
			properties <- PersistenceSchema.organisationParameterValues
				.join(PersistenceSchema.organisationParameters).on(_.parameter === _.id)
				.filter(_._2.community === communityId)
				.filter(_._2.kind inSet PropertyKind.SIMPLE_LIKE)
				.result
			_ <- {
				val actions = ListBuffer[DBIO[_]]()
				properties.foreach { property =>
					actions += (PersistenceSchema.conformanceSnapshotOrganisationProperties += ConformanceSnapshotOrganisationProperty(
						property._1.organisation, property._2.testKey, property._1.value, snapshotId
					))
				}
				toDBIO(actions)
			}
		} yield ()
	}

	private def createSnapshotSystemParameterValues(communityId: Long, snapshotId: Long): DBIO[_] = {
		for {
			properties <- PersistenceSchema.systemParameterValues
				.join(PersistenceSchema.systemParameters).on(_.parameter === _.id)
				.filter(_._2.community === communityId)
				.filter(_._2.kind inSet PropertyKind.SIMPLE_LIKE)
				.result
			_ <- {
				val actions = ListBuffer[DBIO[_]]()
				properties.foreach { property =>
					actions += (PersistenceSchema.conformanceSnapshotSystemProperties += ConformanceSnapshotSystemProperty(
						property._1.system, property._2.testKey, property._1.value, snapshotId
					))
				}
				toDBIO(actions)
			}
		} yield ()
	}

	/**
	 * Distinct tags recorded across the statement's test cases, for use as filter options - along with
	 * whether the statement also has test cases without any tags. Tags are recorded separately per test
	 * case (not shared/reused rows), so distinctness here is based on (name, foreground, background) via
	 * [[TestCaseTagInfo.normalise]], not on any shared identity.
	 */
	def getConformanceStatementTagsForFiltering(systemId: Long, actorId: Long, snapshotId: Option[Long], language: Option[String] = None): Future[(Seq[TestCaseTagInfo], Boolean)] = {
		DB.run {
			val query = if (snapshotId.isDefined) {
				PersistenceSchema.conformanceSnapshotResults
					.join(PersistenceSchema.conformanceSnapshotTestCases).on((q, tc) => q.snapshotId === tc.snapshotId && q.testCaseId === tc.id)
					.filter(_._1.snapshotId === snapshotId.get)
					.filter(_._1.systemId === systemId)
					.filter(_._1.actorId === actorId)
					.map(x => (x._2.id, x._2.tags))
					.distinct
			} else {
				PersistenceSchema.conformanceResults
					.join(PersistenceSchema.testCases).on(_.testcase === _.id)
					.filter(_._1.sut === systemId)
					.filter(_._1.actor === actorId)
					.map(x => (x._2.id, x._2.tags))
					.distinct
			}
			query.result
		}.flatMap { results =>
			dataTranslationManager.testCaseTexts(results.map(x => x._1 -> x._2).toMap, snapshotId, language).map { texts =>
				var hasUntagged = false
				val tags = mutable.LinkedHashMap[String, TestCaseTagInfo]()
				results.foreach { case (testCaseId, tagsJson) =>
					if (tagsJson.isEmpty || tagsJson.get.isEmpty) {
						hasUntagged = true
					} else {
						utils.JsonUtil.parseJsTags(tagsJson.get).foreach { tag =>
							val info = TestCaseTagInfo.normalise(tag)
							// The key is built from the stored name; only the label is translated.
							val translatedName = texts.get(testCaseId).flatMap(_.tagTexts.get(TagTranslations.storedNameField(tag.name)))
							val label = translatedName.getOrElse(info.name)
							tags.get(info.key) match {
								case None => tags.put(info.key, info.copy(name = label))
								// Prefer a translated label to an untranslated one.
								case Some(existing) => if (existing.name == info.name && label != info.name) tags.put(info.key, info.copy(name = label))
							}
						}
					}
				}
				val collator = language.map(x => java.text.Collator.getInstance(java.util.Locale.forLanguageTag(x)))
				val sorted = collator match {
					case Some(c) => tags.values.toSeq.sortWith((a, b) => c.compare(a.name, b.name) < 0)
					case None => tags.values.toSeq.sortBy(_.name)
				}
				(sorted, hasUntagged)
			}
		}
	}

	def getConformanceStatementTestSuitesForFiltering(systemId: Long, actorId: Long, snapshotId: Option[Long], language: Option[String] = None): Future[Iterable[TestSuiteMinimalInformation]] = {
		DB.run {
			val query = if (snapshotId.isDefined) {
				PersistenceSchema.conformanceSnapshotResults
					.join(PersistenceSchema.conformanceSnapshotTestSuites).on((t1, t2) => t1.snapshotId === t2.snapshotId && t1.testSuiteId === t2.id)
					.filter(_._1.snapshotId === snapshotId.get)
					.filter(_._1.systemId === systemId)
					.filter(_._1.actorId === actorId)
					.map(x => (x._2.id, x._2.shortname, x._2.order))
					.distinct
					.sortBy(x => (x._3.asc, x._2.asc))
			} else {
				PersistenceSchema.conformanceResults
					.join(PersistenceSchema.testSuites).on(_.testsuite === _.id)
					.filter(_._1.sut === systemId)
					.filter(_._1.actor === actorId)
					.map(x => (x._2.id, x._2.shortname, x._2.order))
					.distinct
          .sortBy(x => (x._3.asc, x._2.asc))
			}
			query.result
		}.flatMap { results =>
			dataTranslationManager.testSuiteTexts(results.map(_._1), snapshotId, language).map { texts =>
				val suites = results.map(x => (x._3, TestSuiteMinimalInformation(x._1, texts.get(x._1).flatMap(_.name).getOrElse(x._2))))
				if (texts.isEmpty) {
					suites.map(_._2)
				} else {
					// Sort by the order and then the name as presented.
					val collator = java.text.Collator.getInstance(java.util.Locale.forLanguageTag(language.get))
					suites.sortWith((a, b) => if (a._1 != b._1) a._1 < b._1 else collator.compare(a._2.shortName, b._2.shortName) < 0).map(_._2)
				}
			}
		}
	}

}
