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
import controllers.CommunityService.SelfRegistrationInfo
import controllers.util.ParameterExtractor.{optionalLongBodyParameter, requiredBodyParameter}
import controllers.util.{AuthorizedAction, ParameterExtractor, ParameterNames, ResponseConstructor}
import exceptions.ErrorCodes
import managers.{AuthenticationManager, AuthorizationManager, CommunityManager, DataTranslationManager, I18nManager, OrganizationManager, ServerEventManager, TestFlagManager, UserJobManager}
import models.Enums.{SelfRegistrationRestriction, SelfRegistrationType, UserJobType}
import models._
import org.apache.commons.io.FileUtils
import org.apache.commons.lang3.StringUtils
import org.slf4j.{Logger, LoggerFactory}
import play.api.libs.json.{JsNull, JsObject, JsString}
import play.api.mvc._
import utils.{CryptoUtil, EmailUtil, HtmlUtil, JsonUtil}

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

object CommunityService {

  object SelfRegistrationInfo {

    def create(): SelfRegistrationInfo = {
      SelfRegistrationInfo(None, None, None, None, None)
    }

  }

  case class SelfRegistrationInfo(failure: Option[Result], community: Option[Communities], actualUserInfo: Option[ActualUserInfo], organisationAdmin: Option[Users], organisation: Option[Organizations]) {

    def withFailure(result: Result): SelfRegistrationInfo = {
      this.copy(failure = Some(result))
    }

    def withFailure(result: Result, community: Communities): SelfRegistrationInfo = {
      this.copy(failure = Some(result), community = Some(community))
    }

    def withUser(actualUserInfo: Option[ActualUserInfo], organisationAdmin: Users): SelfRegistrationInfo = {
      this.copy(actualUserInfo = actualUserInfo, organisationAdmin = Some(organisationAdmin))
    }

    def withOrganisation(organisation: Organizations, community: Communities): SelfRegistrationInfo = {
      this.copy(organisation = Some(organisation), community = Some(community))
    }

  }

}

