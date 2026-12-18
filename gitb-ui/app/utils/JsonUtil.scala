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

import com.gitb.core.{AnyContent, ValueEmbeddingEnumeration}
import managers.translations.Translations.{EntityTranslations, FieldTranslations}
import com.gitb.ps.{ProcessRequest, ProcessResponse}
import com.gitb.tr._
import config.Configurations
import controllers.util.ParameterExtractor
import exceptions.{AutomationApiException, ErrorCodes, JsonValidationException}
import jakarta.xml.bind.JAXBElement
import managers.{DataTranslationManager, DataTranslationRegistry}
import managers.breadcrumb.BreadcrumbLabelResponse
import managers.export.{ExportSettings, ImportItem, ImportLanguageMismatch, ImportSettings}
import managers.translations.{AllowedValueTranslations, TranslationValidationResult}
import models.Enums.TestSuiteReplacementChoice.TestSuiteReplacementChoice
import models.Enums._
import models.{TestCaseGroup, _}
import models.automation._
import models.health._
import models.snapshot.ConformanceSnapshot
import models.statement.TestSuiteMinimalInformation
import models.theme.Theme
import org.apache.commons.codec.binary.Base64
import org.apache.commons.lang3.{StringUtils, Strings}
import play.api.libs.json._

import java.time.Instant
import scala.collection.mutable.ListBuffer
import scala.collection.{immutable, mutable}
import scala.jdk.CollectionConverters.{CollectionHasAsScala, IterableHasAsJava}

object JsonUtil {

  def jsThemes(themes: Iterable[Theme]): JsArray = {
    var json = Json.arr()
    themes.foreach { theme =>
      json = json.append(jsTheme(theme))
    }
    json
  }

  def jsTheme(theme: Theme): JsObject = {
    Json.obj(
      "id" -> theme.id,
      "key" -> theme.key,
      "description" -> (if (theme.description.isDefined) theme.description.get else JsNull),
      "active" -> JsBoolean(theme.active),
      "custom" -> JsBoolean(theme.custom),
      "separatorTitleColor" -> theme.separatorTitleColor,
      "modalTitleColor" -> theme.modalTitleColor,
      "tableTitleColor" -> theme.tableTitleColor,
      "cardTitleColor" -> theme.cardTitleColor,
      "pageTitleColor" -> theme.pageTitleColor,
      "headingColor" -> theme.headingColor,
      "tabLinkColor" -> theme.tabLinkColor,
      "footerTextColor" -> theme.footerTextColor,
      "headerBackgroundColor" -> theme.headerBackgroundColor,
      "headerBorderColor" -> theme.headerBorderColor,
      "headerSeparatorColor" -> theme.headerSeparatorColor,
      "headerLogoPath" -> theme.headerLogoPath,
      "footerBackgroundColor" -> theme.footerBackgroundColor,
      "footerBorderColor" -> theme.footerBorderColor,
      "footerLogoPath" -> theme.footerLogoPath,
      "footerLogoDisplay" -> theme.footerLogoDisplay,
      "faviconPath" -> theme.faviconPath,
      "primaryButtonColor" -> theme.primaryButtonColor,
      "primaryButtonLabelColor" -> theme.primaryButtonLabelColor,
      "primaryButtonHoverColor" -> theme.primaryButtonHoverColor,
      "primaryButtonActiveColor" -> theme.primaryButtonActiveColor,
      "secondaryButtonColor" -> theme.secondaryButtonColor,
      "secondaryButtonLabelColor" -> theme.secondaryButtonLabelColor,
      "secondaryButtonHoverColor" -> theme.secondaryButtonHoverColor,
      "secondaryButtonActiveColor" -> theme.secondaryButtonActiveColor,
      "welcomeLoginColor" -> theme.welcomeLoginColor,
      "welcomeLoginLabelColor" -> theme.welcomeLoginLabelColor,
      "welcomeOptionLabelColor" -> theme.welcomeOptionLabelColor,
      "alertInfoBackgroundColor" -> theme.alertInfoBackgroundColor,
      "alertInfoTextColor" -> theme.alertInfoTextColor,
      "alertInfoBorderColor" -> theme.alertInfoBorderColor
    )
  }

  def jsErrorMessages(texts: List[String], contentType: String): JsObject = {
    var json = jsTextArray(texts)
    json += ("success", JsBoolean(false))
    json += ("contentType", JsString(contentType))
    json
  }

  def jsServiceTestResult(result: ServiceTestResult): JsObject = {
    var json = JsonUtil.jsTextArray(result.errorMessages.getOrElse(List.empty))
    json = json + ("success", JsBoolean(result.success))
    json = json + ("contentType", JsString(result.contentType))
    json
  }

  def jsValue(value: String): JsObject = {
    Json.obj("value" -> value)
  }

  def jsTextArray(texts: Iterable[String]): JsObject = {
    var textArray = Json.arr()
    texts.foreach { text =>
      textArray = textArray.append(JsString(text))
    }
    val json = Json.obj(
      "texts" -> textArray
    )
    json
  }

  def jsMessages(texts: Iterable[String]): JsValue = {
    var json = Json.obj()
    if (texts.nonEmpty) {
      json = json + ("messages" -> JsonUtil.jsStringArray(texts))
    }
    json
  }

  def jsNumberArray(values: Iterable[Long]): JsArray = {
    JsArray(values.map(JsNumber(_)).toSeq)
  }

  def jsStringArray(values: Iterable[String]): JsArray = {
    JsArray(values.map(JsString(_)).toSeq)
  }

  def jsApiKeyInfo(apiKeyInfo: ApiKeyInfo): JsObject = {
    val json = Json.obj(
      "organisation" -> (if (apiKeyInfo.organisation.isDefined) apiKeyInfo.organisation.get else JsNull),
      "systems" -> jsApiKeySystemInfo(apiKeyInfo.systems),
      "specifications" -> jsApiKeySpecificationsInfo(apiKeyInfo.specifications),
      "statements" -> jsApiKeyStatementInfo(apiKeyInfo.statements)
    )
    json
  }

  private def jsApiKeyStatementInfo(statementMap: Map[Long, Set[String]]): JsArray = {
    var json = Json.arr()
    statementMap.foreach { entry =>
      json = json.append(Json.obj(
        "system" -> entry._1,
        "actors" -> Json.toJson(entry._2)
      ))
    }
    json
  }

  private def jsApiKeySystemInfo(systems: List[ApiKeySystemInfo]) = {
    var json = Json.arr()
    systems.foreach { system =>
      json = json.append(Json.obj(
        "id" -> system.id,
        "name" -> system.name,
        "key" -> system.key
      ))
    }
    json
  }

  private def jsApiKeySpecificationsInfo(specifications: List[ApiKeySpecificationInfo]) = {
    var json = Json.arr()
    specifications.foreach { specification =>
      json = json.append(Json.obj(
        "id" -> specification.id,
        "name" -> specification.name,
        "actors" -> jsApiKeyActorsInfo(specification.actors)
      ))
    }
    json
  }

  private def jsApiKeyActorsInfo(actors: List[ApiKeyActorInfo]) = {
    var json = Json.arr()
    actors.foreach { actor =>
      json = json.append(Json.obj(
        "id" -> actor.id,
        "name" -> actor.name,
        "key" -> actor.key,
        "testSuites" -> jsApiKeyTestSuiteInfo(actor.testSuites)
      ))
    }
    json
  }

  private def jsApiKeyTestSuiteInfo(testSuites: List[ApiKeyTestSuiteInfo]) = {
    var json = Json.arr()
    testSuites.foreach { testSuite =>
      json = json.append(Json.obj(
        "id" -> testSuite.id,
        "name" -> testSuite.name,
        "key" -> testSuite.key,
        "testCases" -> jsApiKeyTestCaseInfo(testSuite.testCases)
      ))
    }
    json
  }

  private def jsApiKeyTestCaseInfo(testCases: List[ApiKeyTestCaseInfo]) = {
    var json = Json.arr()
    testCases.foreach { testCase =>
      json = json.append(Json.obj(
        "id" -> testCase.id,
        "name" -> testCase.name,
        "key" -> testCase.key
      ))
    }
    json
  }

  def jsTestSessionLaunchInfo(sessions: Seq[TestSessionLaunchInfo]): JsObject = {
    var jsonItems = Json.arr()
    sessions.foreach{ item =>
      var session = Json.obj(
        "testSuite" -> item.testSuiteIdentifier,
        "testCase" -> item.testCaseIdentifier,
        "session" -> item.testSessionIdentifier
      )
      if (item.completed.isDefined) {
        session = session + ("completed" -> JsBoolean(item.completed.get))
      }
      jsonItems = jsonItems.append(session)
    }
    val json = Json.obj("createdSessions" -> jsonItems)
    json
  }

  def jsTestSessionStatusInfo(statusItems: Seq[TestSessionStatus]): JsObject = {
    var jsonItems = Json.arr()
    statusItems.foreach{ item =>
      var obj = Json.obj(
        "session" -> item.sessionId,
        "result" -> item.result,
        "startTime" -> TimeUtil.serializeTimestamp(item.startTime)
      )
      if (item.endTime.isDefined) {
        obj = obj.+("endTime", JsString(TimeUtil.serializeTimestamp(item.endTime.get)))
      }
      if (item.outputMessage.isDefined) {
        obj = obj.+("message", JsString(item.outputMessage.get))
      }
      if (item.logs.isDefined) {
        var logItems = Json.arr()
        item.logs.get.foreach { log =>
          logItems = logItems.append(JsString(log))
        }
        obj = obj.+("logs", logItems)
      }
      if (item.report.isDefined) {
        obj = obj.+("report", JsString(item.report.get))
      }
      jsonItems = jsonItems.append(obj)
    }
    val json = Json.obj("sessions" -> jsonItems)
    json
  }

  def jsUserJob(jobId: String): JsObject = {
    Json.obj("jobId" -> jobId)
  }

  def jsImportPreviewResult(pendingImportId: String, importItems: Iterable[ImportItem], languageMismatch: Option[ImportLanguageMismatch]): JsObject = {
    var json = Json.obj(
      "pendingImportId" -> pendingImportId,
      "importItems" -> jsImportItems(importItems)
    )
    languageMismatch.foreach { mismatch =>
      json = json.+("languageMismatch", Json.obj(
        "archiveLanguage" -> mismatch.archiveLanguage,
        "targetLanguage" -> mismatch.targetLanguage
      ))
    }
    json
  }

  def jsUpdateCounts(created: Int, updated: Int): JsObject = {
    val json = Json.obj(
      "created" -> created,
      "updated" -> updated
    )
    json
  }

  def jsImportItems(importItems: Iterable[ImportItem]): JsArray = {
    var json = Json.arr()
    importItems.foreach{ importItem =>
      json = json.append(jsImportItem(importItem))
    }
    json
  }

  def jsImportItem(importItem: ImportItem): JsObject = {
    val json = Json.obj(
      "name" -> (if(importItem.itemName.isDefined) importItem.itemName.get else JsNull),
      "type" -> importItem.itemType.id,
      "match" -> importItem.itemMatch.id,
      "target" -> (if(importItem.targetKey.isDefined) importItem.targetKey.get else JsNull),
      "source" -> (if(importItem.sourceKey.isDefined) importItem.sourceKey.get else JsNull),
      "children" -> jsImportItems(importItem.childrenItems)
    )
    json
  }

  def jsConformanceStatementItems(items: Iterable[ConformanceStatementItem]): JsArray = {
    var json = Json.arr()
    items.foreach { item =>
      json = json.append(jsConformanceStatementItem(item))
    }
    json
  }

  def jsConformanceStatementItem(item: ConformanceStatementItem): JsObject = {
    var json = Json.obj(
      "id" -> item.id,
      "itemType" -> item.itemType.id,
      "name" -> item.name,
      "order" -> item.displayOrder
    )
    if (item.description.nonEmpty && item.description.get.nonEmpty) {
      json = json +("description" -> JsString(item.description.get))
    }
    if (item.itemType == ConformanceStatementItemType.ACTOR && !item.actorToShow) {
      json = json + ("hidden" -> JsBoolean(true))
    }
    if (item.items.nonEmpty) {
      json = json +("items" -> jsConformanceStatementItems(item.items.get))
    }
    if (item.results.isDefined) {
      json = json +("results" -> Json.obj(
          "updateTime" -> (if (item.results.get.updateTime.isDefined) TimeUtil.serializeTimestamp(item.results.get.updateTime.get) else JsNull),
          "undefined" -> item.results.get.undefinedTests,
          "failed" -> item.results.get.failedTests,
          "completed" -> item.results.get.completedTests,
          "undefinedOptional" -> item.results.get.undefinedOptionalTests,
          "failedOptional" -> item.results.get.failedOptionalTests,
          "completedOptional" -> item.results.get.completedOptionalTests,
          "undefinedToConsider" -> item.results.get.undefinedTestsToConsider,
          "failedToConsider" -> item.results.get.failedTestsToConsider,
          "completedToConsider" -> item.results.get.completedTestsToConsider
        )
      )
    }
    json
  }

  def jsCommunityResources(resources: Iterable[CommunityResources]): JsArray = {
    var json = Json.arr()
    resources.foreach { resource =>
      json = json.append(jsCommunityResource(resource))
    }
    json
  }

  def jsCommunityResource(resource: CommunityResources): JsObject = {
    val json = Json.obj(
      "id" -> resource.id,
      "name" -> resource.name,
      "description" -> (if(resource.description.isDefined) resource.description.get else JsNull),
      "reference" -> pathForResource(resource),
      "community" -> resource.community
    )
    json
  }

  private def pathForResource(resource: CommunityResources): String = {
    if (resource.community == Constants.DefaultCommunityId) {
      "systemResources/" + resource.name
    } else {
      "resources/" + resource.name
    }
  }

  def jsTestSuite(suite: TestSuites, specificationIds: Option[List[Long]], withDocumentation: Boolean, withSpecReference: Boolean): JsObject = {
    var json = Json.obj(
      "id"                -> suite.id,
      "identifier"        -> suite.identifier,
      "sname"             -> suite.shortname,
      "fname"             -> suite.fullname,
      "version"           -> suite.version,
      "order"             -> suite.order,
      "specifications"    -> toJsArray(specificationIds),
      "authors"           -> (if(suite.authors.isDefined) suite.authors.get else JsNull),
      "description"       -> (if(suite.description.isDefined) suite.description.get else JsNull),
      "keywords"          -> (if(suite.keywords.isDefined) suite.keywords.get else JsNull),
      "modificationDate"  -> (if(suite.modificationDate.isDefined) suite.modificationDate.get else JsNull),
      "originalDate"      -> (if(suite.originalDate.isDefined) suite.originalDate.get else JsNull),
      "hasDocumentation"  -> suite.hasDocumentation,
      "shared"            -> suite.shared,
      "documentation"     -> (if(withDocumentation && suite.documentation.isDefined) suite.documentation else JsNull),
    )
    if (withSpecReference) {
      if (suite.specReference.isDefined) json = json + ("specReference" -> JsString(suite.specReference.get))
      if (suite.specDescription.isDefined) json = json + ("specDescription" -> JsString(suite.specDescription.get))
      if (suite.specLink.isDefined) json = json + ("specLink" -> JsString(suite.specLink.get))
    }
    json
  }

  def jsSystemConfigurationEndpoints(endpoints: List[SystemConfigurationEndpoint], addValues: Boolean, isAdmin: Boolean): JsArray = {
    var json = Json.arr()
    endpoints.foreach{ endpoint =>
      json = json.append(jsSystemConfigurationEndpoint(endpoint, addValues, isAdmin))
    }
    json
  }

  def jsSystemConfigurationEndpoint(endpoint: SystemConfigurationEndpoint, addValues: Boolean, isAdmin: Boolean): JsObject = {
    val json = Json.obj(
      "id" -> endpoint.endpoint.id,
      "name" -> endpoint.endpoint.name,
      "description" -> (if(endpoint.endpoint.desc.isDefined) endpoint.endpoint.desc.get else JsNull),
      "parameters" -> jsSystemConfigurationParameters(endpoint.endpointParameters, addValues, isAdmin)
    )
    json
  }

  def jsSystemConfigurationParameters(parameters: Option[List[SystemConfigurationParameter]], addValues: Boolean, isAdmin: Boolean): JsArray = {
    var json = Json.arr()
    if (parameters.isDefined) {
      parameters.get.foreach{ parameter =>
        json = json.append(jsSystemConfigurationParameter(parameter, addValues, isAdmin))
      }
    }
    json
  }

  def jsSystemConfigurationParameter(parameter: SystemConfigurationParameter, addValues: Boolean, isAdmin: Boolean): JsObject = {
    var json = jsParameter(parameter.parameter)
    json = json.+("configured" -> JsBoolean(parameter.configured))
    if (addValues && parameter.config.isDefined) {
      if (parameter.parameter.kind != PropertyKind.SECRET) {
        json = json.+("value" -> JsString(parameter.config.get.value))
        if (parameter.parameter.kind == PropertyKind.BINARY) {
          if (parameter.config.get.contentType.isDefined) {
            json = json.+("mimeType" -> JsString(parameter.config.get.contentType.get))
          }
        }
      }
    }
    json
  }

  def jsSearchResult[T](result: SearchResult[T], dataFn: Iterable[T] => JsArray): JsObject = {
    var json = Json.obj(
      "data" -> dataFn.apply(result.data),
      "count" -> result.count
    )
    if (result.extraPropertyProvider.isDefined) {
      result.extraPropertyProvider.get.apply().foreach { entry =>
        json = json + (entry._1 -> entry._2)
      }
    }
    json
  }

  def jsTestSuitesList(list: Iterable[TestSuites]): JsArray = {
    var json = Json.arr()
    list.foreach { testSuite =>
      json = json.append(jsTestSuite(testSuite, None, withDocumentation = false, withSpecReference = false))
    }
    json
  }

  def jsTestSuiteTestCases(testCases: Iterable[TestCases]): JsArray = {
    jsTestCasesList(testCases, withSpecReference = true, withTags = true)
  }

  def jsTestSuite(testSuite: TestSuite, withDocumentation: Boolean, withSpecReference: Boolean, withGroups: Boolean, withTags: Boolean): JsObject = {
    var obj: JsObject = jsTestSuite(testSuite.toCaseObject, testSuite.specifications, withDocumentation, withSpecReference)
    if (testSuite.testCases.isDefined) {
      obj = obj ++ Json.obj("testCases" -> jsTestCasesList(testSuite.testCases.get, withSpecReference, withTags))
    } else {
      obj = obj ++ Json.obj("testCases" -> JsNull)
    }
    if (withGroups && testSuite.testCaseGroups.isDefined) {
      obj = obj ++ Json.obj("testCaseGroups" -> jsTestCaseGroups(testSuite.testCaseGroups.get))
    }
    obj
  }

  def jsTestSuiteList(testSuites: Iterable[TestSuite]): JsArray = {
    var json = Json.arr()
    testSuites.foreach { testSuite =>
      json = json.append(jsTestSuite(testSuite, withDocumentation = false, withSpecReference = false, withGroups = false, withTags = false))
    }
    json
  }

  def jsEndpoint(endpoint: Endpoint, parameterTranslations: Option[EntityTranslations[String]] = None): JsObject = {
		val json = Json.obj(
			"id" -> endpoint.id,
			"name" -> endpoint.name,
			"description" -> (if(endpoint.desc.isDefined) endpoint.desc.get else JsNull),
			"actor" -> (if(endpoint.actor.isDefined) jsActor(endpoint.actor.get) else JsNull),
			"parameters" -> {
				var json = Json.arr()
				endpoint.parameters match {
					case Some(parameters) => parameters.foreach { parameter =>
						json = json.append(jsParameter(parameter, parameterTranslations))
					}
					case None => JsNull
				}
				json
			}
		)
		json
	}

	def jsEndpoints(list: List[Endpoint], parameterTranslations: Option[EntityTranslations[String]] = None): JsArray = {
		var json = Json.arr()
		list.foreach { endpoint =>
			json = json.append(jsEndpoint(endpoint, parameterTranslations))
		}
		json
	}

	/**
	 * @param translations If provided (for editing), the translations of the parameters by parameter ID are included.
	 */
	def jsParameter(parameter: Parameters, translations: Option[EntityTranslations[String]] = None): JsObject = {
		var json = Json.obj(
			"id" -> parameter.id,
			"name" -> parameter.name,
      "testKey" -> parameter.testKey,
			"desc" -> (if (parameter.desc.isDefined) parameter.desc.get else JsNull),
			"use" -> parameter.use,
			"kind" -> parameter.kind,
      "adminOnly" -> parameter.adminOnly,
      "notForTests" -> parameter.notForTests,
      "hidden" -> parameter.hidden,
      "allowedValues" -> (if (parameter.allowedValues.isDefined) parameter.allowedValues.get else JsNull),
      "dependsOn" -> (if (parameter.dependsOn.isDefined) parameter.dependsOn.get else JsNull),
      "dependsOnValue" -> (if (parameter.dependsOnValue.isDefined) parameter.dependsOnValue.get else JsNull),
      "defaultValue" -> (if (parameter.defaultValue.isDefined) parameter.defaultValue.get else JsNull),
			"endpoint" -> parameter.endpoint
		)
		if (translations.isDefined) {
			val allowedValues = AllowedValueTranslations.parseAllowedValues(parameter.allowedValues).map(_.key)
			val editable = AllowedValueTranslations.toEditable(translations.get.getOrElse(parameter.id.toString, Map.empty), allowedValues)
			json = json + ("translations" -> jsDataTranslations(editable))
		}
		json
	}

	def jsParameters(list: List[Parameters]): JsArray = {
		var json = Json.arr()
		list.foreach { parameter =>
			json = json.append(jsParameter(parameter))
		}
		json
	}

  def jsPropertyDocumentation(organisation: Option[String], system: Option[String]): JsObject = {
    Json.obj(
      "organisation" -> (if (organisation.isDefined) organisation.get else JsNull),
      "system" -> (if (system.isDefined) system.get else JsNull)
    )
  }

  /**
   * @param translations If provided (for editing), the translations of the parameters by parameter ID are included.
   */
  def jsOrganisationParameters(list: List[OrganisationParameters], translations: Option[EntityTranslations[String]] = None): JsArray = {
    var json = Json.arr()
    list.foreach { parameter =>
      json = json.append(jsOrganisationParameter(parameter, translations))
    }
    json
  }

  def jsOrganisationParameter(parameter: OrganisationParameters, translations: Option[EntityTranslations[String]] = None): JsObject = {
    var json = Json.obj(
      "id" -> parameter.id,
      "name" -> parameter.name,
      "testKey" -> parameter.testKey,
      "desc" -> (if (parameter.description.isDefined) parameter.description.get else JsNull),
      "use" -> parameter.use,
      "kind" -> parameter.kind,
      "adminOnly" -> parameter.adminOnly,
      "notForTests" -> parameter.notForTests,
      "inExports" -> parameter.inExports,
      "inSelfRegistration" -> parameter.inSelfRegistration,
      "hidden" -> parameter.hidden,
      "allowedValues" -> (if (parameter.allowedValues.isDefined) parameter.allowedValues.get else JsNull),
      "dependsOn" -> (if (parameter.dependsOn.isDefined) parameter.dependsOn.get else JsNull),
      "dependsOnValue" -> (if (parameter.dependsOnValue.isDefined) parameter.dependsOnValue.get else JsNull),
      "defaultValue" -> (if (parameter.defaultValue.isDefined) parameter.defaultValue.get else JsNull),
      "community" -> parameter.community
    )
    if (translations.isDefined) {
      json = json + ("translations" -> jsDataTranslations(AllowedValueTranslations.toEditable(translations.get.getOrElse(parameter.id.toString, Map.empty), AllowedValueTranslations.parseAllowedValues(parameter.allowedValues).map(_.key))))
    }
    json
  }

  /**
   * @param translations If provided (for editing), the translations of the parameters by parameter ID are included.
   */
  def jsSystemParameters(list: List[SystemParameters], translations: Option[EntityTranslations[String]] = None): JsArray = {
    var json = Json.arr()
    list.foreach { parameter =>
      json = json.append(jsSystemParameter(parameter, translations))
    }
    json
  }

  def jsSystemParameter(parameter: SystemParameters, translations: Option[EntityTranslations[String]] = None): JsObject = {
    var json = Json.obj(
      "id" -> parameter.id,
      "name" -> parameter.name,
      "testKey" -> parameter.testKey,
      "desc" -> (if (parameter.description.isDefined) parameter.description.get else JsNull),
      "use" -> parameter.use,
      "kind" -> parameter.kind,
      "adminOnly" -> parameter.adminOnly,
      "notForTests" -> parameter.notForTests,
      "inExports" -> parameter.inExports,
      "hidden" -> parameter.hidden,
      "allowedValues" -> (if (parameter.allowedValues.isDefined) parameter.allowedValues.get else JsNull),
      "dependsOn" -> (if (parameter.dependsOn.isDefined) parameter.dependsOn.get else JsNull),
      "dependsOnValue" -> (if (parameter.dependsOnValue.isDefined) parameter.dependsOnValue.get else JsNull),
      "defaultValue" -> (if (parameter.defaultValue.isDefined) parameter.defaultValue.get else JsNull),
      "community" -> parameter.community
    )
    if (translations.isDefined) {
      json = json + ("translations" -> jsDataTranslations(AllowedValueTranslations.toEditable(translations.get.getOrElse(parameter.id.toString, Map.empty), AllowedValueTranslations.parseAllowedValues(parameter.allowedValues).map(_.key))))
    }
    json
  }


  /**
   * Converts a User object into Play!'s JSON notation.
   * Does not support cross object conversion
   * @param user User object to be converted
   * @return JsObject
   */
  def jsUser(user:Users):JsObject = {
    val json = Json.obj(
      "id"    -> user.id,
      "name"  -> (
        if (Configurations.AUTHENTICATION_SSO_ENABLED) {
          if (user.ssoStatus == Enums.UserSSOStatus.NotLinked.id.toShort) {
            JsNull
          } else {
            user.name
          }
        } else {
          user.name
        }
      ),
      "email" -> (
        if (Configurations.AUTHENTICATION_SSO_ENABLED) {
          if (user.ssoStatus == Enums.UserSSOStatus.NotMigrated.id.toShort) {
            user.email
          } else {
            user.ssoEmail
          }
        } else {
          user.email
        }),
      "role"  -> user.role,
      "onetime" -> (
        if (Configurations.AUTHENTICATION_SSO_ENABLED) {
          false
        } else {
          user.onetimePassword
        }
      ),
      "ssoStatus" -> user.ssoStatus
    )
    json
  }

