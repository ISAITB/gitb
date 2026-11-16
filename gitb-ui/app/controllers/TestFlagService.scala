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

import controllers.util._
import exceptions.ErrorCodes
import managers.{AuthorizationManager, DataTranslationManager, ServerEventManager, TestFlagManager}
import models.I18nMessage
import play.api.mvc.{AbstractController, Action, AnyContent, ControllerComponents}
import org.slf4j.{Logger, LoggerFactory}
import utils.JsonUtil

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class TestFlagService @Inject()(authorizedAction: AuthorizedAction,
                                cc: ControllerComponents,
                                testFlagManager: TestFlagManager,
                                authorizationManager: AuthorizationManager,
                                serverEventManager: ServerEventManager)
                               (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[TestFlagService])

  def getTestFlagsByCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlags(request, communityId).flatMap { _ =>
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      testFlagManager.getTestFlagsByCommunity(communityId, page, limit).map { flagsPage =>
        val json: String = JsonUtil.jsSearchResult(flagsPage.result, (flags: Iterable[models.TestFlags]) => JsonUtil.jsTestFlags(flags, flagsPage.translations)).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getAllTestFlagsByCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlags(request, communityId).flatMap { _ =>
      testFlagManager.getAllTestFlagsWithTranslationsByCommunity(communityId, forEditing = true).map { result =>
        val json: String = JsonUtil.jsTestFlags(result.flags, result.translations).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def createTestFlag(): Action[AnyContent] = authorizedAction.async { request =>
    val testFlag = ParameterExtractor.extractTestFlagInfo(request, None)
    authorizationManager.canManageTestFlags(request, testFlag.community).flatMap { _ =>
      testFlagManager.checkUniqueName(testFlag.name, testFlag.community).flatMap { nameUnique =>
        if (nameUnique) {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntityTestFlag, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              testFlagManager.createTestFlag(testFlag, translations).map { _ =>
                publishTestFlags(testFlag.community)
                ResponseConstructor.constructEmptyResponse
              }
          }
        } else {
          Future.successful {
            ResponseConstructor.constructErrorResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.testFlag.nameAlreadyExists"), Some("name"))
          }
        }
      }
    }
  }

  def updateTestFlag(testFlagId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlag(request, testFlagId).flatMap { _ =>
      val testFlag = ParameterExtractor.extractTestFlagInfo(request, Some(testFlagId))
      testFlagManager.checkUniqueName(testFlagId, testFlag.name, testFlag.community).flatMap { uniqueName =>
        if (uniqueName) {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntityTestFlag, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              testFlagManager.updateTestFlag(testFlag, translations).map { _ =>
                publishTestFlags(testFlag.community)
                ResponseConstructor.constructEmptyResponse
              }
          }
        } else {
          Future.successful {
            ResponseConstructor.constructErrorResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.testFlag.nameAlreadyExists"), Some("name"))
          }
        }
      }
    }
  }

  def deleteTestFlag(testFlagId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlag(request, testFlagId).flatMap { _ =>
      testFlagManager.deleteTestFlag(testFlagId).map { communityId =>
        publishTestFlags(communityId)
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def orderTestFlags(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlags(request, communityId).flatMap { _ =>
      val orderedIds = ParameterExtractor.extractLongIdsBodyParameter(request)
      testFlagManager.orderTestFlags(communityId, orderedIds.getOrElse(List[Long]())).map { _ =>
        publishTestFlags(communityId)
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def resetTestFlagOrder(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageTestFlags(request, communityId).flatMap { _ =>
      testFlagManager.resetTestFlagOrder(communityId).map { _ =>
        publishTestFlags(communityId)
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  /**
   * Push the community's current test flags to its connected users. The flags are reloaded as their order is
   * determined by the database. This is done in the background (failures are only logged).
   */
  private def publishTestFlags(communityId: Long): Unit = {
    testFlagManager.getAllTestFlagsWithTranslationsByCommunity(communityId, forEditing = false).map { result =>
      serverEventManager.publishCommunityTestFlags(communityId, result.flags, result.translations)
    }.recover {
      case e: Exception => logger.warn(s"Unable to publish updated test flags for community [$communityId] to server event channels", e)
    }
  }

}
