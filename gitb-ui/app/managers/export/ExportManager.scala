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

package managers.export

import com.gitb.xml
import com.gitb.xml.export.{TriggerDataType, TriggerEventType, TriggerServiceType, _}
import managers._
import managers.translations.Translations.{EntityTranslations, FieldTranslations}
import managers.translations.{AllowedValueTranslations, TagTranslations}
import models.Enums.{SelfRegistrationRestriction, _}
import models.{TestCases, Actors => _, Endpoints => _, Systems => _, _}
import org.apache.commons.io.FilenameUtils
import org.slf4j.{Logger, LoggerFactory}
import persistence.db._
import play.api.db.slick.DatabaseConfigProvider
import utils.{JsonUtil, MimeUtil, RepositoryUtils}

import java.io.File
import java.math.BigInteger
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.jdk.CollectionConverters._

@Singleton
class ExportManager @Inject() (repositoryUtils: RepositoryUtils,
                               systemConfigurationManager: SystemConfigurationManager,
                               domainManager: DomainManager,
                               domainParameterManager: DomainParameterManager,
                               communityResourceManager: CommunityResourceManager,
                               triggerManager: TriggerManager,
                               testFlagManager: TestFlagManager,
                               communityManager: CommunityManager,
                               testSuiteManager: TestSuiteManager,
                               customContentManager: CustomContentManager,
                               specificationManager: SpecificationManager,
                               reportManager: ReportManager,
                               userPreferenceManager: UserPreferenceManager,
                               dataTranslationManager: DataTranslationManager,
                               dbConfigProvider: DatabaseConfigProvider)
                              (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  private final val logger: Logger = LoggerFactory.getLogger(classOf[ExportManager])
  private final val DEFAULT_CONTENT_TYPE = "application/octet-stream"

  import dbConfig.profile.api._

  /**
   * Load the translations of entities: entity type to entity ID to field to language to text.
   */
  private def loadTranslations(idsByType: Map[String, Iterable[Long]]): Future[Map[String, EntityTranslations[String]]] = {
    Future.sequence(idsByType.toList.map { case (entityType, ids) =>
      dataTranslationManager.getAllOfForExport(entityType, ids.map(_.toString).toSet).map(entityType -> _)
    }).map(_.toMap)
  }

  /**
   * The translations of an entity as recorded.
   */
  private def translationsOf(translations: Map[String, EntityTranslations[String]], entityType: String, entityId: Long): FieldTranslations = {
    translations.get(entityType).flatMap(_.get(entityId.toString)).getOrElse(Map.empty)
  }

  /**
   * The translations of a property definition, with the labels of the allowed values in their readable form.
   */
  private def propertyTranslationsOf(translations: Map[String, EntityTranslations[String]], entityType: String, entityId: Long, allowedValues: Option[String]): FieldTranslations = {
    AllowedValueTranslations.toEditable(translationsOf(translations, entityType, entityId), AllowedValueTranslations.parseAllowedValues(allowedValues).map(_.key))
  }

  /**
   * The translations of a test case, with the tag names and descriptions in their readable form.
   */
  private def testCaseTranslationsOf(translations: Map[String, EntityTranslations[String]], testCase: models.TestCases): FieldTranslations = {
    TagTranslations.toEditable(translationsOf(translations, DataTranslationManager.EntityTestCase, testCase.id), TagTranslations.parseTags(testCase.tags))
  }

  /**
   * The translations of the entities of the exported domain data.
   */
  private def loadDomainTranslations(data: DomainExportData): Future[Map[String, EntityTranslations[String]]] = {
    val testSuiteIds = data.sharedTestSuites.toList.flatten.map(_.id) ++ data.specificationTestSuiteMap.toList.flatMap(_.values.flatten.map(_.id))
    loadTranslations(Map(
      DataTranslationManager.EntityDomain -> data.domain.map(_.id).toList,
      DataTranslationManager.EntitySpecificationGroup -> data.specificationGroups.toList.flatten.map(_.id),
      DataTranslationManager.EntitySpecification -> data.specifications.toList.flatten.map(_.id),
      DataTranslationManager.EntityActor -> data.specificationActorMap.toList.flatMap(_.values.flatten.map(_.id)),
      DataTranslationManager.EntityEndpointParameter -> data.endpointParameterMap.toList.flatMap(_.values.flatten.map(_.id)),
      DataTranslationManager.EntityTestSuite -> testSuiteIds.distinct,
      DataTranslationManager.EntityTestCase -> data.testSuiteTestCaseMap.toList.flatMap(_.values.flatten.map(_.id)),
      DataTranslationManager.EntityTestCaseGroup -> data.testSuiteTestCaseGroupMap.toList.flatMap(_.values.flatten.map(_.id))
    ))
  }

  private def encryptText(value: Option[String], isAlreadyEncrypted: Boolean, encryptionKey: Option[String]): String = {
    if (value.isDefined) {
      if (encryptionKey.isEmpty) {
        throw new IllegalArgumentException("No encryption key was provided to encrypt sensitive properties")
      }
      var valueToProcess = value.get
      if (isAlreadyEncrypted) {
        valueToProcess = MimeUtil.decryptString(valueToProcess)
      }
      MimeUtil.encryptString(valueToProcess, encryptionKey.get.toCharArray)
    } else {
      null
    }
  }

  private def encryptText(value: Option[String], encryptionKey: Option[String]): String = {
    encryptText(value, isAlreadyEncrypted = false, encryptionKey)
  }

  private def toExportedTestServiceType(modelType: models.Enums.TestServiceType.TestServiceType): com.gitb.xml.export.TestServiceType = {
    modelType match {
      case models.Enums.TestServiceType.ProcessingService => com.gitb.xml.export.TestServiceType.PROCESSING
      case models.Enums.TestServiceType.ValidationService => com.gitb.xml.export.TestServiceType.VALIDATION
      case models.Enums.TestServiceType.MessagingService => com.gitb.xml.export.TestServiceType.MESSAGING
      case _ => throw new IllegalArgumentException("Unknown test service type %s".formatted(modelType.id))
    }
  }

  private def toExportedTestServiceApiType(modelType: models.Enums.TestServiceApiType.TestServiceApiType): com.gitb.xml.export.TestServiceApiType = {
    modelType match {
      case models.Enums.TestServiceApiType.SoapApi => com.gitb.xml.export.TestServiceApiType.SOAP
      case models.Enums.TestServiceApiType.RestApi => com.gitb.xml.export.TestServiceApiType.REST
      case _ => throw new IllegalArgumentException("Unknown test service API type %s".formatted(modelType.id))
    }
  }

  private def toExportedTestServiceAuthTokenPasswordType(modelType: models.Enums.TestServiceAuthTokenPasswordType.TestServiceAuthTokenPasswordType): com.gitb.xml.export.TestServiceAuthTokenPasswordType = {
    modelType match {
      case models.Enums.TestServiceAuthTokenPasswordType.Digest => com.gitb.xml.export.TestServiceAuthTokenPasswordType.DIGEST
      case models.Enums.TestServiceAuthTokenPasswordType.Text => com.gitb.xml.export.TestServiceAuthTokenPasswordType.TEXT
      case _ => throw new IllegalArgumentException("Unknown test service auth token password type %s".formatted(modelType.id))
    }
  }

  private def propertyTypeForExport(modelType: String): PropertyType = {
    if (PropertyKind.BINARY.equals(modelType)) {
      PropertyType.BINARY
    } else if ("HIDDEN".equals(modelType) || PropertyKind.SECRET.equals(modelType)) {
      PropertyType.SECRET
    } else if (PropertyKind.SIMPLE.equals(modelType)) {
      PropertyType.SIMPLE
    } else if (PropertyKind.MULTILINE_TEXT.equals(modelType)) {
      PropertyType.MULTILINE_TEXT
    } else if (PropertyKind.CODE.equals(modelType)) {
      PropertyType.CODE
    } else if (PropertyKind.RICH_TEXT.equals(modelType)) {
      PropertyType.RICH_TEXT
    } else if (PropertyKind.RADIO_BUTTON.equals(modelType)) {
      PropertyType.RADIO_BUTTON
    } else if (PropertyKind.CHECKBOX.equals(modelType)) {
      PropertyType.CHECKBOX
    } else {
      throw new IllegalStateException("Unknown property type ["+modelType+"]")
    }
  }

  /**
   * Export a domain.
   *
   * @param files The archive's files, to which the exported files (e.g. test suites) are written.
   */
  def exportDomain(domainId: Long, exportSettings: ExportSettings, files: ExportArchiveFiles): Future[com.gitb.xml.export.Export] = {
    exportDomainInternal(domainId, None, exportSettings, files).map { data =>
      val exportData = new Export
      exportData.setDomains(new Domains)
      exportData.getDomains.getDomain.add(data.exportedDomain.get)
      exportData
    }
  }

  private[export] def loadSharedTestSuites(domainId: Long): Future[Seq[models.TestSuites]] = {
    DB.run(PersistenceSchema.testSuites
      .filter(_.domain === domainId)
      .filter(_.shared)
      .result
    )
  }

  private[export] def loadThemes(): Future[Seq[models.theme.Theme]] = {
    DB.run(
      PersistenceSchema.themes
        .filter(_.custom === true)
        .result
    )
  }

  private[export] def loadSpecificationTestSuiteMap(domainId: Long): Future[Map[Long, List[models.TestSuites]]] = {
    DB.run(
      PersistenceSchema.testSuites
        .join(PersistenceSchema.specificationHasTestSuites).on(_.id === _.testSuiteId)
        .filter(_._1.domain === domainId)
        .map(x => (x._2.specId, x._1)) // Spec ID, TestSuite
        .result
    ).map { results =>
      val specificationTestSuiteMap = mutable.Map[Long, ListBuffer[models.TestSuites]]()
      results.foreach { x =>
        var testSuites = specificationTestSuiteMap.get(x._1)
        if (testSuites.isEmpty) {
          testSuites = Some(new ListBuffer[models.TestSuites])
          specificationTestSuiteMap += (x._1 -> testSuites.get)
        }
        testSuites.get += x._2
      }
      specificationTestSuiteMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadEndpointParameterMap(domainId: Long): Future[Map[Long, List[models.Parameters]]] = {
    DB.run(
      PersistenceSchema.parameters
        .join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
        .join(PersistenceSchema.actors).on(_._2.actor === _.id)
        .filter(_._2.domain === domainId)
        .map(x => x._1._1)
        .sortBy(x=> (x.endpoint.asc, x.displayOrder.asc, x.testKey.asc))
        .result
    ).map { results =>
      val endpointParameterMap = mutable.Map[Long, ListBuffer[models.Parameters]]()
      results.foreach { x =>
        var parameters = endpointParameterMap.get(x.endpoint)
        if (parameters.isEmpty) {
          parameters = Some(new ListBuffer[models.Parameters])
          endpointParameterMap += (x.endpoint -> parameters.get)
        }
        parameters.get += x
      }
      endpointParameterMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadActorEndpointMap(domainId: Long): Future[Map[Long, List[models.Endpoints]]] = {
    DB.run(
      PersistenceSchema.endpoints
        .join(PersistenceSchema.actors).on(_.actor === _.id)
        .filter(_._2.domain === domainId)
        .map(x => x._1)
        .result
    ).map { results =>
      val actorEndpointMap = mutable.Map[Long, ListBuffer[models.Endpoints]]()
      results.foreach { x =>
        var endpoints = actorEndpointMap.get(x.actor)
        if (endpoints.isEmpty) {
          endpoints = Some(new ListBuffer[models.Endpoints]())
          actorEndpointMap += (x.actor -> endpoints.get)
        }
        endpoints.get += x
      }
      actorEndpointMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadOrganisations(communityId: Long): Future[Seq[models.Organizations]] = {
    DB.run(PersistenceSchema.organizations.filter(_.community === communityId).filter(_.adminOrganization === false).result)
  }

  private[export] def loadCommunityAdministrators(communityId: Long): Future[Seq[models.Users]] = {
    DB.run(
      PersistenceSchema.users
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .filter(_._2.community === communityId)
        .filter(_._2.adminOrganization === true)
        .filter(_._1.role === UserRole.CommunityAdmin.id.toShort)
        .map(x => x._1)
        .result
    )
  }

  private[export] def loadSystemAdministrators(): Future[Seq[models.Users]] = {
    DB.run(PersistenceSchema.users
      .filter(_.role === UserRole.SystemAdmin.id.toShort)
      .result
    )
  }

  private[export] def loadOrganisationProperties(communityId: Long): Future[Seq[models.OrganisationParameters]] = {
    DB.run(PersistenceSchema.organisationParameters.filter(_.community === communityId).result)
  }

  private[export] def loadSystemProperties(communityId: Long): Future[Seq[models.SystemParameters]] = {
    DB.run(PersistenceSchema.systemParameters.filter(_.community === communityId).result)
  }

  private[export] def loadOrganisationUserMap(communityId: Long): Future[Map[Long, List[models.Users]]] ={
    DB.run(
      PersistenceSchema.users
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .filter(_._2.adminOrganization === false)
        .filter(_._2.community === communityId)
        .map(x => x._1)
        .result
    ).map { results =>
      val organisationUserMap: mutable.Map[Long, ListBuffer[models.Users]] = mutable.Map()
      results.foreach { x =>
        var users = organisationUserMap.get(x.organization)
        if (users.isEmpty) {
          users = Some(new ListBuffer[models.Users])
          organisationUserMap += (x.organization -> users.get)
        }
        users.get += x
      }
      organisationUserMap.view.mapValues(_.toList).toMap
    }
  }

  private [export] def loadOrganisationParameterValueMap(communityId: Long): Future[Map[Long, List[models.OrganisationParameterValues]]] = {
    DB.run(
      PersistenceSchema.organisationParameterValues
        .join(PersistenceSchema.organizations).on(_.organisation === _.id)
        .filter(_._2.adminOrganization === false)
        .filter(_._2.community === communityId)
        .map(x => x._1)
        .result
    ).map { results =>
      val organisationParameterValueMap: mutable.Map[Long, ListBuffer[models.OrganisationParameterValues]] = mutable.Map()
      results.foreach { x =>
        var organisationParameters = organisationParameterValueMap.get(x.organisation)
        if (organisationParameters.isEmpty) {
          organisationParameters = Some(new ListBuffer[OrganisationParameterValues])
          organisationParameterValueMap += (x.organisation -> organisationParameters.get)
        }
        organisationParameters.get += x
      }
      organisationParameterValueMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadOrganisationSystemMap(communityId:Long): Future[Map[Long, List[models.Systems]]] = {
    DB.run(
      PersistenceSchema.systems
        .join(PersistenceSchema.organizations).on(_.owner === _.id)
        .filter(_._2.adminOrganization === false)
        .filter(_._2.community === communityId)
        .map(x => x._1)
        .result
    ).map { results =>
      val organisationSystemMap: mutable.Map[Long, ListBuffer[models.Systems]] = mutable.Map()
      results.foreach { x =>
        var systems = organisationSystemMap.get(x.owner)
        if (systems.isEmpty) {
          systems = Some(new ListBuffer[models.Systems]())
          organisationSystemMap += (x.owner -> systems.get)
        }
        systems.get += x
      }
      organisationSystemMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadSystemStatementsMap(communityId: Long, domainId: Option[Long]): Future[Map[Long, List[(models.Specifications, models.Actors)]]] = {
    var query = PersistenceSchema.systemImplementsActors
      .join(PersistenceSchema.systems).on(_.systemId === _.id)
      .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
      .join(PersistenceSchema.actors).on(_._1._1.actorId === _.id)
      .join(PersistenceSchema.specificationHasActors).on(_._2.id === _.actorId)
      .join(PersistenceSchema.specifications).on(_._2.specId === _.id)
      .filter(_._1._1._1._2.adminOrganization === false)
      .filter(_._1._1._1._2.community === communityId)
    if (domainId.isDefined) {
      query = query.filter(_._2.domain === domainId.get)
    }
    DB.run(query
        .map(x => (x._1._1._1._1._2.id, x._2, x._1._1._2))
      .result
    ).map { results =>
      val systemStatementsMap: mutable.Map[Long, ListBuffer[(models.Specifications, models.Actors)]] = mutable.Map()
      results.foreach { x =>
        var statements = systemStatementsMap.get(x._1) // systemId
        if (statements.isEmpty) {
          statements = Some(new ListBuffer[(models.Specifications, models.Actors)])
          systemStatementsMap += (x._1 -> statements.get)
        }
        statements.get += ((x._2, x._3)) // (specification, actor)
      }
      systemStatementsMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadSystemConfigurationsMap(community: models.Communities): Future[Map[String, List[models.Configs]]] = {
    var query = PersistenceSchema.configs
      .join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
      .join(PersistenceSchema.actors).on(_._2.actor === _.id)
      .join(PersistenceSchema.systems).on(_._1._1.system === _.id)
      .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
      .filter(_._2.adminOrganization === false)
      .filter(_._2.community === community.id)
    if (community.domain.isDefined) {
      query = query.filter(_._1._1._2.domain === community.domain.get)
    }
    DB.run(query
      .map(x => (x._1._1._1._1, x._1._2.id, x._1._1._2.id, x._1._1._1._2.actor))
      .result
    ).map { results =>
      val systemConfigurationsMap: mutable.Map[String, ListBuffer[models.Configs]] = mutable.Map()
      results.foreach { x =>
        val key = s"${x._4}_${x._1.endpoint}_${x._2}_${x._1.parameter}" // [Actor ID]_[Endpoint ID]_[System ID]_[Endpoint parameter ID]
        var configs = systemConfigurationsMap.get(key)
        if (configs.isEmpty) {
          configs = Some(new ListBuffer[Configs])
          systemConfigurationsMap += (key -> configs.get)
        }
        configs.get += x._1
      }
      systemConfigurationsMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadSystemParameterValues(communityId:Long): Future[Map[Long, List[models.SystemParameterValues]]] = {
    DB.run(
      PersistenceSchema.systemParameterValues
        .join(PersistenceSchema.systems).on(_.system === _.id)
        .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
        .filter(_._2.adminOrganization === false)
        .filter(_._2.community === communityId)
        .map(x => x._1._1)
        .result
    ).map { results =>
      val systemParameterValueMap: mutable.Map[Long, ListBuffer[models.SystemParameterValues]] = mutable.Map()
      results.foreach { x =>
        var systemParameters = systemParameterValueMap.get(x.system)
        if (systemParameters.isEmpty) {
          systemParameters = Some(new ListBuffer[SystemParameterValues])
          systemParameterValueMap += (x.system -> systemParameters.get)
        }
        systemParameters.get += x
      }
      systemParameterValueMap.view.mapValues(_.toList).toMap
    }
  }

  private[export] def loadSpecificationActorMap(domainId: Long): Future[Map[Long, List[models.Actors]]] = {
    DB.run(
      PersistenceSchema.actors
        .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
        .filter(_._1.domain === domainId)
        .map(x => (x._1, x._2.specId))
        .result
    ).map { results =>
      val specificationActorMap = mutable.Map[Long, ListBuffer[models.Actors]]()
      results.foreach { result =>
        var actors = specificationActorMap.get(result._2)
        if (actors.isEmpty) {
          actors = Some(new ListBuffer[models.Actors]())
          specificationActorMap += (result._2 -> actors.get)
        }
        actors.get += result._1
      }
      specificationActorMap.view.mapValues(_.toList).toMap
    }
  }

  private def toId(uniqueNumber: Int): String = {
    "_" + uniqueNumber
  }

  private def exportDomainInternal(domainId: Long, exportData: Option[DomainExportData], exportSettings: ExportSettings, files: ExportArchiveFiles): Future[DomainExportInfo] = {
    for {
      data <- exportData.map(Future.successful).getOrElse(loadDomainExportData(domainId, exportSettings))
      result <- {
        val sequence = new IdGenerator
        val exportedActorMap: mutable.Map[Long, com.gitb.xml.export.Actor] = mutable.Map()
        val exportedEndpointParameterMap: mutable.Map[Long, com.gitb.xml.export.EndpointParameter] = mutable.Map()
        val exportedDomainParameterMap: mutable.Map[Long, com.gitb.xml.export.DomainParameter] = mutable.Map()
        val exportedSharedTestSuiteMap: mutable.Map[Long, com.gitb.xml.export.TestSuite] = mutable.Map()
        val exportedSpecificationMap: mutable.Map[Long, com.gitb.xml.export.Specification] = mutable.Map()
        val exportedSpecificationGroupMap: mutable.Map[Long, com.gitb.xml.export.SpecificationGroup] = mutable.Map()
        // Domain.
        val domain = data.domain.get
        val exportedDomain = new com.gitb.xml.export.Domain
        exportedDomain.setId(toId(sequence.next()))
        exportedDomain.setShortName(domain.shortname)
        exportedDomain.setFullName(domain.fullname)
        exportedDomain.setDescription(domain.description.orNull)
        exportedDomain.setReportMetadata(domain.reportMetadata.orNull)
        exportedDomain.setApiKey(domain.apiKey)
        exportedDomain.setTags(domain.tags.orNull)
        ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityDomain, domain.id)).foreach(exportedDomain.setDataTranslations)
        // Shared test suites.
        if (exportSettings.testSuites) {
          val testSuites = data.sharedTestSuites.get
          if (testSuites.nonEmpty) {
            val sharedTestSuites = new com.gitb.xml.export.TestSuites
            testSuites.foreach { testSuite =>
              val exportedTestSuite = toExportedTestSuite(sequence, testSuite, None, data.testSuiteTestCaseGroupMap.get.getOrElse(testSuite.id, List.empty), data.testSuiteTestCaseMap.get.getOrElse(testSuite.id, List.empty), data.translations, files)
              sharedTestSuites.getTestSuite.add(exportedTestSuite)
              exportedSharedTestSuiteMap += (testSuite.id -> exportedTestSuite)
            }
            exportedDomain.setSharedTestSuites(sharedTestSuites)
          }
        }
        // Specifications.
        if (exportSettings.specifications) {
          // Groups.
          val groups = data.specificationGroups.get
          if (groups.nonEmpty) {
            exportedDomain.setSpecificationGroups(new com.gitb.xml.export.SpecificationGroups)
            groups.foreach { group =>
              val exportedGroup = new com.gitb.xml.export.SpecificationGroup
              exportedGroup.setId(toId(sequence.next()))
              exportedGroup.setShortName(group.shortname)
              exportedGroup.setFullName(group.fullname)
              exportedGroup.setDescription(group.description.orNull)
              exportedGroup.setReportMetadata(group.reportMetadata.orNull)
              exportedGroup.setDisplayOrder(group.displayOrder)
              exportedGroup.setApiKey(group.apiKey)
              ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntitySpecificationGroup, group.id)).foreach(exportedGroup.setDataTranslations)
              exportedDomain.getSpecificationGroups.getGroup.add(exportedGroup)
              exportedSpecificationGroupMap += (group.id -> exportedGroup)
            }
          }
          // Specs.
          val specifications = data.specifications.get
          if (specifications.nonEmpty) {
            exportedDomain.setSpecifications(new com.gitb.xml.export.Specifications)
            specifications.foreach { specification =>
              val exportedSpecification = new com.gitb.xml.export.Specification
              exportedSpecification.setId(toId(sequence.next()))
              exportedSpecification.setShortName(specification.shortname)
              exportedSpecification.setFullName(specification.fullname)
              exportedSpecification.setDescription(specification.description.orNull)
              exportedSpecification.setReportMetadata(specification.reportMetadata.orNull)
              exportedSpecification.setDocumentation(data.specificationDocumentation.flatMap(_.get(specification.id)).orNull)
              exportedSpecification.setApiKey(specification.apiKey)
              exportedSpecification.setHidden(specification.hidden)
              exportedSpecification.setArchived(specification.archived)
              exportedSpecification.setDisplayOrder(specification.displayOrder)
              ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntitySpecification, specification.id)).foreach(exportedSpecification.setDataTranslations)
              if (specification.group.nonEmpty) {
                exportedSpecification.setGroup(exportedSpecificationGroupMap(specification.group.get))
              }
              val specificationBadgeFolder = () => files.folder(("specificationBadges", specification.id), ExportArchiveFiles.FOLDER_BADGES, specification.shortname)
              exportedSpecification.setBadges(badgesInfo(
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = false),
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = false),
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = false),
                files, specificationBadgeFolder
              ).orNull
              )
              exportedSpecification.setBadgesForReport(badgesInfo(
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = true),
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = true),
                repositoryUtils.getConformanceBadge(specification.id, None, None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = true),
                files, specificationBadgeFolder
              ).orNull
              )
              exportedSpecificationMap += (specification.id -> exportedSpecification)
              // Actors
              if (exportSettings.actors && data.specificationActorMap.get.contains(specification.id)) {
                exportedSpecification.setActors(new com.gitb.xml.export.Actors)
                data.specificationActorMap.get(specification.id).foreach { actor =>
                  val exportedActor = new com.gitb.xml.export.Actor
                  exportedActor.setId(toId(sequence.next()))
                  exportedActor.setSpecification(exportedSpecification)
                  exportedActor.setActorId(actor.actorId)
                  exportedActor.setName(actor.name)
                  exportedActor.setApiKey(actor.apiKey)
                  exportedActor.setDescription(actor.description.orNull)
                  exportedActor.setReportMetadata(actor.reportMetadata.orNull)
                  exportedActor.setDocumentation(data.actorDocumentation.flatMap(_.get(actor.id)).orNull)
                  exportedActor.setEndpointDocumentation(data.actorPropertyDocumentation.flatMap(_.get(actor.id)).orNull)
                  if (actor.default.isDefined) {
                    exportedActor.setDefault(actor.default.get)
                  } else {
                    exportedActor.setDefault(false)
                  }
                  exportedActor.setHidden(actor.hidden)
                  // Only the actor's own setting is exported (the specification's one is recorded on the specification).
                  exportedActor.setArchived(actor.actorArchived)
                  ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityActor, actor.id)).foreach(exportedActor.setDataTranslations)
                  val actorBadgeFolder = () => files.folder(("actorBadges", actor.id), specificationBadgeFolder(), actor.actorId)
                  exportedActor.setBadges(badgesInfo(
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = false),
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = false),
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = false),
                    files, actorBadgeFolder
                  ).orNull
                  )
                  exportedActor.setBadgesForReport(badgesInfo(
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.SUCCESS.toString, exactMatch = true, forReport = true),
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.UNDEFINED.toString, exactMatch = true, forReport = true),
                    repositoryUtils.getConformanceBadge(specification.id, Some(actor.id), None, TestResultStatus.FAILURE.toString, exactMatch = true, forReport = true),
                    files, actorBadgeFolder
                  ).orNull
                  )
                  // Endpoints.
                  if (exportSettings.endpoints && data.actorEndpointMap.get.contains(actor.id)) {
                    exportedActor.setEndpoints(new com.gitb.xml.export.Endpoints)
                    data.actorEndpointMap.get(actor.id).foreach { endpoint =>
                      val exportedEndpoint = new com.gitb.xml.export.Endpoint
                      exportedEndpoint.setId(toId(sequence.next()))
                      exportedEndpoint.setName(endpoint.name)
                      exportedEndpoint.setDescription(endpoint.desc.orNull)
                      // Endpoint parameters.
                      if (data.endpointParameterMap.get.contains(endpoint.id)) {
                        exportedEndpoint.setParameters(new com.gitb.xml.export.EndpointParameters)
                        data.endpointParameterMap.get(endpoint.id).foreach { parameter =>
                          val exportedParameter = new com.gitb.xml.export.EndpointParameter
                          exportedParameter.setId(toId(sequence.next()))
                          exportedParameter.setEndpoint(exportedEndpoint)
                          exportedParameter.setLabel(parameter.name)
                          exportedParameter.setName(parameter.testKey)
                          exportedParameter.setDescription(parameter.desc.orNull)
                          exportedParameter.setType(propertyTypeForExport(parameter.kind))
                          exportedParameter.setEditable(!parameter.adminOnly)
                          exportedParameter.setInTests(!parameter.notForTests)
                          exportedParameter.setRequired(parameter.kind.equals("R"))
                          exportedParameter.setHidden(parameter.hidden)
                          exportedParameter.setAllowedValues(parameter.allowedValues.orNull)
                          exportedParameter.setDisplayOrder(parameter.displayOrder)
                          exportedParameter.setDependsOn(parameter.dependsOn.orNull)
                          exportedParameter.setDependsOnValue(parameter.dependsOnValue.orNull)
                          exportedParameter.setDefaultValue(parameter.defaultValue.orNull)
                          ExportTranslations.toXml(propertyTranslationsOf(data.translations, DataTranslationManager.EntityEndpointParameter, parameter.id, parameter.allowedValues)).foreach(exportedParameter.setDataTranslations)
                          exportedEndpointParameterMap += (parameter.id -> exportedParameter)
                          exportedEndpoint.getParameters.getParameter.add(exportedParameter)
                        }
                      }
                      exportedActor.getEndpoints.getEndpoint.add(exportedEndpoint)
                    }
                  }
                  exportedSpecification.getActors.getActor.add(exportedActor)
                  exportedActorMap += (actor.id -> exportedActor)
                }
              }
              if (exportSettings.testSuites && data.specificationTestSuiteMap.get.contains(specification.id)) {
                val testSuites = data.specificationTestSuiteMap.get(specification.id)
                val sharedTestSuites = testSuites.filter(_.shared)
                if (sharedTestSuites.nonEmpty) {
                  // Reference a test suite linked at domain level.
                  sharedTestSuites.foreach { testSuite =>
                    val exportedTestSuite = exportedSharedTestSuiteMap(testSuite.id)
                    exportedSpecification.getSharedTestSuites.add(exportedTestSuite)
                  }
                }
                val specificTestSuites = testSuites.filter(!_.shared)
                if (specificTestSuites.nonEmpty) {
                  exportedSpecification.setTestSuites(new com.gitb.xml.export.TestSuites)
                  specificTestSuites.foreach { testSuite =>
                    // Test suite specific to the specification.
                    val exportedTestSuite = toExportedTestSuite(sequence, testSuite, Some(exportedSpecification), data.testSuiteTestCaseGroupMap.get.getOrElse(testSuite.id, List.empty), data.testSuiteTestCaseMap.get.getOrElse(testSuite.id, List.empty), data.translations, files)
                    exportedSpecification.getTestSuites.getTestSuite.add(exportedTestSuite)
                  }
                }
              }
              exportedDomain.getSpecifications.getSpecification.add(exportedSpecification)
            }
          }
        }
        // Domain parameters.
        if (exportSettings.domainParameters) {
          val domainParameters = data.domainParameters.get
          if (domainParameters.nonEmpty) {
            exportedDomain.setParameters(new com.gitb.xml.export.DomainParameters)
            domainParameters.foreach { parameter =>
              val exportedParameter = new com.gitb.xml.export.DomainParameter
              exportedParameter.setId(toId(sequence.next()))
              exportedParameter.setName(parameter.name)
              exportedParameter.setDescription(parameter.desc.orNull)
              exportedParameter.setType(propertyTypeForExport(parameter.kind))
              exportedParameter.setInTests(parameter.inTests)
              exportedParameter.setTestService(exportSettings.testServices && parameter.isTestService)
              if (exportedParameter.getType == PropertyType.SECRET) {
                exportedParameter.setValue(encryptText(parameter.value, isAlreadyEncrypted = true, exportSettings.encryptionKey))
              } else if (exportedParameter.getType == PropertyType.BINARY) {
                exportedParameter.setValueFile(binaryValueFile(files, ExportArchiveFiles.FOLDER_PROPERTIES_DOMAIN, parameter.name, repositoryUtils.getDomainParameterFile(domain.id, parameter.id), parameter.contentType))
              } else {
                exportedParameter.setValue(parameter.value.orNull)
              }
              exportedDomain.getParameters.getParameter.add(exportedParameter)
              exportedDomainParameterMap += (parameter.id -> exportedParameter)
            }
          }
          // Test services
          if (exportSettings.testServices) {
            val testServices = data.testServices.get
            if (testServices.nonEmpty) {
              exportedDomain.setTestServices(new com.gitb.xml.export.TestServices)
              testServices.foreach { testService =>
                val exportedTestService = new com.gitb.xml.export.TestService
                exportedTestService.setId(toId(sequence.next()))
                exportedTestService.setIdentifier(testService.identifier.orNull)
                exportedTestService.setVersion(testService.version.orNull)
                exportedTestService.setServiceType(toExportedTestServiceType(models.Enums.TestServiceType.apply(testService.serviceType)))
                exportedTestService.setApiType(toExportedTestServiceApiType(models.Enums.TestServiceApiType.apply(testService.apiType)))
                exportedTestService.setAuthBasicUsername(testService.authBasicUsername.orNull)
                exportedTestService.setAuthBasicPassword(encryptText(testService.authBasicPassword, isAlreadyEncrypted = true, exportSettings.encryptionKey))
                exportedTestService.setAuthTokenUsername(testService.authTokenUsername.orNull)
                exportedTestService.setAuthTokenPassword(encryptText(testService.authTokenPassword, isAlreadyEncrypted = true, exportSettings.encryptionKey))
                exportedTestService.setAuthTokenPasswordType(testService.authTokenPasswordType.map(x => toExportedTestServiceAuthTokenPasswordType(models.Enums.TestServiceAuthTokenPasswordType.apply(x))).orNull)
                exportedTestService.setAuthHeaderName(testService.authHttpHeaderName.orNull)
                exportedTestService.setAuthHeaderValue(encryptText(testService.authHttpHeaderValue, isAlreadyEncrypted = true, exportSettings.encryptionKey))
                exportedTestService.setMonitorHealth(testService.monitorHealth)
                exportedTestService.setApiKey(testService.apiKey)
                exportedTestService.setParameter(exportedDomainParameterMap(testService.parameter))
                exportedDomain.getTestServices.getService.add(exportedTestService)
              }
            }
          }
        }
        Future.successful {
          DomainExportInfo(
            sequence.current(),
            exportedActorMap.toMap,
            exportedEndpointParameterMap.toMap,
            Some(exportedDomain),
            data.actorEndpointMap.getOrElse(Map.empty),
            data.endpointParameterMap.getOrElse(Map.empty),
            exportedDomainParameterMap.toMap,
            exportedSpecificationGroupMap.toMap,
            exportedSpecificationMap.toMap
          )
        }
      }
    } yield result
  }

  private def toExportedTestSuite(sequence:IdGenerator, testSuite: models.TestSuites, specificationToSet: Option[com.gitb.xml.export.Specification], testCaseGroups: List[models.TestCaseGroup], testCases: List[models.TestCases], translations: Map[String, EntityTranslations[String]], files: ExportArchiveFiles):com.gitb.xml.export.TestSuite  = {
    val exportedTestSuite = new com.gitb.xml.export.TestSuite
    exportedTestSuite.setId(toId(sequence.next()))
    exportedTestSuite.setIdentifier(testSuite.identifier)
    exportedTestSuite.setShortName(testSuite.shortname)
    exportedTestSuite.setFullName(testSuite.fullname)
    exportedTestSuite.setVersion(testSuite.version)
    exportedTestSuite.setOrder(testSuite.order)
    exportedTestSuite.setAuthors(testSuite.authors.orNull)
    exportedTestSuite.setKeywords(testSuite.keywords.orNull)
    exportedTestSuite.setDescription(testSuite.description.orNull)
    exportedTestSuite.setDocumentation(testSuite.documentation.orNull)
    exportedTestSuite.setHasDocumentation(testSuite.hasDocumentation)
    exportedTestSuite.setModificationDate(testSuite.modificationDate.orNull)
    exportedTestSuite.setOriginalDate(testSuite.originalDate.orNull)
    exportedTestSuite.setSpecification(specificationToSet.orNull)
    exportedTestSuite.setSpecReference(testSuite.specReference.orNull)
    exportedTestSuite.setSpecDescription(testSuite.specDescription.orNull)
    ExportTranslations.toXml(translationsOf(translations, DataTranslationManager.EntityTestSuite, testSuite.id)).foreach(exportedTestSuite.setDataTranslations)
    // Zip the test suite's resources directly as a file of the export archive.
    val (dataFile, dataPath) = files.target(ExportArchiveFiles.FOLDER_TEST_SUITES, testSuite.identifier + ".zip")
    testSuiteManager.extractTestSuite(testSuite, Some(dataPath))
    exportedTestSuite.setDataFile(dataFile)
    // Test case groups.
    val exportedGroupMap = mutable.HashMap[Long, com.gitb.xml.export.TestCaseGroup]()
    if (testCaseGroups.nonEmpty) {
      exportedTestSuite.setTestCaseGroups(new TestCaseGroups)
      testCaseGroups.foreach { group =>
        val exportedGroup = new com.gitb.xml.export.TestCaseGroup
        exportedGroup.setId(toId(sequence.next()))
        exportedGroup.setIdentifier(group.identifier)
        exportedGroup.setName(group.name.orNull)
        exportedGroup.setDescription(group.description.orNull)
        ExportTranslations.toXml(translationsOf(translations, DataTranslationManager.EntityTestCaseGroup, group.id)).foreach(exportedGroup.setDataTranslations)
        exportedGroup.setTestSuite(exportedTestSuite)
        exportedTestSuite.getTestCaseGroups.getTestCaseGroup.add(exportedGroup)
        exportedGroupMap += (group.id -> exportedGroup)
      }
    }
    // Test cases.
    if (testCases.nonEmpty) {
      exportedTestSuite.setTestCases(new xml.export.TestCases)
      testCases.foreach { testCase =>
        val exportedTestCase = new com.gitb.xml.export.TestCase
        exportedTestCase.setId(toId(sequence.next()))
        exportedTestCase.setIdentifier(testCase.identifier)
        exportedTestCase.setShortName(testCase.shortname)
        exportedTestCase.setFullName(testCase.fullname)
        exportedTestCase.setVersion(testCase.version)
        exportedTestCase.setDescription(testCase.description.orNull)
        exportedTestCase.setAuthors(testCase.authors.orNull)
        exportedTestCase.setKeywords(testCase.keywords.orNull)
        exportedTestCase.setModificationDate(testCase.modificationDate.orNull)
        exportedTestCase.setOriginalDate(testCase.originalDate.orNull)
        exportedTestCase.setTestCaseType(testCase.testCaseType)
        exportedTestCase.setTestSuiteOrder(testCase.testSuiteOrder)
        exportedTestCase.setDocumentation(testCase.documentation.orNull)
        exportedTestCase.setHasDocumentation(testCase.hasDocumentation)
        exportedTestCase.setTargetActors(testCase.targetActors.orNull)
        exportedTestCase.setSuiteTranslations(testCase.suiteTranslations)
        exportedTestCase.setTestSuite(exportedTestSuite)
        exportedTestCase.setSpecification(specificationToSet.orNull)
        exportedTestCase.setOptional(testCase.isOptional)
        exportedTestCase.setDisabled(testCase.isDisabled)
        exportedTestCase.setTags(testCase.tags.orNull)
        exportedTestCase.setSpecReference(testCase.specReference.orNull)
        exportedTestCase.setSpecDescription(testCase.specDescription.orNull)
        ExportTranslations.toXml(testCaseTranslationsOf(translations, testCase)).foreach(exportedTestCase.setDataTranslations)
        exportedTestCase.setGroup(testCase.group.flatMap(exportedGroupMap.get).orNull)
        // Test case path - remove first part which represents the test suite
        val firstPathSeparatorIndex = testCase.path.indexOf('/')
        if (firstPathSeparatorIndex != -1) {
          exportedTestCase.setPath(testCase.path.substring(firstPathSeparatorIndex))
        } else {
          exportedTestCase.setPath(testCase.path)
        }
        exportedTestSuite.getTestCases.getTestCase.add(exportedTestCase)
      }
    }
    exportedTestSuite
  }

  /**
   * Export the system settings.
   *
   * @param files The archive's files, to which the exported files (e.g. resources) are written.
   */
  def exportSystemSettings(exportSettings: ExportSettings, files: ExportArchiveFiles): Future[com.gitb.xml.export.Export] = {
    exportSystemSettingsInternal(None, exportSettings, None, None, files).map { data =>
      val exportData = new Export
      exportData.setSettings(data.exportedSettings)
      exportData
    }
  }

  private def toExportedCommunityResource(resource: models.CommunityResources, sequence: IdGenerator, files: ExportArchiveFiles, folder: String) = {
    val exportedResource = new CommunityResource
    exportedResource.setId(toId(sequence.next()))
    exportedResource.setName(resource.name)
    exportedResource.setDescription(resource.description.orNull)
    exportedResource.setContentFile(files.copy(folder, resource.name, repositoryUtils.getCommunityResource(resource.community, resource.id).toPath))
    exportedResource
  }

  /**
   * Record the file of a binary property value in the archive, named after the property and with an extension matching
   * its content type.
   */
  private def binaryValueFile(files: ExportArchiveFiles, folder: String, propertyName: String, file: File, contentType: Option[String]): FileReference = {
    val extension = Option(MimeUtil.getExtensionFromMimeType(contentType.getOrElse(DEFAULT_CONTENT_TYPE))).filter(_.nonEmpty).getOrElse(".bin")
    files.copy(folder, propertyName + extension, file.toPath, Some(contentType.getOrElse(DEFAULT_CONTENT_TYPE)))
  }

  /**
   * Record a theme image in the archive, named after its role and keeping the extension of the stored file.
   */
  private def themeImageFile(files: ExportArchiveFiles, themeFolder: String, role: String, themeId: Long, path: String): FileReference = {
    val extension = FilenameUtils.getExtension(path)
    files.copy(themeFolder, role + (if (extension.isEmpty) "" else "." + extension), repositoryUtils.getThemeResource(themeId, path).get.toPath)
  }

  private def exportSystemSettingsInternal(exportData: Option[SystemSettingsExportData], exportSettings: ExportSettings, exportedUserMap: Option[Map[Long, String]], latestSequenceId: Option[Int], files: ExportArchiveFiles): Future[SystemSettingsExportInfo] = {
    for {
      data <- exportData.map(Future.successful).getOrElse(loadSystemSettingsExportData(exportSettings))
      result <- {
        val sequence = IdGenerator(latestSequenceId.getOrElse(0))
        val exportedSettings = new com.gitb.xml.export.Settings
        // Resources
        if (exportSettings.systemResources) {
          val resources = data.systemResources.get
          if (resources.nonEmpty) {
            exportedSettings.setResources(new com.gitb.xml.export.CommunityResources)
            resources.foreach { resource =>
              exportedSettings.getResources.getResource.add(toExportedCommunityResource(resource, sequence, files, ExportArchiveFiles.FOLDER_RESOURCES_SYSTEM))
            }
          }
        }
        // Themes
        if (exportSettings.themes) {
          val themes = data.themes.get
          if (themes.nonEmpty) {
            val exportedThemes = new com.gitb.xml.export.Themes
            themes.foreach { theme =>
              val exportedTheme = new com.gitb.xml.export.Theme
              exportedTheme.setId(toId(sequence.next()))
              exportedTheme.setKey(theme.key)
              exportedTheme.setDescription(theme.description.orNull)
              exportedTheme.setActive(theme.active)
              exportedTheme.setSeparatorTitleColor(theme.separatorTitleColor)
              exportedTheme.setModalTitleColor(theme.modalTitleColor)
              exportedTheme.setTableTitleColor(theme.tableTitleColor)
              exportedTheme.setCardTitleColor(theme.cardTitleColor)
              exportedTheme.setPageTitleColor(theme.pageTitleColor)
              exportedTheme.setHeadingColor(theme.headingColor)
              exportedTheme.setTabLinkColor(theme.tabLinkColor)
              exportedTheme.setFooterTextColor(theme.footerTextColor)
              exportedTheme.setHeaderBackgroundColor(theme.headerBackgroundColor)
              exportedTheme.setHeaderBorderColor(theme.headerBorderColor)
              exportedTheme.setHeaderSeparatorColor(theme.headerSeparatorColor)
              val themeFolder = () => files.folder(("theme", theme.id), ExportArchiveFiles.FOLDER_THEMES, theme.key)
              exportedTheme.setHeaderLogoPath(theme.headerLogoPath)
              if (!systemConfigurationManager.isBuiltInThemeResource(theme.headerLogoPath)) {
                exportedTheme.setHeaderLogoFile(themeImageFile(files, themeFolder(), "headerLogo", theme.id, theme.headerLogoPath))
              }
              exportedTheme.setFooterBackgroundColor(theme.footerBackgroundColor)
              exportedTheme.setFooterBorderColor(theme.footerBorderColor)
              exportedTheme.setFooterLogoPath(theme.footerLogoPath)
              if (!systemConfigurationManager.isBuiltInThemeResource(theme.footerLogoPath)) {
                exportedTheme.setFooterLogoFile(themeImageFile(files, themeFolder(), "footerLogo", theme.id, theme.footerLogoPath))
              }
              exportedTheme.setFooterLogoDisplay(theme.footerLogoDisplay)
              exportedTheme.setFaviconPath(theme.faviconPath)
              if (!systemConfigurationManager.isBuiltInThemeResource(theme.faviconPath)) {
                exportedTheme.setFaviconFile(themeImageFile(files, themeFolder(), "favicon", theme.id, theme.faviconPath))
              }
              exportedTheme.setPrimaryButtonColor(theme.primaryButtonColor)
              exportedTheme.setPrimaryButtonLabelColor(theme.primaryButtonLabelColor)
              exportedTheme.setPrimaryButtonHoverColor(theme.primaryButtonHoverColor)
              exportedTheme.setPrimaryButtonActiveColor(theme.primaryButtonActiveColor)
              exportedTheme.setSecondaryButtonColor(theme.secondaryButtonColor)
              exportedTheme.setSecondaryButtonLabelColor(theme.secondaryButtonLabelColor)
              exportedTheme.setSecondaryButtonHoverColor(theme.secondaryButtonHoverColor)
              exportedTheme.setSecondaryButtonActiveColor(theme.secondaryButtonActiveColor)
              exportedTheme.setWelcomeLoginColor(theme.welcomeLoginColor)
              exportedTheme.setWelcomeLoginLabelColor(theme.welcomeLoginLabelColor)
              exportedTheme.setWelcomeOptionLabelColor(theme.welcomeOptionLabelColor)
              exportedTheme.setAlertInfoBackgroundColor(theme.alertInfoBackgroundColor)
              exportedTheme.setAlertInfoTextColor(theme.alertInfoTextColor)
              exportedTheme.setAlertInfoBorderColor(theme.alertInfoBorderColor)
              exportedThemes.getTheme.add(exportedTheme)
            }
            exportedSettings.setThemes(exportedThemes)
          }
        }
        // Default landing pages
        if (exportSettings.defaultLandingPages) {
          val richContents = data.landingPages.get
          if (richContents.nonEmpty) {
            exportedSettings.setLandingPages(new com.gitb.xml.export.LandingPages)
            richContents.foreach { content =>
              val exportedContent = toExportedLandingPage(sequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_SYSTEM)
              exportedSettings.getLandingPages.getLandingPage.add(exportedContent)
            }
          }
        }
        // Default legal notices
        if (exportSettings.defaultLegalNotices) {
          val richContents = data.legalNotices.get
          if (richContents.nonEmpty) {
            exportedSettings.setLegalNotices(new com.gitb.xml.export.LegalNotices)
            richContents.foreach { content =>
              val exportedContent = toExportedLegalNotice(sequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_SYSTEM)
              exportedSettings.getLegalNotices.getLegalNotice.add(exportedContent)
            }
          }
        }
        // Default error templates
        if (exportSettings.defaultErrorTemplates) {
          val richContents = data.errorTemplates.get
          if (richContents.nonEmpty) {
            exportedSettings.setErrorTemplates(new com.gitb.xml.export.ErrorTemplates)
            richContents.foreach { content =>
              val exportedContent = toExportedErrorTemplate(sequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_SYSTEM)
              exportedSettings.getErrorTemplates.getErrorTemplate.add(exportedContent)
            }
          }
        }
        // System administrators
        if (exportSettings.systemAdministrators) {
          val administrators = data.systemAdministrators.get
          if (administrators.nonEmpty) {
            exportedSettings.setAdministrators(new SystemAdministrators)
            administrators.foreach { user =>
              val exportedAdmin = new SystemAdministrator
              populateExportedUser(sequence.next(), user, exportedAdmin, exportSettings.encryptionKey, None)
              exportedSettings.getAdministrators.getAdministrator.add(exportedAdmin)
            }
          }
        }
        // System configurations
        if (exportSettings.systemConfigurations) {
          val systemConfigurations = data.systemConfigurations.get
          if (systemConfigurations.nonEmpty) {
            exportedSettings.setSystemConfigurations(new com.gitb.xml.export.SystemConfigurations)
            systemConfigurations.foreach { config =>
              var valueToSet = config.config.parameter
              if (valueToSet.isDefined) {
                if (config.config.name == Constants.DemoAccount) {
                  // Set the export ID for the demo account user.
                  if (exportedUserMap.isDefined) {
                    valueToSet = exportedUserMap.get.get(config.config.parameter.get.toLong)
                  } else {
                    valueToSet = None
                  }
                } else if (config.config.name == Constants.EmailSettings) {
                  // Encrypt the SMTP password (if defined).
                  var emailSettings = JsonUtil.parseJsEmailSettings(valueToSet.get)
                  if (emailSettings.authPassword.isDefined) {
                    emailSettings = emailSettings.withPassword(encryptText(emailSettings.authPassword, isAlreadyEncrypted = true, exportSettings.encryptionKey))
                    valueToSet = Some(JsonUtil.jsEmailSettings(emailSettings, maskPassword = false).toString())
                  }
                }
                if (valueToSet.isDefined) {
                  val exportedConfig = new SystemConfiguration
                  exportedConfig.setId(toId(sequence.next()))
                  exportedConfig.setName(config.config.name)
                  exportedConfig.setValue(valueToSet.get)
                  // The translations of the welcome page travel with its texts (or, if there are none, with its message).
                  val welcomeTextsExported = systemConfigurations.exists(other => other.config.name == Constants.WelcomeTexts && other.config.parameter.isDefined)
                  if (config.config.name == Constants.WelcomeTexts || (config.config.name == Constants.WelcomeMessage && !welcomeTextsExported)) {
                    ExportTranslations.toXml(data.translations.get(DataTranslationManager.EntityWelcomePage).flatMap(_.get(DataTranslationManager.WelcomePageId)).getOrElse(Map.empty)).foreach(exportedConfig.setDataTranslations)
                  }
                  exportedSettings.getSystemConfigurations.getConfig.add(exportedConfig)
                }
              }
            }
          }
        }
        // Translations (the texts replaced by administrators and the languages they added).
        if (exportSettings.translationOverrides) {
          val translationOverrides = data.translationOverrides.get
          if (translationOverrides.nonEmpty) {
            exportedSettings.setTranslationOverrides(new com.gitb.xml.export.TranslationOverrides)
            translationOverrides.foreach { override_ =>
              val exportedOverride = new com.gitb.xml.export.TranslationOverride
              exportedOverride.setId(toId(sequence.next()))
              exportedOverride.setLanguage(override_.language)
              val updatedAt = new java.util.GregorianCalendar()
              updatedAt.setTime(override_.updatedAt)
              exportedOverride.setUpdatedAt(javax.xml.datatype.DatatypeFactory.newInstance().newXMLGregorianCalendar(updatedAt))
              exportedOverride.setContentFile(files.text(ExportArchiveFiles.FOLDER_TRANSLATIONS, override_.language + ".properties", override_.content))
              val baseline = managers.TranslationOverrideManager.parseBaseline(override_.baseline)
              if (baseline.nonEmpty) {
                // The replaced built-in texts can be as many as the override's texts: recorded as a file as well.
                val json = managers.TranslationOverrideManager.baselineToJson(baseline.toList.sortBy(_._1), indented = true)
                exportedOverride.setBaselineFile(files.text(ExportArchiveFiles.FOLDER_TRANSLATIONS, override_.language + "_baseline.json", json))
              }
              data.languageNames.get(override_.language).filter(_.nonEmpty).foreach { names =>
                val exportedNames = new com.gitb.xml.export.Translations
                names.toList.sortBy(_._1).foreach { name =>
                  val exportedName = new com.gitb.xml.export.Translation
                  exportedName.setLanguage(name._1)
                  exportedName.setValue(name._2)
                  exportedNames.getTranslation.add(exportedName)
                }
                exportedOverride.setNames(exportedNames)
              }
              exportedSettings.getTranslationOverrides.getTranslationOverride.add(exportedOverride)
            }
          }
        }
        // Return results.
        Future.successful {
          SystemSettingsExportInfo(sequence.current(), exportedSettings)
        }
      }
    } yield result
  }

  /**
   * Loads, in a single query, the custom content of the community for the types that are to be exported. The result
   * has an entry (possibly empty) for each type to export, and none for the types that are not.
   */
  private def loadCustomContent(communityId: Long, landingPages: Boolean, legalNotices: Boolean, errorTemplates: Boolean): Future[Map[Short, List[models.CustomContents]]] = {
    val types = Set(
      Option.when(landingPages)(models.Enums.CustomContentType.LandingPage),
      Option.when(legalNotices)(models.Enums.CustomContentType.LegalNotice),
      Option.when(errorTemplates)(models.Enums.CustomContentType.ErrorTemplate)
    ).flatten
    if (types.isEmpty) {
      Future.successful(Map.empty)
    } else {
      customContentManager.getCustomContentByCommunity(communityId, types).map { results =>
        types.map(x => x -> results.getOrElse(x, List.empty)).toMap
      }
    }
  }

  private def toExportedLandingPage(idToUse: Int, content: models.CustomContents, translations: FieldTranslations, files: ExportArchiveFiles, parentFolder: String): com.gitb.xml.export.LandingPage = {
    populateExportedRichContent(new com.gitb.xml.export.LandingPage, idToUse, content, translations, files, parentFolder + "/landingPages")
  }

  private def toExportedLegalNotice(idToUse: Int, content: models.CustomContents, translations: FieldTranslations, files: ExportArchiveFiles, parentFolder: String): com.gitb.xml.export.LegalNotice = {
    populateExportedRichContent(new com.gitb.xml.export.LegalNotice, idToUse, content, translations, files, parentFolder + "/legalNotices")
  }

  private def toExportedErrorTemplate(idToUse: Int, content: models.CustomContents, translations: FieldTranslations, files: ExportArchiveFiles, parentFolder: String): com.gitb.xml.export.ErrorTemplate = {
    populateExportedRichContent(new com.gitb.xml.export.ErrorTemplate, idToUse, content, translations, files, parentFolder + "/errorTemplates")
  }

  /**
   * Populate the exported rich content (landing page, legal notice or error template). Its content and the translations
   * of its content are recorded as files of the archive, the translations named after the content's file with the
   * language as suffix (e.g. "Legal notice.html" and "Legal notice_fr.html").
   */
  private def populateExportedRichContent[T <: RichCommunityContent](exportedContent: T, idToUse: Int, content: models.CustomContents, translations: FieldTranslations, files: ExportArchiveFiles, folder: String): T = {
    exportedContent.setId(toId(idToUse))
    exportedContent.setName(content.name)
    exportedContent.setDescription(content.description.orNull)
    val contentFile = files.text(folder, content.name + ".html", content.content)
    exportedContent.setContentFile(contentFile)
    exportedContent.setDefault(content.default)
    ExportTranslations.toXml(translations).foreach { exportedTranslations =>
      val contentBaseName = FilenameUtils.getBaseName(contentFile.getValue)
      exportedTranslations.getField.asScala.filter(_.getName == DataTranslationManager.FieldContent).foreach { field =>
        field.getTranslation.asScala.foreach { translation =>
          val fileName = ExportArchiveFiles.nameWithSuffix(contentBaseName, "_" + translation.getLanguage + ".html")
          translation.setFile(files.text(folder, fileName, translation.getValue).getValue)
          translation.setValue(null)
        }
      }
      exportedContent.setDataTranslations(exportedTranslations)
    }
    exportedContent
  }

  private def toExportedReportSetting(setting: models.CommunityReportSettings): com.gitb.xml.export.CommunityReportSetting = {
    val exportedSetting = new com.gitb.xml.export.CommunityReportSetting
    exportedSetting.setReportType(toExportedReportType(models.Enums.ReportType.apply(setting.reportType)))
    exportedSetting.setSignPdfs(setting.signPdfs)
    exportedSetting.setCustomPdfs(setting.customPdfs)
    exportedSetting.setCustomPdfsWithCustomXml(setting.customPdfsWithCustomXml)
    exportedSetting.setIncludeOptionalTests(setting.includeOptionalTests)
    exportedSetting.setCustomPdfService(setting.customPdfService.orNull)
    exportedSetting.setFileNameExpression(setting.fileNameExpression.orNull)
    exportedSetting
  }

  private def populateExportedUser(idToUse: Int, user: models.Users, exportedUser: com.gitb.xml.export.User, encryptionKey: Option[String], exportData: Option[CommunityExportData]): Unit = {
    exportedUser.setId(toId(idToUse))
    exportedUser.setName(user.name)
    exportedUser.setEmail(user.email)
    exportedUser.setPassword(encryptText(Some(user.password), encryptionKey))
    exportedUser.setOnetimePassword(user.onetimePassword)
    if (exportData.exists(_.userPreferenceMap.exists(_.contains(user.id)))) {
      val prefs = exportData.get.userPreferenceMap.get(user.id)
      exportedUser.setPreferences(new com.gitb.xml.export.UserPreferences)
      exportedUser.getPreferences.setMenuCollapsed(prefs.menuCollapsed)
      exportedUser.getPreferences.setStatementsCollapsed(prefs.statementsCollapsed)
      exportedUser.getPreferences.setPageSize(BigInteger.valueOf(prefs.pageSize))
      exportedUser.getPreferences.setHomePageType(toExportedHomePageType(prefs.homePageType))
      exportedUser.getPreferences.setOwnSessions(prefs.ownSessions)
      exportedUser.getPreferences.setAllSessions(prefs.allSessions)
      exportedUser.getPreferences.setStatementsListView(prefs.statementsListView)
      exportedUser.getPreferences.setMessagesSplitView(prefs.messagesSplitView)
    }
  }

  private def loadCommunityExportData(communityId: Long, exportSettings: ExportSettings): Future[(CommunityExportData, ExportSettings)] = {
    require(communityId != Constants.DefaultCommunityId, "The default community cannot be exported")
    for {
      community <- communityManager.getById(communityId)
      userPreferences <- userPreferenceManager.getDefaultUserPreferences(communityId)
      data <- {
        if (community.isEmpty) {
          logger.error("No community could be found for id ["+communityId+"]. Aborting export.")
          throw new IllegalStateException("The community requested for export could not be found.")
        }
        if (community.get.domain.isEmpty && exportSettings.domain) {
          logger.warn("Skipping domain-related information from community export as the requested community ["+communityId+"] is not linked to a domain.")
          exportSettings.domain = false
        }
        if (config.Configurations.AUTHENTICATION_SSO_ENABLED && (exportSettings.communityAdministrators || exportSettings.organisationUsers)) {
          logger.warn("Users can only be included when SSO is not enabled. Enforcing [admins, users] ["+exportSettings.communityAdministrators+", "+exportSettings.organisationUsers+"] to false")
          exportSettings.communityAdministrators = false
          exportSettings.organisationUsers = false
        }
        // Load all data in parallel
        val fDomainExportData = loadIfApplicable(exportSettings.domain,
          () => loadDomainExportData(community.get.domain.get, exportSettings))
        val fAdministrators = loadIfApplicable(exportSettings.communityAdministrators,
          () => loadCommunityAdministrators(communityId))
        val fStatementCertificateSettings = loadIfApplicable(exportSettings.certificateSettings,
          () => communityManager.getConformanceCertificateSettingsWrapper(communityId, defaultIfMissing = false, None))
        val fOverviewCertificateSettings = loadIfApplicable(exportSettings.certificateSettings,
          () => communityManager.getConformanceOverviewCertificateSettingsWrapper(communityId, defaultIfMissing = false, None, None, None))
        val fStatementDocumentationReportSettings = loadIfApplicable(exportSettings.certificateSettings,
          () => communityManager.getConformanceStatementDocumentationReportSettingsWrapper(communityId, defaultIfMissing = false))
        val fKeystore = loadIfApplicable(exportSettings.certificateSettings,
          () => communityManager.getCommunityKeystore(communityId, decryptKeys = false))
        val fReportSettings = loadIfApplicable(exportSettings.certificateSettings,
          () => reportManager.getAllReportSettings(communityId))
        val fOrganisationProperties = loadIfApplicable(exportSettings.customProperties,
          () => loadOrganisationProperties(communityId))
        val fSystemProperties = loadIfApplicable(exportSettings.customProperties,
          () => loadSystemProperties(communityId))
        // Property documentation is always exported (not gated on customProperties) so that a partial-archive
        // import doesn't end up deleting it (see the community import handling in ImportCompleteManager).
        val fPropertyDocumentation = communityManager.getPropertyDocumentation(communityId)
        val fLabels = loadIfApplicable(exportSettings.customLabels,
          () => communityManager.getCommunityLabels(communityId))
        val fCustomContent = loadCustomContent(communityId, exportSettings.landingPages, exportSettings.legalNotices, exportSettings.errorTemplates)
        val fLandingPages = fCustomContent.map(_.get(models.Enums.CustomContentType.LandingPage))
        val fLegalNotices = fCustomContent.map(_.get(models.Enums.CustomContentType.LegalNotice))
        val fErrorTemplates = fCustomContent.map(_.get(models.Enums.CustomContentType.ErrorTemplate))
        val fTriggers = loadIfApplicable(exportSettings.triggers,
          () => triggerManager.getTriggerAndDataByCommunityId(communityId))
        val fTestFlags = loadIfApplicable(exportSettings.testFlags,
          () => testFlagManager.getAllTestFlagsByCommunity(communityId))
        val fResources = loadIfApplicable(exportSettings.resources,
          () => communityResourceManager.getCommunityResources(communityId))
        val fOrganisations = loadIfApplicable(exportSettings.organisations,
          () => loadOrganisations(communityId))
        val fOrganisationUserMap = loadIfApplicable(exportSettings.organisations && exportSettings.organisationUsers,
          () => loadOrganisationUserMap(communityId))
        val fOrganisationParameterValueMap = loadIfApplicable(exportSettings.organisations && exportSettings.customProperties && exportSettings.organisationPropertyValues,
          () => loadOrganisationParameterValueMap(communityId))
        val fOrganisationSystemMap = loadIfApplicable(exportSettings.organisations && exportSettings.systems,
          () => loadOrganisationSystemMap(communityId))
        val fSystemParameterValueMap = loadIfApplicable(exportSettings.organisations && exportSettings.systems && exportSettings.customProperties && exportSettings.systemPropertyValues,
          () => loadSystemParameterValues(communityId))
        val fSystemStatementsMap = loadIfApplicable(exportSettings.organisations && exportSettings.systems && exportSettings.statements && exportSettings.domain,
          () => loadSystemStatementsMap(community.get.id, community.get.domain))
        val fSystemConfigurationsMap = loadIfApplicable(exportSettings.organisations && exportSettings.systems && exportSettings.statements && exportSettings.domain && exportSettings.statementConfigurations,
          () => loadSystemConfigurationsMap(community.get))
        val fSystemSettings = loadIfApplicable(exportSettings.hasSystemSettings(),
          () => loadSystemSettingsExportData(exportSettings))
        val fUserPreferenceMap = loadIfApplicable(exportSettings.communityAdministrators || (exportSettings.organisations && exportSettings.organisationUsers),
          () => userPreferenceManager.loadUserPreferencesMap(communityId))
        (for {
          domainExportData              <- fDomainExportData
          administrators                <- fAdministrators
          statementCertificateSettings  <- fStatementCertificateSettings
          overviewCertificateSettings   <- fOverviewCertificateSettings
          statementDocumentationReportSettings <- fStatementDocumentationReportSettings
          keystore                      <- fKeystore
          reportSettings                <- fReportSettings
          organisationProperties        <- fOrganisationProperties
          systemProperties              <- fSystemProperties
          propertyDocumentation         <- fPropertyDocumentation
          labels                        <- fLabels
          landingPages                  <- fLandingPages
          legalNotices                  <- fLegalNotices
          errorTemplates                <- fErrorTemplates
          triggers                      <- fTriggers
          testFlags                     <- fTestFlags
          resources                     <- fResources
          organisations                 <- fOrganisations
          organisationUserMap           <- fOrganisationUserMap
          organisationParameterValueMap <- fOrganisationParameterValueMap
          organisationSystemMap         <- fOrganisationSystemMap
          systemParameterValueMap       <- fSystemParameterValueMap
          systemStatementsMap           <- fSystemStatementsMap
          systemConfigurationsMap       <- fSystemConfigurationsMap
          systemSettings                <- fSystemSettings
          userPreferenceMap             <- fUserPreferenceMap
        } yield CommunityExportData(
          community                     = community,
          userPreferences               = userPreferences,
          domainExportData              = domainExportData,
          administrators                = administrators,
          statementCertificateSettings  = statementCertificateSettings,
          overviewCertificateSettings   = overviewCertificateSettings,
          statementDocumentationReportSettings = statementDocumentationReportSettings,
          keystore                      = keystore,
          reportSettings                = reportSettings,
          organisationProperties        = organisationProperties,
          systemProperties              = systemProperties,
          organisationPropertyDocumentation = propertyDocumentation._1,
          systemPropertyDocumentation   = propertyDocumentation._2,
          labels                        = labels,
          landingPages                  = landingPages,
          legalNotices                  = legalNotices,
          errorTemplates                = errorTemplates,
          triggers                      = triggers,
          testFlags                     = testFlags,
          resources                     = resources,
          organisations                 = organisations,
          organisationUserMap           = organisationUserMap,
          organisationParameterValueMap = organisationParameterValueMap,
          organisationSystemMap         = organisationSystemMap,
          systemParameterValueMap       = systemParameterValueMap,
          systemStatementsMap           = systemStatementsMap,
          systemConfigurationsMap       = systemConfigurationsMap,
          systemSettings                = systemSettings,
          userPreferenceMap             = userPreferenceMap,
        )).flatMap { data =>
          loadCommunityTranslations(data).map(translations => (data.copy(translations = translations), exportSettings))
        }
      }
    } yield data
  }

  /**
   * The translations of the entities of the exported community data (the domain and the system settings have their own).
   */
  private def loadCommunityTranslations(data: CommunityExportData): Future[Map[String, EntityTranslations[String]]] = {
    val communityIds = data.community.map(_.id).toList
    loadTranslations(Map(
      DataTranslationManager.EntityCommunity -> communityIds,
      DataTranslationManager.EntityConformanceCertificate -> data.statementCertificateSettings.flatten.map(_ => communityIds).getOrElse(List.empty),
      DataTranslationManager.EntityConformanceOverviewCertificate -> data.overviewCertificateSettings.flatten.map(_ => communityIds).getOrElse(List.empty),
      DataTranslationManager.EntityConformanceOverviewCertificateMessage -> data.overviewCertificateSettings.flatten.toList.flatMap(_.messages.map(_.id)),
      DataTranslationManager.EntityOrganisationParameter -> data.organisationProperties.toList.flatten.map(_.id),
      DataTranslationManager.EntitySystemParameter -> data.systemProperties.toList.flatten.map(_.id),
      DataTranslationManager.EntityCustomContent -> (data.landingPages.toList ++ data.legalNotices.toList ++ data.errorTemplates.toList).flatten.map(_.id),
      DataTranslationManager.EntityTestFlag -> data.testFlags.toList.flatten.map(_.id),
      DataTranslationManager.EntityOrganisationTemplate -> data.organisations.toList.flatten.filter(_.template).map(_.id)
    ))
  }

  private def loadDomainExportData(domainId: Long, exportSettings: ExportSettings): Future[DomainExportData] = {
    val fDomain = domainManager.getDomainById(domainId)
    val fSharedTestSuites = loadIfApplicable(exportSettings.testSuites,
      () => loadSharedTestSuites(domainId))
    val fSpecificationGroups = loadIfApplicable(exportSettings.specifications,
      () => specificationManager.getSpecificationGroups(domainId))
    val fSpecifications = loadIfApplicable(exportSettings.specifications,
      () => specificationManager.getSpecificationsWithoutGroups(domainId))
    val fSpecificationActorMap = loadIfApplicable(exportSettings.specifications && exportSettings.actors,
      () => loadSpecificationActorMap(domainId))
    val fActorEndpointMap = loadIfApplicable(exportSettings.specifications && exportSettings.actors && exportSettings.endpoints,
      () => loadActorEndpointMap(domainId))
    val fEndpointParameterMap = loadIfApplicable(exportSettings.specifications && exportSettings.actors && exportSettings.endpoints,
      () => loadEndpointParameterMap(domainId))
    val fTestSuiteActorMap = loadIfApplicable(exportSettings.specifications && exportSettings.testSuites,
      () => loadActorTestSuiteMap(domainId))
    val fTestSuiteTestCaseGroupMap = loadIfApplicable(exportSettings.specifications && exportSettings.testSuites,
      () => loadTestCaseGroupMap(domainId))
    val fTestSuiteTestCaseMap = loadIfApplicable(exportSettings.specifications && exportSettings.testSuites,
      () => loadTestSuiteTestCaseMap(domainId))
    val fSpecificationTestSuiteMap = loadIfApplicable(exportSettings.specifications && exportSettings.testSuites,
      () => loadSpecificationTestSuiteMap(domainId))
    val fDomainParameters = loadIfApplicable(exportSettings.domainParameters,
      () => domainParameterManager.getDomainParameters(domainId))
    val fTestServices = loadIfApplicable(exportSettings.domainParameters && exportSettings.testServices,
      () => domainParameterManager.getTestServices(domainId))
    val fSpecificationDocumentation = loadIfApplicable(exportSettings.specifications,
      () => loadSpecificationDocumentationMap(domainId))
    val fActorDocumentation = loadIfApplicable(exportSettings.specifications && exportSettings.actors,
      () => loadActorDocumentationMap(domainId))
    val fActorPropertyDocumentation = loadIfApplicable(exportSettings.specifications && exportSettings.actors,
      () => loadActorPropertyDocumentationMap(domainId))
    (for {
      domain                    <- fDomain
      sharedTestSuites          <- fSharedTestSuites
      specificationGroups       <- fSpecificationGroups
      specifications            <- fSpecifications
      specificationActorMap     <- fSpecificationActorMap
      actorEndpointMap          <- fActorEndpointMap
      endpointParameterMap      <- fEndpointParameterMap
      testSuiteActorMap         <- fTestSuiteActorMap
      testSuiteTestCaseGroupMap <- fTestSuiteTestCaseGroupMap
      testSuiteTestCaseMap      <- fTestSuiteTestCaseMap
      specificationTestSuiteMap <- fSpecificationTestSuiteMap
      domainParameters          <- fDomainParameters
      testServices              <- fTestServices
      specificationDocumentation <- fSpecificationDocumentation
      actorDocumentation        <- fActorDocumentation
      actorPropertyDocumentation <- fActorPropertyDocumentation
    } yield DomainExportData(
      domain                     = Some(domain),
      sharedTestSuites           = sharedTestSuites,
      specificationGroups        = specificationGroups,
      specifications             = specifications,
      specificationActorMap      = specificationActorMap,
      actorEndpointMap           = actorEndpointMap,
      endpointParameterMap       = endpointParameterMap,
      testSuiteActorMap          = testSuiteActorMap,
      testSuiteTestCaseGroupMap  = testSuiteTestCaseGroupMap,
      testSuiteTestCaseMap       = testSuiteTestCaseMap,
      specificationTestSuiteMap  = specificationTestSuiteMap,
      domainParameters           = domainParameters,
      testServices               = testServices,
      specificationDocumentation = specificationDocumentation,
      actorDocumentation         = actorDocumentation,
      actorPropertyDocumentation = actorPropertyDocumentation
    )).flatMap { data =>
      loadDomainTranslations(data).map(translations => data.copy(translations = translations))
    }
  }

  private def loadSystemSettingsExportData(exportSettings: ExportSettings): Future[SystemSettingsExportData] = {
    val fSystemResources = loadIfApplicable(exportSettings.systemResources,
      () => communityResourceManager.getCommunityResources(Constants.DefaultCommunityId))
    val fThemes = loadIfApplicable(exportSettings.themes,
      () => loadThemes())
    val fCustomContent = loadCustomContent(Constants.DefaultCommunityId, exportSettings.defaultLandingPages, exportSettings.defaultLegalNotices, exportSettings.defaultErrorTemplates)
    val fLandingPages = fCustomContent.map(_.get(models.Enums.CustomContentType.LandingPage))
    val fLegalNotices = fCustomContent.map(_.get(models.Enums.CustomContentType.LegalNotice))
    val fErrorTemplates = fCustomContent.map(_.get(models.Enums.CustomContentType.ErrorTemplate))
    val fSystemAdministrators = loadIfApplicable(exportSettings.systemAdministrators,
      () => loadSystemAdministrators())
    val fSystemConfigurations = loadIfApplicable(exportSettings.systemConfigurations,
      () => systemConfigurationManager.getEditableSystemConfigurationValues(onlyPersisted = true))
    val fTranslationOverrides = loadIfApplicable(exportSettings.translationOverrides,
      () => DB.run(PersistenceSchema.translationOverrides.sortBy(_.language).result).map(_.toList))
    val fLanguageNames = if (exportSettings.translationOverrides) {
      DB.run(
        PersistenceSchema.dataTranslations
          .filter(_.entityType === DataTranslationManager.EntityLanguage)
          .filter(_.fieldName === DataTranslationManager.FieldName)
          .result
      ).map(rows => rows.groupBy(_.entityId).map(entity => entity._1 -> entity._2.map(row => row.language -> row.value).toMap))
    } else {
      Future.successful(Map.empty[String, Map[String, String]])
    }
    (for {
      systemResources      <- fSystemResources
      themes               <- fThemes
      landingPages         <- fLandingPages
      legalNotices         <- fLegalNotices
      errorTemplates       <- fErrorTemplates
      systemAdministrators <- fSystemAdministrators
      systemConfigurations <- fSystemConfigurations
      translationOverrides <- fTranslationOverrides
      languageNames        <- fLanguageNames
    } yield SystemSettingsExportData(
      systemResources      = systemResources,
      themes               = themes,
      landingPages         = landingPages,
      legalNotices         = legalNotices,
      errorTemplates       = errorTemplates,
      systemAdministrators = systemAdministrators,
      systemConfigurations = systemConfigurations,
      translationOverrides = translationOverrides,
      languageNames        = languageNames
    )).flatMap { data =>
      // Translations of the default custom content and of the welcome page.
      val customContentIds = (data.landingPages.toList ++ data.legalNotices.toList ++ data.errorTemplates.toList).flatten.map(_.id)
      val fWelcomePage = if (exportSettings.systemConfigurations) {
        dataTranslationManager.getAllOfForExport(DataTranslationManager.EntityWelcomePage, List(DataTranslationManager.WelcomePageId))
      } else {
        Future.successful(Map.empty[String, FieldTranslations])
      }
      for {
        customContent <- loadTranslations(Map(DataTranslationManager.EntityCustomContent -> customContentIds))
        welcomePage <- fWelcomePage
      } yield data.copy(translations = customContent + (DataTranslationManager.EntityWelcomePage -> welcomePage))
    }
  }

  private def loadTestSuiteTestCaseMap(domainId: Long): Future[Map[Long, List[models.TestCases]]] = {
    DB.run(
      PersistenceSchema.testCases
        .join(PersistenceSchema.testSuiteHasTestCases).on(_.id === _.testcase)
        .join(PersistenceSchema.testSuites).on(_._2.testsuite === _.id)
        .filter(_._2.domain === domainId)
        .map(x => (x._1._2.testsuite, x._1._1))
        .result
    ).map { results =>
      val testSuiteTestCaseMap = mutable.Map[Long, ListBuffer[models.TestCases]]()
      results.foreach { x =>
        var testCases = testSuiteTestCaseMap.get(x._1)
        if (testCases.isEmpty) {
          testCases = Some(new ListBuffer[TestCases])
          testSuiteTestCaseMap += (x._1 -> testCases.get)
        }
        testCases.get += x._2
      }
      testSuiteTestCaseMap.view.mapValues(_.toList).toMap
    }
  }

  private def loadTestCaseGroupMap(domainId: Long): Future[Map[Long, List[models.TestCaseGroup]]] = {
    DB.run(
      PersistenceSchema.testCaseGroups
        .join(PersistenceSchema.testSuites).on(_.testSuite === _.id)
        .filter(_._2.domain === domainId)
        .map(x => (x._1.id, x._1))
        .result
    ).map { results =>
      val testSuiteTestCaseGroupMap = mutable.Map[Long, ListBuffer[models.TestCaseGroup]]()
      results.foreach { x =>
        var testCaseGroups = testSuiteTestCaseGroupMap.get(x._1)
        if (testCaseGroups.isEmpty) {
          testCaseGroups = Some(new ListBuffer[models.TestCaseGroup])
          testSuiteTestCaseGroupMap += (x._2.testSuite -> testCaseGroups.get)
        }
        testCaseGroups.get += x._2
      }
      testSuiteTestCaseGroupMap.view.mapValues(_.toList).toMap
    }
  }

  private def loadActorTestSuiteMap(domainId: Long): Future[Map[Long, List[Long]]] = {
    DB.run(
      PersistenceSchema.testSuites
        .join(PersistenceSchema.testSuiteHasActors).on(_.id === _.testsuite)
        .filter(_._1.domain === domainId)
        .map(x => x._2)
        .result
    ).map { results =>
      val testSuiteActorMap = mutable.Map[Long, ListBuffer[Long]]()
      results.foreach { x =>
        var actors = testSuiteActorMap.get(x._1) // Test suite ID
        if (actors.isEmpty) {
          actors = Some(new ListBuffer[Long])
          testSuiteActorMap += (x._1 -> actors.get)
        }
        actors.get += x._2 // Actor ID
      }
      testSuiteActorMap.view.mapValues(_.toList).toMap
    }
  }

  private def loadSpecificationDocumentationMap(domainId: Long): Future[Map[Long, String]] = {
    DB.run(
      PersistenceSchema.specificationDocumentation
        .join(PersistenceSchema.specifications).on(_.id === _.id)
        .filter(_._2.domain === domainId)
        .map(_._1)
        .result
    ).map(_.map(d => d.id -> d.documentation).toMap)
  }

  private def loadActorDocumentationMap(domainId: Long): Future[Map[Long, String]] = {
    DB.run(
      PersistenceSchema.actorDocumentation
        .join(PersistenceSchema.actors).on(_.id === _.id)
        .filter(_._2.domain === domainId)
        .map(_._1)
        .result
    ).map(_.map(d => d.id -> d.documentation).toMap)
  }

  private def loadActorPropertyDocumentationMap(domainId: Long): Future[Map[Long, String]] = {
    DB.run(
      PersistenceSchema.actorPropertyDocumentation
        .join(PersistenceSchema.actors).on(_.actor === _.id)
        .filter(_._2.domain === domainId)
        .map(_._1)
        .result
    ).map(_.map(d => d.actor -> d.documentation).toMap)
  }

  /**
   * Export a community.
   *
   * @param files The archive's files, to which the exported files (e.g. resources) are written.
   */
  def exportCommunity(communityId: Long, exportSettings: ExportSettings, files: ExportArchiveFiles): Future[com.gitb.xml.export.Export] = {
    for {
      dataResults <- loadCommunityExportData(communityId, exportSettings)
      domainExportInfo <- {
        if (dataResults._2.domain) {
          val domain = dataResults._1.domainExportData.get.domain.get
          exportDomainInternal(domain.id, dataResults._1.domainExportData, exportSettings.withoutSystemSettings(), files).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      result <- {
        val data = dataResults._1
        val community = data.community
        val exportSettings = dataResults._2
        // Create export
        val exportData = new Export
        val communityData = new com.gitb.xml.export.Community
        val exportedUserMap = new mutable.HashMap[Long, String]() // Map of DB user ID to XML user ID
        val idSequence = IdGenerator()
        if (exportSettings.domain) {
          // Add domain data as part of the community export.
          idSequence.reset(domainExportInfo.get.latestSequenceId)
          if (domainExportInfo.exists(_.exportedDomain.isDefined)) {
            exportData.setDomains(new Domains)
            exportData.getDomains.getDomain.add(domainExportInfo.get.exportedDomain.get)
            communityData.setDomain(domainExportInfo.get.exportedDomain.get)
          }
        }
        exportData.setCommunities(new com.gitb.xml.export.Communities)
        exportData.getCommunities.getCommunity.add(communityData)
        // Community basic info.
        communityData.setId(toId(idSequence.next()))
        communityData.setShortName(community.get.shortname)
        communityData.setFullName(community.get.fullname)
        communityData.setSupportEmail(community.get.supportEmail.orNull)
        communityData.setDescription(community.get.description.orNull)
        communityData.setApiKey(community.get.apiKey)
        communityData.setTags(community.get.tags.orNull)
        // The label of the latest conformance status is not part of the export.
        ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityCommunity, community.get.id).view.filterKeys(_ != DataTranslationManager.FieldLatestStatusLabel).toMap).foreach(communityData.setDataTranslations)
        communityData.setAllowCertificateDownload(community.get.allowCertificateDownload)
        communityData.setAllowCertificateDownloadAnyStatus(community.get.allowCertificateDownloadAnyStatus)
        communityData.setAllowStatementManagement(community.get.allowStatementManagement)
        communityData.setAllowSystemManagement(community.get.allowSystemManagement)
        communityData.setAllowPostTestOrganisationUpdates(community.get.allowPostTestOrganisationUpdates)
        communityData.setAllowPostTestSystemUpdates(community.get.allowPostTestSystemUpdates)
        communityData.setAllowPostTestStatementUpdates(community.get.allowPostTestStatementUpdates)
        communityData.setAllowAutomationApi(community.get.allowAutomationApi)
        communityData.setAllowCommunityView(community.get.allowCommunityView)
        communityData.setAllowUserManagement(community.get.allowUserManagement)
        communityData.setAllowXmlReports(community.get.allowXmlReports)
        communityData.setAllowObsoleteSessionDeletion(community.get.allowObsoleteSessionDeletion)
        communityData.setAllowAdminSenderNames(community.get.allowAdminSenderNames)
        communityData.setAllowOrganisationSenderNames(community.get.allowOrganisationSenderNames)
        communityData.setAllowInternalMessages(community.get.allowInternalMessages)
        communityData.setAllowSessionComments(community.get.allowSessionComments)
        communityData.setAllowOrganisationMessages(community.get.allowOrganisationMessages)
        communityData.setInteractionNotification(community.get.interactionNotification)
        // Additional languages enabled for the community (only recorded if there are any).
        // Also those currently not available are exported, as for data translations.
        CommunityLanguages.recorded(community.get.languages).foreach(language => communityData.getLanguages.add(language))
        // User preference defaults.
        communityData.setDefaultUserPreferences(new com.gitb.xml.export.UserPreferences)
        communityData.getDefaultUserPreferences.setMenuCollapsed(data.userPreferences.menuCollapsed)
        communityData.getDefaultUserPreferences.setStatementsCollapsed(data.userPreferences.statementsCollapsed)
        communityData.getDefaultUserPreferences.setPageSize(BigInteger.valueOf(data.userPreferences.pageSize))
        communityData.getDefaultUserPreferences.setHomePageType(toExportedHomePageType(data.userPreferences.homePageType))
        communityData.getDefaultUserPreferences.setOwnSessions(data.userPreferences.ownSessions)
        communityData.getDefaultUserPreferences.setAllSessions(data.userPreferences.allSessions)
        communityData.getDefaultUserPreferences.setStatementsListView(data.userPreferences.statementsListView)
        communityData.getDefaultUserPreferences.setMessagesSplitView(data.userPreferences.messagesSplitView)
        // Self registration information.
        communityData.setSelfRegistrationSettings(new SelfRegistrationSettings)
        SelfRegistrationType.apply(community.get.selfRegType) match {
          case SelfRegistrationType.NotSupported => communityData.getSelfRegistrationSettings.setMethod(SelfRegistrationMethod.NOT_SUPPORTED)
          case SelfRegistrationType.PublicListing => communityData.getSelfRegistrationSettings.setMethod(SelfRegistrationMethod.PUBLIC)
          case SelfRegistrationType.PublicListingWithToken => communityData.getSelfRegistrationSettings.setMethod(SelfRegistrationMethod.PUBLIC_WITH_TOKEN)
          case SelfRegistrationType.Token => communityData.getSelfRegistrationSettings.setMethod(SelfRegistrationMethod.TOKEN)
        }
        communityData.getSelfRegistrationSettings.setNotifications(community.get.selfRegNotification)
        communityData.getSelfRegistrationSettings.setToken(community.get.selfRegToken.orNull)
        communityData.getSelfRegistrationSettings.setTokenHelpText(community.get.selfRegTokenHelpText.orNull)
        SelfRegistrationRestriction.apply(community.get.selfRegRestriction) match {
          case SelfRegistrationRestriction.NoRestriction => communityData.getSelfRegistrationSettings.setRestriction(com.gitb.xml.export.SelfRegistrationRestriction.NO_RESTRICTION)
          case SelfRegistrationRestriction.UserEmail => communityData.getSelfRegistrationSettings.setRestriction(com.gitb.xml.export.SelfRegistrationRestriction.USER_EMAIL)
          case SelfRegistrationRestriction.UserEmailDomain => communityData.getSelfRegistrationSettings.setRestriction(com.gitb.xml.export.SelfRegistrationRestriction.USER_EMAIL_DOMAIN)
        }
        communityData.getSelfRegistrationSettings.setForceTemplateSelection(community.get.selfRegForceTemplateSelection)
        communityData.getSelfRegistrationSettings.setForceRequiredProperties(community.get.selfRegForceRequiredProperties)
        communityData.getSelfRegistrationSettings.setAllowOrganisationTokens(community.get.selfRegAllowOrganisationTokens)
        communityData.getSelfRegistrationSettings.setAllowOrganisationTokenManagement(community.get.selfRegAllowOrganisationTokenManagement)
        communityData.getSelfRegistrationSettings.setForceOrganisationTokenInput(community.get.selfRegForceOrganisationTokenInput)
        communityData.getSelfRegistrationSettings.setJoinExisting(community.get.selfRegJoinExisting)
        communityData.getSelfRegistrationSettings.setJoinAsAdmin(community.get.selfRegJoinAsAdmin)
        // Administrators.
        if (exportSettings.communityAdministrators) {
          val administrators = data.administrators.get
          if (administrators.nonEmpty) {
            communityData.setAdministrators(new CommunityAdministrators)
            administrators.foreach { user =>
              val exportedAdmin = new CommunityAdministrator
              populateExportedUser(idSequence.next(), user, exportedAdmin, exportSettings.encryptionKey, Some(data))
              communityData.getAdministrators.getAdministrator.add(exportedAdmin)
              exportedUserMap += (user.id -> exportedAdmin.getId)
            }
          }
        }
        // Certificate settings.
        if (exportSettings.certificateSettings) {
          // Conformance statement certificate.
          val certificateSettings = data.statementCertificateSettings.get
          if (certificateSettings.isDefined) {
            communityData.setConformanceCertificateSettings(new ConformanceCertificateSettings)
            communityData.getConformanceCertificateSettings.setAddTitle(certificateSettings.get.includeTitle)
            communityData.getConformanceCertificateSettings.setAddDetails(certificateSettings.get.includeDetails)
            communityData.getConformanceCertificateSettings.setAddMessage(certificateSettings.get.includeMessage)
            communityData.getConformanceCertificateSettings.setAddTestCases(certificateSettings.get.includeTestCases)
            communityData.getConformanceCertificateSettings.setAddTestDetails(certificateSettings.get.includeTestDetails)
            communityData.getConformanceCertificateSettings.setAddOptionalTests(certificateSettings.get.includeOptionalTests)
            communityData.getConformanceCertificateSettings.setAddResultOverview(certificateSettings.get.includeTestStatus)
            communityData.getConformanceCertificateSettings.setAddSignature(certificateSettings.get.includeSignature)
            communityData.getConformanceCertificateSettings.setAddPageNumbers(certificateSettings.get.includePageNumbers)
            communityData.getConformanceCertificateSettings.setMessage(certificateSettings.get.message.orNull)
            communityData.getConformanceCertificateSettings.setTitle(certificateSettings.get.title.orNull)
            ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityConformanceCertificate, community.get.id)).foreach(communityData.getConformanceCertificateSettings.setDataTranslations)
          }
          // Conformance overview certificate.
          val certificateOverviewSettings = data.overviewCertificateSettings.get
          if (certificateOverviewSettings.isDefined) {
            communityData.setConformanceOverviewCertificateSettings(new ConformanceOverviewCertificateSettings)
            ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityConformanceOverviewCertificate, community.get.id)).foreach(communityData.getConformanceOverviewCertificateSettings.setDataTranslations)
            communityData.getConformanceOverviewCertificateSettings.setAddTitle(certificateOverviewSettings.get.settings.includeTitle)
            communityData.getConformanceOverviewCertificateSettings.setAddDetails(certificateOverviewSettings.get.settings.includeDetails)
            communityData.getConformanceOverviewCertificateSettings.setAddMessage(certificateOverviewSettings.get.settings.includeMessage)
            communityData.getConformanceOverviewCertificateSettings.setAddStatementList(certificateOverviewSettings.get.settings.includeStatements)
            communityData.getConformanceOverviewCertificateSettings.setAddStatementDetails(certificateOverviewSettings.get.settings.includeStatementDetails)
            communityData.getConformanceOverviewCertificateSettings.setAddTestDetails(certificateOverviewSettings.get.settings.includeTestDetails)
            communityData.getConformanceOverviewCertificateSettings.setAddOptionalTests(certificateOverviewSettings.get.settings.includeOptionalTests)
            communityData.getConformanceOverviewCertificateSettings.setAddResultOverview(certificateOverviewSettings.get.settings.includeStatementStatus)
            communityData.getConformanceOverviewCertificateSettings.setAddSignature(certificateOverviewSettings.get.settings.includeSignature)
            communityData.getConformanceOverviewCertificateSettings.setAddPageNumbers(certificateOverviewSettings.get.settings.includePageNumbers)
            communityData.getConformanceOverviewCertificateSettings.setEnableAggregateLevel(certificateOverviewSettings.get.settings.enableAllLevel)
            communityData.getConformanceOverviewCertificateSettings.setEnableDomainLevel(certificateOverviewSettings.get.settings.enableDomainLevel)
            communityData.getConformanceOverviewCertificateSettings.setEnableSpecificationGroupLevel(certificateOverviewSettings.get.settings.enableGroupLevel)
            communityData.getConformanceOverviewCertificateSettings.setEnableSpecificationLevel(certificateOverviewSettings.get.settings.enableSpecificationLevel)
            communityData.getConformanceOverviewCertificateSettings.setTitle(certificateOverviewSettings.get.settings.title.orNull)
            // Messages.
            if (certificateOverviewSettings.get.messages.nonEmpty) {
              val messages = new ConformanceOverviewCertificateMessages
              certificateOverviewSettings.get.messages.foreach { message =>
                val exportedMessage = new com.gitb.xml.export.ConformanceOverviewCertificateMessage
                exportedMessage.setMessage(message.message)
                ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityConformanceOverviewCertificateMessage, message.id)).foreach(exportedMessage.setDataTranslations)
                var includeInExport = false
                OverviewLevelType.apply(message.messageType) match {
                  case OverviewLevelType.OrganisationLevel =>
                    exportedMessage.setMessageType(com.gitb.xml.export.ConformanceOverviewCertificateMessageType.ALL)
                    includeInExport = true
                  case OverviewLevelType.DomainLevel =>
                    exportedMessage.setMessageType(com.gitb.xml.export.ConformanceOverviewCertificateMessageType.DOMAIN)
                    if (message.domain.isDefined) {
                      if (domainExportInfo.isDefined && domainExportInfo.get.exportedDomain.isDefined) {
                        exportedMessage.setIdentifier(domainExportInfo.get.exportedDomain.get)
                        includeInExport = true
                      }
                    } else {
                      includeInExport = true
                    }
                  case OverviewLevelType.SpecificationGroupLevel =>
                    exportedMessage.setMessageType(com.gitb.xml.export.ConformanceOverviewCertificateMessageType.SPECIFICATION_GROUP)
                    if (message.group.isDefined) {
                      if (domainExportInfo.isDefined && domainExportInfo.get.exportedSpecificationGroupMap.contains(message.group.get)) {
                        exportedMessage.setIdentifier(domainExportInfo.get.exportedSpecificationGroupMap(message.group.get))
                        includeInExport = true
                      }
                    } else {
                      includeInExport = true
                    }
                  case OverviewLevelType.SpecificationLevel =>
                    exportedMessage.setMessageType(com.gitb.xml.export.ConformanceOverviewCertificateMessageType.SPECIFICATION)
                    if (message.specification.isDefined) {
                      if (domainExportInfo.isDefined && domainExportInfo.get.exportedSpecificationMap.contains(message.specification.get)) {
                        exportedMessage.setIdentifier(domainExportInfo.get.exportedSpecificationMap(message.specification.get))
                        includeInExport = true
                      }
                    } else {
                      includeInExport = true
                    }
                }
                if (includeInExport) {
                  messages.getMessage.add(exportedMessage)
                }
              }
              if (!messages.getMessage.isEmpty) {
                communityData.getConformanceOverviewCertificateSettings.setMessages(messages)
              }
            }
          }
          // Conformance statement documentation report.
          val statementDocumentationReportSettings = data.statementDocumentationReportSettings.get
          if (statementDocumentationReportSettings.isDefined) {
            communityData.setConformanceStatementDocumentationReportSettings(new com.gitb.xml.export.ConformanceStatementDocumentationReportSettings)
            communityData.getConformanceStatementDocumentationReportSettings.setEnabled(statementDocumentationReportSettings.get.enabled)
            communityData.getConformanceStatementDocumentationReportSettings.setAddOverview(statementDocumentationReportSettings.get.includeOverview)
            communityData.getConformanceStatementDocumentationReportSettings.setAddStatementDocumentation(statementDocumentationReportSettings.get.includeStatementDocumentation)
            communityData.getConformanceStatementDocumentationReportSettings.setAddTestCaseListing(statementDocumentationReportSettings.get.includeTestCaseListing)
            communityData.getConformanceStatementDocumentationReportSettings.setAddTestSuiteDocumentation(statementDocumentationReportSettings.get.includeTestSuiteDocumentation)
            communityData.getConformanceStatementDocumentationReportSettings.setAddTestCaseDocumentation(statementDocumentationReportSettings.get.includeTestCaseDocumentation)
            communityData.getConformanceStatementDocumentationReportSettings.setAddSignature(statementDocumentationReportSettings.get.includeSignature)
          }
          // Signature settings.
          val keystore = data.keystore.get
          if (keystore.isDefined) {
            communityData.setSignatureSettings(new SignatureSettings)
            val keystoreExtension = keystore.get.keystoreType match {
              case "PKCS_12" => ".p12"
              case "JCEKS" => ".jceks"
              case _ => ".jks"
            }
            communityData.getSignatureSettings.setKeystoreFile(files.base64(ExportArchiveFiles.FOLDER_KEYSTORES, community.get.shortname + keystoreExtension, keystore.get.keystoreFile))
            // These values are stored encrypted using the master password that is unique per instance.
            communityData.getSignatureSettings.setKeyPassword(encryptText(Some(keystore.get.keyPassword), isAlreadyEncrypted = true, exportSettings.encryptionKey))
            communityData.getSignatureSettings.setKeystorePassword(encryptText(Some(keystore.get.keystorePassword), isAlreadyEncrypted = true, exportSettings.encryptionKey))
            keystore.get.keystoreType match {
              case "PKCS_12" => communityData.getSignatureSettings.setKeystoreType(KeystoreType.PKCS_12)
              case "JCEKS" => communityData.getSignatureSettings.setKeystoreType(KeystoreType.JCEKS)
              case _ => communityData.getSignatureSettings.setKeystoreType(KeystoreType.JKS)
            }
          }
          // Report stylesheets.
          if (repositoryUtils.hasCommunityReportStylesheets(communityId)) {
            communityData.setReportStylesheets(new CommunityReportStylesheets)
            val stylesheetFolder = files.folder(("stylesheets", communityId), ExportArchiveFiles.FOLDER_STYLESHEETS, community.get.shortname)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.ConformanceOverviewCertificate, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.ConformanceStatementCertificate, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.ConformanceOverviewReport, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.ConformanceStatementReport, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.TestCaseReport, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.TestStepReport, communityData.getReportStylesheets, files, stylesheetFolder)
            addCommunityStylesheetToExport(communityId, models.Enums.ReportType.ConformanceStatementDocumentationReport, communityData.getReportStylesheets, files, stylesheetFolder)
          }
          // Report settings.
          val reportSettings = data.reportSettings.get
          if (reportSettings.nonEmpty) {
            communityData.setReportSettings(new com.gitb.xml.export.CommunityReportSettings)
            reportSettings.foreach { setting =>
              communityData.getReportSettings.getReportSetting.add(toExportedReportSetting(setting))
            }
          }
        }
        // Configuration property documentation (always included regardless of the customProperties setting).
        communityData.setOrganisationPropertyDocumentation(data.organisationPropertyDocumentation.orNull)
        communityData.setSystemPropertyDocumentation(data.systemPropertyDocumentation.orNull)
        // Custom member properties.
        val exportedOrganisationPropertyMap: mutable.Map[Long, OrganisationProperty] = mutable.Map()
        val exportedSystemPropertyMap: mutable.Map[Long, SystemProperty] = mutable.Map()
        if (exportSettings.customProperties) {
          val organisationProperties = data.organisationProperties.get
          if (organisationProperties.nonEmpty) {
            communityData.setOrganisationProperties(new OrganisationProperties)
            organisationProperties.foreach { property =>
              val exportedProperty = new OrganisationProperty()
              exportedProperty.setId(toId(idSequence.next()))
              exportedProperty.setLabel(property.name)
              exportedProperty.setName(property.testKey)
              exportedProperty.setDescription(property.description.orNull)
              exportedProperty.setType(propertyTypeForExport(property.kind))
              exportedProperty.setRequired(property.use.equals("R"))
              exportedProperty.setEditable(!property.adminOnly)
              exportedProperty.setInExports(property.inExports)
              exportedProperty.setInTests(!property.notForTests)
              exportedProperty.setInSelfRegistration(property.inSelfRegistration)
              exportedProperty.setHidden(property.hidden)
              exportedProperty.setAllowedValues(property.allowedValues.orNull)
              exportedProperty.setDisplayOrder(property.displayOrder)
              exportedProperty.setDependsOn(property.dependsOn.orNull)
              exportedProperty.setDependsOnValue(property.dependsOnValue.orNull)
              exportedProperty.setDefaultValue(property.defaultValue.orNull)
              ExportTranslations.toXml(propertyTranslationsOf(data.translations, DataTranslationManager.EntityOrganisationParameter, property.id, property.allowedValues)).foreach(exportedProperty.setDataTranslations)
              communityData.getOrganisationProperties.getProperty.add(exportedProperty)
              exportedOrganisationPropertyMap += (property.id -> exportedProperty)
            }
          }
          val systemProperties = data.systemProperties.get
          if (systemProperties.nonEmpty) {
            communityData.setSystemProperties(new SystemProperties)
            systemProperties.foreach { property =>
              val exportedProperty = new SystemProperty()
              exportedProperty.setId(toId(idSequence.next()))
              exportedProperty.setLabel(property.name)
              exportedProperty.setName(property.testKey)
              exportedProperty.setDescription(property.description.orNull)
              exportedProperty.setType(propertyTypeForExport(property.kind))
              exportedProperty.setRequired(property.use.equals("R"))
              exportedProperty.setEditable(!property.adminOnly)
              exportedProperty.setInExports(property.inExports)
              exportedProperty.setInTests(!property.notForTests)
              exportedProperty.setHidden(property.hidden)
              exportedProperty.setAllowedValues(property.allowedValues.orNull)
              exportedProperty.setDisplayOrder(property.displayOrder)
              exportedProperty.setDependsOn(property.dependsOn.orNull)
              exportedProperty.setDependsOnValue(property.dependsOnValue.orNull)
              exportedProperty.setDefaultValue(property.defaultValue.orNull)
              ExportTranslations.toXml(propertyTranslationsOf(data.translations, DataTranslationManager.EntitySystemParameter, property.id, property.allowedValues)).foreach(exportedProperty.setDataTranslations)
              communityData.getSystemProperties.getProperty.add(exportedProperty)
              exportedSystemPropertyMap += (property.id -> exportedProperty)
            }
          }
        }
        // Custom labels.
        if (exportSettings.customLabels) {
          val labels = data.labels.get
          if (labels.nonEmpty) {
            communityData.setCustomLabels(new CustomLabels())
            labels.foreach { label =>
              val exportedLabel = new CustomLabel()
              LabelType.apply(label.labelType) match {
                case LabelType.Domain => exportedLabel.setLabelType(CustomLabelType.DOMAIN)
                case LabelType.Specification => exportedLabel.setLabelType(CustomLabelType.SPECIFICATION)
                case LabelType.Actor => exportedLabel.setLabelType(CustomLabelType.ACTOR)
                case LabelType.Endpoint => exportedLabel.setLabelType(CustomLabelType.ENDPOINT)
                case LabelType.Organisation => exportedLabel.setLabelType(CustomLabelType.ORGANISATION)
                case LabelType.System => exportedLabel.setLabelType(CustomLabelType.SYSTEM)
                case LabelType.SpecificationInGroup => exportedLabel.setLabelType(CustomLabelType.SPECIFICATION_IN_GROUP)
                case LabelType.SpecificationGroup => exportedLabel.setLabelType(CustomLabelType.SPECIFICATION_GROUP)
              }
              exportedLabel.setId(toId(idSequence.next()))
              exportedLabel.setFixedCasing(label.fixedCase)
              exportedLabel.setSingularForm(label.singularForm)
              exportedLabel.setPluralForm(label.pluralForm)
              if (label.language.nonEmpty) {
                // Labels for all languages have no language.
                exportedLabel.setLanguage(label.language)
              }
              communityData.getCustomLabels.getLabel.add(exportedLabel)
            }
          }
        }
        // Landing pages.
        val exportedLandingPageMap: mutable.Map[Long, com.gitb.xml.export.LandingPage] = mutable.Map()
        if (exportSettings.landingPages) {
          val richContents = data.landingPages.get
          if (richContents.nonEmpty) {
            communityData.setLandingPages(new com.gitb.xml.export.LandingPages)
            richContents.foreach { content =>
              val exportedContent = toExportedLandingPage(idSequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_COMMUNITY)
              communityData.getLandingPages.getLandingPage.add(exportedContent)
              exportedLandingPageMap += (content.id -> exportedContent)
            }
          }
        }
        // Legal notices.
        val exportedLegalNoticeMap: mutable.Map[Long, com.gitb.xml.export.LegalNotice] = mutable.Map()
        if (exportSettings.legalNotices) {
          val richContents = data.legalNotices.get
          if (richContents.nonEmpty) {
            communityData.setLegalNotices(new com.gitb.xml.export.LegalNotices)
            richContents.foreach { content =>
              val exportedContent = toExportedLegalNotice(idSequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_COMMUNITY)
              communityData.getLegalNotices.getLegalNotice.add(exportedContent)
              exportedLegalNoticeMap += (content.id -> exportedContent)
            }
          }
        }
        // Error templates.
        val exportedErrorTemplateMap: mutable.Map[Long, com.gitb.xml.export.ErrorTemplate] = mutable.Map()
        if (exportSettings.errorTemplates) {
          val richContents = data.errorTemplates.get
          if (richContents.nonEmpty) {
            communityData.setErrorTemplates(new com.gitb.xml.export.ErrorTemplates)
            richContents.foreach { content =>
              val exportedContent = toExportedErrorTemplate(idSequence.next(), content, translationsOf(data.translations, DataTranslationManager.EntityCustomContent, content.id), files, ExportArchiveFiles.FOLDER_CONTENT_COMMUNITY)
              communityData.getErrorTemplates.getErrorTemplate.add(exportedContent)
              exportedErrorTemplateMap += (content.id -> exportedContent)
            }
          }
        }
        // Triggers
        if (exportSettings.triggers) {
          val triggers = data.triggers.get
          if (triggers.nonEmpty) {
            communityData.setTriggers(new com.gitb.xml.export.Triggers)
            triggers.foreach { trigger =>
              val exportedTrigger = new com.gitb.xml.export.Trigger
              exportedTrigger.setId(toId(idSequence.next()))
              exportedTrigger.setName(trigger.trigger.name)
              exportedTrigger.setDescription(trigger.trigger.description.orNull)
              exportedTrigger.setActive(trigger.trigger.active)
              exportedTrigger.setUrl(trigger.trigger.url)
              exportedTrigger.setOperation(trigger.trigger.operation.orNull)
              models.Enums.TriggerEventType.apply(trigger.trigger.eventType) match {
                case models.Enums.TriggerEventType.OrganisationCreated => exportedTrigger.setEventType(TriggerEventType.ORGANISATION_CREATED)
                case models.Enums.TriggerEventType.OrganisationUpdated => exportedTrigger.setEventType(TriggerEventType.ORGANISATION_UPDATED)
                case models.Enums.TriggerEventType.SystemCreated => exportedTrigger.setEventType(TriggerEventType.SYSTEM_CREATED)
                case models.Enums.TriggerEventType.SystemUpdated => exportedTrigger.setEventType(TriggerEventType.SYSTEM_UPDATED)
                case models.Enums.TriggerEventType.ConformanceStatementCreated => exportedTrigger.setEventType(TriggerEventType.CONFORMANCE_STATEMENT_CREATED)
                case models.Enums.TriggerEventType.ConformanceStatementUpdated => exportedTrigger.setEventType(TriggerEventType.CONFORMANCE_STATEMENT_UPDATED)
                case models.Enums.TriggerEventType.TestSessionSucceeded => exportedTrigger.setEventType(TriggerEventType.TEST_SESSION_SUCCEEDED)
                case models.Enums.TriggerEventType.TestSessionFailed => exportedTrigger.setEventType(TriggerEventType.TEST_SESSION_FAILED)
                case models.Enums.TriggerEventType.ConformanceStatementSucceeded => exportedTrigger.setEventType(TriggerEventType.CONFORMANCE_STATEMENT_SUCCEEDED)
                case models.Enums.TriggerEventType.TestSessionStarted => exportedTrigger.setEventType(TriggerEventType.TEST_SESSION_STARTED)
              }
              models.Enums.TriggerServiceType.apply(trigger.trigger.serviceType) match {
                case models.Enums.TriggerServiceType.GitbSoap => exportedTrigger.setServiceType(TriggerServiceType.GITB)
                case models.Enums.TriggerServiceType.GitbRest => exportedTrigger.setServiceType(TriggerServiceType.GITB_REST)
                case models.Enums.TriggerServiceType.Json => exportedTrigger.setServiceType(TriggerServiceType.JSON)
              }
              if (trigger.data.isDefined && trigger.data.get.nonEmpty) {
                exportedTrigger.setDataItems(new TriggerDataItems)
                trigger.data.get.foreach { dataItem =>
                  val dataType = models.Enums.TriggerDataType.apply(dataItem.dataType)
                  // Check to ensure we have the dependent properties exported (if applicable).
                  if ((dataType != models.Enums.TriggerDataType.OrganisationParameter && dataType != models.Enums.TriggerDataType.SystemParameter && dataType != models.Enums.TriggerDataType.DomainParameter) ||
                    ((dataType == models.Enums.TriggerDataType.OrganisationParameter || dataType == models.Enums.TriggerDataType.SystemParameter) && exportSettings.customProperties) ||
                    (dataType == models.Enums.TriggerDataType.DomainParameter && exportSettings.domain && exportSettings.domainParameters) ||
                    (dataType == models.Enums.TriggerDataType.StatementParameter && exportSettings.endpoints)
                  ) {
                    var addItem = true
                    val exportedDataItem = new TriggerDataItem
                    exportedDataItem.setId(toId(idSequence.next()))
                    dataType match {
                      case models.Enums.TriggerDataType.Community => exportedDataItem.setDataType(TriggerDataType.COMMUNITY)
                      case models.Enums.TriggerDataType.Organisation => exportedDataItem.setDataType(TriggerDataType.ORGANISATION)
                      case models.Enums.TriggerDataType.System => exportedDataItem.setDataType(TriggerDataType.SYSTEM)
                      case models.Enums.TriggerDataType.Specification => exportedDataItem.setDataType(TriggerDataType.SPECIFICATION)
                      case models.Enums.TriggerDataType.Actor => exportedDataItem.setDataType(TriggerDataType.ACTOR)
                      case models.Enums.TriggerDataType.TestSession => exportedDataItem.setDataType(TriggerDataType.TEST_SESSION)
                      case models.Enums.TriggerDataType.TestReport => exportedDataItem.setDataType(TriggerDataType.TEST_REPORT)
                      case models.Enums.TriggerDataType.OrganisationParameter =>
                        if (exportedOrganisationPropertyMap.contains(dataItem.dataId)) {
                          exportedDataItem.setDataType(TriggerDataType.ORGANISATION_PARAMETER)
                          exportedDataItem.setData(exportedOrganisationPropertyMap(dataItem.dataId))
                        } else {
                          addItem = false
                        }
                      case models.Enums.TriggerDataType.SystemParameter =>
                        if (exportedSystemPropertyMap.contains(dataItem.dataId)) {
                          exportedDataItem.setDataType(TriggerDataType.SYSTEM_PARAMETER)
                          exportedDataItem.setData(exportedSystemPropertyMap(dataItem.dataId))
                        } else {
                          addItem = false
                        }
                      case models.Enums.TriggerDataType.DomainParameter =>
                        if (domainExportInfo.isDefined && domainExportInfo.get.exportedDomainParameterMap.contains(dataItem.dataId)) {
                          exportedDataItem.setDataType(TriggerDataType.DOMAIN_PARAMETER)
                          exportedDataItem.setData(domainExportInfo.get.exportedDomainParameterMap(dataItem.dataId))
                        } else {
                          addItem = false
                        }
                      case models.Enums.TriggerDataType.StatementParameter =>
                        if (domainExportInfo.isDefined && domainExportInfo.get.exportedEndpointParameterMap.contains(dataItem.dataId)) {
                          exportedDataItem.setDataType(TriggerDataType.STATEMENT_PARAMETER)
                          exportedDataItem.setData(domainExportInfo.get.exportedEndpointParameterMap(dataItem.dataId))
                        } else {
                          addItem = false
                        }
                    }
                    if (addItem) {
                      exportedTrigger.getDataItems.getTriggerDataItem.add(exportedDataItem)
                    }
                  }
                }
                if (exportedTrigger.getDataItems != null && exportedTrigger.getDataItems.getTriggerDataItem.isEmpty) {
                  exportedTrigger.setDataItems(null)
                }
              }
              if (trigger.fireExpressions.isDefined && trigger.fireExpressions.get.nonEmpty) {
                exportedTrigger.setFireExpressions(new TriggerFireExpressions)
                trigger.fireExpressions.get.foreach { expression =>
                  val exportedFireExpression = new com.gitb.xml.export.TriggerFireExpression
                  exportedFireExpression.setId(toId(idSequence.next()))
                  exportedFireExpression.setExpression(expression.expression)
                  models.Enums.TriggerFireExpressionType.apply(expression.expressionType) match {
                    case models.Enums.TriggerFireExpressionType.TestCaseIdentifier => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.TEST_CASE_IDENTIFIER)
                    case models.Enums.TriggerFireExpressionType.TestSuiteIdentifier => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.TEST_SUITE_IDENTIFIER)
                    case models.Enums.TriggerFireExpressionType.ActorIdentifier => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.ACTOR_IDENTIFIER)
                    case models.Enums.TriggerFireExpressionType.SpecificationName => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.SPECIFICATION_NAME)
                    case models.Enums.TriggerFireExpressionType.SystemName => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.SYSTEM_NAME)
                    case models.Enums.TriggerFireExpressionType.OrganisationName => exportedFireExpression.setExpressionType(com.gitb.xml.export.TriggerFireExpressionType.ORGANISATION_NAME)
                  }
                  exportedFireExpression.setNotMatch(expression.notMatch)
                  exportedTrigger.getFireExpressions.getTriggerFireExpression.add(exportedFireExpression)
                }
              }
              communityData.getTriggers.getTrigger.add(exportedTrigger)
            }
          }
        }
        // Test flags
        if (exportSettings.testFlags) {
          val testFlags = data.testFlags.get
          if (testFlags.nonEmpty) {
            communityData.setTestFlags(new com.gitb.xml.export.TestFlags)
            testFlags.foreach { testFlag =>
              val exportedTestFlag = new com.gitb.xml.export.TestFlag
              exportedTestFlag.setId(toId(idSequence.next()))
              exportedTestFlag.setName(testFlag.name)
              exportedTestFlag.setDescription(testFlag.description.orNull)
              exportedTestFlag.setColour(testFlag.colour)
              exportedTestFlag.setPublicName(testFlag.publicName.orNull)
              exportedTestFlag.setPublicColour(testFlag.publicColour.orNull)
              exportedTestFlag.setAdminOnly(testFlag.adminOnly)
              exportedTestFlag.setHasConformancePriority(testFlag.hasConformancePriority)
              exportedTestFlag.setDisplayOrder(testFlag.displayOrder.toInt)
              ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityTestFlag, testFlag.id)).foreach(exportedTestFlag.setDataTranslations)
              communityData.getTestFlags.getTestFlag.add(exportedTestFlag)
            }
          }
        }
        // Resources
        if (exportSettings.resources) {
          val resources = data.resources.get
          if (resources.nonEmpty) {
            communityData.setResources(new com.gitb.xml.export.CommunityResources)
            resources.foreach { resource =>
              communityData.getResources.getResource.add(toExportedCommunityResource(resource, idSequence, files, ExportArchiveFiles.FOLDER_RESOURCES_COMMUNITY))
            }
          }
        }
        // Organisations.
        if (exportSettings.organisations) {
          val organisations = data.organisations.get
          if (organisations.nonEmpty) {
            communityData.setOrganisations(new Organisations)
            organisations.foreach { organisation =>
              val exportedOrganisation = new Organisation
              exportedOrganisation.setId(toId(idSequence.next()))
              require(!organisation.adminOrganization, "The community's admin organisation should not be exportable")
              exportedOrganisation.setAdmin(organisation.adminOrganization)
              exportedOrganisation.setShortName(organisation.shortname)
              exportedOrganisation.setFullName(organisation.fullname)
              exportedOrganisation.setTemplate(organisation.template)
              exportedOrganisation.setTemplateName(organisation.templateName.orNull)
              exportedOrganisation.setApiKey(organisation.apiKey.orNull)
              exportedOrganisation.setSelfRegistrationToken(organisation.selfRegToken.orNull)
              exportedOrganisation.setSelfRegDefault(organisation.selfRegDefault)
              if (organisation.template) {
                ExportTranslations.toXml(translationsOf(data.translations, DataTranslationManager.EntityOrganisationTemplate, organisation.id)).foreach(exportedOrganisation.setDataTranslations)
              }
              if (exportSettings.organisationUsers && !organisation.adminOrganization && data.organisationUserMap.get.contains(organisation.id)) {
                exportedOrganisation.setUsers(new com.gitb.xml.export.Users)
                data.organisationUserMap.get(organisation.id).foreach { user =>
                  val exportedUser = new OrganisationUser
                  populateExportedUser(idSequence.next(), user, exportedUser, exportSettings.encryptionKey, Some(data))
                  exportedUserMap += (user.id -> exportedUser.getId)
                  UserRole.apply(user.role) match {
                    case UserRole.VendorAdmin => exportedUser.setRole(OrganisationRoleType.ORGANISATION_ADMIN)
                    case _ => exportedUser.setRole(OrganisationRoleType.ORGANISATION_USER)
                  }
                  exportedOrganisation.getUsers.getUser.add(exportedUser)
                }
              }
              if (exportSettings.landingPages && organisation.landingPage.isDefined) {
                exportedOrganisation.setLandingPage(exportedLandingPageMap(organisation.landingPage.get))
              }
              if (exportSettings.legalNotices && organisation.legalNotice.isDefined) {
                exportedOrganisation.setLegalNotice(exportedLegalNoticeMap(organisation.legalNotice.get))
              }
              if (exportSettings.errorTemplates && organisation.errorTemplate.isDefined) {
                exportedOrganisation.setErrorTemplate(exportedErrorTemplateMap(organisation.errorTemplate.get))
              }
              // Organisation property values.
              if (exportSettings.customProperties && exportSettings.organisationPropertyValues && data.organisationParameterValueMap.get.contains(organisation.id)) {
                exportedOrganisation.setPropertyValues(new OrganisationPropertyValues)
                data.organisationParameterValueMap.get(organisation.id).foreach { parameter =>
                  val exportedProperty = new OrganisationPropertyValue
                  exportedProperty.setId(toId(idSequence.next()))
                  exportedProperty.setProperty(exportedOrganisationPropertyMap(parameter.parameter))
                  if (exportedProperty.getProperty.getType == PropertyType.SECRET) {
                    exportedProperty.setValue(encryptText(Some(parameter.value), isAlreadyEncrypted = true, exportSettings.encryptionKey))
                  } else if (exportedProperty.getProperty.getType == PropertyType.BINARY) {
                    val folder = files.folder(("organisationProperties", organisation.id), ExportArchiveFiles.FOLDER_PROPERTIES_ORGANISATION, organisation.shortname)
                    exportedProperty.setValueFile(binaryValueFile(files, folder, exportedProperty.getProperty.getName, repositoryUtils.getOrganisationPropertyFile(parameter.parameter, organisation.id), parameter.contentType))
                  } else {
                    exportedProperty.setValue(parameter.value)
                  }
                  exportedOrganisation.getPropertyValues.getProperty.add(exportedProperty)
                }
              }
              // Systems.
              if (exportSettings.systems && data.organisationSystemMap.get.contains(organisation.id)) {
                exportedOrganisation.setSystems(new com.gitb.xml.export.Systems)
                data.organisationSystemMap.get(organisation.id).foreach { system =>
                  val exportedSystem = new com.gitb.xml.export.System
                  exportedSystem.setId(toId(idSequence.next()))
                  exportedSystem.setShortName(system.shortname)
                  exportedSystem.setFullName(system.fullname)
                  exportedSystem.setDescription(system.description.orNull)
                  exportedSystem.setVersion(system.version.orNull)
                  exportedSystem.setApiKey(system.apiKey)
                  exportedSystem.setBadgeKey(system.badgeKey)
                  // System property values.
                  if (exportSettings.customProperties && exportSettings.systemPropertyValues && data.systemParameterValueMap.get.contains(system.id)) {
                    exportedSystem.setPropertyValues(new SystemPropertyValues)
                    data.systemParameterValueMap.get(system.id).foreach { parameter =>
                      val exportedProperty = new SystemPropertyValue
                      exportedProperty.setId(toId(idSequence.next()))
                      exportedProperty.setProperty(exportedSystemPropertyMap(parameter.parameter))
                      if (exportedProperty.getProperty.getType == PropertyType.SECRET) {
                        exportedProperty.setValue(encryptText(Some(parameter.value), isAlreadyEncrypted = true, exportSettings.encryptionKey))
                      } else if (exportedProperty.getProperty.getType == PropertyType.BINARY) {
                        val organisationFolder = files.folder(("systemPropertiesOrganisation", organisation.id), ExportArchiveFiles.FOLDER_PROPERTIES_SYSTEM, organisation.shortname)
                        val folder = files.folder(("systemProperties", system.id), organisationFolder, system.shortname)
                        exportedProperty.setValueFile(binaryValueFile(files, folder, exportedProperty.getProperty.getName, repositoryUtils.getSystemPropertyFile(parameter.parameter, system.id), parameter.contentType))
                      } else {
                        exportedProperty.setValue(parameter.value)
                      }
                      exportedSystem.getPropertyValues.getProperty.add(exportedProperty)
                    }
                  }
                  // Conformance statements.
                  if (exportSettings.domain && exportSettings.statements && data.systemStatementsMap.get.contains(system.id) && domainExportInfo.isDefined) {
                    exportedSystem.setStatements(new ConformanceStatements)
                    data.systemStatementsMap.get(system.id).foreach { x =>
                      val exportedStatement = new com.gitb.xml.export.ConformanceStatement
                      exportedStatement.setId(toId(idSequence.next()))
                      exportedStatement.setActor(domainExportInfo.get.exportedActorMap(x._2.id))
                      if (exportSettings.statementConfigurations) {
                        // From the statement's actor get its endpoints.
                        if (domainExportInfo.get.actorEndpointMap.contains(x._2.id)) {
                          domainExportInfo.get.actorEndpointMap(x._2.id).foreach { endpoint =>
                            // For the endpoint get the parameters.
                            if (domainExportInfo.get.endpointParameterMap.contains(endpoint.id)) {
                              domainExportInfo.get.endpointParameterMap(endpoint.id).foreach { parameter =>
                                // Get the system configurations for the parameter.
                                val key = s"${endpoint.actor}_${parameter.endpoint}_${system.id}_${parameter.id}"
                                if (data.systemConfigurationsMap.get.contains(key)) {
                                  if (exportedStatement.getConfigurations == null) {
                                    exportedStatement.setConfigurations(new com.gitb.xml.export.Configurations)
                                  }
                                  data.systemConfigurationsMap.get(key).foreach { config =>
                                    val exportedConfiguration = new com.gitb.xml.export.Configuration
                                    exportedConfiguration.setId(toId(idSequence.next()))
                                    exportedConfiguration.setParameter(domainExportInfo.get.exportedEndpointParameterMap(config.parameter))
                                    if (exportedConfiguration.getParameter.getType == PropertyType.SECRET) {
                                      exportedConfiguration.setValue(encryptText(Some(config.value), isAlreadyEncrypted = true, exportSettings.encryptionKey))
                                    } else if (exportedConfiguration.getParameter.getType == PropertyType.BINARY) {
                                      val organisationFolder = files.folder(("statementPropertiesOrganisation", organisation.id), ExportArchiveFiles.FOLDER_PROPERTIES_STATEMENT, organisation.shortname)
                                      val systemFolder = files.folder(("statementPropertiesSystem", system.id), organisationFolder, system.shortname)
                                      val folder = files.folder(("statementProperties", system.id, x._2.id), systemFolder, x._2.actorId)
                                      exportedConfiguration.setValueFile(binaryValueFile(files, folder, parameter.testKey, repositoryUtils.getStatementParameterFile(config.parameter, config.system), config.contentType))
                                    } else {
                                      exportedConfiguration.setValue(config.value)
                                    }
                                    exportedStatement.getConfigurations.getConfiguration.add(exportedConfiguration)
                                  }
                                }
                              }
                            }
                          }
                        }
                      }
                      exportedSystem.getStatements.getStatement.add(exportedStatement)
                    }
                  }
                  exportedOrganisation.getSystems.getSystem.add(exportedSystem)
                }
              }
              communityData.getOrganisations.getOrganisation.add(exportedOrganisation)
            }
          }
        }
        Future.successful {
          (exportData, exportedUserMap.toMap, idSequence.next())
        }
      }
      // Add system settings as part of the community export.
      result <- {
        val exportSettings = dataResults._2
        if (exportSettings.hasSystemSettings()) {
          exportSystemSettingsInternal(dataResults._1.systemSettings, exportSettings, Some(result._2), Some(result._3), files).map { systemSettingsExportInfo =>
            result._1.setSettings(systemSettingsExportInfo.exportedSettings)
            result._1
          }
        } else {
          Future.successful(result._1)
        }
      }
    } yield result
  }

  private def toExportedReportType(reportType: models.Enums.ReportType.ReportType): com.gitb.xml.export.ReportType = {
    reportType match {
      case models.Enums.ReportType.ConformanceOverviewReport => com.gitb.xml.export.ReportType.CONFORMANCE_OVERVIEW
      case models.Enums.ReportType.ConformanceStatementReport => com.gitb.xml.export.ReportType.CONFORMANCE_STATEMENT
      case models.Enums.ReportType.TestCaseReport => com.gitb.xml.export.ReportType.TEST_CASE
      case models.Enums.ReportType.TestStepReport => com.gitb.xml.export.ReportType.TEST_STEP
      case models.Enums.ReportType.ConformanceOverviewCertificate => com.gitb.xml.export.ReportType.CONFORMANCE_OVERVIEW_CERTIFICATE
      case models.Enums.ReportType.ConformanceStatementCertificate => com.gitb.xml.export.ReportType.CONFORMANCE_STATEMENT_CERTIFICATE
      case models.Enums.ReportType.ConformanceStatementDocumentationReport => com.gitb.xml.export.ReportType.CONFORMANCE_STATEMENT_DOCUMENTATION
      case models.Enums.ReportType.TestSuiteDocumentationReport => com.gitb.xml.export.ReportType.TEST_SUITE_DOCUMENTATION
      case models.Enums.ReportType.TestCaseDocumentationReport => com.gitb.xml.export.ReportType.TEST_CASE_DOCUMENTATION
      case models.Enums.ReportType.TestDataArchive => com.gitb.xml.export.ReportType.TEST_DATA_ARCHIVE
      case models.Enums.ReportType.ActiveSessionsExport => com.gitb.xml.export.ReportType.ACTIVE_SESSIONS_EXPORT
      case models.Enums.ReportType.CompletedSessionsExport => com.gitb.xml.export.ReportType.COMPLETED_SESSIONS_EXPORT
      case models.Enums.ReportType.ConformanceStatementsExport => com.gitb.xml.export.ReportType.CONFORMANCE_STATEMENTS_EXPORT
      case _ => throw new IllegalArgumentException("Unknown report type %s".formatted(reportType.id))
    }
  }

  private def toExportedHomePageType(modelType: Short): com.gitb.xml.export.HomePageType = {
    models.Enums.HomePageType.apply(modelType) match {
      case models.Enums.HomePageType.CONFORMANCE_DASHBOARD => com.gitb.xml.export.HomePageType.CONFORMANCE_DASHBOARD
      case _ => com.gitb.xml.export.HomePageType.LANDING_PAGE
    }
  }

  private def addCommunityStylesheetToExport(communityId: Long, reportType: models.Enums.ReportType.ReportType, exportData: CommunityReportStylesheets, files: ExportArchiveFiles, folder: String): Unit = {
    val stylesheet = repositoryUtils.getCommunityReportStylesheet(communityId, reportType)
    if (stylesheet.isDefined) {
      val exportStylesheet = new CommunityReportStylesheet
      exportStylesheet.setReportType(toExportedReportType(reportType))
      exportStylesheet.setContentFile(files.copy(folder, exportStylesheet.getReportType.value() + ".xslt", stylesheet.get))
      exportData.getStylesheet.add(exportStylesheet)
    }
  }

  /**
   * The exported information of a set of badges.
   *
   * @param folder The (lazily allocated) folder of the archive in which to record the badges' files.
   */
  private def badgesInfo(successBadge: Option[File], otherBadge: Option[File], failureBadge: Option[File], files: ExportArchiveFiles, folder: () => String): Option[ConformanceBadges] = {
    def toBadge(file: File): ConformanceBadge = {
      val badge = new ConformanceBadge()
      badge.setName(file.getName)
      badge.setContentFile(files.copy(folder(), file.getName, file.toPath))
      badge
    }
    if (successBadge.isDefined || otherBadge.isDefined || failureBadge.isDefined) {
      val badges = new ConformanceBadges
      successBadge.map(toBadge).foreach(badges.setSuccess)
      otherBadge.map(toBadge).foreach(badges.setOther)
      failureBadge.map(toBadge).foreach(badges.setFailure)
      Some(badges)
    } else {
      None
    }
  }

  def exportDeletions(communityKeys: List[String], domainKeys: List[String]): Future[com.gitb.xml.export.Export] = {
    Future.successful {
      val exportData = new Export
      exportData.setDeletions(new Deletions)
      communityKeys.foreach { key =>
        exportData.getDeletions.getCommunity.add(key)
      }
      domainKeys.foreach { key =>
        exportData.getDeletions.getDomain.add(key)
      }
      exportData
    }
  }

}
