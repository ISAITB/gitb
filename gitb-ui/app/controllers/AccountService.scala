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
import exceptions.{ErrorCodes, InvalidRequestException}
import managers._
import models.Enums.UserRole
import models.I18nMessage
import org.apache.commons.io.FileUtils
import org.apache.tika.Tika
import org.slf4j.{Logger, LoggerFactory}
import play.api.mvc._
import utils.{CryptoUtil, HtmlUtil, JsonUtil}

import java.nio.file.Files
import javax.inject.Inject
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}


class AccountService @Inject() (authorizedAction: AuthorizedAction,
                                cc: ControllerComponents,
                                accountManager: AccountManager,
                                customContentManager: CustomContentManager,
                                organisationManager: OrganizationManager,
                                userPreferenceManager: UserPreferenceManager,
                                i18nManager: I18nManager,
                                authorizationManager: AuthorizationManager)
                               (implicit ec: ExecutionContext) extends AbstractController(cc) {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[AccountService])
  private final val tika = new Tika()

  /**
   * Gets the company profile for the authenticated user
   */
  def getVendorProfile(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOwnOrganisation(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      accountManager.getVendorProfile(userId, Some(i18nManager.resolveLanguage(request))).map { organization =>
        val json:String = JsonUtil.serializeOrganization(organization)
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Updates the company profile
   */
  def updateVendorProfile(): Action[AnyContent] = authorizedAction.async { request =>
    (for {
      landingPageIdToUse <- {
        val landingPageId = ParameterExtractor.optionalLongBodyParameter(request, ParameterNames.LANDING_PAGE_ID)
        val landingPageIdToUse = if (landingPageId.isDefined) {
          authorizationManager.canUpdateOwnOrganisationAndLandingPage(request, landingPageId).map { _ =>
            if (landingPageId.get == -1) {
              // Remove the currently set landing page.
              Some(None)
            } else {
              // Set the landing page.
              Some(landingPageId)
            }
          }
        } else {
          authorizationManager.canUpdateOwnOrganisation(request, ignoreExistingTests = false).map { _ =>
            // No update to the landing page.
            None
          }
        }
        landingPageIdToUse
      }
      result <- {
        val adminId = ParameterExtractor.extractUserId(request)
        val paramMap = ParameterExtractor.paramMap(request)

        val shortName = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.VENDOR_SNAME)
        val fullName = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.VENDOR_FNAME)
        val values = ParameterExtractor.extractOrganisationParameterValues(paramMap, ParameterNames.PROPERTIES, optional = true)
        val files = ParameterExtractor.extractFiles(request).map {
          case (key, value) => (key.substring(key.indexOf('_')+1).toLong, value)
        }
        if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(files.map(entry => entry._2.file))) {
          Future.successful {
            ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.virusScan.file"))
          }
        } else {
          organisationManager.updateOwnOrganization(adminId, shortName, fullName, values, Some(files), landingPageIdToUse).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        }
      }
    } yield result).andThen { _ =>
        if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }

  /**
   * Gets the all users for the vendor
   */
  def getVendorUsers(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOwnOrganisationUsers(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val page = ParameterExtractor.extractPageNumber(request)
      val limit = ParameterExtractor.extractPageLimit(request)
      accountManager.getVendorUsers(userId, page, limit).map { result =>
        val json: String = JsonUtil.jsSearchResult(result, JsonUtil.jsUsers).toString
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * The authenticated admin registers new user for the organization
   */
  def registerUser: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canCreateUserInOwnOrganisation(request).flatMap { _ =>
      val adminId = ParameterExtractor.extractUserId(request)
      val roleId = ParameterExtractor.requiredBodyParameter(request, ParameterNames.ROLE_ID).toShort
      val user = UserRole(roleId) match {
        case UserRole.VendorUser => ParameterExtractor.extractUserInfo(request)
        case UserRole.VendorAdmin => ParameterExtractor.extractAdminInfo(request)
        case _ => throw new IllegalArgumentException("Cannot create user with role " + roleId)
      }
      accountManager.registerUser(adminId, user).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  /**
   * Returns the user profile of the authenticated user
   */
  def getUserProfile: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      accountManager.getUserProfileWithPreferences(userId).map { user =>
        val json:String = JsonUtil.serializeUser(user, demoSession = Configurations.DEMOS_ENABLED && ParameterExtractor.isDemoSession(request))
        ResponseConstructor.constructJsonResponse(json)
      }
    }
  }

  /**
   * Updates the user profile of the authenticated user
   */
  def updateUserProfile(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val name = ParameterExtractor.optionalBodyParameter(request, ParameterNames.USER_NAME)
      val passwd = ParameterExtractor.optionalBodyParameter(request, ParameterNames.PASSWORD)
      val oldPasswd  = ParameterExtractor.optionalBodyParameter(request, ParameterNames.OLD_PASSWORD)
      val preferences = ParameterExtractor.extractUserPreferences(request)
      if (passwd.isDefined && !CryptoUtil.isAcceptedPassword(passwd.get)) {
        Future.successful {
          ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_CREDENTIALS, I18nMessage("error.account.passwordComplexity"), Some("new"))
        }
      } else {
        accountManager.updateUserProfile(userId, name, passwd, oldPasswd, Some(preferences)).map { _ =>
          ResponseConstructor.constructEmptyResponse
        }.recover {
          case _: InvalidRequestException => ResponseConstructor.constructErrorResponse(ErrorCodes.INVALID_CREDENTIALS, I18nMessage("error.account.incorrectPassword"), Some("current"))
        }
      }
    }
  }

  def updatePreferenceForMenuCollapsed(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val setting = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE).toBoolean
      userPreferenceManager.updatePreferenceForMenuCollapsed(userId, setting).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForStatementsCollapsed(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val setting = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE).toBoolean
      userPreferenceManager.updatePreferenceForStatementsCollapsed(userId, setting).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForStatementsListView(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val setting = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE).toBoolean
      userPreferenceManager.updatePreferenceForStatementsListView(userId, setting).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForMessagesSplitView(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val setting = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE).toBoolean
      userPreferenceManager.updatePreferenceForMessagesSplitView(userId, setting).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForLanguage(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      // An empty value means that the instance's default language is to be used.
      val language = ParameterExtractor.optionalBodyParameter(request, ParameterNames.VALUE).map(_.trim.toLowerCase).filter(_.nonEmpty)
      if (language.exists(x => !Configurations.LANGUAGE_SETTINGS.availableLanguages.contains(x))) {
        throw InvalidRequestException(ErrorCodes.INVALID_REQUEST, I18nMessage.of("error.language.notAvailable", "language" -> language.get))
      }
      userPreferenceManager.updatePreferenceForLanguage(userId, language).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForPageSize(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val setting = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE).toShort
      userPreferenceManager.updatePreferenceForPageSize(userId, setting).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def updatePreferenceForSessionColumns(): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canUpdateOwnProfile(request).flatMap { _ =>
      val userId = ParameterExtractor.extractUserId(request)
      val key = ParameterExtractor.requiredBodyParameter(request, ParameterNames.KEY)
      val value = ParameterExtractor.requiredBodyParameter(request, ParameterNames.VALUE)
      userPreferenceManager.updatePreferenceForSessionColumns(userId, key, value).map { _ =>
        ResponseConstructor.constructEmptyResponse
      }
    }
  }

  def getConfiguration: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConfiguration(request).flatMap { _ =>
      customContentManager.hasTestBedDefaultLegalNotice().map { hasDefaultLegalNotice =>
        val json = JsonUtil.serializeConfigurationProperties(hasDefaultLegalNotice)
        ResponseConstructor.constructJsonResponse(json.toString())
      }
    }
  }

  def submitFeedback: Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canSubmitFeedback(request).flatMap { _ =>
      if (Configurations.EMAIL_CONTACT_FORM_ENABLED.getOrElse(true)) {
        val paramMap = ParameterExtractor.paramMap(request)
        val userId = ParameterExtractor.extractOptionalUserId(request)
        val userEmail: String = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.USER_EMAIL)
        val messageTypeId: String = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.MESSAGE_TYPE_ID)
        val messageTypeDescription: String = ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.MESSAGE_TYPE_DESCRIPTION)
        val messageContent: String = HtmlUtil.sanitizeMinimalEditorContent(ParameterExtractor.requiredBodyParameter(paramMap, ParameterNames.MESSAGE_CONTENT))
        // Extract attachments
        val attachments = new mutable.LinkedHashMap[String, AttachmentType]()
        val files = ParameterExtractor.extractFiles(request)
        var response: Option[Result] = None
        if (files.nonEmpty) {
          var totalAttachmentSize = 0L
          for (file <- files) {
            attachments += (file._2.key -> new AttachmentType(file._2.name, file._2.file))
            totalAttachmentSize += Files.size(file._2.file.toPath)
          }
          // Validate attachments
          if (attachments.size > Configurations.EMAIL_ATTACHMENTS_MAX_COUNT) {
            // Count.
            response = Some(ResponseConstructor.constructErrorResponse(ErrorCodes.EMAIL_ATTACHMENT_COUNT_EXCEEDED, I18nMessage.of("error.email.attachmentCountExceeded", "max" -> Configurations.EMAIL_ATTACHMENTS_MAX_COUNT), Some("files")))
          } else if (totalAttachmentSize > (Configurations.EMAIL_ATTACHMENTS_MAX_SIZE * 1024 * 1024)) {
            // Size.
            response = Some(ResponseConstructor.constructErrorResponse(ErrorCodes.EMAIL_ATTACHMENT_COUNT_EXCEEDED, I18nMessage.of("error.email.attachmentSizeExceeded", "max" -> Configurations.EMAIL_ATTACHMENTS_MAX_SIZE), Some("files")))
          } else {
            if (response == null) {
              // Check for viruses.
              if (Configurations.ANTIVIRUS_SERVER_ENABLED && ParameterExtractor.virusPresentInFiles(attachments.map(_._2.getContent))) {
                response = Some(ResponseConstructor.constructBadRequestResponse(ErrorCodes.VIRUS_FOUND, I18nMessage("error.email.virusFound")))
              } else {
                // Check (and set) mime types.
                val invalidAttachmentKeys = ListBuffer[String]()
                attachments.foreach { attachment =>
                  val detectedMimeType = tika.detect(attachment._2.getContent)
                  if (!Configurations.EMAIL_ATTACHMENTS_ALLOWED_TYPES.contains(detectedMimeType)) {
                    logger.warn(s"Attachment type [$detectedMimeType] of file [${attachment._2.getName}] not allowed.")
                    invalidAttachmentKeys += attachment._1
                  } else {
                    attachment._2.setType(detectedMimeType);
                  }
                }
                if (invalidAttachmentKeys.nonEmpty) {
                  response = Some(ResponseConstructor.constructErrorResponse(ErrorCodes.EMAIL_ATTACHMENT_TYPE_NOT_ALLOWED, I18nMessage("error.email.attachmentTypeNotAllowed"), Some(invalidAttachmentKeys.mkString(","))))
                }
              }
            }
          }
        }
        if (response.isEmpty) {
          accountManager.submitFeedback(userId, userEmail, messageTypeId, messageTypeDescription, messageContent, attachments.values.toArray).map { _ =>
            ResponseConstructor.constructEmptyResponse
          }
        } else {
          Future.successful(response.get)
        }
      } else {
        Future.successful(ResponseConstructor.constructEmptyResponse)
      }
    }.andThen { _ =>
      if (request.body.asMultipartFormData.isDefined) request.body.asMultipartFormData.get.files.foreach { file => FileUtils.deleteQuietly(file.ref) }
    }
  }
}
