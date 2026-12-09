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
import exceptions.{ErrorCodes, NotFoundException}
import managers.{AuthorizationManager, CommunityLabelManager, DataTranslationManager, I18nManager, SpecificationManager, UserJobManager}
import models.{BadgeInfo, I18nMessage}
import models.Enums.{LabelType, TestResultStatus, UserJobType}
import org.apache.commons.io.FileUtils
import play.api.mvc.{AbstractController, Action, AnyContent, ControllerComponents}
import utils.{HtmlUtil, JsonUtil, RepositoryUtils}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class SpecificationService @Inject() (authorizedAction: AuthorizedAction,
                                      cc: ControllerComponents,
                                      repositoryUtils: RepositoryUtils,
                                      specificationManager: SpecificationManager,
                                      dataTranslationManager: DataTranslationManager,
                                      authorizationManager: AuthorizationManager,
                                      communityLabelManager: CommunityLabelManager,
                                      userJobManager: UserJobManager,
                                      i18nManager: I18nManager)
                                     (implicit ec: ExecutionContext) extends AbstractController(cc) {

  def deleteSpecification(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteSpecification(request, specId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        specificationManager.deleteSpecification(specId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def updateSpecification(specId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val task = for {
      _ <- authorizationManager.canUpdateSpecification(request, specId)
      result <- {
        val paramMap = ParameterExtractor.paramMap(request)
        specificationManager.checkSpecificationExists(specId).flatMap { specExists =>
          if (specExists) {
            val badgeInfo = ParameterExtractor.extractBadges(request, paramMap, forReport = false)
            if (badgeInfo._2.nonEmpty) {
              Future.successful(badgeInfo._2.get)
            } else {
              val badgeInfoForReport = ParameterExtractor.extractBadges(request, paramMap, forReport = true)
              if (badgeInfoForReport._2.nonEmpty) {
                Future.successful(badgeInfoForReport._2.get)
              } else {
                val sname: String = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SHORT_NAME)
                val fname: String = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.FULL_NAME)
                val descr: Option[String] = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DESC)
                val reportMetadata: Option[String] = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.METADATA)
                val hidden = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.HIDDEN).toBoolean
                val groupId = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.GROUP_ID)
                val archived = ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.ARCHIVED).getOrElse(false)
                val documentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeEditorContent)
                ParameterExtractor.extractTranslations(DataTranslationManager.EntitySpecification, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
                  case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
                  case Right(translations) =>
                    specificationManager.updateSpecification(specId, sname, fname, descr, reportMetadata, hidden, archived, groupId, documentation, BadgeInfo(badgeInfo._1.get, badgeInfoForReport._1.get), translations).map { _ =>
                      ResponseConstructor.constructEmptyResponse
                    }
                }
              }
            }
          } else {
            communityLabelManager.getLabel(request, LabelType.Specification).map { specificationLabel =>
              throw NotFoundException(ErrorCodes.SYSTEM_NOT_FOUND, I18nMessage.of("error.specification.notFound", "specification" -> specificationLabel, "id" -> specId))
            }
          }
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def createSpecificationGroup(): Action[AnyContent] = authorizedAction.async { request =>
    val group = ParameterExtractor.extractSpecificationGroup(request)
    authorizationManager.canCreateSpecification(request, group.domain).flatMap { _ =>
      ParameterExtractor.extractTranslations(DataTranslationManager.EntitySpecificationGroup, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          specificationManager.createSpecificationGroup(group, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def updateSpecificationGroup(groupId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecificationGroup(request, groupId).flatMap { _ =>
      val shortname: String = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SHORT_NAME)
      val fullname: String = ParameterExtractor.requiredBodyParameter(request, ParameterNames.FULL_NAME)
      val description: Option[String] = ParameterExtractor.optionalBodyParameter(request, ParameterNames.DESC)
      val reportMetadata: Option[String] = ParameterExtractor.optionalBodyParameter(request, ParameterNames.METADATA)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntitySpecificationGroup, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          specificationManager.updateSpecificationGroup(groupId, shortname, fullname, description, reportMetadata, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def deleteSpecificationGroup(groupId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecificationGroup(request, groupId).flatMap { _ =>
      val withSpecifications = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.SPECS).getOrElse(false)
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        specificationManager.deleteSpecificationGroup(groupId, withSpecifications).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def removeSpecificationFromGroup(specificationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specificationId).flatMap { _ =>
      specificationManager.removeSpecificationFromGroup(specificationId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def addSpecificationToGroup(groupId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecificationGroup(request, groupId).flatMap { _ =>
      val specificationId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SPEC).toLong
      authorizationManager.canManageSpecification(request, specificationId).flatMap { _ =>
        specificationManager.addSpecificationToGroup(specificationId, groupId).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def copySpecificationToGroup(groupId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecificationGroup(request, groupId).flatMap { _ =>
      val specificationId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.SPEC).toLong
      authorizationManager.canManageSpecification(request, specificationId).flatMap { _ =>
        // Executed as a background job (see UserJobManager).
        userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
          specificationManager.copySpecificationToGroup(specificationId, groupId).map { newSpecificationId =>
            UserJobManager.JsonResult(JsonUtil.jsId(newSpecificationId).toString())
          }
        }.map(ResponseConstructor.constructJobResponse)
      }
    }
  }

  def getSpecificationOfActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewActor(request, actorId).flatMap { _ =>
      specificationManager.getSpecificationOfActor(actorId).map { specification =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsSpecification(specification).toString())
      }
    }
  }

  def getSpecificationIdOfActor(actorId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewActor(request, actorId).flatMap { _ =>
      specificationManager.getSpecificationIdOfActor(actorId).map { specificationId =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsId(specificationId).toString())
      }
    }
  }

  def getSpecificationGroups(): Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.DOMAIN_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.TRANSLATE))
    authorizationManager.canViewDomains(request, Some(List(domainId)), snapshotId).flatMap { _ =>
      specificationManager.getSpecificationGroups(domainId, snapshotId, language).map { groups =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsSpecificationGroups(groups).toString())
      }
    }
  }

  def getDomainSpecificationGroups(domainId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      specificationManager.getSpecificationGroupsByDomainIds(Some(List(domainId))).map { groups =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsSpecificationGroups(groups).toString())
      }
    }
  }

  def getSpecificationGroupsOfDomains(): Action[AnyContent] = authorizedAction.async { request =>
    val domainIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.DOMAIN_IDS)
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.TRANSLATE))
    authorizationManager.canViewDomains(request, domainIds, snapshotId).flatMap { _ =>
      specificationManager.getSpecificationGroupsByDomainIds(domainIds, snapshotId, language).map { groups =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsSpecificationGroups(groups).toString())
      }
    }
  }

  def getSpecificationGroup(groupId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecificationGroup(request, groupId).flatMap { _ =>
      for {
        group <- specificationManager.getSpecificationGroupById(groupId)
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntitySpecificationGroup, groupId.toString)
      } yield {
        ResponseConstructor.constructJsonResponse((JsonUtil.jsSpecificationGroup(group, withApiKeys = true) + ("translations" -> JsonUtil.jsDataTranslations(translations))).toString())
      }
    }
  }

  def saveSpecificationOrder(): Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.DOMAIN_ID).toLong
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      val groupIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_IDS).getOrElse(List.empty)
      val groupOrders = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.GROUP_ORDERS).getOrElse(List.empty)
      val specIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_IDS).getOrElse(List.empty)
      val specOrders = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.SPEC_ORDERS).getOrElse(List.empty)
      specificationManager.saveSpecificationOrder(groupIds, groupOrders, specIds, specOrders).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def resetSpecificationOrder(): Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.DOMAIN_ID).toLong
    authorizationManager.canManageDomain(request, domainId).flatMap { _ =>
      specificationManager.resetSpecificationOrder(domainId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def getBadgeForStatus(specId: Long, status: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSpecification(request, specId).map { _ =>
      val forReport = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.REPORT)
      val statusToLookup = TestResultStatus.withName(status).toString
      val badge = repositoryUtils.getConformanceBadge(specId, None, None, statusToLookup, exactMatch = true, forReport.getOrElse(false))
      if (badge.isDefined && badge.get.exists()) {
        Ok.sendFile(content = badge.get)
      } else {
        NotFound
      }
    }
  }

}
