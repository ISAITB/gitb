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

package filters

import com.gitb.utils.HmacUtils
import config.Configurations
import config.Configurations.{API_ROOT, WEB_CONTEXT_ROOT, WEB_CONTEXT_ROOT_WITH_SLASH}
import controllers.util.ResponseConstructor.NotFound
import controllers.util.{ParameterExtractor, ParameterNames, RequestAttributes, ResponseConstructor}
import exceptions._
import managers.ServerEventManager
import models.Constants
import org.apache.pekko.stream.Materializer
import org.slf4j.{Logger, LoggerFactory}
import persistence.cache.TokenCache
import play.api.mvc.Results.Unauthorized
import play.api.mvc._
import play.api.routing.Router
import play.mvc.Http.HeaderNames._

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AuthenticationFilter @Inject() (router: Router)
                                     (implicit ec: ExecutionContext, implicit val mat: Materializer) extends Filter {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[AuthenticationFilter])

  val BEARER = "Bearer"

  private def downstreamRequestFromAccessToken(accessToken: String, originalRequest: RequestHeader): RequestHeader = {
    // Check if access token exists for any user
    val tokenInfo = TokenCache.checkAccessTokenInfo(accessToken)
    if (tokenInfo.isEmpty) {
      throw InvalidTokenException(ErrorCodes.INVALID_ACCESS_TOKEN, "Invalid access token")
    }
    val (userId, demoSession) = tokenInfo.get
    // Record the user ID and demo session flag as request attributes, so that controllers can process them
    originalRequest
      .addAttr(RequestAttributes.UserId, userId)
      .addAttr(RequestAttributes.DemoSession, demoSession)
  }

  private def checkAccessTokenMatchesSession(accessToken: String, request: RequestHeader): Unit = {
    // A bearer token is only accepted when presented along with the session cookie it was issued with
    if (!request.session.get(Constants.AccessTokenKey).contains(accessToken)) {
      throw InvalidTokenException(ErrorCodes.INVALID_ACCESS_TOKEN, "Access token does not match the session")
    }
  }

  def apply(next: (RequestHeader) => Future[Result])
           (originalRequestHeader: RequestHeader): Future[Result] = {
    // Never allow a client to provide the user ID or demo session headers
    val requestHeader = originalRequestHeader.withHeaders(
      originalRequestHeader.headers.remove(ParameterNames.USER_ID, ParameterNames.DEMO_SESSION)
    )
    if (router.handlerFor(requestHeader).isEmpty) {
      if (requestHeader.path == Configurations.WEB_CONTEXT_ROOT_WITH_SLASH) {
        next(requestHeader)
      } else {
        // If this is an unknown route stop any further processing and return a 404.
        Future.successful {
          logger.debug("Received request for non-existent path [{}]", requestHeader.path)
          NotFound("")
        }
      }
    } else {
      //if public service called, execute it immediately
      if (isPublic(requestHeader)){
        next(requestHeader)
      } else {
        // Check Authorization headers
        val authHeader = requestHeader.headers.get(AUTHORIZATION)
        if (authHeader.isDefined) {
          try {
            // Parse access token info
            val list = authHeader.get.split(BEARER + " ")
            if (list.length == 2){
              checkAccessTokenMatchesSession(list(1), requestHeader)
              next(downstreamRequestFromAccessToken(list(1), requestHeader))
            } else{
              //There is a problem with the authorization header
              Future{
                ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.INVALID_AUTHORIZATION_HEADER, "Invalid authorization header")
              }
            }
          } catch {
            // Catch-all for authorization header problems
            case e: Exception => {
              Future{
                ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.INVALID_AUTHORIZATION_HEADER, "Invalid authorization header")
              }
            }
          }
        } else {
          if (isAuthenticatedHttpAccessAllowed(requestHeader)) {
            val sessionIdentifier = requestHeader.session.get(Constants.AccessTokenKey)
            if (sessionIdentifier.isDefined) {
              try {
                next(downstreamRequestFromAccessToken(sessionIdentifier.get, requestHeader))
              } catch {
                case _: InvalidTokenException if requestHeader.path.equals("%s/events".formatted(API_ROOT)) =>
                  /*
                   * The session expired while the browser's event channel was not connected. Signal this as a closed
                   * channel (that the client does not retry) as otherwise the browser would keep on reconnecting.
                   */
                  logger.debug("Event channel requested with an expired session")
                  Future.successful {
                    Results.Ok(ServerEventManager.expiredSessionStream()).as("text/event-stream").withHeaders(CACHE_CONTROL -> "no-cache")
                  }
                case _: InvalidTokenException =>
                  logger.debug("Request with an expired session [{}]", requestHeader.path)
                  Future.successful {
                    ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.INVALID_ACCESS_TOKEN, "Invalid access token")
                  }
                case e: Exception =>
                  logger.warn("Unable to authenticate request [{}]: {}", requestHeader.path, e.getMessage)
                  Future.successful {
                    ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.INVALID_ACCESS_TOKEN, "Invalid access token")
                  }
              }
            } else {
              Future.successful { Unauthorized }
            }
          } else if (isPublicWithOptionalAuthentication(requestHeader)) {
            // No authentication token but not a problem.
            next(requestHeader)
          } else {
            if (isHmacAuthenticationAllowed(requestHeader)) {
              val hmacHeader = requestHeader.headers.get(HmacUtils.HMAC_HEADER_TOKEN)
              if (hmacHeader.isDefined) {
                next(requestHeader)
              } else {
                //Requires authorization to execute this service
                logger.warn("Request blocked due to missing user or HMAC authentication token [" + requestHeader.path + "]")
                Future.successful {
                  ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.AUTHORIZATION_REQUIRED, "Needs authorization header")
                }
              }
            } else if (isAutomationAccessAllowed(requestHeader)) {
              if (Configurations.AUTOMATION_API_ENABLED) {
                if (isPublicAutomationAccessAllowed(requestHeader)) {
                  next(requestHeader)
                } else {
                  val apiKeyHeader = ParameterExtractor.extractApiKeyHeader(requestHeader)
                  if (apiKeyHeader.isDefined) {
                    next(requestHeader)
                  } else {
                    //Requires authorization to execute this service
                    logger.warn("Request blocked due to missing API key header [" + requestHeader.path + "]")
                    Future.successful {
                      ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.AUTHORIZATION_REQUIRED, "Needs API key header")
                    }
                  }
                }
              } else {
                logger.warn("Request blocked because the Test Bed's automation API is disabled [" + requestHeader.path + "]")
                Future.successful {
                  ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.UNAUTHORIZED_ACCESS, "Automation API not enabled")
                }
              }
            } else {
              //Requires authorization to execute this service
              logger.warn("Request blocked due to missing user token ["+requestHeader.path+"]")
              Future{
                ResponseConstructor.constructUnauthorizedResponse(ErrorCodes.AUTHORIZATION_REQUIRED, "Needs authorization header")
              }
            }
          }
        }
      }
    }
  }

  def isAutomationAccessAllowed(request:RequestHeader): Boolean = {
    isPublicAutomationAccessAllowed(request) ||
      isProtectedAutomationAccessAllowed(request)
  }

  def isProtectedAutomationAccessAllowed(request:RequestHeader): Boolean = {
      request.path.startsWith("%s/rest/".formatted(API_ROOT))
  }

  def isPublicAutomationAccessAllowed(request:RequestHeader): Boolean = {
    request.path.equals("%s/rest".formatted(API_ROOT)) ||
    request.path.equals("%s/rest/".formatted(API_ROOT)) ||
    request.path.equals("%s/rest/swagger".formatted(API_ROOT)) ||
    request.path.equals("%s/rest/swagger/".formatted(API_ROOT))
  }

  def isHmacAuthenticationAllowed(request:RequestHeader):Boolean = {
    // Only the services called by the test engine (see also the paths excluded from the security filter in SecurityModule)
    request.path.equals("%s/repository/healthCheck".formatted(API_ROOT)) ||
      request.path.startsWith("%s/repository/resource/".formatted(API_ROOT)) ||
      (request.path.startsWith("%s/repository/tests/".formatted(API_ROOT)) && request.path.endsWith("/definition"))
  }

  def isAuthenticatedHttpAccessAllowed(request:RequestHeader): Boolean = {
    request.path.startsWith("%sresources/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.startsWith("%sbadgereportpreview/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      // Server-sent event streams (the browser's EventSource cannot set an authorization header).
      request.path.equals("%s/events".formatted(API_ROOT)) ||
      request.path.equals("%s/health/sse".formatted(API_ROOT))
  }

  def isPublic(request:RequestHeader):Boolean = {
    //public services
    var result = request.method.equals("OPTIONS") ||
      request.path.equals(WEB_CONTEXT_ROOT) ||
      request.path.equals(WEB_CONTEXT_ROOT_WITH_SLASH) ||
      request.path.equals("%sapp".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.startsWith("%sapp/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.equals("%s/app/configuration".formatted(API_ROOT)) ||
      request.path.startsWith("%s/i18n/ui/".formatted(API_ROOT)) ||
      request.path.equals("%s/notices/tbdefault".formatted(API_ROOT)) ||
      request.path.equals("%s/user/selfreg".formatted(API_ROOT)) ||
      request.path.startsWith("%s/sso/".formatted(API_ROOT)) ||
      request.path.startsWith("%s/oauth/".formatted(API_ROOT)) ||
      request.path.startsWith("%s/theme/".formatted(API_ROOT)) ||
      request.path.equals("%s/initdata".formatted(API_ROOT)) ||
      request.path.equals("%s/healthcheck".formatted(API_ROOT)) ||
      request.path.startsWith("%sbadge/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.startsWith("%ssystemResources/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      //public assets
      request.path.startsWith("%sassets/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.startsWith("%swebjars/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.startsWith("%stemplate/".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      request.path.equals("%sfavicon.ico".formatted(WEB_CONTEXT_ROOT_WITH_SLASH)) ||
      // CAS callback
      request.path.equals("%scallback".formatted(WEB_CONTEXT_ROOT_WITH_SLASH))
    if (!result && Configurations.AUTHENTICATION_SSO_ENABLED && Configurations.AUTHENTICATION_SSO_TYPE == Constants.SsoTypeLdap) {
      result = request.path.equals("%s/sso/login".formatted(API_ROOT))
    }
    result
  }

  def isPublicWithOptionalAuthentication(request:RequestHeader):Boolean = {
    request.path.equals("%s/user/feedback".formatted(API_ROOT))
  }

}