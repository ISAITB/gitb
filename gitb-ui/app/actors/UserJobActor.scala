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

import actors.UserJobActor.{Enqueue, JobFinished, logger}
import config.Configurations
import managers.UserJobManager
import managers.UserJobManager.QueuedJob
import org.apache.pekko.actor.Actor
import org.slf4j.LoggerFactory

import javax.inject.Inject
import scala.collection.mutable
import scala.concurrent.ExecutionContext

object UserJobActor {
  val actorName = "user-job-actor"
  // The dispatcher on which the jobs' work is executed (its pool size matches the configured parallelism).
  val dispatcherName = "user-job-dispatcher"
  private val logger = LoggerFactory.getLogger(classOf[UserJobActor])

  case class Enqueue(job: QueuedJob)
  private case class JobFinished(jobId: String, userId: Long)
}

/**
 * Actor that schedules the execution of background user jobs (see managers.UserJobManager) in the order in which they
 * were submitted, limiting the number of jobs executing in parallel overall and per user (so that a user triggering
 * many jobs does not delay the jobs of others).
 */
class UserJobActor @Inject() (userJobManager: UserJobManager) extends Actor {

  implicit private val ec: ExecutionContext = context.dispatcher

  private val queue = mutable.ArrayBuffer[QueuedJob]()
  private val runningPerUser = mutable.Map[Long, Int]()
  private var running = 0

  override def receive: Receive = {
    case Enqueue(job) =>
      queue.append(job)
      startJobs()
    case JobFinished(jobId, userId) =>
      running -= 1
      val remaining = runningPerUser.getOrElse(userId, 1) - 1
      if (remaining > 0) runningPerUser.put(userId, remaining) else runningPerUser.remove(userId)
      if (logger.isDebugEnabled) logger.debug(s"Job [$jobId] finished (running: $running, queued: ${queue.size})")
      startJobs()
    case msg => logger.warn("Unexpected event type received [{}]", msg.getClass.getName)
  }

  private def startJobs(): Unit = {
    // Drop the jobs that were cancelled while queued.
    queue.filterInPlace(!_.context.isCancelled)
    var index = 0
    while (running < Configurations.USER_JOBS_PARALLELISM && index < queue.size) {
      val job = queue(index)
      val userId = job.context.userId
      if (runningPerUser.getOrElse(userId, 0) < Configurations.USER_JOBS_PER_USER) {
        queue.remove(index)
        running += 1
        runningPerUser.put(userId, runningPerUser.getOrElse(userId, 0) + 1)
        val jobId = job.context.jobId
        try {
          userJobManager.execute(job).onComplete { _ =>
            self ! JobFinished(jobId, userId)
          }
        } catch {
          case e: Exception =>
            logger.error(s"Unexpected error while starting job [$jobId]", e)
            self ! JobFinished(jobId, userId)
        }
      } else {
        index += 1
      }
    }
  }

}
