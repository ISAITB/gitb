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

package utils

import managers.I18nManager
import play.twirl.api.{Html, HtmlFormat}

/**
 * Provides the texts of the server-rendered pages (the Twirl views) in a given language.
 *
 * Use texts("key") for plain text (escaped by the view) and texts.html("key") for keys ending in ".html", which
 * contain markup. The parameters of the latter are escaped.
 */
class ViewTexts(i18nManager: I18nManager, val language: String) {

  /**
   * The languages to select from (code, name in the language itself, name in the language of the page), ordered by their
   * code (names are in different alphabets, so their order is not evident). This is empty if the user cannot choose.
   */
  def selectableLanguages: List[(String, String, String)] = {
    val available = i18nManager.availableLanguages()
    if (available.size > 1) {
      available.map(code => (code, i18nManager.languageName(code), i18nManager.languageNameIn(code, language))).sortBy(_._1)
    } else {
      List.empty
    }
  }

  /**
   * The name of the language of the page in itself.
   */
  def languageName: String = i18nManager.languageName(language)

  def apply(key: String, params: (String, Any)*): String = {
    i18nManager.text(language, key, params.toMap)
  }

  def html(key: String, params: (String, Any)*): Html = {
    Html(i18nManager.text(language, key, params.map(param => param._1 -> HtmlFormat.escape(String.valueOf(param._2)).body).toMap))
  }

}
