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
 * Created by VWYNGAET on 07/11/2016.
 */
object Constants {
  // Organization constants
  val DefaultOrganizationId = 0L
  val DefaultCommunityId = 0L
  val AdminOrganizationName = "Admin Organization"

  // System configuration constants
  val SessionAliveTime = "session_alive_time"
  val DefaultSessionTimeout = 3600L
  val RestApiEnabled = "rest_api_enabled"
  val RestApiAdminKey = "rest_api_admin_key"
  val RestApiDevelopmentKey = "rest_api_development_key"
  val RestApiRateLimits = "rest_api_rate_limits"
  val SelfRegistrationEnabled = "self_registration_enabled"
  val MasterPassword = "master_password"
  val DemoAccount = "demo_account"
  val WelcomeMessage = "welcome"
  val WelcomeMessageHidden = "welcome_hidden"
  val WelcomeTexts = "welcome_texts"
  val AccountRetentionPeriod = "account_retention_period"
  val EmailSettings = "email_settings"
  val SoftwareVersionCheck = "software_version_check"
  val StartupWizard = "startup_wizard"
  val UsageTips = "usage_tips"
  val TestServiceCallbacks = "test_service_callbacks"
  val ReportSettings = "report_settings"
  val LanguageSettings = "language_settings"

  // env variables
  val EnvironmentTheme = "THEME"
  val DefaultTheme = "gitb"

  val organisationConfiguration_shortName = "shortName"
  val organisationConfiguration_fullName = "fullName"
  val systemConfiguration_shortName = "shortName"
  val systemConfiguration_fullName = "fullName"
  val systemConfiguration_version = "version"
  val systemConfiguration_apiKey = "apiKey"

  val PlaceholderOrganisation = "$ORGANISATION"
  val PlaceholderSystem = "$SYSTEM"
  val PlaceholderSpecification = "$SPECIFICATION"
  val PlaceholderSpecificationGroup = "$SPECIFICATION_GROUP"
  val PlaceholderSpecificationGroupOption = "$SPECIFICATION_GROUP_OPTION"
  val PlaceholderActor = "$ACTOR"
  val PlaceholderDomain = "$DOMAIN"
  val PlaceholderBadge = "$BADGE"
  val PlaceholderBadges = "$BADGES"
  val PlaceholderReportDate = "$REPORT_DATE"
  val PlaceholderLastUpdateDate = "$LAST_UPDATE_DATE"
  val PlaceholderSnapshot = "$SNAPSHOT"

  val ProductionMode = "production"
  val DevelopmentMode = "development"

  val AcceptHeader = "Accept"
  val AccessTokenKey = "tat"

  val defaultPage = 1L
  val defaultLimit = 10L

  val MimeTypeAny = "*/*"
  val MimeTypeZIP = "application/zip"
  val MimeTypePDF = "application/pdf"
  val MimeTypeXML = "application/xml"
  // The header via which the language of the content is communicated to external services.
  val LocaleHeader = "Gitb-Locale"
  val MimeTypeJSON = "application/json"
  val MimeTypeTextXML = "text/xml"
  val MimeTypeTextPlain = "text/plain"
  val MimeTypeCSV = "text/csv"

  val UserAttributeEmail = "email"
  val UserAttributeFirstName = "firstName"
  val UserAttributeLastName = "lastName"
  val UserAttributeAuthenticationLevel = "authLevel"

  val SsoTypeNone = "none"
  val SsoTypeEcas = "ecas"
  val SsoTypeOidc = "oidc"
  val SsoTypeLdap = "ldap"

  val DemoUserProfileIdentifier = "eu.europa.ec.itb.DemoUser"

  val HttpMethods: Set[String] = Set("get", "post", "put", "patch", "delete", "head", "options", "trace")

  // When ending in "-snapshot", this is considered a non-published release.
  val VersionNumber = "1.31.0-snapshot"
  val VersionNumberPostfixForResources = ""

}