  def jsSystemConfigurations(configs: Iterable[SystemConfigurationsWithEnvironment]): JsArray = {
    var json = Json.arr()
    configs.foreach { config =>
      json = json.append(jsSystemConfiguration(config))
    }
    json
  }

  def jsSystemConfiguration(config: SystemConfigurationsWithEnvironment):JsObject = {
    var json = Json.obj(
      "name"    -> config.config.name,
      "default" -> config.defaultSetting,
      "environment" -> config.environmentSetting
    )
    if (config.config.parameter.isDefined) {
      if (config.config.name == Constants.EmailSettings) {
        // Make sure the SMTP password is not included.
        json = json + ("parameter" -> JsString(jsEmailSettings(parseJsEmailSettings(config.config.parameter.get)).toString()))
      } else {
        json = json + ("parameter" -> JsString(config.config.parameter.get))
      }
    }
    json
  }

  /**
   * Converts a List of Users into Play!'s JSON notation
   * Does not support cross object conversion
   * @param list List of Users to be convert
   * @return JsArray
   */
  def jsUsers(list: Iterable[Users]):JsArray = {
    var json = Json.arr()
    list.foreach{ user =>
      json = json.append(jsUser(user))
    }
    json
  }

  def jsUserAccounts(list:List[UserAccount]):JsArray = {
    var json = Json.arr()
    list.foreach{ userAccount =>
      json = json.append(jsUserAccount(userAccount))
    }
    json
  }

  def jsUserAccount(userAccount:UserAccount):JsObject = {
    val json = Json.obj(
      "id"    -> userAccount.user.id,
      "name"  -> userAccount.user.name,
      "email" -> userAccount.user.email,
      "role"  -> userAccount.user.role,
      "organisationId" -> userAccount.organisation.id,
      "organisationShortName" -> userAccount.organisation.shortname,
      "organisationFullName" -> userAccount.organisation.fullname,
      "organisationIsAdmin" -> userAccount.organisation.adminOrganization,
      "communityId" -> userAccount.community.id,
      "communityShortName" -> userAccount.community.shortname,
      "communityFullName" -> userAccount.community.fullname
    )
    json
  }

  def jsActualUserInfo(userInfo: ActualUserInfo):JsObject = {
    val json = Json.obj(
      "uid" -> userInfo.uid,
      "email" -> userInfo.email,
      "name" -> userInfo.name,
      "accounts" -> jsUserAccounts(userInfo.accounts)
    )
    json
  }

  /**
   * Converts an Organization object into Play!'s JSON notation.
   * Does not support cross object conversion
   * @param organization Organization object to be converted
   * @return JsObject
   */
  def jsOrganization(organization:Organizations):JsObject = {
    val json = Json.obj(
      "id"    -> organization.id,
      "sname" -> organization.shortname,
      "fname" -> organization.fullname,
      "type"  -> organization.organizationType,
      "landingPage" -> (if(organization.landingPage.isDefined) organization.landingPage.get else JsNull),
      "legalNotice" -> (if(organization.legalNotice.isDefined) organization.legalNotice.get else JsNull),
      "errorTemplate" -> (if(organization.errorTemplate.isDefined) organization.errorTemplate.get else JsNull),
      "template" -> organization.template,
      "templateName" -> (if(organization.templateName.isDefined) organization.templateName.get else JsNull),
      "community" -> organization.community,
      "adminOrganization" -> organization.adminOrganization,
      "selfRegistrationToken" -> (if(organization.selfRegToken.isDefined) organization.selfRegToken.get else JsNull),
      "selfRegistrationDefault" -> organization.selfRegDefault
    )
    json
  }

  def jsUserPreferences(preferences: UserPreferenceBase):JsObject = {
    Json.obj(
      "menuCollapsed"       -> preferences.menuCollapsed,
      "statementsCollapsed" -> preferences.statementsCollapsed,
      "pageSize"            -> preferences.pageSize,
      "homePageType"        -> preferences.homePageType,
      "ownSessions"         -> preferences.ownSessions,
      "allSessions"         -> preferences.allSessions,
      "statementsListView"  -> preferences.statementsListView,
      "messagesSplitView"   -> preferences.messagesSplitView
    )
  }

  /**
   * Converts a List of Organizations into Play!'s JSON notation
   * Does not support cross object conversion
   * @param list List of Organizations to be convert
   * @return JsArray
   */
  def jsOrganizations(list: Iterable[Organizations]):JsArray = {
    var json = Json.arr()
    list.foreach{ organization =>
      json = json.append(jsOrganization(organization))
    }
    json
  }

  /**
   * Converts a System object into Play!'s JSON notation.
   * Does not support cross object conversion
   * @param system System object to be converted
   * @return JsObject
   */
  def jsSystem(system:Systems):JsObject = {
    val json = Json.obj(
      "id"    -> system.id,
      "sname" -> system.shortname,
      "fname" -> system.fullname,
      "description" -> (if(system.description.isDefined) system.description.get else JsNull),
      "version" -> (if(system.version.isDefined) system.version.get else JsNull),
      "apiKey" -> system.apiKey,
      "owner" -> system.owner
    )
    json
  }

  /**
   * Converts a List of Systems into Play!'s JSON notation
   * Does not support cross object conversion
   * @param list List of Systems to be converted
   * @return JsArray
   */
  def jsSystems(list: Iterable[Systems]):JsArray = {
    jsSystems(list, None)
  }

  def jsSystems(list: Iterable[Systems], systemsWithTests: Option[Set[Long]]):JsArray = {
    var json = Json.arr()
    list.foreach{ system =>
      var systemJson = jsSystem(system)
      if (systemsWithTests.isDefined) {
        systemJson = systemJson + ("hasTests" -> JsBoolean(systemsWithTests.get.contains(system.id)))
      }
      json = json.append(systemJson)
    }
    json
  }

  def jsBinaryMetadata(mimeType: String, extension: String):JsObject = {
    val json = Json.obj(
      "mimeType"    -> mimeType,
      "extension" -> extension
    )
    json
  }

  def jsCommunitiesLimited(list: Iterable[CommunityLimited]):JsArray = {
    var json = Json.arr()
    list.foreach{ community =>
      json = json.append(jsCommunityLimited(community))
    }
    json
  }

  def jsCommunities(list:List[Communities]):JsArray = {
    var json = Json.arr()
    list.foreach{ community =>
      json = json.append(jsCommunity(community, includeAdminInfo = true))
    }
    json
  }

  def jsCommunityLimited(community: CommunityLimited): JsObject = {
    var json = Json.obj(
      "id"    -> community.id,
      "sname" -> community.shortname,
      "fname" -> community.fullname
    )
    if (community.tags.isDefined) {
      json = json.+("tags" -> jsTags(community.tags.get))
    }
    json
  }

  def jsCommunity(community:Communities, includeAdminInfo: Boolean, selfRegDefaultOrganisation: Option[Organizations] = None):JsObject = {
    var json = Json.obj(
      "id"    -> community.id,
      "sname" -> community.shortname,
      "fname" -> community.fullname,
      "allowCertificateDownload" -> community.allowCertificateDownload,
      "allowCertificateDownloadAnyStatus" -> community.allowCertificateDownloadAnyStatus,
      "allowStatementManagement" -> community.allowStatementManagement,
      "allowSystemManagement" -> community.allowSystemManagement,
      "allowPostTestOrganisationUpdates" -> community.allowPostTestOrganisationUpdates,
      "allowPostTestSystemUpdates" -> community.allowPostTestSystemUpdates,
      "allowPostTestStatementUpdates" -> community.allowPostTestStatementUpdates,
      "allowAutomationApi" -> community.allowAutomationApi,
      "allowCommunityView" -> community.allowCommunityView,
      "allowUserManagement" -> community.allowUserManagement,
      "allowXmlReports" -> community.allowXmlReports,
      "allowObsoleteSessionDeletion" -> community.allowObsoleteSessionDeletion,
      "allowAdminSenderNames" -> community.allowAdminSenderNames,
      "allowOrganisationSenderNames" -> community.allowOrganisationSenderNames,
      "allowInternalMessages" -> community.allowInternalMessages,
      "allowSessionComments" -> community.allowSessionComments,
      "allowOrganisationMessages" -> community.allowOrganisationMessages,
      "domainId" -> community.domain,
      // The additional (non-default) languages enabled for the community.
      "languages" -> CommunityLanguages.parse(community.languages)
    )
    if (includeAdminInfo) {
      json = json.+("email" -> (if (community.supportEmail.isDefined) JsString(community.supportEmail.get) else JsNull))
      json = json.+("selfRegType" -> JsNumber(community.selfRegType))
      json = json.+("selfRegRestriction" -> JsNumber(community.selfRegRestriction))
      json = json.+("selfRegToken" -> (if(community.selfRegToken.isDefined) JsString(community.selfRegToken.get) else JsNull))
      json = json.+("selfRegTokenHelpText" -> (if(community.selfRegTokenHelpText.isDefined) JsString(community.selfRegTokenHelpText.get) else JsNull))
      json = json.+("selfRegNotification" -> JsBoolean(community.selfRegNotification))
      json = json.+("selfRegForceTemplateSelection" -> JsBoolean(community.selfRegForceTemplateSelection))
      json = json.+("selfRegForceRequiredProperties" -> JsBoolean(community.selfRegForceRequiredProperties))
      json = json.+("selfRegForceOrganisationTokenInput" -> JsBoolean(community.selfRegForceOrganisationTokenInput))
      json = json.+("selfRegJoinExisting" -> JsBoolean(community.selfRegJoinExisting))
      json = json.+("selfRegJoinAsAdmin" -> JsBoolean(community.selfRegJoinAsAdmin))
      if (selfRegDefaultOrganisation.isDefined) {
        json = json.+("selfRegDefaultOrganisation" -> jsOrganization(selfRegDefaultOrganisation.get))
      }
      json = json.+("description" -> (if(community.description.isDefined) JsString(community.description.get) else JsNull))
      json = json.+("interactionNotification" -> JsBoolean(community.interactionNotification))
      if (Configurations.AUTOMATION_API_ENABLED) {
        json = json.+("apiKey" -> JsString(community.apiKey))
      }
      if (community.tags.isDefined) {
        json = json.+("tags" -> jsTags(community.tags.get))
      }
    }
    json = json.+("selfRegAllowOrganisationTokens" -> JsBoolean(community.selfRegAllowOrganisationTokens))
    json = json.+("selfRegAllowOrganisationTokenManagement" -> JsBoolean(community.selfRegAllowOrganisationTokenManagement))
    json
  }

  /**
   * The properties of the non-admin view of a community (see jsCommunity) that differ between the community's
   * previous and updated state, to be pushed to connected users (see ServerEventManager.publishCommunityUpdate).
   * If the community's domain changed the new domain (or null) is also included.
   */
  def jsCommunityChanges(previous: Communities, updated: Communities, updatedDomain: Option[Domain]): JsObject = {
    val before = jsCommunity(previous, includeAdminInfo = false)
    val after = jsCommunity(updated, includeAdminInfo = false)
    var changes = JsObject(after.fields.filter { case (key, value) => !before.fields.contains((key, value)) })
    if (previous.domain != updated.domain) {
      changes = changes ++ Json.obj("domain" -> updatedDomain.map(jsDomain(_, withApiKeys = false, withTags = false)).getOrElse[JsValue](JsNull))
    }
    changes
  }

  def jsCommunityInfoForLogin(communityInfo: CommunityInfoForLogin): JsObject = {
    var json = serializeCommunity(communityInfo.community, Some(communityInfo.labels), includeAdminInfo = false)
    if (communityInfo.statementDocumentationReportEnabled) {
      json = json.+("statementDocumentationReportEnabled" -> JsBoolean(communityInfo.statementDocumentationReportEnabled))
    }
    json = json.+("testFlags" -> jsTestFlagsForUser(communityInfo.testFlags, communityInfo.isAdmin, communityInfo.testFlagTranslations))
    withTranslations(json, communityInfo.translations)
  }

  def serializeCommunity(community:Community, labels: Option[List[CommunityLabels]], includeAdminInfo: Boolean): JsObject = {
    var jCommunity:JsObject = jsCommunity(community.toCaseObject, includeAdminInfo, community.defaultSelfRegOrganisation)
    if (community.domain.isDefined){
      jCommunity = jCommunity ++ Json.obj("domain" -> jsDomain(community.domain.get, withApiKeys = false, withTags = false))
    } else{
      jCommunity = jCommunity ++ Json.obj("domain" -> JsNull)
    }
    if (community.defaultUserPreferences.isDefined && includeAdminInfo) {
      jCommunity = jCommunity ++ Json.obj("preferences" -> jsUserPreferences(community.defaultUserPreferences.get))
    }
    if (labels.isDefined) {
      jCommunity = jCommunity ++ Json.obj("labels" -> jsCommunityLabels(labels.get))
    }
    jCommunity
  }

  /**
   * Converts a Domain object into Play!'s JSON notation.
   * @param domain Domain object to be converted
   * @return JsObject
   */
  def jsDomain(domain:Domain, withApiKeys: Boolean, withTags: Boolean):JsObject = {
    var json = Json.obj(
      "id" -> domain.id,
      "sname" -> domain.shortname,
      "fname" -> domain.fullname,
      "description" -> domain.description,
      "reportMetadata" -> domain.reportMetadata
    )
    if (withApiKeys && Configurations.AUTOMATION_API_ENABLED) {
      json = json.+("apiKey" -> JsString(domain.apiKey))
    }
    if (withTags && domain.tags.isDefined) {
      json = json.+("tags" -> jsTags(domain.tags.get))
    }
    json
  }

  def jsTestServicesWithParameters(list: Iterable[TestServiceWithParameter]):JsArray = {
    var json = Json.arr()
    list.foreach{ service =>
      json = json.append(jsTestServiceWithParameter(service))
    }
    json
  }

  def jsTestServiceWithParameter(service: TestServiceWithParameter): JsObject = {
    Json.obj(
      "service" -> jsTestService(service.service),
      "parameter" -> jsDomainParameter(service.parameter)
    )
  }

  def jsTestService(service: TestService): JsObject = {
    var json = Json.obj(
      "id" -> service.id,
      "identifier" -> service.identifier,
      "version" -> service.version,
      "serviceType" -> service.serviceType,
      "apiType" -> service.apiType,
      "parameter" -> service.parameter,
      // Passwords are never sent to the UI
      "authBasicUsername" -> service.authBasicUsername,
      "authTokenUsername" -> service.authTokenUsername,
      "authTokenPasswordType" -> service.authTokenPasswordType,
      "authHttpHeaderName" -> service.authHttpHeaderName,
      "monitor" -> service.monitorHealth
    )
    if (Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED) {
      json = json.+("apiKey" -> JsString(service.apiKey))
    }
    json
  }

  def jsTestServicesBasicInfo(list: Iterable[TestServiceBasicInfo]):JsArray = {
    var json = Json.arr()
    list.foreach{ service =>
      json = json.append(jsTestServiceBasicInfo(service))
    }
    json
  }

  def jsTestServiceBasicInfo(service: TestServiceBasicInfo): JsObject = {
    Json.obj(
      "id" -> service.id,
      "serviceType" -> service.serviceType,
      "serviceName" -> service.serviceName,
      "domainName" -> service.domainName,
      "domainId" -> service.domainId
    )
  }

  def jsDomainParameters(list: Iterable[DomainParameter]):JsArray = {
    var json = Json.arr()
    list.foreach{ parameter =>
      json = json.append(jsDomainParameter(parameter))
    }
    json
  }

  def jsDomainParameter(domainParameter:DomainParameter):JsObject = {
    var valueToUse = ""
    if (domainParameter.kind == PropertyKind.SIMPLE && domainParameter.value.isDefined) {
      valueToUse = domainParameter.value.get
    }
    val json = Json.obj(
      "id" -> domainParameter.id,
      "name" -> domainParameter.name,
      "description" -> domainParameter.desc,
      "kind" -> domainParameter.kind,
      "inTests" -> domainParameter.inTests,
      "isTestService" -> domainParameter.isTestService,
      "contentType" -> (if(domainParameter.contentType.isDefined) JsString(domainParameter.contentType.get) else JsNull),
      "value" -> valueToUse
    )
    json
  }

  /**
   * Converts a List of Domains into Play!'s JSON notation
   * @param list List of Domains to be converted
   * @return JsArray
   */
  def jsDomains(list: Iterable[Domain], withApiKeys: Boolean, withTags: Boolean):JsArray = {
    var json = Json.arr()
    list.foreach{ domain =>
      json = json.append(jsDomain(domain, withApiKeys, withTags))
    }
    json
  }

  def jsCommunityDomains(domains: List[Domain], linkedDomain: Option[Long]): JsObject = {
    var json = Json.obj(
      "domains" -> jsDomains(domains, withApiKeys = false, withTags = false)
    )
    if (linkedDomain.isDefined) {
      json = json + ("linkedDomain" -> JsNumber(linkedDomain.get))
    }
    json
  }

  def jsFileReference(dataURL: String, mimeType: String): JsObject = {
    Json.obj(
      "dataAsDataURL" -> dataURL,
      "mimeType" -> mimeType
    )
  }

  /**
   * Converts a Specification object into Play!'s JSON notation.
   * @param spec Specification object to be converted
   * @return JsObject
   */
  def jsSpecification(spec:Specifications, withApiKeys:Boolean = false, badgeStatus: Option[(BadgeStatus, BadgeStatus)] = None, documentation: Option[String] = None) : JsObject = {
    var json = Json.obj(
      "id"      -> spec.id,
      "sname"   -> spec.shortname,
      "fname"   -> spec.fullname,
      "description" -> (if(spec.description.isDefined) spec.description.get else JsNull),
      "reportMetadata" -> (if(spec.reportMetadata.isDefined) spec.reportMetadata.get else JsNull),
      "hidden" -> spec.hidden,
      "archived" -> spec.archived,
      "domain"  -> spec.domain,
      "group" -> spec.group,
      "order" -> spec.displayOrder
    )
    if (withApiKeys && Configurations.AUTOMATION_API_ENABLED) {
      json = json.+("apiKey" -> JsString(spec.apiKey))
    }
    if (badgeStatus.isDefined) {
      json = json.+("badges" -> jsBadgeStatus(badgeStatus.get._1, badgeStatus.get._2))
    }
    if (documentation.isDefined) {
      json = json.+("documentation" -> JsString(documentation.get))
    }
    json
  }

  private def jsBadgeStatus(badgeStatus: BadgeStatus, badgeStatusForReport: BadgeStatus): JsObject = {
    Json.obj(
      "success" -> Json.obj(
        "enabled" -> badgeStatus.success.isDefined,
        "nameToShow" -> (if (badgeStatus.success.isDefined) badgeStatus.success.get else JsNull)
      ),
      "failure" -> Json.obj(
        "enabled" -> badgeStatus.failure.isDefined,
        "nameToShow" -> (if (badgeStatus.failure.isDefined) badgeStatus.failure.get else JsNull)
      ),
      "other" -> Json.obj(
        "enabled" -> badgeStatus.other.isDefined,
        "nameToShow" -> (if (badgeStatus.other.isDefined) badgeStatus.other.get else JsNull)
      ),
      "successForReport" -> Json.obj(
        "enabled" -> badgeStatusForReport.success.isDefined,
        "nameToShow" -> (if (badgeStatusForReport.success.isDefined) badgeStatusForReport.success.get else JsNull)
      ),
      "failureForReport" -> Json.obj(
        "enabled" -> badgeStatusForReport.failure.isDefined,
        "nameToShow" -> (if (badgeStatusForReport.failure.isDefined) badgeStatusForReport.failure.get else JsNull)
      ),
      "otherForReport" -> Json.obj(
        "enabled" -> badgeStatusForReport.other.isDefined,
        "nameToShow" -> (if (badgeStatusForReport.other.isDefined) badgeStatusForReport.other.get else JsNull)
      )
    )
  }

  def jsSpecificationGroup(group: SpecificationGroups, withApiKeys: Boolean): JsObject = {
    var json = Json.obj(
      "id" -> group.id,
      "sname" -> group.shortname,
      "fname" -> group.fullname,
      "description" -> (if (group.description.isDefined) group.description.get else JsNull),
      "reportMetadata" -> (if (group.reportMetadata.isDefined) group.reportMetadata.get else JsNull),
      "domain" -> group.domain,
      "order" -> group.displayOrder
    )
    if (withApiKeys && Configurations.AUTOMATION_API_ENABLED) {
      json = json.+("apiKey" -> JsString(group.apiKey))
    }
    json
  }

  def jsSpecificationSearchResults(list: Iterable[Specifications]):JsArray = {
    jsSpecifications(list)
  }

  /**
   * Converts a List of Specifications into Play!'s JSON notation
   * @return JsArray
   */
  def jsSpecifications(list:Iterable[Specifications], withApiKeys:Boolean = false):JsArray = {
    var json = Json.arr()
    list.foreach{ spec =>
      json = json.append(jsSpecification(spec, withApiKeys, None))
    }
    json
  }

  def jsSpecificationsWithoutApiKeys(list:Iterable[Specifications]):JsArray = {
    jsSpecifications(list)
  }

  def jsDomainSpecifications(specs: Iterable[DomainSpecification]): JsArray = {
    var json = Json.arr()
    specs.foreach{ spec =>
      json = json.append(jsDomainSpecification(spec))
    }
    json
  }

  def jsDomainSpecification(spec: DomainSpecification): JsObject = {
    var json = Json.obj(
      "id" -> spec.id,
      "sname" -> spec.sname,
      "fname"   -> spec.fname,
      "hidden" -> spec.hidden,
      "group" -> spec.group,
      "archived" -> spec.archived,
      "domain"  -> spec.domain,
      "order" -> spec.displayOrder
    )
    if (spec.description.isDefined) {
      json = json + ("description" -> JsString(spec.description.get))
    }
    if (spec.groupId.isDefined) {
      json = json + ("groupId" -> JsNumber(spec.groupId.get))
    }
    if (spec.options.exists(_.nonEmpty)) {
      json = json + ("options" -> jsDomainSpecifications(spec.options.get))
    }
    json
  }

  def jsSpecificationGroups(list: Iterable[SpecificationGroups]): JsArray = {
    var json = Json.arr()
    list.foreach { group =>
      json = json.append(jsSpecificationGroup(group, withApiKeys = false))
    }
    json
  }

  /**
   * Converts a Actor object into Play!'s JSON notation.
   * @param actor Actor object to be converted
   * @return JsObject
   */
  def jsActor(actor:Actors) : JsObject = {
    val json = Json.obj(
      "id" -> actor.id,
      "actorId" -> actor.actorId,
      "name"   -> actor.name,
      "description" -> (if(actor.description.isDefined) actor.description.get else JsNull),
      "reportMetadata" -> (if(actor.reportMetadata.isDefined) actor.reportMetadata.get else JsNull),
      "default" -> (if(actor.default.isDefined) actor.default.get else JsNull),
      "hidden" -> actor.hidden,
      "archived" -> actor.archived,
      "actorArchived" -> actor.actorArchived,
      "displayOrder" -> (if(actor.displayOrder.isDefined) actor.displayOrder.get else JsNull),
      "domain"  -> actor.domain
    )
    json
  }

  def jsActor(actor:Actor, badgeStatus: Option[(BadgeStatus, BadgeStatus)] = None, documentation: Option[String] = None) : JsObject = {
    var json = Json.obj(
      "id" -> actor.id,
      "actorId" -> actor.actorId,
      "name"   -> actor.name,
      "description" -> (if(actor.description.isDefined) actor.description.get else JsNull),
      "reportMetadata" -> (if(actor.reportMetadata.isDefined) actor.reportMetadata.get else JsNull),
      "default" -> (if(actor.default.isDefined) actor.default.get else JsNull),
      "hidden" -> actor.hidden,
      "archived" -> actor.archived,
      "actorArchived" -> actor.actorArchived,
      "displayOrder" -> (if(actor.displayOrder.isDefined) actor.displayOrder.get else JsNull),
      "domain"  -> (if(actor.domain.isDefined) actor.domain.get.id else JsNull),
      "specification"  -> (if(actor.specificationId.isDefined) actor.specificationId.get else JsNull)
    )
    if (Configurations.AUTOMATION_API_ENABLED) {
      json = json.+("apiKey"  -> (if(actor.apiKey.isDefined) JsString(actor.apiKey.get) else JsNull))
    }
    if (badgeStatus.isDefined) {
      json = json.+("badges" -> jsBadgeStatus(badgeStatus.get._1, badgeStatus.get._2))
    }
    if (documentation.isDefined) {
      json = json.+("documentation" -> JsString(documentation.get))
    }
    json
  }

  def jsActorsNonCase(list: Iterable[Actor]):JsArray = {
    var json = Json.arr()
    list.foreach{ actor =>
      json = json.append(jsActor(actor))
    }
    json
  }

	def jsConformanceStatement(conformanceStatement: models.ConformanceStatement): JsObject = {
		val json = Json.obj(
      "domainId" -> conformanceStatement.domainId,
      "domain" -> conformanceStatement.domainName,
      "domainFull" -> conformanceStatement.domainNameFull,
      "actorId" -> conformanceStatement.actorId,
			"actor" -> conformanceStatement.actorName,
      "actorFull" -> conformanceStatement.actorFull,
      "specificationId" -> conformanceStatement.specificationId,
      "specification" -> conformanceStatement.specificationName,
      "specificationFull" -> conformanceStatement.specificationNameFull,
      "updateTime" -> (if(conformanceStatement.updateTime.isDefined) TimeUtil.serializeTimestamp(conformanceStatement.updateTime.get) else JsNull),
			"results" -> Json.obj(
				"undefined" -> conformanceStatement.undefinedTests,
        "failed" -> conformanceStatement.failedTests,
				"completed" -> conformanceStatement.completedTests,
        "undefinedOptional" -> conformanceStatement.undefinedOptionalTests,
        "failedOptional" -> conformanceStatement.failedOptionalTests,
        "completedOptional" -> conformanceStatement.completedOptionalTests,
        "undefinedToConsider" -> conformanceStatement.undefinedTestsToConsider,
        "failedToConsider" -> conformanceStatement.failedTestsToConsider,
        "completedToConsider" -> conformanceStatement.completedTestsToConsider
      )
		)
		json
	}

