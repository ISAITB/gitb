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

package actors

import actors.BulkTaskActor.{TaskComplete, logger}
import actors.events.messaging.CreateMessageUnreadStatus
import actors.events.obsolete.{DeleteAllObsoleteSessions, DeleteObsoleteSessionsForCommunity, DeleteObsoleteSessionsForOrganisation}
import actors.events.sessions.DeleteTestSessions
import managers.{MessageManager, ServerEventManager, TestResultManager}
import org.apache.pekko.actor.{Actor, Stash}
import org.slf4j.LoggerFactory
import play.api.libs.json.Json

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success}

object BulkTaskActor {
  val actorName = "bulk-task-actor"
  private val logger = LoggerFactory.getLogger(classOf[BulkTaskActor])
  private case object TaskComplete
}

/*
 * Actor that executes bulk tasks one at a time.
 */
class BulkTaskActor @Inject() (testResultManager: TestResultManager, messageManager: MessageManager, serverEventManager: ServerEventManager) extends Actor with Stash {

  implicit private val ec: ExecutionContext = context.dispatcher

  // The name of the task currently being executed (for logging).
  private var currentTaskName: String = ""

  private def idle: Receive = {
    case _: DeleteAllObsoleteSessions               => startTask("Delete all obsolete test sessions", handleDeleteAllObsoleteSessions())
    case msg: DeleteObsoleteSessionsForCommunity    => startTask(s"Delete obsolete test sessions of community ${msg.communityId}", handleDeleteObsoleteSessionsForCommunity(msg))
    case msg: DeleteObsoleteSessionsForOrganisation => startTask(s"Delete obsolete test sessions of organisation ${msg.organisationId}", handleDeleteObsoleteSessionsForOrganisation(msg))
    case msg: DeleteTestSessions                    => startTask(s"Delete ${msg.sessionIds.size} test sessions", handleDeleteTestSessions(msg))
    case msg: CreateMessageUnreadStatus             => startTask(s"Create unread status for message ${msg.messageId}", handleCreateMessageUnreadStatus(msg))
    case msg => logger.warn("Unexpected event type received [{}]", msg.getClass.getName)
  }

  private def busy: Receive = {
    case TaskComplete =>
      // Un-stash all the pending messages now that we can process them
      unstashAll()
      context.become(idle)
    case msg =>
      // Park messages received while busy to make sure we process them one by one.
      logger.debug("Queueing [{}] until background task [{}] completes", msg.getClass.getSimpleName, currentTaskName)
      stash()
  }

  override def receive: Receive = idle

  private def startTask(name: String, task: => Future[_]): Unit = {
    context.become(busy)
    currentTaskName = name
    val start = System.currentTimeMillis()
    logger.debug("Starting background task [{}]", name)
    task.onComplete {
      case Success(_) =>
        logger.debug("Completed background task [{}] in {} ms", name, System.currentTimeMillis() - start)
        self ! TaskComplete
      case Failure(exception) =>
        logger.error("Unexpected error while executing background task [" + name + "]", exception)
        self ! TaskComplete
    }
  }

  private def handleDeleteAllObsoleteSessions(): Future[Unit] = {
    // The summary is logged by the manager.
    testResultManager.deleteAllObsoleteTestResults().map(_ => ())
  }

  private def handleDeleteObsoleteSessionsForCommunity(msg: DeleteObsoleteSessionsForCommunity): Future[Unit] = {
    testResultManager.deleteObsoleteTestResultsForCommunityWrapper(msg.communityId).map(_ => ())
  }

  private def handleDeleteObsoleteSessionsForOrganisation(msg: DeleteObsoleteSessionsForOrganisation): Future[Unit] = {
    testResultManager.deleteObsoleteTestResultsForOrganisationWrapper(msg.organisationId).map(_ => ())
  }

  private def handleDeleteTestSessions(msg: DeleteTestSessions): Future[Unit] = {
    testResultManager.deleteTestSessions(msg.sessionIds).map { _ =>
      logger.info("Deleted {} test sessions", msg.sessionIds.size)
    }
  }

  private def handleCreateMessageUnreadStatus(msg: CreateMessageUnreadStatus): Future[Unit] = {
    messageManager.createUnreadStatusRows(msg.messageId, msg.excludeUserId).map { case (subject, userIds) =>
      // Notify connected recipients now that their unread rows exist.
      val data = (Json.obj("id" -> msg.messageId) ++ subject.map(s => Json.obj("subject" -> s)).getOrElse(Json.obj())).toString()
      userIds.foreach(serverEventManager.sendToUser(_, "message", data))
    }
  }

}
