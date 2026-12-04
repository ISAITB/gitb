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

import actors.UserJobActor
import config.Configurations
import controllers.util.ResponseConstructor
import filters.ErrorFilter
import managers.UserJobManager._
import models.Enums.UserJobStatus
import models.Enums.UserJobType.UserJobType
import models.{I18nMessage, UserJob}
import org.apache.commons.io.FileUtils
import org.apache.commons.lang3.RandomStringUtils
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.stream.Materializer
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import play.api.http.MimeTypes
import play.api.libs.json.Json
import play.api.mvc.Result
import utils.RepositoryUtils

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, StandardCopyOption}
import java.sql.Timestamp
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.{Inject, Singleton}
import scala.collection.concurrent.TrieMap
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

object UserJobManager {

  /**
   * The result of a job's work.
   */
  sealed trait JobResult

  /**
   * A file to download (moved into the job's folder if not already there).
   */
  case class FileResult(file: Path, name: String, contentType: Option[String] = None) extends JobResult

  /**
   * A JSON document. The optional discard action is called if the result is never retrieved (e.g. to clean up related
   * state), but only while the application is running.
   */
  case class JsonResult(json: String, onDiscard: () => Unit = () => ()) extends JobResult

  /**
   * No result (only completion matters).
   */
  case object EmptyResult extends JobResult

  /**
   * The context of a job, given to its work.
   *
   * @param folder The job's working folder, where work files can be created (it is deleted along with the job).
   */
  class JobContext(val jobId: String, val userId: Long, val folder: Path) {
    private val cancelledFlag = new AtomicBoolean(false)
    private val startedFlag = new AtomicBoolean(false)

    /**
     * Whether the job was cancelled (its result will be discarded). Long jobs may check this to stop early.
     */
    def isCancelled: Boolean = cancelledFlag.get()
    private[managers] def cancel(): Unit = cancelledFlag.set(true)
    private[managers] def isStarted: Boolean = startedFlag.get()
    private[managers] def start(): Boolean = startedFlag.compareAndSet(false, true)
  }

  type Work = JobContext => Future[JobResult]

  /**
   * A job waiting to be executed (see actors.UserJobActor).
   */
  case class QueuedJob(context: JobContext, jobType: UserJobType, work: Work)

  /**
   * The outcome of a request for a job's result.
   */
  sealed trait JobRetrieval
  case object JobNotFound extends JobRetrieval
  case object JobPending extends JobRetrieval
  case class JobReady(job: UserJob, folder: File, resultFile: Option[File]) extends JobRetrieval

  private val RESULT_FILE = "result"
  private val RESULT_JSON_FILE = "result.json"
  private val ERROR_JSON_FILE = "error.json"
  // Folders of jobs without a record are only removed after this delay (the record is created before the folder).
  private val ORPHAN_FOLDER_GRACE_PERIOD_MS = 300000L

  /**
   * Delete the jobs of the given users (to compose in the transaction deleting them). Their result files are removed by
   * the periodic cleanup, and jobs that are still running discard their result once complete.
   */
  def deleteJobsForUsers(userIds: Iterable[Long]): slick.dbio.DBIO[Int] = {
    import slick.jdbc.MySQLProfile.api._
    PersistenceSchema.userJobs.filter(_.userId inSet userIds).delete
  }

}

/**
 * Manages the jobs that users trigger from the UI and that are executed in the background (e.g. report generation, data
 * exports), so that long operations are not bound by HTTP request timeouts.
 *
 * A job is submitted with its work (the request's authorisation and parameters are processed beforehand). Its record
 * (see models.UserJob) tracks its owner and status while the work itself is only held in memory: jobs that were queued
 * or running when the application stopped are reported as failed at the next start. The jobs are executed by the
 * actors.UserJobActor with limited parallelism, overall and per user. Upon completion the user's browser tabs are notified
 * via a server event, after which the result (a file, a JSON document, nothing, or the error response) is retrieved
 * once. Results that are not retrieved are deleted after a configurable delay.
 */
