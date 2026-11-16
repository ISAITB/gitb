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

import config.Configurations
import controllers.util.ResponseConstructor
import managers.{CustomContentManager, I18nManager}
import models.{Constants, ErrorPageData, I18nMessage}
import org.apache.commons.lang3.{RandomStringUtils, StringUtils}
import org.slf4j.LoggerFactory
import play.api.http.HttpErrorHandler
import play.api.mvc.Results.{BadRequest, NotFound}
import play.api.mvc.{RequestHeader, Result}

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

@Singleton
class ErrorHandler @Inject() (customContentManager: CustomContentManager, restApiErrorHandler: RestApiErrorHandler, i18nManager: I18nManager)
                             (implicit ec: ExecutionContext) extends HttpErrorHandler {

  private val logger = LoggerFactory.getLogger(this.getClass)

  override def onClientError(request: RequestHeader, statusCode: Int, message: String): Future[Result] = {
    Future.successful {
      if (statusCode == 404) {
        NotFound
      } else if (request.path.startsWith(Configurations.API_PUBLIC_ROOT)) {
        restApiErrorHandler.onClientError(request, statusCode, message)
      } else {
        ResponseConstructor.constructServerError("Unexpected error", message, Some(""))
      }
    }
  }

  override def onServerError(request: RequestHeader, ex: Throwable): Future[Result] = {
    val requestedWithHeader = request.headers.get("X-Requested-With")
    val acceptHeader = request.headers.get("Accept")
    val errorAsJson = requestedWithHeader.isDefined || acceptHeader.exists(x => x.toLowerCase.contains("application/json")) || request.path.startsWith(Configurations.API_ROOT)
    val errorIdentifier = RandomStringUtils.secure().nextAlphabetic(10).toUpperCase()
    logger.error("Error ["+errorIdentifier+"]", ex)
    if (errorAsJson) {
      val result = ResponseConstructor.constructServerError("Unexpected error", I18nMessage("error.unexpected"), Some(errorIdentifier))
      Future.successful(result)
    } else {
      customContentManager.getCommunityDefaultCustomContent(Constants.DefaultCommunityId, models.Enums.CustomContentType.LegalNotice)
        .flatMap(notice => customContentManager.translateContent(notice, Some(i18nManager.resolveLanguage(request)))).map { legalNotice =>
        if (legalNotice.isDefined && !StringUtils.isBlank(legalNotice.get.content)) {
          Some(legalNotice.get.content)
        } else {
          None
        }
      }.map { legalNoticeContent =>
        val versionInfo = Configurations.versionInfo()
        BadRequest(views.html.error(
          new ErrorPageData(
            versionInfo,
            versionInfo.replace(' ', '_'),
            legalNoticeContent.isDefined,
            legalNoticeContent.getOrElse(""),
            Configurations.USERGUIDE_OU,
            errorIdentifier,
            Configurations.TESTBED_HOME_LINK,
            Configurations.RELEASE_INFO_ENABLED,
            Configurations.RELEASE_INFO_ADDRESS,
            Configurations.PUBLIC_CONTEXT_ROOT_WITH_SLASH,
            Configurations.restApiSwaggerLink()
          ), new utils.ViewTexts(i18nManager, i18nManager.resolveLanguage(request)))
        )
      }.recover {
        case e: Exception =>
          logger.error("Error while creating error page content", e)
          BadRequest
      }
    }
  }

}
