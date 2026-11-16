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

package models

/**
 * A message identified by a key of the UI translations (ui_[lang].properties) with its parameters. Messages reported to
 * the UI (e.g. as errors) are sent as key and parameters so that the Angular app can present them in the user's
 * language. The English text is always available as well (for logs, the REST API and clients that do not translate).
 *
 * Message texts that are used as errors must end with their final punctuation (e.g. a full stop).
 */
case class I18nMessage(key: String, params: Map[String, Any]) {

  /**
   * The English text of the message.
   */
  def text: String = I18nMessage.renderer(key, params)

  /**
   * The text of the message in the default language of the instance (for built-in defaults of texts that
   * administrators can customise).
   */
  def textInDefaultLanguage: String = I18nMessage.defaultLanguageRenderer(key, params)

}

object I18nMessage {

  /**
   * The function used to render the English text of messages. This is set by the I18nManager when it starts.
   */
  @volatile var renderer: (String, Map[String, Any]) => String = (key, _) => key

  /**
   * The function used to render the text of messages in the instance's default language. This is set by the I18nManager
   * when it starts.
   */
  @volatile var defaultLanguageRenderer: (String, Map[String, Any]) => String = (key, _) => key

  def apply(key: String): I18nMessage = new I18nMessage(key, Map.empty)

  /**
   * Create a message with named parameters, e.g. I18nMessage.of("error.actor.alreadyExists", "id" -> id).
   */
  def of(key: String, params: (String, Any)*): I18nMessage = new I18nMessage(key, params.toMap)

}
