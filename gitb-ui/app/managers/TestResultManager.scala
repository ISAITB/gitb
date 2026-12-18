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

import com.gitb.core.StepStatus
import com.gitb.tpl.TestCase
import com.gitb.utils.XMLUtils
import config.Configurations
import exceptions.UnauthorizedAccessException
import managers.TestResultManager.{OBSOLETE_SESSION_PROGRESS_INTERVAL, ObsoleteSessionOutcome, logger}
import models.Enums.TestResultStatus
import models._
import models.automation.{ApiKeyScope, CommunityApiKeyScope, MasterApiKeyScope, OrganisationApiKeyScope, TestSessionSearchRequest, TestSessionSearchResult, TestSessionSearchResultItem}
import org.apache.commons.io.FileUtils
import org.apache.pekko.NotUsed
import org.apache.pekko.actor.{ActorSystem, Cancellable}
import org.apache.pekko.stream.scaladsl.Source
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import slick.jdbc.{ResultSetConcurrency, ResultSetType}
import utils.{EmailUtil, RepositoryUtils, TimeUtil}

import java.io.{File, StringReader}
import java.nio.file.{Files, Paths, StandardOpenOption}
import java.sql.Timestamp
import java.time.YearMonth
import java.util.Calendar
import javax.inject.{Inject, Singleton}
import javax.xml.transform.stream.StreamSource
import scala.collection.concurrent.TrieMap
import scala.collection.immutable.ListMap
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.duration.DurationInt
import scala.concurrent.{Await, ExecutionContext, Future}
import scala.jdk.CollectionConverters.CollectionHasAsScala

/** A conformance statement result that was re-linked to a different test session. */
case class ConformanceLinkChange(communityId: Option[Long], systemId: Long, sessionId: String, result: String)

object TestResultManager {

  private val logger = LoggerFactory.getLogger(classOf[TestResultManager])
  private val OBSOLETE_SESSION_PROGRESS_INTERVAL = 100
  // The number of streamed test sessions whose names are translated together.
  private val StreamChunkSize = 500

  private object ObsoleteSessionOutcome extends Enumeration {
    val Deleted, Skipped, Failed = Value
  }

}