	def jsConformanceStatements(list: List[models.ConformanceStatement]): JsArray = {
		var json = Json.arr()
		list.foreach { cs =>
			json = json.append(jsConformanceStatement(cs))
		}
		json
	}

  def jsConfig(config:Configs): JsObject = {
    val json = Json.obj(
      "system" -> config.system,
      "value"  -> config.value,
      "endpoint"  -> config.endpoint,
      "parameter" -> config.parameter
    )
    json
  }

  def jsConfig(config:Config): JsObject = {
    val json = Json.obj(
      "system" -> config.system,
      "value"  -> config.value,
      "endpoint"  -> config.endpoint,
      "parameter" -> config.parameter,
      "mimeType" -> config.mimeType,
      "extension" -> config.extension
    )
    json
  }

  def jsConfigList(list:List[Config]):JsArray = {
    var json = Json.arr()
    list.foreach{ config =>
      json = json.append(jsConfig(config))
    }
    json
  }

  def jsConfigs(list:List[Configs]):JsArray = {
    var json = Json.arr()
    list.foreach{ config =>
      json = json.append(jsConfig(config))
    }
    json
  }

  def parseJsSessions(jsonConfig: JsValue): List[String] = {
    val sessionIds: List[String] = (jsonConfig \ "session").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[String]
    }.toList
    sessionIds
  }

  def parseJsSessionStatusRequest(jsonConfig: JsValue): (List[String], Boolean, Boolean) = {
    val sessionIds: List[String] = (jsonConfig \ "session").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[String]
    }.toList
    val withLogs = (jsonConfig \ "withLogs").asOpt[Boolean].getOrElse(false)
    val withReports = (jsonConfig \ "withReports").asOpt[Boolean].getOrElse(false)
    (sessionIds, withLogs, withReports)
  }

  def parseJsTestSessionSearchRequest(jsonConfig: JsValue): TestSessionSearchRequest = {
    def stringList(name: String): Option[List[String]] = {
      (jsonConfig \ name).toOption.filter(_ != JsNull).map { value =>
        value.asOpt[JsArray].getOrElse(throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be provided as an array of values")).value.map {
          case JsString(text) => text
          case _ => throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be provided as an array of text values")
        }.toList
      }.filter(_.nonEmpty)
    }
    def booleanValue(name: String): Option[Boolean] = {
      (jsonConfig \ name).toOption.filter(_ != JsNull).map { value =>
        value.asOpt[Boolean].getOrElse(throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be a boolean"))
      }
    }
    def textValue(name: String): Option[String] = {
      (jsonConfig \ name).toOption.filter(_ != JsNull).map { value =>
        value.asOpt[String].getOrElse(throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be a text value")).trim
      }.filter(_.nonEmpty)
    }
    def dateValue(name: String): Option[java.time.LocalDate] = {
      (jsonConfig \ name).toOption.filter(_ != JsNull).map { value =>
        try {
          java.time.LocalDate.parse(value.as[String])
        } catch {
          case _: Exception => throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be a date in the format yyyy-MM-dd")
        }
      }
    }
    def intValue(name: String, default: Int, min: Int, max: Int): Int = {
      (jsonConfig \ name).toOption.filter(_ != JsNull).map { value =>
        val number = value.asOpt[Int].getOrElse(throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be a whole number"))
        if (number < min || number > max) {
          throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property '$name' must be between $min and $max")
        }
        number
      }.getOrElse(default)
    }
    val results = stringList("result").map(_.map(_.toUpperCase))
    results.foreach { values =>
      val invalid = values.filterNot(x => x == "SUCCESS" || x == "FAILURE" || x == "UNDEFINED")
      if (invalid.nonEmpty) {
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Property 'result' can only include the values SUCCESS, FAILURE and UNDEFINED")
      }
    }
    val from = dateValue("startTimeFrom")
    val to = dateValue("startTimeTo")
    if (from.isDefined && to.isDefined && from.get.isAfter(to.get)) {
      throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Property 'startTimeFrom' cannot be after 'startTimeTo'")
    }
    TestSessionSearchRequest(
      domains = stringList("domain"),
      groups = stringList("group"),
      specifications = stringList("specification"),
      actors = stringList("actor"),
      testSuites = stringList("testSuite"),
      testCases = stringList("testCase"),
      communities = stringList("community"),
      organisations = stringList("organisation"),
      systems = stringList("system"),
      sessions = stringList("session"),
      results = results,
      startTimeFrom = from,
      startTimeTo = to,
      withComment = booleanValue("withComment"),
      comment = textValue("comment"),
      withFlag = booleanValue("withFlag"),
      flags = stringList("flag"),
      active = booleanValue("active"),
      offset = intValue("offset", 0, 0, Int.MaxValue),
      limit = intValue("limit", 100, 0, 1000),
      includeTotal = booleanValue("includeTotal").getOrElse(false)
    )
  }

  /**
   * The payload for the REST API operation to search test sessions (only the search criteria that are defined, i.e.
   * not the paging options that are applied by the API's defaults).
   */
  def jsTestSessionSearchRequest(request: TestSessionSearchRequest): JsObject = {
    // A list of fields is used to preserve the order of properties.
    val fields = new scala.collection.mutable.ListBuffer[(String, JsValue)]()
    def addList(name: String, values: Option[List[String]]): Unit = {
      values.foreach(x => fields += (name -> Json.toJson(x)))
    }
    addList("domain", request.domains)
    addList("group", request.groups)
    addList("specification", request.specifications)
    addList("actor", request.actors)
    addList("testSuite", request.testSuites)
    addList("testCase", request.testCases)
    addList("community", request.communities)
    addList("organisation", request.organisations)
    addList("system", request.systems)
    addList("session", request.sessions)
    addList("result", request.results)
    request.startTimeFrom.foreach(x => fields += ("startTimeFrom" -> JsString(x.toString)))
    request.startTimeTo.foreach(x => fields += ("startTimeTo" -> JsString(x.toString)))
    request.withComment.foreach(x => fields += ("withComment" -> JsBoolean(x)))
    request.comment.foreach(x => fields += ("comment" -> JsString(x)))
    request.withFlag.foreach(x => fields += ("withFlag" -> JsBoolean(x)))
    addList("flag", request.flags)
    JsObject(fields.toSeq)
  }

  def jsTestSessionSearchResult(result: TestSessionSearchResult): JsObject = {
    var json = Json.obj(
      "results" -> JsArray(result.sessions.map { item =>
        Json.obj(
          "session" -> item.sessionId,
          "startTime" -> TimeUtil.serializeTimestamp(item.startTime),
          "active" -> item.active,
        )
      }),
      "hasMore" -> result.hasMore
    )
    if (result.total.isDefined) {
      json = json + ("total" -> JsNumber(result.total.get))
    }
    json
  }

  def parseJsTestSessionLaunchRequest(jsonConfig: JsValue, organisationKey: String): TestSessionLaunchRequest = {
    val system = (jsonConfig \ "system").asOpt[String]
    val actor = (jsonConfig \ "actor").asOpt[String]
    val testSuites: List[String] = (jsonConfig \ "testSuite").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[JsString].value
    }.toList
    val testCases: List[String] = (jsonConfig \ "testCase").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[JsString].value
    }.toList
    val inputMappings: List[InputMapping] = (jsonConfig \ "inputMapping").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      parseJsInputMapping(jsValue)
    }.toList
    val forceSequential = (jsonConfig \ "forceSequentialExecution").asOpt[Boolean].getOrElse(false)
    val waitForCompletion = (jsonConfig \ "waitForCompletion").asOpt[Boolean].getOrElse(false)
    val maximumWaitTime = (jsonConfig \ "maximumWaitTime").asOpt[Long]
    val executionDelay = (jsonConfig \ "executionDelay").asOpt[Long].flatMap(x => if (x <= 0) None else Some(x))
    val locale = (jsonConfig \ "locale").asOpt[String]
    TestSessionLaunchRequest(organisationKey, system, actor, testSuites, testCases, inputMappings, forceSequential, waitForCompletion, maximumWaitTime, executionDelay, locale)
  }

  def parseJsTestSuiteDeployRequest(jsonConfig: JsValue, sharedTestSuite: Boolean): (TestSuiteDeployRequest, models.automation.TestSuiteArchiveSource) = {
    val specification = if (sharedTestSuite) {
      None
    } else {
      Some((jsonConfig \ "specification").as[String])
    }
    val testSuiteBase64 = (jsonConfig \ "testSuite").asOpt[String]
    val testSuiteUri = (jsonConfig \ "testSuiteUri").asOpt[String]
    val archiveSource: models.automation.TestSuiteArchiveSource = (testSuiteBase64, testSuiteUri) match {
      case (Some(base64), None) => models.automation.Base64ArchiveSource(base64)
      case (None, Some(uri))   => models.automation.UriArchiveSource(uri)
      case (None, None) =>
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Either 'testSuite' (base64) or 'testSuiteUri' must be provided.")
      case (Some(_), Some(_)) =>
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Only one of 'testSuite' (base64) or 'testSuiteUri' may be provided, not both.")
    }
    val ignoreWarnings = (jsonConfig \ "ignoreWarnings").asOpt[Boolean].getOrElse(false)
    val replaceTestHistory = (jsonConfig \ "replaceTestHistory").asOpt[Boolean]
    val updateSpecification = (jsonConfig \ "updateSpecification").asOpt[Boolean]
    val testCaseActions = (jsonConfig \ "testCases").asOpt[List[JsValue]].getOrElse(List.empty).map { item =>
      val testCase = new TestCaseDeploymentAction(
        (item \ "identifier").as[String],
        (item \ "updateSpecification").asOpt[Boolean],
        (item \ "replaceTestHistory").asOpt[Boolean]
      )
      if (testCase.updateDefinition.isEmpty) testCase.updateDefinition = updateSpecification
      if (testCase.resetTestHistory.isEmpty) testCase.resetTestHistory = replaceTestHistory
      testCase
    }
    val testCaseMap = new mutable.HashMap[String, TestCaseDeploymentAction]()
    testCaseActions.foreach { action =>
      testCaseMap.put(action.identifier, action)
    }
    val showIdentifiers = (jsonConfig \ "showIdentifiers").asOpt[Boolean].getOrElse(true)
    (TestSuiteDeployRequest(specification, ignoreWarnings, replaceTestHistory, updateSpecification, testCaseMap, sharedTestSuite, showIdentifiers), archiveSource)
  }

  def parseJsTestSuiteValidateRequest(jsonConfig: JsValue): models.automation.TestSuiteArchiveSource = {
    val testSuiteBase64 = (jsonConfig \ "testSuite").asOpt[String]
    val testSuiteUri = (jsonConfig \ "testSuiteUri").asOpt[String]
    (testSuiteBase64, testSuiteUri) match {
      case (Some(base64), None) => models.automation.Base64ArchiveSource(base64)
      case (None, Some(uri))   => models.automation.UriArchiveSource(uri)
      case (None, None) =>
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Either 'testSuite' (base64) or 'testSuiteUri' must be provided.")
      case (Some(_), Some(_)) =>
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Only one of 'testSuite' (base64) or 'testSuiteUri' may be provided, not both.")
    }
  }

  def parseJsTestSuiteUndeployRequest(jsonConfig: JsValue, sharedTestSuite: Boolean): TestSuiteUndeployRequest = {
    val specification = if (sharedTestSuite) {
      None
    } else {
      (jsonConfig \ "specification").asOpt[String]
    }
    val testSuite = (jsonConfig \ "testSuite").as[String]
    TestSuiteUndeployRequest(specification, testSuite, sharedTestSuite)
  }

  def parseJsCreateSpecificationGroupRequest(json: JsValue, communityApiKey: String): CreateSpecificationGroupRequest = {
    CreateSpecificationGroupRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "description").asOpt[String],
      (json \ "reportMetadata").asOpt[String],
      (json \ "displayOrder").asOpt[Short],
      (json \ "apiKey").asOpt[String],
      (json \ "domain").asOpt[String],
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntitySpecificationGroup)
    )
  }

  def parseJsCreateOrganisationRequest(json: JsValue, communityApiKey: String): CreateOrganisationRequest = {
    CreateOrganisationRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "apiKey").asOpt[String],
      communityApiKey
    )
  }

  def parseJsCreateSystemRequest(json: JsValue, communityApiKey: String): CreateSystemRequest = {
    CreateSystemRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "description").asOpt[String],
      (json \ "version").asOpt[String],
      (json \ "apiKey").asOpt[String],
      (json \ "organisation").as[String],
      communityApiKey
    )
  }

  def parseJsCreateSpecificationRequest(json: JsValue, communityApiKey: String): CreateSpecificationRequest = {
    CreateSpecificationRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "description").asOpt[String],
      (json \ "reportMetadata").asOpt[String],
      (json \ "hidden").asOpt[Boolean],
      (json \ "archived").asOpt[Boolean],
      (json \ "displayOrder").asOpt[Short],
      (json \ "apiKey").asOpt[String],
      (json \ "domain").asOpt[String],
      (json \ "group").asOpt[String],
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntitySpecification, Set(DataTranslationManager.FieldDocumentation))
    )
  }

  def parseJsCreateActorRequest(json: JsValue, communityApiKey: String): CreateActorRequest = {
    CreateActorRequest(
      (json \ "identifier").as[String],
      (json \ "name").as[String],
      (json \ "description").asOpt[String],
      (json \ "reportMetadata").asOpt[String],
      (json \ "default").asOpt[Boolean],
      (json \ "hidden").asOpt[Boolean],
      (json \ "archived").asOpt[Boolean],
      (json \ "displayOrder").asOpt[Short].flatMap(x => if (x < 0) None else Some(x)),
      (json \ "apiKey").asOpt[String],
      (json \ "specification").as[String],
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityActor, ActorAutomationApiExcludedTranslationFields)
    )
  }

  // The documentation of actors is not supported via the automation API.
  private val ActorAutomationApiExcludedTranslationFields = Set(DataTranslationManager.FieldDocumentation, DataTranslationManager.FieldPropertyDocumentation)

  def parseJsCreateDomainRequest(json: JsValue): CreateDomainRequest = {
    CreateDomainRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "description").asOpt[String],
      (json \ "reportMetadata").asOpt[String],
      (json \ "apiKey").asOpt[String],
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityDomain)
    )
  }

  /**
   * Parse the optional "translations" property of an automation API request (field to language to text). The
   * translations are validated against the fields that can be translated for the entity type.
   */
  def parseJsDataTranslationsForAutomationApi(json: JsValue, entityType: String, excludedFields: Set[String] = Set.empty): FieldTranslations = {
    (json \ "translations").toOption.filter(_ != JsNull) match {
      case None => Map.empty
      case Some(value) =>
        val parsed = try {
          value.as[JsObject].fields.map(field => field._1 -> field._2.as[JsObject].fields.map(entry => entry._1 -> entry._2.as[String]).toMap).toMap
        } catch {
          case _: Exception => throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Property 'translations' must be an object with an entry per translated property, each being an object of language codes to texts")
        }
        checkTranslationsForAutomationApi(parsed, entityType, excludedFields)
    }
  }

  private def checkTranslationsForAutomationApi(parsed: FieldTranslations, entityType: String, excludedFields: Set[String]): FieldTranslations = {
    val supportedFields = DataTranslationRegistry.fields(entityType).keys.filterNot(excludedFields.contains).toList.sorted
    val checked = if (parsed.keys.exists(excludedFields.contains)) Left("error.translations.invalidField") else DataTranslationRegistry.prepare(entityType, parsed)
    checked match {
      case Left(error) => throw AutomationApiException(ErrorCodes.INVALID_REQUEST, error match {
        case "error.translations.invalidField" => s"Property 'translations' includes a property that cannot be translated (supported: ${supportedFields.mkString(", ")})"
        case "error.translations.invalidLanguage" => "Property 'translations' includes an invalid language code"
        case "error.translations.valueTooLong" => "Property 'translations' includes a text that is too long"
        case _ => "Property 'translations' is invalid"
      })
      case Right(prepared) => prepared
    }
  }

  /**
   * The translations of a custom property definition via the automation API: the optional "translations" object
   * ("name" and "description" to language to text) and, per allowed value, an optional "translations" object (language
   * to label). The result uses the edit fields of clients ("allowedValue:<value>").
   */
  private def parseJsCustomPropertyTranslations(json: JsValue): FieldTranslations = {
    val general: FieldTranslations = (json \ "translations").toOption.filter(_ != JsNull) match {
      case None => Map.empty
      case Some(value) =>
        if (value.asOpt[JsObject].exists(_.fields.exists(x => AllowedValueTranslations.isEditField(x._1)))) {
          throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Property 'translations' includes a property that cannot be translated (supported: description, name)")
        }
        parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityOrganisationParameter)
    }
    val labels: FieldTranslations = (json \ "allowedValues").asOpt[JsArray].map(_.value.toList.flatMap { entry =>
      (entry \ "translations").toOption.filter(_ != JsNull).map { value =>
        val texts = try {
          value.as[JsObject].fields.map(x => x._1 -> x._2.as[String]).toMap
        } catch {
          case _: Exception => throw AutomationApiException(ErrorCodes.INVALID_REQUEST, "Property 'translations' of an allowed value must be an object of language codes to labels")
        }
        AllowedValueTranslations.editField((entry \ "value").as[String]) -> texts
      }
    }.toMap).getOrElse(Map.empty)
    if (labels.isEmpty) {
      general
    } else {
      checkTranslationsForAutomationApi(general ++ labels, DataTranslationManager.EntityOrganisationParameter, Set.empty)
    }
  }

  def parseJsCreateCommunityRequest(json: JsValue): CreateCommunityRequest = {
    CreateCommunityRequest(
      (json \ "shortName").as[String],
      (json \ "fullName").as[String],
      (json \ "description").asOpt[String],
      (json \ "supportEmail").asOpt[String],
      (json \ "interactionNotifications").asOpt[Boolean],
      (json \ "apiKey").asOpt[String],
      (json \ "domain").asOpt[String],
      parseJsCommunityLanguagesForAutomationApi(json),
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityCommunity, CommunityAutomationApiExcludedTranslationFields)
    )
  }

  /**
   * The optional "languages" array of a community (the additional languages enabled for it besides the Test Bed default).
   * Languages that are not available at Test Bed level are rejected.
   */
  private def parseJsCommunityLanguagesForAutomationApi(json: JsValue): Option[List[String]] = {
    (json \ "languages").asOpt[List[String]].map { codes =>
      val unsupported = CommunityLanguages.unsupported(codes)
      if (unsupported.nonEmpty) {
        throw AutomationApiException(ErrorCodes.INVALID_REQUEST, s"Property 'languages' includes languages that are not available (${unsupported.mkString(", ")})")
      }
      CommunityLanguages.normalise(codes)
    }
  }

  // The help text for self-registration and the label of the latest conformance status are not supported via the automation API.
  private val CommunityAutomationApiExcludedTranslationFields = Set(DataTranslationManager.FieldSelfRegTokenHelpText, DataTranslationManager.FieldLatestStatusLabel, DataTranslationManager.FieldOrganisationPropertyDocumentation, DataTranslationManager.FieldSystemPropertyDocumentation)

  def parseJsUpdateDomainRequest(json: JsValue, domainApiKey: Option[String], communityApiKey: Option[String]): UpdateDomainRequest = {
    UpdateDomainRequest(
      domainApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "reportMetadata").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityDomain)
    )
  }

  def parseJsUpdateCommunityRequest(json: JsValue, communityApiKey: String): UpdateCommunityRequest = {
    UpdateCommunityRequest(
      communityApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "supportEmail").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "interactionNotifications").asOpt[Boolean],
      (json \ "domain").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      parseJsCommunityLanguagesForAutomationApi(json),
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityCommunity, CommunityAutomationApiExcludedTranslationFields)
    )
  }

  def parseJsUpdateSpecificationGroupRequest(json: JsValue, groupApiKey: String, communityApiKey: String): UpdateSpecificationGroupRequest = {
    UpdateSpecificationGroupRequest(
      groupApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "reportMetadata").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "displayOrder").asOpt[Short],
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntitySpecificationGroup)
    )
  }

  def parseJsUpdateOrganisationRequest(json: JsValue, organisationApiKey: String, communityApiKey: String): UpdateOrganisationRequest = {
    UpdateOrganisationRequest(
      organisationApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      communityApiKey
    )
  }

  def parseJsUpdateSystemRequest(json: JsValue, systemApiKey: String, communityApiKey: String): UpdateSystemRequest = {
    UpdateSystemRequest(
      systemApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "version").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      communityApiKey
    )
  }

  def parseJsUpdateSpecificationRequest(json: JsValue, specificationApiKey: String, communityApiKey: String): UpdateSpecificationRequest = {
    UpdateSpecificationRequest(
      specificationApiKey,
      (json \ "shortName").asOpt[String],
      (json \ "fullName").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "reportMetadata").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "hidden").asOpt[Boolean],
      (json \ "archived").asOpt[Boolean],
      (json \ "displayOrder").asOpt[Short],
      (json \ "group").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntitySpecification, Set(DataTranslationManager.FieldDocumentation))
    )
  }

  def parseJsUpdateActorRequest(json: JsValue, actorApiKey: String, communityApiKey: String): UpdateActorRequest = {
    UpdateActorRequest(
      actorApiKey,
      (json \ "identifier").asOpt[String],
      (json \ "name").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "reportMetadata").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "default").asOpt[Boolean].map(Some(_)),
      (json \ "hidden").asOpt[Boolean],
      (json \ "archived").asOpt[Boolean],
      (json \ "displayOrder").asOpt[Short].map(x => if (x < 0) None else Some(x)),
      communityApiKey,
      parseJsDataTranslationsForAutomationApi(json, DataTranslationManager.EntityActor, ActorAutomationApiExcludedTranslationFields)
    )
  }

  def parseJsStringValue(json: JsValue, propertyName: String): String = {
    (json \ propertyName).as[String]
  }

  def parseJsConfigurationRequest(json: JsValue): ConfigurationRequest = {
    ConfigurationRequest(
      domainProperties = parseJsDomainParameterConfigurationArray((json \ "domainProperties").asOpt[JsArray].getOrElse(JsArray.empty)),
      organisationProperties = parseJsPartyConfigurationArray((json \ "organisationProperties").asOpt[JsArray].getOrElse(JsArray.empty), "organisation"),
      systemProperties = parseJsPartyConfigurationArray((json \ "systemProperties").asOpt[JsArray].getOrElse(JsArray.empty), "system"),
      statementProperties = parseJsStatementConfigurationArray((json \ "statementProperties").asOpt[JsArray].getOrElse(JsArray.empty))
    )
  }

  private def parseJsStatementConfigurationArray(jsonArray: JsArray): List[StatementConfiguration] = {
    jsonArray.value.map { json =>
      val config = StatementConfiguration(
        (json \ "system").as[String],
        (json \ "actor").as[String],
        parseJsKeyValueArray((json \ "properties").asOpt[JsArray].getOrElse(JsArray.empty))
      )
      if (config.properties.exists(v => !ParameterExtractor.validTestVariableName(v.key))) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Keys must begin with a character followed by zero or more characters, digits, or one of ['.', '_', '-']")
      }
      config
    }.toList
  }

  private def parseJsPartyConfigurationArray(jsonArray: JsArray, partyPropertyName: String): List[PartyConfiguration] = {
    jsonArray.value.map { json =>
      val config = PartyConfiguration(
        (json \ partyPropertyName).as[String],
        parseJsKeyValueArray((json \ "properties").asOpt[JsArray].getOrElse(JsArray.empty))
      )
      if (config.properties.exists(v => !ParameterExtractor.validTestVariableName(v.key))) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Keys must begin with a character followed by zero or more characters, digits, or one of ['.', '_', '-']")
      }
      config
    }.toList
  }

  private def jsAllowedPropertyValue(keyValue: KeyValueRequired): JsObject = {
    Json.obj(
      "value" -> keyValue.key,
      "label" -> keyValue.value,
    )
  }

  def jsAllowedPropertyValues(keyValues: List[KeyValueRequired]): JsArray = {
    var json = Json.arr()
    keyValues.foreach{ keyValue =>
      json = json.append(jsAllowedPropertyValue(keyValue))
    }
    json
  }

  def parseJsCustomPropertyInfo(json: JsValue): CustomPropertyInfo = {
    val info = CustomPropertyInfo(
      (json \ "key").as[String],
      (json \ "name").asOpt[String],
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "required").asOpt[Boolean],
      (json \ "editableByUsers").asOpt[Boolean],
      (json \ "inTests").asOpt[Boolean],
      (json \ "inExports").asOpt[Boolean],
      (json \ "inSelfRegistration").asOpt[Boolean],
      (json \ "hidden").asOpt[Boolean],
      (json \ "allowedValues").asOpt[JsArray].map(x => parseJsAllowedPropertyValues(x)).map(x => if (x.isEmpty) None else Some(x)),
      (json \ "displayOrder").asOpt[Short],
      (json \ "dependsOn").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "dependsOnValue").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "defaultValue").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "kind").asOpt[String],
      parseJsCustomPropertyTranslations(json)
    )
    if (!ParameterExtractor.validTestVariableName(info.key)) {
      throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Keys must begin with a character followed by zero or more characters, digits, or one of ['.', '_', '-']")
    }
    info
  }

  def parseJsAllowedPropertyValues(jsonContent: String): List[KeyValueRequired] = {
    parseJsAllowedPropertyValues(Json.parse(jsonContent).as[JsArray])
  }

  private def parseJsAllowedPropertyValues(jsonArray: JsArray): List[KeyValueRequired] = {
    jsonArray.value.map { json =>
      KeyValueRequired(
        (json \ "value").as[String],
        (json \ "label").as[String]
      )
    }.toList
  }

  private def parseJsDomainParameterConfigurationArray(jsonArray: JsArray): List[DomainParameterInfo] = {
    jsonArray.value.map(x => parseJsDomainParameterConfiguration(x, None, None)).toList
  }

  def parseJsDomainParameterConfiguration(json: JsValue, domainApiKey: Option[String] = None, parameterKey: Option[String] = None): DomainParameterInfo = {
    val info = DomainParameterInfo(
      KeyValue(
        parameterKey.getOrElse((json \ "key").as[String]),
        (json \ "value").asOpt[String]
      ),
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "inTests").asOpt[Boolean],
      domainApiKey.orElse((json \ "domain").asOpt[String])
    )
    if (!ParameterExtractor.validTestVariableName(info.parameterInfo.key)) {
      throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Keys must begin with a character followed by zero or more characters, digits, or one of ['.', '_', '-']")
    }
    info
  }

  def parseJsTestServiceConfiguration(json: JsValue, isNew: Boolean): TestServiceInfo = {
    val info = TestServiceInfo(
      KeyValue(
        (json \ "key").as[String],
        (json \ "address").asOpt[String]
      ),
      (json \ "description").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "serviceType").asOpt[String].map(Enums.parseTestServiceTypeForApi),
      (json \ "apiType").asOpt[String].map(Enums.parseTestServiceApiTypeForApi),
      (json \ "authBasicUsername").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "authBasicPassword").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(MimeUtil.encryptString(x))),
      (json \ "authTokenUsername").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "authTokenPassword").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(MimeUtil.encryptString(x))),
      (json \ "authTokenPasswordType").asOpt[String].map(x => Some(Enums.parseTestServiceAuthTokenPasswordTypeForApi(x))),
      (json \ "authHttpHeaderName").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "authHttpHeaderValue").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(MimeUtil.encryptString(x))),
      (json \ "identifier").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "version").asOpt[String].map(x => if (StringUtils.isBlank(x)) None else Some(x)),
      (json \ "domain").asOpt[String],
      (json \ "replaceExisting").asOpt[Boolean].getOrElse(false)
    )
    // Consistency checks
    if (!ParameterExtractor.validTestVariableName(info.parameterInfo.key)) {
      throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "The service key must begin with a character followed by zero or more characters, digits, or one of ['.', '_', '-']")
    }
    if (info.parameterInfo.value.exists(v => !ParameterExtractor.validHttpAbsoluteUrl(v))) {
      throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "The service address must be a valid absolute HTTP URL")
    }
    if (info.apiType.exists(t => t != TestServiceApiType.SoapApi)) {
      throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Only services with a SOAP API are currently supported")
    }
    if (isNew) {
      if (info.parameterInfo.value.isEmpty) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "The service address is required")
      }
      if (info.serviceType.isEmpty) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "The service type is required")
      }
      if (info.authBasicUsername.flatten.isDefined && info.authBasicPassword.flatten.isEmpty) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When a basic authentication username is set you must also set the basic authentication password")
      }
      if (info.authBasicUsername.flatten.isEmpty && info.authBasicPassword.flatten.isDefined) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Provided a basic authentication password but no username")
      }
      if (info.authTokenUsername.flatten.isDefined && (info.authTokenPassword.flatten.isEmpty || info.authTokenPasswordType.flatten.isEmpty)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When a token username is set you must also set the token password and password type")
      }
      if (info.authTokenUsername.flatten.isEmpty && (info.authTokenPassword.flatten.isDefined || info.authTokenPasswordType.flatten.isDefined)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Provided a token authentication password but no username")
      }
      if (info.authHeaderName.flatten.isDefined && info.authHeaderValue.flatten.isEmpty) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When an HTTP header name is provided for authentication you must also set the header value")
      }
      if (info.authHeaderName.flatten.isEmpty && info.authHeaderValue.flatten.isDefined) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "Provided a HTTP header value for authentication but no header name")
      }
    } else {
      // Provided empty usernames means that we delete the relevant password information.
      if (info.authBasicUsername.exists(_.isEmpty) && info.authBasicPassword.exists(_.isDefined)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When removing basic authentication you must not specify the password")
      }
      if ((info.authBasicUsername.exists(_.isDefined) || info.authBasicUsername.isEmpty) && info.authBasicPassword.exists(_.isEmpty)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When basic authentication is used a password is required")
      }
      if (info.authTokenUsername.exists(_.isEmpty) && (info.authTokenPassword.exists(_.isDefined) || info.authTokenPasswordType.exists(_.isDefined))) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When removing token authentication you must not specify the password and password type")
      }
      if ((info.authTokenUsername.exists(_.isDefined) || info.authTokenUsername.isEmpty) && (info.authTokenPassword.exists(_.isEmpty) || info.authTokenPasswordType.exists(_.isEmpty))) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When token authentication is used the password and password type are required")
      }
      if (info.authHeaderName.exists(_.isEmpty) && info.authHeaderValue.exists(_.isDefined)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When removing HTTP header-based authentication you must not specify the header value")
      }
      if ((info.authHeaderName.exists(_.isDefined) || info.authHeaderName.isEmpty) && info.authHeaderValue.exists(_.isEmpty)) {
        throw AutomationApiException(ErrorCodes.API_INVALID_CONFIGURATION_PROPERTY_DEFINITION, "When HTTP header-based authentication is used the header value is required")
      }
    }
    info
  }

  private def parseJsKeyValueArray(jsonArray: JsArray): List[KeyValue] = {
    jsonArray.value.map { json =>
      KeyValue(
        (json \ "key").as[String],
        (json \ "value").asOpt[String]
      )
    }.toList
  }

  def parseJsTestSuiteLinkRequest(json: JsValue): TestSuiteLinkRequest = {
    val testSuite = (json \ "testSuite").as[String]
    val specifications = parseJsTestSuiteLinkSpecificationInfo((json \ "specifications").asOpt[JsArray].getOrElse(JsArray.empty))
    TestSuiteLinkRequest(testSuite, specifications)
  }

  def parseJsTestSuiteUnlinkRequest(json: JsValue): TestSuiteUnlinkRequest = {
    val testSuite = (json \ "testSuite").as[String]
    val specifications = parseStringArray((json \ "specifications").as[JsArray])
    TestSuiteUnlinkRequest(testSuite, specifications)
  }

  private def parseJsTestSuiteLinkSpecificationInfo(jsArray: JsArray): List[TestSuiteLinkRequestSpecification] = {
    jsArray.value.map { json =>
      TestSuiteLinkRequestSpecification(
        (json \ "specification").as[String],
        (json \ "update").asOpt[Boolean].getOrElse(false)
      )
    }.toList
  }

  def jsTestSuiteLinkResponseSpecifications(results: List[TestSuiteLinkResponseSpecification]): JsArray = {
    var items = Json.arr()
    results.foreach { result =>
      var item = Json.obj(
        "specification" -> result.specificationKey,
        "linked" -> result.linked
      )
      if (result.message.isDefined) {
        item = item + ("message", JsString(result.message.get))
      }
      if (result.actors.isDefined && result.actors.get.nonEmpty) {
        item = item + ("actors", jsTestSuiteSpecificationActorApiKeys(result.actors.get))
      }
      items = items.append(item)
    }
    items
  }

  def parseJsSystemConfigurations(json: String): Iterable[SystemConfigurations] = {
    Json.parse(json).as[JsObject].fields.map { case (name, value) =>
      SystemConfigurations(name, value.asOpt[String], None)
    }
  }

  def parseJsTags(json: String): List[TestCaseTag] = {
    val tags = new ListBuffer[TestCaseTag]
    Json.parse(json).as[JsArray].value.foreach { value =>
      tags += TestCaseTag(
        (value \ "name").as[String],
        (value \ "description").asOpt[String],
        (value \ "foreground").asOpt[String],
        (value \ "background").asOpt[String]
      )
    }
    tags.toList
  }

  private def parseJsInputMapping(json: JsValue): InputMapping = {
    val testSuites: List[String] = (json \ "testSuite").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[JsString].value
    }.toList
    val testCases: List[String] = (json \ "testCase").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue =>
      jsValue.as[JsString].value
    }.toList
    InputMapping(testSuites, testCases, parseJsAnyContent((json \ "input").get))
  }

  def parseJsProcessResponse(json: JsValue): ProcessResponse = {
    val response = new ProcessResponse
    response.getOutput.addAll((json \ "output").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue => parseJsAnyContent(jsValue)}.toList.asJavaCollection)
    response
  }

  def parseJsAnyContent(json: JsValue): AnyContent = {
    val anyContent = new AnyContent
    anyContent.setName((json \ "name").asOpt[String].orNull)
    var enumValue = (json \ "embeddingMethod").asOpt[String].getOrElse(ValueEmbeddingEnumeration.STRING.value())
    if (enumValue == "BASE_64") {
      enumValue = ValueEmbeddingEnumeration.BASE_64.value()
    }
    anyContent.setEmbeddingMethod(ValueEmbeddingEnumeration.fromValue(enumValue))
    anyContent.setValue((json \ "value").asOpt[String].orNull)
    anyContent.setType((json \ "type").asOpt[String].orNull)
    anyContent.setEncoding((json \ "encoding").asOpt[String].orNull)
    anyContent.getItem.addAll((json \ "item").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue => parseJsAnyContent(jsValue)}.toList.asJavaCollection)
    anyContent
  }

  def parseJsOrganisationParameterValues(json:String):List[OrganisationParameterValues] = {
    val jsArray = Json.parse(json).as[JsArray].value
    var list:List[OrganisationParameterValues] = List()
    jsArray.foreach { jsonConfig =>
      val value = (jsonConfig \ "value").asOpt[String]
      list ::= OrganisationParameterValues(
        -1, // Will be forced later
        (jsonConfig \ "parameter").as[Long],
        value.get,
        None
      )
    }
    list
  }

  def parseJsPendingTestSuiteActions(json: String): List[TestSuiteDeploymentAction] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val values = new ListBuffer[TestSuiteDeploymentAction]()
    jsArray.foreach { jsonConfig =>
      val pendingActionStr = (jsonConfig \ "action").as[String]
      var pendingAction: TestSuiteReplacementChoice = null
      var testCasesToReset: Option[List[TestCaseDeploymentAction]] = None
      if ("proceed".equals(pendingActionStr)) {
        pendingAction = TestSuiteReplacementChoice.PROCEED
        val testCaseActions = new ListBuffer[TestCaseDeploymentAction]()
        testCaseActions ++= (jsonConfig \ "testCaseUpdates").asOpt[List[JsValue]].getOrElse(List.empty).map { item =>
          new TestCaseDeploymentAction(
            (item \ "identifier").as[String],
            (item \ "updateDefinition").asOpt[Boolean],
            (item \ "resetTestHistory").asOpt[Boolean]
          )
        }
        testCasesToReset = Some(testCaseActions.toList)
      } else {
        // Cancel
        pendingAction = TestSuiteReplacementChoice.CANCEL
      }
      values += new TestSuiteDeploymentAction(
        (jsonConfig \ "specification").asOpt[Long],
        pendingAction,
        (jsonConfig \ "updateTestSuite").asOpt[Boolean].getOrElse(false),
        (jsonConfig \ "updateActors").asOpt[Boolean],
        (jsonConfig \ "sharedTestSuite").asOpt[Boolean].getOrElse(false),
        testCasesToReset
      )
    }
    values.toList
  }

  def parseJsSystemParameterValues(json:String):List[SystemParameterValues] = {
    val jsArray = Json.parse(json).as[JsArray].value
    var list:List[SystemParameterValues] = List()
    jsArray.foreach { jsonConfig =>
      val value = (jsonConfig \ "value").asOpt[String]
      list ::= SystemParameterValues(
        -1, // Will be forced later
        (jsonConfig \ "parameter").as[Long],
        value.get,
        None
      )
    }
    list
  }

  def parseJsConfigs(json:String, systemId: Long): List[Configs] = {
    val jsArray = Json.parse(json).as[JsArray].value
    var list:List[Configs] = List()
    jsArray.foreach { jsonConfig =>
      val value = (jsonConfig \ "value").asOpt[String]
      list ::= Configs(
        systemId,
        (jsonConfig \ "parameter").as[Long],
        (jsonConfig \ "endpoint").as[Long],
        value.get,
        None
      )
    }
    list
  }

  private def parseJsImportItem(jsonConfig: JsValue, parentItem: Option[ImportItem]): ImportItem = {
    val item = new ImportItem(
      (jsonConfig \ "name").asOpt[String],
      ImportItemType.apply((jsonConfig \ "type").as[Short]),
      ImportItemMatch.apply((jsonConfig \ "match").as[Short]),
      (jsonConfig \ "target").asOpt[String],
      (jsonConfig \ "source").asOpt[String],
      ImportItemChoice.apply((jsonConfig \ "process").as[Short])
    )
    item.parentItem = parentItem
    val children = (jsonConfig \ "children").asOpt[JsArray]
    if (children.isDefined) {
      children.get.value.foreach { childObj =>
        item.childrenItems += parseJsImportItem(childObj, Some(item))
      }
    }
    item
  }

  def parseJsTriggerDataItems(json:String, triggerId: Option[Long]): List[TriggerData] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val list = ListBuffer[TriggerData]()
    jsArray.foreach { jsonConfig =>
      list += parseJsTriggerDataItem(jsonConfig, triggerId)
    }
    list.toList
  }

  def parseJsTriggerFireExpressions(json:String, triggerId: Option[Long]): List[TriggerFireExpression] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val list = ListBuffer[TriggerFireExpression]()
    jsArray.foreach { jsonConfig =>
      list += parseJsTriggerFireExpression(jsonConfig, triggerId)
    }
    list.toList
  }

  private def parseJsTriggerDataItem(jsonConfig: JsValue, triggerId: Option[Long]): TriggerData = {
    val dataType = (jsonConfig \ "dataType").as[Short]
    val dataTypeEnum = TriggerDataType.apply(dataType)
    var dataIdToUse: Long = -1
    if (dataTypeEnum == TriggerDataType.OrganisationParameter || dataTypeEnum == TriggerDataType.SystemParameter || dataTypeEnum == TriggerDataType.DomainParameter || dataTypeEnum == TriggerDataType.StatementParameter) {
      dataIdToUse = (jsonConfig \ "dataId").as[Long]
    }
    val data = TriggerData(
      dataType,
      dataIdToUse,
      triggerId.getOrElse(0L)
    )
    // Check that this is a valid value (otherwise throw exception)
    TriggerDataType.apply(data.dataType)
    data
  }

  private def parseJsTriggerFireExpression(jsonConfig: JsValue, triggerId: Option[Long]): TriggerFireExpression = {
    TriggerFireExpression(
      (jsonConfig \ "id").asOpt[Long].getOrElse(0L),
      (jsonConfig \ "expression").as[String],
      TriggerFireExpressionType.apply((jsonConfig \ "expressionType").as[Short]).id.toShort,
      (jsonConfig \ "notMatch").asOpt[Boolean].getOrElse(false),
      triggerId.getOrElse(0L)
    )
  }

  def parseJsImportItems(json:String): List[ImportItem] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val list = ListBuffer[ImportItem]()
    jsArray.foreach { jsonConfig =>
      list += parseJsImportItem(jsonConfig, None)
    }
    list.toList
  }

  def parseStringArray(json: Option[JsValue]): Option[List[String]] = {
    json.map(x => {
      x.as[JsArray].value.iterator.map { value =>
        value.as[JsString].value
      }.toList
    })
  }

  def parseStringArray(json: JsValue): List[String] = {
    json.as[JsArray].value.iterator.map { value =>
      value.as[JsString].value
    }.toList
  }

  def parseStringArray(json: String): List[String] = {
    parseStringArray(Json.parse(json))
  }

  def parseJsImportSettings(json:String):ImportSettings = {
    val jsonConfig = Json.parse(json).as[JsObject]
    val settings = new ImportSettings()
    settings.encryptionKey = (jsonConfig \ "encryptionKey").asOpt[String]
    settings.shortNameReplacement = (jsonConfig \ "shortNameReplacement").asOpt[String].filter(StringUtils.isNotBlank(_))
    settings.fullNameReplacement = (jsonConfig \ "fullNameReplacement").asOpt[String].filter(StringUtils.isNotBlank(_))
    settings
  }

  def parseJsIdToValuesMap(json: Option[String]): Option[immutable.Map[Long, Set[String]]] = {
    var result: Option[immutable.Map[Long, Set[String]]] = None
    if (json.isDefined) {
      val jsArray = Json.parse(json.get).as[JsArray].value
      val tempMap = new mutable.HashMap[Long, mutable.HashSet[String]]()
      jsArray.foreach { jsonObj =>
        val id = (jsonObj \ "id").as[Long]
        val value = (jsonObj \ "value").as[String]
        val idValues = tempMap.getOrElseUpdate(id, new mutable.HashSet[String]())
        idValues += value
      }
      result = Some(tempMap.map(x => x._1 -> x._2.toSet).iterator.toMap)
    }
    result
  }

  def parseJsMergeRequest(json: String): MergeRequest = {
    val jsonConfig = Json.parse(json).as[JsObject]
    MergeRequest(
      (jsonConfig \ "operation").as[String],
      (jsonConfig \ "target").asOpt[Long],
      (jsonConfig \ "systems").asOpt[JsArray].map(_.value.map { systemJson =>
        MergeSystemAction(
          (systemJson \ "id").as[Long],
          (systemJson \ "action").as[String],
          (systemJson \ "target").asOpt[Long]
        )
      }.toList).getOrElse(List.empty)
    )
  }

  def parseJsExportSettings(json:String, includeSettings: Boolean):ExportSettings = {
    val jsonConfig = Json.parse(json).as[JsObject]
    val settings = new ExportSettings()
    settings.communityAdministrators = (jsonConfig \ "communityAdministrators").as[Boolean]
    settings.landingPages = (jsonConfig \ "landingPages").as[Boolean]
    settings.errorTemplates = (jsonConfig \ "errorTemplates").as[Boolean]
    settings.legalNotices = (jsonConfig \ "legalNotices").as[Boolean]
    settings.triggers = (jsonConfig \ "triggers").as[Boolean]
    settings.testFlags = (jsonConfig \ "testFlags").as[Boolean]
    settings.resources = (jsonConfig \ "resources").as[Boolean]
    settings.certificateSettings = (jsonConfig \ "certificateSettings").as[Boolean]
    settings.customLabels = (jsonConfig \ "customLabels").as[Boolean]
    settings.customProperties = (jsonConfig \ "customProperties").as[Boolean]
    settings.organisations = (jsonConfig \ "organisations").as[Boolean]
    settings.organisationUsers = (jsonConfig \ "organisationUsers").as[Boolean]
    settings.organisationPropertyValues = (jsonConfig \ "organisationPropertyValues").as[Boolean]
    settings.systems = (jsonConfig \ "systems").as[Boolean]
    settings.systemPropertyValues = (jsonConfig \ "systemPropertyValues").as[Boolean]
    settings.statements = (jsonConfig \ "statements").as[Boolean]
    settings.statementConfigurations = (jsonConfig \ "statementConfigurations").as[Boolean]
    settings.domain = (jsonConfig \ "domain").as[Boolean]
    settings.domainParameters = (jsonConfig \ "domainParameters").as[Boolean]
    settings.testServices = (jsonConfig \ "testServices").as[Boolean]
    settings.specifications = (jsonConfig \ "specifications").as[Boolean]
    settings.actors = (jsonConfig \ "actors").as[Boolean]
    settings.endpoints = (jsonConfig \ "endpoints").as[Boolean]
    settings.testSuites = (jsonConfig \ "testSuites").as[Boolean]
    if (includeSettings) {
      settings.themes = (jsonConfig \ "themes").as[Boolean]
      settings.systemResources = (jsonConfig \ "systemResources").as[Boolean]
      settings.systemAdministrators = (jsonConfig \ "systemAdministrators").as[Boolean]
      settings.defaultLandingPages = (jsonConfig \ "defaultLandingPages").as[Boolean]
      settings.defaultLegalNotices = (jsonConfig \ "defaultLegalNotices").as[Boolean]
      settings.defaultErrorTemplates = (jsonConfig \ "defaultErrorTemplates").as[Boolean]
      settings.systemConfigurations = (jsonConfig \ "systemConfigurations").as[Boolean]
      settings.translationOverrides = (jsonConfig \ "translationOverrides").asOpt[Boolean].getOrElse(false)
    } else {
      settings.themes = false
      settings.systemResources = false
      settings.systemAdministrators = false
      settings.defaultLandingPages = false
      settings.defaultLegalNotices = false
      settings.defaultErrorTemplates = false
      settings.systemConfigurations = false
      settings.translationOverrides = false
    }
    // Deletions
    settings.communitiesToDelete = parseStringArray((jsonConfig \ "communitiesToDelete").asOpt[JsArray])
    settings.domainsToDelete = parseStringArray((jsonConfig \ "domainsToDelete").asOpt[JsArray])
    settings.encryptionKey = (jsonConfig \ "encryptionKey").asOpt[String]
    settings
  }

  def parseAllowedParameterValues(json: String): Map[String, Option[String]] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val items = mutable.LinkedHashMap[String, Option[String]]()
    jsArray.foreach { jsItem =>
      items += ((jsItem \ "value").as[String] -> (jsItem \ "label").asOpt[String])
    }
    items.toMap
  }

  def parseJsCommunityLabels(communityId: Long, json:String):List[CommunityLabels] = {
    val jsArray = Json.parse(json).as[JsArray].value
    var list:List[CommunityLabels] = List()
    jsArray.foreach { jsonConfig =>
      list ::= CommunityLabels(
        communityId,
        LabelType.apply((jsonConfig \ "labelType").as[Int]).id.toShort,
        (jsonConfig \ "singularForm").as[String],
        (jsonConfig \ "pluralForm").as[String],
        (jsonConfig \ "fixedCase").as[Boolean],
        (jsonConfig \ "language").asOpt[String].map(_.trim.toLowerCase).getOrElse("")
      )
    }
    list
  }

  private def stringContentToByteArray(stringContent: String): Array[Byte] = {
    if (stringContent.startsWith("data:")) {
      // Data URL
      Base64.decodeBase64(stringContent.substring(stringContent.indexOf(",") + 1))
    } else {
      Base64.decodeBase64(stringContent)
    }
  }

  def parseJsConfig(json:String):Configs = {
    val jsonConfig = Json.parse(json).as[JsObject]
    val value = (jsonConfig \ "value").asOpt[String]
    Configs(
      (jsonConfig \ "system").as[Long],
	    (jsonConfig \ "parameter").as[Long],
	    (jsonConfig \ "endpoint").as[Long],
      value.get,
      None
    )
  }

  def parseJsUserInputs(json:String): List[UserInputWithCounter] = {
    val jsArray = Json.parse(json).as[JsArray].value
    val list = ListBuffer[UserInputWithCounter]()
    jsArray.foreach { jsonInput =>
      val input = new UserInputWithCounter((jsonInput \ "counter").asOpt[Short])
      input.setId((jsonInput \ "id").as[String])
      input.setName((jsonInput \ "name").as[String])
      input.setType((jsonInput \ "type").as[String])
      input.setEmbeddingMethod(ValueEmbeddingEnumeration.fromValue((jsonInput \ "embeddingMethod").as[String]))
      val inputValue = (jsonInput \ "value").asOpt[String]
      input.setValue(inputValue.orNull)
      list += input
    }
    list.toList
  }

  def parseJsDomainParameter(json:String, domainParameterId: Option[Long], domainId: Long, isTestService: Boolean): DomainParameter = {
    val jsonConfig = Json.parse(json).as[JsObject]
    var idToUse = 0L
    if (domainParameterId.isDefined) {
      idToUse = domainParameterId.get
    }
    val kind = if (isTestService) {
      PropertyKind.SIMPLE
    } else {
      (jsonConfig \ "kind").as[String]
    }
    var value: Option[String] = None
    var contentType: Option[String] = None
    if (kind.equals("HIDDEN")) {
      value = (jsonConfig \ "value").asOpt[String]
      if (value.isDefined) {
        value = Some(MimeUtil.encryptString(value.get))
      }
    } else if (kind.equals(PropertyKind.SIMPLE)) {
      value = (jsonConfig \ "value").asOpt[String]
    } else {
      value = Some("")
      contentType = (jsonConfig \ "contentType").asOpt[String]
    }
    val inTests = if (isTestService) {
      true
    } else {
      (jsonConfig \ "inTests").as[Boolean]
    }
    DomainParameter(
      idToUse,
      (jsonConfig \ "name").as[String],
      (jsonConfig \ "desc").asOpt[String],
      kind,
      value,
      inTests,
      contentType,
      isTestService,
      domainId
    )
  }

  def parseJsConformanceCertificateSettings(json:String, communityId: Long): ConformanceCertificate = {
    val jsonConfig = Json.parse(json).as[JsObject]
    // Ensure the message content (if provided) is correctly sanitized.
    var certificateMessage = (jsonConfig \ "message").asOpt[String]
    if (certificateMessage.isDefined) {
      certificateMessage = Some(HtmlUtil.sanitizePdfContent(certificateMessage.get))
    }
    ConformanceCertificate(
      0L,
      (jsonConfig \ "title").asOpt[String],
      (jsonConfig \ "includeTitle").as[Boolean],
      (jsonConfig \ "includeMessage").as[Boolean],
      (jsonConfig \ "includeTestStatus").as[Boolean],
      (jsonConfig \ "includeTestCases").as[Boolean],
      (jsonConfig \ "includeDetails").as[Boolean],
      (jsonConfig \ "includeSignature").as[Boolean],
      (jsonConfig \ "includePageNumbers").as[Boolean],
      certificateMessage,
      communityId,
      (jsonConfig \ "includeOptionalTests").asOpt[Boolean].getOrElse(false),
      (jsonConfig \ "includeTestDetails").asOpt[Boolean].getOrElse(false)
    )
  }

  def parseJsConformanceOverviewCertificateMessage(json: JsValue, communityId: Long): ConformanceOverviewCertificateMessage = {
    val id = (json \ "id").asOpt[Long]
    val identifier = (json \ "identifier").asOpt[Long]
    val message = HtmlUtil.sanitizePdfContent((json \ "message").as[String])
    val level = OverviewLevelType.withName((json \ "level").as[String])
    ConformanceOverviewCertificateMessage(
      id.getOrElse(0L),
      level.id.toShort,
      message,
      if (level == OverviewLevelType.DomainLevel) identifier else None,
      if (level == OverviewLevelType.SpecificationGroupLevel) identifier else None,
      if (level == OverviewLevelType.SpecificationLevel) identifier else None,
      None,
      communityId
    )
  }

  def parseJsConformanceOverviewCertificateWithMessages(json:String, communityId: Long): ConformanceOverviewCertificateWithMessages = {
    val jsonConfig = Json.parse(json).as[JsObject]
    ConformanceOverviewCertificateWithMessages(
      ConformanceOverviewCertificate(
        0L,
        (jsonConfig \ "title").asOpt[String],
        (jsonConfig \ "includeTitle").as[Boolean],
        (jsonConfig \ "includeMessage").as[Boolean],
        (jsonConfig \ "includeTestStatus").as[Boolean],
        (jsonConfig \ "includeTestCases").as[Boolean],
        (jsonConfig \ "includeTestCaseDetails").as[Boolean],
        (jsonConfig \ "includeDetails").as[Boolean],
        (jsonConfig \ "includeSignature").as[Boolean],
        (jsonConfig \ "includePageNumbers").as[Boolean],
        (jsonConfig \ "enableAllLevel").asOpt[Boolean].getOrElse(false),
        (jsonConfig \ "enableDomainLevel").asOpt[Boolean].getOrElse(false),
        (jsonConfig \ "enableGroupLevel").asOpt[Boolean].getOrElse(false),
        (jsonConfig \ "enableSpecificationLevel").asOpt[Boolean].getOrElse(false),
        communityId,
        (jsonConfig \ "includeOptionalTests").asOpt[Boolean].getOrElse(false),
        // Test details are only possible if statement details are included.
        (jsonConfig \ "includeTestCaseDetails").as[Boolean] && (jsonConfig \ "includeTestDetails").asOpt[Boolean].getOrElse(false)
      ),
      (jsonConfig \ "messages").asOpt[JsArray].getOrElse(JsArray.empty).value.map { jsValue => parseJsConformanceOverviewCertificateMessage(jsValue, communityId)}.toList
    )
  }

  /**
   * The (validated) translations of the title and message of a conformance statement certificate, provided as a JSON
   * text (field to language to text) separately from the settings.
   *
   * @return The key of the error found, otherwise the translations to record.
   */
  def parseJsConformanceCertificateTranslations(json: Option[String]): Either[String, FieldTranslations] = {
    json match {
      case Some(value) => DataTranslationRegistry.prepare(DataTranslationManager.EntityConformanceCertificate, parseJsDataTranslations(value))
      case None => Right(Map.empty)
    }
  }

  /**
   * The (validated) translations of the title and the messages of a conformance overview certificate, provided as a JSON
   * text separately from the settings: `{"settings": {title: {language: text}}, "messages": [{message: {language: text}}]}`.
   * The translations of the messages follow the order of the messages in the settings.
   *
   * @return The key of the error found, otherwise the translations to record.
   */
  def parseJsConformanceOverviewCertificateTranslations(json: Option[String]): Either[String, ConformanceOverviewCertificateTranslations] = {
    json match {
      case None => Right(ConformanceOverviewCertificateTranslations.empty)
      case Some(value) =>
        val jsonTranslations = Json.parse(value)
        def parseEntity(entityJson: JsValue, entityType: String): Either[String, FieldTranslations] = {
          DataTranslationRegistry.prepare(entityType, parseJsDataTranslations(entityJson.toString()))
        }
        parseEntity((jsonTranslations \ "settings").asOpt[JsObject].getOrElse(JsObject.empty), DataTranslationManager.EntityConformanceOverviewCertificate).flatMap { settings =>
          val messages = (jsonTranslations \ "messages").asOpt[JsArray].getOrElse(JsArray.empty).value.toList.map { message =>
            parseEntity(message, DataTranslationManager.EntityConformanceOverviewCertificateMessage)
          }
          messages.collectFirst { case Left(error) => Left(error) }
            .getOrElse(Right(ConformanceOverviewCertificateTranslations(settings, messages.collect { case Right(translations) => translations })))
        }
    }
  }

  /**
   * Converts a TestCase object into Play!'s JSON notation.
   * @param testCase TestCase object to be converted
   * @return JsObject
   */
  def jsTestCases(testCase:TestCases, withDocumentation: Boolean, withTags: Boolean, withSpecReference: Boolean) : JsObject = {
    var json = Json.obj(
      "id"      -> testCase.id,
      "identifier"    -> testCase.identifier,
      "sname"   -> testCase.shortname,
      "fname"   -> testCase.fullname,
      "version" -> testCase.version,
      "authors" -> (if(testCase.authors.isDefined) testCase.authors.get else JsNull),
      "originalDate" -> (if(testCase.originalDate.isDefined) testCase.originalDate.get else JsNull),
      "modificationDate" -> (if(testCase.modificationDate.isDefined) testCase.modificationDate.get else JsNull),
      "description" -> (if(testCase.description.isDefined) testCase.description.get else JsNull),
      "keywords" -> (if(testCase.keywords.isDefined) testCase.keywords.get else JsNull),
      "type" -> testCase.testCaseType,
      "path" -> testCase.path,
      "hasDocumentation" -> testCase.hasDocumentation,
      "optional" -> testCase.isOptional,
      "disabled" -> testCase.isDisabled,
      "group" -> (if(testCase.group.isDefined) testCase.group.get else JsNull)
    )
    if (withDocumentation && testCase.documentation.isDefined) json = json + ("documentation" -> JsString(testCase.documentation.get))
    if (withTags && testCase.tags.isDefined) json = json + ("tags" -> jsTags(testCase.tags.get))
    if (withSpecReference) {
      if (testCase.specReference.isDefined) json = json + ("specReference" -> JsString(testCase.specReference.get))
      if (testCase.specDescription.isDefined) json = json + ("specDescription" -> JsString(testCase.specDescription.get))
      if (testCase.specLink.isDefined) json = json + ("specLink" -> JsString(testCase.specLink.get))
    }
    json
  }

  def jsTags(tagData: String): JsArray = {
    Json.parse(tagData).as[JsArray]
  }

  def jsTags(tagData: Option[String]): JsArray = {
    Json.parse(tagData.getOrElse("[]")).as[JsArray]
  }

  /**
   * Converts a TestCase object into Play!'s JSON notation.
   * @param testCase TestCase object to be converted
   * @return JsObject
   */
  def jsTestCase(testCase:TestCase) : JsObject = {
    val json = Json.obj(
      "id"      -> testCase.id,
      "identifier"    -> testCase.identifier,
      "sname"   -> testCase.shortname,
      "fname"   -> testCase.fullname,
      "version" -> testCase.version,
      "authors" -> (if(testCase.authors.isDefined) testCase.authors.get else JsNull),
      "originalDate" -> (if(testCase.originalDate.isDefined) testCase.originalDate.get else JsNull),
      "modificationDate" -> (if(testCase.modificationDate.isDefined) testCase.modificationDate.get else JsNull),
      "description" -> (if(testCase.description.isDefined) testCase.description.get else JsNull),
      "keywords" -> (if(testCase.keywords.isDefined) testCase.keywords.get else JsNull),
      "type" -> testCase.testCaseType,
      "path" -> testCase.path,
      "hasDocumentation"  -> testCase.hasDocumentation,
      "optional"  -> testCase.isOptional,
      "disabled"  -> testCase.isDisabled
    )
    json
  }

  /**
   * Converts a List of TestCases into Play!'s JSON notation
   * @param list List of TestCases to be converted
   * @return JsArray
   */
  def jsTestCasesList(list: Iterable[TestCases], withSpecReference: Boolean = false, withTags: Boolean = false):JsArray = {
    var json = Json.arr()
    list.foreach{ testCase =>
      json = json.append(jsTestCases(testCase, withDocumentation = false, withTags, withSpecReference = withSpecReference))
    }
    json
  }

  /**
   * Converts a TestResult object into Play!'s JSON notation.
   * @param testResult TestResult object to be converted
   * @return JsObject
   */
  def jsTestResult(testResult:TestResult, tpl:Option[String], withOutputMessage:Boolean):JsObject = {
    val json = Json.obj(
      "sessionId" -> testResult.sessionId,
      "systemId"  -> (if (testResult.systemId.isDefined) testResult.systemId else JsNull),
      "actorId"   -> (if (testResult.actorId.isDefined) testResult.actorId else JsNull),
      "testId"    -> (if (testResult.testCaseId.isDefined) testResult.testCaseId else JsNull),
      "specificationId"    -> (if (testResult.specificationId.isDefined) testResult.specificationId else JsNull),
      "result"    -> testResult.result,
      "startTime" -> TimeUtil.serializeTimestamp(testResult.startTime),
      "endTime"   -> (if(testResult.endTime.isDefined) TimeUtil.serializeTimestamp(testResult.endTime.get) else JsNull),
      "tpl"       -> (if(tpl.isDefined) tpl.get else JsNull),
      "outputMessage" -> (if (withOutputMessage && testResult.outputMessage.isDefined) testResult.outputMessage.get else JsNull),
      "obsolete"  -> (if (testResult.testSuiteId.isDefined && testResult.testCaseId.isDefined && testResult.systemId.isDefined && testResult.organizationId.isDefined && testResult.communityId.isDefined && testResult.domainId.isDefined && testResult.specificationId.isDefined && testResult.actorId.isDefined) false else true),
      "flagId"    -> (if (testResult.flagId.isDefined) testResult.flagId.get else JsNull),
      "locale"    -> (if (testResult.locale.isDefined) testResult.locale.get else JsNull)
    )
    json
  }

  def jsTestResultReports(list: Iterable[TestResult]): JsArray = {
    var json = Json.arr()
    list.foreach { report =>
      json = json.append(jsTestResultReport(report))
    }
    json
  }

  def jsTestResultSessionReports(result: SearchResult[TestResult]): JsObject = {
    jsSearchResult(result, jsTestResultReports)
  }

  def jsId(id: Long): JsObject = {
    val json = Json.obj(
      "id"    -> id
    )
    json
  }

  def jsTestResultReport(result: TestResult,
                         withOutputMessage: Boolean = false,
                         logEntries: Option[List[String]] = None,
                         pendingInteractions: Option[List[TestInteraction]] = None
                        ): JsObject = {
    var json = Json.obj(
      "result" -> jsTestResult(result, None, withOutputMessage),
      "test" ->  {
        Json.obj(
          "id"      -> (if (result.testCaseId.isDefined) result.testCaseId.get else JsNull),
          "sname"   -> (if (result.testCase.isDefined) result.testCase.get else JsNull)
        )
      },
      "organization" -> {
        Json.obj(
          "id"    -> (if (result.organizationId.isDefined) result.organizationId.get else JsNull),
          "sname" -> (if (result.organization.isDefined) result.organization.get else JsNull),
          "community" -> (if (result.communityId.isDefined) result.communityId.get else JsNull)
        )
      },
      "community" -> {
        Json.obj(
          "id"    -> (if (result.communityId.isDefined) result.communityId.get else JsNull),
          "sname" -> (if (result.community.isDefined) result.community.get else JsNull)
        )
      },
      "system" -> {
        Json.obj(
          "id"    -> (if (result.systemId.isDefined) result.systemId.get else JsNull),
          "sname" -> (if (result.system.isDefined) result.system.get else JsNull),
          "owner" -> (if (result.organizationId.isDefined) result.organizationId.get else JsNull)
        )
      },
      "actor" -> {
        Json.obj(
          "id" -> result.actorId,
          "name"   -> result.actor,
          "domain"  -> result.domainId
        )
      },
      "specification" -> {
        Json.obj(
          "id"      -> (if (result.specificationId.isDefined) result.specificationId.get else JsNull),
          "sname"   -> (if (result.specification.isDefined) result.specification.get else JsNull),
          "domain"  -> (if (result.domainId.isDefined) result.domainId.get else JsNull)
        )
      },
      "domain" -> {
        Json.obj(
          "id" -> (if (result.domainId.isDefined) result.domainId.get else JsNull),
          "sname" -> (if (result.domain.isDefined) result.domain.get else JsNull)
        )
      },
      "testSuite" -> {
        Json.obj(
          "id"                -> (if (result.testSuiteId.isDefined) result.testSuiteId.get else JsNull),
          "sname"             -> (if (result.testSuite.isDefined) result.testSuite.get else JsNull),
          "specification"     -> (if (result.specificationId.isDefined) result.specificationId.get else JsNull)
        )
      }
    )
    if (logEntries.isDefined) {
      json = json + ("logs", jsStringArray(logEntries.get))
    }
    if (pendingInteractions.isDefined) {
      json = json + ("interactions", jsTestInteractions(pendingInteractions.get))
    }
    json
  }

  def jsServiceHealthStatus(status: ServiceHealthStatusType.ServiceHealthStatusType): JsString = {
    val statusValue = status match {
      case ServiceHealthStatusType.Ok => "ok"
      case ServiceHealthStatusType.Warning => "warning"
      case ServiceHealthStatusType.Error => "error"
      case ServiceHealthStatusType.Unknown => "unknown"
      case ServiceHealthStatusType.Info => "info"
    }
    JsString(statusValue)
  }

  def jsServiceHealthInfo(info: ServiceHealthInfo): JsObject = {
    Json.obj(
      "status" -> jsServiceHealthStatus(info.status),
      "summary" -> info.summary,
      "details" -> info.details
    )
  }

  def jsTestInteractions(interactions: List[TestInteraction]): JsArray = {
    var array = Json.arr()
    interactions.foreach{ interaction =>
      array = array.append(Json.parse(interaction.tpl))
    }
    array
  }

  /**
   * Converts a TestStepResult object into Play!'s JSON notation.
   * @param step TestStepResult object to be converted
   * @return JsObject
   */
  def jsTestStepResult(step:TestStepResult):JsObject = {
    val json = Json.obj(
      "sessionId" -> step.sessionId,
      "stepId"    -> step.stepId,
      "result"    -> step.result,
      "path"      -> step.path
    )
    json
  }

  /**
   * Converts a List of TestStepResults into Play!'s JSON notation
   * @param list List of TestStepResults to be converted
   * @return JsArray
   */
  def jsTestStepResults(list:List[TestStepResult]):JsArray = {
    var json = Json.arr()
    list.foreach{ result =>
      json = json.append(jsTestStepResult(result))
    }
    json
  }

  def jsTestResultStatuses(testCaseIds: List[Long], testResultStatuses: List[TestResultStatus.Value]): JsObject = {
    val zippedResults = testCaseIds.zip(testResultStatuses)
    var json = Json.obj()
    zippedResults.foreach { pair =>
      val (testCaseId, testResultStatus) = pair
      json = json + (testCaseId.toString, JsString(testResultStatus.toString))
    }
    json
  }

  def jsTestStepResultInfo(testSessionId: String, stepId: String, stepStatus: TestStepResultInfo, outputMessage: Option[String], stepHistory: List[(String, TestStepResultInfo)]): JsObject = {
    Json.obj(
      "tcInstanceId" -> testSessionId,
      "stepId" -> stepId,
      "status" -> stepStatus.result,
      "report" -> (if (stepStatus.path.isDefined) Json.obj("path" -> stepStatus.path.get) else JsNull),
      "outputMessage" -> (if (outputMessage.isDefined) outputMessage.get else JsNull),
      "stepHistory" -> jsTestStepResultInfoHistory(stepHistory)
    )
  }

  def jsTestStepResultInfoHistory(steps: List[(String, TestStepResultInfo)]): JsArray = {
    var json = Json.arr()
    steps.foreach{ stepInfo =>
      json = json.append(Json.obj(
        "stepId" -> stepInfo._1,
        "status" -> stepInfo._2.result,
        "path" -> (if (stepInfo._2.path.isDefined) stepInfo._2.path.get else JsNull)
      ))
    }
    json
  }

  def jsTestResultStatuses(testSuiteId: Long, testCaseIds: List[Long], testResultStatuses: List[TestResultStatus.Value]): JsObject = {
    val json = Json.obj(
      "id"    -> testSuiteId,
      "testCases" -> jsTestResultStatuses(testCaseIds, testResultStatuses)
    )
    json
  }

  /**
   * Converts a User object into a JSON string with its complex objects
   * @param user User object to be converted
   * @return String
   */
  def serializeUser(user:User, demoSession: Boolean = false):String = {
    var jUser:JsObject = jsUser(user.toCaseObject)
    if (demoSession) {
      jUser = jUser ++ Json.obj("demoSession" -> true)
    }
    if (user.organization.isDefined){
      jUser = jUser ++ Json.obj("organization" -> jsOrganization(user.organization.get))
    }
    if (user.preferences.isDefined) {
      jUser = jUser ++ Json.obj("preferences" -> (jsUserPreferences(user.preferences.get) ++ Json.obj("language" -> user.preferences.get.language)))
    }
    jUser.toString
  }

  def jsSelfRegOption(option: SelfRegOption): JsObject = {
    val json = Json.obj(
        "communityId" -> option.communityId,
        "communityName" -> option.communityName,
        "communityDescription" -> (if (option.communityDescription.isDefined) option.communityDescription.get else JsNull),
        "selfRegTokenHelpText" -> (if (option.selfRegTokenHelpText.isDefined) option.selfRegTokenHelpText.get else JsNull),
        "selfRegType" -> option.selfRegType,
        "templates" -> (if (option.templates.isDefined) jsSelfRegTemplates(option.templates.get) else JsNull),
        "labels" -> jsCommunityLabels(option.labels),
        "organisationProperties" -> jsOrganisationParameters(option.customOrganisationProperties),
        "forceTemplateSelection" -> option.forceTemplateSelection,
        "forceRequiredProperties" -> option.forceRequiredProperties,
        "organisationTokensEnabled" -> option.organisationTokensEnabled,
        "joinExisting" -> option.joinExisting,
        "hasDefaultOrganisation" -> option.hasDefaultOrganisation
    )
    json
  }

  def jsSelfRegTemplates(templates: List[SelfRegTemplate]): JsArray = {
    var json = Json.arr()
    templates.foreach{ template =>
      json = json.append(jsSelfRegTemplate(template))
    }
    json
  }

  def jsSelfRegTemplate(template: SelfRegTemplate): JsObject = {
    val json = Json.obj(
      "id" -> template.id,
      "name" -> template.name
    )
    json
  }

  def jsSelfRegOptions(options: List[SelfRegOption]): JsArray = {
    var json = Json.arr()
    options.foreach{ option =>
      json = json.append(jsSelfRegOption(option))
    }
    json
  }

  def jsBreadcrumbLabelResponse(labels: BreadcrumbLabelResponse): JsObject = {
    var json = Json.obj()
    if (labels.domain.isDefined) json = json + ("domain" -> JsString(labels.domain.get))
    if (labels.specificationGroup.isDefined) json = json + ("specificationGroup" -> JsString(labels.specificationGroup.get))
    if (labels.specification.isDefined) json = json + ("specification" -> JsString(labels.specification.get))
    if (labels.actor.isDefined) json = json + ("actor" -> JsString(labels.actor.get))
    if (labels.community.isDefined) json = json + ("community" -> JsString(labels.community.get))
    if (labels.organisation.isDefined) json = json + ("organisation" -> JsString(labels.organisation.get))
    if (labels.system.isDefined) json = json + ("system" -> JsString(labels.system.get))
    json
  }

  def serializeConfigurationProperties(hasDefaultLegalNotice: Boolean):JsObject = {
    val contactFormEnabled: Boolean = Configurations.EMAIL_CONTACT_FORM_ENABLED.getOrElse(false)
    val json = Json.obj(
      "emailEnabled" -> Configurations.EMAIL_ENABLED,
      "emailContactFormEnabled" -> contactFormEnabled,
      "emailAttachmentsMaxCount" -> Configurations.EMAIL_ATTACHMENTS_MAX_COUNT,
      "emailAttachmentsMaxSize" -> Configurations.EMAIL_ATTACHMENTS_MAX_SIZE,
      "emailAttachmentsAllowedTypes" -> StringUtils.join(Configurations.EMAIL_ATTACHMENTS_ALLOWED_TYPES,","),
      "surveyEnabled" -> Configurations.SURVEY_ENABLED,
      "surveyAddress" -> Configurations.SURVEY_ADDRESS,
      "moreInfoEnabled" -> Configurations.MORE_INFO_ENABLED,
      "moreInfoAddress" -> Configurations.MORE_INFO_ADDRESS,
      "releaseInfoEnabled" -> Configurations.RELEASE_INFO_ENABLED,
      "releaseInfoAddress" -> Configurations.RELEASE_INFO_ADDRESS,
      "userGuideOU" -> Configurations.USERGUIDE_OU,
      "userGuideOA" -> Configurations.USERGUIDE_OA,
      "userGuideCA" -> Configurations.USERGUIDE_CA,
      "userGuideTA" -> Configurations.USERGUIDE_TA,
      "ssoEnabled" -> Configurations.AUTHENTICATION_SSO_ENABLED,
      "ssoWithNativeLogin" -> (Configurations.AUTHENTICATION_SSO_TYPE == Constants.SsoTypeLdap),
      "ssoInMigration" -> Configurations.AUTHENTICATION_SSO_IN_MIGRATION_PERIOD,
      "demosEnabled" -> Configurations.DEMOS_ENABLED,
      "demosAccount" -> Configurations.DEMOS_ACCOUNT,
      "registrationEnabled" -> Configurations.REGISTRATION_ENABLED,
      "startupWizardEnabled" -> Configurations.STARTUP_WIZARD_ENABLED,
      "usageTipsEnabled" -> Configurations.USAGE_TIPS_CONFIGURATION.enabled,
      "usageTipsDisabledForScreens" -> Configurations.USAGE_TIPS_CONFIGURATION.disabledForScreens,
      "savedFileMaxSize" -> Configurations.SAVED_FILE_MAX_SIZE,
      "mode" -> Configurations.TESTBED_MODE,
      "automationApiEnabled" -> Configurations.AUTOMATION_API_ENABLED,
      "testServiceCallbacksApiKeysEnabled" -> Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED,
      "versionNumber" -> Configurations.versionInfo(),
      "hasDefaultLegalNotice" -> hasDefaultLegalNotice,
      "conformanceStatementReportMaxTestCases" -> Configurations.CONFORMANCE_STATEMENT_REPORT_MAX_TEST_CASES,
      "headerNameAuthenticationCookiePath" -> Configurations.HEADER_NAME_AUTHENTICATION_COOKIE_PATH,
      "welcomePageTitle" -> Configurations.WELCOME_TEXTS.title,
      "welcomePageTitleDefault" -> (Configurations.WELCOME_TEXTS.title == WelcomeTexts.TitleDefault),
      "preparingForShutdown" -> Configurations.PREPARE_FOR_SHUTDOWN,
      "dateFormat" -> Configurations.DATE_FORMAT_DATE,
      "dateTimeFormat" -> Configurations.DATE_FORMAT_DATETIME,
      "defaultLanguage" -> Configurations.LANGUAGE_SETTINGS.defaultLanguage,
      "availableLanguages" -> Configurations.LANGUAGE_SETTINGS.availableLanguages,
      "supportedLanguages" -> Configurations.SUPPORTED_LANGUAGES,
      "languageEndonyms" -> Configurations.LANGUAGE_ENDONYMS,
      "fixedCaseLanguages" -> Configurations.FIXED_CASE_LANGUAGES,
      "environmentDefaultLanguage" -> LanguageSettings.fromEnvironment().defaultLanguage,
      "environmentAvailableLanguages" -> LanguageSettings.fromEnvironment().availableLanguages,
      "supportDataTranslations" -> Configurations.LANGUAGE_SETTINGS.supportDataTranslations,
      "highlightMissingTranslations" -> Configurations.LANGUAGE_SETTINGS.highlightMissingTranslations
    )
    json
  }

  def serializeUsageTipsConfiguration(config: UsageTipsConfiguration): JsValue = {
    Json.obj(
      "enabled" -> config.enabled,
      "disabledForScreens" -> config.disabledForScreens
    )
  }

  def parseJsUsageTipsConfiguration(json: String): UsageTipsConfiguration = {
    val jsonObject = Json.parse(json)
    UsageTipsConfiguration(
      enabled = (jsonObject \ "enabled").as[Boolean],
      disabledForScreens = (jsonObject \ "disabledForScreens").as[JsArray].value.map(_.as[Short]).toSet
    )
  }

  def parseJsSessionTimeoutConfiguration(json: String): SessionTimeoutConfiguration = {
    val jsonObject = Json.parse(json)
    SessionTimeoutConfiguration(
      enabled = (jsonObject \ "enabled").as[Boolean],
      userPendingTimeout = (jsonObject \ "userPendingTimeout").asOpt[Long].getOrElse(Constants.DefaultSessionTimeout),
      adminPendingTimeout = (jsonObject \ "adminPendingTimeout").asOpt[Long].getOrElse(Constants.DefaultSessionTimeout),
      otherTimeout = (jsonObject \ "otherTimeout").asOpt[Long].getOrElse(Constants.DefaultSessionTimeout),
      deadTimeout = (jsonObject \ "deadTimeout").asOpt[Long].getOrElse(Constants.DefaultSessionTimeout)
    )
  }

  /**
   * Converts an Organization object into a JSON string with its complex objects
   * @param org Organization object to be converted
   * @return String
   */
  def serializeOrganization(org:Organization):String = {
    // Serialize Organization
    var jOrganization:JsObject = jsOrganization(org.toCaseObject)
    org.landingPageObj.foreach(x => jOrganization = jOrganization ++ Json.obj("landingPages" -> jsCustomContent(x.toCustomContent())))
    org.legalNoticeObj.foreach(x => jOrganization = jOrganization ++ Json.obj("legalNotices" -> jsCustomContent(x.toCustomContent())))
    org.errorTemplateObj.foreach(x => jOrganization = jOrganization ++ Json.obj("errorTemplates" -> jsCustomContent(x.toCustomContent())))
    jOrganization = jOrganization ++ Json.obj("communityLegalNoticeAppliesAndExists" -> org.communityLegalNoticeAppliesAndExists)
    // Return JSON String
    jOrganization.toString
  }

  /**
   * Converts a System object into a JSON string with its complex objects
   * @param system System object to be converted
   * @return String
   */
  def serializeSystem(system:models.System):String = {
    //1) Serialize System
    var jSystem = jsSystem(system.toCaseObject)
    //2) If Owner exists, convert and append it to System
    if(system.owner.isDefined){
      jSystem = jSystem ++ Json.obj("owner" -> jsOrganization(system.owner.get))
    } else{
      jSystem = jSystem ++ Json.obj("owner" -> JsNull)
    }
    //3) If admins exist, convert and append them to System
    if(system.admins.isDefined) {
      var jsAdmins:JsArray = Json.arr()
      system.admins.get.foreach { user =>
        jsAdmins = jsAdmins.append( jsUser(user) )
      }
      jSystem = jSystem ++ Json.obj("admins" -> jsAdmins)
    } else{
      jSystem = jSystem ++ Json.obj("admins" -> JsNull)
    }
    //4) Return JSON String
    jSystem.toString
  }

  /** Full record, for the community details management tab (create/edit form, table listing). */
  /** The translations of an entity (field to language to text) as the "translations" attribute of its JSON, if there are any. */
  private def withTranslations(json: JsObject, translations: FieldTranslations): JsObject = {
    if (translations.isEmpty) json else json + ("translations" -> jsDataTranslations(translations))
  }

  /** The translations (name only) to present a flag to users: those of its public name if it has one, otherwise of its name. */
  private def testFlagTranslationsForUser(testFlag: TestFlags, translations: FieldTranslations, isAdmin: Boolean): FieldTranslations = {
    val source = if (!isAdmin && testFlag.publicName.isDefined) "publicName" else "name"
    translations.get(source).map(values => Map("name" -> values)).getOrElse(Map.empty)
  }

  def jsTestFlag(testFlag: TestFlags, translations: FieldTranslations = Map.empty): JsObject = {
    withTranslations(Json.obj(
      "id" -> testFlag.id,
      "name" -> testFlag.name,
      "description" -> (if (testFlag.description.isDefined) testFlag.description.get else JsNull),
      "colour" -> testFlag.colour,
      "publicName" -> (if (testFlag.publicName.isDefined) testFlag.publicName.get else JsNull),
      "publicColour" -> (if (testFlag.publicColour.isDefined) testFlag.publicColour.get else JsNull),
      "adminOnly" -> testFlag.adminOnly,
      "hasConformancePriority" -> testFlag.hasConformancePriority,
      "displayOrder" -> testFlag.displayOrder,
      "community" -> testFlag.community
    ), translations)
  }

  def jsTestFlags(list: Iterable[TestFlags], translations: EntityTranslations[Long] = Map.empty): JsArray = {
    var json = Json.arr()
    list.foreach { testFlag =>
      json = json.append(jsTestFlag(testFlag, translations.getOrElse(testFlag.id, Map.empty)))
    }
    json
  }

  def parseJsMessageTargets(json: String): List[MessageTarget] = {
    val jsArray = Json.parse(json).as[JsArray].value
    var list: List[MessageTarget] = List()
    jsArray.foreach { jsonTarget =>
      list ::= MessageTarget(
        (jsonTarget \ "targetType").as[Short],
        (jsonTarget \ "communityId").asOpt[Long],
        (jsonTarget \ "organisationId").asOpt[Long],
        (jsonTarget \ "userIds").asOpt[List[Long]].getOrElse(Nil)
      )
    }
    list
  }

  def jsMessageRecipientUsers(users: Iterable[MessageRecipientUser]): JsArray = {
    var json = Json.arr()
    users.foreach { user =>
      json = json.append(Json.obj(
        "id" -> user.id,
        "name" -> (if (user.name.isDefined) user.name.get else JsNull),
        "targetType" -> user.targetType,
        "organisationId" -> user.organisationId,
        "organisationName" -> user.organisationName,
        "identifier" -> (if (user.identifier.isDefined) user.identifier.get else JsNull)
      ))
    }
    json
  }

  def jsReceivedMessage(message: ReceivedMessageListItem): JsObject = {
    Json.obj(
      "id" -> message.id,
      "subject" -> (if (message.subject.isDefined) message.subject.get else JsNull),
      "bodyPreview" -> (if (message.bodyPreview.isDefined) message.bodyPreview.get else JsNull),
      "senderName" -> message.senderName,
      "date" -> TimeUtil.serializeTimestamp(message.date),
      "important" -> message.important,
      "read" -> message.read,
      "parentMessageId" -> (if (message.parentMessageId.isDefined) message.parentMessageId.get else JsNull),
      "personal" -> message.personal,
      "canReply" -> message.canReply
    )
  }

  def jsReceivedMessages(list: Iterable[ReceivedMessageListItem]): JsArray = {
    var json = Json.arr()
    list.foreach { message =>
      json = json.append(jsReceivedMessage(message))
    }
    json
  }

  def jsSentMessage(message: SentMessageListItem): JsObject = {
    Json.obj(
      "id" -> message.id,
      "subject" -> (if (message.subject.isDefined) message.subject.get else JsNull),
      "bodyPreview" -> (if (message.bodyPreview.isDefined) message.bodyPreview.get else JsNull),
      "recipientName" -> message.recipientName,
      "recipientCount" -> message.recipientCount,
      "date" -> TimeUtil.serializeTimestamp(message.date),
      "important" -> message.important,
      "parentMessageId" -> (if (message.parentMessageId.isDefined) message.parentMessageId.get else JsNull)
    )
  }

  def jsSentMessages(list: Iterable[SentMessageListItem]): JsArray = {
    var json = Json.arr()
    list.foreach { message =>
      json = json.append(jsSentMessage(message))
    }
    json
  }

  def jsReceivedMessageWithChain(message: ReceivedMessageDetail, chain: List[MessageChainItem]): JsObject = {
    Json.obj(
      "id" -> message.id,
      "subject" -> (if (message.subject.isDefined) message.subject.get else JsNull),
      "body" -> (if (message.body.isDefined) message.body.get else JsNull),
      "senderName" -> message.senderName,
      "senderUserName" -> (if (message.senderUserName.isDefined) message.senderUserName.get else JsNull),
      "date" -> TimeUtil.serializeTimestamp(message.date),
      "important" -> message.important,
      "parentMessageId" -> (if (message.parentMessageId.isDefined) message.parentMessageId.get else JsNull),
      "personal" -> message.personal,
      "canReply" -> message.canReply,
      "chain" -> jsMessageChain(chain)
    )
  }

  def jsSentMessageWithChain(message: SentMessageDetail, chain: List[MessageChainItem]): JsObject = {
    Json.obj(
      "id" -> message.id,
      "subject" -> (if (message.subject.isDefined) message.subject.get else JsNull),
      "body" -> (if (message.body.isDefined) message.body.get else JsNull),
      "recipientCount" -> message.recipientCount,
      "singleRecipient" -> (if (message.singleRecipient.isDefined) jsMessageRecipientName(message.singleRecipient.get) else JsNull),
      "date" -> TimeUtil.serializeTimestamp(message.date),
      "important" -> message.important,
      "parentMessageId" -> (if (message.parentMessageId.isDefined) message.parentMessageId.get else JsNull),
      "chain" -> jsMessageChain(chain)
    )
  }

  private def jsMessageRecipientName(recipient: MessageRecipientName): JsObject = {
    Json.obj(
      "name" -> recipient.name,
      "userName" -> (if (recipient.userName.isDefined) recipient.userName.get else JsNull)
    )
  }

  def jsMessageRecipientNames(recipients: Iterable[MessageRecipientName]): JsArray = {
    var json = Json.arr()
    recipients.foreach { recipient =>
      json = json.append(jsMessageRecipientName(recipient))
    }
    json
  }

  def jsMessageChainItem(item: MessageChainItem): JsObject = {
    Json.obj(
      "id" -> item.id,
      "subject" -> (if (item.subject.isDefined) item.subject.get else JsNull),
      "body" -> (if (item.body.isDefined) item.body.get else JsNull),
      "date" -> TimeUtil.serializeTimestamp(item.date),
      "important" -> item.important,
      "senderName" -> item.senderName,
      "senderUserName" -> (if (item.senderUserName.isDefined) item.senderUserName.get else JsNull),
      "canReply" -> item.canReply,
    )
  }

  def jsMessageChain(list: Iterable[MessageChainItem]): JsArray = {
    var json = Json.arr()
    list.foreach { item =>
      json = json.append(jsMessageChainItem(item))
    }
    json
  }

  def jsReplyTargetInfo(info: ReplyTargetInfo): JsObject = {
    Json.obj(
      "targetType" -> (if (info.targetType.isDefined) info.targetType.get else JsNull),
      "communityId" -> (if (info.communityId.isDefined) info.communityId.get else JsNull),
      "communityName" -> (if (info.communityName.isDefined) info.communityName.get else JsNull),
      "organisationId" -> (if (info.organisationId.isDefined) info.organisationId.get else JsNull),
      "organisationName" -> (if (info.organisationName.isDefined) info.organisationName.get else JsNull),
      "senderUserId" -> (if (info.senderUserId.isDefined) info.senderUserId.get else JsNull),
      "senderUserName" -> (if (info.senderUserName.isDefined) info.senderUserName.get else JsNull)
    )
  }

  /** Minimal record for the client-side login cache. For administrators (Test Bed or community) this
   * carries the internal name/colour. For organisation users the effective (public-or-fallback-to-
   * internal) name/colour is used instead - so an organisation user's browser never receives a
   * community's internal-only flag naming. `adminOnly` is included for every role and every flag
   * (including admin-only ones) since an admin-only flag, once set on a session, is still shown
   * read-only to organisation users - only the *assignment* control needs to filter admin-only flags
   * out client-side; display (tag, column, filter) applies to all flags regardless. */
  def jsTestFlagForUser(testFlag: TestFlags, isAdmin: Boolean, translations: FieldTranslations = Map.empty): JsObject = {
    // The translations of the name are those of the public name if one is presented (a language without a translation of
    // the public name shows the public name, never the translated internal name).
    val nameTranslations = testFlagTranslationsForUser(testFlag, translations, isAdmin)
    if (isAdmin) {
      withTranslations(Json.obj(
        "id" -> testFlag.id,
        "name" -> testFlag.name,
        "colour" -> testFlag.colour,
        "adminOnly" -> testFlag.adminOnly
      ), nameTranslations)
    } else {
      withTranslations(Json.obj(
        "id" -> testFlag.id,
        "name" -> testFlag.effectiveName,
        "colour" -> testFlag.effectiveColour,
        "adminOnly" -> testFlag.adminOnly
      ), nameTranslations)
    }
  }

  def jsTestFlagsForUser(list: Iterable[TestFlags], isAdmin: Boolean, translations: EntityTranslations[Long] = Map.empty): JsArray = {
    var json = Json.arr()
    list.foreach { testFlag =>
      json = json.append(jsTestFlagForUser(testFlag, isAdmin, translations.getOrElse(testFlag.id, Map.empty)))
    }
    json
  }

  /** The Test Bed administrator's all-communities login cache - always the admin view (every flag,
   * internal name/colour) since the Test Bed administrator has full access to every community. */
  def jsAllCommunityTestFlagsForAdminLogin(flagsByCommunity: Map[Long, List[TestFlags]], translations: EntityTranslations[Long] = Map.empty): JsArray = {
    var json = Json.arr()
    flagsByCommunity.foreach { case (communityId, flags) =>
      json = json.append(Json.obj(
        "communityId" -> communityId,
        "flags" -> jsTestFlagsForUser(flags, isAdmin = true, translations)
      ))
    }
    json
  }

  def jsTrigger(trigger:Triggers):JsObject = {
    val json = Json.obj(
      "id"    -> trigger.id,
      "name"  -> trigger.name,
      "description" -> (if(trigger.description.isDefined) trigger.description.get else JsNull),
      "url"  -> trigger.url,
      "eventType" -> trigger.eventType,
      "serviceType" -> trigger.serviceType,
      "active" -> trigger.active,
      "latestResultOk" -> (if(trigger.latestResultOk.isDefined) trigger.latestResultOk.get else JsNull),
      "latestResultOutput" -> (if(trigger.latestResultOutput.isDefined) trigger.latestResultOutput.get else JsNull),
      "operation" -> (if(trigger.operation.isDefined) trigger.operation.get else JsNull)
    )
    json
  }

  def jsTriggers(list: Iterable[Triggers]):JsArray = {
    var json = Json.arr()
    list.foreach{ trigger =>
      json = json.append(jsTrigger(trigger))
    }
    json
  }

  def jsTriggerDataItem(item:TriggerData):JsObject = {
    val json = Json.obj(
      "dataId"  -> item.dataId,
      "dataType"  -> item.dataType
    )
    json
  }

  def jsTriggerDataItems(items:List[TriggerData]):JsArray = {
    var json = Json.arr()
    items.foreach { item =>
      json = json.append(jsTriggerDataItem(item))
    }
    json
  }

  def jsTriggerFireExpression(item:TriggerFireExpression):JsObject = {
    val json = Json.obj(
      "id"  -> item.id,
      "expression"  -> item.expression,
      "expressionType"  -> item.expressionType,
      "notMatch" -> item.notMatch
    )
    json
  }

  def jsTriggerFireExpressions(items:List[TriggerFireExpression]):JsArray = {
    var json = Json.arr()
    items.foreach { item =>
      json = json.append(jsTriggerFireExpression(item))
    }
    json
  }

  def jsTriggerInfo(trigger: Trigger): JsObject = {
    val json = Json.obj(
      "trigger"    -> jsTrigger(trigger.trigger),
      "data"  -> (if (trigger.data.isDefined) jsTriggerDataItems(trigger.data.get) else JsNull),
      "fireExpressions"  -> (if (trigger.fireExpressions.isDefined) jsTriggerFireExpressions(trigger.fireExpressions.get) else JsNull)
    )
    json
  }

  /**
   * Converts a CustomContent object into Play!'s JSON notation.
   * Does not support cross object conversion
   * @param customContent CustomContent object to be converted
   * @return JsObject
   */
  def jsCustomContent(customContent: CustomContent):JsObject = {
    var json = Json.obj(
      "id"    -> customContent.id,
      "name"  -> customContent.name,
      "default" -> customContent.default,
      "type" -> customContent.contentType.toInt
    )
    customContent.description.foreach(x => json += ("description" -> JsString(x)))
    customContent.content.foreach(x => json += ("content" -> JsString(x)))
    json
  }

  /**
   * Converts a List of CustomContent into Play!'s JSON notation
   * Does not support cross object conversion
   * @param list List of CustomContent to be convert
   * @return JsArray
   */
  def jsCustomContents(list: Iterable[CustomContent]): JsArray = {
    var json = Json.arr()
    list.foreach { customContent =>
      json = json.append(jsCustomContent(customContent))
    }
    json
  }

  /**
   * Converts a CustomContent object into a JSON string
   * @param customContent CustomContent object to be converted
   * @return String
   */
  def serializeCustomContent(customContent: Option[CustomContents], translations: FieldTranslations = Map.empty):String = {
    var jCustomContent: JsObject = jsExists(customContent.isDefined)
    customContent.foreach(x => jCustomContent = jCustomContent ++ jsCustomContent(x.toCustomContent()))
    withTranslations(jCustomContent, translations).toString
  }

  /**
   * The content types for which the Test Bed has a default defined.
   */
  def serializeTestBedDefaultTypes(types: Set[Short]): String = {
    Json.obj(
      "landingPage" -> types.contains(models.Enums.CustomContentType.LandingPage),
      "legalNotice" -> types.contains(models.Enums.CustomContentType.LegalNotice),
      "errorTemplate" -> types.contains(models.Enums.CustomContentType.ErrorTemplate)
    ).toString
  }

  def jsConformanceStatementDocumentationReportSettings(settings: ConformanceStatementDocumentationReportSettings): JsObject = {
    Json.obj(
      "enabled" -> settings.enabled,
      "includeOverview" -> settings.includeOverview,
      "includeStatementDocumentation" -> settings.includeStatementDocumentation,
      "includeTestCaseListing" -> settings.includeTestCaseListing,
      "includeTestSuiteDocumentation" -> settings.includeTestSuiteDocumentation,
      "includeTestCaseDocumentation" -> settings.includeTestCaseDocumentation,
      "includeSignature" -> settings.includeSignature
    )
  }

  def parseJsConformanceStatementDocumentationReportSettings(json: String, communityId: Long): ConformanceStatementDocumentationReportSettings = {
    val jsonConfig = Json.parse(json).as[JsObject]
    ConformanceStatementDocumentationReportSettings(
      0L,
      (jsonConfig \ "enabled").as[Boolean],
      (jsonConfig \ "includeOverview").as[Boolean],
      (jsonConfig \ "includeStatementDocumentation").as[Boolean],
      (jsonConfig \ "includeTestCaseListing").as[Boolean],
      (jsonConfig \ "includeTestSuiteDocumentation").as[Boolean],
      (jsonConfig \ "includeTestCaseDocumentation").as[Boolean],
      (jsonConfig \ "includeSignature").as[Boolean],
      communityId
    )
  }

  def jsReportSettings(settings: CommunityReportSettings, stylesheetExists: Boolean): JsObject = {
    var json = Json.obj(
    "stylesheetExists" -> stylesheetExists,
    "signPdfs" -> settings.signPdfs,
    "customPdfs" -> settings.customPdfs,
    "customPdfsWithCustomXml" -> settings.customPdfsWithCustomXml,
    "includeOptionalTests" -> settings.includeOptionalTests,
    "defaultFileNameExpression" -> ReportNameResolver.effectiveDefault(settings.reportType)
    )
    if (settings.customPdfService.isDefined) {
      json += ("customPdfService" -> JsString(settings.customPdfService.get))
    }
    if (settings.fileNameExpression.isDefined) {
      json += ("fileNameExpression" -> JsString(settings.fileNameExpression.get))
    }
    json
  }

  def jsExists(bool:Boolean):JsObject = {
    val json = Json.obj(
      "exists" -> bool
    )
    json
  }

  private def jsTestSuiteUploadItemResult(item: TestSuiteUploadItemResult):JsObject = {
    val json = Json.obj(
      "name" -> item.itemName,
      "type" -> item.itemType,
      "action" -> item.actionType,
      "specification" -> item.specification
    )
    json
  }

  private def jsTestSuiteUploadItemResults(items: Iterable[TestSuiteUploadItemResult]):JsArray = {
    var json = Json.arr()
    for (item <- items) {
      json = json.append(jsTestSuiteUploadItemResult(item))
    }
    json
  }

  private def toJsArray(values: Option[List[Long]]): JsArray = {
    var json = Json.arr()
    if (values.isDefined) {
      values.get.foreach { value =>
        json = json.append(JsNumber(value))
      }
    }
    json
  }

  def jsConformanceSnapshotList(latestLabel: Option[String], snapshots: Iterable[ConformanceSnapshot], public: Boolean, withApiKeys: Boolean,
                                translations: EntityTranslations[Long] = Map.empty, latestTranslations: FieldTranslations = Map.empty): JsObject = {
    var json = Json.obj(
      "snapshots" -> jsConformanceSnapshots(snapshots, public, withApiKeys, translations)
    )
    if (latestLabel.isDefined) {
      json += ("latest" -> JsString(latestLabel.get))
    }
    if (!public && latestTranslations.nonEmpty) {
      json += ("latestTranslations" -> jsDataTranslations(latestTranslations))
    }
    json
  }

  private def jsConformanceSnapshots(snapshots: Iterable[ConformanceSnapshot], public: Boolean, withApiKeys: Boolean, translations: EntityTranslations[Long]): JsArray = {
    var array = Json.arr()
    snapshots.foreach { snapshot =>
      array = array.append(jsConformanceSnapshot(snapshot, public, withApiKeys, translations.getOrElse(snapshot.id, Map.empty)))
    }
    array
  }

  def jsConformanceSnapshot(snapshot: ConformanceSnapshot, public: Boolean, withApiKey: Boolean, translations: FieldTranslations = Map.empty):JsObject = {
    var json = Json.obj(
      "id" -> snapshot.id,
      "snapshotTime" -> TimeUtil.serializeTimestamp(snapshot.snapshotTime)
    )
    if (withApiKey) {
      json += ("apiKey" -> JsString(snapshot.apiKey))
    }
    if (public) {
      json += ("label" -> JsString(snapshot.publicLabel.getOrElse(snapshot.label)))
    } else {
      json += ("label" -> JsString(snapshot.label))
      if (snapshot.publicLabel.isDefined) {
        json += ("publicLabel" -> JsString(snapshot.publicLabel.get))
      }
      json += ("hidden" -> JsBoolean(!snapshot.isPublic))
      json = withTranslations(json, translations)
    }
    json
  }

  def jsEndpointId(endpointId: Long): JsObject = {
    Json.obj("endpoint" -> endpointId)
  }

  def jsApiKey(apiKey: String): JsObject = {
    Json.obj("apiKey" -> apiKey)
  }

  private def toJsonString(value: Option[String]): JsValue = {
    value.map(JsString).getOrElse(JsNull)
  }

  def jsTestSuiteUploadResult(result: TestSuiteUploadResult):JsObject = {
    val json = Json.obj(
      "success"    -> result.success,
      "errorInformation"  -> toJsonString(result.errorInformation),
      "pendingFolderId"  -> toJsonString(result.pendingTestSuiteFolderName),
      "existsForSpecs" -> testSuiteExistsForSpec(result.existsForSpecs),
      "matchingDataExists" -> toJsArray(result.matchingDataExists),
      "items" -> (if (result.items.isDefined) jsTestSuiteUploadItemResults(result.items.get) else JsNull),
      "validationReport" -> (if (result.validationReport.isDefined) jsTAR(result.validationReport.get) else JsNull),
      "needsConfirmation" -> result.needsConfirmation,
      "testCases" -> (if (result.testCases.isDefined) jsTestSuiteUploadSpecificationTestCases(result.testCases.get) else JsNull),
      "sharedTestSuiteId" -> (if (result.sharedTestSuiteId.isDefined) result.sharedTestSuiteId.get else JsNull),
      "sharedTestCases" -> (if (result.sharedTestCases.isDefined) jsTestSuiteUploadTestCases(result.sharedTestCases.get) else JsNull),
      "updateMetadata" -> result.updateMetadata,
      "updateSpecification" -> result.updateSpecification
    )
    json
  }

  private def testSuiteExistsForSpec(info: Option[List[(Long, Boolean)]]): JsArray = {
    var json = Json.arr()
    if (info.isDefined) {
      info.get.foreach { value =>
        json = json.append(Json.obj(
          "id" -> value._1,
          "shared" -> value._2
        ))
      }
    }
    json
  }

  private def jsTestSuiteUploadSpecificationTestCases(specTestCases: Map[Long, List[TestSuiteUploadTestCase]]): JsArray = {
    var specArray = Json.arr()
    specTestCases.foreach { entry =>
      specArray = specArray.append(Json.obj(
        "specification" -> entry._1,
        "testCases" -> jsTestSuiteUploadTestCases(entry._2)
      ))
    }
    specArray
  }

  private def jsTestSuiteUploadTestCases(testCases: List[TestSuiteUploadTestCase]): JsArray = {
    var testCaseArray = Json.arr()
    testCases.foreach { testCase =>
      testCaseArray = testCaseArray.append(Json.obj(
        "identifier" -> testCase.identifier,
        "name" -> testCase.name,
        "status" -> testCase.matchType.id,
        "updateMetadata" -> testCase.updateMetadata,
        "resetTestHistory" -> testCase.resetTestHistory
      ))
    }
    testCaseArray
  }

  /** Splits a TAR validation report's items into errors/warnings/messages JSON arrays, omitting arrays that end up empty. */
  private def jsValidationReportItems(validationReport: Option[TAR], extraMessages: JsArray = Json.arr()): (JsArray, JsArray, JsArray) = {
    var errors = Json.arr()
    var warnings = Json.arr()
    var messages = extraMessages
    if (validationReport.exists(_.getReports != null)) {
      validationReport.get.getReports.getInfoOrWarningOrError.asScala.toList.foreach(item => {
        var itemJson = Json.obj("description" -> item.getValue.asInstanceOf[BAR].getDescription)
        if (item.getValue.asInstanceOf[BAR].getLocation != null) {
          itemJson = itemJson.+("location", JsString(item.getValue.asInstanceOf[BAR].getLocation))
        }
        if (item.getName.getLocalPart == "error") {
          errors = errors.append(itemJson)
        } else if (item.getName.getLocalPart == "warning") {
          warnings = warnings.append(itemJson)
        } else {
          messages = messages.append(itemJson)
        }
      })
    }
    (errors, warnings, messages)
  }

  private def withValidationReportItems(json: JsObject, errors: JsArray, warnings: JsArray, messages: JsArray): JsObject = {
    var result = json
    if (errors.value.nonEmpty) {
      result = result.+("errors", errors)
    }
    if (warnings.value.nonEmpty) {
      result = result.+("warnings", warnings)
    }
    if (messages.value.nonEmpty) {
      result = result.+("messages", messages)
    }
    result
  }

  def jsTestSuiteValidationInfo(validationReport: TAR): JsObject = {
    val (errors, warnings, messages) = jsValidationReportItems(Some(validationReport))
    withValidationReportItems(
      Json.obj("valid" -> (validationReport.getCounters.getNrOfErrors.longValue() == 0)),
      errors, warnings, messages
    )
  }

  def jsTestSuiteDeployInfo(resultWithKeys: TestSuiteUploadResultWithApiKeys, showIdentifiers: Boolean):JsObject = {
    var extraMessages = Json.arr()
    if (resultWithKeys.result.existsForSpecs.nonEmpty) {
      // Non-shared test suite that we tried to deploy to a specification with a matching (by identifier) shared test suite.
      extraMessages = extraMessages.append(Json.obj("description" -> "The specification contains a shared test suite with the same identifier. Deployment was skipped."))
    }
    val (errors, warnings, messages) = jsValidationReportItems(resultWithKeys.result.validationReport, extraMessages)
    var json = withValidationReportItems(
      Json.obj("completed" -> resultWithKeys.result.success),
      errors, warnings, messages
    )
    // API key identifiers.
    if (showIdentifiers && resultWithKeys.testSuiteIdentifier.isDefined) {
      var identifiers = Json.obj(
        "testSuite" -> resultWithKeys.testSuiteIdentifier.get
      )
      if (resultWithKeys.testCaseIdentifiers.isDefined && resultWithKeys.testCaseIdentifiers.get.nonEmpty) {
        identifiers = identifiers+("testCases" -> jsStringArray(resultWithKeys.testCaseIdentifiers.get))
      }
      if (resultWithKeys.specifications.isDefined && resultWithKeys.specifications.get.nonEmpty) {
        identifiers = identifiers+("specifications" -> jsTestSuiteSpecificationApiKeys(resultWithKeys.specifications.get))
      }
      json = json+("identifiers", identifiers)
    }
    json
  }

  private def jsTestSuiteSpecificationApiKeys(specifications: Iterable[SpecificationActorApiKeys]): JsArray = {
    var specArray = Json.arr()
    specifications.foreach { spec =>
      var specJson = Json.obj(
        "name" -> spec.specificationName,
        "identifier" -> spec.specificationApiKey,
      )
      if (spec.actors.isDefined && spec.actors.get.nonEmpty) {
        specJson = specJson + ("actors" -> jsTestSuiteSpecificationActorApiKeys(spec.actors.get))
      }
      specArray = specArray.append(specJson)
    }
    specArray
  }

  private def jsTestSuiteSpecificationActorApiKeys(actors: Iterable[KeyValueRequired]): JsArray = {
    var actorArray = Json.arr()
    actors.foreach { actor =>
      actorArray = actorArray.append(Json.obj(
        "name" -> actor.key,
        "identifier" -> actor.value
      ))
    }
    actorArray
  }

  def jsTAR(report: TAR): JsObject = {
    val json = Json.obj(
      "counters" -> jsValidationCounters(report.getCounters),
      "result" -> report.getResult.value(),
      "reports" -> jsTARReports(report.getReports)
    )
    json
  }

  def jsTARReports(reports: TestAssertionGroupReportsType): JsArray = {
    var json = Json.arr()
    if (reports != null && reports.getInfoOrWarningOrError != null) {
      reports.getInfoOrWarningOrError.asScala.toList.foreach(item => {
        val jsItem = jsTestAssertionReportType(item)
        if (jsItem != null) {
          json = json.append(jsItem)
        }
      })
    }
    json
  }

  def jsTestAssertionReportType(reportItem: JAXBElement[TestAssertionReportType]): JsObject = {
    if (reportItem != null && reportItem.getValue.isInstanceOf[BAR]) {
      val json = Json.obj(
        "level" -> reportItem.getName.getLocalPart,
        "assertionId" -> reportItem.getValue.asInstanceOf[BAR].getAssertionID,
        "description" -> reportItem.getValue.asInstanceOf[BAR].getDescription,
        "location" -> reportItem.getValue.asInstanceOf[BAR].getLocation
      )
      json
    } else {
      null
    }
  }

  def jsValidationCounters(counters: ValidationCounters): JsObject = {
    val json = Json.obj(
      "infos" -> counters.getNrOfAssertions.intValue(),
      "errors" -> counters.getNrOfErrors.intValue(),
      "warnings" -> counters.getNrOfWarnings.intValue()
    )
    json
  }

  def jsConformanceTestCases(testCases: Iterable[ConformanceTestCase]): JsArray = {
    var json = Json.arr()
    testCases.foreach { testCase =>
      json = json.append(Json.obj(
        "id" -> testCase.id,
        "sname" -> testCase.name,
        "description" -> (if (testCase.description.isDefined) testCase.description.get else JsNull),
        "outputMessage" -> (if (testCase.outputMessage.isDefined) testCase.outputMessage.get else JsNull),
        "sessionId" -> (if (testCase.sessionId.isDefined) testCase.sessionId.get else JsNull),
        "updateTime" -> (if (testCase.updateTime.isDefined) TimeUtil.serializeTimestamp(testCase.updateTime.get) else JsNull),
        "hasDocumentation" -> testCase.hasDocumentation,
        "optional" -> testCase.optional,
        "disabled" -> testCase.disabled,
        "result" -> testCase.result.value(),
        "tags" -> (if (testCase.tags.isDefined) jsTags(testCase.tags.get) else JsNull),
        "specReference" -> (if (testCase.specReference.isDefined) testCase.specReference.get else JsNull),
        "specDescription" -> (if (testCase.specDescription.isDefined) testCase.specDescription.get else JsNull),
        "specLink" -> (if (testCase.specLink.isDefined) testCase.specLink.get else JsNull),
        "group" -> (if (testCase.group.isDefined) testCase.group.get else JsNull),
        "flagId" -> (if (testCase.flagId.isDefined) testCase.flagId.get else JsNull)
      ))
    }
    json
  }

  def jsConformanceTestSuites(testSuites: Iterable[ConformanceTestSuite]): JsArray = {
    var json = Json.arr()
    testSuites.foreach { testSuite =>
      val hasOptional = testSuite.completedOptional > 0 || testSuite.failedOptional > 0 || testSuite.undefinedOptional > 0
      var obj = Json.obj(
        "id" -> testSuite.id,
        "sname" -> testSuite.name,
        "description" -> (if (testSuite.description.isDefined) testSuite.description.get else JsNull),
        "hasDocumentation" -> testSuite.hasDocumentation,
        "specReference" -> (if (testSuite.specReference.isDefined) testSuite.specReference.get else JsNull),
        "specDescription" -> (if (testSuite.specDescription.isDefined) testSuite.specDescription.get else JsNull),
        "specLink" -> (if (testSuite.specLink.isDefined) testSuite.specLink.get else JsNull),
        "result" -> testSuite.result.value(),
        "hasOptional" -> hasOptional,
        "hasDisabled" -> testSuite.hasDisabled,
        "testCases" -> jsConformanceTestCases(testSuite.testCases)
      )
      if (testSuite.testCaseGroups.nonEmpty) {
        obj = obj + ("testCaseGroups" -> jsTestCaseGroups(testSuite.testCaseGroups))
      }
      json = json.append(obj)
    }
    json
  }

  def jsTestCaseGroups(testCaseGroups: Iterable[TestCaseGroup]): JsArray = {
    var json = Json.arr()
    testCaseGroups.foreach { group =>
      json = json.append(jsTestCaseGroup(group))
    }
    json
  }

  def jsTestCaseGroup(group: TestCaseGroup): JsObject = {
    var obj = Json.obj(
      "id" -> group.id
    )
    if (group.name.isDefined) obj = obj + ("name" -> JsString(group.name.get))
    if (group.description.isDefined) obj = obj + ("description" -> JsString(group.description.get))
    obj
  }

  def jsTags(tags: Iterable[TestCaseTag]): JsArray = {
    var json = Json.arr()
    tags.foreach { tag =>
      var tagJson = Json.obj("name" -> tag.name)
      if (tag.description.isDefined) tagJson = tagJson + ("description" -> JsString(tag.description.get))
      if (tag.foreground.isDefined) tagJson = tagJson + ("foreground" -> JsString(tag.foreground.get))
      if (tag.background.isDefined) tagJson = tagJson + ("background" -> JsString(tag.background.get))
      json = json.append(tagJson)
    }
    json
  }

  def jsConformanceStatement(statement: ConformanceStatementItem, results: SearchResult[models.ConformanceStatus], systemInfo: models.System, documentation: Option[String] = None, archived: Boolean = false): JsObject = {
    var json = Json.obj(
      "archived" -> archived,
      "statement" -> jsConformanceStatementItem(statement),
      "results" -> jsSearchResult(results, jsConformanceStatusForPaging),
      "system" -> jsSystem(systemInfo.toCaseObject),
      "organisation" -> jsOrganization(systemInfo.owner.get) // This is always present.
    )
    if (documentation.isDefined && documentation.get.nonEmpty) {
      json = json + ("documentation" -> JsString(documentation.get))
    }
    json
  }

  def jsConformanceStatusForPaging(list: Iterable[ConformanceStatus]): JsArray = {
    var json = Json.arr()
    list.foreach{ status =>
      json = json.append(jsConformanceStatus(status))
    }
    json
  }

  def jsConformanceStatus(status: ConformanceStatus): JsObject = {
    val json = Json.obj(
      "summary" -> Json.obj(
        "failed"    -> status.failed,
        "completed"    -> status.completed,
        "undefined"    -> status.undefined,
        "failedOptional" -> status.failedOptional,
        "completedOptional" -> status.completedOptional,
        "undefinedOptional" -> status.undefinedOptional,
        "failedToConsider"    -> status.failedToConsider,
        "completedToConsider"    -> status.completedToConsider,
        "undefinedToConsider"    -> status.undefinedToConsider,
        "hasDisabled" -> status.hasDisabled,
        "result" -> status.result.value(),
        "hasBadge" -> status.hasBadge,
        "updateTime" -> (if (status.updateTime.isDefined) TimeUtil.serializeTimestamp(status.updateTime.get) else JsNull),
        "systemId" -> status.systemId,
        "domainId" -> status.domainId,
        "specificationId" -> status.specificationId,
        "actorId" -> status.actorId
      ),
      "testSuites" -> jsConformanceTestSuites(status.testSuites),
      "testSuiteCount" -> status.testSuiteCount
    )
    json
  }

  def jsConformanceResultFullList(result: SearchResult[ConformanceStatementFull]): JsObject = {
    jsSearchResult(result, (list: Iterable[ConformanceStatementFull]) => {
      var json = Json.arr()
      list.foreach{ info =>
        json = json.append(jsConformanceResultFull(info))
      }
      json
    })
  }

  def jsConformanceResultFull(item: ConformanceStatementFull): JsObject = {
    Json.obj(
      "communityId"    -> item.communityId,
      "communityName"    -> item.communityName,
      "organizationId"    -> item.organizationId,
      "organizationName"    -> item.organizationName,
      "systemId"    -> item.systemId,
      "systemName"    -> item.systemName,
      "domainId"    -> item.domainId,
      "domainName"    -> item.domainName,
      "specificationId"    -> item.specificationId,
      "specName"    -> item.specificationName,
      "specGroupName"    -> (if(item.specificationGroupName.isDefined) item.specificationGroupName.get else JsNull),
      "specGroupOptionName"    -> item.specificationGroupOptionName,
      "actorId"    -> item.actorId,
      "actorName"    -> item.actorFull,
      "testSuiteName" -> item.testSuiteName,
      "testCaseName" -> item.testCaseName,
      "testCaseDescription" -> item.testCaseDescription,
      "failed"    -> item.failedTests,
      "completed"    -> item.completedTests,
      "undefined"    -> item.undefinedTests,
      "failedOptional" -> item.failedOptionalTests,
      "completedOptional" -> item.completedOptionalTests,
      "undefinedOptional" -> item.undefinedOptionalTests,
      "failedToConsider"    -> item.failedTestsToConsider,
      "completedToConsider"    -> item.completedTestsToConsider,
      "undefinedToConsider"    -> item.undefinedTestsToConsider,
      "result" -> item.result,
      "updateTime" -> (if(item.updateTime.isDefined) TimeUtil.serializeTimestamp(item.updateTime.get) else JsNull),
      "outputMessage" -> item.outputMessage
    )
  }

  def jsCommunityKeystore(keystoreType: String): JsObject = {
    Json.obj(
      "keystoreType" -> keystoreType
    )
  }

  def jsConformanceSettings(settings: ConformanceCertificate, translations: Option[FieldTranslations] = None): JsObject = {
    val json = Json.obj(
      "title" -> (if(settings.title.isDefined) settings.title.get else JsNull),
      "message" -> (if(settings.message.isDefined) settings.message.get else JsNull),
      "includeTitle" -> settings.includeTitle,
      "includeMessage" -> settings.includeMessage,
      "includeTestStatus" -> settings.includeTestStatus,
      "includeTestCases" -> settings.includeTestCases,
      "includeDetails" -> settings.includeDetails,
      "includeSignature" -> settings.includeSignature,
      "includePageNumbers" -> settings.includePageNumbers,
      "includeOptionalTests" -> settings.includeOptionalTests,
      "includeTestDetails" -> settings.includeTestDetails,
      "community" -> settings.community
    )
    translations.map(x => json + ("translations" -> jsDataTranslations(x))).getOrElse(json)
  }

  def jsConformanceOverviewCertificateMessages(data: Iterable[ConformanceOverviewCertificateMessage], translations: Option[List[FieldTranslations]] = None): JsArray = {
    var json = Json.arr()
    data.zipWithIndex.foreach { case (item, index) =>
      json = json.append(jsConformanceOverviewCertificateMessage(item, translations.flatMap(_.lift(index))))
    }
    json
  }

  def jsConformanceOverviewCertificateMessage(data: ConformanceOverviewCertificateMessage, translations: Option[FieldTranslations] = None): JsObject = {
    var level: Option[String] = None
    var identifier: Option[Long] = None
    if (data.messageType == OverviewLevelType.DomainLevel.id) {
      level = Some("domain")
      identifier = data.domain
    } else if (data.messageType == OverviewLevelType.SpecificationGroupLevel.id) {
      level = Some("group")
      identifier = data.group
    } else if (data.messageType == OverviewLevelType.SpecificationLevel.id) {
      level = Some("specification")
      identifier = data.specification
    } else {
      level = Some("all")
    }
    var json = Json.obj(
      "id" -> data.id,
      "level" -> level.get,
      "message" -> data.message
    )
    if (identifier.isDefined) {
      json = json + ("identifier" -> JsNumber(identifier.get))
    }
    if (translations.isDefined) {
      json = json + ("translations" -> jsDataTranslations(translations.get))
    }
    json
  }

  def jsConformanceOverviewSettings(data: ConformanceOverviewCertificateWithMessages, translations: Option[ConformanceOverviewCertificateTranslations] = None): JsObject = {
    var json = Json.obj(
      "title" -> (if(data.settings.title.isDefined) data.settings.title.get else JsNull),
      "includeTitle" -> data.settings.includeTitle,
      "includeMessage" -> data.settings.includeMessage,
      "includeTestStatus" -> data.settings.includeStatementStatus,
      "includeTestCases" -> data.settings.includeStatements,
      "includeTestCaseDetails" -> data.settings.includeStatementDetails,
      "includeDetails" -> data.settings.includeDetails,
      "includeSignature" -> data.settings.includeSignature,
      "includePageNumbers" -> data.settings.includePageNumbers,
      "enableAllLevel" -> data.settings.enableAllLevel,
      "enableDomainLevel" -> data.settings.enableDomainLevel,
      "enableGroupLevel" -> data.settings.enableGroupLevel,
      "enableSpecificationLevel" -> data.settings.enableSpecificationLevel,
      "includeOptionalTests" -> data.settings.includeOptionalTests,
      "includeTestDetails" -> data.settings.includeTestDetails,
      "community" -> data.settings.community
    )
    if (data.messages.nonEmpty) {
      json = json + ("messages" -> jsConformanceOverviewCertificateMessages(data.messages, translations.map(_.messages)))
    }
    if (translations.isDefined) {
      json = json + ("translations" -> jsDataTranslations(translations.get.settings))
    }
    json
  }

  def jsConformanceSettingsValidation(problem: String, level: String): JsObject = {
    val json = Json.obj(
      "problem"    -> problem,
      "level"    -> level
    )
    json
  }

  def jsOrganisationParametersWithValues(list: List[OrganisationParametersWithValue], includeValues: Boolean):JsArray = {
    var json = Json.arr()
    list.foreach { parameter =>
      json = json.append(jsOrganisationParametersWithValue(parameter, includeValues))
    }
    json
  }

  def jsOrganisationParametersWithValue(param: OrganisationParametersWithValue, includeValues: Boolean): JsObject = {
    var json = jsOrganisationParameter(param.parameter)
    json = json.+("configured" -> JsBoolean(param.value.isDefined))
    if (includeValues) {
      if (param.value.isDefined && param.parameter.kind != PropertyKind.SECRET) {
        json = json.+("value" -> JsString(param.value.get.value))
        if (param.value.get.contentType.isDefined && param.parameter.kind == PropertyKind.BINARY) {
          json = json.+("mimeType" -> JsString(param.value.get.contentType.get))
        }
      }
    }
    json
  }

  def jsParametersWithValues(list: List[ParametersWithValue], includeValues: Boolean):JsArray = {
    var json = Json.arr()
    list.foreach { parameter =>
      json = json.append(jsParametersWithValue(parameter, includeValues))
    }
    json
  }

  def jsParametersWithValue(param: ParametersWithValue, includeValues: Boolean): JsObject = {
    var json = jsParameter(param.parameter)
    json = json.+("configured" -> JsBoolean(param.value.isDefined))
    if (includeValues) {
      if (param.value.isDefined && param.parameter.kind != PropertyKind.SECRET) {
        json = json.+("value" -> JsString(param.value.get.value))
        if (param.value.get.contentType.isDefined && param.parameter.kind == PropertyKind.BINARY) {
          json = json.+("mimeType" -> JsString(param.value.get.contentType.get))
        }
      }
    }
    json
  }

  def jsSystemParametersWithValues(list: List[SystemParametersWithValue], includeValues: Boolean):JsArray = {
    var json = Json.arr()
    list.foreach { parameter =>
      json = json.append(jsSystemParametersWithValue(parameter, includeValues))
    }
    json
  }

  def jsSystemParametersWithValue(param: SystemParametersWithValue, includeValues: Boolean): JsObject = {
    var json = jsSystemParameter(param.parameter)
    json = json.+("configured" -> JsBoolean(param.value.isDefined))
    if (includeValues) {
      if (param.value.isDefined && param.parameter.kind != PropertyKind.SECRET) {
        json = json.+("value" -> JsString(param.value.get.value))
        if (param.value.get.contentType.isDefined && param.parameter.kind == PropertyKind.BINARY) {
          json = json.+("mimeType" -> JsString(param.value.get.contentType.get))
        }
      }
    }
    json
  }

  def jsCommunityLabels(labels: List[CommunityLabels]): JsArray = {
    var json = Json.arr()
    labels.foreach { label =>
      json = json.append(jsCommunityLabel(label))
    }
    json
  }

  def jsCommunityLabel(label: CommunityLabels): JsObject = {
    val json = Json.obj(
      "labelType"    -> label.labelType,
      "singularForm"    -> label.singularForm,
      "pluralForm"    -> label.pluralForm,
      "fixedCase" -> JsBoolean(label.fixedCase),
      "language" -> label.language
    )
    json
  }

  def jsStatementParametersMinimal(items: List[StatementParameterMinimal]): JsArray = {
    var json = Json.arr()
    items.foreach { item =>
      json = json.append(Json.obj(
        "id" -> item.id,
        "name" -> item.name,
        "testKey" -> item.testKey,
        "kind" -> item.kind
      ))
    }
    json
  }

  def jsProcessRequest(processRequest: ProcessRequest, forGitbRestApi: Boolean): JsObject = {
    var json = Json.obj()
    if (processRequest.getOperation != null) {
      json += ("operation" -> JsString(processRequest.getOperation))
    }
    if (processRequest.getInput.asScala.nonEmpty) {
      var inputs = Json.arr()
      processRequest.getInput.asScala.foreach { input =>
        inputs = inputs.append(jsAnyContent(input))
      }
      json += ((if (forGitbRestApi) "input" else "inputs") -> inputs)
    }
    json
  }

  def jsAnyContent(content: AnyContent): JsObject = {
    var json = Json.obj()
    if (content.getName != null) json = json + ("name" -> JsString(content.getName))
    if (content.getType != null) {
      json = json + ("type" -> JsString(content.getType))
      if (content.getType == "binary") {
        json = json + ("embeddingMethod" -> JsString(ValueEmbeddingEnumeration.BASE_64.value()))
      }
    }
    if (content.getValue != null) {
      json = json + ("value" -> JsString(content.getValue))
    }
    if (content.getEncoding != null) json = json + ("encoding" -> JsString(content.getEncoding))
    if (content.getMimeType != null) json = json + ("mimeType" -> JsString(content.getMimeType))
    if (content.getItem.asScala.nonEmpty) {
      var children = Json.arr()
      content.getItem.asScala.foreach { item =>
        children = children.append(jsAnyContent(item))
      }
      json = json + ("item" -> children)
    }
    json
  }

  def jsSoftwareVersionCheckSettings(settings: SoftwareVersionCheckSettings): JsObject = {
    Json.obj(
      "enabled" -> JsBoolean(settings.enabled),
      "jws" -> JsString(settings.jws),
      "jwks" -> JsString(settings.jwks)
    )
  }

  def parseJsSoftwareVersionCheckSettings(jsonString: String): SoftwareVersionCheckSettings = {
    val json = Json.parse(jsonString)
    SoftwareVersionCheckSettings(
      enabled = (json \ "enabled").as[Boolean],
      jws = (json \ "jws").as[String],
      jwks = (json \ "jwks").as[String]
    )
  }

  def jsLanguageSettings(settings: LanguageSettings): JsObject = {
    Json.obj(
      "defaultLanguage" -> settings.defaultLanguage,
      "availableLanguages" -> settings.availableLanguages,
      "supportDataTranslations" -> settings.supportDataTranslations,
      "highlightMissingTranslations" -> settings.highlightMissingTranslations
    )
  }

  def parseJsLanguageSettings(jsonString: String): LanguageSettings = {
    val json = Json.parse(jsonString)
    LanguageSettings.normalise(
      (json \ "defaultLanguage").asOpt[String].getOrElse(LanguageSettings.BuiltInDefaultLanguage),
      (json \ "availableLanguages").asOpt[List[String]].getOrElse(List.empty),
      (json \ "supportDataTranslations").asOpt[Boolean].getOrElse(true),
      (json \ "highlightMissingTranslations").asOpt[Boolean].getOrElse(true)
    )
  }

  def jsReportSettings(settings: ReportSettings): JsObject = {
    // Backfill any report type missing from the persisted map (e.g. one added after the settings
    // were last saved) with its built-in default, so the editing screen never shows a blank value.
    val completeFileNameExpressions = Configurations.REPORT_NAMING_EXPRESSIONS.map { case (reportType, builtInDefault) =>
      reportType -> settings.fileNameExpressions.getOrElse(reportType, builtInDefault)
    }
    var json = Json.obj(
      "enabled" -> JsBoolean(settings.enabled),
      "fileNameExpressions" -> JsObject(completeFileNameExpressions.map { case (reportType, expression) =>
        reportType.toString -> (JsString(expression): JsValue)
      })
    )
    if (settings.timeZone.isDefined) {
      json = json ++ Json.obj("timeZone" -> JsString(settings.timeZone.get))
    }
    if (settings.dateFormat.isDefined || settings.dateTimeFormat.isDefined || settings.dateFileFormat.isDefined) {
      var dateFormats = Json.obj()
      if (settings.dateFormat.isDefined) {
        dateFormats = dateFormats ++ Json.obj("date" -> JsString(settings.dateFormat.get))
      }
      if (settings.dateTimeFormat.isDefined) {
        dateFormats = dateFormats ++ Json.obj("dateTime" -> JsString(settings.dateTimeFormat.get))
      }
      if (settings.dateFileFormat.isDefined) {
        dateFormats = dateFormats ++ Json.obj("dateFile" -> JsString(settings.dateFileFormat.get))
      }
      json = json ++ Json.obj("dateFormats" -> dateFormats)
    }
    json
  }

  def parseJsReportSettings(jsonString: String): ReportSettings = {
    val json = Json.parse(jsonString)
    val expressions = (json \ "fileNameExpressions").asOpt[JsObject].map { obj =>
      obj.fields.map { case (reportType, expression) => reportType.toShort -> expression.as[String] }.toMap
    }.getOrElse(Map[Short, String]())
    val dateFormats = (json \ "dateFormats").asOpt[JsObject]
    ReportSettings(
      enabled = (json \ "enabled").as[Boolean],
      fileNameExpressions = expressions,
      timeZone = (json \ "timeZone").asOpt[String],
      dateFormat = dateFormats.flatMap(obj => (obj \ "date").asOpt[String]),
      dateTimeFormat = dateFormats.flatMap(obj => (obj \ "dateTime").asOpt[String]),
      dateFileFormat = dateFormats.flatMap(obj => (obj \ "dateFile").asOpt[String])
    )
  }

  def jsWelcomeTexts(texts: WelcomeTexts): JsObject = {
    Json.obj(
      "title" -> JsString(texts.title),
      "logInCardTitle" -> JsString(texts.logInCardTitle),
      "logInCardContent" -> JsString(texts.logInCardContent),
      "confirmRoleCardTitle" -> JsString(texts.confirmRoleCardTitle),
      "confirmRoleCardContent" -> JsString(texts.confirmRoleCardContent),
      "registerCardTitle" -> JsString(texts.registerCardTitle),
      "registerCardContent" -> JsString(texts.registerCardContent),
      "demoCardTitle" -> JsString(texts.demoCardTitle),
      "demoCardContent" -> JsString(texts.demoCardContent)
    )
  }

  /**
   * Parses a persisted welcome page texts JSON value, falling back to the built-in default for any
   * property that is missing or blank. This means a partial JSON value (e.g. one written by a
   * migration, or predating a text added after it was last saved) always yields a complete result.
   */
  def parseJsWelcomeTexts(jsonString: String): WelcomeTexts = {
    val json = Json.parse(jsonString)
    def textOrDefault(propertyName: String, default: String): String = {
      (json \ propertyName).asOpt[String].filter(StringUtils.isNotBlank).getOrElse(default)
    }
    WelcomeTexts(
      title = textOrDefault("title", WelcomeTexts.TitleDefault),
      logInCardTitle = textOrDefault("logInCardTitle", WelcomeTexts.LogInCardTitleDefault),
      logInCardContent = textOrDefault("logInCardContent", WelcomeTexts.LogInCardContentDefault),
      confirmRoleCardTitle = textOrDefault("confirmRoleCardTitle", WelcomeTexts.ConfirmRoleCardTitleDefault),
      confirmRoleCardContent = textOrDefault("confirmRoleCardContent", WelcomeTexts.ConfirmRoleCardContentDefault),
      registerCardTitle = textOrDefault("registerCardTitle", WelcomeTexts.RegisterCardTitleDefault),
      registerCardContent = textOrDefault("registerCardContent", WelcomeTexts.RegisterCardContentDefault),
      demoCardTitle = textOrDefault("demoCardTitle", WelcomeTexts.DemoCardTitleDefault),
      demoCardContent = textOrDefault("demoCardContent", WelcomeTexts.DemoCardContentDefault)
    )
  }

  def jsTestEngineCallbackSettings(settings: TestEngineCallbackSettings): JsObject = {
    Json.obj(
      "enabled" -> JsBoolean(settings.enabled),
      "soapEnabled" -> JsBoolean(settings.soapEnabled),
      "restEnabled" -> JsBoolean(settings.restEnabled),
      "apiKeysEnabled" -> JsBoolean(settings.apiKeysEnabled),
      "apiKeysOptional" -> JsBoolean(settings.apiKeysOptional)
    )
  }

  def parseJsTestEngineCallbackSettings(jsonString: String): TestEngineCallbackSettings = {
    val json = Json.parse(jsonString)
    TestEngineCallbackSettings(
      enabled = (json \ "enabled").as[Boolean],
      soapEnabled = (json \ "soapEnabled").as[Boolean],
      restEnabled = (json \ "restEnabled").as[Boolean],
      apiKeysEnabled = (json \ "apiKeysEnabled").as[Boolean],
      apiKeysOptional = (json \ "apiKeysOptional").asOpt[Boolean].getOrElse(false)
    )
  }

  def jsEmailSettings(settings: EmailSettings, maskPassword: Boolean = true): JsObject = {
    var json = Json.obj("enabled" -> JsBoolean(settings.enabled))
    if (settings.from.isDefined) json = json + ("from" -> JsString(settings.from.get))
    if (settings.to.isDefined && settings.to.get.nonEmpty) json = json + ("to" -> jsStringArray(settings.to.get))
    if (settings.smtpHost.isDefined) json = json + ("host" -> JsString(settings.smtpHost.get))
    if (settings.smtpPort.isDefined) json = json + ("port" -> JsNumber(settings.smtpPort.get))
    if (settings.authEnabled.exists(x => x)) {
      json = json + ("authenticate" -> JsBoolean(settings.authEnabled.get))
      if (settings.authUsername.exists(StringUtils.isNoneBlank(_))) json = json + ("username" -> JsString(settings.authUsername.get))
      if (settings.authPassword.exists(StringUtils.isNoneBlank(_))) json = json + ("password" -> JsString(if (maskPassword) "*****" else settings.authPassword.get))
    }
    if (settings.sslEnabled.isDefined) json = json + ("sslEnabled" -> JsBoolean(settings.sslEnabled.get))
    if (settings.sslProtocols.isDefined && settings.sslProtocols.get.nonEmpty) json = json + ("sslProtocols" -> jsStringArray(settings.sslProtocols.get))
    if (settings.startTlsEnabled.isDefined) json = json + ("startTlsEnabled" -> JsBoolean(settings.startTlsEnabled.get))
    if (settings.maximumAttachments.isDefined) json = json + ("maxAttachmentCount" -> JsNumber(settings.maximumAttachments.get))
    if (settings.maximumAttachmentSize.isDefined) json = json + ("maxAttachmentSize" -> JsNumber(settings.maximumAttachmentSize.get))
    if (settings.allowedAttachmentTypes.isDefined && settings.allowedAttachmentTypes.get.nonEmpty) json = json + ("allowedAttachmentTypes" -> jsStringArray(settings.allowedAttachmentTypes.get))
    if (settings.testInteractionReminder.isDefined) json = json + ("testInteractionReminder" -> JsNumber(settings.testInteractionReminder.get))
    if (settings.contactFormEnabled.isDefined) json = json + ("contactFormEnabled" -> JsBoolean(settings.contactFormEnabled.get))
    if (settings.contactFormCopyDefaultMailbox.isDefined) json = json + ("contactFormCopyDefaultMailbox" -> JsBoolean(settings.contactFormCopyDefaultMailbox.get))
    json
  }

  def parseJsEmailSettings(jsonString: String): EmailSettings = {
    val json = Json.parse(jsonString)
    EmailSettings(
      enabled = (json \ "enabled").as[Boolean],
      from = (json \ "from").asOpt[String],
      to = (json \ "to").asOpt[JsArray].map(_.value.map(_.as[String]).toArray),
      smtpHost = (json \ "host").asOpt[String],
      smtpPort = (json \ "port").asOpt[Int],
      authEnabled = (json \ "authenticate").asOpt[Boolean],
      authUsername = (json \ "username").asOpt[String],
      authPassword = (json \ "password").asOpt[String],
      sslEnabled = (json \ "sslEnabled").asOpt[Boolean],
      startTlsEnabled = (json \ "startTlsEnabled").asOpt[Boolean],
      sslProtocols = (json \ "sslProtocols").asOpt[JsArray].map(_.value.map(_.as[String]).toArray),
      maximumAttachments = (json \ "maxAttachmentCount").asOpt[Int],
      maximumAttachmentSize = (json \ "maxAttachmentSize").asOpt[Int],
      allowedAttachmentTypes = (json \ "allowedAttachmentTypes").asOpt[JsArray].map(_.value.map(_.as[String]).toSet),
      testInteractionReminder = (json \ "testInteractionReminder").asOpt[Int],
      contactFormEnabled = (json \ "contactFormEnabled").asOpt[Boolean],
      contactFormCopyDefaultMailbox = (json \ "contactFormCopyDefaultMailbox").asOpt[Boolean]
    )
  }

  def jsRestApiLimits(settings: RestApiLimits, withDescriptions: Boolean): JsObject = {
    Json.obj(
      "enabled" -> JsBoolean(settings.enabled),
      "enableBulkTestExecution" -> JsBoolean(settings.enableBulkTestExecution),
      "globalLimit" -> JsNumber(settings.globalLimit),
      "defaultEndpointLimit" -> JsNumber(settings.defaultEndpointLimit),
      "endpointLimits" -> jsRestApiEndpointLimits(settings.endpointLimits, withDescriptions)
    )
  }

  def jsRestApiEndpointLimits(settings: Iterable[RestApiEndpointLimit], withDescriptions: Boolean): JsArray = {
    JsArray(settings.map(x => jsRestApiEndpointLimit(x, withDescriptions)).toSeq)
  }

  def jsRestApiEndpointLimit(setting: RestApiEndpointLimit, withDescriptions: Boolean): JsObject = {
    var json = Json.obj(
      "path" -> JsString(setting.path),
      "method" -> JsString(setting.method),
      "limit" -> JsNumber(setting.limit)
    )
    if (withDescriptions && setting.description.isDefined) {
      json = json + ("description" -> JsString(setting.description.get))
    }
    json
  }

  def parseJsRestApiLimits(jsonString: String, withDescriptions: Boolean): RestApiLimits = {
    val json = Json.parse(jsonString)
    val defaults = RestApiLimits.defaultSettings()
    RestApiLimits(
      enabled = (json \ "enabled").asOpt[Boolean].getOrElse(false),
      enableBulkTestExecution = (json \ "enableBulkTestExecution").asOpt[Boolean].getOrElse(true),
      globalLimit = (json \ "globalLimit").asOpt[Int].getOrElse(defaults.globalLimit),
      defaultEndpointLimit = (json \ "defaultEndpointLimit").asOpt[Int].getOrElse(defaults.defaultEndpointLimit),
      endpointLimits = (json \ "endpointLimits").asOpt[JsArray].map(_.value.map(x => parseJsRestApiEndpointLimit(x, withDescriptions))).map(_.toList).getOrElse(List.empty),
    )
  }

  def parseJsRestApiEndpointLimit(json: JsValue, withDescriptions: Boolean): RestApiEndpointLimit = {
    RestApiEndpointLimit(
      path = (json \ "path").as[String],
      method = (json \ "method").as[String],
      limit = (json \ "limit").as[Int],
      description = if (withDescriptions) (json \ "description").asOpt[String] else None
    )
  }

  def validatorForAnyContent(): Reads[AnyContent] = {
    (js: JsValue) => {
      val content = new AnyContent()
      val obj = js.asInstanceOf[JsObject]
      val definedKeys = new mutable.HashSet[String]()
      definedKeys.addAll(obj.keys)
      content.setName(parseOptionalStringField(obj, "name", definedKeys).orNull)
      content.setType(parseOptionalStringField(obj, "type", definedKeys).orNull)
      content.setValue(parseOptionalStringField(obj, "value", definedKeys).orNull)
      content.setEncoding(parseOptionalStringField(obj, "encoding", definedKeys).orNull)
      content.setMimeType(parseOptionalStringField(obj, "mimeType", definedKeys).orNull)
      val embeddingMethod = parseOptionalStringField(obj, "embeddingMethod", definedKeys)
      if (embeddingMethod.nonEmpty) {
        content.setEmbeddingMethod(ValueEmbeddingEnumeration.fromValue(embeddingMethod.get))
      }
      parseOptionalArrayField(obj, "item", validatorForAnyContent(), definedKeys).foreach { item =>
        content.getItem.add(item)
      }
      ensureNoExtraFields(definedKeys.toSet)
      JsSuccess(content)
    }
  }

  private def ensureNoExtraFields(extraFields: Set[String]): Unit = {
    if (extraFields.nonEmpty) {
      throw JsonValidationException("Unexpected fields found: ["+extraFields.mkString(",")+"]")
    }
  }

  def validatorForProcessRequest(forGitbRestApi: Boolean): Reads[ProcessRequest] = {
    (js: JsValue) => {
      val processRequest = new ProcessRequest()
      val obj = js.asInstanceOf[JsObject]
      val definedKeys = new mutable.HashSet[String]()
      definedKeys.addAll(obj.keys)
      processRequest.setOperation(parseOptionalStringField(obj, "operation", definedKeys).orNull)
      parseOptionalArrayField(obj, (if (forGitbRestApi) "input" else "inputs"), validatorForAnyContent(), definedKeys).foreach { item =>
        processRequest.getInput.add(item)
      }
      ensureNoExtraFields(definedKeys.toSet)
      JsSuccess(processRequest)
    }
  }

  private def parseOptionalStringField(obj: JsObject, fieldName: String, remainingKeys: mutable.HashSet[String]): Option[String] = {
    if (obj.keys.contains(fieldName)) {
      remainingKeys.remove(fieldName)
      val field = obj(fieldName)
      field match {
        case string: JsString => Some(string.value)
        case _ => throw JsonValidationException("Field [" + fieldName + "] must be defined as a string.")
      }
    } else {
      None
    }
  }

  private def parseOptionalArrayField[A](obj: JsObject, fieldName: String, reader: Reads[A], remainingKeys: mutable.HashSet[String]): List[A] = {
    if (obj.keys.contains(fieldName)) {
      remainingKeys.remove(fieldName)
      val field = obj(fieldName)
      field match {
        case array: JsArray =>
          val items = new ListBuffer[A]()
          array.value.toList.foreach { item =>
            items += reader.reads(item).get
          }
          items.toList
        case _ => throw JsonValidationException("Field [" + fieldName + "] must be defined as an array.")
      }
    } else {
      List()
    }
  }

  def constructErrorMessage(errorCode: Any, errorDesc: String, errorIdentifier: Option[String], errorHint: Option[String] = None, message: Option[I18nMessage] = None): JsObject = {
    val code = errorCode match {
      case _: Int => "" + errorCode
      case _: String => errorCode.asInstanceOf[String]
      case _ => ""
    }
    var errorDescToUse = errorDesc
    if (!StringUtils.isBlank(errorDescToUse)) {
      errorDescToUse = Strings.CI.appendIfMissing(errorDescToUse, ".")
    }
    var obj = Json.obj(
      "error_code" -> code,
      "error_description" -> errorDescToUse
    )
    if (errorIdentifier.exists(!_.isBlank)) {
      obj = obj.+("error_id" -> JsString(errorIdentifier.get))
    }
    if (errorHint.exists(!_.isBlank)) {
      obj = obj.+("error_hint" -> JsString(errorHint.get))
    }
    // The key (and parameters) of the message for clients that translate it (the English text is always provided).
    if (message.isDefined) {
      obj = obj.+("error_key" -> JsString(message.get.key))
      if (message.get.params.nonEmpty) {
        obj = obj.+("error_params" -> JsObject(message.get.params.map(entry => entry._1 -> JsString(String.valueOf(entry._2)))))
      }
    }
    obj
  }

  def parseJsTestEngineHealthCheckResponse(json: String): TestEngineHealthCheckResponse = {
    val value = Json.parse(json)
    TestEngineHealthCheckResponse(
      parseJsTestEngineHealthCheckResponseItem((value \ "items").as[JsArray]),
      (value \ "repositoryUrl").as[String],
      (value \ "hmacHash").as[String]
    )
  }

  private def parseJsTestEngineHealthCheckResponseItem(jsonArray: JsArray): List[TestEngineHealthCheckResponseItem] = {
    jsonArray.value.map { value =>
      TestEngineHealthCheckResponseItem(
        (value \ "name").as[String],
        (value \ "status").as[Boolean],
        (value \ "message").asOpt[String].flatMap(Option(_))
      )
    }.toList
  }

  def jsDomainsForAutomationApi(domains: Iterable[Domain], translations: EntityTranslations[String] = Map.empty): JsArray = {
    var json = Json.arr()
    domains.foreach { domain =>
      json = json.append(jsDomainForAutomationApi(domain, translations.getOrElse(domain.id.toString, Map.empty)))
    }
    json
  }

  def jsDomainForAutomationApi(domain: Domain, translations: FieldTranslations = Map.empty): JsObject = {
    var json = Json.obj(
      "apiKey" -> domain.apiKey,
      "shortName" -> domain.shortname,
      "fullName" -> domain.fullname
    )
    if (translations.nonEmpty) {
      json = json + ("translations" -> jsDataTranslations(translations))
    }
    if (domain.description.isDefined) {
      json = json + ("description" -> JsString(domain.description.get))
    }
    if (domain.reportMetadata.isDefined) {
      json = json + ("reportMetadata" -> JsString(domain.reportMetadata.get))
    }
    json
  }

  def jsSpecificationGroupsForAutomationApi(groups: Iterable[SpecificationGroups], translations: EntityTranslations[String] = Map.empty): JsArray = {
    var json = Json.arr()
    groups.foreach { group =>
      json = json.append(jsSpecificationGroupForAutomationApi(group, translations.getOrElse(group.id.toString, Map.empty)))
    }
    json
  }

  def jsSpecificationGroupForAutomationApi(group: SpecificationGroups, translations: FieldTranslations = Map.empty): JsObject = {
    var json = Json.obj(
      "apiKey" -> group.apiKey,
      "shortName" -> group.shortname,
      "fullName" -> group.fullname,
      "displayOrder" -> group.displayOrder,
    )
    if (translations.nonEmpty) {
      json = json + ("translations" -> jsDataTranslations(translations))
    }
    if (group.description.isDefined) {
      json = json + ("description" -> JsString(group.description.get))
    }
    if (group.reportMetadata.isDefined) {
      json = json + ("reportMetadata" -> JsString(group.reportMetadata.get))
    }
    json
  }

  def jsSpecificationsForAutomationApi(specifications: Iterable[Specifications], translations: EntityTranslations[String] = Map.empty): JsArray = {
    var json = Json.arr()
    specifications.foreach { specification =>
      json = json.append(jsSpecificationForAutomationApi(specification, translations.getOrElse(specification.id.toString, Map.empty)))
    }
    json
  }

  def jsSpecificationForAutomationApi(specification: Specifications, translations: FieldTranslations = Map.empty): JsObject = {
    var json = Json.obj(
      "apiKey" -> specification.apiKey,
      "shortName" -> specification.shortname,
      "fullName" -> specification.fullname,
      "hidden" -> specification.hidden,
      "archived" -> specification.archived,
      "displayOrder" -> specification.displayOrder
    )
    // The documentation is not supported via the automation API.
    val supportedTranslations = translations.view.filterKeys(_ != DataTranslationManager.FieldDocumentation).toMap
    if (supportedTranslations.nonEmpty) {
      json = json + ("translations" -> jsDataTranslations(supportedTranslations))
    }
    if (specification.description.isDefined) {
      json = json + ("description" -> JsString(specification.description.get))
    }
    if (specification.reportMetadata.isDefined) {
      json = json + ("reportMetadata" -> JsString(specification.reportMetadata.get))
    }
    json
  }

  def jsActorsForAutomationApi(actors: Iterable[Actors], translations: EntityTranslations[String] = Map.empty): JsArray = {
    var json = Json.arr()
    actors.foreach { actor =>
      json = json.append(jsActorForAutomationApi(actor, translations.getOrElse(actor.id.toString, Map.empty)))
    }
    json
  }

  def jsActorForAutomationApi(actor: Actors, translations: FieldTranslations = Map.empty): JsObject = {
    var json = Json.obj(
      "apiKey" -> actor.apiKey,
      "identifier" -> actor.actorId,
      "name" -> actor.name,
      "hidden" -> actor.hidden,
      // The actor's own setting (as the one of its specification is reported on the specification).
      "archived" -> actor.actorArchived,
      "displayOrder" -> actor.displayOrder
    )
    val supportedTranslations = translations.view.filterKeys(!ActorAutomationApiExcludedTranslationFields.contains(_)).toMap
    if (supportedTranslations.nonEmpty) {
      json = json + ("translations" -> jsDataTranslations(supportedTranslations))
    }
    if (actor.default.isDefined) {
      json = json + ("default" -> JsBoolean(actor.default.get))
    }
    if (actor.description.isDefined) {
      json = json + ("description" -> JsString(actor.description.get))
    }
    if (actor.reportMetadata.isDefined) {
      json = json + ("reportMetadata" -> JsString(actor.reportMetadata.get))
    }
    json
  }

  def jsOrganisationsForAutomationApi(organisations: Iterable[Organizations]): JsArray = {
    var json = Json.arr()
    organisations.foreach { organisation =>
      json = json.append(jsOrganisationForAutomationApi(organisation))
    }
    json
  }

  def jsOrganisationForAutomationApi(organisation: Organizations): JsObject = {
    Json.obj(
      "apiKey" -> organisation.apiKey,
      "shortName" -> organisation.shortname,
      "fullName" -> organisation.shortname
    )
  }

  def jsSystemsForAutomationApi(systems: Iterable[Systems]): JsArray = {
    var json = Json.arr()
    systems.foreach { system =>
      json = json.append(jsSystemForAutomationApi(system))
    }
    json
  }

  def jsSystemForAutomationApi(system: Systems): JsObject = {
    var json = Json.obj(
      "apiKey" -> system.apiKey,
      "shortName" -> system.shortname,
      "fullName" -> system.fullname
    )
    if (system.description.isDefined) {
      json = json + ("description" -> JsString(system.description.get))
    }
    if (system.version.isDefined) {
      json = json + ("version" -> JsString(system.version.get))
    }
    json
  }

  def jsStatementsForAutomationApi(statements: Iterable[ConformanceStatementKeys]): JsArray = {
    var json = Json.arr()
    statements.foreach { statement =>
      json = json.append(jsStatementForAutomationApi(statement))
    }
    json
  }

  def jsStatementForAutomationApi(statement: ConformanceStatementKeys): JsObject = {
    Json.obj(
      "system" -> statement.systemKey,
      "actor" -> statement.actorKey
    )
  }

  def jsTestServicesForAutomationApi(services: Iterable[TestServiceWithParameterAndDomainKey]): JsArray = {
    var json = Json.arr()
    services.foreach { service =>
      json = json.append(jsTestServiceForAutomationApi(service))
    }
    json
  }

  def jsTestServiceForAutomationApi(service: TestServiceWithParameterAndDomainKey): JsObject = {
    var json = Json.obj(
      "key" -> service.service.parameter.name,
      "domain" -> service.domainKey,
      "address" -> service.service.parameter.value.get,
      "serviceType" -> Enums.toTestServiceTypeForApi(TestServiceType.apply(service.service.service.serviceType)),
      "apiType" -> Enums.toTestServiceApiTypeForApi(TestServiceApiType.apply(service.service.service.apiType))
    )
    if (service.service.parameter.desc.isDefined) {
      json = json + ("description" -> JsString(service.service.parameter.desc.get))
    }
    if (service.service.service.identifier.isDefined) {
      json = json + ("identifier" -> JsString(service.service.service.identifier.get))
    }
    if (service.service.service.version.isDefined) {
      json = json + ("version" -> JsString(service.service.service.version.get))
    }
    if (Configurations.TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED) {
      json = json + ("apiKey" -> JsString(service.service.service.apiKey))
    }
    json
  }

  def jsTestSuiteMinimalInformations(values: Iterable[TestSuiteMinimalInformation]): JsArray = {
    JsArray(values.map(jsTestSuiteMinimalInformation(_)).toSeq)
  }

  def jsTestSuiteMinimalInformation(value: TestSuiteMinimalInformation): JsObject = {
    Json.obj(
      "id" -> value.id,
      "sname" -> value.shortName
    )
  }

  def jsTestCaseTagsForFiltering(tags: Seq[models.statement.TestCaseTagInfo], untagged: Boolean): JsObject = {
    Json.obj(
      "tags" -> JsArray(tags.map { tag =>
        Json.obj(
          "key" -> tag.key,
          "name" -> tag.name,
          "foreground" -> tag.foreground,
          "background" -> tag.background
        )
      }),
      "untagged" -> untagged
    )
  }

  def jsTestResultMinimal(value: TestResultMinimal): JsObject = {
    var json = Json.obj(
      "sessionId" -> value.sessionId,
      "result" -> value.result
    )
    if (value.outputMessage.isDefined) json = json + ("outputMessage" -> JsString(value.outputMessage.get))
    json
  }

  def jsTestResultComments(value: TestResultComments): JsObject = {
    var json = Json.obj(
      "sessionId" -> value.sessionId,
      "userCommentAllowed" -> value.userCommentAllowed
    )
    if (value.userComment.isDefined) json = json + ("userComment" -> JsString(value.userComment.get))
    if (value.userCommentTime.isDefined) {
      json = json + ("userCommentTime" -> JsString(TimeUtil.serializeTimestamp(value.userCommentTime.get)))
      json = json + ("userCommentTimeMillis" -> JsNumber(value.userCommentTime.get.getTime))
    }
    if (value.adminComment.isDefined) json = json + ("adminComment" -> JsString(value.adminComment.get))
    if (value.adminCommentTime.isDefined) {
      json = json + ("adminCommentTime" -> JsString(TimeUtil.serializeTimestamp(value.adminCommentTime.get)))
      json = json + ("adminCommentTimeMillis" -> JsNumber(value.adminCommentTime.get.getTime))
    }
    if (value.resultForced.isDefined) json = json + ("resultForced" -> JsString(value.resultForced.get))
    if (value.resultOriginal.isDefined) json = json + ("resultOriginal" -> JsString(value.resultOriginal.get))
    if (value.outputMessageForced.isDefined) json = json + ("outputMessageForced" -> JsString(value.outputMessageForced.get))
    if (value.outputMessageOriginal.isDefined) json = json + ("outputMessageOriginal" -> JsString(value.outputMessageOriginal.get))
    json
  }

  def parseJsSoftwareVersionInfo(json: JsValue): SoftwareVersionInfo = {
    SoftwareVersionInfo(
      latest = parseJsReleaseInfo((json \ "latest").toOption.getOrElse {
        throw new IllegalArgumentException("The software version information is invalid (missing 'latest' field)")
      }),
      reports = (json \ "reports").asOpt[JsArray].map(parseJsReleaseMessagesList)
    )
  }

  private def parseJsReleaseInfo(json: JsValue): ReleaseInfo = {
    ReleaseInfo(
      (json \ "releaseNumber").as[String],
      (json \ "releaseDate").as[Instant],
      (json \ "releaseNotes").asOpt[String]
    )
  }

  private def parseJsReleaseMessagesList(json: JsArray): List[ReleaseMessages] = {
    json.value.map { item =>
      parseJsReleaseMessages(item)
    }.toList
  }

  private def parseJsReleaseMessages(json: JsValue): ReleaseMessages = {
    ReleaseMessages(
      release = parseJsReleaseInfo((json \ "release").get),
      messages = (json \ "messages").asOpt[JsArray].map(parseJsReleaseMessageList).getOrElse(List())
    )
  }

  private def parseJsReleaseMessageList(json: JsArray): List[ReleaseMessage] = {
    json.value.map { item =>
      parseJsReleaseMessage(item)
    }.toList
  }

  def jsTranslationLanguageOverviews(overviews: Iterable[TranslationLanguageOverview]): JsArray = {
    var json = Json.arr()
    overviews.foreach { overview =>
      json = json.append(jsTranslationLanguageOverview(overview))
    }
    json
  }

  def jsTranslationLanguageOverview(overview: TranslationLanguageOverview): JsObject = {
    Json.obj(
      "language" -> overview.language,
      "builtIn" -> overview.builtIn,
      "hasOverride" -> overview.hasOverride,
      "updatedAt" -> overview.updatedAt.map(_.getTime),
      "overridden" -> overview.overridden,
      "changed" -> overview.changed,
      "orphans" -> overview.orphans,
      "invalid" -> overview.invalid,
      "missing" -> overview.missing,
      "names" -> overview.names
    )
  }

  def jsTranslationReportRows(rows: Iterable[TranslationReportRow]): JsArray = {
    var json = Json.arr()
    rows.foreach { row =>
      json = json.append(Json.obj(
        "key" -> row.key,
        "status" -> row.status,
        "builtInValue" -> row.builtInValue,
        "overrideValue" -> row.overrideValue,
        "effectiveValue" -> row.effectiveValue,
        "issues" -> row.issues
      ))
    }
    json
  }

  /**
   * Texts in several languages as provided in a JSON object (language to text).
   */
  def parseJsTexts(json: String): Map[String, String] = {
    Json.parse(json).as[JsObject].fields.map(field => field._1 -> field._2.as[String]).toMap
  }

  /**
   * The translations of the fields of an entity (field to language to text).
   */
  def jsDataTranslations(translations: FieldTranslations): JsObject = {
    JsObject(translations.toList.sortBy(_._1).map(field => field._1 -> JsObject(field._2.toList.sortBy(_._1).map(entry => entry._1 -> JsString(entry._2)))))
  }

  def parseJsDataTranslations(json: String): FieldTranslations = {
    Json.parse(json).as[JsObject].fields.map(field => field._1 -> field._2.as[JsObject].fields.map(entry => entry._1 -> entry._2.as[String]).toMap).toMap
  }

  def jsTranslationValidationResult(result: TranslationValidationResult, applied: Boolean, overview: Option[TranslationLanguageOverview] = None): JsObject = {
    Json.obj(
      "applied" -> applied,
      "overview" -> overview.map(jsTranslationLanguageOverview),
      "accepted" -> result.accepted.size,
      "blocking" -> result.hasBlockingIssues,
      "issues" -> JsArray(result.issues.map { issue =>
        Json.obj(
          "kind" -> issue.kind,
          "blocking" -> issue.blocking,
          "key" -> issue.key,
          "line" -> issue.line,
          "code" -> issue.code,
          "params" -> issue.params
        )
      })
    )
  }

  private def parseJsReleaseMessage(json: JsValue): ReleaseMessage = {
    ReleaseMessage(
      message = (json \ "message").as[String],
      moreInformation = (json \ "moreInformation").asOpt[String],
      messageSeverity = (json \ "severity").asOpt[String].map(ReleaseMessageSeverity.parse),
      messageType = (json \ "type").asOpt[String].map(ReleaseMessageType.parse)
    )
  }

}
