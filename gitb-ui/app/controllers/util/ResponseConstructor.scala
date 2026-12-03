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

package controllers.util

import config.Configurations
import exceptions.ErrorCodes
import models.{I18nMessage, ReportFileInfo, Token}
import org.apache.commons.io.FileUtils
import play.api.http.FileMimeTypes
import play.api.http.HeaderNames._
import play.api.http.MimeTypes._
import play.api.mvc._
import utils.JsonUtil

import scala.concurrent.ExecutionContext

object ResponseConstructor extends Results{

  def constructUnauthorizedResponse(errorCode: Int, errorDesc: String): Result = {
    Unauthorized(constructErrorMessage(errorCode, errorDesc, None))
      .withHeaders(WWW_AUTHENTICATE ->  "Bearer realm=\"GITB\"").as(JSON)
  }

  def constructUnauthorizedResponse(errorCode: Int, message: I18nMessage): Result = {
    Unauthorized(constructErrorMessage(errorCode, message.text, None, None, Some(message)))
      .withHeaders(WWW_AUTHENTICATE ->  "Bearer realm=\"GITB\"").as(JSON)
  }

  def constructAccessDeniedResponse(errorCode: Int, errorDesc: String): Result = {
    Forbidden(constructErrorMessage(errorCode, errorDesc, None)).as(JSON)
  }

  def constructAccessDeniedResponse(errorCode: Int, message: I18nMessage): Result = {
    Forbidden(constructErrorMessage(errorCode, message.text, None, None, Some(message))).as(JSON)
  }

  def constructBadRequestResponse(errorCode: Int, errorDesc: String): Result = {
    BadRequest(constructErrorMessage(errorCode, errorDesc, None)).as(JSON)
  }

  def constructBadRequestResponse(errorCode: Int, message: I18nMessage): Result = {
    BadRequest(constructErrorMessage(errorCode, message.text, None, None, Some(message))).as(JSON)
  }

  def constructTooManyRequestsResponse(errorCode: Int, errorDesc: String, retryAfter: Long): Result = {
    TooManyRequests(constructErrorMessage(errorCode, errorDesc, None))
      .withHeaders(RETRY_AFTER -> retryAfter.toString)
      .as(JSON)
  }

  def constructNotFoundResponse(errorCode: Int, errorDesc: String):Result = {
    NotFound(constructErrorMessage(errorCode, errorDesc, None)).as(JSON)
  }

  def constructNotFoundResponse(errorCode: Int, message: I18nMessage):Result = {
    NotFound(constructErrorMessage(errorCode, message.text, None, None, Some(message))).as(JSON)
  }

  def constructServerError(errorCode: String, errorDesc:String, errorIdentifier:Option[String]):Result = {
    InternalServerError(constructErrorMessage(errorCode, errorDesc, errorIdentifier)).as(JSON)
  }

  def constructServerError(errorCode: String, message: I18nMessage, errorIdentifier:Option[String]):Result = {
    InternalServerError(constructErrorMessage(errorCode, message.text, errorIdentifier, None, Some(message))).as(JSON)
  }

  def constructTimeoutResponse:Result = {
    val message = I18nMessage("error.request.timeout")
    GatewayTimeout(constructErrorMessage(ErrorCodes.GATEWAY_TIMEOUT, message.text, None, None, Some(message)))
  }

  private def constructErrorMessage(errorCode: Any, errorDesc:String, errorIdentifier: Option[String], errorHint: Option[String] = None, message: Option[I18nMessage] = None): String = {
    JsonUtil.constructErrorMessage(errorCode, errorDesc, errorIdentifier, errorHint, message).toString()
  }

  def constructErrorResponse(errorCode: Int, errorDesc: String, errorHint: Option[String] = None):Result = {
    Ok(constructErrorMessage(errorCode, errorDesc, None, errorHint)).as(JSON)
  }

  def constructErrorResponse(errorCode: Int, message: I18nMessage):Result = {
    Ok(constructErrorMessage(errorCode, message.text, None, None, Some(message))).as(JSON)
  }

  def constructErrorResponse(errorCode: Int, message: I18nMessage, errorHint: Option[String]):Result = {
    Ok(constructErrorMessage(errorCode, message.text, None, errorHint, Some(message))).as(JSON)
  }

  def constructEmptyResponse:Result = {
    Ok("")
  }

  def constructStringResponse(string:String): Result = {
    Ok(string)
  }

  def constructCssResponse(string:String): Result = {
    Ok(string).as(CSS)
  }

  def constructJsonResponse(json:String):Result = {
    Ok(json).as(JSON)
  }

  /**
   * Send a generated CSV export as an attachment, deleting its file once sent.
   */
  def constructCsvResponse(file: ReportFileInfo)(implicit ec: ExecutionContext, fileMimeTypes: FileMimeTypes): Result = {
    Ok.sendFile(
      content = file.file.toFile,
      inline = false,
      fileName = _ => Some(file.fileName),
      onClose = () => FileUtils.deleteQuietly(file.file.toFile)
    ).as("text/csv; charset=utf-8")
  }

  def constructAvailabilityResponse(isAvailable:Boolean):Result = {
    Ok("{"+"\"available\":"+isAvailable+"}").as(JSON)
  }

  def constructOauthResponse(tokens: Token, userId: Long):Result = {
    Ok("{" +
      "\"user_id\":"+userId+"," +
      "\"path\":\"" + Configurations.PUBLIC_CONTEXT_ROOT + "\"," +
      "\"access_token\":\"" + tokens.accessToken + "\"," +
      "\"token_type\":\"Bearer\"," +
      "\"expires_in\":" + Configurations.AUTHENTICATION_SESSION_MAX_IDLE_TIME + "," + //in seconds ~ 30 days
      "\"registered\":true" +
      "}"
    ).as(JSON)
  }

  def createRequestedUrlCookie(requestedUrl: String): Option[Cookie] = {
    var urlToUse = requestedUrl
    val appIndex = urlToUse.indexOf("/app")
    if (appIndex != -1) {
      urlToUse = urlToUse.substring(appIndex+4)
    }
    if (urlToUse.isBlank) {
      None
    } else {
      Some(Cookie("ITB_REQUESTED_URL", urlToUse, None, "/", None, Configurations.SESSION_COOKIE_SECURE, httpOnly = false, Some(Cookie.SameSite.Strict)))
    }
  }

}
