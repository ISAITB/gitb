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

import controllers.util.AuthorizedAction
import managers.{AuthorizationManager, I18nManager}
import play.api.libs.json.Json
import play.api.mvc._

import javax.inject.Inject
import scala.concurrent.ExecutionContext

class I18nService @Inject() (authorizedAction: AuthorizedAction,
                             cc: ControllerComponents,
                             i18nManager: I18nManager,
                             authorizationManager: AuthorizationManager)
                            (implicit ec: ExecutionContext) extends AbstractController(cc) {

  /**
   * Get the effective UI texts for a language. This is a public service as it is also needed before authentication
   * (e.g. for the login page).
   */
  def getUiTranslations(language: String): Action[AnyContent] = authorizedAction.async { request =>
    authorizationManager.canViewConfiguration(request).map { _ =>
      val etag = "\"%s\"".formatted(i18nManager.uiVersion(language))
      if (request.headers.get(IF_NONE_MATCH).contains(etag)) {
        NotModified.withHeaders(ETAG -> etag, CACHE_CONTROL -> "no-cache")
      } else {
        if (request.headers.get(ACCEPT_ENCODING).exists(_.toLowerCase.contains("gzip"))) {
          // The texts are large and compress well.
          Ok(i18nManager.uiJsonGzipped(language))
            .as(JSON)
            .withHeaders(ETAG -> etag, CACHE_CONTROL -> "no-cache", CONTENT_ENCODING -> "gzip", VARY -> ACCEPT_ENCODING)
        } else {
          Ok(Json.toJson(i18nManager.ui(language)).toString())
            .as(JSON)
            .withHeaders(ETAG -> etag, CACHE_CONTROL -> "no-cache", VARY -> ACCEPT_ENCODING)
        }
      }
    }
  }

}
