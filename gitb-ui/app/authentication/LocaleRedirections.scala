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

package authentication

import config.Configurations
import managers.I18nManager
import org.pac4j.cas.client.CasClient
import org.pac4j.cas.config.CasConfiguration
import org.pac4j.cas.redirect.CasRedirectionActionBuilder
import org.pac4j.core.context.{CallContext, WebContext}
import org.pac4j.core.exception.http.{FoundAction, RedirectionAction, SeeOtherAction}
import org.pac4j.oidc.client.OidcClient
import org.pac4j.oidc.redirect.{OidcRedirectionActionBuilder, Params}

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util
import java.util.Optional
import scala.jdk.CollectionConverters._

/**
 * Support for sending the user's current language to the authentication service when redirecting to it.
 */
object LocaleRedirections {

  /** The OIDC parameter for the preferred UI languages. */
  val OidcLocaleParameter = "ui_locales"
  /** The EU Login (ECAS) parameter for the UI language. */
  val EcasLocaleParameter = "locale"

  /**
   * The language to send: the one in the language cookie of the request, otherwise the default language of the instance.
   */
  def languageOf(context: WebContext): String = {
    context.getRequestCookies.asScala
      .find(_.getName == I18nManager.LanguageCookieName)
      .flatMap(cookie => Option(cookie.getValue))
      .map(_.trim.toLowerCase.split("[-_]").head)
      .filter(Configurations.LANGUAGE_SETTINGS.availableLanguages.contains)
      .getOrElse(Configurations.LANGUAGE_SETTINGS.defaultLanguage)
  }

  private[authentication] def addParameter(location: String, name: String, value: String): String = {
    val separator = if (location.contains("?")) "&" else "?"
    location + separator + name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)
  }

}

/**
 * OIDC redirection that adds the `ui_locales` parameter.
 */
class LocaleOidcRedirectionActionBuilder(client: OidcClient) extends OidcRedirectionActionBuilder(client) {

  override protected def buildParams(context: WebContext): Params = {
    val params = super.buildParams(context)
    val urlParams = new util.LinkedHashMap[String, String](params.url())
    urlParams.put(LocaleRedirections.OidcLocaleParameter, LocaleRedirections.languageOf(context))
    new Params(params.requestObject(), urlParams)
  }

}

/**
 * EU Login (CAS) redirection that adds the `locale` parameter.
 */
class LocaleCasRedirectionActionBuilder(configuration: CasConfiguration, client: CasClient) extends CasRedirectionActionBuilder(configuration, client) {

  override def getRedirectionAction(callContext: CallContext): Optional[RedirectionAction] = {
    val language = LocaleRedirections.languageOf(callContext.webContext())
    val action = super.getRedirectionAction(callContext)
    if (action.isPresent) {
      val adapted: RedirectionAction = action.get() match {
        case found: FoundAction => new FoundAction(LocaleRedirections.addParameter(found.getLocation, LocaleRedirections.EcasLocaleParameter, language))
        case other: SeeOtherAction => new SeeOtherAction(LocaleRedirections.addParameter(other.getLocation, LocaleRedirections.EcasLocaleParameter, language))
        case other => other
      }
      Optional.of(adapted)
    } else {
      action
    }
  }

}
