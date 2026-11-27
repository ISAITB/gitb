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

import actors.WebSocketActor
import controllers.util.{RequestAttributes, RequestWithAttributes}
import managers.AuthorizationManager
import models.Constants
import org.apache.pekko.actor.ActorSystem
import persistence.cache.TokenCache
import play.api.libs.json.JsValue
import play.api.libs.streams.ActorFlow
import play.api.mvc._

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

/**
 * Handles the communication with browsers
 */
class WebSocketService @Inject() (cc: ControllerComponents,
                                  webSocketActor: WebSocketActor,
                                  authorizationManager: AuthorizationManager)
                                 (implicit system: ActorSystem, ec: ExecutionContext) extends AbstractController(cc) {

  /**
   * Creates a WebSocket for the client
   */
  def socket: WebSocket = WebSocket.acceptOrResult[JsValue, JsValue] { requestHeader =>
    /*
     * HTTP filters are not applied to web sockets, meaning that authentication must take place here. Browsers cannot
     * set an Authorization header for web sockets, so the access token is taken from the session cookie.
     */
    Future {
      requestHeader.session.get(Constants.AccessTokenKey).flatMap(TokenCache.checkAccessToken)
    }.map {
      case Some(userId) =>
        //create a handler actor for communication handling
        Right(ActorFlow.actorRef(out => webSocketActor.props(out, canRegisterForSession(requestHeader, userId)), 16000))
      case None =>
        Left(Forbidden)
    }
  }

  private def canRegisterForSession(requestHeader: RequestHeader, userId: Long)(sessionId: String): Future[Boolean] = {
    val request = RequestWithAttributes(requestHeader.addAttr(RequestAttributes.UserId, userId).withBody(AnyContentAsEmpty))
    authorizationManager.canExecuteTestSession(request, sessionId)
  }

}
