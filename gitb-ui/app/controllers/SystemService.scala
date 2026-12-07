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

import config.Configurations
import controllers.util._
import exceptions._
import managers._
import models.{I18nMessage, Systems}
import models.Enums.UserJobType
import models.prerequisites.PrerequisiteUtil
import org.apache.commons.io.FileUtils
import play.api.libs.json.Json
import play.api.mvc._
import utils.{JsonUtil, RepositoryUtils}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class SystemService @Inject() (repositoryUtils: RepositoryUtils,
                               testResultManager: TestResultManager,
                               authorizedAction: AuthorizedAction, cc:
                               ControllerComponents, systemManager: SystemManager,
                               authorizationManager: AuthorizationManager,
                               communityLabelManager: CommunityLabelManager,
                               userJobManager: UserJobManager,
                               i18nManager: I18nManager)
                              (implicit ec: ExecutionContext) extends AbstractController(cc) {

  def deleteSystem(systemId:Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteSystem(request, systemId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        systemManager.deleteSystemWrapper(systemId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def registerSystemWithOrganization: Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val userId = ParameterExtractor.extractUserId(request)
    val system:Systems = ParameterExtractor.extractSystemWithOrganizationInfo(paramMap)
    authorizationManager.canCreateSystem(request, system.owner).flatMap { _ =>
      val otherSystem = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.OTHER_SYSTEM)
      val copyOptions = ParameterExtractor.extractTestSetupCopyOptions(paramMap)
      val values = ParameterExtractor.extractSystemParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
      val files = ParameterExtractor.extractFiles(request).map {
        case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
      }
      if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
        }
      } else {
        systemManager.registerSystemWrapper(userId, system, otherSystem, values, Some(files), copyOptions).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Updates the profile of a system
   */
  def updateSystemProfile(sutId:Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateSystem(request, sutId).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val sname = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SYSTEM_SNAME)
      val fname = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.SYSTEM_FNAME)
      val descr = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.SYSTEM_DESC)
      val version = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.SYSTEM_VERSION)
      val values = ParameterExtractor.extractSystemParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
      val files = ParameterExtractor.extractFiles(request).map {
        case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
      }
      if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
        }
      } else {
        val userId = ParameterExtractor.extractUserId(request)
        systemManager.updateSystemProfile(userId, sutId, sname, fname, descr, version, values, Some(files)).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Copies parts of the test setup of another system to the system.
   */
  def copyTestSetup(sutId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val sourceSystemId = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.OTHER_SYSTEM).toLong
    authorizationManager.canCopySystemTestSetup(request, sutId, sourceSystemId).flatMap { _ =>
      val copyOptions = ParameterExtractor.extractTestSetupCopyOptions(paramMap)
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        systemManager.copyTestSetupToExistingSystem(sourceSystemId, sutId, copyOptions).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def getSystemById(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, systemId).flatMap { _ =>
      systemManager.getSystemById(systemId).flatMap { system =>
        if (system.isDefined) {
          Future.successful {
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystem(system.get).toString())
          }
        } else {
          communityLabelManager.getLabel(request, models.Enums.LabelType.System).map { systemLabel =>
            throw NotFoundException(ErrorCodes.SYSTEM_NOT_FOUND, I18nMessage.of("error.system.notFound", "system" -> systemLabel, "id" -> ("'" + systemId + "'")))
          }
        }
      }
    }
  }

  /**
   * Gets the system profile for the specific system
   */
  def getSystemProfile(sutId:Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, sutId).flatMap { _ =>
      systemManager.getSystemProfile(sutId).map { system =>
        val json:String = JsonUtil.serializeSystem(system)
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Defines conformance statement for the system
   */
  def defineConformanceStatements(systemId:Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateConformanceStatement(request, systemId).flatMap { _ =>
      val actorIds = ParameterExtractor.extractLongIdsBodyParameter(request)
      systemManager.defineConformanceStatements(systemId, actorIds.getOrElse(List.empty)).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

	def deleteConformanceStatement(sutId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val actorIds = ParameterExtractor.extractLongIdsQueryParameter(request)
    authorizationManager.canDeleteConformanceStatement(request, sutId, actorIds).flatMap { _ =>
      actorIds match {
        case Some(actorIds) =>
          if (actorIds.isEmpty) {
            Future.successful {
              ResponseConstructor.constructBadRequestResponse(ErrorCodes.MISSING_PARAMS, I18nMessage("error.system.idsParameterEmpty"))
            }
          } else {
            systemManager.deleteConformanceStatementsWrapper(sutId, actorIds).map { _ =>
              ResponseConstructor.constructEmptyResponse
            }
          }
        case None =>
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.MISSING_PARAMS, I18nMessage("error.system.idsParameterMissing"))
          }
      }
		}
	}

  def downloadEndpointConfigurationFile(): Action[AnyContent] = authorizedAction.async { request =>
    val systemId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SYSTEM_ID).toLong
    authorizationManager.canViewEndpointConfigurationsForSystem(request, systemId).flatMap { _ =>
      val parameterId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.PARAMETER_ID).toLong
      Future.successful {
        repositoryUtils.getStatementParameterFile(parameterId, systemId)
      }.map { file =>
        if (file.exists()) {
          Ok.sendFile(
            content = file,
            inline = false
          )
        } else {
          ResponseConstructor.constructNotFoundResponse(ErrorCodes.INVALID_PARAM, I18nMessage("error.common.parameterNotFound"))
        }
      }
    }
  }

  def getSystemsByOrganization(): Action[AnyContent] = authorizedAction.async { request =>
    val orgId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ORGANIZATION_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewSystems(request, orgId, snapshotId).flatMap { _ =>
      systemManager.getSystemsByOrganization(orgId, snapshotId).flatMap { list =>
        val checkIfHasTests = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.CHECK_HAS_TESTS)
        val systemsWithTests = if (checkIfHasTests.isDefined && checkIfHasTests.get) {
          systemManager.checkIfSystemsHaveTests(list.map(x => x.id).toSet).map { hasTests =>
            Some(hasTests)
          }
        } else {
          Future.successful(None)
        }
        systemsWithTests.map { results =>
          val json:String = JsonUtil.jsSystems(list, results).toString
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def searchSystemsByOrganization(): Action[AnyContent] = authorizedAction.async { request =>
    val orgId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ORGANIZATION_ID).toLong
    authorizationManager.canViewSystems(request, orgId).flatMap { _ =>
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      systemManager.searchSystemsByOrganization(orgId, page, limit).map { result =>
        val json: String = JsonUtil.jsSearchResult(result, JsonUtil.jsSystems).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getSystems(): Action[AnyContent] = authorizedAction.async { request =>
    val systemIds = ParameterExtractor.extractLongIdsQueryParameter(request)
    authorizationManager.canViewSystemsById(request, systemIds).flatMap { _ =>
      systemManager.getSystems(systemIds).map { systems =>
        val json = JsonUtil.jsSystems(systems).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchSystems(): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewSystemsById(request, None, snapshotId).flatMap { _ =>
      val communityIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.COMMUNITY_IDS)
      val organisationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.ORG_IDS)
      systemManager.searchSystems(communityIds, organisationIds, snapshotId).map { systems =>
        val json = JsonUtil.jsSystems(systems).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchSystemsInCommunity(): Action[AnyContent] = authorizedAction.async { request =>
    val communityId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_ID).toLong
    val snapshotId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.SNAPSHOT)
    authorizationManager.canViewSystemsByCommunityId(request, communityId, snapshotId).flatMap { _ =>
      val organisationIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.ORG_IDS)
      systemManager.searchSystems(Some(List(communityId)), organisationIds, snapshotId).map { systems =>
        val json = JsonUtil.jsSystems(systems).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getSystemParameterValues(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemsById(request, Some(List(systemId))).flatMap { _ =>
      val onlySimple = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.SIMPLE)
      systemManager.getSystemParameterValues(systemId, onlySimple, language = Some(i18nManager.resolveLanguage(request))).map { values =>
        val json: String = JsonUtil.jsSystemParametersWithValues(values, includeValues = true).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def checkSystemParameterValues(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemsById(request, Some(List(systemId))).flatMap { _ =>
      systemManager.getSystemParameterValues(systemId, language = Some(i18nManager.resolveLanguage(request))).map { values =>
        val valuesWithValidPrerequisites = PrerequisiteUtil.withValidPrerequisites(values)
        val json: String = JsonUtil.jsSystemParametersWithValues(valuesWithValidPrerequisites, includeValues = false).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def downloadSystemParameterFile(systemId: Long, parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystemsById(request, Some(List(systemId))).map { _ =>
      val file = repositoryUtils.getSystemPropertyFile(parameterId, systemId)
      if (file.exists()) {
        Ok.sendFile(
          content = file,
          inline = false
        )
      } else {
        ResponseConstructor.constructNotFoundResponse(ErrorCodes.INVALID_PARAM, I18nMessage("error.common.propertyNotFound"))
      }
    }
  }

  def updateSystemApiKey(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateSystemApiKey(request, systemId).flatMap { _ =>
      systemManager.updateSystemApiKey(systemId).map { newApiKey =>
        ResponseConstructor.constructStringResponse(newApiKey)
      }
    }
  }

  def ownSystemHasTests(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, systemId).flatMap { _ =>
      testResultManager.testSessionsExistForSystem(systemId).map { hasTests =>
        ResponseConstructor.constructJsonResponse(Json.obj("hasTests" -> hasTests).toString())
      }
    }
  }

}