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

export interface AppConfigurationProperties {

  emailEnabled: boolean
  emailContactFormEnabled: boolean,
  emailAttachmentsMaxCount?: number
  emailAttachmentsMaxSize?: number
  emailAttachmentsAllowedTypes?: string
  surveyEnabled: boolean
  surveyAddress: string
  moreInfoEnabled: boolean
  moreInfoAddress: string
  releaseInfoEnabled: boolean
  releaseInfoAddress: string
  userGuideOU: string
  userGuideOA: string
  userGuideCA: string
  userGuideTA: string
  ssoEnabled: boolean
  ssoWithNativeLogin: boolean
  ssoInMigration: boolean
  demosEnabled: boolean
  demosAccount: number
  startupWizardEnabled: boolean
  usageTipsEnabled: boolean
  usageTipsDisabledForScreens: number[]
  registrationEnabled: boolean
  savedFileMaxSize: number
  mode: string
  automationApiEnabled: boolean
  testServiceCallbacksApiKeysEnabled: boolean
  versionNumber: string
  hasDefaultLegalNotice: boolean
  conformanceStatementReportMaxTestCases: number
  headerNameAuthenticationCookiePath: string
  welcomePageTitle: string
   welcomePageTitleDefault: boolean
  preparingForShutdown: boolean
  dateFormat: string
  dateTimeFormat: string
  defaultLanguage: string
  availableLanguages: string[]
  supportedLanguages: string[]
  /** The name of each supported language in the language itself. */
  languageEndonyms: Record<string, string>
  /** The languages whose built-in label terms keep their case within sentences. */
  fixedCaseLanguages: string[]
  /** The default language that applies when the language settings are reset (as set by the environment). */
  environmentDefaultLanguage: string
  /** The available languages that apply when the language settings are reset (as set by the environment). */
  environmentAvailableLanguages: string[]
  supportDataTranslations: boolean
  highlightMissingTranslations: boolean

}