class CommunityService @Inject() (authorizedAction: AuthorizedAction,
                                  cc: ControllerComponents,
                                  communityManager: CommunityManager,
                                  organisationManager: OrganizationManager,
                                  testFlagManager: TestFlagManager,
                                  authorizationManager: AuthorizationManager,
                                  authenticationManager: AuthenticationManager,
                                  serverEventManager: ServerEventManager,
                                  dataTranslationManager: DataTranslationManager,
                                  userJobManager: UserJobManager,
                                  i18nManager: I18nManager)
                                 (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[CommunityService])

  def getCommunityTags(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      communityManager.getCommunityTags(communityId).map { result =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsTags(result).toString())
      }
    }
  }

  /**
    * Gets all communities with given ids or all if none specified
    */
  def getCommunities(): Action[AnyContent] = authorizedAction.async { request =>
    val communityIds = ParameterExtractor.extractLongIdsQueryParameter(request)
    authorizationManager.canViewCommunities(request, communityIds).flatMap { _ =>
      val skipDefault = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.SKIP_DEFAULT)
      val language = i18nManager.resolveLanguageIfRequested(request, ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.TRANSLATE))
      communityManager.getCommunities(communityIds, skipDefault.isDefined && skipDefault.get, language).map { communities =>
        val json = JsonUtil.jsCommunities(communities).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def getUserCommunities(): Action[AnyContent] = authorizedAction.async { request =>
    val communityIds = ParameterExtractor.extractLongIdsQueryParameter(request)
    authorizationManager.canViewCommunities(request, communityIds).flatMap { _ =>
      communityManager.getCommunities(communityIds, skipDefault = true).map { communities =>
        val json = JsonUtil.jsCommunities(communities).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
    * Creates new community
    */
  def createCommunity(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateCommunity(request).flatMap { _ =>
      val community = ParameterExtractor.extractCommunityInfo(request)
      val userPreferences = ParameterExtractor.extractUserPreferenceDefaults(request)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityCommunity, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          communityManager.createCommunity(community, userPreferences, translations).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  /**
    * Gets the community with specified id
    */
  def getCommunityById(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewCommunityFull(request, communityId).flatMap { _ =>
      val withDefaultOrganisation = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.COMMUNITY_SELFREG_DEFAULT_ORGANISATION).getOrElse(false)
      val withDefaultUserPreferences = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.PREFERENCES).getOrElse(false)
      (for {
        community <- communityManager.getCommunityById(communityId, withDefaultOrganisation, withDefaultUserPreferences)
        translations <- dataTranslationManager.getAll(DataTranslationManager.EntityCommunity, communityId.toString)
      } yield {
        // The label of the latest conformance status is edited with the snapshots.
        val json: String = JsonUtil.serializeCommunity(community, None, includeAdminInfo = true)
          .+("translations" -> JsonUtil.jsDataTranslations(translations.view.filterKeys(field => field != DataTranslationManager.FieldLatestStatusLabel && field != DataTranslationManager.FieldOrganisationPropertyDocumentation && field != DataTranslationManager.FieldSystemPropertyDocumentation).toMap)).toString()
        ResponseConstructor.constructJsonResponse(json)
      })
    }
  }

  /**
    * Updates community
    */
  def updateCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateCommunity(request, communityId).flatMap { _ =>
      val shortName = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_SNAME)
      val fullName = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_FNAME)
      val email = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMUNITY_EMAIL)
      val description = ParameterExtractor.optionalBodyParameter(request, ParameterNames.DESCRIPTION)
      val allowCertificateDownload = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ALLOW_CERTIFICATE_DOWNLOAD).toBoolean
      val allowCertificateDownloadAnyStatus = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.ALLOW_CERTIFICATE_DOWNLOAD_ANY_STATUS).getOrElse(false)
      val allowStatementManagement = requiredBodyParameter(request, ParameterNames.ALLOW_STATEMENT_MANAGEMENT).toBoolean
      val allowSystemManagement = requiredBodyParameter(request, ParameterNames.ALLOW_SYSTEM_MANAGEMENT).toBoolean
      val allowPostTestOrganisationUpdate = requiredBodyParameter(request, ParameterNames.ALLOW_POST_TEST_ORG_UPDATE).toBoolean
      val allowPostTestSystemUpdate = requiredBodyParameter(request, ParameterNames.ALLOW_POST_TEST_SYS_UPDATE).toBoolean
      val allowPostTestStatementUpdate = requiredBodyParameter(request, ParameterNames.ALLOW_POST_TEST_STM_UPDATE).toBoolean
      var allowAutomationApi: Option[Boolean] = None
      if (Configurations.AUTOMATION_API_ENABLED) {
        allowAutomationApi = Some(requiredBodyParameter(request, ParameterNames.ALLOW_AUTOMATION_API).toBoolean)
      }
      val allowCommunityView = requiredBodyParameter(request, ParameterNames.ALLOW_COMMUNITY_VIEW).toBoolean
      val allowUserManagement = requiredBodyParameter(request, ParameterNames.ALLOW_USER_MANAGEMENT).toBoolean
      val allowXmlReports = requiredBodyParameter(request, ParameterNames.ALLOW_XML_REPORTS).toBoolean
      val allowObsoleteSessionDeletion = requiredBodyParameter(request, ParameterNames.ALLOW_OBSOLETE_SESSION_DELETION).toBoolean
      val allowAdminSenderNames = requiredBodyParameter(request, ParameterNames.ALLOW_ADMIN_SENDER_NAMES).toBoolean
      val allowOrganisationSenderNames = requiredBodyParameter(request, ParameterNames.ALLOW_ORGANISATION_SENDER_NAMES).toBoolean
      val allowInternalMessages = requiredBodyParameter(request, ParameterNames.ALLOW_INTERNAL_MESSAGES).toBoolean
      val allowSessionComments = requiredBodyParameter(request, ParameterNames.ALLOW_SESSION_COMMENTS).toBoolean
      val allowOrganisationMessages = requiredBodyParameter(request, ParameterNames.ALLOW_ORGANISATION_MESSAGES).toBoolean
      val interactionNotification = requiredBodyParameter(request, ParameterNames.COMMUNITY_INTERACTION_NOTIFICATION).toBoolean
      var selfRegType: Short = SelfRegistrationType.NotSupported.id.toShort
      var selfRegRestriction: Short = SelfRegistrationRestriction.NoRestriction.id.toShort
      var selfRegToken: Option[String] = None
      var selfRegTokenHelpText: Option[String] = None
      var selfRegNotification: Boolean = false
      var selfRegForceTemplateSelection: Boolean = false
      var selfRegForceRequiredProperties: Boolean = false
      var selfRegAllowOrganisationTokens: Boolean = false
      var selfRegAllowOrganisationTokenManagement: Boolean = false
      var selfRegForceOrganisationTokenInput: Boolean = false
      var selfRegDefaultOrganisation: Option[Long] = None
      var selfRegJoinExisting: Boolean = false
      var selfRegJoinJoinAsAdmin: Boolean = true
      if (Configurations.REGISTRATION_ENABLED) {
        selfRegType = ParameterExtractor.requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_TYPE).toShort
        if (!ParameterExtractor.validCommunitySelfRegType(selfRegType)) {
          throw new IllegalArgumentException("Unsupported value [" + selfRegType + "] for self-registration type")
        }
        selfRegToken = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_TOKEN)
        selfRegTokenHelpText = ParameterExtractor.optionalBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_TOKEN_HELP_TEXT)
        if (selfRegTokenHelpText.isDefined) {
          selfRegTokenHelpText = Some(HtmlUtil.sanitizeEditorContent(selfRegTokenHelpText.get))
        }
        if (selfRegType == SelfRegistrationType.Token.id.toShort || selfRegType == SelfRegistrationType.PublicListingWithToken.id.toShort) {
          if (selfRegToken.isEmpty || StringUtils.isBlank(selfRegToken.get)) {
            throw new IllegalArgumentException("Missing self-registration token")
          }
        } else {
          selfRegToken = None
        }
        if (selfRegType != SelfRegistrationType.NotSupported.id.toShort) {
          selfRegForceTemplateSelection = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_FORCE_TEMPLATE).toBoolean
          selfRegForceRequiredProperties = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_FORCE_PROPERTIES).toBoolean
          selfRegAllowOrganisationTokens = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_ALLOW_ORGANISATION_TOKENS).toBoolean
          selfRegDefaultOrganisation = optionalLongBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_DEFAULT_ORGANISATION)
          if (selfRegAllowOrganisationTokens) {
            selfRegAllowOrganisationTokenManagement = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_ALLOW_ORGANISATION_TOKEN_MANAGEMENT).toBoolean
            selfRegForceOrganisationTokenInput = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_FORCE_ORGANISATION_TOKEN_INPUT).toBoolean
          }
          if (Configurations.EMAIL_ENABLED) {
            selfRegNotification = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_NOTIFICATION).toBoolean
          }
          if (Configurations.AUTHENTICATION_SSO_ENABLED) {
            selfRegRestriction = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_RESTRICTION).toShort
          }
          selfRegJoinExisting = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_JOIN_EXISTING).toBoolean
          selfRegJoinJoinAsAdmin = requiredBodyParameter(request, ParameterNames.COMMUNITY_SELFREG_JOIN_AS_ADMIN).toBoolean
        }
      }
      val domainId: Option[Long] = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.DOMAIN_ID)
      val forceUserPreferences = ParameterExtractor.optionalBooleanBodyParameter(request, ParameterNames.FORCE_PREFERENCES).getOrElse(false)
      val tags = ParameterExtractor.optionalBodyParameter(request, ParameterNames.TAGS)
      val languages = ParameterExtractor.extractCommunityLanguages(request)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityCommunity, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          communityManager.updateCommunity(
            communityId, shortName, fullName, email, selfRegType, selfRegToken, selfRegTokenHelpText, selfRegNotification,
            interactionNotification, description, selfRegRestriction, selfRegForceTemplateSelection, selfRegForceRequiredProperties, selfRegAllowOrganisationTokens,
            selfRegAllowOrganisationTokenManagement, selfRegForceOrganisationTokenInput, selfRegJoinExisting, selfRegJoinJoinAsAdmin,
            allowCertificateDownload, allowCertificateDownloadAnyStatus, allowStatementManagement, allowSystemManagement,
            allowPostTestOrganisationUpdate, allowPostTestSystemUpdate, allowPostTestStatementUpdate, allowAutomationApi, allowCommunityView, allowUserManagement, allowXmlReports, allowObsoleteSessionDeletion,
            allowAdminSenderNames, allowOrganisationSenderNames, allowInternalMessages, allowSessionComments,
            domainId, selfRegDefaultOrganisation, Some(ParameterExtractor.extractUserPreferenceDefaults(request)), forceUserPreferences, tags, languages,
            allowOrganisationMessages, translations
          ).map { changes =>
            serverEventManager.publishCommunityUpdate(communityId, changes)
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  /**
    * Deletes the community with specified id
    */
  def deleteCommunity(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canDeleteCommunity(request, communityId).flatMap { _ =>
      // Executed as a background job (see UserJobManager).
      userJobManager.submit(ParameterExtractor.extractUserId(request), UserJobType.AdminAction) { _ =>
        communityManager.deleteCommunity(communityId).map(_ => UserJobManager.EmptyResult)
      }.map(ResponseConstructor.constructJobResponse)
    }
  }

  def selfRegister(): Action[AnyContent] = authorizedAction.async { request =>
    val task = for {
      paramMap <- Future.successful(ParameterExtractor.paramMap(request))
      communityId <- Future.successful(ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.COMMUNITY_ID).toLong)
      selfRegToken <- Future.successful(ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.COMMUNITY_SELFREG_TOKEN))
      organisationToken <- Future.successful(ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.VENDOR_TOKEN))
      joinDefaultOrganisation <- Future.successful(ParameterExtractor.optionalBooleanBodyParameter(paramMap, ParameterNames.COMMUNITY_SELFREG_DEFAULT_ORGANISATION).getOrElse(false))
      organisation <- {
        if (organisationToken.isDefined || joinDefaultOrganisation) {
          Future.successful(None)
        } else {
          Future.successful(Some(ParameterExtractor.extractOrganizationInfo(paramMap)))
        }
      }
      templateId  <- Future.successful(ParameterExtractor.optionalLongBodyParameter(paramMap, ParameterNames.TEMPLATE_ID))
      info <- {
        if (Configurations.AUTHENTICATION_SSO_ENABLED) {
          authorizationManager.getPrincipal(request).map { actualUserInfo =>
            val organisationAdmin = ParameterExtractor.extractAdminInfo(paramMap, Some(actualUserInfo.email), None)
            SelfRegistrationInfo.create().withUser(Some(actualUserInfo), organisationAdmin)
          }
        } else {
          val organisationAdmin = ParameterExtractor.extractAdminInfo(paramMap, None, Some(false))
          if (CryptoUtil.isAcceptedPassword(organisationAdmin.password)) {
            Future.successful {
              SelfRegistrationInfo.create().withUser(None, organisationAdmin)
            }
          } else {
            Future.successful {
              SelfRegistrationInfo.create().withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_CREDENTIALS, I18nMessage("error.selfReg.passwordComplexity"), Some("new")))
            }
          }
        }
      }
      info <- {
        if (info.failure.isEmpty) {
          authorizationManager.canSelfRegister(request, communityId, selfRegToken, templateId).flatMap { _ =>
            communityManager.getById(communityId).flatMap { community =>
              if (community.isDefined) {
                // Check that the token (if required) matches
                if (community.get.selfRegType == SelfRegistrationType.PublicListingWithToken.id.toShort
                  && selfRegToken.isDefined && community.get.selfRegToken.isDefined
                  && community.get.selfRegToken.get != selfRegToken.get) {
                  Future.successful {
                    info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INCORRECT_SELFREG_TOKEN, I18nMessage("error.selfReg.incorrectToken"), Some("token")), community.get)
                  }
                } else {
                  // Check the target organisation details
                  if (community.get.selfRegJoinExisting && organisationToken.isEmpty && !joinDefaultOrganisation) {
                    Future.successful {
                      info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, I18nMessage("error.selfReg.mustJoinExistingOrganisation"), Some("community")), community.get)
                    }
                  } else {
                    if (organisationToken.isDefined) {
                      if (community.get.selfRegAllowOrganisationTokens) {
                        // Check to see that the provided organisation token is valid and retrieve the referenced organisation.
                        organisationManager.getBySelfRegistrationToken(communityId, organisationToken.get).flatMap { targetOrganisation =>
                          if (targetOrganisation.isEmpty) {
                            Future.successful {
                              info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, I18nMessage("error.selfReg.incorrectToken"), Some("orgToken")), community.get)
                            }
                          } else {
                            Future.successful {
                              info.withOrganisation(targetOrganisation.get, community.get)
                            }
                          }
                        }
                      } else {
                        Future.successful {
                          info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, I18nMessage("error.selfReg.tokensNotAllowed"), Some("orgToken")), community.get)
                        }
                      }
                    } else if (joinDefaultOrganisation) {
                      // Join the community default organisation
                      organisationManager.getSelfRegistrationCommunityDefaultOrganisation(communityId).flatMap { defaultOrganisation =>
                        if (defaultOrganisation.isEmpty) {
                          Future.successful {
                            info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, I18nMessage("error.selfReg.noDefaultOrganisation"), Some("community")), community.get)
                          }
                        } else {
                          Future.successful {
                            info.withOrganisation(defaultOrganisation.get, community.get)
                          }
                        }
                      }
                    } else {
                      if (organisation.isEmpty) {
                        Future.successful {
                          info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, I18nMessage("error.selfReg.organisationDetailsRequired"), Some("orgToken")), community.get)
                        }
                      } else {
                        // Check that a template was selected (if mandatory)
                        if (community.get.selfRegForceTemplateSelection && templateId.isEmpty) {
                          Future.successful {
                            info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.MISSING_PARAMS, I18nMessage("error.selfReg.templateRequired"), Some("template")), community.get)
                          }
                        } else {
                          if (Configurations.AUTHENTICATION_SSO_ENABLED) {
                            // Check to see whether self-registration restrictions are in force (only if SSO)
                            if (community.get.selfRegRestriction == SelfRegistrationRestriction.UserEmail.id.toShort) {
                              communityManager.existsOrganisationWithSameUserEmail(community.get.id, info.actualUserInfo.get.email).map { exists =>
                                if (exists) {
                                  info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.SELF_REG_RESTRICTION_USER_EMAIL, I18nMessage("error.selfReg.alreadyRegisteredInCommunity"), Some("community")), community.get)
                                } else {
                                  info.withOrganisation(organisation.get, community.get)
                                }
                              }
                            } else if (community.get.selfRegRestriction == SelfRegistrationRestriction.UserEmailDomain.id.toShort) {
                              communityManager.existsOrganisationWithSameUserEmailDomain(community.get.id, info.actualUserInfo.get.email).map { exists =>
                                if (exists) {
                                  info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.SELF_REG_RESTRICTION_USER_EMAIL_DOMAIN, I18nMessage("error.selfReg.organisationAlreadyRegisteredInCommunity"), Some("community")), community.get)
                                } else {
                                  info.withOrganisation(organisation.get, community.get)
                                }
                              }
                            } else {
                              Future.successful {
                                info.withOrganisation(organisation.get, community.get)
                              }
                            }
                          } else {
                            Future.successful {
                              info.withOrganisation(organisation.get, community.get)
                            }
                          }
                        }
                      }
                    }
                  }
                }
              } else {
                Future.successful(info)
              }
            }
          }
        } else {
          Future.successful(info)
        }
      }
      // Check to see that the user account can be created.
      info <- {
        if (info.failure.isEmpty) {
          if (Configurations.AUTHENTICATION_SSO_ENABLED) {
            if (info.organisation.get.id == 0L) {
              // We can always link an SSO user account with a newly created organisation.
              Future.successful(info)
            } else {
              // Link to existing organisation.
              organisationManager.ssoUserExistsInOrganisation(info.actualUserInfo.get.email, info.organisation.get.id).map { exists =>
                if (exists) {
                  var errorTip = "community"
                  var message = I18nMessage("error.selfReg.accountAlreadyRegisteredInDefaultOrganisation")
                  if (organisationToken.isDefined) {
                    errorTip = "orgToken"
                    message = I18nMessage("error.selfReg.accountAlreadyRegisteredInOrganisation")
                  }
                  info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_SELFREG_DATA, message, Some(errorTip)), info.community.get)
                } else {
                  info
                }
              }
            }
          } else {
            // Check that the username is available.
            authenticationManager.checkEmailAvailability(info.organisationAdmin.get.email, None, None, None).map { available =>
              if (!available) {
                info.withFailure(ResponseConstructor.constructErrorResponse(ErrorCodes.EMAIL_EXISTS, I18nMessage("error.selfReg.usernameAlreadyDefined"), Some("adminEmail")), info.community.get)
              } else {
                info
              }
            }
          }
        } else {
          Future.successful(info)
        }
      }
      result <- {
        if (info.failure.isEmpty) {
          val customPropertyValues = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
          val customPropertyFiles = ParameterExtractor.extractFiles(request).map {
            case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
          }
          if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(customPropertyFiles.map(entry => entry._2.file))) {
            Future.successful {
              ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
            }
          } else {
            var userAccount = info.organisationAdmin.get
            if (!info.community.get.selfRegJoinAsAdmin) {
              userAccount = userAccount.copy(role = Enums.UserRole.VendorUser.id.toShort)
            }
            communityManager.selfRegister(info.organisation.get, userAccount, templateId, info.actualUserInfo, customPropertyValues, Some(customPropertyFiles), info.community.get.selfRegForceRequiredProperties).flatMap { userId =>
              // Self registration successful - notify support email if configured to do so.
              if (Configurations.EMAIL_ENABLED && info.community.get.selfRegNotification) {
                notifyForSelfRegistration(info.community.get, info.organisation.get)
              }
              if (Configurations.AUTHENTICATION_SSO_ENABLED) {
                authorizationManager.getAccountInfo(request).map { accountInfo =>
                  val json: String = JsonUtil.jsActualUserInfo(accountInfo).toString
                  ResponseConstructor.constructJsonResponse(json)
                }
              } else {
                Future.successful {
                  ResponseConstructor.constructJsonResponse(JsonUtil.jsId(userId).toString)
                }
              }
            }
          }
        } else {
          Future.successful(info.failure.get)
        }
      }
    } yield result
    task.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  private def notifyForSelfRegistration(community: Communities, organisation: Organizations): Future[Unit] = {
    if (Configurations.EMAIL_ENABLED && community.selfRegNotification && community.supportEmail.isDefined) {
      Future {
        val language = i18nManager.defaultLanguage()
        val subject = i18nManager.internal(language, "email.selfRegistration.subject")
        var content = "<h2>%s</h2>".formatted(i18nManager.internal(language, "email.selfRegistration.title"))
        // User information not included to avoid data privacy statements
        if (organisation.id == 0L) {
          // New organisation
          content += i18nManager.internal(language, "email.selfRegistration.newOrganisation") + "<br/>"
        } else {
          // Existing organisation
          content += i18nManager.internal(language, "email.selfRegistration.newUser") + "<br/>"
        }
        content += "<br/><b>%s</b> %s<br/><b>%s</b> %s<br/><br/>%s".formatted(
          i18nManager.internal(language, "email.common.organisation"), organisation.fullname,
          i18nManager.internal(language, "email.common.community"), community.fullname,
          i18nManager.internal(language, "email.selfRegistration.connect", Map("link" -> Configurations.TESTBED_HOME_LINK))
        )
        try {
          EmailUtil.sendEmail(Array[String](community.supportEmail.get), null, subject, content, null)
        } catch {
          case e:Exception =>
            logger.error("Error while sending self registration notification for community ["+community.id+"]", e)
        }
      }
    } else {
      Future.successful(())
    }
  }

  def getSelfRegistrationOptions(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewSelfRegistrationOptions(request).flatMap { _ =>
      communityManager.getSelfRegistrationOptions(Some(i18nManager.resolveLanguage(request))).map { options =>
        val json: String = JsonUtil.jsSelfRegOptions(options).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
    * Returns the community of the authenticated user
    */
  def getUserCommunity: Action[AnyContent] = authorizedAction.async { request =>
    val userId = ParameterExtractor.extractUserId(request)
    authorizationManager.canViewOwnCommunity(request).flatMap { _ =>
      communityManager.getCommunityInfoForLogin(userId).map { communityInfo =>
        val json: String = JsonUtil.jsCommunityInfoForLogin(communityInfo).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
    * All communities' test flags for the Test Bed administrator's login cache (the session dashboard has
    * no single "community in scope" to lazily key a per-community fetch off). Returns an empty result if
    * the total flag count exceeds the configured safety cap - the client then falls back to fetching a
    * specific community's flags on demand once one is in scope.
    */
  def getAllCommunityTestFlags: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllCommunityTestFlags(request).flatMap { _ =>
      testFlagManager.getAllTestFlagsForAdminLogin.map { allFlags =>
        // No flags are returned if their number exceeds the cap (see TestFlagManager).
        val json: String = JsonUtil.jsAllCommunityTestFlagsForAdminLogin(allFlags.map(_.flagsByCommunity).getOrElse(Map.empty), allFlags.map(_.translations).getOrElse(Map.empty)).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  def orderOrganisationParameters(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val orderedIds = ParameterExtractor.extractLongIdsBodyParameter(request)
      communityManager.orderOrganisationParameters(communityId, orderedIds.getOrElse(List[Long]())).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def orderSystemParameters(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val orderedIds = ParameterExtractor.extractLongIdsBodyParameter(request)
      communityManager.orderSystemParameters(communityId, orderedIds.getOrElse(List[Long]())).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def createOrganisationParameter(): Action[AnyContent] = authorizedAction.async { request =>
    val parameter = ParameterExtractor.extractOrganisationParameter(request)
    authorizationManager.canManageCommunity(request, parameter.community).flatMap { _ =>
      communityManager.checkOrganisationParameterExists(parameter, isUpdate = false).flatMap { exists =>
        if (exists) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.property.nameAndKeyUnique"))
          }
        } else {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntityOrganisationParameter, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              communityManager.createOrganisationParameter(parameter, translations).map { id =>
                ResponseConstructor.constructJsonResponse(JsonUtil.jsId(id).toString)
              }
          }
        }
      }
    }
  }

  def createSystemParameter(): Action[AnyContent] = authorizedAction.async { request =>
    val parameter = ParameterExtractor.extractSystemParameter(request)
    authorizationManager.canManageCommunity(request, parameter.community).flatMap { _ =>
      communityManager.checkSystemParameterExists(parameter, isUpdate = false).flatMap { exists =>
        if (exists) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.property.nameAndKeyUnique"))
          }
        } else {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntitySystemParameter, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              communityManager.createSystemParameter(parameter, translations).map { id =>
                ResponseConstructor.constructJsonResponse(JsonUtil.jsId(id).toString)
              }
          }
        }
      }
    }
  }

  def deleteOrganisationParameter(parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageOrganisationParameter(request, parameterId).flatMap { _ =>
      communityManager.deleteOrganisationParameterWrapper(parameterId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def deleteSystemParameter(parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageSystemParameter(request, parameterId).flatMap { _ =>
      communityManager.deleteSystemParameterWrapper(parameterId).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updateOrganisationParameter(parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val parameter = ParameterExtractor.extractOrganisationParameter(request)
    authorizationManager.canManageCommunity(request, parameter.community).flatMap { _ =>
      communityManager.checkOrganisationParameterExists(parameter, isUpdate = true).flatMap { exists =>
        if (exists) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.property.nameAndKeyUnique"))
          }
        } else {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntityOrganisationParameter, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              communityManager.updateOrganisationParameter(parameter, translations).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
          }
        }
      }
    }
  }

  def updateSystemParameter(parameterId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val parameter = ParameterExtractor.extractSystemParameter(request)
    authorizationManager.canManageCommunity(request, parameter.community).flatMap { _ =>
      communityManager.checkSystemParameterExists(parameter, isUpdate = true).flatMap { exists =>
        if (exists) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.NAME_EXISTS, I18nMessage("error.property.nameAndKeyUnique"))
          }
        } else {
          ParameterExtractor.extractTranslations(DataTranslationManager.EntitySystemParameter, ParameterExtractor.optionalBodyParameter(request, ParameterNames.TRANSLATIONS)) match {
            case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
            case Right(translations) =>
              communityManager.updateSystemParameter(parameter, translations).map { _ =>
                ResponseConstructor.constructEmptyResponse
              }
          }
        }
      }
    }
  }

  def getOrganisationParameters(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val onlyPublic = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.PUBLIC).getOrElse(false)
    for {
      _ <- {
        if (onlyPublic) {
          authorizationManager.canViewCommunityBasic(request, communityId)
        } else {
          authorizationManager.canManageCommunity(request, communityId)
        }
      }
      result <- {
        val forFiltering = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.FILTERING)
        if (!onlyPublic && ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.EDIT).getOrElse(false)) {
          // For editing: as recorded, with the translations.
          communityManager.getOrganisationParametersForEditing(communityId, forFiltering).map { case (parameters, translations) =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsOrganisationParameters(parameters, Some(translations)).toString)
          }
        } else if (onlyPublic) {
          communityManager.getOrganisationParametersTranslated(communityId, forFiltering, onlyPublic, i18nManager.resolveLanguage(request)).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsOrganisationParameters(parameters).toString)
          }
        } else if (ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.TRANSLATE).getOrElse(false)) {
          // All definitions presented in the requested language (e.g. to preview the form).
          communityManager.getOrganisationParametersTranslated(communityId, forFiltering, onlyPublic, i18nManager.resolveReportLanguage(ParameterExtractor.optionalQueryParameter(request, ParameterNames.LOCALE))).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsOrganisationParameters(parameters).toString)
          }
        } else {
          communityManager.getOrganisationParameters(communityId, forFiltering, onlyPublic).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsOrganisationParameters(parameters).toString)
          }
        }
      }
    } yield result
  }

  def getSystemParameters(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    val onlyPublic = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.PUBLIC).getOrElse(false)
    for {
      _ <- {
        if (onlyPublic) {
          authorizationManager.canViewCommunityBasic(request, communityId)
        } else {
          authorizationManager.canManageCommunity(request, communityId)
        }
      }
      result <- {
        val forFiltering = ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.FILTERING)
        if (!onlyPublic && ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.EDIT).getOrElse(false)) {
          // For editing: as recorded, with the translations.
          communityManager.getSystemParametersForEditing(communityId, forFiltering).map { case (parameters, translations) =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemParameters(parameters, Some(translations)).toString)
          }
        } else if (onlyPublic) {
          communityManager.getSystemParametersTranslated(communityId, forFiltering, onlyPublic, i18nManager.resolveLanguage(request)).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemParameters(parameters).toString)
          }
        } else if (ParameterExtractor.optionalBooleanQueryParameter(request, ParameterNames.TRANSLATE).getOrElse(false)) {
          // All definitions presented in the requested language (e.g. to preview the form).
          communityManager.getSystemParametersTranslated(communityId, forFiltering, onlyPublic, i18nManager.resolveReportLanguage(ParameterExtractor.optionalQueryParameter(request, ParameterNames.LOCALE))).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemParameters(parameters).toString)
          }
        } else {
          communityManager.getSystemParameters(communityId, forFiltering, onlyPublic).map { parameters =>
            ResponseConstructor.constructJsonResponse(JsonUtil.jsSystemParameters(parameters).toString)
          }
        }
      }
    } yield result
  }

  def getPropertyDocumentation(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewCommunityBasic(request, communityId).flatMap { _ =>
      val propertyType = ParameterExtractor.optionalQueryParameter(request, ParameterNames.TYPE)
      communityManager.getPropertyDocumentationForLanguage(communityId, propertyType, i18nManager.resolveLanguage(request)).map { case (organisationDoc, systemDoc) =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsPropertyDocumentation(organisationDoc, systemDoc).toString)
      }
    }
  }

  /**
   * The documentation of the organisation or system properties of a community, for editing: as recorded (not
   * translated) with its translations.
   */
  def getPropertyDocumentationForEdit(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val organisation = ParameterExtractor.requiredQueryParameter(request, ParameterNames.TYPE) == "organisation"
      communityManager.getPropertyDocumentationForEdit(communityId, organisation).map { case (documentation, translations) =>
        val json = JsObject(Seq(
          "documentation" -> documentation.map(JsString.apply).getOrElse(JsNull),
          "translations" -> JsonUtil.jsDataTranslations(translations)
        ))
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  def updatePropertyDocumentation(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val paramMap = ParameterExtractor.paramMap(request)
      val propertyType = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.TYPE)
      val documentation = ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.DOCUMENTATION).map(HtmlUtil.sanitizeMinimalEditorContent)
      ParameterExtractor.extractTranslations(DataTranslationManager.EntityCommunity, ParameterExtractor.optionalBodyParameter(paramMap, ParameterNames.TRANSLATIONS)) match {
        case Left(error) => Future.successful(ResponseConstructor.constructBadRequestResponse(ErrorCodes.INVALID_REQUEST, I18nMessage(error)))
        case Right(translations) =>
          val update = if (propertyType == "organisation") {
            communityManager.updateOrganisationPropertyDocumentation(communityId, documentation, translations)
          } else {
            communityManager.updateSystemPropertyDocumentation(communityId, documentation, translations)
          }
          update.map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
      }
    }
  }

  def getCommunityLabels(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewCommunityBasic(request, communityId).flatMap { _ =>
      communityManager.getCommunityLabels(communityId).map { labels =>
        ResponseConstructor.constructJsonResponse(JsonUtil.jsCommunityLabels(labels).toString)
      }
    }
  }

  def setCommunityLabels(communityId: Long): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canManageCommunity(request, communityId).flatMap { _ =>
      val labels = JsonUtil.parseJsCommunityLabels(communityId, requiredBodyParameter(request, ParameterNames.VALUES))
      communityManager.setCommunityLabels(communityId, labels).map { _ =>
        serverEventManager.publishCommunityLabels(communityId, labels)
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def getCommunityIdOfDomain: Action[AnyContent] = authorizedAction.async { request =>
    val domainId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.DOMAIN_ID).toLong
    authorizationManager.checkTestBedAdmin(request).flatMap { _ =>
      communityManager.getCommunityIdOfDomain(domainId).map { communityId =>
        if (communityId.isDefined) {
          ResponseConstructor.constructJsonResponse(JsonUtil.jsId(communityId.get).toString())
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getCommunityIdOfActor: Action[AnyContent] = authorizedAction.async { request =>
    val actorId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.ACTOR_ID).toLong
    authorizationManager.checkTestBedAdmin(request).flatMap { _ =>
      communityManager.getCommunityIdOfActor(actorId).map { communityId =>
        if (communityId.isDefined) {
          ResponseConstructor.constructJsonResponse(JsonUtil.jsId(communityId.get).toString())
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def getCommunityIdOfSnapshot: Action[AnyContent] = authorizedAction.async { request =>
    val snapshotId = ParameterExtractor.requiredQueryParameter(request, ParameterNames.SNAPSHOT).toLong
    authorizationManager.checkTestBedAdmin(request).flatMap { _ =>
      communityManager.getCommunityIdOfSnapshot(snapshotId).map { communityId =>
        if (communityId.isDefined) {
          ResponseConstructor.constructJsonResponse(JsonUtil.jsId(communityId.get).toString())
        } else {
          ResponseConstructor.constructEmptyResponse
        }
      }
    }
  }

  def searchCommunities(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewAllCommunities(request).flatMap { _ =>
      val filter = ParameterExtractor.optionalQueryParameter(request, ParameterNames.FILTER)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      communityManager.searchCommunities(page, limit, filter).map { result =>
        val json = JsonUtil.jsSearchResult(result, JsonUtil.jsCommunitiesLimited).toString()
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

}