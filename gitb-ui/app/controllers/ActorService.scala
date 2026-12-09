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

import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, ResponseConstructor}
import exceptions.ErrorCodes
import managers.{ActorManager, AuthorizationManager, CommunityLabelManager, DataTranslationManager, I18nManager, UserJobManager}
import models.{BadgeInfo, I18nMessage}
import models.Enums.{LabelType, TestResultStatus, UserJobType}
import play.api.libs.json.{JsNull, JsString, JsValue, Json}
import play.api.mvc.{AbstractController, Action, AnyContent, ControllerComponents}
import utils.{HtmlUtil, JsonUtil, RepositoryUtils}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class ActorService @Inject() (authorizedAction: AuthorizedAction,
                              cc: ControllerComponents,
                              repositoryUtils: RepositoryUtils,
                              actorManager: ActorManager,
                              authorizationManager: AuthorizationManager,
                              communityLabelManager: CommunityLabelManager,
                              dataTranslationManager: DataTranslationManager,
                              userJobManager: UserJobManager,
                              i18nManager: I18nManager)
                             (implicit ec: ExecutionContext) extends AbstractController(cc) {

  def deleteActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteActor(request, actorId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        actorManager.deleteActorWrapper(actorId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def updateActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateActor(request, actorId).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val actor = ParameterExtractor.extractActor(paramMap)
      val specificationId = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SPECIFICATION_ID).toLong
      actorManager.checkActorExistsInSpecification(actor.actorId, specificationId, Some(actorId)).flatMap { actorExists =>
        if (actorExists) {
          communityLabelManager.getLabelsByUserId(ParameterExtractor.extractUserId(request)).map { labels =>
            ResponseConstructor.constructBadRequestResponse(500, I18nMessage.of("error.actor.idAlreadyExists",
              "actor" -> communityLabelManager.getLabel(labels, LabelType.Actor),
              "specificationLower" -> communityLabelManager.getLabel(labels, LabelType.Specification, single = true, lowercase = true)
            ))
          }
        } else {
          val badgeInfo = ParameterExtractor.extractBadges(request, paramMap, forReport = false)
          if (badgeInfo._2.nonEmpty) {
            Future.successful(badgeInfo._2.get)
          } else {
            val badgeInfoForReport = ParameterExtractor.extractBadges(request, paramMap, forReport = true)
            if (badgeInfoForReport._2.nonEmpty) {
              Future.successful(badgeInfoForReport._2.get)
            } else {
              val documentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeEditorContent)
              ParameterExtractor.extractTranslations(DataTranslationManager.EntityActor, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
                case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
                case Right(translations) =>
                  actorManager.updateActorWrapper(actorId, actor.actorId, actor.name, actor.description, actor.reportMetadata, actor.default, actor.hidden, actor.actorArchived, actor.displayOrder, specificationId, documentation, BadgeInfo(badgeInfo._1.get, badgeInfoForReport._1.get), translations).map { _ =>
                    ResponseConstructor.constructEmptyResponse
                  }
              }
            }
          }
        }
      }
    }
  }

  /**
   * The documentation of the properties of an actor, for presentation: in the language of the request.
   */
  def getPropertyDocumentation(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewEndpoints(request, actorId).flatMap { _ =>
      actorManager.getActorPropertyDocumentationForLanguage(actorId, i18nManager.resolveLanguage(request)).map { documentation =>
        if (documentation.isDefined) {
          ResponseConstructor.constructStringResponse(documentation.get)
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  /**
   * The documentation of the properties of an actor, for editing: as recorded (not translated) with its translations.
   */
  def getPropertyDocumentationForEdit(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateActor(request, actorId).flatMap { _ =>
      for {
        documentation <- actorManager.getActorPropertyDocumentation(actorId)
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntityActor, actorId.toString)
      } yield {
        val documentationJson: JsValue = documentation.map(JsString.apply).getOrElse(JsNull)
        val json = Json.obj(
          "documentation" -> documentationJson,
          "translations" -> JsonUtil.jsDataTranslations(translations.view.filterKeys(_ == DataTranslationManager.FieldPropertyDocumentation).toMap)
        )
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  def updatePropertyDocumentation(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateActor(request, actorId).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val documentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeMinimalEditorContent)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityActor, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          actorManager.updateActorPropertyDocumentationWrapper(actorId, documentation, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def getBadgeForStatus(specId: Long, actorId: Long, status: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).map { _ =>
      val forReport = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.REPORT)
      val statusToLookup = TestResultStatus.withName(status).toString
      val badge = repositoryUtils.getConformanceBadge(specId, Some(actorId), None, statusToLookup, exactMatch = true, forReport.getOrElse(false))
      if (badge.isDefined && badge.get.exists()) {
        Ok.sendFile(content = badge.get)
      } else {
        NotFound
      }
    }
  }

}
