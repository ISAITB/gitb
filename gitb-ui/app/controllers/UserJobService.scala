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

package controllers

import controllers.util.{AuthorizedAction, ParameterExtractor, ResponseConstructor}
import managers.UserJobManager.{JobNotFound, JobPending, JobReady}
import managers.{AuthorizationManager, UserJobManager}
import org.apache.commons.io.FileUtils
import play.api.libs.json.{JsArray, Json}
import play.api.mvc._

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

/**
 * Status and results of the background jobs triggered by the user (see managers.UserJobManager).
 */
@Singleton
class UserJobService @Inject() (authorizedAction: AuthorizedAction,
                                cc: ControllerComponents,
                                authorizationManager: AuthorizationManager,
                                userJobManager: UserJobManager)
                               (implicit ec: ExecutionContext) extends AbstractController(cc) {

  /**
   * The status of the requested jobs of the user. Jobs that do not exist (e.g. expired or retrieved) are omitted.
   */
  def getJobs(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessUserJobs(request).flatMap { _ =>
      val jobIds = ParameterExtractor.extractIdsQueryParameter(request).getOrElse(List.empty).map(_.trim).filter(_.nonEmpty)
      if (jobIds.isEmpty) {
        Future.successful(ResponseConstructor.constructJsonResponse(JsArray().toString()))
      } else {
        userJobManager.getJobs(ParameterExtractor.extractUserId(request), jobIds).map { jobs =>
          val json = JsArray(jobs.map { job =>
            Json.obj("id" -> job.id, "status" -> job.status)
          })
          ResponseConstructor.constructJsonResponse(json.toString())
        }
      }
    }
  }

  /**
   * Return the result of a completed (or failed) job. The result can only be retrieved once.
   */
  def getJobResult(jobId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessUserJobs(request).flatMap { _ =>
      userJobManager.claimResult(ParameterExtractor.extractUserId(request), jobId).map {
        case JobReady(job, folder, resultFile) =>
          val status = Status(job.resultStatus.map(_.toInt).getOrElse(OK))
          resultFile match {
            case Some(file) =>
              val result = status.sendFile(
                content = file,
                inline = job.resultName.isEmpty,
                fileName = _ => job.resultName,
                onClose = () => FileUtils.deleteQuietly(folder)
              )
              job.resultContentType.map(result.as).getOrElse(result)
            case None =>
              FileUtils.deleteQuietly(folder)
              status
          }
        case JobPending => Conflict
        case JobNotFound => NotFound
      }
    }
  }

  /**
   * Cancel a job (or discard its result).
   */
  def cancelJob(jobId: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canAccessUserJobs(request).flatMap { _ =>
      userJobManager.cancel(ParameterExtractor.extractUserId(request), jobId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

}