@Singleton
class UserJobManager @Inject() (actorSystem: ActorSystem,
                                repositoryUtils: RepositoryUtils,
                                serverEventManager: ServerEventManager,
                                dbConfigProvider: DatabaseConfigProvider)
                               (implicit ec: ExecutionContext, mat: Materializer) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  private val logger = LoggerFactory.getLogger(classOf[UserJobManager])
  private lazy val jobDispatcher: ExecutionContext = actorSystem.dispatchers.lookup(UserJobActor.dispatcherName)

  // The contexts of the jobs that are queued or running.
  private val activeJobs = TrieMap[String, JobContext]()
  // The discard actions of completed jobs whose result was not yet retrieved.
  private val discardActions = TrieMap[String, () => Unit]()

  /**
   * Submit a job for execution.
   *
   * @return The job's identifier.
   */
  def submit(userId: Long, jobType: UserJobType)(work: Work): Future[String] = {
    val jobId = UUID.randomUUID().toString
    val context = new JobContext(jobId, userId, repositoryUtils.getUserJobFolder(jobId).toPath)
    DB.run {
      PersistenceSchema.userJobs += UserJob(jobId, userId, jobType.id.toShort, UserJobStatus.Queued.id.toShort, now(), None, None, None, None)
    }.map { _ =>
      activeJobs.put(jobId, context)
      actorSystem.actorSelection(s"/user/${UserJobActor.actorName}") ! UserJobActor.Enqueue(QueuedJob(context, jobType, work))
      jobId
    }
  }

  /**
   * Execute a job (called by actors.UserJobActor). The returned future completes once the job's outcome is recorded.
   */
  def execute(job: QueuedJob): Future[Unit] = {
    val context = job.context
    if (context.isCancelled || !context.start()) {
      activeJobs.remove(context.jobId)
      Future.unit
    } else {
      val start = System.currentTimeMillis()
      DB.run {
        PersistenceSchema.userJobs
          .filter(_.id === context.jobId)
          .filter(_.status === UserJobStatus.Queued.id.toShort)
          .map(_.status)
          .update(UserJobStatus.Running.id.toShort)
      }.flatMap { updated =>
        if (updated == 0) {
          // The job was meanwhile deleted (cancelled or its user removed).
          Future.successful(None)
        } else {
          Files.createDirectories(context.folder)
          // The work's synchronous part runs on the jobs' dispatcher.
          Future(job.work(context))(jobDispatcher).flatten.transform(result => Success(Some(result)))
        }
      }.flatMap {
        case Some(result) => recordOutcome(job, result).map { _ =>
          if (logger.isDebugEnabled) logger.debug(s"Job [${context.jobId}] of type [${job.jobType}] completed in ${System.currentTimeMillis() - start} ms")
        }
        case None => Future.successful(discard(context.jobId, context.folder.toFile, None))
      }.recover {
        case e: Throwable =>
          logger.error(s"Unexpected error while executing job [${context.jobId}]", e)
          discard(context.jobId, context.folder.toFile, None)
      }.andThen { _ =>
        activeJobs.remove(context.jobId)
      }
    }
  }

  private def recordOutcome(job: QueuedJob, result: Try[JobResult]): Future[Unit] = {
    val context = job.context
    val folder = context.folder
    if (context.isCancelled) {
      Future.successful(discard(context.jobId, folder.toFile, result.toOption))
    } else {
      // Store the result (or error) in the job's folder.
      val outcome: Future[(Short, Option[String], Option[String], Short)] = result match {
        case Success(FileResult(file, name, contentType)) =>
          val target = folder.resolve(RESULT_FILE)
          if (file.toAbsolutePath.normalize() != target.toAbsolutePath.normalize()) {
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING)
          }
          Future.successful((UserJobStatus.Completed.id.toShort, Some(name), contentType, 200.toShort))
        case Success(JsonResult(json, _)) =>
          Files.writeString(folder.resolve(RESULT_JSON_FILE), json, StandardCharsets.UTF_8)
          Future.successful((UserJobStatus.Completed.id.toShort, None, Some(MimeTypes.JSON), 200.toShort))
        case Success(EmptyResult) =>
          Future.successful((UserJobStatus.Completed.id.toShort, None, None, 200.toShort))
        case Failure(error) =>
          writeErrorResponse(folder, errorResponse(context.jobId, error)).map { case (status, contentType) =>
            (UserJobStatus.Failed.id.toShort, None, contentType, status)
          }
      }
      outcome.flatMap { case (status, resultName, contentType, resultStatus) =>
        DB.run {
          PersistenceSchema.userJobs
            .filter(_.id === context.jobId)
            .filter(_.status === UserJobStatus.Running.id.toShort)
            .map(x => (x.status, x.completedAt, x.resultName, x.resultContentType, x.resultStatus))
            .update((status, Some(now()), resultName, contentType, Some(resultStatus)))
        }.map { updated =>
          if (updated == 0 || context.isCancelled) {
            // The job was meanwhile deleted (cancelled or its user removed).
            discard(context.jobId, folder.toFile, result.toOption)
          } else {
            result match {
              case Success(JsonResult(_, onDiscard)) => discardActions.put(context.jobId, onDiscard)
              case _ =>
            }
            notifyUser(context.userId, context.jobId, status)
          }
        }
      }
    }
  }

  private def errorResponse(jobId: String, error: Throwable): Result = {
    ErrorFilter.errorResponse.applyOrElse(error, (e: Throwable) => {
      val errorIdentifier = RandomStringUtils.secure().nextAlphabetic(10).toUpperCase()
      logger.error(s"Error [$errorIdentifier] in job [$jobId]", e)
      ResponseConstructor.constructServerError("Unexpected error", I18nMessage("error.unexpected"), Some(errorIdentifier))
    })
  }

  /**
   * Write the body of the given error response as the job's error file.
   *
   * @return The response's status and content type.
   */
  private def writeErrorResponse(folder: Path, response: Result): Future[(Short, Option[String])] = {
    response.body.consumeData.map { data =>
      Files.createDirectories(folder)
      Files.write(folder.resolve(ERROR_JSON_FILE), data.toArray)
      (response.header.status.toShort, response.body.contentType.orElse(Some(MimeTypes.JSON)))
    }
  }

  private def notifyUser(userId: Long, jobId: String, status: Short): Unit = {
    serverEventManager.sendToUser(userId, ServerEventManager.EVENT_JOB, Json.obj("id" -> jobId, "status" -> status).toString())
  }

  /**
   * Remove a job's folder and call the discard action of its result (if any).
   */
  private def discard(jobId: String, folder: File, result: Option[JobResult]): Unit = {
    FileUtils.deleteQuietly(folder)
    val action = discardActions.remove(jobId).orElse(result.collect { case JsonResult(_, onDiscard) => onDiscard })
    action.foreach { fn =>
      try {
        fn()
      } catch {
        case e: Exception => logger.warn(s"Error while discarding the result of job [$jobId]", e)
      }
    }
  }

  /**
   * The status of the given jobs of the user (jobs not found are omitted).
   */
  def getJobs(userId: Long, jobIds: Iterable[String]): Future[Seq[UserJob]] = {
    DB.run {
      PersistenceSchema.userJobs
        .filter(_.userId === userId)
        .filter(_.id inSet jobIds)
        .result
    }
  }

  /**
   * Claim the result of a job. A completed (or failed) job's record is deleted at this point so that its result can be
   * retrieved only once. The caller must delete the returned folder once the result is sent.
   */
  def claimResult(userId: Long, jobId: String): Future[JobRetrieval] = {
    DB.run {
      (for {
        job <- PersistenceSchema.userJobs.filter(_.id === jobId).filter(_.userId === userId).result.headOption
        claimed <- job match {
          case Some(job) if isFinished(job) => PersistenceSchema.userJobs.filter(_.id === jobId).delete.map(_ > 0)
          case _ => DBIO.successful(false)
        }
      } yield (job, claimed)).transactionally
    }.map {
      case (Some(job), true) =>
        discardActions.remove(jobId)
        val folder = repositoryUtils.getUserJobFolder(jobId)
        val fileName = if (job.status == UserJobStatus.Failed.id.toShort) {
          Some(ERROR_JSON_FILE)
        } else if (job.resultName.isDefined) {
          Some(RESULT_FILE)
        } else if (job.resultContentType.isDefined) {
          Some(RESULT_JSON_FILE)
        } else {
          None
        }
        val resultFile = fileName.map(new File(folder, _))
        if (resultFile.exists(!_.exists())) {
          FileUtils.deleteQuietly(folder)
          JobNotFound
        } else {
          JobReady(job, folder, resultFile)
        }
      case (Some(_), false) => JobPending
      case _ => JobNotFound
    }
  }

  /**
   * Cancel a job: a queued job is not executed and the result of a running job is discarded. A completed job's result
   * is deleted.
   *
   * @return False if the job was not found.
   */
  def cancel(userId: Long, jobId: String): Future[Boolean] = {
    DB.run {
      PersistenceSchema.userJobs.filter(_.id === jobId).filter(_.userId === userId).delete
    }.map { deleted =>
      if (deleted > 0) {
        activeJobs.get(jobId).foreach { context =>
          context.cancel()
          // A job that has not started is dropped by the actor without being executed.
          if (!context.isStarted) activeJobs.remove(jobId)
        }
        discard(jobId, repositoryUtils.getUserJobFolder(jobId), None)
        true
      } else {
        false
      }
    }
  }

  /**
   * Called when a user logs out. If the user has no other open browser tabs, the user's pending jobs are cancelled as
   * their results would no longer be retrieved.
   */
  def userLoggedOut(userId: Long): Future[Unit] = {
    if (serverEventManager.hasChannels(userId)) {
      Future.unit
    } else {
      val jobIds = activeJobs.values.filter(_.userId == userId).map(_.jobId).toList
      Future.sequence(jobIds.map(cancel(userId, _))).map(_ => ())
    }
  }

  /**
   * Called at start-up: jobs that were queued or running when the application stopped are marked as failed.
   */
  def recoverInterruptedJobs(): Future[Unit] = {
    val error = ResponseConstructor.constructServerError("Unexpected error", I18nMessage("error.jobInterrupted"), None)
    DB.run {
      PersistenceSchema.userJobs
        .filter(_.status inSet Set(UserJobStatus.Queued.id.toShort, UserJobStatus.Running.id.toShort))
        .map(_.id)
        .result
    }.flatMap { jobIds =>
      Future.sequence(jobIds.map { jobId =>
        val folder = repositoryUtils.getUserJobFolder(jobId)
        FileUtils.deleteQuietly(folder)
        writeErrorResponse(folder.toPath, error).flatMap { case (status, contentType) =>
          DB.run {
            PersistenceSchema.userJobs
              .filter(_.id === jobId)
              .map(x => (x.status, x.completedAt, x.resultContentType, x.resultStatus))
              .update((UserJobStatus.Failed.id.toShort, Some(now()), contentType, Some(status)))
          }
        }
      }).map { results =>
        if (results.nonEmpty) {
          logger.info("Marked {} interrupted user job(s) as failed", results.size)
        }
      }
    }
  }

  /**
   * Delete the results that were not retrieved in time, and the folders of jobs that no longer exist.
   */
  def cleanup(): Future[Unit] = {
    val threshold = new Timestamp(System.currentTimeMillis() - Configurations.USER_JOBS_RESULT_TTL_MINUTES * 60000L)
    DB.run {
      (for {
        expiredIds <- PersistenceSchema.userJobs
          .filter(_.status inSet Set(UserJobStatus.Completed.id.toShort, UserJobStatus.Failed.id.toShort))
          .filter(_.completedAt < threshold)
          .map(_.id)
          .result
        _ <- PersistenceSchema.userJobs.filter(_.id inSet expiredIds).delete
        remainingIds <- PersistenceSchema.userJobs.map(_.id).result
      } yield (expiredIds, remainingIds.toSet)).transactionally
    }.map { case (expiredIds, remainingIds) =>
      expiredIds.foreach { jobId =>
        discard(jobId, repositoryUtils.getUserJobFolder(jobId), None)
      }
      // Discard actions of jobs whose record was deleted (e.g. by a user deletion).
      discardActions.keys.filterNot(remainingIds.contains).foreach { jobId =>
        discard(jobId, repositoryUtils.getUserJobFolder(jobId), None)
      }
      // Folders of jobs that no longer exist.
      val rootFolder = repositoryUtils.getUserJobsFolder()
      if (rootFolder.isDirectory) {
        Option(rootFolder.listFiles()).getOrElse(Array.empty[File]).foreach { folder =>
          if (!remainingIds.contains(folder.getName) && !activeJobs.contains(folder.getName) && folder.lastModified() + ORPHAN_FOLDER_GRACE_PERIOD_MS < System.currentTimeMillis()) {
            FileUtils.deleteQuietly(folder)
          }
        }
      }
      if (expiredIds.nonEmpty) {
        logger.info("Deleted {} expired user job result(s)", expiredIds.size)
      }
    }
  }

  private def isFinished(job: UserJob): Boolean = {
    job.status == UserJobStatus.Completed.id.toShort || job.status == UserJobStatus.Failed.id.toShort
  }

  private def now(): Timestamp = {
    new Timestamp(System.currentTimeMillis())
  }

}
