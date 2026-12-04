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
import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, ResponseConstructor}
import exceptions.ErrorCodes
import managers.{AuthorizationManager, DataTranslationManager, I18nManager, MergeManager, OrganizationManager, TestResultManager, UserJobManager, UserManager}
import models.Enums.UserJobType
import models.I18nMessage
import models.prerequisites.PrerequisiteUtil
import org.apache.commons.io.FileUtils
import play.api.libs.json.Json
import play.api.mvc.{AbstractController, Action, AnyContent, ControllerComponents}
import utils.{JsonUtil, RepositoryUtils}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

/**
 * Created by VWYNGAET on 26/10/2016.
 */
class OrganizationService @Inject() (repositoryUtils: RepositoryUtils,
                                     authorizedAction: AuthorizedAction,
                                     cc: ControllerComponents,
                                     organizationManager: OrganizationManager,
                                     mergeManager: MergeManager,
                                     userManager: UserManager,
                                     authorizationManager: AuthorizationManager,
                                     dataTranslationManager: DataTranslationManager,
                                     i18nManager: I18nManager,
                                     testResultManager: TestResultManager,
                                     userJobManager: UserJobManager)
                                    (implicit ec: ExecutionContext) extends AbstractController(cc) {

  /**
   * Gets all organizations except the default organization for system administrators
   */
  def getOrganizations(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllOrganisations(request).flatMap { _ =>
      organizationManager.getOrganizations().map { list =>
        val json: String = JsonUtil.jsOrganizations(list).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the organization with specified id
   */
  def getOrganizationById(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisation(request, orgId).flatMap { _ =>
      (for {
        organization <- organizationManager.getOrganizationById(orgId)
        // Only templates have a translated text (the name of the template).
        translations <- if (organization.template) dataTranslationManager.getAll(DataTranslationManager.EntityOrganisationTemplate, orgId.toString) else Future.successful(Map.empty[String, Map[String, String]])
      } yield {
        var json = JsonUtil.jsOrganization(organization)
        if (translations.nonEmpty) json = json + ("translations" -> JsonUtil.jsDataTranslations(translations))
        ResponseConstructor.constructJsonResponse(json.toString)
      })
    }
  }

  def getOrganizationBySystemId(systemId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSystem(request, systemId).flatMap { _ =>
      organizationManager.getOrganizationBySystemId(systemId).map { organization =>
        val json: String = JsonUtil.jsOrganization(organization).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the organizations with specified community
   */
  def getOrganizationsByCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisationsByCommunity(request, communityId).flatMap { _ =>
      val includeAdmin = ParameterExtractor.optionalQueryParameter(request, ParameterNames.ADMIN).exists(_.toBoolean)
      val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
      organizationManager.getOrganizationsByCommunity(communityId, includeAdmin, snapshotId).map { list =>
        val json: String = JsonUtil.jsOrganizations(list).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def searchOrganizations(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllOrganisations(request).flatMap { _ =>
      val communityIds = ParameterExtractor.extractLongIdsBodyParameter(request, ParameterNames.COMMUNITY_IDS)
      organizationManager.searchOrganizations(communityIds).map { list =>
        val json: String = JsonUtil.jsOrganizations(list).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Gets the organizations with specified community
   */
  def searchOrganizationsByCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisationsByCommunity(request, communityId).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val sortOrder = ParameterExtractor.optionalQueryParameter(request, ParameterNames.SORT_ORDER)
      val sortColumn = ParameterExtractor.optionalQueryParameter(request, ParameterNames.SORT_COLUMN)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      var creationOrderSort: Option[String] = None
      val creationOrderSortParam = ParameterExtractor.optionalQueryParameter(request, ParameterNames.CREATION_ORDER_SORT).getOrElse("none")
      if (!creationOrderSortParam.equals("none")) {
        creationOrderSort = Some(creationOrderSortParam)
      }
      organizationManager.searchOrganizationsByCommunity(communityId, page, limit, filter, sortOrder, sortColumn, creationOrderSort).map { result =>
        val json: String = JsonUtil.jsSearchResult(result, JsonUtil.jsOrganizations).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Creates new organization
   */
  def createOrganization(): Action[AnyContent] = authorizedAction.async { request =>
    val paramMap = ParameterExtractor.paramMap(request)
    val organization = ParameterExtractor.extractOrganizationInfo(paramMap)
    val otherOrganisation = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.OTHER_ORGANISATION)
    authorizationManager.canCreateOrganisation(request, organization, otherOrganisation).flatMap { _ =>
      val copyOrganisationParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.ORGANISATION_PARAMETERS).getOrElse("false").toBoolean
      val copySystemParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.SYSTEM_PARAMETERS).getOrElse("false").toBoolean
      val copyStatementParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.STATEMENT_PARAMETERS).getOrElse("false").toBoolean

      val values = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
      val files = ParameterExtractor.extractFiles(request).map {
        case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
      }
      if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
        }
      } else {
        for {
          error <- {
            if (organization.template) {
              organizationManager.isTemplateNameUnique(organization.templateName.get, organization.community, None).map { isUnique =>
                if (isUnique) {
                  None
                } else {
                  Some(ResponseConstructor.constructErrorResponse(ErrorCodes.DUPLICATE_ORGANISATION_TEMPLATE, I18nMessage("error.organisation.templateNameInUse"), Some("template")))
                }
              }
            } else {
              Future.successful(None)
            }
          }
          result <- {
            if (error.isEmpty) {
              ParameterExtractor.extractTranslations(DataTranslationManager.EntityOrganisationTemplate, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
                case Left(translationError) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(translationError)))
                case Right(translations) =>
                  organizationManager.createOrganization(organization, otherOrganisation, values, Some(files), copyOrganisationParameters, copySystemParameters, copyStatementParameters, translations).map { _ =>
                    ResponseConstructor.constructEmptyResponse
                  }
              }
            } else {
              Future.successful(error.get)
            }
          }
        } yield result
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Updates organization
   */
  def updateOrganization(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOrganisation(request, orgId).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val shortName = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.VENDOR_SNAME)
      val fullName = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.VENDOR_FNAME)
      val landingPageId:Option[Long] = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.LANDING_PAGE_ID)
      val legalNoticeId:Option[Long] = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.LEGAL_NOTICE_ID)
      val errorTemplateId:Option[Long] = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.ERROR_TEMPLATE_ID)
      val otherOrganisation = ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.OTHER_ORGANISATION)
      val copyOrganisationParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.ORGANISATION_PARAMETERS).getOrElse("false").toBoolean
      val copySystemParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.SYSTEM_PARAMETERS).getOrElse("false").toBoolean
      val copyStatementParameters = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.STATEMENT_PARAMETERS).getOrElse("false").toBoolean
      val values = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
      val files = ParameterExtractor.extractFiles(request).map {
        case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
      }
      if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
        Future.successful {
          ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
        }
      } else {
        for {
          templateInfo <- {
            var template: Boolean = false
            var templateName: Option[String] = None
            if (Configurations.REGISTRATION_ENABLED) {
              template = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.TEMPLATE).toBoolean
              templateName = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TEMPLATE_NAME)
            }
            Future.successful((template, templateName))
          }
          error <- {
            if (templateInfo._1) {
              organizationManager.getById(orgId).flatMap { organisation =>
                organizationManager.isTemplateNameUnique(templateInfo._2.get, organisation.get.community, Some(orgId)).map { isUnique =>
                  if (isUnique) {
                    None
                  } else {
                    Some(ResponseConstructor.constructErrorResponse(ErrorCodes.DUPLICATE_ORGANISATION_TEMPLATE, I18nMessage("error.organisation.templateNameInUse"), Some("template")))
                  }
                }
              }
            } else {
              Future.successful(None)
            }
          }
          result <- {
            if (error.isEmpty) {
              ParameterExtractor.extractTranslations(DataTranslationManager.EntityOrganisationTemplate, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
                case Left(translationError) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(translationError)))
                case Right(translations) =>
                  organizationManager.updateOrganization(orgId, shortName, fullName, landingPageId, legalNoticeId, errorTemplateId, otherOrganisation, templateInfo._1, templateInfo._2, values, Some(files), copyOrganisationParameters, copySystemParameters, copyStatementParameters, translations).map { _ =>
                    ResponseConstructor.constructEmptyResponse
                  }
              }
            } else {
              Future.successful(error.get)
            }
          }
        } yield result
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Deletes organization by id
   */
  def deleteOrganization(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteOrganisation(request, orgId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        organizationManager.deleteOrganizationWrapper(orgId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  /**
   * Merges the organisation or its systems, or moves its systems to another organisation.
   */
  def mergeOrganisation(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val mergeRequest = JsonUtil.parseJsMergeRequest(ParameterExtractor.requiredBodyParameter(request, ParameterNames.CONFIG))
    authorizationManager.canMergeOrganisation(request, orgId, mergeRequest.target).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        mergeManager.process(orgId, mergeRequest).map { organisationId =>
          UserJobManager.JsonResult(Json.obj("id" -> organisationId).toString())
        }
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def getOwnOrganisationParameterValues(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOwnOrganisation(request).flatMap { _ =>
      userManager.getById(ParameterExtractor.extractUserId(request)).flatMap { user =>
        organizationManager.getOrganisationParameterValues(user.organization, language = Some(i18nManager.resolveLanguage(request))).map { values =>
          val json: String = JsonUtil.jsOrganisationParametersWithValues(values, includeValues = true).toString
          ResponseConstructor.constructJsonResponse(json)
        }
      }
    }
  }

  def getOrganisationParameterValues(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisation(request, orgId).flatMap { _ =>
      val onlySimple = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.SIMPLE)
      organizationManager.getOrganisationParameterValues(orgId, onlySimple, language = Some(i18nManager.resolveLanguage(request))).map { values =>
        val json: String = JsonUtil.jsOrganisationParametersWithValues(values, includeValues = true).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def checkOrganisationParameterValues(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisation(request, orgId).flatMap { _ =>
      organizationManager.getOrganisationParameterValues(orgId, language = Some(i18nManager.resolveLanguage(request))).map { values =>
        val valuesWithValidPrerequisites = PrerequisiteUtil.withValidPrerequisites(values)
        val json: String = JsonUtil.jsOrganisationParametersWithValues(valuesWithValidPrerequisites, includeValues = false).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def updateOrganisationParameterValues(orgId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val task = for {
      _ <- authorizationManager.canManageOrganisationBasic(request, orgId)
      result <- {
        val paramMap = ParameterExtractor.paramMap(request)
        val userId = ParameterExtractor.extractUserId(request)
        val values = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.VALUES, optional = false)
        val files = ParameterExtractor.extractFiles(request).map {
          case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
        }
        if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
          }
        } else {
          organizationManager.saveOrganisationParameterValuesWrapper(userId, orgId, values.get, files).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  def downloadOrganisationParameterFile(orgId: Long, parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOrganisation(request, orgId).map { _ =>
      val file = repositoryUtils.getOrganisationPropertyFile(parameterId, orgId)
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

  def ownOrganisationHasTests(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOwnOrganisation(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      testResultManager.testSessionsExistForUserOrganisation(userId).map { hasTests =>
        ResponseConstructor.constructJsonResponse(Json.obj("hasTests" -> hasTests).toString())
      }
    }
  }

  def updateOrganisationApiKey(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOrganisationApiKey(request, organisationId).flatMap { _ =>
      organizationManager.updateOrganisationApiKey(organisationId).map { newApiKey =>
        ResponseConstructor.constructStringResponse(newApiKey)
      }
    }
  }

  def deleteOrganisationApiKey(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOrganisationApiKey(request, organisationId).flatMap { _ =>
      organizationManager.deleteOrganisationApiKey(organisationId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def getAutomationKeysForOrganisation(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.optionalLongQueryParameter(request, ParameterNames.SNAPSHOT)
    for {
      _ <- {
        if (snapshotId.isEmpty) {
          authorizationManager.canViewOrganisationAutomationKeys(request, organisationId)
        } else {
          authorizationManager.canViewOrganisationAutomationKeysInSnapshot(request, organisationId, snapshotId.get)
        }
      }
      result <- organizationManager.getAutomationKeysForOrganisation(organisationId, snapshotId).map { apiKeyInfo =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsApiKeyInfo(apiKeyInfo).toString)
      }
    } yield result
  }

  def updateSelfRegistrationToken(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageOrganisationSelfRegistrationToken(request, organisationId).flatMap { _ =>
      organizationManager.updateSelfRegistrationToken(organisationId).map { newToken =>
        ResponseConstructor.constructStringResponse(newToken)
      }
    }
  }

  def deleteSelfRegistrationToken(organisationId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageOrganisationSelfRegistrationToken(request, organisationId).flatMap { _ =>
      organizationManager.deleteOrganisationApiKey(organisationId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

}