@Singleton
class TestResultManager @Inject() (actorSystem: ActorSystem,
                                   repositoryUtils: RepositoryUtils,
                                   communityHelper: CommunityHelper,
                                   i18nManager: I18nManager,
                                   testResultTextsManager: TestResultTextsManager,
                                   dbConfigProvider: DatabaseConfigProvider)
                                  (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  private var interactionNotificationFuture: Option[Cancellable] = None
  import dbConfig.profile.api._

  /**
   * Concurrent map used to hold the sessions' step status updates. Status updates are held in a linked hash map
   * for direct access but also retrieval using insertion order.
   */
  private val sessionMap = new TrieMap[String, (mutable.LinkedHashMap[String, TestStepResultInfo], mutable.Queue[String])]()

  private def getOrCreateSession(sessionId: String) = {
    var sessionData = sessionMap.get(sessionId)
    if (sessionData.isEmpty) {
      sessionData = Some(new mutable.LinkedHashMap[String, TestStepResultInfo], new mutable.Queue[String])
      sessionMap.put(sessionId, sessionData.get)
    }
    sessionData.get
  }

  def sessionUpdate(sessionId: String, logMessage: String): Unit = {
    val sessionLogMessages = getOrCreateSession(sessionId)._2
    sessionLogMessages += logMessage.trim
  }

  private def consumeSessionLogs(sessionId: String) = {
    val sessionData = getOrCreateSession(sessionId)
    sessionData._2.dequeueAll(_ => true).toList
  }

  def sessionUpdate(sessionId: String, stepId: String, status: TestStepResultInfo): List[(String, TestStepResultInfo)] = {
    val sessionSteps = getOrCreateSession(sessionId)._1
    var stepInfo = sessionSteps.get(stepId)
    if (stepInfo.isEmpty) {
      stepInfo = Some(status)
      sessionSteps.put(stepId, stepInfo.get)
    } else {
      val existingStatus = stepInfo.get.result
      if (status.result == StepStatus.COMPLETED.ordinal().toShort
        || status.result == StepStatus.ERROR.ordinal().toShort
        || status.result == StepStatus.WARNING.ordinal().toShort
        || status.result == StepStatus.SKIPPED.ordinal().toShort && existingStatus != StepStatus.COMPLETED.ordinal().toShort && existingStatus != StepStatus.ERROR.ordinal().toShort && existingStatus != StepStatus.WARNING.ordinal().toShort
        || status.result == StepStatus.WAITING.ordinal().toShort && existingStatus != StepStatus.SKIPPED.ordinal().toShort && existingStatus != StepStatus.COMPLETED.ordinal().toShort && existingStatus != StepStatus.ERROR.ordinal().toShort && existingStatus != StepStatus.WARNING.ordinal().toShort
        || status.result == StepStatus.PROCESSING.ordinal().toShort && existingStatus != StepStatus.WAITING.ordinal().toShort && existingStatus != StepStatus.SKIPPED.ordinal().toShort && existingStatus != StepStatus.COMPLETED.ordinal().toShort && existingStatus != StepStatus.ERROR.ordinal().toShort && existingStatus != StepStatus.WARNING.ordinal().toShort
      ) {
        // The new status logically follows the current one (check made to avoid race conditions that would "rewind" progress)
        stepInfo.get.result = status.result
        stepInfo.get.path = status.path
      }
    }
    // Return the history of step updates
    sessionSteps.map { entry =>
      (entry._1, entry._2)
    }.toList
  }

  def sessionRemove(sessionId: String): List[(String, TestStepResultInfo)] = {
    val sessionSteps = sessionMap.remove(sessionId)
    if (sessionSteps.isEmpty) {
      List()
    } else {
      sessionSteps.get._1.map { entry =>
        (entry._1, entry._2)
      }.toList
    }
  }

  def getTestResultsForSessions(sessionIds: Iterable[String]): Future[Map[String, (TestResult, String)]] = {
    DB.run(
      PersistenceSchema.testResults
        .join(PersistenceSchema.testResultDefinitions).on(_.testSessionId === _.testSessionId)
        .filter(_._1.testSessionId inSet sessionIds)
        .map(x => (x._1, x._2.tpl))
        .result
    ).map { sessions =>
      val map = new mutable.LinkedHashMap[String, (TestResult, String)]
      sessions.foreach { session =>
        map += (session._1.sessionId -> (session._1, session._2))
      }
      ListMap.from(map)
    }
  }

  def getTestResultForSessionWrapper(sessionId: String): Future[Option[(TestResult, String)]] = {
    DB.run(getTestResultForSession(sessionId))
  }

  def getCommunityIdForTestSession(sessionId: String): Future[Option[(String, Option[Long])]] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.testSessionId === sessionId)
        .map(r => (r.testSessionId, r.communityId))
        .result
        .headOption
    )
  }

  /**
   * Gets the community IDs of the provided sessions (one entry per existing session, empty if the community of the session was deleted).
   */
  def getCommunityIdsForTestSessions(sessionIds: Iterable[String]): Future[Seq[Option[Long]]] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.testSessionId inSet sessionIds)
        .map(_.communityId)
        .result
    )
  }

  def getOrganisationIdsForTestSession(sessionId: String): Future[Option[(String, Option[Long], Option[Long])]] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.testSessionId === sessionId)
        .map(r => (r.testSessionId, r.organizationId, r.communityId))
        .result
        .headOption
    )
  }

  def getFlagInfoForTestSession(sessionId: String): Future[Option[(String, Option[Long], Option[Long])]] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.testSessionId === sessionId)
        .map(r => (r.testSessionId, r.flagId, r.communityId))
        .result
        .headOption
    )
  }

  /**
   * Sets (or clears) the flag of a test session, updating also the conformance statement result for the session's
   * system and test case:
   * <ul>
   *   <li>If the new flag has conformance priority, the session replaces the statement's session unless the latter is
   *   also priority-flagged and completed later.</li>
   *   <li>Otherwise, if the statement is linked to this session, the latest priority-flagged (or else the latest) session is considered.</li>
   * </ul>
   *
   * @return The conformance statement links that changed (for the firing of triggers by the caller).
   */
  def setTestSessionFlag(sessionId: String, flagId: Option[Long]): Future[Seq[ConformanceLinkChange]] = {
    DB.run(
      (for {
        session <- PersistenceSchema.testResults.filter(_.testSessionId === sessionId).result.headOption
        newHasPriority <- flagHasConformancePriority(flagId)
        _ <- PersistenceSchema.testResults.filter(_.testSessionId === sessionId).map(_.flagId).update(flagId)
        changes <- {
          session match {
            case Some(s) if s.systemId.isDefined && s.testCaseId.isDefined =>
              updateConformanceResultForFlaggedSession(s, newHasPriority)
            case _ => DBIO.successful(Seq.empty[ConformanceLinkChange])
          }
        }
      } yield changes).transactionally
    )
  }

  private def updateConformanceResultForFlaggedSession(session: TestResult, newHasPriority: Boolean): DBIO[Seq[ConformanceLinkChange]] = {
    val systemId = session.systemId.get
    val testCaseId = session.testCaseId.get
    for {
      linkedSessionId <- PersistenceSchema.conformanceResults
        .filter(_.sut === systemId)
        .filter(_.testcase === testCaseId)
        .map(_.testsession)
        .result
        .headOption
        .map(_.flatten)
      sessionToLink <- {
        if (linkedSessionId.contains(session.sessionId)) {
          if (newHasPriority) {
            DBIO.successful(None)
          } else {
            // The linked session lost its priority.
            latestConsideredSession(systemId, testCaseId, None).map(_.filter(_.sessionId != session.sessionId))
          }
        } else if (newHasPriority) {
          linkedSessionId match {
            case Some(linkedId) =>
              // Keep the linked session if it is priority-flagged and completed later.
              PersistenceSchema.testResults
                .join(PersistenceSchema.testFlags).on(_.flagId === _.id)
                .filter(_._1.testSessionId === linkedId)
                .filter(_._2.hasConformancePriority === true)
                .map(_._1.endTime)
                .result
                .headOption
                .map { linkedPriorityEndTime =>
                  val linkedCompletedLater = linkedPriorityEndTime.exists(_.exists(linkedEnd => session.endTime.forall(sessionEnd => linkedEnd.after(sessionEnd))))
                  if (linkedCompletedLater) None else Some(session)
                }
            case None => DBIO.successful(Some(session))
          }
        } else {
          DBIO.successful(None)
        }
      }
      changes <- {
        sessionToLink match {
          case Some(toLink) =>
            PersistenceSchema.conformanceResults
              .filter(_.sut === systemId)
              .filter(_.testcase === testCaseId)
              .map(c => (c.testsession, c.result, c.outputMessage, c.updateTime))
              .update((Some(toLink.sessionId), toLink.result, toLink.outputMessage, Some(toLink.endTime.getOrElse(toLink.startTime))))
              .map(_ => Seq(ConformanceLinkChange(toLink.communityId, systemId, toLink.sessionId, toLink.result)))
          case None => DBIO.successful(Seq.empty[ConformanceLinkChange])
        }
      }
    } yield changes
  }

  private def flagHasConformancePriority(flagId: Option[Long]): DBIO[Boolean] = {
    flagId match {
      case Some(id) => PersistenceSchema.testFlags.filter(_.id === id).map(_.hasConformancePriority).result.headOption.map(_.getOrElse(false))
      case None => DBIO.successful(false)
    }
  }

  /**
   * The session to consider for a conformance statement's test case result: the latest completed session that has a flag
   * with conformance priority or, if none exists, the latest completed session.
   */
  private[managers] def latestConsideredSession(systemId: Long, testCaseId: Long, excludeSessionId: Option[String]): DBIO[Option[TestResult]] = {
    PersistenceSchema.testResults
      .joinLeft(PersistenceSchema.testFlags).on(_.flagId === _.id)
      .filter(_._1.sutId === systemId)
      .filter(_._1.testCaseId === testCaseId)
      .filter(_._1.endTime.isDefined)
      .filterOpt(excludeSessionId)((q, id) => q._1.testSessionId =!= id)
      .sortBy(x => (x._2.map(_.hasConformancePriority).getOrElse(false).desc, x._1.endTime.desc))
      .map(_._1)
      .result
      .headOption
  }

  private def getTestResultForSession(sessionId: String): DBIO[Option[(TestResult, String)]] = {
    for {
      testResult <- PersistenceSchema.testResults.filter(_.testSessionId === sessionId).result.headOption
      testDefinition <- if (testResult.isDefined) {
        PersistenceSchema.testResultDefinitions.filter(_.testSessionId === sessionId).result.headOption
      } else {
        DBIO.successful(None)
      }
      result <- if (testResult.isDefined) {
        DBIO.successful(Some((testResult.get, testDefinition.get.tpl)))
      } else {
        DBIO.successful(None)
      }
    } yield result
  }

  /**
   * Gets all running test results
   */
  def getRunningTestResults: Future[List[TestResult]] = {
    DB.run(
      PersistenceSchema.testResults.filter(_.endTime.isEmpty).result.map(_.toList)
    )
  }

  def updateForUpdatedSystem(id: Long, name: String): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.sutId === id} yield t.sut
    q1.update(Some(name))
  }

  def updateForUpdatedOrganisation(id: Long, name: String): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.organizationId === id} yield t.organization
    q1.update(Some(name))
  }

  def updateForUpdatedCommunity(id: Long, name: String): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.communityId === id} yield t.community
    q1.update(Some(name))
  }

  def updateForUpdatedTestCase(id: Long, name: String): DBIO[_] = {
    // No update is made to the test case's name as the test session history is decoupled.
    DBIO.successful(())
  }

  def updateForUpdatedTestSuite(id: Long, name: String): DBIO[_] = {
    // No update is made to the test suite's name as the test session history is decoupled.
    DBIO.successful(())
  }

  def updateForUpdatedDomain(id: Long, name: String): DBIO[_] = {
    // No update is made as the test session history is decoupled.
    DBIO.successful(())
  }

  def updateForUpdatedSpecification(id: Long, name: String): DBIO[_] = {
    // No update is made as the test session history is decoupled.
    DBIO.successful(())
  }

  def updateForUpdatedActor(id: Long, name: String): DBIO[_] = {
    // No update is made as the test session history is decoupled.
    DBIO.successful(())
  }

  def updateForDeletedSystem(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.sutId === id} yield t.sutId
    q1.update(None)
  }

  def updateForDeletedOrganisation(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.organizationId === id} yield t.organizationId
    q1.update(None)
  }

  def updateForDeletedOrganisationByCommunityId(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.communityId === id} yield t.organizationId
    q1.update(None)
  }

  def updateForDeletedCommunity(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.communityId === id} yield t.communityId
    q1.update(None)
  }

  def updateForDeletedTestCase(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.testCaseId === id} yield t.testCaseId
    q1.update(None)
  }

  def updateForDeletedTestSuite(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.testSuiteId === id} yield t.testSuiteId
    q1.update(None)
  }

  def updateForDeletedDomain(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.domainId === id} yield t.domainId
    q1.update(None)
  }

  def updateForDeletedSpecification(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.specificationId === id} yield t.specificationId
    q1.update(None)
  }

  def updateForDeletedActor(id: Long): DBIO[_] = {
    val q1 = for {t <- PersistenceSchema.testResults if t.actorId === id} yield t.actorId
    q1.update(None)
  }

  def deleteObsoleteTestResultsForOrganisationWrapper(organisationId: Long): Future[Int] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(x => x.organizationId === organisationId &&
          (x.testSuiteId.isEmpty || x.testCaseId.isEmpty || x.communityId.isEmpty || x.sutId.isEmpty || x.domainId.isEmpty || x.actorId.isEmpty || x.specificationId.isEmpty)
        )
        .map(_.testSessionId)
        .result
    ).flatMap { ids =>
      deleteObsoleteTestSessionsSequentially(ids, s" for organisation $organisationId")
    }
  }

  def deleteObsoleteTestResultsForCommunityWrapper(communityId: Long): Future[Int] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(x => x.communityId === communityId &&
          (x.testSuiteId.isEmpty || x.testCaseId.isEmpty || x.sutId.isEmpty || x.organizationId.isEmpty || x.domainId.isEmpty || x.actorId.isEmpty || x.specificationId.isEmpty)
        )
        .map(_.testSessionId)
        .result
    ).flatMap { ids =>
      deleteObsoleteTestSessionsSequentially(ids, s" for community $communityId")
    }
  }

  def deleteSessionDataFromFileSystem(testResult: TestResult): Unit = {
    val pathInfo = repositoryUtils.getPathForTestSessionObj(testResult.sessionId, Some(testResult.startTime), isExpected = true)
    try {
        FileUtils.deleteDirectory(pathInfo.path.toFile)
    } catch {
      case e:Exception =>
        logger.warn("Unable to delete folder ["+pathInfo.path.toFile.getAbsolutePath+"] for session [" + testResult.sessionId + "]", e)
    }
  }

  private def deleteTestSession(testSession: TestResult, onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    val queryConformanceResults = PersistenceSchema.conformanceResults.filter(_.testsession === testSession.sessionId)
    for {
      // Delete file system data (on success)
      _ <- {
        onSuccessCalls += (() => {
          deleteSessionDataFromFileSystem(testSession)
        })
        DBIO.successful(())
      }
      // Load conformance result
      conformanceResults <- queryConformanceResults.result
      // Calculate if needed new conformance result
      _ <- {
        if (conformanceResults.nonEmpty) {
          // Update the result entries to match the other sessions' results
          for {
            // Get latest relevant test session (except the one being deleted)
            latestTestSession <- {
              if (testSession.systemId.isDefined && testSession.testCaseId.isDefined) {
                // It only makes sense to update conformance statement results if the test session had its system and test case links intact.
                // The session to consider is the latest one with a conformance priority flag or, if none exists, the latest one.
                latestConsideredSession(testSession.systemId.get, testSession.testCaseId.get, Some(testSession.sessionId))
              } else {
                DBIO.successful(None)
              }
            }
            // Update the results.
            _ <- {
              val updateQuery = for { c <- queryConformanceResults } yield (c.testsession, c.result, c.outputMessage, c.updateTime)
              if (latestTestSession.isDefined) {
                // Replace status
                var updateTimeToSet = latestTestSession.get.endTime
                if (updateTimeToSet.isEmpty) {
                  updateTimeToSet = Some(latestTestSession.get.startTime)
                }
                updateQuery.update(Some(latestTestSession.get.sessionId), latestTestSession.get.result, latestTestSession.get.outputMessage, updateTimeToSet)
              } else {
                // Set as empty status
                updateQuery.update(None, TestResultStatus.UNDEFINED.toString, None, None)
              }
            }
          } yield ()
        } else {
          DBIO.successful(())
        }
      }
      // Delete from conformance snapshot results (where we don't care about updating the overall conformance status).
      _ <- PersistenceSchema.conformanceSnapshotResults.filter(_.testSessionId === testSession.sessionId).map(_.testSessionId).update(None)
      // Delete test result definition
      _ <- PersistenceSchema.testResultDefinitions.filter(_.testSessionId === testSession.sessionId).delete
      // Delete test step reports
      _ <- PersistenceSchema.testStepReports.filter(_.testSessionId === testSession.sessionId).delete
      // Delete test interactions
      _ <- deleteTestInteractions(testSession.sessionId, None)
      // Delete test session comments (foreign key to the test result)
      _ <- PersistenceSchema.testResultComments.filter(_.testSessionId === testSession.sessionId).delete
      // Delete test result
      _ <- PersistenceSchema.testResults.filter(_.testSessionId === testSession.sessionId).delete
    } yield ()
  }

  def deleteTestSessions(sessionIds: Iterable[String]): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = for {
      sessions <- PersistenceSchema.testResults.filter(_.testSessionId inSet sessionIds).result
      _ <- deleteTestSessionsInternal(sessions, onSuccessCalls)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally)
  }

  private def deleteTestSessionsInternal(sessions: Iterable[TestResult], onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    val actions = ListBuffer[DBIO[_]]()
    sessions.foreach { session =>
      actions += deleteTestSession(session, onSuccessCalls)
    }
    toDBIO(actions)
  }

  /*
   * Deletes the (snapshot of) obsolete sessions one after the other, each in its own transaction. Sessions are
   * processed strictly sequentially to avoid flooding the DB executor queue and connection pool. The session's
   * folder is deleted only after its transaction has committed. Returns the number of sessions actually deleted.
   */
  private def deleteObsoleteTestSessionsSequentially(sessionIds: Seq[String], scope: String): Future[Int] = {
    val total = sessionIds.size
    logger.info("Starting deletion of {} obsolete test sessions{}", total, scope)
    var deleted = 0
    var skipped = 0
    var failed = 0
    def logProgress(processed: Int): Unit = {
      logger.info("Delete {} of {} obsolete test sessions{} ({} deleted, {} skipped as linked to shared test suites or no longer present, {} failed)",
        processed, total, scope, deleted, skipped, failed)
    }
    def deleteOne(sessionId: String): Future[ObsoleteSessionOutcome.Value] = {
      val onSuccessCalls = mutable.ListBuffer[() => _]()
      val action = for {
        // Re-read the session as it may have changed since the list of sessions was loaded.
        sessionOption <- PersistenceSchema.testResults.filter(_.testSessionId === sessionId).result.headOption
        outcome <- sessionOption match {
          case None => DBIO.successful(ObsoleteSessionOutcome.Skipped)
          case Some(session) =>
            for {
              // Make sure we don't delete obsolete sessions that may be actively linked to a shared test suite.
              linkedToSharedTestSuite <- {
                if (session.testSuiteId.isEmpty || session.testCaseId.isEmpty) {
                  DBIO.successful(false)
                } else {
                  PersistenceSchema.testSuites.filter(_.id === session.testSuiteId.get).map(_.shared).result.headOption.map(_.getOrElse(false))
                }
              }
              outcome <- if (linkedToSharedTestSuite) {
                DBIO.successful(ObsoleteSessionOutcome.Skipped)
              } else {
                deleteTestSession(session, onSuccessCalls).map(_ => ObsoleteSessionOutcome.Deleted)
              }
            } yield outcome
        }
      } yield outcome
      DB.run(action.transactionally).map { outcome =>
        // The transaction was committed: remove the file system data.
        if (outcome == ObsoleteSessionOutcome.Deleted) {
          onSuccessCalls.foreach(_.apply())
        }
        outcome
      }.recover {
        case e: Exception =>
          logger.warn("Unable to delete obsolete test session [" + sessionId + "]", e)
          ObsoleteSessionOutcome.Failed
      }
    }
    def process(remaining: List[String], processed: Int): Future[Int] = {
      remaining match {
        case Nil => Future.successful(deleted)
        case sessionId :: rest =>
          deleteOne(sessionId).flatMap { outcome =>
            outcome match {
              case ObsoleteSessionOutcome.Deleted => deleted += 1
              case ObsoleteSessionOutcome.Skipped => skipped += 1
              case ObsoleteSessionOutcome.Failed => failed += 1
            }
            val newProcessed = processed + 1
            if (newProcessed % OBSOLETE_SESSION_PROGRESS_INTERVAL == 0 && newProcessed < total) {
              logProgress(newProcessed)
            }
            process(rest, newProcessed)
          }
      }
    }
    process(sessionIds.toList, 0).map { count =>
      logger.info("Finished deletion of obsolete test sessions{}: {} deleted, {} skipped, {} failed, out of {}", scope, deleted, skipped, failed, total)
      count
    }
  }

  def deleteAllObsoleteTestResults(): Future[Int] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(x => x.testSuiteId.isEmpty || x.testCaseId.isEmpty || x.sutId.isEmpty || x.organizationId.isEmpty || x.communityId.isEmpty || x.domainId.isEmpty || x.actorId.isEmpty || x.specificationId.isEmpty)
        .map(_.testSessionId)
        .result
    ).flatMap { ids =>
      deleteObsoleteTestSessionsSequentially(ids, "")
    }
  }

  def testSessionsExistForSystemAndActors(systemId: Long, actorIds: List[Long]): Future[Boolean] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.sutId === systemId)
        .filter(_.actorId inSet actorIds)
        .map(x => x.testSessionId)
        .exists
        .result
    )
  }

  def testSessionsExistForSystem(systemId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.sutId === systemId)
        .map(x => x.testSessionId)
        .exists
        .result
    )
  }

  def testSessionsExistForOrganisation(organisationId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.organizationId === organisationId)
        .map(x => x.testSessionId)
        .exists
        .result
    )
  }

  def testSessionsExistForUserOrganisation(userId: Long): Future[Boolean] = {
    DB.run(
      PersistenceSchema.users
        .join(PersistenceSchema.testResults).on(_.organization === _.organizationId)
        .filter(_._1.id === userId)
        .map(x => x._2.testSessionId)
        .exists
        .result
    )
  }

  def getTestSessionLog(sessionId: String, startTime: Timestamp, isExpected: Boolean): Option[List[String]] = {
    getTestSessionLogSync(sessionId, repositoryUtils.getPathForTestSessionObj(sessionId, Some(startTime), isExpected))
  }

  def getTestSessionLog(sessionId: String, isExpected: Boolean): Future[Option[List[String]]] = {
    repositoryUtils.getPathForTestSessionWrapper(sessionId, isExpected).flatMap { path =>
      getTestSessionLog(sessionId, path)
    }
  }

  private def getTestSessionLogSync(sessionId: String, sessionFolderInfo: SessionFolderInfo): Option[List[String]] = {
    try {
      if (!sessionFolderInfo.archived) {
        flushSessionLogsSync(sessionId, sessionFolderInfo.path.toFile)
      }
      val file = new File(sessionFolderInfo.path.toFile, "log.txt")
      if (file.exists()) {
        Some(Files.readAllLines(Paths.get(file.getAbsolutePath)).asScala.toList)
      } else {
        None
      }
    } finally {
      if (sessionFolderInfo.archived) {
        FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
      }
    }
  }

  private def getTestSessionLog(sessionId: String, sessionFolderInfo: SessionFolderInfo): Future[Option[List[String]]] = {
    val task = if (!sessionFolderInfo.archived) {
      flushSessionLogs(sessionId, Some(sessionFolderInfo.path.toFile))
    } else {
      Future.successful(())
    }
    task.map { _ =>
      val file = new File(sessionFolderInfo.path.toFile, "log.txt")
      if (file.exists()) {
        Some(Files.readAllLines(Paths.get(file.getAbsolutePath)).asScala.toList)
      } else {
        None
      }
    }.andThen { _ =>
      if (sessionFolderInfo.archived) {
        FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
      }
    }
  }

  def flushSessionLogsSync(sessionId: String, sessionFolder: File): Unit = {
    val messages = consumeSessionLogs(sessionId)
    if (messages.nonEmpty) {
      flushSessionLogsInternal(messages, sessionFolder)
    }
  }

  private def flushSessionLogsInternal(messages: List[String], sessionFolder: File): Unit = {
    val logFilePath = new File(sessionFolder, "log.txt")
    if (!logFilePath.exists()) {
      logFilePath.getParentFile.mkdirs()
      logFilePath.createNewFile()
    }
    import scala.jdk.CollectionConverters._
    Files.write(logFilePath.toPath, messages.asJava, StandardOpenOption.APPEND)
  }

  def flushSessionLogs(sessionId: String, sessionFolder: Option[File]): Future[Unit] = {
    val messages = consumeSessionLogs(sessionId)
    if (messages.nonEmpty) {
      if (sessionFolder.isDefined) {
        Future.successful {
          flushSessionLogsInternal(messages, sessionFolder.get)
        }
      } else {
        repositoryUtils.getPathForTestSession(sessionId, isExpected = false).map { sessionPath =>
          flushSessionLogsInternal(messages, sessionPath.path.toFile)
        }
      }
    } else {
      Future.successful(())
    }
  }

  def saveTestInteraction(interaction: TestInteraction): Future[Unit] = {
    DB.run((PersistenceSchema.testInteractions += interaction).transactionally).map(_ => ())
  }

  def getTestInteractions(sessionId: String, adminInteractions: Option[Boolean]): Future[List[TestInteraction]] = {
    DB.run(
      PersistenceSchema.testInteractions
      .filter(_.testSessionId === sessionId)
      .filterOpt(adminInteractions)((q, flag) => q.admin === flag)
      .sortBy(_.createTime.desc)
      .result
    ).map(_.toList)
  }

  def deleteTestInteractionsWrapper(sessionId: String, stepId: Option[String]): Future[Unit] = {
    DB.run(deleteTestInteractions(sessionId, stepId).transactionally).map(_ => ())
  }

  def deleteTestInteractions(sessionId: String, stepId: Option[String]): DBIO[_] = {
    PersistenceSchema.testInteractions
      .filter(_.testSessionId === sessionId)
      .filterOpt(stepId)((q, id) => q.testStepId === id)
      .delete
  }

  def deleteTestInteractions(sessionIds: Iterable[String]): DBIO[_] = {
    PersistenceSchema.testInteractions
      .filter(_.testSessionId inSet sessionIds)
      .delete
  }

  def schedulePendingTestInteractionNotifications(): Unit = {
    if (Configurations.EMAIL_ENABLED) {
      val windowMinutes = Configurations.EMAIL_NOTIFICATION_TEST_INTERACTION_REMINDER
      if (interactionNotificationFuture.isDefined && !interactionNotificationFuture.get.isCancelled) {
        logger.info("Pending test interaction notification check reset.")
        interactionNotificationFuture.get.cancel()
      } else {
        logger.info("Pending test interaction notification check set up.")
      }
      interactionNotificationFuture = Some(actorSystem.scheduler.scheduleWithFixedDelay(5.minutes, windowMinutes.minutes) {
        () => {
          if (Configurations.EMAIL_ENABLED) {
            logger.debug("Checking to send pending test interaction notifications.")
            // Set the start time to 30 minutes before the current time.
            val cal = Calendar.getInstance()
            cal.add(Calendar.MINUTE, windowMinutes * -1)
            Await.result(
              notifyForPendingTestInteractions(cal).recover {
                case e: Exception => logger.warn("Unexpected error while notifying for pending test interactions", e)
              }, 2.minutes
            )
          }
        }
      })
    } else {
      if (interactionNotificationFuture.isDefined && !interactionNotificationFuture.get.isCancelled) {
        logger.info("Pending test interaction notification check stopped.")
        interactionNotificationFuture.get.cancel()
      }
    }
  }

  private def notifyForPendingTestInteractions(notificationWindowStart: Calendar): Future[Unit] = {
    val windowStart = new Timestamp(notificationWindowStart.getTimeInMillis)
    if (Configurations.EMAIL_ENABLED) {
      val query = for {
        communitiesSupportingNotifications <- PersistenceSchema.communities
          .filter(_.supportEmail.isDefined)
          .filter(_.interactionNotification)
          .map(x => (x.id, x.fullname, x.supportEmail.get))
          .result
        communityIdsToNotify <- {
          if (communitiesSupportingNotifications.nonEmpty) {
            PersistenceSchema.testInteractions
              .join(PersistenceSchema.testResults).on(_.testSessionId === _.testSessionId)
              .filter(_._2.communityId.isDefined)
              .filter(_._2.communityId inSet communitiesSupportingNotifications.map(_._1))
              .filter(_._1.admin)
              .filter(_._1.createTime >= windowStart)
              .map(_._2.communityId)
              .distinct
              .result
          } else {
            DBIO.successful(Seq.empty)
          }
        }
      } yield (communityIdsToNotify, communitiesSupportingNotifications)
      DB.run(query).map { result =>
        if (result._1.nonEmpty) {
          val idSet = result._1.flatten.toSet
          logger.debug("Sending {} pending test interaction notifications.", idSet.size)
          Future.traverse(result._2) { communityData =>
            if (idSet.contains(communityData._1)) {
              sendInteractionNotification(communityData._1, communityData._2, communityData._3)
            } else {
              Future.successful(())
            }
          }
        }
      }
    } else {
      Future.successful(())
    }
  }

  private def sendInteractionNotification(communityId: Long, communityName: String, supportEmail: String): Future[Unit] = {
    Future {
      val language = i18nManager.defaultLanguage()
      val subject = i18nManager.internal(language, "email.pendingInteractions.subject")
      var content = "<h2>%s</h2>".formatted(i18nManager.internal(language, "email.pendingInteractions.title"))
      content += "%s<br/><br/>%s".formatted(
        i18nManager.internal(language, "email.pendingInteractions.message", Map("community" -> communityName)),
        i18nManager.internal(language, "email.pendingInteractions.connect", Map("link" -> Configurations.TESTBED_HOME_LINK))
      )
      try {
        EmailUtil.sendEmail(Array[String](supportEmail), null, subject, content, null)
      } catch {
        case e:Exception =>
          logger.error("Error while sending pending interaction notification for community ["+communityId+"]", e)
      }
    }
  }

  def getTestResultOfSession(sessionId: String): Future[(TestResult, TestCase)] = {
    getTestResultForSessionWrapper(sessionId).map { result =>
      val testcase = XMLUtils.unmarshal(classOf[TestCase], new StreamSource(new StringReader(result.get._2)))
      (result.get._1, testcase)
    }
  }

  def getOrganisationActiveTestResults(organisationId: Long,
                                       systemIds: Option[List[Long]],
                                       domainIds: Option[List[Long]],
                                       specIds: Option[List[Long]],
                                       specGroupIds: Option[List[Long]],
                                       actorIds: Option[List[Long]],
                                       testSuiteIds: Option[List[Long]],
                                       testCaseIds: Option[List[Long]],
                                       startTimeBegin: Option[String],
                                       startTimeEnd: Option[String],
                                       sessionId: Option[String],
                                       sortColumn: Option[String],
                                       sortOrder: Option[String],
                                       language: Option[String]): Future[TestResultsSearch] = {
    getSpecIdsCriterionToUse(specIds, specGroupIds).map { specIds =>
      val queryBuilder = (skipSorting: Boolean) => getTestResultsQuery(None, domainIds, specIds, actorIds, testSuiteIds, testCaseIds, Some(List(organisationId)), systemIds, None, startTimeBegin.map(TimeUtil.parseTimestamp), startTimeEnd.map(TimeUtil.parseTimestamp), None, None, sessionId, Some(false), sortColumn, sortOrder, None, None, pendingAdministratorInteraction = false, skipSorting)
      new TestResultsSearch(queryBuilder, language)
    }
  }

  /**
   * A search of test sessions, providing a page of results (for display) or all results as a stream (for exports).
   *
   * @param queryBuilder The search query (with or without sorting).
   * @param language The language to present the session names in (if any).
   */
  class TestResultsSearch private[TestResultManager] (queryBuilder: Boolean => Query[PersistenceSchema.TestResultsTable, TestResult, Seq], language: Option[String]) {

    /**
     * The requested page of results and the total count.
     */
    def page(paging: PagingInfo): Future[SearchResult[TestResult]] = {
      DB.run(
        for {
          results <- queryBuilder(false).drop(paging.offset).take(paging.limit).result
          resultCount <- queryBuilder(true).size.result
        } yield SearchResult(results, resultCount)
      ).flatMap(translateResults(_, language))
    }

    /**
     * All results, streamed from a single query (the rows are never all held in memory) and translated in chunks.
     */
    def stream(): Source[TestResult, NotUsed] = {
      val action = queryBuilder(false).result
        .withStatementParameters(rsType = ResultSetType.ForwardOnly, rsConcurrency = ResultSetConcurrency.ReadOnly, fetchSize = Int.MinValue)
        .transactionally
      Source.fromPublisher(DB.stream(action))
        .grouped(TestResultManager.StreamChunkSize)
        .mapAsync(1)(chunk => translateResults(SearchResult(chunk, chunk.size), language).map(_.data))
        .mapConcat(translatedChunk => translatedChunk)
    }

  }

  /**
   * Presents the names of the test sessions of a search result in a language (if one is given), see TestResultTextsManager.
   */
  private def translateResults(searchResult: SearchResult[TestResult], language: Option[String]): Future[SearchResult[TestResult]] = {
    language match {
      case Some(lang) => testResultTextsManager.translate(searchResult.data.toList, lang).map(results => searchResult.copy(data = results))
      case None => Future.successful(searchResult)
    }
  }

  def getTestResults(organisationId: Long,
                     systemIds: Option[List[Long]],
                     domainIds: Option[List[Long]],
                     specIds: Option[List[Long]],
                     specGroupIds: Option[List[Long]],
                     actorIds: Option[List[Long]],
                     testSuiteIds: Option[List[Long]],
                     testCaseIds: Option[List[Long]],
                     results: Option[List[String]],
                     startTimeBegin: Option[String],
                     startTimeEnd: Option[String],
                     endTimeBegin: Option[String],
                     endTimeEnd: Option[String],
                     sessionId: Option[String],
                     sortColumn: Option[String],
                     sortOrder: Option[String],
                     hasComments: Option[Boolean],
                     commentText: Option[String],
                     flagIds: Option[List[Long]] = None,
                     includeUnflagged: Boolean = false,
                     language: Option[String] = None): Future[TestResultsSearch] = {

    getSpecIdsCriterionToUse(specIds, specGroupIds).map { specIds =>
      val queryBuilder = (skipSorting: Boolean) => getTestResultsQuery(None, domainIds, specIds, actorIds, testSuiteIds, testCaseIds, Some(List(organisationId)), systemIds, results, startTimeBegin.map(TimeUtil.parseTimestamp), startTimeEnd.map(TimeUtil.parseTimestamp), endTimeBegin.map(TimeUtil.parseTimestamp), endTimeEnd.map(TimeUtil.parseTimestamp), sessionId, Some(true), sortColumn, sortOrder, hasComments, commentText, pendingAdministratorInteraction = false, skipSorting, flagIds, includeUnflagged)
      new TestResultsSearch(queryBuilder, language)
    }
  }

  def getActiveTestResults(communityIds: Option[List[Long]],
                           domainIds: Option[List[Long]],
                           specIds: Option[List[Long]],
                           specGroupIds: Option[List[Long]],
                           actorIds: Option[List[Long]],
                           testSuiteIds: Option[List[Long]],
                           testCaseIds: Option[List[Long]],
                           organisationIds: Option[List[Long]],
                           systemIds: Option[List[Long]],
                           startTimeBegin: Option[String],
                           startTimeEnd: Option[String],
                           sessionId: Option[String],
                           orgParameters: Option[Map[Long, Set[String]]],
                           sysParameters: Option[Map[Long, Set[String]]],
                           sortColumn: Option[String],
                           sortOrder: Option[String],
                           pendingAdminInteraction: Boolean,
                           language: Option[String]): Future[TestResultsSearch] = {
    communityHelper.memberIdsToUse(organisationIds, systemIds, orgParameters, sysParameters).zip(
      getSpecIdsCriterionToUse(specIds, specGroupIds)
    ).map { data =>
      val memberIds = data._1
      val specIds = data._2
      val queryBuilder = (skipSorting: Boolean) => getTestResultsQuery(communityIds, domainIds, specIds, actorIds, testSuiteIds, testCaseIds,
        memberIds.organisationIds, memberIds.systemIds, None,
        startTimeBegin.map(TimeUtil.parseTimestamp), startTimeEnd.map(TimeUtil.parseTimestamp), None, None, sessionId, Some(false), sortColumn, sortOrder, None, None, pendingAdminInteraction, skipSorting
      )
      new TestResultsSearch(queryBuilder, language)
    }
  }

  def getFinishedTestResults(communityIds: Option[List[Long]],
                             domainIds: Option[List[Long]],
                             specIds: Option[List[Long]],
                             specGroupIds: Option[List[Long]],
                             actorIds: Option[List[Long]],
                             testSuiteIds: Option[List[Long]],
                             testCaseIds: Option[List[Long]],
                             organisationIds: Option[List[Long]],
                             systemIds: Option[List[Long]],
                             results: Option[List[String]],
                             startTimeBegin: Option[String],
                             startTimeEnd: Option[String],
                             endTimeBegin: Option[String],
                             endTimeEnd: Option[String],
                             sessionId: Option[String],
                             orgParameters: Option[Map[Long, Set[String]]],
                             sysParameters: Option[Map[Long, Set[String]]],
                             sortColumn: Option[String],
                             sortOrder: Option[String],
                             hasComments: Option[Boolean],
                             commentText: Option[String],
                             flagIds: Option[List[Long]] = None,
                             includeUnflagged: Boolean = false,
                             language: Option[String] = None): Future[TestResultsSearch] = {
    communityHelper.memberIdsToUse(organisationIds, systemIds, orgParameters, sysParameters).zip(
      getSpecIdsCriterionToUse(specIds, specGroupIds)
    ).map { data =>
      val memberIds = data._1
      val specsIds = data._2
      val queryBuilder = (skipSorting: Boolean) => getTestResultsQuery(communityIds, domainIds, specsIds,
        actorIds, testSuiteIds, testCaseIds, memberIds.organisationIds, memberIds.systemIds,
        results, startTimeBegin.map(TimeUtil.parseTimestamp), startTimeEnd.map(TimeUtil.parseTimestamp), endTimeBegin.map(TimeUtil.parseTimestamp), endTimeEnd.map(TimeUtil.parseTimestamp), sessionId, Some(true), sortColumn, sortOrder, hasComments, commentText, pendingAdministratorInteraction = false, skipSorting, flagIds, includeUnflagged
      )
      new TestResultsSearch(queryBuilder, language)
    }
  }

  def searchTestSessionsViaApi(scope: ApiKeyScope, request: TestSessionSearchRequest): Future[TestSessionSearchResult] = {
    // Criteria that are not available for the type of API key used.
    scope match {
      case _: OrganisationApiKeyScope if request.organisations.isDefined =>
        throw UnauthorizedAccessException("An organisation API key cannot be used to search test sessions by organisation")
      case _: OrganisationApiKeyScope | _: CommunityApiKeyScope if request.communities.isDefined =>
        throw UnauthorizedAccessException("Only the master API key can be used to search test sessions by community")
      case _ => // All OK.
    }
    DB.run(searchTestSessionsInScope(scope, request))
  }

  /**
   * Builds the criteria for the REST API operation to search test sessions that correspond to the provided search
   * criteria of the test session dashboards (identifiers are replaced by API keys or - for test suites and test cases -
   * identifiers). The result is expressed for the API key of the provided scope (i.e. the criteria that are not
   * supported for it are skipped) and it never includes criteria that cannot be expressed through the API (e.g. end
   * times, custom properties) or records that have no API key.
   *
   * @param organisationId The organisation whose sessions are being viewed (if not in the context of a community or all communities).
   */
  def toTestSessionSearchApiRequest(scope: ApiKeyScope, organisationId: Option[Long], communityIds: Option[List[Long]], domainIds: Option[List[Long]],
                                    specIds: Option[List[Long]], specGroupIds: Option[List[Long]], actorIds: Option[List[Long]],
                                    testSuiteIds: Option[List[Long]], testCaseIds: Option[List[Long]], organisationIds: Option[List[Long]],
                                    systemIds: Option[List[Long]], results: Option[List[String]], startTimeBegin: Option[String],
                                    startTimeEnd: Option[String], hasComments: Option[Boolean], flagIds: Option[List[Long]],
                                    includeUnflagged: Boolean, sessionId: Option[String], commentText: Option[String]): Future[TestSessionSearchRequest] = {
    // Converts the provided IDs to the values to use (the result is empty if there are no IDs or values).
    def values(ids: Option[List[Long]])(lookupFn: List[Long] => DBIO[Seq[String]]): DBIO[Option[List[String]]] = {
      ids.filter(_.nonEmpty) match {
        case Some(idList) => lookupFn(idList).map(x => Some(x.toList.distinct).filter(_.nonEmpty))
        case None => DBIO.successful(None)
      }
    }
    def toDay(timestamp: Option[String]): Option[java.time.LocalDate] = {
      timestamp.map(x => TimeUtil.parseTimestamp(x).toInstant.atZone(Configurations.TIME_ZONE).toLocalDate)
    }
    val scopeDomainId = scope match {
      case x: CommunityApiKeyScope => x.domainId
      case x: OrganisationApiKeyScope => x.domainId
      case _ => None
    }
    val usePublicFlagNames = scope.isInstanceOf[OrganisationApiKeyScope]
    val masterScope = scope == MasterApiKeyScope
    val organisationScope = scope.isInstanceOf[OrganisationApiKeyScope]
    // The organisation of the view (the organisation key can only be used for its own organisation).
    val organisationIdsToUse = if (organisationScope) None else organisationId.map(List(_)).orElse(organisationIds)
    val action = for {
      domains <- if (scopeDomainId.isDefined) DBIO.successful(Option.empty[List[String]]) else values(domainIds)(ids => PersistenceSchema.domains.filter(_.id inSet ids).map(_.apiKey).result)
      groups <- values(specGroupIds)(ids => PersistenceSchema.specificationGroups.filter(_.id inSet ids).map(_.apiKey).result)
      specifications <- values(specIds)(ids => PersistenceSchema.specifications.filter(_.id inSet ids).map(_.apiKey).result)
      actors <- values(actorIds)(ids => PersistenceSchema.actors.filter(_.id inSet ids).map(_.apiKey).result)
      testSuites <- values(testSuiteIds)(ids => PersistenceSchema.testSuites.filter(_.id inSet ids).map(_.identifier).result)
      testCases <- values(testCaseIds)(ids => PersistenceSchema.testCases.filter(_.id inSet ids).map(_.identifier).result)
      communities <- if (masterScope) values(communityIds)(ids => PersistenceSchema.communities.filter(_.id inSet ids).map(_.apiKey).result) else DBIO.successful(Option.empty[List[String]])
      organisations <- values(organisationIdsToUse)(ids => PersistenceSchema.organizations.filter(_.id inSet ids).map(_.apiKey).result.map(_.flatten))
      systems <- values(systemIds)(ids => PersistenceSchema.systems.filter(_.id inSet ids).map(_.apiKey).result)
      flags <- values(flagIds) { ids =>
        PersistenceSchema.testFlags.filter(_.id inSet ids).result.map(_.map(flag => if (usePublicFlagNames) flag.effectiveName else flag.name))
      }
    } yield TestSessionSearchRequest(
      domains = domains, groups = groups, specifications = specifications, actors = actors,
      testSuites = testSuites, testCases = testCases, communities = communities, organisations = organisations, systems = systems,
      sessions = sessionId.map(_.trim).filter(_.nonEmpty).map(List(_)),
      // Archived entries (conformance statement) are not test sessions.
      results = results.map(_.filter(x => x == "SUCCESS" || x == "FAILURE" || x == "UNDEFINED")).filter(_.nonEmpty),
      startTimeFrom = toDay(startTimeBegin), startTimeTo = toDay(startTimeEnd),
      withComment = hasComments.filter(identity), comment = commentText.map(_.trim).filter(_.nonEmpty), withFlag = if (includeUnflagged) Some(false) else None, flags = flags,
      active = None, offset = 0, limit = 100, includeTotal = false
    )
    DB.run(action)
  }

  private def searchTestSessionsInScope(scope: ApiKeyScope, request: TestSessionSearchRequest): DBIO[TestSessionSearchResult] = {
    val scopeDomainId = scope match {
      case x: CommunityApiKeyScope => x.domainId
      case x: OrganisationApiKeyScope => x.domainId
      case _ => None
    }
    val scopeCommunityId = scope match {
      case x: CommunityApiKeyScope => Some(x.communityId)
      case x: OrganisationApiKeyScope => Some(x.communityId)
      case _ => None
    }
    // Resolves the provided API keys/identifiers to IDs (unknown values are simply not matched).
    def lookup(keys: Option[List[String]])(lookupFn: List[String] => DBIO[Seq[Long]]): DBIO[Option[Set[Long]]] = {
      keys match {
        case Some(values) => lookupFn(values).map(x => Some(x.toSet))
        case None => DBIO.successful(None)
      }
    }
    for {
      domainIds <- lookup(request.domains)(keys => PersistenceSchema.domains.filter(_.apiKey inSet keys).map(_.id).result)
      groupSpecificationIds <- lookup(request.groups) { keys =>
        PersistenceSchema.specifications
          .join(PersistenceSchema.specificationGroups).on(_.group === _.id)
          .filter(_._2.apiKey inSet keys)
          .map(_._1.id)
          .result
      }
      specificationIds <- lookup(request.specifications)(keys => PersistenceSchema.specifications.filter(_.apiKey inSet keys).map(_.id).result)
      actorIds <- lookup(request.actors)(keys => PersistenceSchema.actors.filter(_.apiKey inSet keys).map(_.id).result)
      testSuiteIds <- lookup(request.testSuites) { keys =>
        PersistenceSchema.testSuites
          .filter(_.identifier inSet keys)
          .filterOpt(scopeDomainId)((q, domainId) => q.domain === domainId)
          .map(_.id)
          .result
      }
      testCaseIds <- lookup(request.testCases) { keys =>
        PersistenceSchema.testCases
          .join(PersistenceSchema.testSuiteHasTestCases).on(_.id === _.testcase)
          .join(PersistenceSchema.testSuites).on(_._2.testsuite === _.id)
          .filter(_._1._1.identifier inSet keys)
          .filterOpt(scopeDomainId)((q, domainId) => q._2.domain === domainId)
          .map(_._1._1.id)
          .distinct
          .result
      }
      communityIds <- lookup(request.communities)(keys => PersistenceSchema.communities.filter(_.apiKey inSet keys).map(_.id).result)
      organisationIds <- lookup(request.organisations)(keys => PersistenceSchema.organizations.filter(_.apiKey inSet keys).map(_.id).result)
      systemIds <- lookup(request.systems)(keys => PersistenceSchema.systems.filter(_.apiKey inSet keys).map(_.id).result)
      flagIds <- {
        val flagLookup: DBIO[Option[Set[Long]]] = request.flags match {
          case Some(names) =>
            // The organisation API key only considers the public flag names, whereas other keys consider the base names.
            val namesToMatch = names.map(_.toLowerCase).toSet
            val usePublicNames = scope.isInstanceOf[OrganisationApiKeyScope]
            PersistenceSchema.testFlags
              .filterOpt(scopeCommunityId)((q, communityId) => q.community === communityId)
              .result
              .map { flags =>
                Some(flags.filter(flag => namesToMatch.contains((if (usePublicNames) flag.effectiveName else flag.name).toLowerCase)).map(_.id).toSet)
              }
          case None => DBIO.successful(None)
        }
        flagLookup
      }
      result <- {
        // When both groups and specifications are provided both must match.
        val specIds: Option[Set[Long]] = (groupSpecificationIds, specificationIds) match {
          case (Some(fromGroups), Some(direct)) => Some(fromGroups.intersect(direct))
          case (Some(fromGroups), None) => Some(fromGroups)
          case (None, direct) => direct
        }
        val flagsCannotMatch = flagIds.exists(_.isEmpty) && !request.withFlag.contains(false)
        val criteriaCannotMatch = flagsCannotMatch || Seq(domainIds, specIds, actorIds, testSuiteIds, testCaseIds, communityIds, organisationIds, systemIds).exists(_.exists(_.isEmpty))
        val searchResult: DBIO[TestSessionSearchResult] = if (criteriaCannotMatch) {
          DBIO.successful(TestSessionSearchResult(Seq.empty, hasMore = false, if (request.includeTotal) Some(0) else None))
        } else {
          // The scope of the API key is enforced as a criterion.
          val (communityIdsToUse, organisationIdsToUse) = scope match {
            case x: OrganisationApiKeyScope => (None, Some(List(x.organisationId)))
            case x: CommunityApiKeyScope => (Some(List(x.communityId)), organisationIds.map(_.toList))
            case _ => (communityIds.map(_.toList), organisationIds.map(_.toList))
          }
          // Start time bounds are inclusive days in the Test Bed's time zone (timestamps have a second precision).
          val startTimeBegin = request.startTimeFrom.map(x => Timestamp.from(x.atStartOfDay(Configurations.TIME_ZONE).toInstant))
          val startTimeEnd = request.startTimeTo.map(x => Timestamp.from(x.plusDays(1).atStartOfDay(Configurations.TIME_ZONE).minusSeconds(1).toInstant))
          val query = getTestResultsQuery(
            communityIdsToUse, domainIds.map(_.toList), specIds.map(_.toList), actorIds.map(_.toList), testSuiteIds.map(_.toList), testCaseIds.map(_.toList),
            organisationIdsToUse, systemIds, request.results, startTimeBegin, startTimeEnd, None, None, None, request.active.map(!_),
            None, None, request.withComment.filter(identity), request.comment, pendingAdministratorInteraction = false, skipSorting = true,
            // The named flags (also including unflagged if "withFlag" is false) or any/no flag when no names are provided.
            flagIds.map(_.toList),
            includeUnflagged = request.withFlag.contains(false),
            anyFlag = request.withFlag.contains(true),
            // A comment text takes precedence over "withComment" being false (the text implies that a comment exists).
            withoutComments = request.withComment.contains(false),
            sessionIds = request.sessions
          )
          for {
            rows <- query
              .sortBy(q => (q.startTime.desc, q.testSessionId.desc))
              .drop(request.offset)
              .take(request.limit + 1) // One extra record to determine whether more are available.
              .map(q => (q.testSessionId, q.endTime.isEmpty, q.startTime))
              .result
            total <- if (request.includeTotal) query.size.result.map(Some(_)) else DBIO.successful(None)
          } yield TestSessionSearchResult(
            rows.take(request.limit).map(x => TestSessionSearchResultItem(x._1, x._2, x._3)),
            rows.size > request.limit,
            total
          )
        }
        searchResult
      }
    } yield result
  }

  def getTestResult(sessionId: String, language: Option[String] = None): Future[Option[TestResult]] = {
    val query = getTestResultsQuery(None, None, None, None, None, None, None, None, None, None, None, None, None, Some(sessionId), None, None, None, None, None, pendingAdministratorInteraction = false, skipSorting = false)
    DB.run(query.result.headOption).flatMap { result =>
      language match {
        case Some(lang) => testResultTextsManager.translate(result, lang)
        case None => Future.successful(result)
      }
    }
  }

  def getTestResultMinimal(sessionId: String): Future[Option[TestResultMinimal]] = {
    DB.run {
      PersistenceSchema.testResults
        .filter(_.testSessionId === sessionId)
        .map(x => (x.result, x.outputMessage))
        .result
        .headOption
        .map {
          case Some(result) => Some(TestResultMinimal(sessionId, result._1, result._2))
          case None => None
        }
    }
  }

  private def getSpecIdsCriterionToUse(specIds: Option[List[Long]], specGroupIds: Option[List[Long]]): Future[Option[List[Long]]] = {
    // We use the groups to get the applicable spec IDs. This is because specs can move around in groups, and we shouldn't link
    // test results directly to the groups.
    val specIdsToUse = if (specGroupIds.isDefined && specGroupIds.get.nonEmpty) {
      DB.run(PersistenceSchema.specifications.filter(_.group inSet specGroupIds.get).map(_.id).result.map(x => Some(x.toList)))
    } else {
      Future.successful(specIds)

    }
    specIdsToUse
  }

  private def getTestResultsQuery(communityIds: Option[List[Long]],
                                  domainIds: Option[List[Long]],
                                  specIds: Option[List[Long]],
                                  actorIds: Option[List[Long]],
                                  testSuiteIds: Option[List[Long]],
                                  testCaseIds: Option[List[Long]],
                                  organizationIds: Option[Iterable[Long]],
                                  systemIds: Option[Iterable[Long]],
                                  results: Option[List[String]],
                                  startTimeBegin: Option[Timestamp],
                                  startTimeEnd: Option[Timestamp],
                                  endTimeBegin: Option[Timestamp],
                                  endTimeEnd: Option[Timestamp],
                                  sessionId: Option[String],
                                  completedStatus: Option[Boolean],
                                  sortColumn: Option[String],
                                  sortOrder: Option[String],
                                  hasComments: Option[Boolean],
                                  commentText: Option[String],
                                  pendingAdministratorInteraction: Boolean,
                                  skipSorting: Boolean,
                                  flagIds: Option[List[Long]] = None,
                                  includeUnflagged: Boolean = false,
                                  anyFlag: Boolean = false,
                                  withoutComments: Boolean = false,
                                  sessionIds: Option[List[String]] = None) = {
    // Phase 1: build base query by composing optional joins, always projecting back to TestResultsTable
    var baseQuery = if (pendingAdministratorInteraction) {
      PersistenceSchema.testResults
        .join(PersistenceSchema.testInteractions).on(_.testSessionId === _.testSessionId)
        .filter(_._2.admin === true)
        .map(_._1)
        .distinct   // session can have multiple interactions
    } else {
      PersistenceSchema.testResults: Query[PersistenceSchema.TestResultsTable, TestResult, Seq]
    }
    val tokens = commentText.map(_.toLowerCase.split("\\s+").filter(_.nonEmpty).toList).getOrElse(Nil)
    if (hasComments.contains(true) || tokens.nonEmpty) {
      val likePattern = if (tokens.nonEmpty) Some(tokens.mkString("%", "%", "%")) else None
      baseQuery = baseQuery
        .join(PersistenceSchema.testResultComments).on(_.testSessionId === _.testSessionId)
        .filter { case (_, c) =>
          val present = c.userComment.isDefined || c.adminComment.isDefined
          likePattern match {
            case Some(p) => present && (c.userComment.getOrElse("").toLowerCase.like(p) || c.adminComment.getOrElse("").toLowerCase.like(p))
            case None    => present
          }
        }
        .map(_._1) // no distinct: testResultComments PK is testSessionId (1:1)
    } else if (withoutComments) {
      // Note that hasComments=false is deliberately not used for this as it is sent by the UI to mean "not filtering".
      // A missing comments record or one without comment texts (e.g. only a forced result) means no comment. Both cases
      // result in NULL comment columns from the left join (also 1:1, so no distinct needed).
      baseQuery = baseQuery
        .joinLeft(PersistenceSchema.testResultComments).on(_.testSessionId === _.testSessionId)
        .filter { case (_, c) => c.map(_.userComment).isEmpty && c.map(_.adminComment).isEmpty }
        .map(_._1)
    }
    // Phase 2: apply all common filters once against the uniform base query
    var query = baseQuery
      .filterOpt(communityIds)((table, ids) => table.communityId inSet ids)
      .filterOpt(domainIds)((table, ids) => table.domainId inSet ids)
      .filterOpt(specIds)((table, ids) => table.specificationId inSet ids)
      .filterOpt(actorIds)((table, ids) => table.actorId inSet ids)
      .filterOpt(testCaseIds)((table, ids) => table.testCaseId inSet ids)
      .filterOpt(organizationIds)((table, ids) => table.organizationId inSet ids)
      .filterOpt(systemIds)((table, ids) => table.sutId inSet ids)
      .filterOpt(results)((table, results) => table.result inSet results)
      .filterOpt(testSuiteIds)((table, ids) => table.testSuiteId inSet ids)
      .filterOpt(startTimeBegin)((table, time) => table.startTime >= time)
      .filterOpt(startTimeEnd)((table, time) => table.startTime <= time)
      .filterOpt(endTimeBegin)((table, time) => table.endTime >= time)
      .filterOpt(endTimeEnd)((table, time) => table.endTime <= time)
      .filterOpt(sessionId)((table, id) => table.testSessionId === id)
      .filterOpt(sessionIds)((table, ids) => table.testSessionId inSet ids)
      .filterOpt(completedStatus)((table, completed) => if (completed) table.endTime.isDefined else table.endTime.isEmpty)
    // Flag filtering - flag_id is inline on TestResults, so this never needs a join.
    val nonEmptyFlagIds = flagIds.filter(_.nonEmpty)
    query = (nonEmptyFlagIds, includeUnflagged) match {
      case (Some(ids), true)  => query.filter(t => (t.flagId inSet ids) || t.flagId.isEmpty)
      case (Some(ids), false) => query.filter(t => t.flagId inSet ids)
      case (None, true)       => query.filter(t => t.flagId.isEmpty)
      case (None, false)      => if (anyFlag) query.filter(t => t.flagId.isDefined) else query
    }
    // Apply sorting
    if (!skipSorting && sortColumn.isDefined && sortOrder.isDefined) {
      if (sortOrder.get == "asc") {
        query = sortColumn.get match {
          case "specification" => query.sortBy(_.specification)
          case "session"       => query.sortBy(_.testSessionId)
          case "startTime"     => query.sortBy(_.startTime)
          case "endTime"       => query.sortBy(_.endTime)
          case "organization"  => query.sortBy(_.organization)
          case "system"        => query.sortBy(_.sut)
          case "result"        => query.sortBy(_.result)
          case "testCase"      => query.sortBy(_.testCase)
          case "actor"         => query.sortBy(_.actor)
          case "domain"        => query.sortBy(_.domain)
          case "testSuite"     => query.sortBy(_.testSuite)
          case "community"     => query.sortBy(_.community)
          case "flag"          => query.sortBy(_.flagId)
          case _ => query
        }
      }
      if (sortOrder.get == "desc") {
        query = sortColumn.get match {
          case "specification" => query.sortBy(_.specification.desc)
          case "session"       => query.sortBy(_.testSessionId.desc)
          case "startTime"     => query.sortBy(_.startTime.desc)
          case "endTime"       => query.sortBy(_.endTime.desc)
          case "organization"  => query.sortBy(_.organization.desc)
          case "system"        => query.sortBy(_.sut.desc)
          case "result"        => query.sortBy(_.result.desc)
          case "testCase"      => query.sortBy(_.testCase.desc)
          case "actor"         => query.sortBy(_.actor.desc)
          case "domain"        => query.sortBy(_.domain.desc)
          case "testSuite"     => query.sortBy(_.testSuite.desc)
          case "community"     => query.sortBy(_.community.desc)
          case "flag"          => query.sortBy(_.flagId.desc)
          case _ => query
        }
      }
    }
    query
  }

  def getActiveTestSessionStartMonths(): Future[Set[YearMonth]] = {
    DB.run(
      PersistenceSchema.testResults
        .filter(_.endTime.isEmpty)
        .map(_.startTime)
        .result
    ).map(_.map { result =>
      YearMonth.from(result.toInstant.atZone(Configurations.TIME_ZONE))
    }.toSet)
  }

}
