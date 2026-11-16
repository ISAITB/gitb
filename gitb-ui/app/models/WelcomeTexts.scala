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

object WelcomeTexts {

  // The default texts are keys of the UI bundle in the default language of the instance (resolved when needed, as the bundle is loaded at startup).
  def TitleDefault: String = I18nMessage("welcomePage.default.title").textInDefaultLanguage
  def LogInCardTitleDefault: String = I18nMessage("welcomePage.default.logInCardTitle").textInDefaultLanguage
  def LogInCardContentDefault: String = I18nMessage("welcomePage.default.logInCardContent").textInDefaultLanguage
  def ConfirmRoleCardTitleDefault: String = I18nMessage("welcomePage.default.confirmRoleCardTitle").textInDefaultLanguage
  def ConfirmRoleCardContentDefault: String = I18nMessage("welcomePage.default.confirmRoleCardContent").textInDefaultLanguage
  def RegisterCardTitleDefault: String = I18nMessage("welcomePage.default.registerCardTitle").textInDefaultLanguage
  def RegisterCardContentDefault: String = I18nMessage("welcomePage.default.registerCardContent").textInDefaultLanguage
  def DemoCardTitleDefault: String = I18nMessage("welcomePage.default.demoCardTitle").textInDefaultLanguage
  def DemoCardContentDefault: String = I18nMessage("welcomePage.default.demoCardContent").textInDefaultLanguage

  /** The text fields, with the key of the built-in default in the UI bundle of each. */
  val DefaultKeys: Map[String, String] = Map(
    "title" -> "welcomePage.default.title",
    "logInCardTitle" -> "welcomePage.default.logInCardTitle",
    "logInCardContent" -> "welcomePage.default.logInCardContent",
    "confirmRoleCardTitle" -> "welcomePage.default.confirmRoleCardTitle",
    "confirmRoleCardContent" -> "welcomePage.default.confirmRoleCardContent",
    "registerCardTitle" -> "welcomePage.default.registerCardTitle",
    "registerCardContent" -> "welcomePage.default.registerCardContent",
    "demoCardTitle" -> "welcomePage.default.demoCardTitle",
    "demoCardContent" -> "welcomePage.default.demoCardContent"
  )
  def Keys: List[String] = DefaultKeys.keys.toList

  /**
   * The texts to present in a language, given the translations recorded for it (field to text). A recorded translation
   * applies; otherwise the rule of forLanguage applies.
   */
  def forLanguage(texts: WelcomeTexts, language: String, textOf: (String, String) => String, translations: Map[String, String]): WelcomeTexts = {
    val base = forLanguage(texts, language, textOf)
    def pick(field: String, value: String): String = translations.getOrElse(field, value)
    WelcomeTexts(
      title = pick("title", base.title),
      logInCardTitle = pick("logInCardTitle", base.logInCardTitle),
      logInCardContent = pick("logInCardContent", base.logInCardContent),
      confirmRoleCardTitle = pick("confirmRoleCardTitle", base.confirmRoleCardTitle),
      confirmRoleCardContent = pick("confirmRoleCardContent", base.confirmRoleCardContent),
      registerCardTitle = pick("registerCardTitle", base.registerCardTitle),
      registerCardContent = pick("registerCardContent", base.registerCardContent),
      demoCardTitle = pick("demoCardTitle", base.demoCardTitle),
      demoCardContent = pick("demoCardContent", base.demoCardContent)
    )
  }

  /**
   * The texts to present in a language. A text still equal to the built-in default of the instance's default language
   * has not been customised, so the built-in default of the requested language (given by textOf) is presented instead.
   */
  def forLanguage(texts: WelcomeTexts, language: String, textOf: (String, String) => String): WelcomeTexts = {
    def pick(value: String, key: String): String = {
      if (value == I18nMessage(key).textInDefaultLanguage) textOf(language, key) else value
    }
    WelcomeTexts(
      title = pick(texts.title, "welcomePage.default.title"),
      logInCardTitle = pick(texts.logInCardTitle, "welcomePage.default.logInCardTitle"),
      logInCardContent = pick(texts.logInCardContent, "welcomePage.default.logInCardContent"),
      confirmRoleCardTitle = pick(texts.confirmRoleCardTitle, "welcomePage.default.confirmRoleCardTitle"),
      confirmRoleCardContent = pick(texts.confirmRoleCardContent, "welcomePage.default.confirmRoleCardContent"),
      registerCardTitle = pick(texts.registerCardTitle, "welcomePage.default.registerCardTitle"),
      registerCardContent = pick(texts.registerCardContent, "welcomePage.default.registerCardContent"),
      demoCardTitle = pick(texts.demoCardTitle, "welcomePage.default.demoCardTitle"),
      demoCardContent = pick(texts.demoCardContent, "welcomePage.default.demoCardContent")
    )
  }

  def defaultConfiguration(): WelcomeTexts = {
    WelcomeTexts(
      title = TitleDefault,
      logInCardTitle = LogInCardTitleDefault,
      logInCardContent = LogInCardContentDefault,
      confirmRoleCardTitle = ConfirmRoleCardTitleDefault,
      confirmRoleCardContent = ConfirmRoleCardContentDefault,
      registerCardTitle = RegisterCardTitleDefault,
      registerCardContent = RegisterCardContentDefault,
      demoCardTitle = DemoCardTitleDefault,
      demoCardContent = DemoCardContentDefault
    )
  }

}

/**
 * The Test Bed-wide (system administration) plain text values presented on the welcome page: the
 * banner title, and the title and content of each of the welcome page's option cards.
 */
case class WelcomeTexts(title: String,
                        logInCardTitle: String,
                        logInCardContent: String,
                        confirmRoleCardTitle: String,
                        confirmRoleCardContent: String,
                        registerCardTitle: String,
                        registerCardContent: String,
                        demoCardTitle: String,
                        demoCardContent: String) {

  /** The value of a text by its field name (as in WelcomeTexts.DefaultKeys). */
  def valueOf(field: String): String = field match {
    case "title" => title
    case "logInCardTitle" => logInCardTitle
    case "logInCardContent" => logInCardContent
    case "confirmRoleCardTitle" => confirmRoleCardTitle
    case "confirmRoleCardContent" => confirmRoleCardContent
    case "registerCardTitle" => registerCardTitle
    case "registerCardContent" => registerCardContent
    case "demoCardTitle" => demoCardTitle
    case "demoCardContent" => demoCardContent
    case _ => ""
  }

}
