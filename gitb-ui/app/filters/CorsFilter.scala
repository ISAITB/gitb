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

import config.Configurations
import org.apache.pekko.stream.Materializer
import play.api.http.HeaderNames._
import play.api.mvc._

import javax.inject.Inject
import scala.concurrent.ExecutionContext

object CorsFilter {
  def origin = "*"
  def methods = "GET, POST, PUT, DELETE, OPTIONS"

  sealed trait CorsPolicy
  /** The automation (REST) API: token authenticated and callable from any origin. */
  case object RestApi extends CorsPolicy
  /** Public static content (assets, badges, theme resources, ...) that may be embedded from any origin. */
  case object PublicResource extends CorsPolicy
  /** The internal API and application pages used by the web application: same-origin only (no CORS headers). */
  case object SameOrigin extends CorsPolicy

  def policyFor(path: String): CorsPolicy = {
    val webRoot = Configurations.WEB_CONTEXT_ROOT_WITH_SLASH
    val apiRoot = Configurations.API_ROOT
    if (path == "%s/rest".formatted(apiRoot) || path.startsWith("%s/rest/".formatted(apiRoot))) {
      RestApi
    } else if (path.startsWith("%sassets/".formatted(webRoot))
      || path.startsWith("%swebjars/".formatted(webRoot))
      || path.startsWith("%ssystemResources/".formatted(webRoot))
      || path.startsWith("%sbadge/".formatted(webRoot))
      || path.startsWith("%stemplate/".formatted(webRoot))
      || path == "%sfavicon.ico".formatted(webRoot)
      || path.startsWith("%s/theme/".formatted(apiRoot))
      || path.contains("font-awesome")) {
      PublicResource
    } else {
      SameOrigin
    }
  }

  /** The CORS headers to add to a response (or to a preflight response) for the given path. */
  def headersFor(path: String): Seq[(String, String)] = {
    policyFor(path) match {
      case RestApi => Seq(
        ACCESS_CONTROL_ALLOW_ORIGIN -> origin,
        ACCESS_CONTROL_ALLOW_METHODS -> methods,
        ACCESS_CONTROL_ALLOW_HEADERS -> Configurations.HEADERS_FOR_CORS_FILTERING
      )
      case PublicResource => Seq(ACCESS_CONTROL_ALLOW_ORIGIN -> origin)
      case SameOrigin => Seq.empty
    }
  }
}

class CorsFilter @Inject() (implicit ec: ExecutionContext, implicit val mat: Materializer) extends EssentialFilter {

  def apply(next: EssentialAction): EssentialAction = (requestHeader: RequestHeader) => {
    val corsHeaders = CorsFilter.headersFor(requestHeader.path)
    if (requestHeader.path.contains("font-awesome") || requestHeader.path.contains("assets/")) {
      // Static assets keep their own caching headers
      next(requestHeader).map(_.withHeaders(corsHeaders: _*))
    } else {
      next(requestHeader).map { result =>
        result.withHeaders(corsHeaders ++ Seq(
          PRAGMA -> "no-cache",
          EXPIRES -> "-1",
          CACHE_CONTROL -> "no-cache"
        ): _*)
      }
    }
  }
}