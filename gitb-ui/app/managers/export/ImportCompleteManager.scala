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

import com.gitb.xml.export.{ReportType, SelfRegistrationRestriction => _, _}
import config.Configurations
import managers._
import managers.`export`.ImportCompleteManager.{SandboxImportResultWithHash, logger}
import managers.testsuite.{TdlTexts, TestSuitePaths, TestSuiteTdlTexts}
import managers.translations.Translations.FieldTranslations
import managers.triggers.TriggerHelper
import models.Enums.ImportItemType.ImportItemType
import models.Enums.OverviewLevelType.OverviewLevelType
import models.Enums.TestSuiteReplacementChoice.PROCEED
import models.Enums._
import models.theme.ThemeFiles
import models.{TestCases, _}
import org.apache.commons.codec.binary.Base64
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.io.{FileUtils, FilenameUtils}
import org.apache.commons.lang3.StringUtils
import org.slf4j.LoggerFactory
import persistence.db._
import play.api.db.slick.DatabaseConfigProvider
import utils._

import java.io.File
import java.nio.file.{Files, Path, StandardCopyOption}
import javax.inject.{Inject, Singleton}
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Using

object ImportCompleteManager {

  case class SandboxImportResultWithHash(result: Option[SandboxImportResult], hash: Option[String])
  private val logger = LoggerFactory.getLogger("ImportCompleteManager")

}

@Singleton
class ImportCompleteManager @Inject()(systemConfigurationManager: SystemConfigurationManager,
                                      domainParameterManager: DomainParameterManager,
                                      communityResourceManager: CommunityResourceManager,
                                      domainManager: DomainManager,
                                      triggerManager: TriggerManager,
                                      triggerHelper: TriggerHelper,
                                      testFlagManager: TestFlagManager,
                                      exportManager: ExportManager,
                                      communityManager: CommunityManager,
                                      specificationManager: SpecificationManager,
                                      actorManager: ActorManager,
                                      endpointManager: EndPointManager,
                                      parameterManager: ParameterManager,
                                      testSuiteManager: TestSuiteManager,
                                      customContentManager: CustomContentManager,
                                      organisationManager: OrganizationManager,
                                      systemManager: SystemManager,
                                      importPreviewManager: ImportPreviewManager,
                                      repositoryUtils: RepositoryUtils,
                                      reportManager: ReportManager,
                                      userManager: UserManager,
                                      translationOverrideManager: TranslationOverrideManager,
                                      dataTranslationManager: DataTranslationManager,
                                      i18nManager: I18nManager,
                                      dbConfigProvider: DatabaseConfigProvider)
                                     (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  import scala.jdk.CollectionConverters._

  def completeDomainImport(exportedDomain: com.gitb.xml.export.Domain, importSettings: ImportSettings, importItems: List[ImportItem], targetDomainId: Option[Long], canAddOrDeleteDomain: Boolean): Future[Unit] = {
    // Load context
    val ctx = ImportContext(
      importSettings,
      toImportItemMaps(importItems, ImportItemType.Domain),
      ExistingIds.init(),
      ImportTargets.fromImportItems(importItems),
      mutable.Map[ImportItemType, mutable.Map[String, String]](),
      mutable.Map[Long, mutable.Map[String, Long]](),
      mutable.Map[Long, (Option[List[TestCases]], Map[String, (Long, Boolean)])](),
      mutable.ListBuffer[() => _](),
      mutable.ListBuffer[() => _]()
    )
    for {
      ctx <- {
        if (targetDomainId.isDefined) {
          loadExistingDomainData(ctx, targetDomainId.get)
        } else {
          Future.successful(ctx)
        }
      }
      _ <- DB.run(completeFileSystemFinalisation(ctx, completeDomainImportInternal(exportedDomain, ctx, canAddOrDeleteDomain, linkedToCommunity = false)).transactionally)
    } yield ()
  }

  def completeSystemSettingsImport(exportedSettings: com.gitb.xml.export.Settings, importSettings: ImportSettings, importItems: List[ImportItem], canManageSettings: Boolean, ownUserId: Option[Long]): Future[Unit] = {
    // Load context
    val ctx = ImportContext(
      importSettings,
      toImportItemMaps(importItems, ImportItemType.Settings),
      ExistingIds.init(),
      ImportTargets.fromImportItems(importItems),
      mutable.Map[ImportItemType, mutable.Map[String, String]](),
      mutable.Map[Long, mutable.Map[String, Long]](),
      mutable.Map[Long, (Option[List[TestCases]], Map[String, (Long, Boolean)])](),
      mutable.ListBuffer[() => _](),
      mutable.ListBuffer[() => _]()
    )
    loadExistingSystemSettingsData(canManageSettings, ctx).flatMap { data =>
      DB.run(completeFileSystemFinalisation(data._1, completeSystemSettingsImportInternal(exportedSettings, data._1, canManageSettings, ownUserId, new mutable.HashSet[String](), data._2)).transactionally).map { result =>
        if (ctx.importTargets.hasSystemConfigurations) {
          // Push the imported settings to the test engine as soon as possible.
          systemConfigurationManager.notifyTestEngineOfUpdatedSettings()
        }
        result
      }
    }
  }

  private def loadExistingDeletionsData(ctx: ImportContext): Future[ImportContext] = {
    val fDomains = loadIfApplicable(ctx.importTargets.hasDomain,
      () => DB.run(PersistenceSchema.domains.map(_.id).result)
    )
    val fCommunities = loadIfApplicable(ctx.importTargets.hasCommunity,
      () => DB.run(PersistenceSchema.communities.map(_.id).result)
    )
    for {
      domains <- fDomains
      communities <- fCommunities
    } yield {
      domains.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Domain) += x.toString))
      communities.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Community) += x.toString))
      ctx
    }
  }

  def completeDeletionsImport(exportedDeletions: com.gitb.xml.export.Deletions, importSettings: ImportSettings, importItems: List[ImportItem]): Future[Unit] = {
    if (exportedDeletions != null && (!exportedDeletions.getDomain.isEmpty || !exportedDeletions.getCommunity.isEmpty)) {
      val ctx = ImportContext(
        importSettings,
        toImportItemMaps(importItems, List(ImportItemType.Domain, ImportItemType.Community)),
        ExistingIds.init(),
        ImportTargets.fromImportItems(importItems),
        mutable.Map[ImportItemType, mutable.Map[String, String]](),
        mutable.Map[Long, mutable.Map[String, Long]](),
        mutable.Map[Long, (Option[List[TestCases]], Map[String, (Long, Boolean)])](),
        mutable.ListBuffer[() => _](),
        mutable.ListBuffer[() => _]()
      )
      for {
        // Load existing data
        ctx <- loadExistingDeletionsData(ctx)
        _ <- {
          val dbAction = for {
            // Domains
            _ <- {
              val dbActions = ListBuffer[DBIO[_]]()
              if (exportedDeletions.getDomain != null) {
                exportedDeletions.getDomain.asScala.foreach { domain =>
                  dbActions += processFromArchive(ImportItemType.Domain, domain, domain, ctx,
                    ImportCallbacks.set(
                      (_: String, _: ImportItem) => DBIO.successful(()),
                      (_: String, _: String, _: ImportItem) => DBIO.successful(())
                    )
                  )
                }
              }
              toDBIO(dbActions)
            }
            _ <- {
              processRemaining(ImportItemType.Domain, ctx,
                (targetKey: String, _: ImportItem) => {
                  domainManager.deleteDomainInternal(targetKey.toLong, ctx.onSuccessCalls)
                }
              )
            }
            // Communities
            _ <- {
              val dbActions = ListBuffer[DBIO[_]]()
              if (exportedDeletions.getCommunity != null) {
                exportedDeletions.getCommunity.asScala.foreach { community =>
                  dbActions += processFromArchive(ImportItemType.Community, community, community, ctx,
                    ImportCallbacks.set(
                      (_: String, _: ImportItem) => DBIO.successful(()),
                      (_: String, _: String, _: ImportItem) => DBIO.successful(())
                    )
                  )
                }
              }
              toDBIO(dbActions)
            }
            _ <- {
              processRemaining(ImportItemType.Community, ctx,
                (targetKey: String, _: ImportItem) => {
                  communityManager.deleteCommunityInternal(targetKey.toLong, ctx.onSuccessCalls)
                }
              )
            }
          } yield ()
          DB.run(completeFileSystemFinalisation(ctx, dbAction).transactionally)
        }
      } yield ()
    } else {
      Future.successful(())
    }
  }

  private def toImportItemMaps(importItems: List[ImportItem], itemTypes: List[ImportItemType]): ImportItemMaps = {
    if (itemTypes.isEmpty) {
      ImportItemMaps.empty()
    } else if (itemTypes.size == 1) {
      toImportItemMaps(importItems, itemType = itemTypes.head)
    } else {
      val maps = ImportItemMaps.empty()
      itemTypes.foreach { itemType =>
        maps.merge(toImportItemMaps(importItems, itemType = itemType, failIfNotFound = false))
      }
      maps
    }
  }

  private def toImportItemMaps(importItems: List[ImportItem], itemType: ImportItemType, failIfNotFound: Boolean = true): ImportItemMaps = {
    importItems.foreach { item =>
      if (item.itemType == itemType) {
        return ImportItemMaps(item.toSourceMap(), item.toTargetMap())
      }
    }
    if (failIfNotFound) {
      throw new IllegalArgumentException("Expected data from import items not found ["+itemType.id+"].")
    } else {
      ImportItemMaps.empty()
    }
  }

  private def mergeImportItemMaps(existingMap: ImportItemMaps, newMap: ImportItemMaps): Unit = {
    // Sources
    newMap.sourceMap.foreach { entry =>
      if (existingMap.sourceMap.contains(entry._1)) {
        existingMap.sourceMap.update(entry._1, entry._2)
      } else {
        existingMap.sourceMap += (entry._1 -> entry._2)
      }
    }
    // Targets
    newMap.targetMap.foreach { entry =>
      if (existingMap.targetMap.contains(entry._1)) {
        existingMap.targetMap.update(entry._1, entry._2)
      } else {
        existingMap.targetMap += (entry._1 -> entry._2)
      }
    }
  }

  private def addIdToProcessedIdMap(itemType:ImportItemType, xmlId: String, dbId: String, ctx: ImportContext): Unit = {
    var idMap = ctx.processedIdMap.get(itemType)
    if (idMap.isEmpty) {
      idMap = Some(mutable.Map[String, String]())
      ctx.processedIdMap += (itemType -> idMap.get)
    }
    idMap.get += (xmlId -> dbId)
  }

  @scala.annotation.tailrec
  private def allParentItemsAvailableInDb(importItem: ImportItem, ctx: ImportContext): Boolean = {
    if (importItem.parentItem.isEmpty) {
      // No parent - consider ok.
      true
    } else {
      if (importItem.parentItem.get.sourceKey.isDefined) {
        if (isAvailableInDb(importItem.parentItem.get.sourceKey.get, importItem.parentItem.get.itemType, ctx)) {
          // The parent ID is defined in the DB - process now the other ancestors.
          allParentItemsAvailableInDb(importItem.parentItem.get, ctx)
        } else {
          false
        }
      } else if (importItem.parentItem.get.itemType.id == ImportItemType.Settings.id) {
        // The parent is not expected to be in the DB.
        true
      } else {
        // No source key for the parent. We should normally never reach this point.
        logger.warn("Item ["+importItem.sourceKey.get+"]["+importItem.itemType+"] being checked for processing of which the parent source is not available")
        false
      }
    }
  }

  /**
   * The translations of an entity as read from the archive (the archive is authoritative: those of the entity that are
   * not listed are removed, apart from the fields to keep).
   */
  private case class ArchiveTranslations(entityType: String, translations: FieldTranslations, keepFields: Set[String], fixedEntityId: Option[String])

  /**
   * The translations of an entity read from its element in the archive (also when there are none, as the archive is
   * authoritative for them).
   *
   * @param fixedEntityId The ID of the entity if it is not the (numeric) ID of the imported item.
   */
  private def archiveTranslations(entityType: String, element: com.gitb.xml.export.DataTranslations, keepFields: Set[String] = Set.empty, fixedEntityId: Option[String] = None): Option[ArchiveTranslations] = {
    Some(ArchiveTranslations(entityType, ExportTranslations.fromXml(entityType, element), keepFields, fixedEntityId))
  }

  /**
   * The action to record the translations of an entity read from the archive (nothing if there are none to process or
   * the ID of the entity is not known).
   */
  private def importTranslationsAction(ctx: ImportContext, translations: Option[ArchiveTranslations], entityId: Option[String]): DBIO[_] = {
    (translations, translations.flatMap(_.fixedEntityId).orElse(entityId.filter(id => id.nonEmpty && id.forall(_.isDigit)))) match {
      case (Some(toRecord), Some(id)) =>
        ctx.onSuccessCalls += (() => dataTranslationManager.changed(toRecord.entityType, Some(id)))
        dataTranslationManager.setAllAction(toRecord.entityType, id, toRecord.translations, toRecord.keepFields)
      case _ => DBIO.successful(())
    }
  }

  private def processFromArchive[A](itemType: ImportItemType, data: A, itemId: String, ctx: ImportContext, importCallbacks: ImportCallbacks[A], translations: Option[ArchiveTranslations] = None): DBIO[_] = {
    var dbAction: Option[DBIO[_]] = None
    if (ctx.importItemMaps.sourceMap.contains(itemType)) {
      /*
       An import item type might be missing from the map if we have data that exists in the archive but is being forcibly
       skipped in the import process. An example are users being skipped when SSO is active or when they would represent new
       users but their email address is not unique.
       */
      val importItem = ctx.importItemMaps.sourceMap(itemType).get(itemId)
      if (importItem.isDefined) {
        if (importItem.get.itemChoice.get == ImportItemChoice.Proceed) {
          if (allParentItemsAvailableInDb(importItem.get, ctx)) {
            if (importItem.get.targetKey.isEmpty) {
              // Create
              dbAction = Some(for {
                newId <- {
                  val result = importCallbacks.fnCreate.apply(data, importItem.get)
                  result
                }
                _ <- {
                  // Maintain also a reference of all processed XML IDs to DB IDs (per type)
                  if (importCallbacks.fnCreatedIdHandle.isDefined) {
                    // Custom method to handle created IDs.
                    importCallbacks.fnCreatedIdHandle.get.apply(data, itemId, newId, importItem.get)
                  } else {
                    // Default handling methods.
                    // Assign the ID generated for this from the DB. This will be used for FK associations from children.
                    val idAsString = newId.toString
                    if (idAsString.nonEmpty) {
                      importItem.get.targetKey = Some(idAsString)
                      // Add to processed ID map.
                      addIdToProcessedIdMap(itemType, itemId, idAsString, ctx)
                    }
                  }
                  // Custom post-create method.
                  if (importCallbacks.fnPostCreate.isDefined) {
                    importCallbacks.fnPostCreate.get.apply(data, newId, importItem.get)
                  }
                  DBIO.successful(())
                }
                _ <- importTranslationsAction(ctx, translations, importItem.get.targetKey)
              } yield newId)
            } else {
              // Update - check also to see if this is one of the expected IDs.
              if (ctx.existingIds.map(itemType).contains(importItem.get.targetKey.get)) {
                dbAction = Some(for {
                  updateResult <- importCallbacks.fnUpdate.apply(data, importItem.get.targetKey.get, importItem.get)
                  _ <- importTranslationsAction(ctx, translations, importItem.get.targetKey)
                } yield updateResult)
                // Maintain also a reference of all processed XML IDs to DB IDs (per type)
                var idMap = ctx.processedIdMap.get(itemType)
                if (idMap.isEmpty) {
                  idMap = Some(mutable.Map[String, String]())
                  ctx.processedIdMap += (itemType -> idMap.get)
                }
                idMap.get += (itemId -> importItem.get.targetKey.get)
              }
            }
          }
        } else if (importItem.get.itemChoice.get == ImportItemChoice.Skip || importItem.get.itemChoice.get == ImportItemChoice.SkipProcessChildren) {
          if (importItem.get.targetKey.isDefined) {
            if (importItem.get.itemChoice.get == ImportItemChoice.SkipProcessChildren && importCallbacks.fnSkipButProcessChildren.isDefined) {
              dbAction = Some(importCallbacks.fnSkipButProcessChildren.get.apply(data, importItem.get.targetKey.get, importItem.get))
            }
            // A skipped update - add it to the processed ID map if it exists in the DB.
            if (ctx.existingIds.map(itemType).contains(importItem.get.targetKey.get)) {
              var idMap = ctx.processedIdMap.get(itemType)
              if (idMap.isEmpty) {
                idMap = Some(mutable.Map[String, String]())
                ctx.processedIdMap += (itemType -> idMap.get)
              }
              idMap.get += (itemId -> importItem.get.targetKey.get)
            }
          }
        }
      }
    }
    if (dbAction.isEmpty) {
      dbAction = Some(DBIO.successful(()))
    }
    dbAction.get
  }

  private def processRemaining(itemType: ImportItemType, ctx: ImportContext, fnDelete: (String, ImportItem) => DBIO[_]): DBIO[_] = {
    val dbActions = ListBuffer[DBIO[_]]()
    val itemMap = ctx.importItemMaps.targetMap.get(itemType)
    if (itemMap.isDefined) {
      itemMap.get.values.foreach { item =>
        if (item.sourceKey.isEmpty && item.itemChoice.get == ImportItemChoice.Proceed) {
          // Delete - check also to see if this is one of the expected IDs.
          if (ctx.existingIds.map(itemType).contains(item.targetKey.get)) {
            dbActions += fnDelete.apply(item.targetKey.get, item)
            // We can also mark all children of this item as skipped as these will already have been deleted.
            item.markAllChildrenAsSkipped()
          }
        }
      }
    }
    toDBIO(dbActions)
  }

  private def determineDomainIdForCommunityUpdate(exportedCommunity: com.gitb.xml.export.Community, targetCommunity: Option[models.Communities], ctx: ImportContext): Option[Long] = {
    var domainId: Option[Long] = None
    if (exportedCommunity.getDomain != null) {
      val processedDomainId = ctx.processedIdMap.get(ImportItemType.Domain).flatMap(_.get(exportedCommunity.getDomain.getId))
      if (processedDomainId.isDefined) {
        domainId = Some(processedDomainId.get.toLong)
      } else if (targetCommunity.isDefined) {
        // The archive's domain was not processed (e.g. skipped) - keep the community's current domain.
        domainId = targetCommunity.get.domain
      }
    } else if (targetCommunity.isDefined) {
      // The community may already have a domain defined (in the case of an update).
      domainId = targetCommunity.get.domain
    }
    domainId
  }

  private def propertyTypeToKind(propertyType: PropertyType, isDomainParameter: Boolean): String = {
    require(propertyType != null, "Enum value cannot be null")
    propertyType match {
      case PropertyType.BINARY => PropertyKind.BINARY
      case PropertyType.SIMPLE => PropertyKind.SIMPLE
      case PropertyType.MULTILINE_TEXT => PropertyKind.MULTILINE_TEXT
      case PropertyType.CODE => PropertyKind.CODE
      case PropertyType.RICH_TEXT => PropertyKind.RICH_TEXT
      case PropertyType.RADIO_BUTTON => PropertyKind.RADIO_BUTTON
      case PropertyType.CHECKBOX => PropertyKind.CHECKBOX
      case PropertyType.SECRET =>
        if (isDomainParameter) {
          "HIDDEN"
        } else {
          PropertyKind.SECRET
        }
      case _ => throw new IllegalArgumentException("Unknown enum value ["+propertyType+"]")
    }
  }

  private def propertyTypeToKind(propertyType: PropertyType): String = {
    propertyTypeToKind(propertyType, isDomainParameter = false)
  }

  private def selfRegistrationMethodToModel(selfRegType: com.gitb.xml.export.SelfRegistrationMethod): Short = {
    require(selfRegType != null, "Enum value cannot be null")
    selfRegType match {
      case SelfRegistrationMethod.NOT_SUPPORTED => SelfRegistrationType.NotSupported.id.toShort
      case SelfRegistrationMethod.PUBLIC => SelfRegistrationType.PublicListing.id.toShort
      case SelfRegistrationMethod.PUBLIC_WITH_TOKEN => SelfRegistrationType.PublicListingWithToken.id.toShort
      case SelfRegistrationMethod.TOKEN => SelfRegistrationType.Token.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+selfRegType+"]")
    }
  }

  private def selfRegistrationRestrictionToModel(selfRegRestriction: com.gitb.xml.export.SelfRegistrationRestriction): Short = {
    require(selfRegRestriction != null, "Enum value cannot be null")
    selfRegRestriction match {
      case com.gitb.xml.export.SelfRegistrationRestriction.NO_RESTRICTION => Enums.SelfRegistrationRestriction.NoRestriction.id.toShort
      case com.gitb.xml.export.SelfRegistrationRestriction.USER_EMAIL => Enums.SelfRegistrationRestriction.UserEmail.id.toShort
      case com.gitb.xml.export.SelfRegistrationRestriction.USER_EMAIL_DOMAIN => Enums.SelfRegistrationRestriction.UserEmailDomain.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+selfRegRestriction+"]")
    }
  }

  private def labelTypeToModel(labelType: com.gitb.xml.export.CustomLabelType): Short = {
    require(labelType != null, "Enum value cannot be null")
    labelType match {
      case CustomLabelType.DOMAIN => Enums.LabelType.Domain.id.toShort
      case CustomLabelType.SPECIFICATION => Enums.LabelType.Specification.id.toShort
      case CustomLabelType.SPECIFICATION_GROUP => Enums.LabelType.SpecificationGroup.id.toShort
      case CustomLabelType.SPECIFICATION_IN_GROUP => Enums.LabelType.SpecificationInGroup.id.toShort
      case CustomLabelType.ACTOR => Enums.LabelType.Actor.id.toShort
      case CustomLabelType.ENDPOINT => Enums.LabelType.Endpoint.id.toShort
      case CustomLabelType.ORGANISATION => Enums.LabelType.Organisation.id.toShort
      case CustomLabelType.SYSTEM => Enums.LabelType.System.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+labelType+"]")
    }
  }

  private def requiredToUse(required: Boolean): String = {
    if (required) {
      "R"
    } else {
      "O"
    }
  }

  private def manageEncryptionIfNeeded(importSettings: ImportSettings, propertyType: PropertyType, value: Option[String]): Option[String] = {
    var result: Option[String] = None
    if (propertyType == PropertyType.BINARY) {
      // In transit this is a data URL or a reference to a file of the archive (in which case there is no value). In
      // both cases the value is stored empty with a separate file.
      result = Some("")
    } else if (value.isDefined) {
      if (propertyType == PropertyType.SECRET) {
        // In transit the value is clear-text but encrypted with the export password.
        // When stored this needs to be encrypted with the master password.
        result = Some(MimeUtil.encryptString(decrypt(importSettings, value.get)))
      } else {
        result = value
      }
    }
    result
  }

  private def decrypt(importSettings: ImportSettings, value: String): String = {
    require(importSettings.encryptionKey.isDefined, "The archive's encryption key is missing.")
    try {
      MimeUtil.decryptString(value, importSettings.encryptionKey.get.toCharArray)
    } catch {
      case _: Exception => throw new IllegalArgumentException("An encrypted value could not be successfully decrypted.")
    }
  }

  private def toModelUserPreferenceDefaults(community: com.gitb.xml.export.Community, communityId: Long): Option[UserPreferenceDefaults] = {
    Option(community.getDefaultUserPreferences).map(x => UserPreferenceDefaults(0L, Option(x.isMenuCollapsed).forall(_.booleanValue()),
      Option(x.isStatementsCollapsed).exists(_.booleanValue()), Option(x.getPageSize).map(_.shortValue()).getOrElse(10),
      toModelHomePageType(x.getHomePageType), Option(x.getOwnSessions).getOrElse(""), Option(x.getAllSessions).getOrElse(""),
      Option(x.isStatementsListView).exists(_.booleanValue()), Option(x.isMessagesSplitView).exists(_.booleanValue()), communityId))
  }

  /**
   * The overview certificate settings with their messages, and the translations of the messages that are retained (in
   * the same order).
   */
  private def toModelConformanceOverCertificateSettingsWithMessages(exportedSettings: com.gitb.xml.export.ConformanceOverviewCertificateSettings, communityId: Long, ctx: ImportContext): (ConformanceOverviewCertificateWithMessages, ConformanceOverviewCertificateTranslations) = {
    val settings = models.ConformanceOverviewCertificate(
      0L, Option(exportedSettings.getTitle), exportedSettings.isAddTitle, exportedSettings.isAddMessage, exportedSettings.isAddResultOverview,
      exportedSettings.isAddStatementList, exportedSettings.isAddStatementDetails, exportedSettings.isAddDetails, exportedSettings.isAddSignature,
      exportedSettings.isAddPageNumbers, exportedSettings.isEnableAggregateLevel, exportedSettings.isEnableDomainLevel,
      exportedSettings.isEnableSpecificationGroupLevel, exportedSettings.isEnableSpecificationLevel, communityId, exportedSettings.isAddOptionalTests,
      exportedSettings.isAddStatementDetails && exportedSettings.isAddTestDetails
    )
    val messages = new ListBuffer[models.ConformanceOverviewCertificateMessage]
    val messageTranslations = new ListBuffer[FieldTranslations]
    if (exportedSettings.getMessages != null) {
      exportedSettings.getMessages.getMessage.forEach { exportedMessage =>
        val messageType = toModelConformanceOverviewCertificateMessageType(exportedMessage.getMessageType)
        var domainId: Option[Long] = None
        var groupId: Option[Long] = None
        var specificationId: Option[Long] = None
        var process = false
        messageType match {
          case OverviewLevelType.OrganisationLevel => process = true
          case OverviewLevelType.DomainLevel =>
            if (exportedMessage.getIdentifier != null) {
              domainId = getProcessedDbId(exportedMessage.getIdentifier.asInstanceOf[com.gitb.xml.export.ExportType].getId, ImportItemType.Domain, ctx)
              process = domainId.isDefined
            } else {
              process = true
            }
          case OverviewLevelType.SpecificationGroupLevel =>
            if (exportedMessage.getIdentifier != null) {
              groupId = getProcessedDbId(exportedMessage.getIdentifier.asInstanceOf[com.gitb.xml.export.ExportType].getId, ImportItemType.SpecificationGroup, ctx)
              process = groupId.isDefined
            } else {
              process = true
            }
          case OverviewLevelType.SpecificationLevel =>
            if (exportedMessage.getIdentifier != null) {
              specificationId = getProcessedDbId(exportedMessage.getIdentifier.asInstanceOf[com.gitb.xml.export.ExportType].getId, ImportItemType.Specification, ctx)
              process = specificationId.isDefined
            } else {
              process = true
            }
        }
        if (process) {
          messages += models.ConformanceOverviewCertificateMessage(
            0L, messageType.id.toShort, exportedMessage.getMessage, domainId, groupId, specificationId, None, communityId
          )
          messageTranslations += ExportTranslations.fromXml(DataTranslationManager.EntityConformanceOverviewCertificateMessage, exportedMessage.getDataTranslations)
        }
      }
    }
    (ConformanceOverviewCertificateWithMessages(settings, messages), ConformanceOverviewCertificateTranslations(Map.empty, messageTranslations.toList))
  }

  private def toModelConformanceStatementDocumentationReportSettings(exportedSettings: com.gitb.xml.export.ConformanceStatementDocumentationReportSettings, communityId: Long): models.ConformanceStatementDocumentationReportSettings = {
    models.ConformanceStatementDocumentationReportSettings(
      0L, exportedSettings.isEnabled, exportedSettings.isAddOverview, exportedSettings.isAddStatementDocumentation,
      exportedSettings.isAddTestCaseListing, exportedSettings.isAddTestSuiteDocumentation, exportedSettings.isAddTestCaseDocumentation,
      exportedSettings.isAddSignature, communityId
    )
  }

  private def toModelConformanceOverviewCertificateMessageType(exportedType: com.gitb.xml.export.ConformanceOverviewCertificateMessageType): OverviewLevelType = {
    exportedType match {
      case com.gitb.xml.export.ConformanceOverviewCertificateMessageType.DOMAIN => OverviewLevelType.DomainLevel
      case com.gitb.xml.export.ConformanceOverviewCertificateMessageType.SPECIFICATION_GROUP => OverviewLevelType.SpecificationGroupLevel
      case com.gitb.xml.export.ConformanceOverviewCertificateMessageType.SPECIFICATION => OverviewLevelType.SpecificationLevel
      case _ => OverviewLevelType.OrganisationLevel
    }
  }

  private def toModelTestCases(exportedTestCases: List[com.gitb.xml.export.TestCase]): List[models.TestCases] = {
    val testCases = new ListBuffer[models.TestCases]()
    exportedTestCases.foreach { exportedTestCase =>
      testCases += models.TestCases(0L,
        exportedTestCase.getShortName, exportedTestCase.getFullName, exportedTestCase.getVersion, Option(exportedTestCase.getAuthors),
        Option(exportedTestCase.getOriginalDate), Option(exportedTestCase.getModificationDate), Option(exportedTestCase.getDescription),
        Option(exportedTestCase.getKeywords), exportedTestCase.getTestCaseType, "",
        Option(exportedTestCase.getTargetActors), None, exportedTestCase.getTestSuiteOrder, exportedTestCase.isHasDocumentation,
        Option(exportedTestCase.getDocumentation), exportedTestCase.getIdentifier,
        Option(exportedTestCase.isOptional).exists(_.booleanValue()), Option(exportedTestCase.isDisabled).exists(_.booleanValue()),
        Option(exportedTestCase.getTags), Option(exportedTestCase.getSpecReference), Option(exportedTestCase.getSpecDescription), Option(exportedTestCase.getSpecLink),
        Option(exportedTestCase.getGroup).map(_.getId.hashCode),
        Option(exportedTestCase.isSuiteTranslations).exists(_.booleanValue())
      )
    }
    testCases.toList
  }

  private def saveTestSuiteFiles(data: com.gitb.xml.export.TestSuite, domainId: Long, ctx: ImportContext): TestSuitePaths = {
    // The test suite's archive is either a file of the export archive, or inline (as base64).
    val (testSuiteArchive, temporaryArchive) = if (data.getDataFile != null) {
      (referencedFile(ctx.importSettings, data.getDataFile), false)
    } else {
      (Files.write(repositoryUtils.createTempFile("test_suite_", Some(".zip")), Base64.decodeBase64(data.getData)), true)
    }
    try {
      if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
        val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
        require(ClamAVClient.isCleanReply(virusScanner.scan(testSuiteArchive.toFile)), "A virus was found in one of the imported test suites")
      }
      // Extract test suite to target location.
      val testSuiteFileName = repositoryUtils.generateTestSuiteFileName()
      val targetFolder = repositoryUtils.getTestSuitePath(domainId, testSuiteFileName)
      val resourcePaths = repositoryUtils.extractTestSuiteFilesFromZipToFolder(targetFolder, testSuiteArchive.toFile)
      TestSuitePaths(targetFolder, resourcePaths._1, resourcePaths._2)
    } finally {
      if (temporaryArchive) {
        FileUtils.deleteQuietly(testSuiteArchive.toFile)
      }
    }
  }

  private def toModelTestSuite(data: com.gitb.xml.export.TestSuite, domainId: Long, testSuiteFileName: String, hasTestCases: Boolean, testSuiteDefinitionPath: Option[String], shared: Boolean): models.TestSuites = {
    models.TestSuites(0L, data.getShortName, data.getFullName, data.getVersion, Option(data.getOrder).map(_.toShort).getOrElse(0), Option(data.getAuthors),
      Option(data.getOriginalDate), Option(data.getModificationDate), Option(data.getDescription), Option(data.getKeywords),
      testSuiteFileName, data.isHasDocumentation, Option(data.getDocumentation), data.getIdentifier, !hasTestCases, shared, domainId, testSuiteDefinitionPath,
      Option(data.getSpecReference), Option(data.getSpecDescription), Option(data.getSpecLink)
    )
  }

  private def toModelCustomLabel(data: com.gitb.xml.export.CustomLabel, communityId: Long): models.CommunityLabels = {
    models.CommunityLabels(communityId, labelTypeToModel(data.getLabelType),
      data.getSingularForm, data.getPluralForm, data.isFixedCasing,
      Option(data.getLanguage).map(_.trim.toLowerCase).getOrElse("")
    )
  }

  /**
   * The key of a custom label: [community_id]_[label_type]_[language] (the language is empty for all languages).
   */
  private def customLabelKey(communityId: Long, labelType: Short, language: String): String = {
    "%s_%s_%s".formatted(communityId, labelType, language)
  }

  private def parseCustomLabelKey(key: String): (Long, Short, String) = {
    val parts = key.split("_", -1)
    (parts(0).toLong, parts(1).toShort, if (parts.length > 2) parts(2) else "")
  }

  private def toModelOrganisationParameter(data: com.gitb.xml.export.OrganisationProperty, communityId: Long, modelId: Option[Long]): models.OrganisationParameters = {
    var displayOrder: Short = 0
    if (data.getDisplayOrder != null) {
      displayOrder = data.getDisplayOrder.toShort
    }
    models.OrganisationParameters(modelId.getOrElse(0L), data.getLabel, data.getName, Option(data.getDescription), requiredToUse(data.isRequired),
      propertyTypeToKind(data.getType), !data.isEditable, !data.isInTests, data.isInExports, data.isInSelfRegistration, data.isHidden, Option(data.getAllowedValues),
      displayOrder, Option(data.getDependsOn), Option(data.getDependsOnValue), Option(data.getDefaultValue), communityId
    )
  }

  private def toModelSystemParameter(data: com.gitb.xml.export.SystemProperty, communityId: Long, modelId: Option[Long]): models.SystemParameters = {
    var displayOrder: Short = 0
    if (data.getDisplayOrder != null) {
      displayOrder = data.getDisplayOrder.toShort
    }
    models.SystemParameters(modelId.getOrElse(0L), data.getLabel, data.getName, Option(data.getDescription), requiredToUse(data.isRequired),
      propertyTypeToKind(data.getType), !data.isEditable, !data.isInTests, data.isInExports, data.isHidden, Option(data.getAllowedValues),
      displayOrder, Option(data.getDependsOn), Option(data.getDependsOnValue), Option(data.getDefaultValue), communityId
    )
  }

  private def toModelTheme(idToUse: Option[Long], data: com.gitb.xml.export.Theme): models.theme.Theme = {
    val primaryButtonColour = Option(data.getPrimaryButtonColor).getOrElse("#337ab7")
    val primaryButtonLabelColour = Option(data.getPrimaryButtonLabelColor).getOrElse("#FFFFFF")
    models.theme.Theme(idToUse.getOrElse(0L), data.getKey, Option(data.getDescription), data.isActive, custom = true,
      data.getSeparatorTitleColor, data.getModalTitleColor, data.getTableTitleColor, data.getCardTitleColor,
      data.getPageTitleColor, data.getHeadingColor, data.getTabLinkColor, data.getFooterTextColor,
      data.getHeaderBackgroundColor, data.getHeaderBorderColor, data.getHeaderSeparatorColor, data.getHeaderLogoPath,
      data.getFooterBackgroundColor, data.getFooterBorderColor, data.getFooterLogoPath, data.getFooterLogoDisplay, data.getFaviconPath,
      // Provide default values matching Bootstrap 5
      primaryButtonColour, primaryButtonLabelColour, Option(data.getPrimaryButtonHoverColor).getOrElse("#2b689c"), Option(data.getPrimaryButtonActiveColor).getOrElse("#296292"),
      Option(data.getSecondaryButtonColor).getOrElse("#6c757d"), Option(data.getSecondaryButtonLabelColor).getOrElse("#FFFFFF"), Option(data.getSecondaryButtonHoverColor).getOrElse("#5c636a"), Option(data.getSecondaryButtonActiveColor).getOrElse("#565e64"),
      Option(data.getWelcomeLoginColor).getOrElse(primaryButtonColour), Option(data.getWelcomeLoginLabelColor).getOrElse(primaryButtonLabelColour), Option(data.getWelcomeOptionLabelColor).getOrElse("#777777"),
      Option(data.getAlertInfoBackgroundColor).getOrElse("#d9edf7"), Option(data.getAlertInfoTextColor).getOrElse("#005885"), Option(data.getAlertInfoBorderColor).getOrElse("#bddded")
    )
  }

  private def toModelThemeFiles(data: com.gitb.xml.export.Theme, ctx: ImportContext): models.theme.ThemeFiles = {
    // Header logo.
    var headerFile: Option[NamedFile] = None
    if (!systemConfigurationManager.isBuiltInThemeResource(data.getHeaderLogoPath)) {
      val fileToStore = binaryContentToTempFile(ctx, data.getHeaderLogoContent, data.getHeaderLogoFile)
      ctx.onFailureCalls += (() => if (fileToStore.exists()) { FileUtils.deleteQuietly(fileToStore) })
      headerFile = Some(NamedFile(fileToStore, data.getHeaderLogoPath))
    }
    // Footer logo.
    var footerFile: Option[NamedFile] = None
    if (!systemConfigurationManager.isBuiltInThemeResource(data.getFooterLogoPath)) {
      val fileToStore = binaryContentToTempFile(ctx, data.getFooterLogoContent, data.getFooterLogoFile)
      ctx.onFailureCalls += (() => if (fileToStore.exists()) {
        FileUtils.deleteQuietly(fileToStore)
      })
      footerFile = Some(NamedFile(fileToStore, data.getFooterLogoPath))
    }
    // Favicon.
    var faviconFile: Option[NamedFile] = None
    if (!systemConfigurationManager.isBuiltInThemeResource(data.getFaviconPath)) {
      val fileToStore = binaryContentToTempFile(ctx, data.getFaviconContent, data.getFaviconFile)
      ctx.onFailureCalls += (() => if (fileToStore.exists()) {
        FileUtils.deleteQuietly(fileToStore)
      })
      faviconFile = Some(NamedFile(fileToStore, data.getFaviconPath))
    }
    ThemeFiles(headerFile, footerFile, faviconFile)
  }

  /**
   * Loads, in a single query, the IDs of the existing custom content of the community for the types that are applicable.
   * The result has an entry (possibly empty) for each applicable type, and none for the others.
   */
  private def loadCustomContentIds(communityId: Long, landingPages: Boolean, legalNotices: Boolean, errorTemplates: Boolean): Future[Map[Short, List[Long]]] = {
    val types = Set(
      Option.when(landingPages)(models.Enums.CustomContentType.LandingPage),
      Option.when(legalNotices)(models.Enums.CustomContentType.LegalNotice),
      Option.when(errorTemplates)(models.Enums.CustomContentType.ErrorTemplate)
    ).flatten
    if (types.isEmpty) {
      Future.successful(Map.empty)
    } else {
      customContentManager.getIdsByType(communityId, types).map { results =>
        types.map(x => x -> results.getOrElse(x, List.empty)).toMap
      }
    }
  }

  private def toModelLandingPage(data: com.gitb.xml.export.LandingPage, communityId: Long): models.CustomContents = {
    models.CustomContents(0L, data.getName, Option(data.getDescription), data.getContent, data.isDefault, communityId, models.Enums.CustomContentType.LandingPage)
  }

  private def toModelLegalNotice(data: com.gitb.xml.export.LegalNotice, communityId: Long): models.CustomContents = {
    models.CustomContents(0L, data.getName, Option(data.getDescription), data.getContent, data.isDefault, communityId, models.Enums.CustomContentType.LegalNotice)
  }

  private def toModelErrorTemplate(data: com.gitb.xml.export.ErrorTemplate, communityId: Long): models.CustomContents = {
    models.CustomContents(0L, data.getName, Option(data.getDescription), data.getContent, data.isDefault, communityId, models.Enums.CustomContentType.ErrorTemplate)
  }

  private def toModelReportSetting(data: com.gitb.xml.export.CommunityReportSetting, communityId: Long): models.CommunityReportSettings = {
    models.CommunityReportSettings(toModelReportType(data.getReportType).id.toShort, data.isSignPdfs, data.isCustomPdfs, data.isCustomPdfsWithCustomXml, Option(data.getCustomPdfService), Option(data.getFileNameExpression), communityId, data.isIncludeOptionalTests)
  }

  private def toModelTestServiceType(data: com.gitb.xml.export.TestServiceType): models.Enums.TestServiceType.TestServiceType = {
    data match {
      case com.gitb.xml.export.TestServiceType.MESSAGING => models.Enums.TestServiceType.MessagingService
      case com.gitb.xml.export.TestServiceType.PROCESSING => models.Enums.TestServiceType.ProcessingService
      case com.gitb.xml.export.TestServiceType.VALIDATION => models.Enums.TestServiceType.ValidationService
      case _ => throw new IllegalArgumentException("Unknown test service type [%s]".formatted(data.value()))
    }
  }

  private def toModelTestServiceApiType(data: com.gitb.xml.export.TestServiceApiType): models.Enums.TestServiceApiType.TestServiceApiType = {
    data match {
      case com.gitb.xml.export.TestServiceApiType.SOAP => models.Enums.TestServiceApiType.SoapApi
      case com.gitb.xml.export.TestServiceApiType.REST => models.Enums.TestServiceApiType.RestApi
      case _ => throw new IllegalArgumentException("Unknown test service API type [%s]".formatted(data.value()))
    }
  }

  private def toModelTestServiceAuthTokenPasswordType(data: com.gitb.xml.export.TestServiceAuthTokenPasswordType): models.Enums.TestServiceAuthTokenPasswordType.TestServiceAuthTokenPasswordType = {
    data match {
      case com.gitb.xml.export.TestServiceAuthTokenPasswordType.DIGEST => models.Enums.TestServiceAuthTokenPasswordType.Digest
      case com.gitb.xml.export.TestServiceAuthTokenPasswordType.TEXT => models.Enums.TestServiceAuthTokenPasswordType.Text
      case _ => throw new IllegalArgumentException("Unknown test service auth token password type [%s]".formatted(data.value()))
    }
  }

  private def toModelTestService(data: com.gitb.xml.export.TestService, parameterId: Long, serviceId: Option[Long], importSettings: ImportSettings): models.TestService = {
    models.TestService(serviceId.getOrElse(0L), toModelTestServiceType(data.getServiceType).id.toShort,
      toModelTestServiceApiType(data.getApiType).id.toShort, Option(data.getIdentifier), Option(data.getVersion),
      Option(data.getAuthBasicUsername), Option(data.getAuthBasicPassword).map(decrypt(importSettings, _)),
      Option(data.getAuthTokenUsername), Option(data.getAuthTokenPassword).map(decrypt(importSettings, _)),
      Option(data.getAuthTokenPasswordType).map(toModelTestServiceAuthTokenPasswordType(_).id.toShort),
      Option(data.getAuthHeaderName), Option(data.getAuthHeaderValue).map(decrypt(importSettings, _)),
      Option(data.isMonitorHealth).getOrElse(true),
      parameterId,
      Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
    )
  }

  private def toModelReportType(data: com.gitb.xml.export.ReportType): models.Enums.ReportType.ReportType = {
    val reportType = data match {
      case ReportType.CONFORMANCE_OVERVIEW =>
        models.Enums.ReportType.ConformanceOverviewReport
      case ReportType.CONFORMANCE_STATEMENT =>
        models.Enums.ReportType.ConformanceStatementReport
      case ReportType.TEST_CASE =>
        models.Enums.ReportType.TestCaseReport
      case ReportType.TEST_STEP =>
        models.Enums.ReportType.TestStepReport
      case ReportType.CONFORMANCE_STATEMENT_CERTIFICATE =>
        models.Enums.ReportType.ConformanceStatementCertificate
      case ReportType.CONFORMANCE_OVERVIEW_CERTIFICATE =>
        models.Enums.ReportType.ConformanceOverviewCertificate
      case ReportType.CONFORMANCE_STATEMENT_DOCUMENTATION =>
        models.Enums.ReportType.ConformanceStatementDocumentationReport
      case ReportType.TEST_SUITE_DOCUMENTATION =>
        models.Enums.ReportType.TestSuiteDocumentationReport
      case ReportType.TEST_CASE_DOCUMENTATION =>
        models.Enums.ReportType.TestCaseDocumentationReport
      case ReportType.TEST_DATA_ARCHIVE =>
        models.Enums.ReportType.TestDataArchive
      case ReportType.ACTIVE_SESSIONS_EXPORT =>
        models.Enums.ReportType.ActiveSessionsExport
      case ReportType.COMPLETED_SESSIONS_EXPORT =>
        models.Enums.ReportType.CompletedSessionsExport
      case ReportType.CONFORMANCE_STATEMENTS_EXPORT =>
        models.Enums.ReportType.ConformanceStatementsExport
      case _ => throw new IllegalArgumentException("Unknown report type [%s]".formatted(data.value()))
    }
    reportType
  }

  private def toModelTriggerEventType(eventType: com.gitb.xml.export.TriggerEventType): Short = {
    require(eventType != null, "Enum value cannot be null")
    eventType match {
      case com.gitb.xml.export.TriggerEventType.ORGANISATION_CREATED => Enums.TriggerEventType.OrganisationCreated.id.toShort
      case com.gitb.xml.export.TriggerEventType.ORGANISATION_UPDATED => Enums.TriggerEventType.OrganisationUpdated.id.toShort
      case com.gitb.xml.export.TriggerEventType.SYSTEM_CREATED => Enums.TriggerEventType.SystemCreated.id.toShort
      case com.gitb.xml.export.TriggerEventType.SYSTEM_UPDATED => Enums.TriggerEventType.SystemUpdated.id.toShort
      case com.gitb.xml.export.TriggerEventType.CONFORMANCE_STATEMENT_CREATED => Enums.TriggerEventType.ConformanceStatementCreated.id.toShort
      case com.gitb.xml.export.TriggerEventType.CONFORMANCE_STATEMENT_UPDATED => Enums.TriggerEventType.ConformanceStatementUpdated.id.toShort
      case com.gitb.xml.export.TriggerEventType.TEST_SESSION_SUCCEEDED => Enums.TriggerEventType.TestSessionSucceeded.id.toShort
      case com.gitb.xml.export.TriggerEventType.TEST_SESSION_FAILED => Enums.TriggerEventType.TestSessionFailed.id.toShort
      case com.gitb.xml.export.TriggerEventType.CONFORMANCE_STATEMENT_SUCCEEDED => Enums.TriggerEventType.ConformanceStatementSucceeded.id.toShort
      case com.gitb.xml.export.TriggerEventType.TEST_SESSION_STARTED => Enums.TriggerEventType.TestSessionStarted.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+eventType+"]")
    }
  }

  private def toModelTriggerServiceType(serviceType: com.gitb.xml.export.TriggerServiceType): Short = {
    require(serviceType != null, "Enum value cannot be null")
    serviceType match {
      case com.gitb.xml.export.TriggerServiceType.GITB => Enums.TriggerServiceType.GitbSoap.id.toShort
      case com.gitb.xml.export.TriggerServiceType.GITB_REST => Enums.TriggerServiceType.GitbRest.id.toShort
      case com.gitb.xml.export.TriggerServiceType.JSON => Enums.TriggerServiceType.Json.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+serviceType+"]")
    }
  }

  private def toModelTriggerFireExpressionType(expressionType: com.gitb.xml.export.TriggerFireExpressionType): Short = {
    require(expressionType != null, "Enum value cannot be null")
    expressionType match {
      case com.gitb.xml.export.TriggerFireExpressionType.TEST_CASE_IDENTIFIER => Enums.TriggerFireExpressionType.TestCaseIdentifier.id.toShort
      case com.gitb.xml.export.TriggerFireExpressionType.TEST_SUITE_IDENTIFIER => Enums.TriggerFireExpressionType.TestSuiteIdentifier.id.toShort
      case com.gitb.xml.export.TriggerFireExpressionType.ACTOR_IDENTIFIER => Enums.TriggerFireExpressionType.ActorIdentifier.id.toShort
      case com.gitb.xml.export.TriggerFireExpressionType.SPECIFICATION_NAME => Enums.TriggerFireExpressionType.SpecificationName.id.toShort
      case com.gitb.xml.export.TriggerFireExpressionType.SYSTEM_NAME => Enums.TriggerFireExpressionType.SystemName.id.toShort
      case com.gitb.xml.export.TriggerFireExpressionType.ORGANISATION_NAME => Enums.TriggerFireExpressionType.OrganisationName.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+expressionType+"]")
    }
  }

  private def toModelTriggerDataType(dataType: com.gitb.xml.export.TriggerDataType): Short = {
    require(dataType != null, "Enum value cannot be null")
    dataType match {
      case com.gitb.xml.export.TriggerDataType.COMMUNITY => Enums.TriggerDataType.Community.id.toShort
      case com.gitb.xml.export.TriggerDataType.ORGANISATION => Enums.TriggerDataType.Organisation.id.toShort
      case com.gitb.xml.export.TriggerDataType.SYSTEM => Enums.TriggerDataType.System.id.toShort
      case com.gitb.xml.export.TriggerDataType.SPECIFICATION => Enums.TriggerDataType.Specification.id.toShort
      case com.gitb.xml.export.TriggerDataType.ACTOR => Enums.TriggerDataType.Actor.id.toShort
      case com.gitb.xml.export.TriggerDataType.TEST_SESSION => Enums.TriggerDataType.TestSession.id.toShort
      case com.gitb.xml.export.TriggerDataType.TEST_REPORT => Enums.TriggerDataType.TestReport.id.toShort
      case com.gitb.xml.export.TriggerDataType.ORGANISATION_PARAMETER => Enums.TriggerDataType.OrganisationParameter.id.toShort
      case com.gitb.xml.export.TriggerDataType.SYSTEM_PARAMETER => Enums.TriggerDataType.SystemParameter.id.toShort
      case com.gitb.xml.export.TriggerDataType.DOMAIN_PARAMETER => Enums.TriggerDataType.DomainParameter.id.toShort
      case com.gitb.xml.export.TriggerDataType.STATEMENT_PARAMETER => Enums.TriggerDataType.StatementParameter.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+dataType+"]")
    }
  }

  private def toModelTrigger(modelTriggerId: Option[Long], data: com.gitb.xml.export.Trigger, communityId: Long, ctx: ImportContext): models.Trigger = {
    val modelTrigger = models.Triggers(modelTriggerId.getOrElse(0L), data.getName, Option(data.getDescription),
      data.getUrl, toModelTriggerEventType(data.getEventType), toModelTriggerServiceType(data.getServiceType),
      Option(data.getOperation), data.isActive, None, None, communityId)
    var modelDataItems: Option[List[models.TriggerData]] = None
    if (data.getDataItems != null) {
      val modelDataItemsToProcess = ListBuffer[models.TriggerData]()
      data.getDataItems.getTriggerDataItem.asScala.foreach { dataItem =>
        var dataId: Option[Long] = None
        if (dataItem.getDataType == com.gitb.xml.export.TriggerDataType.ORGANISATION_PARAMETER) {
          dataId = getProcessedDbId(dataItem.getData, ImportItemType.OrganisationProperty, ctx)
        } else if (dataItem.getDataType == com.gitb.xml.export.TriggerDataType.SYSTEM_PARAMETER) {
          dataId = getProcessedDbId(dataItem.getData, ImportItemType.SystemProperty, ctx)
        } else if (dataItem.getDataType == com.gitb.xml.export.TriggerDataType.DOMAIN_PARAMETER) {
          dataId = getProcessedDbId(dataItem.getData, ImportItemType.DomainParameter, ctx)
        } else if (dataItem.getDataType == com.gitb.xml.export.TriggerDataType.STATEMENT_PARAMETER) {
          dataId = getProcessedDbId(dataItem.getData, ImportItemType.EndpointParameter, ctx)
        } else {
          dataId = Some(-1)
        }
        // This might be referring to an organisation, system or domain property that does not exist
        if (dataId.isDefined) {
          modelDataItemsToProcess += models.TriggerData(toModelTriggerDataType(dataItem.getDataType), dataId.get, modelTriggerId.getOrElse(0L))
        }
      }
      modelDataItems = Some(modelDataItemsToProcess.toList)
    }
    var modelFireExpressions: Option[List[models.TriggerFireExpression]] = None
    if (data.getFireExpressions != null) {
      val expressions = ListBuffer[models.TriggerFireExpression]()
      data.getFireExpressions.getTriggerFireExpression.asScala.foreach { expression =>
        expressions += models.TriggerFireExpression(0L, expression.getExpression, toModelTriggerFireExpressionType(expression.getExpressionType), expression.isNotMatch, modelTriggerId.getOrElse(0L))
      }
      if (expressions.nonEmpty) {
        modelFireExpressions = Some(expressions.toList)
      }
    }
    new models.Trigger(modelTrigger, modelDataItems, modelFireExpressions)
  }

  private def toModelCommunityResource(data: com.gitb.xml.export.CommunityResource, communityId: Long): models.CommunityResources = {
    models.CommunityResources(0L, data.getName, Option(data.getDescription), communityId)
  }

  private def toModelTestFlag(modelTestFlagId: Option[Long], data: com.gitb.xml.export.TestFlag, communityId: Long): models.TestFlags = {
    models.TestFlags(modelTestFlagId.getOrElse(0L), data.getName, Option(data.getDescription), data.getColour,
      Option(data.getPublicName), Option(data.getPublicColour), data.isAdminOnly, data.isHasConformancePriority,data.getDisplayOrder.toShort, communityId)
  }

  private def toModelSystemAdministrator(data: com.gitb.xml.export.SystemAdministrator, userId: Option[Long], organisationId: Long, importSettings: ImportSettings): models.Users = {
    toModelUser(data, userId, Enums.UserRole.SystemAdmin.id.toShort, organisationId, importSettings)
  }

  private def toModelAdministrator(data: com.gitb.xml.export.CommunityAdministrator, userId: Option[Long], organisationId: Long, importSettings: ImportSettings): models.Users = {
    toModelUser(data, userId, Enums.UserRole.CommunityAdmin.id.toShort, organisationId, importSettings)
  }

  private def toModelOrganisationUser(data: com.gitb.xml.export.OrganisationUser, userId: Option[Long], userRole: Short, organisationId: Long, importSettings: ImportSettings): models.Users = {
    toModelUser(data, userId, userRole, organisationId, importSettings)
  }

  private def toModelUserPreferences(data: com.gitb.xml.export.User): Option[models.UserPreferences] = {
    Option(data.getPreferences).map(x => {
      models.UserPreferences(0L, Option(x.isMenuCollapsed).forall(_.booleanValue()), Option(x.isStatementsCollapsed).exists(_.booleanValue()),
        Option(x.getPageSize).map(_.shortValue()).getOrElse(10), toModelHomePageType(x.getHomePageType), Option(x.getOwnSessions).getOrElse(""),
        Option(x.getAllSessions).getOrElse(""), Option(x.isStatementsListView).exists(_.booleanValue()),
        Option(x.isMessagesSplitView).exists(_.booleanValue()), 0L)
    })
  }

  private def toModelHomePageType(data: com.gitb.xml.export.HomePageType): Short = {
    val homePageType = Option(data) match {
      case Some(com.gitb.xml.export.HomePageType.CONFORMANCE_DASHBOARD) => models.Enums.HomePageType.CONFORMANCE_DASHBOARD
      case _ => models.Enums.HomePageType.LANDING_PAGE
    }
    homePageType.id.toShort
  }

  /**
   * The password information with which to update an existing user (none if the current one is to be kept).
   */
  private def passwordForUpdate(importSettings: ImportSettings, archivePassword: String, oneTimePassword: Boolean): Option[(String, Boolean)] = {
    if (importSettings.keepExistingPasswords) {
      None
    } else {
      Some((decrypt(importSettings, archivePassword), oneTimePassword))
    }
  }

  private def toModelUser(data: com.gitb.xml.export.User,userId: Option[Long], userRole: Short, organisationId: Long, importSettings: ImportSettings): models.Users = {
    models.Users(userId.getOrElse(0L), data.getName, data.getEmail, decrypt(importSettings, data.getPassword), data.isOnetimePassword, userRole, organisationId, None, None, Enums.UserSSOStatus.NotMigrated.id.toShort)
  }

  private def toModelUserRole(role: OrganisationRoleType): Short = {
    require(role != null, "Enum value cannot be null")
    role match {
      case OrganisationRoleType.ORGANISATION_ADMIN => Enums.UserRole.VendorAdmin.id.toShort
      case OrganisationRoleType.ORGANISATION_USER => Enums.UserRole.VendorUser.id.toShort
      case _ => throw new IllegalArgumentException("Unknown enum value ["+role+"]")
    }
  }

  private def isAvailableInDb(dataId: String, itemType: ImportItemType, ctx: ImportContext): Boolean = {
    dataId != null && ctx.processedIdMap.contains(itemType) && ctx.processedIdMap(itemType).contains(dataId)
  }

  private def getProcessedDbId(data: com.gitb.xml.export.ExportType, itemType: ImportItemType, ctx: ImportContext): Option[Long] = {
    if (data != null) {
      getProcessedDbId(data.getId, itemType, ctx)
    } else {
      None
    }
  }

  private def getProcessedDbId(dataId: String, itemType: ImportItemType, ctx: ImportContext): Option[Long] = {
    var dbId: Option[Long] = None
    if (dataId != null && ctx.processedIdMap.contains(itemType) && ctx.processedIdMap(itemType).contains(dataId)) {
      dbId = Some(ctx.processedIdMap(itemType)(dataId).toLong)
    }
    dbId
  }

  private def toModelTestCaseGroups(data: com.gitb.xml.export.TestSuite): Option[List[models.TestCaseGroup]] = {
    var exportedGroups: Option[List[models.TestCaseGroup]] = None
    if (data.getTestCaseGroups != null) {
      val groupsBuffer = ListBuffer[models.TestCaseGroup]()
      data.getTestCaseGroups.getTestCaseGroup.forEach { group =>
        groupsBuffer += models.TestCaseGroup(group.getId.hashCode, group.getIdentifier, Option(group.getName), Option(group.getDescription), 0L)
      }
      if (groupsBuffer.nonEmpty) {
        exportedGroups = Some(groupsBuffer.toList)
      }
    }
    exportedGroups
  }

  /**
   * The translations of the test case groups of an exported test suite. The archive is authoritative for them: all
   * translations of the name and description of a group are replaced by those of the archive. Groups are created again
   * when a test suite is saved, so these are recorded by the step that saves the test suite and its groups.
   */
  private def toGroupTexts(data: com.gitb.xml.export.TestSuite): Option[TestSuiteTdlTexts] = {
    Option(data.getTestCaseGroups).map { groups =>
      val groupTexts = groups.getTestCaseGroup.asScala.map { group =>
        group.getIdentifier -> TdlTexts(
          ExportTranslations.fromXml(DataTranslationManager.EntityTestCaseGroup, group.getDataTranslations),
          Set(DataTranslationManager.FieldName, DataTranslationManager.FieldDescription)
        )
      }.toMap
      TestSuiteTdlTexts(TdlTexts.empty, Map.empty, groupTexts, Map.empty, Map.empty)
    }
  }

  /**
   * The action to record the translations of the test cases of a test suite (the archive is authoritative for them).
   *
   * @param savedTestCases The saved test cases: identifier to (test case ID, whether it is new).
   */
  private def importTestCaseTranslations(ctx: ImportContext, testCases: List[com.gitb.xml.export.TestCase], savedTestCases: Map[String, (Long, Boolean)]): DBIO[_] = {
    val actions = testCases.flatMap { testCase =>
      savedTestCases.get(testCase.getIdentifier).map { saved =>
        importTranslationsAction(ctx, archiveTranslations(DataTranslationManager.EntityTestCase, testCase.getDataTranslations), Some(saved._1.toString))
      }
    }
    DBIO.seq(actions: _*)
  }

  private def createSharedTestSuite(data: com.gitb.xml.export.TestSuite, ctx: ImportContext, item: ImportItem): DBIO[Long] = {
    val domainId = getDomainIdFromParentItem(item)
    // File system operations
    val testSuitePaths = saveTestSuiteFiles(data, domainId, ctx)
    ctx.onFailureCalls += (() => {
      // Cleanup operation in case an error occurred.
      if (testSuitePaths.testSuiteFolder.exists()) {
        FileUtils.deleteDirectory(testSuitePaths.testSuiteFolder)
      }
    })
    var testCases: List[com.gitb.xml.export.TestCase] = null
    if (data.getTestCases != null && data.getTestCases.getTestCase != null) {
      testCases = data.getTestCases.getTestCase.asScala.toList
    } else {
      testCases = List.empty
    }
    val testCasesToUse = Some(toModelTestCases(testCases))
    val updateActions = testSuiteUpdateActions(None, testCases)
    val groups = toModelTestCaseGroups(data)
    val action = for {
      // Save test suite and test cases.
      stepSaveTestSuite <- testSuiteManager.stepSaveTestSuiteAndTestCases(toModelTestSuite(data, domainId, testSuitePaths.testSuiteFolder.getName, testCases.nonEmpty, testSuitePaths.testSuiteDefinitionPath, shared = true), None, testCasesToUse, testSuitePaths, groups, updateActions, toGroupTexts(data), ctx.onSuccessCalls)
      _ <- importTestCaseTranslations(ctx, testCases, stepSaveTestSuite.updatedTestCases)
      _ <- {
        // Needed to map specifications to shared test suites.
        ctx.sharedTestSuiteInfo += (stepSaveTestSuite.testSuite.id -> (testCasesToUse, stepSaveTestSuite.updatedTestCases))
        DBIO.successful(())
      }
    } yield stepSaveTestSuite.testSuite.id
    action
  }

  private def getDomainIdFromParentItem(item: ImportItem): Long = {
    val domainId = findDomainItem(item)
    if (domainId.nonEmpty && domainId.get.targetKey.nonEmpty) {
      domainId.get.targetKey.get.toLong
    } else {
      throw new IllegalStateException("Unable to determine domain ID for ["+item.itemType+"].")
    }
  }

  @scala.annotation.tailrec
  private def findDomainItem(item: ImportItem): Option[ImportItem] = {
    if (item.itemType == ImportItemType.Domain) {
      Some(item)
    } else if (item.parentItem.nonEmpty) {
      findDomainItem(item.parentItem.get)
    } else {
      None
    }
  }

  private def handleCommunityKeystore(exportedSettings: com.gitb.xml.export.SignatureSettings, communityId: Long, importSettings: ImportSettings): DBIO[_] = {
    if (exportedSettings == null) {
      // Delete
      communityManager.deleteCommunityKeystoreInternal(communityId)
    } else {
      // Update/Add
      // The keystore is stored as a data URL (in the archive it is either inline, as such, or a referenced file).
      val keystore = if (exportedSettings.getKeystoreFile != null) {
        MimeUtil.getFileAsDataURL(referencedFile(importSettings, exportedSettings.getKeystoreFile).toFile, "application/octet-stream")
      } else {
        exportedSettings.getKeystore
      }
      communityManager.saveCommunityKeystoreInternal(communityId, exportedSettings.getKeystoreType.value(),
        Some(keystore), Some(decrypt(importSettings, exportedSettings.getKeyPassword)),
        Some(decrypt(importSettings, exportedSettings.getKeystorePassword))
      )
    }
  }

  private def createTestSuite(data: com.gitb.xml.export.TestSuite, ctx: ImportContext, item: ImportItem): DBIO[Long] = {
    val domainId = getDomainIdFromParentItem(item)
    val specificationId = item.parentItem.get.targetKey.get.toLong
    // File system operations
    val testSuitePaths = saveTestSuiteFiles(data, domainId, ctx)
    ctx.onFailureCalls += (() => {
      // Cleanup operation in case an error occurred.
      if (testSuitePaths.testSuiteFolder.exists()) {
        FileUtils.deleteDirectory(testSuitePaths.testSuiteFolder)
      }
    })
    var testCases: List[com.gitb.xml.export.TestCase] = null
    if (data.getTestCases != null && data.getTestCases.getTestCase != null) {
      testCases = data.getTestCases.getTestCase.asScala.toList
    } else {
      testCases = List.empty
    }
    // Process DB operations
    val testCasesToUse = Some(toModelTestCases(testCases))
    val updateActions = testSuiteUpdateActions(Some(specificationId), testCases)
    val groups = toModelTestCaseGroups(data)
    val action = for {
      // Save test suite and test cases.
      stepSaveTestSuite <- testSuiteManager.stepSaveTestSuiteAndTestCases(toModelTestSuite(data, domainId, testSuitePaths.testSuiteFolder.getName, testCases.nonEmpty, testSuitePaths.testSuiteDefinitionPath, shared = false), None, testCasesToUse, testSuitePaths, groups, updateActions, toGroupTexts(data), ctx.onSuccessCalls)
      _ <- importTestCaseTranslations(ctx, testCases, stepSaveTestSuite.updatedTestCases)
      _ <- {
        if (ctx.savedSpecificationActors.contains(specificationId)) {
          // Make all actor and specification updates.
          testSuiteManager.stepUpdateTestSuiteSpecificationLinks(specificationId, stepSaveTestSuite.testSuite.id, testCasesToUse,
            ctx.savedSpecificationActors(specificationId).asJava, // savedActorIds
            stepSaveTestSuite.updatedTestCases)
        } else {
          DBIO.successful(())
        }
      }
    } yield stepSaveTestSuite.testSuite.id
    action
  }

  private def testSuiteUpdateActions(specification: Option[Long], testCases: List[com.gitb.xml.export.TestCase]): TestSuiteDeploymentAction = {
    val sharedTestSuite = specification.isEmpty
    val updateActors = if (sharedTestSuite) {
      None
    } else {
      Some(true)
    }
    val testCaseUpdates = if (sharedTestSuite) {
      None
    } else {
      Some(testCases.map { testCase =>
        new TestCaseDeploymentAction(testCase.getIdentifier, updateDefinition = Some(true), resetTestHistory = Some(false))
      })
    }
    new TestSuiteDeploymentAction(specification, PROCEED, updateTestSuite = true, updateActors, sharedTestSuite, testCaseUpdates)
  }

  private def updateSharedTestSuite(data: com.gitb.xml.export.TestSuite, ctx: ImportContext, item: ImportItem): DBIO[_] = {
    val domainId = getDomainIdFromParentItem(item)
    val testSuiteId = item.targetKey.get.toLong
    // File system operations
    val testSuitePaths = saveTestSuiteFiles(data, domainId, ctx)
    var testCases: List[com.gitb.xml.export.TestCase] = null
    if (data.getTestCases != null && data.getTestCases.getTestCase != null) {
      testCases = data.getTestCases.getTestCase.asScala.toList
    } else {
      testCases = List.empty
    }
    // Process DB operations
    val updateActions = testSuiteUpdateActions(None, testCases)
    val testCasesToUse = Some(toModelTestCases(testCases))
    val groups = toModelTestCaseGroups(data)
    val action = for {
      // Lookup existing test suite file (for later cleanup).
      existingTestSuiteFile <- PersistenceSchema.testSuites.filter(_.id === testSuiteId).map(x => x.filename).result.head
      // Update existing test suite and test cases.
      stepSaveTestSuite <- testSuiteManager.stepSaveTestSuiteAndTestCases(toModelTestSuite(data, domainId, testSuitePaths.testSuiteFolder.getName, testCases.nonEmpty, testSuitePaths.testSuiteDefinitionPath, shared = true), Some(testSuiteId), testCasesToUse, testSuitePaths, groups, updateActions, toGroupTexts(data), ctx.onSuccessCalls)
      _ <- importTestCaseTranslations(ctx, testCases, stepSaveTestSuite.updatedTestCases)
      _ <- {
        // Needed to map specifications to shared test suites.
        ctx.sharedTestSuiteInfo += (stepSaveTestSuite.testSuite.id -> (testCasesToUse, stepSaveTestSuite.updatedTestCases))
        DBIO.successful(())
      }
    } yield existingTestSuiteFile
    action.flatMap(existingTestSuiteFile => {
      ctx.onSuccessCalls += (() => {
        // Finally, delete the backup folder
        val existingTestSuiteFolder = repositoryUtils.getTestSuitePath(domainId, existingTestSuiteFile)
        if (existingTestSuiteFolder != null && existingTestSuiteFolder.exists()) {
          FileUtils.deleteDirectory(existingTestSuiteFolder)
        }
      })
      ctx.onFailureCalls += (() => {
        // Cleanup operations in case an error occurred.
        if (testSuitePaths.testSuiteFolder.exists()) {
          FileUtils.deleteDirectory(testSuitePaths.testSuiteFolder)
        }
      })
      DBIO.successful(())
    })
  }

  private def updateTestSuite(data: com.gitb.xml.export.TestSuite, ctx: ImportContext, item: ImportItem): DBIO[_] = {
    val domainId = getDomainIdFromParentItem(item)
    val specificationId = item.parentItem.get.targetKey.get.toLong
    val testSuiteId = item.targetKey.get.toLong
    // File system operations
    val testSuitePaths = saveTestSuiteFiles(data, domainId, ctx)
    var testCases: List[com.gitb.xml.export.TestCase] = null
    if (data.getTestCases != null && data.getTestCases.getTestCase != null) {
      testCases = data.getTestCases.getTestCase.asScala.toList
    } else {
      testCases = List.empty
    }
    // Process DB operations
    val updateActions = testSuiteUpdateActions(Some(specificationId), testCases)
    val testCasesToUse = Some(toModelTestCases(testCases))
    val groups = toModelTestCaseGroups(data)
    val action = for {
      // Lookup existing test suite file (for later cleanup).
      existingTestSuiteFile <- PersistenceSchema.testSuites.filter(_.id === testSuiteId).map(x => x.filename).result.head
      // Update existing test suite and test cases.
      stepSaveTestSuite <- testSuiteManager.stepSaveTestSuiteAndTestCases(toModelTestSuite(data, domainId, testSuitePaths.testSuiteFolder.getName, testCases.nonEmpty, testSuitePaths.testSuiteDefinitionPath, shared = false), Some(testSuiteId), testCasesToUse, testSuitePaths, groups, updateActions, toGroupTexts(data), ctx.onSuccessCalls)
      _ <- importTestCaseTranslations(ctx, testCases, stepSaveTestSuite.updatedTestCases)
      // Specification-related updates.
      _ <- if (ctx.savedSpecificationActors.contains(specificationId)) {
          testSuiteManager.stepUpdateTestSuiteSpecificationLinks(specificationId, testSuiteId, testCasesToUse,
            ctx.savedSpecificationActors(specificationId).asJava, // savedActorIds
            stepSaveTestSuite.updatedTestCases)
      } else {
        DBIO.successful(())
      }
    } yield existingTestSuiteFile
    action.flatMap(existingTestSuiteFile => {
      ctx.onSuccessCalls += (() => {
        // Finally, delete the backup folder
        val existingTestSuiteFolder = repositoryUtils.getTestSuitePath(domainId, existingTestSuiteFile)
        if (existingTestSuiteFolder != null && existingTestSuiteFolder.exists()) {
          FileUtils.deleteDirectory(existingTestSuiteFolder)
        }
      })
      ctx.onFailureCalls += (() => {
        // Cleanup operations in case an error occurred.
        if (testSuitePaths.testSuiteFolder.exists()) {
          FileUtils.deleteDirectory(testSuitePaths.testSuiteFolder)
        }
      })
      DBIO.successful(())
    })
  }

  private def loadExistingSystemSettingsData(canManageSettings: Boolean, ctx: ImportContext): Future[(ImportContext, Option[Long])] = {
    if (canManageSettings) {
      // System resources
      val fSystemResources = loadIfApplicable(ctx.importTargets.hasSystemResources,
        () => DB.run(PersistenceSchema.communityResources.filter(_.community === Constants.DefaultCommunityId).map(_.id).result)
      )
      // Themes
      val fThemes = loadIfApplicable(ctx.importTargets.hasThemes,
        () => DB.run(PersistenceSchema.themes.filter(_.custom === true).map(_.id).result)
      )
      // Default landing pages, legal notices and error templates
      val fDefaultCustomContent = loadCustomContentIds(Constants.DefaultCommunityId, ctx.importTargets.hasDefaultLandingPages, ctx.importTargets.hasDefaultLegalNotices, ctx.importTargets.hasDefaultErrorTemplates)
      val fDefaultLandingPages = fDefaultCustomContent.map(_.get(models.Enums.CustomContentType.LandingPage))
      val fDefaultLegalNotices = fDefaultCustomContent.map(_.get(models.Enums.CustomContentType.LegalNotice))
      val fDefaultErrorTemplates = fDefaultCustomContent.map(_.get(models.Enums.CustomContentType.ErrorTemplate))
      // System administrators
      val fSystemAdministrators = loadIfApplicable(!Configurations.AUTHENTICATION_SSO_ENABLED && ctx.importTargets.hasSystemAdministrators,
        () => exportManager.loadSystemAdministrators()
      )
      // System configurations
      val fSystemConfigurations = loadIfApplicable(ctx.importTargets.hasSystemConfigurations,
        () => systemConfigurationManager.getEditableSystemConfigurationValues(onlyPersisted = true)
      )
      // Translations
      val fTranslationOverrides = loadIfApplicable(ctx.importTargets.hasTranslationOverrides,
        () => DB.run(PersistenceSchema.translationOverrides.map(_.language).result)
      )
      for {
        systemResources <- fSystemResources
        themes <- fThemes
        defaultLandingPages <- fDefaultLandingPages
        defaultLegalNotices <- fDefaultLegalNotices
        defaultErrorTemplates <- fDefaultErrorTemplates
        systemAdministrators <- fSystemAdministrators
        systemConfigurations <- fSystemConfigurations
        translationOverrides <- fTranslationOverrides
      } yield {
        var systemAdminOrganisationId: Option[Long] = None
        systemResources.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.SystemResource) += x.toString))
        themes.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Theme) += x.toString))
        defaultLandingPages.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.DefaultLandingPage) += x.toString))
        defaultLegalNotices.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.DefaultLegalNotice) += x.toString))
        defaultErrorTemplates.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.DefaultErrorTemplate) += x.toString))
        systemAdministrators.foreach(admins => {
          admins.foreach(x => ctx.existingIds.map(ImportItemType.SystemAdministrator) += x.id.toString)
          systemAdminOrganisationId = admins.headOption.map(_.organization)
        })
        systemConfigurations.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.SystemConfiguration) += x.config.name))
        translationOverrides.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.TranslationOverride) += x))
        (ctx, systemAdminOrganisationId)
      }
    } else {
      Future.successful((ctx, None))
    }
  }

  private def completeSystemSettingsImportInternal(exportedSettings: com.gitb.xml.export.Settings, ctx: ImportContext, canManageSettings: Boolean, ownUserId: Option[Long], referenceUserEmails: mutable.Set[String], systemAdminOrganisationId: Option[Long]): DBIO[_] = {
    if (canManageSettings) {
      for {
        // Resources
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getResources != null) {
            exportedSettings.getResources.getResource.asScala.foreach { exportedContent =>
              dbActions += processFromArchive(ImportItemType.SystemResource, exportedContent, exportedContent.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.CommunityResource, _: ImportItem) => {
                    val fileToStore = binaryContentToTempFile(ctx, data.getContent, data.getContentFile)
                    ctx.onFailureCalls += (() => if (fileToStore.exists()) { FileUtils.deleteQuietly(fileToStore) })
                    communityResourceManager.createCommunityResourceInternal(toModelCommunityResource(data, Constants.DefaultCommunityId), fileToStore, ctx.onSuccessCalls)
                  },
                  (data: com.gitb.xml.export.CommunityResource, targetKey: String, _: ImportItem) => {
                    val fileToStore = binaryContentToTempFile(ctx, data.getContent, data.getContentFile)
                    ctx.onFailureCalls += (() => if (fileToStore.exists()) { FileUtils.deleteQuietly(fileToStore) })
                    communityResourceManager.updateCommunityResourceInternal(Some(Constants.DefaultCommunityId), targetKey.toLong, Some(data.getName), Some(Option(data.getDescription)), Some(fileToStore), ctx.onSuccessCalls)
                  }
                )
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.SystemResource, ctx,
            (targetKey: String, _: ImportItem) => {
              communityResourceManager.deleteCommunityResourceInternal(Some(Constants.DefaultCommunityId), targetKey.toLong, ctx.onSuccessCalls)
            }
          )
        }
        // Themes
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getThemes != null) {
            exportedSettings.getThemes.getTheme.asScala.foreach { theme =>
              dbActions += processFromArchive(ImportItemType.Theme, theme, theme.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.Theme, _: ImportItem) => {
                    // Only allow the active theme to be changed if this is a sandbox import
                    systemConfigurationManager.createThemeInternal(None, toModelTheme(None, data), toModelThemeFiles(data, ctx), canActivateTheme = ctx.importSettings.sandboxImport, ctx.onSuccessCalls)
                  },
                  (data: com.gitb.xml.export.Theme, targetKey: String, _: ImportItem) => {
                    // Only allow the active theme to be changed if this is a sandbox import
                    systemConfigurationManager.updateThemeInternal(toModelTheme(Some(targetKey.toLong), data), toModelThemeFiles(data, ctx), canActivateTheme = ctx.importSettings.sandboxImport, ctx.onSuccessCalls)
                  }
                )
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.Theme, ctx,
            (targetKey: String, _: ImportItem) => {
              systemConfigurationManager.deleteThemeInternal(targetKey.toLong, ctx.onSuccessCalls)
            }
          )
        }
        // Landing pages
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getLandingPages != null) {
            exportedSettings.getLandingPages.getLandingPage.asScala.foreach { exportedContent =>
              dbActions += processFromArchive(ImportItemType.DefaultLandingPage, exportedContent, exportedContent.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.LandingPage, _: ImportItem) => {
                    customContentManager.createCustomContentInternal(toModelLandingPage(data, Constants.DefaultCommunityId))
                  },
                  (data: com.gitb.xml.export.LandingPage, targetKey: String, _: ImportItem) => {
                    customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, Constants.DefaultCommunityId)
                  }
                ),
                archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.DefaultLandingPage, ctx,
            (targetKey: String, _: ImportItem) => {
              customContentManager.deleteCustomContentInternal(targetKey.toLong)
            }
          )
        }
        // Legal notices
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getLegalNotices != null) {
            exportedSettings.getLegalNotices.getLegalNotice.asScala.foreach { exportedContent =>
              dbActions += processFromArchive(ImportItemType.DefaultLegalNotice, exportedContent, exportedContent.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.LegalNotice, _: ImportItem) => {
                    customContentManager.createCustomContentInternal(toModelLegalNotice(data, Constants.DefaultCommunityId))
                  },
                  (data: com.gitb.xml.export.LegalNotice, targetKey: String, _: ImportItem) => {
                    customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, Constants.DefaultCommunityId)
                  }
                ),
                archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.DefaultLegalNotice, ctx,
            (targetKey: String, _: ImportItem) => {
              customContentManager.deleteCustomContentInternal(targetKey.toLong)
            }
          )
        }
        // Error templates
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getErrorTemplates != null) {
            exportedSettings.getErrorTemplates.getErrorTemplate.asScala.foreach { exportedContent =>
              dbActions += processFromArchive(ImportItemType.DefaultErrorTemplate, exportedContent, exportedContent.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.ErrorTemplate, _: ImportItem) => {
                    customContentManager.createCustomContentInternal(toModelErrorTemplate(data, Constants.DefaultCommunityId))
                  },
                  (data: com.gitb.xml.export.ErrorTemplate, targetKey: String, _: ImportItem) => {
                    customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, Constants.DefaultCommunityId)
                  }
                ),
                archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.DefaultErrorTemplate, ctx,
            (targetKey: String, _: ImportItem) => {
              customContentManager.deleteCustomContentInternal(targetKey.toLong)
            }
          )
        }
        // Administrators
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (!Configurations.AUTHENTICATION_SSO_ENABLED && exportedSettings.getAdministrators != null) {
            exportedSettings.getAdministrators.getAdministrator.asScala.foreach { exportedUser =>
              dbActions += processFromArchive(ImportItemType.SystemAdministrator, exportedUser, exportedUser.getId, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.SystemAdministrator, _: ImportItem) => {
                    if (!referenceUserEmails.contains(exportedUser.getEmail.toLowerCase) && systemAdminOrganisationId.isDefined) {
                      referenceUserEmails += exportedUser.getEmail.toLowerCase
                      val user = toModelSystemAdministrator(data, None, systemAdminOrganisationId.get, ctx.importSettings)
                      val preferences = toModelUserPreferences(data)
                      userManager.createUserInternal(user, preferences, Constants.DefaultCommunityId)
                    } else {
                      DBIO.successful(())
                    }
                  },
                  (data: com.gitb.xml.export.SystemAdministrator, targetKey: String, _: ImportItem) => {
                    /*
                      We don't update the email as this must anyway be already matching (this was how the user was found
                      to be existing). Not updating the email avoids the need to check that the email is unique with respect
                      to other users.
                     */
                    userManager.updateUserInternal(targetKey.toLong, data.getName, passwordForUpdate(ctx.importSettings, data.getPassword, data.isOnetimePassword), None, toModelUserPreferences(data))
                  }
                )
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          if (!Configurations.AUTHENTICATION_SSO_ENABLED) {
            processRemaining(ImportItemType.SystemAdministrator, ctx,
              (targetKey: String, _: ImportItem) => {
                val userId = targetKey.toLong
                if (ownUserId.isDefined && ownUserId.get.longValue() != userId) {
                  // Avoid deleting self
                  userManager.deleteUsersInternal(Seq(userId))
                } else {
                  DBIO.successful(())
                }
              }
            )
          } else {
            DBIO.successful(())
          }
        }
        // System configurations
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getSystemConfigurations != null) {
            // The translations of the welcome page travel with its texts (or, if there are none, with its message).
            val welcomeTextsInArchive = exportedSettings.getSystemConfigurations.getConfig.asScala.exists(config => config.getName == Constants.WelcomeTexts && config.getValue != null)
            exportedSettings.getSystemConfigurations.getConfig.asScala.foreach { config =>
              val welcomeTranslations = if (config.getName == Constants.WelcomeTexts || (config.getName == Constants.WelcomeMessage && !welcomeTextsInArchive)) {
                archiveTranslations(DataTranslationManager.EntityWelcomePage, config.getDataTranslations, fixedEntityId = Some(DataTranslationManager.WelcomePageId))
              } else {
                None
              }
              dbActions += processFromArchive(ImportItemType.SystemConfiguration, config, config.getName, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.SystemConfiguration, _: ImportItem) => {
                    handleSystemParameter(data, ctx)
                  },
                  (data: com.gitb.xml.export.SystemConfiguration, _: String, _: ImportItem) => {
                    handleSystemParameter(data, ctx)
                  }
                ),
                welcomeTranslations
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.SystemConfiguration, ctx,
            (targetKey: String, _: ImportItem) => {
              if (systemConfigurationManager.isEditableSystemParameter(targetKey)) {
                if (targetKey == Constants.WelcomeTexts) {
                  // Resetting the welcome page content also removes its translations.
                  ctx.onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityWelcomePage, None))
                  systemConfigurationManager.updateSystemParameterInternal(targetKey, None, applySetting = true)
                    .andThen(dataTranslationManager.deleteAction(DataTranslationManager.EntityWelcomePage, List(DataTranslationManager.WelcomePageId)))
                } else {
                  systemConfigurationManager.updateSystemParameterInternal(targetKey, None, applySetting = true)
                }
              } else {
                DBIO.successful(())
              }
            }
          )
        }
        // Translations
        _ <- {
          val dbActions = ListBuffer[DBIO[_]]()
          if (exportedSettings.getTranslationOverrides != null) {
            exportedSettings.getTranslationOverrides.getTranslationOverride.asScala.foreach { exportedOverride =>
              dbActions += processFromArchive(ImportItemType.TranslationOverride, exportedOverride, exportedOverride.getLanguage, ctx,
                ImportCallbacks.set(
                  (data: com.gitb.xml.export.TranslationOverride, _: ImportItem) => {
                    importTranslationOverride(data)
                  },
                  (data: com.gitb.xml.export.TranslationOverride, _: String, _: ImportItem) => {
                    importTranslationOverride(data)
                  }
                )
              )
            }
          }
          toDBIO(dbActions)
        }
        _ <- {
          processRemaining(ImportItemType.TranslationOverride, ctx,
            (targetKey: String, _: ImportItem) => {
              // The texts of a language added by an administrator go with its names.
              for {
                _ <- PersistenceSchema.translationOverrides.filter(_.language === targetKey).delete
                _ <- PersistenceSchema.dataTranslations
                  .filter(_.entityType === DataTranslationManager.EntityLanguage)
                  .filter(_.entityId === targetKey)
                  .delete
              } yield ()
            }
          )
        }
        _ <- {
          if (ctx.importTargets.hasTranslationOverrides) {
            // Make the imported translations effective once the changes are committed.
            ctx.onSuccessCalls += (() => {
              translationOverrideManager.reload().flatMap(_ => dataTranslationManager.changed(DataTranslationManager.EntityLanguage, None))
            })
          }
          DBIO.successful(())
        }
      } yield ()
    } else {
      DBIO.successful(())
    }
  }

  /**
   * Record the texts of a language set by administrators and, for a language that is not built in, its names. Texts that
   * are not valid for the language (or names that are not valid) are not imported.
   */
  private def importTranslationOverride(data: com.gitb.xml.export.TranslationOverride): DBIO[_] = {
    val language = Option(data.getLanguage).map(_.trim.toLowerCase).getOrElse("")
    if (!managers.translations.TranslationValidator.isValidLanguage(language) || StringUtils.isBlank(data.getContent)) {
      DBIO.successful(())
    } else {
      val updatedAt = Option(data.getUpdatedAt).map(x => new java.sql.Timestamp(x.toGregorianCalendar.getTimeInMillis)).getOrElse(new java.sql.Timestamp(java.lang.System.currentTimeMillis()))
      val names = Option(data.getNames).map(_.getTranslation.asScala.map(x => x.getLanguage -> x.getValue).toMap).getOrElse(Map.empty[String, String])
      val namesAction = if (names.nonEmpty && !i18nManager.isBuiltInLanguage(language)) {
        DataTranslationRegistry.prepare(DataTranslationManager.EntityLanguage, Map(DataTranslationManager.FieldName -> names)) match {
          case Right(prepared) => dataTranslationManager.replaceAction(DataTranslationManager.EntityLanguage, language, prepared)
          case Left(_) => DBIO.successful(())
        }
      } else {
        DBIO.successful(())
      }
      for {
        _ <- PersistenceSchema.translationOverrides.insertOrUpdate(models.TranslationOverrides(language, data.getContent, TranslationOverrideManager.baselineToJson(Option(data.getBaseline).map(_.getEntry.asScala.map(entry => entry.getKey -> entry.getValue).toList).getOrElse(List.empty)), updatedAt))
        _ <- namesAction
      } yield ()
    }
  }

  private def handleSystemParameter(data: com.gitb.xml.export.SystemConfiguration, ctx: ImportContext): DBIO[_] = {
    if (systemConfigurationManager.isEditableSystemParameter(data.getName)) {
      var valueToSet = Option(data.getValue)
      if (valueToSet.isDefined) {
        if (data.getName == Constants.DemoAccount) {
          // Make sure the demo account ID matches the after-import result for the demo user account.
          valueToSet = ctx.processedIdMap.get(ImportItemType.OrganisationUser).flatMap(_.get(valueToSet.get))
        } else if (data.getName == Constants.EmailSettings) {
          // Make sure SMTP password is encrypted with target master key.
          valueToSet = prepareSmtpSettings(valueToSet, ctx.importSettings)
        }
      }
      systemConfigurationManager.updateSystemParameterInternal(data.getName, valueToSet, applySetting = true)
    } else {
      DBIO.successful(())
    }
  }

  private def loadExistingDomainData(ctx: ImportContext, domainId: Long): Future[ImportContext] = {
    // Load values pertinent to domain to ensure we are modifying items within (for security purposes).
    // Domain
    val fDomain = DB.run(
      PersistenceSchema.domains.filter(_.id === domainId).map(_.id).result.headOption
    )
    // Shared test suites
    val fSharedTestSuites = loadIfApplicable(ctx.importTargets.hasTestSuites,
      () => DB.run(PersistenceSchema.testSuites
        .filter(_.domain === domainId)
        .filter(_.shared)
        .map(_.id)
        .result
      )
    )
    // Specifications
    val fSpecifications = loadIfApplicable(ctx.importTargets.hasSpecifications,
      () => DB.run(PersistenceSchema.specifications.filter(_.domain === domainId).map(_.id).result)
    )
    // Specification groups
    val fSpecificationGroups = loadIfApplicable(ctx.importTargets.hasSpecifications,
      () => DB.run(PersistenceSchema.specificationGroups.filter(_.domain === domainId).map(_.id).result)
    )
    // Test suites
    val fTestSuites = loadIfApplicable(ctx.importTargets.hasSpecifications && ctx.importTargets.hasTestSuites,
      () => DB.run(PersistenceSchema.testSuites
        .join(PersistenceSchema.specificationHasTestSuites).on(_.id === _.testSuiteId)
        .filter(_._1.domain === domainId)
        .map(_._1.id)
        .result
      )
    )
    // Actors
    val fActors = loadIfApplicable(ctx.importTargets.hasSpecifications && ctx.importTargets.hasActors,
      () => DB.run(PersistenceSchema.actors
          .filter(_.domain === domainId)
          .map(_.id)
          .result
      )
    )
    // Endpoints
    val fEndpoints = loadIfApplicable(ctx.importTargets.hasSpecifications && ctx.importTargets.hasActors && ctx.importTargets.hasEndpoints,
      () => DB.run(PersistenceSchema.endpoints
        .join(PersistenceSchema.actors).on(_.actor === _.id)
        .filter(_._2.domain === domainId)
        .map(_._1.id)
        .result
      )
    )
    // Endpoint parameters
    val fEndpointParameters = loadIfApplicable(ctx.importTargets.hasSpecifications && ctx.importTargets.hasActors && ctx.importTargets.hasEndpoints && ctx.importTargets.hasEndpointParameters,
      () => DB.run(PersistenceSchema.parameters
          .join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
          .join(PersistenceSchema.actors).on(_._2.actor === _.id)
          .filter(_._2.domain === domainId)
          .map(_._1._1.id)
          .result
      )
    )
    // Domain parameters
    val fDomainParameters = loadIfApplicable(ctx.importTargets.hasDomainParameters,
      () => DB.run(PersistenceSchema.domainParameters.filter(_.domain === domainId).map(_.id).result)
    )
    // Test services
    val fTestServices = loadIfApplicable(ctx.importTargets.hasTestServices,
      () => DB.run(PersistenceSchema.testServices
        .join(PersistenceSchema.domainParameters).on(_.parameter === _.id)
        .filter(_._2.domain === domainId).map(_._1.id).result)
    )
    for {
      domain              <- fDomain
      sharedTestSuites    <- fSharedTestSuites
      specifications      <- fSpecifications
      specificationGroups <- fSpecificationGroups
      testSuites          <- fTestSuites
      actors              <- fActors
      endpoints           <- fEndpoints
      endpointParameters  <- fEndpointParameters
      domainParameters    <- fDomainParameters
      testServices        <- fTestServices
    } yield {
      domain.foreach(x => ctx.existingIds.map(ImportItemType.Domain) += x.toString)
      sharedTestSuites.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.TestSuite) += x.toString))
      specifications.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Specification) += x.toString))
      specificationGroups.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.SpecificationGroup) += x.toString))
      testSuites.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.TestSuite) += x.toString))
      actors.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Actor) += x.toString))
      endpoints.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Endpoint) += x.toString))
      endpointParameters.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.EndpointParameter) += x.toString))
      domainParameters.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.DomainParameter) += x.toString))
      testServices.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.TestService) += x.toString))
      ctx
    }
  }

  private def recordSkippedActor(exportedActor: com.gitb.xml.export.Actor, ctx: ImportContext): Unit = {
    ctx.importItemMaps.sourceMap.get(ImportItemType.Actor).flatMap(_.get(exportedActor.getId)).foreach { item =>
      val skipped = item.itemChoice.contains(ImportItemChoice.Skip) || item.itemChoice.contains(ImportItemChoice.SkipProcessChildren)
      if (skipped && item.targetKey.exists(ctx.existingIds.map(ImportItemType.Actor).contains)) {
        item.parentItem.flatMap(_.targetKey).foreach { specificationId =>
          ctx.savedSpecificationActors.getOrElseUpdate(specificationId.toLong, mutable.Map[String, Long]()) += (exportedActor.getActorId -> item.targetKey.get.toLong)
        }
      }
    }
  }

  private def completeDomainImportInternal(exportedDomain: com.gitb.xml.export.Domain, ctx: ImportContext, canAddOrDeleteDomain: Boolean, linkedToCommunity: Boolean): DBIO[_] = {
    var createdDomainId: Option[Long] = None
    // Ensure that a domain cannot be created or added without appropriate access.
    if (!canAddOrDeleteDomain) {
      var domainImportItem: Option[ImportItem] = None
      if (ctx.importItemMaps.sourceMap.contains(ImportItemType.Domain) && ctx.importItemMaps.sourceMap(ImportItemType.Domain).nonEmpty) {
        domainImportItem = Some(ctx.importItemMaps.sourceMap(ImportItemType.Domain).head._2)
      } else if (ctx.importItemMaps.targetMap.contains(ImportItemType.Domain) && ctx.importItemMaps.targetMap(ImportItemType.Domain).nonEmpty) {
        domainImportItem = Some(ctx.importItemMaps.targetMap(ImportItemType.Domain).head._2)
      }
      if (domainImportItem.isDefined) {
        // The only way this wouldn't be defined is if there is no domain linked to the community, neither in the export source nor in the export target.
        if (domainImportItem.get.itemMatch != ImportItemMatch.Both) {
          // Force the deletion or creation to be skipped.
          domainImportItem.get.itemChoice = Some(ImportItemChoice.Skip)
        }
      }
    }
    val dbAction = for {
      _ <- {
        // Domain
        processFromArchive(ImportItemType.Domain, exportedDomain, exportedDomain.getId, ctx,
          ImportCallbacks.set(
            (data: com.gitb.xml.export.Domain, _: ImportItem) => {
              val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
              val shortNameToUse = if (!linkedToCommunity && ctx.importSettings.shortNameReplacement.isDefined) {
                ctx.importSettings.shortNameReplacement.get
              } else {
                data.getShortName
              }
              val fullNameToUse = if (!linkedToCommunity && ctx.importSettings.fullNameReplacement.isDefined) {
                ctx.importSettings.fullNameReplacement.get
              } else {
                data.getFullName
              }
              domainManager.createDomainForImport(models.Domain(0L,
                shortNameToUse,
                fullNameToUse,
                Option(data.getDescription), Option(data.getReportMetadata), apiKey, Option(data.getTags)))
            },
            (data: com.gitb.xml.export.Domain, targetKey: String, _: ImportItem) => {
              val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
              domainManager.updateDomainInternal(targetKey.toLong, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getReportMetadata), Some(apiKey), Option(data.getTags))
            },
            (_: com.gitb.xml.export.Domain, targetKey: Any, _: ImportItem) => {
              // Record this in case we need to do a global cleanup.
              createdDomainId = Some(targetKey.asInstanceOf[Long])
              // In case of a failure delete the created domain test suite folder (if one was created later on).
              ctx.onFailureCalls += (() => {
                val domainFolder = repositoryUtils.getDomainTestSuitesPath(createdDomainId.get)
                if (domainFolder.exists()) {
                  FileUtils.deleteQuietly(domainFolder)
                }
              })
            }
          ),
          archiveTranslations(DataTranslationManager.EntityDomain, exportedDomain.getDataTranslations)
        )
      }
      _ <- {
        processRemaining(ImportItemType.Domain, ctx,
          (targetKey: String, _: ImportItem) => {
            domainManager.deleteDomainInternal(targetKey.toLong, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Domain parameters
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getParameters != null) {
          exportedDomain.getParameters.getParameter.asScala.foreach { parameter =>
            dbActions += processFromArchive(ImportItemType.DomainParameter, parameter, parameter.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.DomainParameter, item: ImportItem) => {
                  val domainId = getDomainIdFromParentItem(item)
                  val fileData = parameterFileMetadata(ctx, data.getType, isDomainParameter = true, data.getValue, data.getValueFile)
                  domainParameterManager.createDomainParameterInternal(
                    models.DomainParameter(0L, data.getName, Option(data.getDescription),
                      fileData._1, manageEncryptionIfNeeded(ctx.importSettings, data.getType, Option(data.getValue)), data.isInTests,
                      fileData._2, data.isTestService, domainId), fileData._3, ctx.onSuccessCalls)
                },
                (data: com.gitb.xml.export.DomainParameter, targetKey: String, item: ImportItem) => {
                  val domainId = getDomainIdFromParentItem(item)
                  val fileData = parameterFileMetadata(ctx, data.getType, isDomainParameter = true, data.getValue, data.getValueFile)
                  domainParameterManager.updateDomainParameterInternal(domainId,
                    targetKey.toLong, data.getName, Option(data.getDescription), fileData._1,
                    manageEncryptionIfNeeded(ctx.importSettings, data.getType, Option(data.getValue)), data.isInTests, data.isTestService,
                    fileData._2, fileData._3, ctx.onSuccessCalls)
                }
              )
            )
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.DomainParameter, ctx,
          (targetKey: String, item: ImportItem) => {
            val domainId = getDomainIdFromParentItem(item)
            domainParameterManager.deleteDomainParameter(domainId, targetKey.toLong, checkToDeleteLinkedTestService = true, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Test services
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getTestServices != null) {
          exportedDomain.getTestServices.getService.asScala.foreach { testService =>
            dbActions += processFromArchive(ImportItemType.TestService, testService, testService.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.TestService, _: ImportItem) => {
                  val processedDomainParameterId = ctx.processedIdMap.get(ImportItemType.DomainParameter).flatMap(_.get(data.getParameter.getId)).map(_.toLong)
                  if (processedDomainParameterId.isDefined) {
                    domainParameterManager.createTestServiceInternal(toModelTestService(data, processedDomainParameterId.get, None, ctx.importSettings), checkApiKeyUniqueness = true)
                  } else {
                    DBIO.successful("")
                  }
                },
                (data: com.gitb.xml.export.TestService, targetKey: String, _: ImportItem) => {
                  val processedDomainParameterId = ctx.processedIdMap.get(ImportItemType.DomainParameter).flatMap(_.get(data.getParameter.getId)).map(_.toLong)
                  if (processedDomainParameterId.isDefined) {
                    domainParameterManager.updateTestServiceInternal(toModelTestService(data, processedDomainParameterId.get, Some(targetKey.toLong), ctx.importSettings), apiKey = Option(data.getApiKey), checkApiKeyUniqueness = true)
                  } else {
                    DBIO.successful(())
                  }
                }
              )
            )
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.TestService, ctx,
          (targetKey: String, _: ImportItem) => {
            domainParameterManager.deleteTestServiceInternal(targetKey.toLong)
          }
        )
      }
      _ <- {
        // Post-processing consistency steps for domain parameters and test services.
        // The domain may not have been processed (e.g. if skipped).
        val domainId = ctx.processedIdMap.get(ImportItemType.Domain).flatMap(_.get(exportedDomain.getId)).map(_.toLong)
        if (domainId.isDefined) {
          for {
            // Get the parameter IDs that are linked to test services.
            testServiceParametersId <- PersistenceSchema.testServices
              .join(PersistenceSchema.domainParameters).on(_.parameter === _.id)
              .filter(_._2.domain === domainId.get)
              .map(_._2.id)
              .result
            // Any parameters with other IDs that are flagged as linked to test services should be set as not being services.
            _ <- PersistenceSchema.domainParameters
              .filter(_.domain === domainId.get)
              .filter(_.isTestService)
              .filterNot(_.id inSet testServiceParametersId)
              .map(_.isTestService)
              .update(false)
            // The parameters linked with test services flagged as not included in tests should be force-included.
            _ <- PersistenceSchema.domainParameters
              .filter(_.id inSet testServiceParametersId)
              .filterNot(_.inTests)
              .map(_.inTests)
              .update(true)
          } yield ()
        } else {
          DBIO.successful(())
        }
      }
      _ <- {
        // Shared test suites
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSharedTestSuites != null) {
          exportedDomain.getSharedTestSuites.getTestSuite.asScala.foreach { exportedTestSuite =>
            dbActions += processFromArchive(ImportItemType.TestSuite, exportedTestSuite, exportedTestSuite.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.TestSuite, item: ImportItem) => {
                  createSharedTestSuite(data, ctx, item)
                },
                (data: com.gitb.xml.export.TestSuite, _: String, item: ImportItem) => {
                  updateSharedTestSuite(data, ctx, item)
                }
              ),
              archiveTranslations(DataTranslationManager.EntityTestSuite, exportedTestSuite.getDataTranslations)
            )
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        // Specification groups
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecificationGroups != null) {
          exportedDomain.getSpecificationGroups.getGroup.asScala.foreach { exportedGroup =>
            dbActions += processFromArchive(ImportItemType.SpecificationGroup, exportedGroup, exportedGroup.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.SpecificationGroup, item: ImportItem) => {
                  val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                  specificationManager.createSpecificationGroupInternal(models.SpecificationGroups(0L, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getReportMetadata), data.getDisplayOrder, apiKey, getDomainIdFromParentItem(item)), checkApiKeyUniqueness = true)
                },
                (data: com.gitb.xml.export.SpecificationGroup, targetKey: String, _: ImportItem) => {
                  val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                  specificationManager.updateSpecificationGroupInternal(targetKey.toLong, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getReportMetadata), Some(data.getDisplayOrder), Some(apiKey), checkApiKeyUniqueness = true)
                },
                (_: com.gitb.xml.export.SpecificationGroup, _: Any, _: ImportItem) => {
                  // No action.
                }
              ),
              archiveTranslations(DataTranslationManager.EntitySpecificationGroup, exportedGroup.getDataTranslations)
            )
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.SpecificationGroup, ctx,
          (targetKey: String, _: ImportItem) => {
            specificationManager.deleteSpecificationGroupInternal(targetKey.toLong, deleteSpecifications = false, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Specifications
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecifications != null) {
          exportedDomain.getSpecifications.getSpecification.asScala.foreach { exportedSpecification =>
            dbActions += processFromArchive(ImportItemType.Specification, exportedSpecification, exportedSpecification.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.Specification, item: ImportItem) => {
                  val relatedGroupId = getProcessedDbId(data.getGroup, ImportItemType.SpecificationGroup, ctx)
                  if (data.getGroup == null || relatedGroupId.nonEmpty) {
                    val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                    specificationManager.createSpecificationsInternal(models.Specifications(0L, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getReportMetadata), data.isHidden, apiKey, getDomainIdFromParentItem(item), data.getDisplayOrder, relatedGroupId, data.isArchived), checkApiKeyUniqueness = true,
                      Option(data.getDocumentation),
                      BadgeInfo(toModelBadges(data.getBadges, ctx), toModelBadges(data.getBadgesForReport, ctx)), ctx.onSuccessCalls)
                  } else {
                    DBIO.successful(())
                  }
                },
                (data: com.gitb.xml.export.Specification, targetKey: String, _: ImportItem) => {
                  val relatedGroupId = getProcessedDbId(data.getGroup, ImportItemType.SpecificationGroup, ctx)
                  if (data.getGroup == null || relatedGroupId.nonEmpty) {
                    val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                    specificationManager.updateSpecificationInternal(targetKey.toLong, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getReportMetadata), data.isHidden, data.isArchived, Some(apiKey), checkApiKeyUniqueness = true, relatedGroupId, Some(data.getDisplayOrder),
                      Some(Option(data.getDocumentation)),
                      Some(BadgeInfo(toModelBadges(data.getBadges, ctx), toModelBadges(data.getBadgesForReport, ctx))), ctx.onSuccessCalls)
                  } else {
                    DBIO.successful(())
                  }
                },
                (_: com.gitb.xml.export.Specification, _: Any, _: ImportItem) => {
                  // No action.
                }
              ),
              archiveTranslations(DataTranslationManager.EntitySpecification, exportedSpecification.getDataTranslations)
            )
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.Specification, ctx,
          (targetKey: String, _: ImportItem) => {
            specificationManager.deleteSpecificationInternal(targetKey.toLong, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Actors
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecifications != null) {
          exportedDomain.getSpecifications.getSpecification.asScala.foreach { exportedSpecification =>
            if (exportedSpecification.getActors != null) {
              exportedSpecification.getActors.getActor.asScala.foreach { exportedActor =>
                dbActions += processFromArchive(ImportItemType.Actor, exportedActor, exportedActor.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.Actor, item: ImportItem) => {
                      var order: Option[Short] = None
                      if (data.getOrder != null) {
                        order = Some(data.getOrder.shortValue())
                      }
                      val specificationId = item.parentItem.get.targetKey.get.toLong // Specification
                      val domainId = getDomainIdFromParentItem(item)
                      val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                      actorManager.createActor(models.Actors(0L, data.getActorId, data.getName, Option(data.getDescription), Option(data.getReportMetadata), Some(data.isDefault), data.isHidden, order, apiKey, domainId, data.isArchived, data.isArchived), specificationId, checkApiKeyUniqueness = true,
                        Option(data.getDocumentation),
                        Some(BadgeInfo(toModelBadges(data.getBadges, ctx), toModelBadges(data.getBadgesForReport, ctx))), ctx.onSuccessCalls,
                        propertyDocumentation = Option(data.getEndpointDocumentation))
                    },
                    (data: com.gitb.xml.export.Actor, targetKey: String, item: ImportItem) => {
                      // Record actor info (needed for test suite processing).
                      val specificationId = item.parentItem.get.targetKey.get.toLong
                      if (!ctx.savedSpecificationActors.contains(specificationId)) {
                        ctx.savedSpecificationActors += (specificationId -> mutable.Map[String, Long]())
                      }
                      ctx.savedSpecificationActors(specificationId) += (data.getActorId -> targetKey.toLong)
                      // Update actor.
                      var order: Option[Short] = None
                      if (data.getOrder != null) {
                        order = Some(data.getOrder.shortValue())
                      }
                      val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                      actorManager.updateActor(targetKey.toLong, data.getActorId, data.getName, Option(data.getDescription), Option(data.getReportMetadata), Some(data.isDefault), data.isHidden, data.isArchived, order, item.parentItem.get.targetKey.get.toLong, Some(apiKey), checkApiKeyUniqueness = true,
                        Some(Option(data.getDocumentation)),
                        Some(BadgeInfo(toModelBadges(data.getBadges, ctx), toModelBadges(data.getBadgesForReport, ctx))), ctx.onSuccessCalls,
                        propertyDocumentation = Some(Option(data.getEndpointDocumentation)))
                    },
                    (data: com.gitb.xml.export.Actor, targetKey: Any, item: ImportItem) => {
                      // Record actor info (needed for test suite processing).
                      val specificationId = item.parentItem.get.targetKey.get.toLong
                      if (!ctx.savedSpecificationActors.contains(specificationId)) {
                        ctx.savedSpecificationActors += (specificationId -> mutable.Map[String, Long]())
                      }
                      ctx.savedSpecificationActors(specificationId) += (data.getActorId -> targetKey.asInstanceOf[Long])
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityActor, exportedActor.getDataTranslations)
                )
                // An existing actor that is not updated is still needed to link test suites to the specification.
                recordSkippedActor(exportedActor, ctx)
              }
            }
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.Actor, ctx,
          (targetKey: String, _: ImportItem) => {
            actorManager.deleteActor(targetKey.toLong, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Endpoints
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecifications != null) {
          exportedDomain.getSpecifications.getSpecification.asScala.foreach { exportedSpecification =>
            if (exportedSpecification.getActors != null) {
              exportedSpecification.getActors.getActor.asScala.foreach { exportedActor =>
                if (exportedActor.getEndpoints != null) {
                  exportedActor.getEndpoints.getEndpoint.asScala.foreach { exportedEndpoint =>
                    dbActions += processFromArchive(ImportItemType.Endpoint, exportedEndpoint, exportedEndpoint.getId, ctx,
                      ImportCallbacks.set(
                        (data: com.gitb.xml.export.Endpoint, item: ImportItem) => {
                          endpointManager.createEndpoint(models.Endpoints(0L, data.getName, Option(data.getDescription), item.parentItem.get.targetKey.get.toLong))
                        },
                        (data: com.gitb.xml.export.Endpoint, targetKey: String, _: ImportItem) => {
                          endpointManager.updateEndPoint(targetKey.toLong, data.getName, Option(data.getDescription))
                        }
                      )
                    )
                  }
                }
              }
            }
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.Endpoint, ctx,
          (targetKey: String, _: ImportItem) => {
            endpointManager.delete(targetKey.toLong, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Endpoint parameters
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecifications != null) {
          exportedDomain.getSpecifications.getSpecification.asScala.foreach { exportedSpecification =>
            if (exportedSpecification.getActors != null) {
              exportedSpecification.getActors.getActor.asScala.foreach { exportedActor =>
                if (exportedActor.getEndpoints != null) {
                  exportedActor.getEndpoints.getEndpoint.asScala.foreach { exportedEndpoint =>
                    var defaultDisplayOrder = 0
                    if (exportedEndpoint.getParameters != null) {
                      exportedEndpoint.getParameters.getParameter.asScala.foreach { exportedParameter =>
                        defaultDisplayOrder = defaultDisplayOrder + 1
                        var displayOrderToUse = defaultDisplayOrder
                        if (exportedParameter.getDisplayOrder != null) {
                          displayOrderToUse = exportedParameter.getDisplayOrder.toShort
                        }
                        dbActions += processFromArchive(ImportItemType.EndpointParameter, exportedParameter, exportedParameter.getId, ctx,
                          ImportCallbacks.set(
                            (data: com.gitb.xml.export.EndpointParameter, item: ImportItem) => {
                              var labelToUse = data.getLabel
                              if (labelToUse == null) {
                                labelToUse = data.getName
                              }
                              parameterManager.createParameter(models.Parameters(0L, labelToUse, data.getName, Option(data.getDescription),
                                requiredToUse(data.isRequired), propertyTypeToKind(data.getType), !data.isEditable, !data.isInTests, data.isHidden,
                                Option(data.getAllowedValues), displayOrderToUse.toShort, Option(data.getDependsOn), Option(data.getDependsOnValue), Option(data.getDefaultValue),
                                item.parentItem.get.targetKey.get.toLong))
                            },
                            (data: com.gitb.xml.export.EndpointParameter, targetKey: String, _: ImportItem) => {
                              var labelToUse = data.getLabel
                              if (labelToUse == null) {
                                labelToUse = data.getName
                              }
                              parameterManager.updateParameter(targetKey.toLong, labelToUse, data.getName, Option(data.getDescription),
                                requiredToUse(data.isRequired), propertyTypeToKind(data.getType), !data.isEditable, !data.isInTests, data.isHidden,
                                Option(data.getAllowedValues), Option(data.getDependsOn), Option(data.getDependsOnValue), Option(data.getDefaultValue),
                                Option(data.getDisplayOrder), ctx.onSuccessCalls)
                            }
                          ),
                          archiveTranslations(DataTranslationManager.EntityEndpointParameter, exportedParameter.getDataTranslations)
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.EndpointParameter, ctx,
          (targetKey: String, _: ImportItem) => {
            parameterManager.delete(targetKey.toLong, ctx.onSuccessCalls)
          }
        )
      }
      _ <- {
        // Test suites
        val dbActions = ListBuffer[DBIO[_]]()
        if (exportedDomain.getSpecifications != null) {
          exportedDomain.getSpecifications.getSpecification.asScala.foreach { exportedSpecification =>
            // Shared test suites.
            if (exportedSpecification.getSharedTestSuites != null) {
              exportedSpecification.getSharedTestSuites.asScala.foreach { exportedTestSuite =>
                val id = exportedSpecification.getId+"|"+exportedTestSuite.getId
                dbActions += processFromArchive(ImportItemType.TestSuite, exportedTestSuite, id, ctx,
                  ImportCallbacks.set(
                    (_: com.gitb.xml.export.TestSuite, _: ImportItem) => {
                      val relatedSpecificationId = getProcessedDbId(exportedSpecification, ImportItemType.Specification, ctx)
                      val relatedTestSuiteId = getProcessedDbId(exportedTestSuite, ImportItemType.TestSuite, ctx)
                      if (relatedSpecificationId.isDefined && relatedTestSuiteId.isDefined) {
                        val sharedTestSuiteInfo = ctx.sharedTestSuiteInfo.get(relatedTestSuiteId.get)
                        if (sharedTestSuiteInfo.isDefined) {
                          testSuiteManager.stepUpdateTestSuiteSpecificationLinks(relatedSpecificationId.get, relatedTestSuiteId.get, sharedTestSuiteInfo.get._1,
                            ctx.savedSpecificationActors.getOrElse(relatedSpecificationId.get, mutable.Map.empty[String, Long]).asJava, // savedActorIds
                            sharedTestSuiteInfo.get._2)
                        } else {
                          DBIO.successful(())
                        }
                      } else {
                        DBIO.successful(())
                      }
                    },
                    (_: com.gitb.xml.export.TestSuite, _: String, _: ImportItem) => {
                      // Update not needed. Test case links and updates to conformance statements will have happened in the test suite update.
                      DBIO.successful(())
                    }
                  )
                )
              }
            }
            // Specification-specific test suites.
            if (exportedSpecification.getTestSuites != null) {
              exportedSpecification.getTestSuites.getTestSuite.asScala.foreach { exportedTestSuite =>
                dbActions += processFromArchive(ImportItemType.TestSuite, exportedTestSuite, exportedTestSuite.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.TestSuite, item: ImportItem) => {
                      createTestSuite(data, ctx, item)
                    },
                    (data: com.gitb.xml.export.TestSuite, _: String, item: ImportItem) => {
                      updateTestSuite(data, ctx, item)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityTestSuite, exportedTestSuite.getDataTranslations)
                )
              }
            }
          }
        }
        toDBIO(dbActions)
      }
      _ <- {
        processRemaining(ImportItemType.TestSuite, ctx,
          (targetKey: String, item: ImportItem) => {
            val testSuiteId = targetKey.toLong
            val isSharedTestSuiteLink = ctx.sharedTestSuiteInfo.contains(testSuiteId) && item.parentItem.isDefined && item.parentItem.get.itemType == ImportItemType.Specification
            if (isSharedTestSuiteLink) {
              // This is a shared test suite that was either created or updated during this import (i.e. it needs to remain present).
              // This means that this removal is not for the test suite itself but for the link to a specification.
              val specificationId = item.parentItem.get.targetKey.get.toLong
              testSuiteManager.unlinkSharedTestSuiteInternal(testSuiteId, List(specificationId))
            } else {
              // This is either a specification-specific test suite or a shared test suite that needs deleting.
              testSuiteManager.undeployTestSuite(targetKey.toLong, ctx.onSuccessCalls)
            }
          }
        )
      }
    } yield ()
    dbAction.cleanUp(error => {
      if (error.isDefined) {
        // Cleanup operations in case an error occurred.
        if (createdDomainId.isDefined) {
          val domainFolder = repositoryUtils.getDomainTestSuitesPath(createdDomainId.get)
          if (domainFolder.exists()) {
            FileUtils.deleteDirectory(domainFolder)
          }
        }
        DBIO.failed(error.get)
      } else {
        DBIO.successful(())
      }
    })
  }

  private def toModelBadgeFile(exportBadge: ConformanceBadge, ctx: ImportContext): Option[NamedFile] = {
    if (exportBadge != null) {
      val extension = FilenameUtils.getExtension(exportBadge.getName)
      val extensionToUse = if (extension.isBlank) {
        None
      } else {
        Some("."+extension)
      }
      val fileToStore = binaryContentToTempFile(ctx, exportBadge.getContent, exportBadge.getContentFile, extensionToUse)
      ctx.onFailureCalls += (() => if (fileToStore.exists()) {
        FileUtils.deleteQuietly(fileToStore)
      })
      Some(NamedFile(fileToStore, fileToStore.getName))
    } else {
      None
    }
  }

  private def toModelBadges(exportBadges: ConformanceBadges, ctx: ImportContext): Badges = {
    if (exportBadges != null) {
      Badges(
        exportBadges.getSuccess != null, exportBadges.getFailure != null, exportBadges.getOther != null,
        toModelBadgeFile(exportBadges.getSuccess, ctx),
        toModelBadgeFile(exportBadges.getFailure, ctx),
        toModelBadgeFile(exportBadges.getOther, ctx)
      )
    } else {
      Badges(hasSuccess = false, hasFailure = false, hasOther = false, None, None, None)
    }
  }

  private def hasExisting(itemType: ImportItemType, key: String, ctx: ImportContext): Boolean = {
    ctx.existingIds.map.contains(itemType) && ctx.existingIds.map(itemType).contains(key)
  }

  private def completeFileSystemFinalisation(ctx: ImportContext, dbAction: DBIO[_]): DBIO[Unit] = {
    dbActionFinalisation(Some(ctx.onSuccessCalls), Some(ctx.onFailureCalls), dbAction).map(_ => ())
  }

  private def prepareSmtpSettings(value: Option[String], importSettings: ImportSettings): Option[String] = {
    if (value.isDefined) {
      val emailSettings = JsonUtil.parseJsEmailSettings(value.get)
      if (emailSettings.authPassword.isDefined) {
        // We decrypt and set the password in clear because the update service will later encrypt it.
        val newPassword = decrypt(importSettings, emailSettings.authPassword.get)
        Some(JsonUtil.jsEmailSettings(emailSettings.withPassword(newPassword), maskPassword = false).toString())
      } else {
        value
      }
    } else {
      value
    }
  }

  private def loadExistingCommunityData(ctx: ImportContext, communityId: Long, domainId: Option[Long]): Future[ImportContext] = {
    // Labels
    val fLabels = loadIfApplicable(ctx.importTargets.hasCustomLabels,
      () => DB.run(PersistenceSchema.communityLabels.filter(_.community === communityId).map(x => (x.community, x.labelType, x.language)).result)
    )
    // Organisation properties
    val fOrganisationProperties = loadIfApplicable(ctx.importTargets.hasOrganisationProperties,
      () => DB.run(PersistenceSchema.organisationParameters.filter(_.community === communityId).map(_.id).result)
    )
    // System properties
    val fSystemProperties = loadIfApplicable(ctx.importTargets.hasSystemProperties,
      () => DB.run(PersistenceSchema.systemParameters.filter(_.community === communityId).map(_.id).result)
    )
    // Landing pages, legal notices and error templates
    val fCustomContent = loadCustomContentIds(communityId, ctx.importTargets.hasLandingPages, ctx.importTargets.hasLegalNotices, ctx.importTargets.hasErrorTemplates)
    val fLandingPages = fCustomContent.map(_.get(models.Enums.CustomContentType.LandingPage))
    val fLegalNotices = fCustomContent.map(_.get(models.Enums.CustomContentType.LegalNotice))
    val fErrorTemplates = fCustomContent.map(_.get(models.Enums.CustomContentType.ErrorTemplate))
    // Triggers
    val fTriggers = loadIfApplicable(ctx.importTargets.hasTriggers,
      () => DB.run(PersistenceSchema.triggers.filter(_.community === communityId).map(_.id).result)
    )
    // Resources
    val fResources = loadIfApplicable(ctx.importTargets.hasResources,
      () => DB.run(PersistenceSchema.communityResources.filter(_.community === communityId).map(_.id).result)
    )
    // Administrators
    val fAdministrators = loadIfApplicable(!Configurations.AUTHENTICATION_SSO_ENABLED && ctx.importTargets.hasAdministrators,
      () => DB.run(PersistenceSchema.users
          .join(PersistenceSchema.organizations).on(_.organization === _.id)
          .filter(_._2.community === communityId)
          .filter(_._2.adminOrganization === true)
          .filter(_._1.role === UserRole.CommunityAdmin.id.toShort)
          .map(_._1.id)
          .result
      )
    )
    // Organisations
    val fOrganisations = loadIfApplicable(ctx.importTargets.hasOrganisations,
      () => DB.run(PersistenceSchema.organizations.filter(_.community === communityId).map(_.id).result)
    )
    // Organisation users
    val fOrganisationUsers = loadIfApplicable(ctx.importTargets.hasOrganisations && !Configurations.AUTHENTICATION_SSO_ENABLED && ctx.importTargets.hasOrganisationUsers,
      () => DB.run(PersistenceSchema.users
          .join(PersistenceSchema.organizations).on(_.organization === _.id)
          .filter(_._2.adminOrganization === false)
          .filter(_._2.community === communityId)
          .map(_._1.id)
          .result
      )
    )
    // Organisation property values
    val fOrganisationPropertyValues = loadIfApplicable(ctx.importTargets.hasOrganisations && ctx.importTargets.hasOrganisationPropertyValues,
      () => DB.run(PersistenceSchema.organisationParameterValues
          .join(PersistenceSchema.organizations).on(_.organisation === _.id)
          .filter(_._2.adminOrganization === false)
          .filter(_._2.community === communityId)
          .map(x => (x._2.id, x._1.parameter)) // Organisation ID, ParameterID
          .result
      )
    )
    // Systems
    val fSystems = loadIfApplicable(ctx.importTargets.hasOrganisations && ctx.importTargets.hasSystems,
      () => DB.run(PersistenceSchema.systems
          .join(PersistenceSchema.organizations).on(_.owner === _.id)
          .filter(_._2.adminOrganization === false)
          .filter(_._2.community === communityId)
          .map(_._1.id)
          .result
      )
    )
    // System property values
    val fSystemPropertyValues = loadIfApplicable(ctx.importTargets.hasOrganisations && ctx.importTargets.hasSystems && ctx.importTargets.hasSystemPropertyValues,
      () => DB.run(
        PersistenceSchema.systemParameterValues
          .join(PersistenceSchema.systems).on(_.system === _.id)
          .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
          .filter(_._2.adminOrganization === false)
          .filter(_._2.community === communityId)
          .map(x => (x._1._2.id, x._1._1.parameter)) // System ID, Parameter ID
          .result
      )
    )
    // Statements
    val fStatements = loadIfApplicable(ctx.importTargets.hasOrganisations && ctx.importTargets.hasSystems && ctx.importTargets.hasStatements,
      () => DB.run(PersistenceSchema.systemImplementsActors
        .join(PersistenceSchema.systems).on(_.systemId === _.id)
        .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
        .join(PersistenceSchema.actors).on(_._1._1.actorId === _.id)
        .join(PersistenceSchema.specificationHasActors).on(_._2.id === _.actorId)
        .join(PersistenceSchema.specifications).on(_._2.specId === _.id)
        .filter(_._1._1._1._2.adminOrganization === false)
        .filter(_._1._1._1._2.community === communityId)
        .filterOpt(domainId)((q, id) => q._2.domain === id)
        .map(x => (x._1._1._1._1._1.systemId, x._1._1._1._1._1.actorId)) // System ID, Actor ID
        .result
      )
    )
    // Statement configurations
    val fStatementConfigurations = loadIfApplicable(ctx.importTargets.hasOrganisations && ctx.importTargets.hasSystems && ctx.importTargets.hasStatements && ctx.importTargets.hasStatementConfigurations,
      () => DB.run(PersistenceSchema.configs
        .join(PersistenceSchema.endpoints).on(_.endpoint === _.id)
        .join(PersistenceSchema.actors).on(_._2.actor === _.id)
        .join(PersistenceSchema.systems).on(_._1._1.system === _.id)
        .join(PersistenceSchema.organizations).on(_._2.owner === _.id)
        .filter(_._2.adminOrganization === false)
        .filter(_._2.community === communityId)
        .filterOpt(domainId)((q, id) => q._1._1._2.domain === id)
        .map(x => (x._1._1._2.id, x._1._1._1._2.id, x._1._2.id, x._1._1._1._1.parameter)) // [Actor ID]_[Endpoint ID]_[System ID]_[Endpoint parameter ID]
        .result
      )
    )
    // Test flags
    val fTestFlags = loadIfApplicable(ctx.importTargets.hasTestFlags,
      () => DB.run(PersistenceSchema.testFlags.filter(_.community === communityId).map(_.id).result)
    )
    for {
      labels                     <- fLabels
      organisationProperties     <- fOrganisationProperties
      systemProperties           <- fSystemProperties
      landingPages                <- fLandingPages
      legalNotices                <- fLegalNotices
      errorTemplates               <- fErrorTemplates
      triggers                     <- fTriggers
      resources                    <- fResources
      administrators               <- fAdministrators
      organisations                <- fOrganisations
      organisationUsers            <- fOrganisationUsers
      organisationPropertyValues   <- fOrganisationPropertyValues
      systems                      <- fSystems
      systemPropertyValues         <- fSystemPropertyValues
      statements                   <- fStatements
      statementConfigurations      <- fStatementConfigurations
      testFlags                    <- fTestFlags
    } yield {
      // Add the community
      ctx.existingIds.map(ImportItemType.Community) += communityId.toString
      // Add the community-related data
      labels.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.CustomLabel) += customLabelKey(x._1, x._2, x._3)))
      organisationProperties.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.OrganisationProperty) += x.toString))
      systemProperties.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.SystemProperty) += x.toString))
      landingPages.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.LandingPage) += x.toString))
      legalNotices.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.LegalNotice) += x.toString))
      errorTemplates.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.ErrorTemplate) += x.toString))
      triggers.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Trigger) += x.toString))
      testFlags.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.TestFlag) += x.toString))
      resources.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.CommunityResource) += x.toString))
      administrators.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Administrator) += x.toString))
      organisations.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Organisation) += x.toString))
      organisationUsers.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.OrganisationUser) += x.toString))
      organisationPropertyValues.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.OrganisationPropertyValue) += s"${x._1}_${x._2}"))
      systems.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.System) += x.toString))
      systemPropertyValues.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.SystemPropertyValue) += s"${x._1}_${x._2}"))
      statements.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.Statement) += s"${x._1}_${x._2}"))
      statementConfigurations.foreach(_.foreach(x => ctx.existingIds.map(ImportItemType.StatementConfiguration) += s"${x._1}_${x._2}_${x._3}_${x._4}"))
      // Return the updated context
      ctx
    }
  }

  def completeCommunityImport(exportedData: com.gitb.xml.export.Export, importSettings: ImportSettings, importItems: List[ImportItem], targetCommunityId: Option[Long], canDoAdminOperations: Boolean, ownUserId: Option[Long]): Future[Unit] = {
    val ctx = ImportContext(
      importSettings,
      toImportItemMaps(importItems, ImportItemType.Community),
      ExistingIds.init(),
      ImportTargets.fromImportItems(importItems),
      mutable.Map[ImportItemType, mutable.Map[String, String]](),
      mutable.Map[Long, mutable.Map[String, Long]](),
      mutable.Map[Long, (Option[List[TestCases]], Map[String, (Long, Boolean)])](),
      mutable.ListBuffer[() => _](),
      mutable.ListBuffer[() => _]()
    )
    val exportedCommunity = exportedData.getCommunities.getCommunity.asScala.head
    for {
      /*
       * Start with database lookups for existing data
       */
      targetCommunity <- {
        if (targetCommunityId.isDefined) {
          DB.run(PersistenceSchema.communities.filter(_.id === targetCommunityId.get).result.headOption)
        } else {
          Future.successful(None)
        }
      }
      // Load the admin organisation ID for the community
      existingCommunityAdminOrganisationId <- {
        if (targetCommunity.isDefined) {
          DB.run(PersistenceSchema.organizations.filter(_.community === targetCommunityId.get).filter(_.adminOrganization === true).map(x => x.id).result.headOption)
        } else {
          Future.successful(None)
        }
      }
      // Load existing data
      _ <- {
        if (targetCommunity.isDefined) {
          loadExistingCommunityData(ctx, targetCommunity.get.id, targetCommunity.get.domain)
        } else {
          Future.successful(ctx)
        }
      }
      // If we have users load their emails to ensure we don't end up with duplicates.
      existingUserEmails <- {
        if (!Configurations.AUTHENTICATION_SSO_ENABLED && (ctx.importTargets.hasAdministrators || ctx.importTargets.hasOrganisationUsers)) {
          importPreviewManager.loadUserEmailSet()
        } else {
          Future.successful(Set.empty[String])
        }
      }
      // Determine the target domain (the same way as for the import preview).
      targetDomainInfo <- importPreviewManager.determineCommunityImportTargetDomain(exportedCommunity, targetCommunity, canDoAdminOperations)
      domainInfo <- {
        val targetDomainId = targetDomainInfo._1
        val proceedWithDomainImport = targetDomainInfo._2
        if (proceedWithDomainImport) {
          /*
           * We only allow a domain import to proceed if the user is a Test Bed administrator or
           * if the target community also has a domain (i.e. this is an update). A community
           * administrator can never add domains, delete domains, or update previously unrelated domains;
           * only update the community's (existing) domain.
           */
          mergeImportItemMaps(ctx.importItemMaps, toImportItemMaps(importItems, ImportItemType.Domain))
          if (targetDomainId.isDefined) {
            loadExistingDomainData(ctx, targetDomainId.get).map(ctx => (ctx, proceedWithDomainImport))
          } else {
            Future.successful((ctx, proceedWithDomainImport))
          }
        } else {
          Future.successful((ctx, proceedWithDomainImport))
        }
      }
      proceedWithDomainImport <- Future.successful(domainInfo._2)
      ctx <- Future.successful(domainInfo._1)
      // Settings
      settingsInfo <- {
        if (canDoAdminOperations && exportedData.getSettings != null) {
          mergeImportItemMaps(ctx.importItemMaps, toImportItemMaps(importItems, ImportItemType.Settings))
          loadExistingSystemSettingsData(canDoAdminOperations, ctx)
        } else {
          Future.successful((ctx, None))
        }
      }
      systemAdminOrganisationId <- Future.successful(settingsInfo._2)
      ctx <- Future.successful(settingsInfo._1)
      /*
       * Proceed with database updates
       */
      _ <- {
        var communityAdminOrganisationId = existingCommunityAdminOrganisationId
        val referenceUserEmails = mutable.Set.from(existingUserEmails)
        val dbAction = for {
          // Domain
          _ <- {
            if (proceedWithDomainImport) {
              completeDomainImportInternal(exportedCommunity.getDomain, ctx, canDoAdminOperations, linkedToCommunity = true)
            } else {
              DBIO.successful(())
            }
          }
          // Community
          _ <- {
            processFromArchive(ImportItemType.Community, exportedCommunity, exportedCommunity.getId, ctx,
              ImportCallbacks.set(
                (data: com.gitb.xml.export.Community, _: ImportItem) => {
                  val domainId = determineDomainIdForCommunityUpdate(exportedCommunity, None, ctx)
                  val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                  // This returns a tuple: (community ID, admin organisation ID)
                  communityManager.createCommunityInternal(models.Communities(0L,
                    ctx.importSettings.shortNameReplacement.getOrElse(data.getShortName),
                    ctx.importSettings.fullNameReplacement.getOrElse(data.getFullName),
                    Option(data.getSupportEmail),
                    selfRegistrationMethodToModel(data.getSelfRegistrationSettings.getMethod), Option(data.getSelfRegistrationSettings.getToken), Option(data.getSelfRegistrationSettings.getTokenHelpText),
                    data.getSelfRegistrationSettings.isNotifications, data.isInteractionNotification, Option(data.getDescription), selfRegistrationRestrictionToModel(data.getSelfRegistrationSettings.getRestriction),
                    data.getSelfRegistrationSettings.isForceTemplateSelection, data.getSelfRegistrationSettings.isForceRequiredProperties, data.getSelfRegistrationSettings.isAllowOrganisationTokens, data.getSelfRegistrationSettings.isAllowOrganisationTokenManagement,
                    data.getSelfRegistrationSettings.isForceOrganisationTokenInput, data.getSelfRegistrationSettings.isJoinExisting, data.getSelfRegistrationSettings.isJoinAsAdmin,
                    data.isAllowCertificateDownload, data.isAllowCertificateDownloadAnyStatus, data.isAllowStatementManagement, data.isAllowSystemManagement,
                    data.isAllowPostTestOrganisationUpdates, data.isAllowPostTestSystemUpdates, data.isAllowPostTestStatementUpdates, data.isAllowAutomationApi, data.isAllowCommunityView, data.isAllowUserManagement, data.isAllowXmlReports, data.isAllowObsoleteSessionDeletion,
                    data.isAllowAdminSenderNames, data.isAllowOrganisationSenderNames, data.isAllowInternalMessages, data.isAllowSessionComments,
                    apiKey, None, Option(data.getTags), domainId, CommunityLanguages.serialiseAll(data.getLanguages.asScala),
                    data.isAllowOrganisationMessages
                  ), checkApiKeyUniqueness = true, toModelUserPreferenceDefaults(data, 0L))
                },
                (data: com.gitb.xml.export.Community, _: String, _: ImportItem) => {
                  val domainId = determineDomainIdForCommunityUpdate(exportedCommunity, targetCommunity, ctx)
                  val apiKey = Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey())
                  communityManager.updateCommunityInternal(targetCommunity.get, data.getShortName, data.getFullName, Option(data.getSupportEmail),
                    selfRegistrationMethodToModel(data.getSelfRegistrationSettings.getMethod), Option(data.getSelfRegistrationSettings.getToken), Option(data.getSelfRegistrationSettings.getTokenHelpText), data.getSelfRegistrationSettings.isNotifications,
                    data.isInteractionNotification, Option(data.getDescription), selfRegistrationRestrictionToModel(data.getSelfRegistrationSettings.getRestriction),
                    data.getSelfRegistrationSettings.isForceTemplateSelection, data.getSelfRegistrationSettings.isForceRequiredProperties, data.getSelfRegistrationSettings.isAllowOrganisationTokens, data.getSelfRegistrationSettings.isAllowOrganisationTokenManagement,
                    data.getSelfRegistrationSettings.isForceOrganisationTokenInput, data.getSelfRegistrationSettings.isJoinExisting, data.getSelfRegistrationSettings.isJoinAsAdmin,
                    data.isAllowCertificateDownload, data.isAllowCertificateDownloadAnyStatus, data.isAllowStatementManagement, data.isAllowSystemManagement,
                    data.isAllowPostTestOrganisationUpdates, data.isAllowPostTestSystemUpdates, data.isAllowPostTestStatementUpdates, Some(data.isAllowAutomationApi), data.isAllowCommunityView, data.isAllowUserManagement, data.isAllowXmlReports, data.isAllowObsoleteSessionDeletion,
                    data.isAllowAdminSenderNames, data.isAllowOrganisationSenderNames, data.isAllowInternalMessages, data.isAllowSessionComments,
                    Some(apiKey), domainId, checkApiKeyUniqueness = true, toModelUserPreferenceDefaults(data, targetCommunity.get.id), overrideExistingUserPreferences = false, Option(data.getTags), CommunityLanguages.serialiseAll(data.getLanguages.asScala),
                    data.isAllowOrganisationMessages, ctx.onSuccessCalls
                  )
                },
                None,
                (data: com.gitb.xml.export.Community, _: String, newId: Any, item: ImportItem) => {
                  val ids: (Long, Long) = newId.asInstanceOf[(Long, Long)] // (community ID, admin organisation ID)
                  // Set on import item.
                  item.targetKey = Some(ids._1.toString)
                  // Record community ID.
                  addIdToProcessedIdMap(ImportItemType.Community, data.getId, ids._1.toString, ctx)
                  // Record admin organisation ID.
                  communityAdminOrganisationId = Some(ids._2)
                }
              ).withFnForSkipButProcessChildren((_: com.gitb.xml.export.Community, _: String, _: ImportItem) => {
                /*
                 Exceptional case for community import to make sure we always update its domain. Not doing so would create problems for
                 triggers with domain parameters and conformance statements. We cannot do these checks using a normal approach on the ID
                 being processed as the domain is processed separately.
                 */
                val domainId = determineDomainIdForCommunityUpdate(exportedCommunity, targetCommunity, ctx)
                communityManager.updateCommunityDomain(targetCommunity.get, domainId, ctx.onSuccessCalls)
              }),
              // The label of the latest conformance status is not exported and the translations of the property documentation are set below.
              archiveTranslations(DataTranslationManager.EntityCommunity, exportedCommunity.getDataTranslations,
                Set(DataTranslationManager.FieldLatestStatusLabel, DataTranslationManager.FieldOrganisationPropertyDocumentation, DataTranslationManager.FieldSystemPropertyDocumentation))
            )
          }
          // Certificate settings
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined) {
              if (exportedCommunity.getConformanceCertificateSettings == null) {
                // Delete
                communityManager.deleteConformanceCertificateSettings(communityId.get)
              } else {
                // Update/Add
                for {
                  _ <- reportManager.updateConformanceCertificateSettingsInternal(
                    models.ConformanceCertificate(
                      0L, Option(exportedCommunity.getConformanceCertificateSettings.getTitle),
                      exportedCommunity.getConformanceCertificateSettings.isAddTitle, exportedCommunity.getConformanceCertificateSettings.isAddMessage, exportedCommunity.getConformanceCertificateSettings.isAddResultOverview,
                      exportedCommunity.getConformanceCertificateSettings.isAddTestCases, exportedCommunity.getConformanceCertificateSettings.isAddDetails,
                      exportedCommunity.getConformanceCertificateSettings.isAddSignature, exportedCommunity.getConformanceCertificateSettings.isAddPageNumbers,
                      Option(exportedCommunity.getConformanceCertificateSettings.getMessage), communityId.get, exportedCommunity.getConformanceCertificateSettings.isAddOptionalTests,
                      exportedCommunity.getConformanceCertificateSettings.isAddTestDetails
                    )
                  )
                  _ <- importTranslationsAction(ctx, archiveTranslations(DataTranslationManager.EntityConformanceCertificate, exportedCommunity.getConformanceCertificateSettings.getDataTranslations), communityId.map(_.toString))
                  _ <- {
                    if (exportedCommunity.getConformanceCertificateSettings.getSignature != null) {
                      // This case is added here for backwards compatibility. Signature settings are normally added directly under the community.
                      handleCommunityKeystore(exportedCommunity.getConformanceCertificateSettings.getSignature, communityId.get, importSettings)
                    } else {
                      DBIO.successful(())
                    }
                  }
                } yield ()
              }
            } else {
              DBIO.successful(())
            }
          }
          // Certificate overview settings
          _ <- {
            DBIO.successful(())
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined) {
              if (exportedCommunity.getConformanceOverviewCertificateSettings == null) {
                // Delete
                communityManager.deleteConformanceOverviewCertificateSettings(communityId.get)
              } else {
                // Update/Add
                val (overviewSettings, overviewTranslations) = toModelConformanceOverCertificateSettingsWithMessages(exportedCommunity.getConformanceOverviewCertificateSettings, communityId.get, ctx)
                ctx.onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityConformanceOverviewCertificate, None))
                ctx.onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityConformanceOverviewCertificateMessage, None))
                for {
                  _ <- reportManager.updateConformanceOverviewCertificateSettingsInternal(overviewSettings, overviewTranslations)
                  // The translations of the title (the archive is authoritative).
                  _ <- importTranslationsAction(ctx, archiveTranslations(DataTranslationManager.EntityConformanceOverviewCertificate, exportedCommunity.getConformanceOverviewCertificateSettings.getDataTranslations), communityId.map(_.toString))
                } yield ()
              }
            } else {
              DBIO.successful(())
            }
          }
          // Conformance statement documentation report settings
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined) {
              if (exportedCommunity.getConformanceStatementDocumentationReportSettings == null) {
                // Delete
                communityManager.deleteConformanceStatementDocumentationReportSettings(communityId.get)
              } else {
                // Update/Add
                reportManager.updateConformanceStatementDocumentationReportSettingsInternal(
                  toModelConformanceStatementDocumentationReportSettings(exportedCommunity.getConformanceStatementDocumentationReportSettings, communityId.get)
                )
              }
            } else {
              DBIO.successful(())
            }
          }
          // Configuration property documentation (organisation and system level)
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined) {
              for {
                _ <- communityManager.upsertOrDeleteOrganisationPropertyDocumentation(communityId.get, Option(exportedCommunity.getOrganisationPropertyDocumentation))
                _ <- communityManager.upsertOrDeleteSystemPropertyDocumentation(communityId.get, Option(exportedCommunity.getSystemPropertyDocumentation))
                // The translations of the documentation follow it (also when the community itself is not updated).
                _ <- {
                  val documentationFields = Set(DataTranslationManager.FieldOrganisationPropertyDocumentation, DataTranslationManager.FieldSystemPropertyDocumentation)
                  val documentationTranslations = ExportTranslations.fromXml(DataTranslationManager.EntityCommunity, exportedCommunity.getDataTranslations).view.filterKeys(documentationFields.contains).toMap
                  ctx.onSuccessCalls += (() => dataTranslationManager.changed(DataTranslationManager.EntityCommunity, Some(communityId.get.toString)))
                  // A documentation without translations is cleared.
                  dataTranslationManager.replaceAction(DataTranslationManager.EntityCommunity, communityId.get.toString, documentationFields.map(field => field -> documentationTranslations.getOrElse(field, Map.empty[String, String])).toMap)
                }
              } yield ()
            } else {
              DBIO.successful(())
            }
          }
          // Signature settings
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined) {
              if (exportedCommunity.getSignatureSettings == null) {
                // Delete
                communityManager.deleteCommunityKeystoreInternal(communityId.get)
              } else {
                // Update/Add
                handleCommunityKeystore(exportedCommunity.getSignatureSettings, communityId.get, importSettings)
              }
            } else {
              DBIO.successful(())
            }
          }
          // Community report stylesheets
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined && exportedCommunity.getReportStylesheets != null) {
              var hasConformanceOverview = false
              var hasConformanceStatement = false
              var hasTestCase = false
              var hasTestStep = false
              var hasConformanceOverviewCertificate = false
              var hasConformanceStatementCertificate = false
              var hasConformanceStatementDocumentation = false
              exportedCommunity.getReportStylesheets.getStylesheet.forEach { stylesheet =>
                val tempFile = textContentToTempFile(ctx, stylesheet.getContent, stylesheet.getContentFile).toPath
                val reportType = toModelReportType(stylesheet.getReportType)
                reportType match {
                  case models.Enums.ReportType.ConformanceOverviewReport => hasConformanceOverview = true
                  case models.Enums.ReportType.ConformanceStatementReport => hasConformanceStatement = true
                  case models.Enums.ReportType.TestCaseReport => hasTestCase = true
                  case models.Enums.ReportType.TestStepReport => hasTestStep = true
                  case models.Enums.ReportType.ConformanceStatementCertificate => hasConformanceStatementCertificate = true
                  case models.Enums.ReportType.ConformanceOverviewCertificate => hasConformanceOverviewCertificate = true
                  case models.Enums.ReportType.ConformanceStatementDocumentationReport => hasConformanceStatementDocumentation = true
                }
                ctx.onSuccessCalls += (() => repositoryUtils.saveCommunityReportStylesheet(communityId.get, reportType, tempFile))
                ctx.onSuccessCalls += (() => if (Files.exists(tempFile)) { FileUtils.deleteQuietly(tempFile.toFile) })
                ctx.onFailureCalls += (() => if (Files.exists(tempFile)) { FileUtils.deleteQuietly(tempFile.toFile) })
              }
              if (!hasConformanceOverview) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.ConformanceOverviewReport))
              if (!hasConformanceStatement) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.ConformanceStatementReport))
              if (!hasTestCase) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.TestCaseReport))
              if (!hasTestStep) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.TestStepReport))
              if (!hasConformanceOverviewCertificate) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.ConformanceOverviewCertificate))
              if (!hasConformanceStatementCertificate) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.ConformanceStatementCertificate))
              if (!hasConformanceStatementDocumentation) ctx.onSuccessCalls += (() => repositoryUtils.deleteCommunityReportStylesheet(communityId.get, models.Enums.ReportType.ConformanceStatementDocumentationReport))
            }
            DBIO.successful(())
          }
          // Community report settings
          _ <- {
            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx)
            if (communityId.isDefined && exportedCommunity.getReportSettings != null) {
              val dbActions = ListBuffer[DBIO[_]]()
              exportedCommunity.getReportSettings.getReportSetting.forEach { exportedSetting =>
                dbActions += reportManager.updateReportSettingsInternal(toModelReportSetting(exportedSetting, communityId.get), None, ctx.onSuccessCalls)
              }
              toDBIO(dbActions)
            } else {
              DBIO.successful(())
            }
          }
          // Custom labels
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getCustomLabels != null) {
              exportedCommunity.getCustomLabels.getLabel.asScala.foreach { exportedLabel =>
                dbActions += processFromArchive(ImportItemType.CustomLabel, exportedLabel, exportedLabel.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.CustomLabel, item: ImportItem) => {
                      val communityId = item.parentItem.get.targetKey.get.toLong
                      val labelObject = toModelCustomLabel(data, communityId)
                      val key = customLabelKey(communityId, labelObject.labelType, labelObject.language)
                      if (!hasExisting(ImportItemType.CustomLabel, key, ctx)) {
                        for {
                          _ <- communityManager.createCommunityLabel(labelObject)
                          key <- DBIO.successful(key)
                        } yield key
                      } else {
                        DBIO.successful(())
                      }
                    },
                    (data: com.gitb.xml.export.CustomLabel, targetKey: String, item: ImportItem) => {
                      val keyParts = parseCustomLabelKey(targetKey)
                      for {
                        _ <- communityManager.deleteCommunityLabel(keyParts._1, keyParts._2, keyParts._3)
                        _ <- communityManager.createCommunityLabel(toModelCustomLabel(data, item.parentItem.get.targetKey.get.toLong))
                      } yield ()
                    }
                  )
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.CustomLabel, ctx,
              (targetKey: String, _: ImportItem) => {
                val keyParts = parseCustomLabelKey(targetKey)
                communityManager.deleteCommunityLabel(keyParts._1, keyParts._2, keyParts._3)
              }
            )
          }
          // Organisation properties
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisationProperties != null) {
              exportedCommunity.getOrganisationProperties.getProperty.asScala.foreach { exportedProperty =>
                dbActions += processFromArchive(ImportItemType.OrganisationProperty, exportedProperty, exportedProperty.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.OrganisationProperty, item: ImportItem) => {
                      communityManager.createOrganisationParameterInternal(toModelOrganisationParameter(data, item.parentItem.get.targetKey.get.toLong, None))
                    },
                    (data: com.gitb.xml.export.OrganisationProperty, targetKey: String, item: ImportItem) => {
                      communityManager.updateOrganisationParameterInternal(toModelOrganisationParameter(data, item.parentItem.get.targetKey.get.toLong, Some(targetKey.toLong)), updateDisplayOrder = true, ctx.onSuccessCalls)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityOrganisationParameter, exportedProperty.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.OrganisationProperty, ctx,
              (targetKey: String, _: ImportItem) => {
                communityManager.deleteOrganisationParameter(targetKey.toLong, ctx.onSuccessCalls)
              }
            )
          }
          // System properties
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getSystemProperties != null) {
              exportedCommunity.getSystemProperties.getProperty.asScala.foreach { exportedProperty =>
                dbActions += processFromArchive(ImportItemType.SystemProperty, exportedProperty, exportedProperty.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.SystemProperty, item: ImportItem) => {
                      communityManager.createSystemParameterInternal(toModelSystemParameter(data, item.parentItem.get.targetKey.get.toLong, None))
                    },
                    (data: com.gitb.xml.export.SystemProperty, targetKey: String, item: ImportItem) => {
                      communityManager.updateSystemParameterInternal(toModelSystemParameter(data, item.parentItem.get.targetKey.get.toLong, Some(targetKey.toLong)), updateDisplayOrder = true, ctx.onSuccessCalls)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntitySystemParameter, exportedProperty.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.SystemProperty, ctx,
              (targetKey: String, _: ImportItem) => {
                communityManager.deleteSystemParameter(targetKey.toLong, ctx.onSuccessCalls)
              }
            )
          }
          // Landing pages
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getLandingPages != null) {
              exportedCommunity.getLandingPages.getLandingPage.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.LandingPage, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.LandingPage, item: ImportItem) => {
                      customContentManager.createCustomContentInternal(toModelLandingPage(data, item.parentItem.get.targetKey.get.toLong))
                    },
                    (data: com.gitb.xml.export.LandingPage, targetKey: String, item: ImportItem) => {
                      customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, item.parentItem.get.targetKey.get.toLong)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.LandingPage, ctx,
              (targetKey: String, _: ImportItem) => {
                customContentManager.deleteCustomContentInternal(targetKey.toLong)
              }
            )
          }
          // Legal notices
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getLegalNotices != null) {
              exportedCommunity.getLegalNotices.getLegalNotice.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.LegalNotice, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.LegalNotice, item: ImportItem) => {
                      customContentManager.createCustomContentInternal(toModelLegalNotice(data, item.parentItem.get.targetKey.get.toLong))
                    },
                    (data: com.gitb.xml.export.LegalNotice, targetKey: String, item: ImportItem) => {
                      customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, item.parentItem.get.targetKey.get.toLong)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.LegalNotice, ctx,
              (targetKey: String, _: ImportItem) => {
                customContentManager.deleteCustomContentInternal(targetKey.toLong)
              }
            )
          }
          // Error templates
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getErrorTemplates != null) {
              exportedCommunity.getErrorTemplates.getErrorTemplate.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.ErrorTemplate, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.ErrorTemplate, item: ImportItem) => {
                      customContentManager.createCustomContentInternal(toModelErrorTemplate(data, item.parentItem.get.targetKey.get.toLong))
                    },
                    (data: com.gitb.xml.export.ErrorTemplate, targetKey: String, item: ImportItem) => {
                      customContentManager.updateCustomContentInternal(targetKey.toLong, data.getName, Option(data.getDescription), data.getContent, data.isDefault, item.parentItem.get.targetKey.get.toLong)
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityCustomContent, exportedContent.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.ErrorTemplate, ctx,
              (targetKey: String, _: ImportItem) => {
                customContentManager.deleteCustomContentInternal(targetKey.toLong)
              }
            )
          }
          // Triggers
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getTriggers != null) {
              exportedCommunity.getTriggers.getTrigger.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.Trigger, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.Trigger, item: ImportItem) => {
                      triggerManager.createTriggerInternal(toModelTrigger(None, data, item.parentItem.get.targetKey.get.toLong, ctx))
                    },
                    (data: com.gitb.xml.export.Trigger, targetKey: String, item: ImportItem) => {
                      triggerManager.updateTriggerInternal(toModelTrigger(Some(targetKey.toLong), data, item.parentItem.get.targetKey.get.toLong, ctx))
                    }
                  )
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.Trigger, ctx,
              (targetKey: String, _: ImportItem) => {
                triggerHelper.deleteTriggerInternal(targetKey.toLong)
              }
            )
          }
          // Test flags
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getTestFlags != null) {
              exportedCommunity.getTestFlags.getTestFlag.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.TestFlag, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.TestFlag, item: ImportItem) => {
                      testFlagManager.createTestFlagInternal(toModelTestFlag(None, data, item.parentItem.get.targetKey.get.toLong))
                    },
                    (data: com.gitb.xml.export.TestFlag, targetKey: String, item: ImportItem) => {
                      testFlagManager.updateTestFlagInternal(toModelTestFlag(Some(targetKey.toLong), data, item.parentItem.get.targetKey.get.toLong))
                    }
                  ),
                  archiveTranslations(DataTranslationManager.EntityTestFlag, exportedContent.getDataTranslations)
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.TestFlag, ctx,
              (targetKey: String, _: ImportItem) => {
                testFlagManager.deleteTestFlagInternal(targetKey.toLong)
              }
            )
          }
          // Resources
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getResources != null) {
              exportedCommunity.getResources.getResource.asScala.foreach { exportedContent =>
                dbActions += processFromArchive(ImportItemType.CommunityResource, exportedContent, exportedContent.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.CommunityResource, item: ImportItem) => {
                      val fileToStore = binaryContentToTempFile(ctx, data.getContent, data.getContentFile)
                      ctx.onFailureCalls += (() => if (fileToStore.exists()) { FileUtils.deleteQuietly(fileToStore) })
                      communityResourceManager.createCommunityResourceInternal(toModelCommunityResource(data, item.parentItem.get.targetKey.get.toLong), fileToStore, ctx.onSuccessCalls)
                    },
                    (data: com.gitb.xml.export.CommunityResource, targetKey: String, item: ImportItem) => {
                      val fileToStore = binaryContentToTempFile(ctx, data.getContent, data.getContentFile)
                      ctx.onFailureCalls += (() => if (fileToStore.exists()) { FileUtils.deleteQuietly(fileToStore) })
                      communityResourceManager.updateCommunityResourceInternal(Some(item.parentItem.get.targetKey.get.toLong), targetKey.toLong, Some(data.getName), Some(Option(data.getDescription)), Some(fileToStore), ctx.onSuccessCalls)
                    }
                  )
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.CommunityResource, ctx,
              (targetKey: String, item: ImportItem) => {
                communityResourceManager.deleteCommunityResourceInternal(Some(item.parentItem.get.targetKey.get.toLong), targetKey.toLong, ctx.onSuccessCalls)
              }
            )
          }
          // Administrators
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (!Configurations.AUTHENTICATION_SSO_ENABLED && exportedCommunity.getAdministrators != null) {
              exportedCommunity.getAdministrators.getAdministrator.asScala.foreach { exportedUser =>
                dbActions += processFromArchive(ImportItemType.Administrator, exportedUser, exportedUser.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.CommunityAdministrator, _: ImportItem) => {
                      if (!referenceUserEmails.contains(exportedUser.getEmail.toLowerCase)) {
                        referenceUserEmails += exportedUser.getEmail.toLowerCase
                        val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx).get
                        val user = toModelAdministrator(data, None, communityAdminOrganisationId.get, ctx.importSettings)
                        val preferences = toModelUserPreferences(data)
                        userManager.createUserInternal(user, preferences, communityId)
                      } else {
                        DBIO.successful(())
                      }
                    },
                    (data: com.gitb.xml.export.CommunityAdministrator, targetKey: String, _: ImportItem) => {
                      /*
                        We don't update the email as this must anyway be already matching (this was how the user was found
                        to be existing). Not updating the email avoids the need to check that the email is unique with respect
                        to other users.
                       */
                      userManager.updateUserInternal(targetKey.toLong, data.getName, passwordForUpdate(ctx.importSettings, data.getPassword, data.isOnetimePassword), None, toModelUserPreferences(data))
                    }
                  )
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            if (!Configurations.AUTHENTICATION_SSO_ENABLED) {
              processRemaining(ImportItemType.Administrator, ctx,
                (targetKey: String, _: ImportItem) => {
                  val userId = targetKey.toLong
                  if (ownUserId.isDefined && ownUserId.get.longValue() != userId) {
                    // Avoid deleting self
                    userManager.deleteUsersInternal(Seq(userId))
                  } else {
                    DBIO.successful(())
                  }
                }
              )
            } else {
              DBIO.successful(())
            }
          }
          // Organisations
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                dbActions += processFromArchive(ImportItemType.Organisation, exportedOrganisation, exportedOrganisation.getId, ctx,
                  ImportCallbacks.set(
                    (data: com.gitb.xml.export.Organisation, item: ImportItem) => {
                      for {
                        orgInfo <- {
                          organisationManager.createOrganizationWithRelatedData(
                            models.Organizations(
                              0L, data.getShortName, data.getFullName, OrganizationType.Vendor.id.toShort, adminOrganization = false,
                              getProcessedDbId(data.getLandingPage, ImportItemType.LandingPage, ctx),
                              getProcessedDbId(data.getLegalNotice, ImportItemType.LegalNotice, ctx),
                              getProcessedDbId(data.getErrorTemplate, ImportItemType.ErrorTemplate, ctx),
                              template = data.isTemplate, Option(data.getTemplateName), Option(data.getApiKey), Option(data.getSelfRegistrationToken), data.isSelfRegDefault, item.parentItem.get.targetKey.get.toLong
                            ), None, None, None, TestSetupCopyOptions.Nothing,
                            checkApiKeyUniqueness = true, setDefaultPropertyValues = false, ctx.onSuccessCalls
                          )
                        }
                      } yield orgInfo.organisationId
                    },
                    (data: com.gitb.xml.export.Organisation, targetKey: String, _: ImportItem) => {
                      if (communityAdminOrganisationId.get.longValue() == targetKey.toLong.longValue()) {
                        // Prevent updating the community's admin organisation.
                        DBIO.successful(())
                      } else {
                        organisationManager.updateOrganizationInternal(targetKey.toLong, data.getShortName, data.getFullName,
                          getProcessedDbId(data.getLandingPage, ImportItemType.LandingPage, ctx),
                          getProcessedDbId(data.getLegalNotice, ImportItemType.LegalNotice, ctx),
                          getProcessedDbId(data.getErrorTemplate, ImportItemType.ErrorTemplate, ctx),
                          data.isTemplate, Option(data.getTemplateName), Some(Option(data.getApiKey)), Some(Option(data.getSelfRegistrationToken)), Some(data.isSelfRegDefault), None, None,
                          checkApiKeyUniqueness = true, ctx.onSuccessCalls
                        )
                      }
                    }
                  ),
                  // Only organisation templates have translations (of the name of the template).
                  if (exportedOrganisation.isTemplate) archiveTranslations(DataTranslationManager.EntityOrganisationTemplate, exportedOrganisation.getDataTranslations) else None
                )
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.Organisation, ctx,
              (targetKey: String, _: ImportItem) => {
                if (communityAdminOrganisationId.get.longValue() == targetKey.toLong.longValue()) {
                  // Prevent deleting the community's admin organisation.
                  DBIO.successful(())
                } else {
                  organisationManager.deleteOrganization(targetKey.toLong, ctx.onSuccessCalls)
                }
              }
            )
          }
          // Organisation users
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (!Configurations.AUTHENTICATION_SSO_ENABLED && exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getUsers != null) {
                  exportedOrganisation.getUsers.getUser.asScala.foreach { exportedUser =>
                    dbActions += processFromArchive(ImportItemType.OrganisationUser, exportedUser, exportedUser.getId, ctx,
                      ImportCallbacks.set(
                        (data: com.gitb.xml.export.OrganisationUser, item: ImportItem) => {
                          if (!referenceUserEmails.contains(exportedUser.getEmail.toLowerCase)) {
                            referenceUserEmails += exportedUser.getEmail.toLowerCase
                            val communityId = getProcessedDbId(exportedCommunity, ImportItemType.Community, ctx).get
                            val user = toModelOrganisationUser(data, None, toModelUserRole(data.getRole), item.parentItem.get.targetKey.get.toLong, ctx.importSettings)
                            val preferences = toModelUserPreferences(data)
                            userManager.createUserInternal(user, preferences, communityId)
                          } else {
                            DBIO.successful(())
                          }
                        },
                        (data: com.gitb.xml.export.OrganisationUser, targetKey: String, _: ImportItem) => {
                          /*
                            We don't update the email as this must anyway be already matching (this was how the user was found
                            to be existing). Not updating the email avoids the need to check that the email is unique with respect
                            to other users.
                           */
                          userManager.updateUserInternal(targetKey.toLong, data.getName, passwordForUpdate(ctx.importSettings, data.getPassword, data.isOnetimePassword), Some(toModelUserRole(data.getRole)), toModelUserPreferences(data))
                        }
                      )
                    )
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            if (!Configurations.AUTHENTICATION_SSO_ENABLED) {
              processRemaining(ImportItemType.OrganisationUser, ctx,
                (targetKey: String, _: ImportItem) => {
                  val userId = targetKey.toLong
                  userManager.deleteUsersInternal(Seq(userId))
                }
              )
            } else {
              DBIO.successful(())
            }
          }
          // Organisation property values
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getPropertyValues != null) {
                  exportedOrganisation.getPropertyValues.getProperty.asScala.foreach { exportedValue =>
                    dbActions += processFromArchive(ImportItemType.OrganisationPropertyValue, exportedValue, exportedValue.getId, ctx,
                      ImportCallbacks.set(
                        (data: com.gitb.xml.export.OrganisationPropertyValue, item: ImportItem) => {
                          val relatedPropertyId = getProcessedDbId(data.getProperty, ImportItemType.OrganisationProperty, ctx)
                          if (relatedPropertyId.isDefined) {
                            val organisationId = item.parentItem.get.targetKey.get.toLong
                            // The property this value related to has either been updated or inserted.
                            val key = s"${organisationId}_${relatedPropertyId.get}"
                            if (!hasExisting(ImportItemType.OrganisationPropertyValue, key, ctx)) {
                              val fileData = parameterFileMetadata(ctx, data.getProperty.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                              if (fileData._3.isDefined) {
                                ctx.onSuccessCalls += (() => repositoryUtils.setOrganisationPropertyFile(relatedPropertyId.get, organisationId, fileData._3.get))
                              }
                              for {
                                _ <- PersistenceSchema.organisationParameterValues += models.OrganisationParameterValues(organisationId, relatedPropertyId.get, manageEncryptionIfNeeded(ctx.importSettings, data.getProperty.getType, Option(data.getValue)).get, fileData._2)
                                key <- DBIO.successful(key)
                              } yield key
                            } else {
                              DBIO.successful(())
                            }
                          } else {
                            DBIO.successful(())
                          }
                        },
                        (data: com.gitb.xml.export.OrganisationPropertyValue, targetKey: String, _: ImportItem) => {
                          val keyParts = StringUtils.split(targetKey, "_") // target key: [organisation ID]_[property ID]
                          val organisationId = keyParts(0).toLong
                          val propertyId = keyParts(1).toLong
                          if (getProcessedDbId(data.getProperty, ImportItemType.OrganisationProperty, ctx).isDefined) {
                            val fileData = parameterFileMetadata(ctx, data.getProperty.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                            if (fileData._3.isDefined) {
                              ctx.onSuccessCalls += (() => repositoryUtils.setOrganisationPropertyFile(propertyId, organisationId, fileData._3.get))
                            }
                            val q = for { p <- PersistenceSchema.organisationParameterValues.filter(_.organisation === organisationId).filter(_.parameter === propertyId) } yield (p.value, p.contentType)
                            q.update(manageEncryptionIfNeeded(ctx.importSettings, data.getProperty.getType, Some(data.getValue)).get, fileData._2)
                          } else {
                            DBIO.successful(())
                          }
                        }
                      )
                    )
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.OrganisationPropertyValue, ctx,
              (targetKey: String, _: ImportItem) => {
                val keyParts = StringUtils.split(targetKey, "_") // target key: [organisation ID]_[property ID]
                val organisationId = keyParts(0).toLong
                val propertyId = keyParts(1).toLong
                ctx.onSuccessCalls += (() => repositoryUtils.deleteOrganisationPropertyFile(propertyId, organisationId))
                PersistenceSchema.organisationParameterValues.filter(_.organisation === organisationId).filter(_.parameter === propertyId).delete
              }
            )
          }
          // Systems
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getSystems != null) {
                  exportedOrganisation.getSystems.getSystem.asScala.foreach { exportedSystem =>
                    dbActions += processFromArchive(ImportItemType.System, exportedSystem, exportedSystem.getId, ctx,
                      ImportCallbacks.set(
                        (data: com.gitb.xml.export.System, item: ImportItem) => {
                          systemManager.registerSystemInternal(models.Systems(0L, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getVersion), Option(data.getApiKey).getOrElse(CryptoUtil.generateApiKey()), Option(data.getBadgeKey).getOrElse(CryptoUtil.generateApiKey()), item.parentItem.get.targetKey.get.toLong), checkApiKeyUniqueness = true)
                        },
                        (data: com.gitb.xml.export.System, _: String, item: ImportItem) => {
                          systemManager.updateSystemProfileInternal(None, targetCommunityId, item.targetKey.get.toLong, data.getShortName, data.getFullName, Option(data.getDescription), Option(data.getVersion), Option(data.getApiKey), Option(data.getBadgeKey),
                            None, None, checkApiKeyUniqueness = true, ctx.onSuccessCalls
                          )
                        }
                      )
                    )
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.System, ctx,
              (targetKey: String, _: ImportItem) => {
                systemManager.deleteSystem(targetKey.toLong, ctx.onSuccessCalls)
              }
            )
          }
          // System property values
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getSystems != null) {
                  exportedOrganisation.getSystems.getSystem.asScala.foreach { exportedSystem =>
                    if (exportedSystem.getPropertyValues != null) {
                      exportedSystem.getPropertyValues.getProperty.asScala.foreach { exportedValue =>
                        dbActions += processFromArchive(ImportItemType.SystemPropertyValue, exportedValue, exportedValue.getId, ctx,
                          ImportCallbacks.set(
                            (data: com.gitb.xml.export.SystemPropertyValue, item: ImportItem) => {
                              val relatedPropertyId = getProcessedDbId(data.getProperty, ImportItemType.SystemProperty, ctx)
                              if (relatedPropertyId.isDefined) {
                                val systemId = item.parentItem.get.targetKey.get.toLong
                                // The property this value related to has either been updated or inserted.
                                val key = s"${systemId}_${relatedPropertyId.get}"
                                if (!hasExisting(ImportItemType.SystemPropertyValue, key, ctx)) {
                                  val fileData = parameterFileMetadata(ctx, data.getProperty.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                                  if (fileData._3.isDefined) {
                                    ctx.onSuccessCalls += (() => repositoryUtils.setSystemPropertyFile(relatedPropertyId.get, systemId, fileData._3.get))
                                  }
                                  for {
                                    _ <- PersistenceSchema.systemParameterValues += models.SystemParameterValues(systemId, relatedPropertyId.get, manageEncryptionIfNeeded(ctx.importSettings, data.getProperty.getType, Option(data.getValue)).get, fileData._2)
                                    key <- DBIO.successful(key)
                                  } yield key
                                } else {
                                  DBIO.successful(())
                                }
                              } else {
                                DBIO.successful(())
                              }
                            },
                            (data: com.gitb.xml.export.SystemPropertyValue, targetKey: String, _: ImportItem) => {
                              val keyParts = StringUtils.split(targetKey, "_") // target key: [system ID]_[property ID]
                              val systemId = keyParts(0).toLong
                              val propertyId = keyParts(1).toLong
                              if (getProcessedDbId(data.getProperty, ImportItemType.SystemProperty, ctx).isDefined) {
                                val fileData = parameterFileMetadata(ctx, data.getProperty.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                                if (fileData._3.isDefined) {
                                  ctx.onSuccessCalls += (() => repositoryUtils.setSystemPropertyFile(propertyId, systemId, fileData._3.get))
                                }
                                val q = for { p <- PersistenceSchema.systemParameterValues.filter(_.system === systemId).filter(_.parameter === propertyId) } yield (p.value, p.contentType)
                                q.update(manageEncryptionIfNeeded(ctx.importSettings, data.getProperty.getType, Some(data.getValue)).get, fileData._2)
                              } else {
                                DBIO.successful(())
                              }
                            }
                          )
                        )
                      }
                    }
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.SystemPropertyValue, ctx,
              (targetKey: String, _: ImportItem) => {
                val keyParts = StringUtils.split(targetKey, "_") // target key: [system ID]_[property ID]
                val systemId = keyParts(0).toLong
                val propertyId = keyParts(1).toLong
                ctx.onSuccessCalls += (() => repositoryUtils.deleteSystemPropertyFile(propertyId, systemId))
                PersistenceSchema.systemParameterValues.filter(_.system === systemId).filter(_.parameter === propertyId).delete
              }
            )
          }
          // Statements
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getSystems != null) {
                  exportedOrganisation.getSystems.getSystem.asScala.foreach { exportedSystem =>
                    if (exportedSystem.getStatements != null) {
                      exportedSystem.getStatements.getStatement.asScala.foreach { exportedStatement =>
                        dbActions += processFromArchive(ImportItemType.Statement, exportedStatement, exportedStatement.getId, ctx,
                          ImportCallbacks.set(
                            (data: com.gitb.xml.export.ConformanceStatement, item: ImportItem) => {
                              val relatedActorId = getProcessedDbId(data.getActor, ImportItemType.Actor, ctx)
                              var relatedSpecId: Option[Long] = None
                              if (data.getActor != null) {
                                relatedSpecId = getProcessedDbId(data.getActor.getSpecification, ImportItemType.Specification, ctx)
                              }
                              if (relatedActorId.isDefined && relatedSpecId.isDefined) {
                                val systemId = item.parentItem.get.targetKey.get.toLong
                                val key = s"${systemId}_${relatedActorId.get}"
                                if (!hasExisting(ImportItemType.Statement, key, ctx)) {
                                  for {
                                    _ <- systemManager.defineConformanceStatementIfNotExisting(systemId, relatedSpecId.get, relatedActorId.get, setDefaultParameterValues = false)
                                    key <- DBIO.successful(key)
                                  } yield key
                                } else {
                                  DBIO.successful(())
                                }
                              } else {
                                DBIO.successful(())
                              }
                            },
                            (_: com.gitb.xml.export.ConformanceStatement, _: String, _: ImportItem) => {
                              // Nothing to update.
                              DBIO.successful(())
                            }
                          )
                        )
                      }
                    }
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.Statement, ctx,
              (targetKey: String, _: ImportItem) => {
                // Key: [System ID]_[actor ID]
                val keyParts = StringUtils.split(targetKey, "_")
                val systemId = keyParts(0).toLong
                val actorId = keyParts(1).toLong
                systemManager.deleteConformanceStatements(systemId, List(actorId), ctx.onSuccessCalls)
              }
            )
          }
          // Statement configurations
          _ <- {
            val dbActions = ListBuffer[DBIO[_]]()
            if (exportedCommunity.getOrganisations != null) {
              exportedCommunity.getOrganisations.getOrganisation.asScala.foreach { exportedOrganisation =>
                if (exportedOrganisation.getSystems != null) {
                  exportedOrganisation.getSystems.getSystem.asScala.foreach { exportedSystem =>
                    if (exportedSystem.getStatements != null) {
                      exportedSystem.getStatements.getStatement.asScala.foreach { exportedStatement =>
                        if (exportedStatement.getConfigurations != null) {
                          exportedStatement.getConfigurations.getConfiguration.asScala.foreach { exportedValue =>
                            dbActions += processFromArchive(ImportItemType.StatementConfiguration, exportedValue, exportedValue.getId, ctx,
                              ImportCallbacks.set(
                                (data: com.gitb.xml.export.Configuration, item: ImportItem) => {
                                  val relatedParameterId = getProcessedDbId(data.getParameter, ImportItemType.EndpointParameter, ctx)
                                  var relatedEndpointId: Option[Long] = None
                                  if (data.getParameter != null) {
                                    relatedEndpointId = getProcessedDbId(data.getParameter.getEndpoint, ImportItemType.Endpoint, ctx)
                                  }
                                  if (relatedParameterId.isDefined && relatedEndpointId.isDefined) {
                                    val statementTargetKeyParts = StringUtils.split(item.parentItem.get.targetKey.get, "_") // [System ID]_[Actor ID]
                                    val relatedActorId = statementTargetKeyParts(1).toLong
                                    val relatedSystemId = item.parentItem.get.parentItem.get.targetKey.get.toLong // Statement -> System
                                    val key = s"${relatedActorId}_${relatedEndpointId.get}_${relatedSystemId}_${relatedParameterId.get}"
                                    if (!hasExisting(ImportItemType.StatementConfiguration, key, ctx)) {
                                      val fileData = parameterFileMetadata(ctx, data.getParameter.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                                      for {
                                        _ <- systemManager.saveEndpointConfigurationInternal(forceAdd = true, forceUpdate = false,
                                          models.Configs(relatedSystemId, relatedParameterId.get, relatedEndpointId.get, manageEncryptionIfNeeded(ctx.importSettings, data.getParameter.getType, Option(data.getValue)).get, fileData._2), fileData._3, ctx.onSuccessCalls)
                                        key <- DBIO.successful(s"${relatedEndpointId.get}_${relatedSystemId}_${relatedParameterId.get}")
                                      } yield key
                                    } else {
                                      DBIO.successful(())
                                    }
                                  } else {
                                    DBIO.successful(())
                                  }
                                },
                                (data: com.gitb.xml.export.Configuration, targetKey: String, item: ImportItem) => {
                                  val configKeyParts = StringUtils.split(targetKey, "_") // [Actor ID]_[endpoint ID]_[System ID]_[parameter ID]
                                  val relatedActorId = configKeyParts(0).toLong
                                  val relatedParameterId = getProcessedDbId(data.getParameter, ImportItemType.EndpointParameter, ctx)
                                  var relatedEndpointId: Option[Long] = None
                                  if (data.getParameter != null) {
                                    relatedEndpointId = getProcessedDbId(data.getParameter.getEndpoint, ImportItemType.Endpoint, ctx)
                                  }
                                  if (relatedParameterId.isDefined && relatedEndpointId.isDefined) {
                                    val fileData = parameterFileMetadata(ctx, data.getParameter.getType, isDomainParameter = false, data.getValue, data.getValueFile)
                                    val relatedSystemId = item.parentItem.get.parentItem.get.targetKey.get.toLong // Statement -> System
                                    for {
                                      _ <- systemManager.saveEndpointConfigurationInternal(forceAdd = false, forceUpdate = true,
                                        models.Configs(relatedSystemId, relatedParameterId.get, relatedEndpointId.get, manageEncryptionIfNeeded(ctx.importSettings, data.getParameter.getType, Option(data.getValue)).get, fileData._2), fileData._3, ctx.onSuccessCalls)
                                      key <- DBIO.successful(s"${relatedActorId}_${relatedEndpointId.get}_${relatedSystemId}_${relatedParameterId.get}")
                                    } yield key
                                  } else {
                                    DBIO.successful(())
                                  }
                                }
                              )
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
            toDBIO(dbActions)
          }
          _ <- {
            processRemaining(ImportItemType.StatementConfiguration, ctx,
              (targetKey: String, _: ImportItem) => {
                // Key: [Actor ID]_[Endpoint ID]_[System ID]_[Endpoint parameter ID]
                val keyParts = StringUtils.split(targetKey, "_")
                val endpointId = keyParts(1).toLong
                val systemId = keyParts(2).toLong
                val parameterId = keyParts(3).toLong
                systemManager.deleteEndpointConfigurationInternal(systemId, parameterId, endpointId, ctx.onSuccessCalls)
              }
            )
          }
          // Settings
          // We process this here to allow a possible demo account setting to match a previously imported user.
          _ <- {
            if (canDoAdminOperations && exportedData.getSettings != null) {
              completeSystemSettingsImportInternal(exportedData.getSettings, ctx, canDoAdminOperations, ownUserId, referenceUserEmails, systemAdminOrganisationId)
            } else {
              DBIO.successful(())
            }
          }
        } yield ()
        DB.run(completeFileSystemFinalisation(ctx, dbAction).transactionally)
      }
    } yield ()
  }

  private def recordProcessedArchive(archiveHash: String): Future[Unit] = {
    DB.run(PersistenceSchema.insertProcessedArchive += ProcessedArchive(0L, archiveHash, TimeUtil.getCurrentTimestamp())).map(_ => ())
  }

  private def findProcessedArchive(archiveHash: String): Future[Option[ProcessedArchive]] = {
    DB.run(PersistenceSchema.processedArchives.filter(_.hash === archiveHash).result.headOption)
  }

  /**
   * Whether this instance is yet to receive its data: no data archive has been processed and there is nothing more than
   * what a new installation contains.
   */
  def isFreshInstance(): Future[Boolean] = {
    DB.run(
      for {
        hasProcessedArchives <- PersistenceSchema.processedArchives.exists.result
        hasDomains <- PersistenceSchema.domains.exists.result
        hasCommunities <- PersistenceSchema.communities.filter(_.id =!= Constants.DefaultCommunityId).exists.result
      } yield !hasProcessedArchives && !hasDomains && !hasCommunities
    )
  }

  def importSandboxData(archive: File, archiveKey: String, checkArchiveHash: Boolean = true, options: SandboxImportOptions = SandboxImportOptions.default): Future[SandboxImportResult] = {
    // Set the choices of the preview's items and log what they mean.
    def approveImportItems(items: List[ImportItem], deletionsArchive: Boolean = false): Unit = {
      options.approve(items, deletionsArchive)
      logger.info("Data archive [{}] is being applied as follows: {}", archive.getName, options.summarise(items))
    }
    val task = for {
      resultWithHash <- {
        if (checkArchiveHash) {
          var archiveHash: Option[String] = None
          Using.resource(Files.newInputStream(archive.toPath)) { inputStream =>
            archiveHash = Some(DigestUtils.sha256Hex(inputStream))
          }
          findProcessedArchive(archiveHash.get).map { processedArchive =>
            if (processedArchive.isDefined) {
              logger.info("Skipping data archive ["+archive.getName+"] as it has already been processed on ["+TimeUtil.serializeTimestamp(processedArchive.get.processTime)+"]")
              SandboxImportResultWithHash(Some(SandboxImportResult.incomplete()), archiveHash)
            } else {
              SandboxImportResultWithHash(None, archiveHash)
            }
          }
        } else {
          Future.successful(SandboxImportResultWithHash(None, None))
        }
      }
      result <- {
        if (resultWithHash.result.isDefined) {
          Future.successful(resultWithHash.result.get)
        } else {
          logger.info("Processing data archive [" + archive.getName + "]")
          val importSettings = new ImportSettings()
          importSettings.encryptionKey = Some(archiveKey)
          importSettings.sandboxImport = true
          importSettings.keepExistingPasswords = options.keepPasswords
          importPreviewManager.prepareImportPreview(archive, importSettings, requireDomain = false, requireCommunity = false, requireSettings = false, requireDeletions = false, importsLanguageSettings = true).flatMap { preparationResult =>
            preparationResult._5.foreach { mismatch =>
              logger.warn("The texts of data archive [{}] are in language [{}] and none are in the default language [{}] of this instance. They are imported as texts of the default language, replacing those of matched entries.", archive.getName, mismatch.archiveLanguage, mismatch.targetLanguage)
            }
            val task = if (preparationResult._1.isDefined) {
              logger.warn("Unable to process data archive ["+archive.getName+"]: " + preparationResult._1.get._2.text)
              Future.successful {
                SandboxImportResult.incomplete(preparationResult._1.get._2.text)
              }
            } else {
              if (preparationResult._2.get.getCommunities != null && !preparationResult._2.get.getCommunities.getCommunity.isEmpty) {
                // Community import.
                val exportData = preparationResult._2.get
                // Step 1 - prepare import.
                var importItems: List[ImportItem] = null
                // Check to see if a community can be matched by the defined (in the archive) API key.
                communityManager.getByApiKey(exportData.getCommunities.getCommunity.get(0).getApiKey).flatMap { community =>
                  val targetCommunityId = community.map(_.id)
                  importPreviewManager.previewCommunityImport(exportData, targetCommunityId, canDoAdminOperations = true, new ImportSettings).flatMap { previewResult =>
                    val items = new ListBuffer[ImportItem]()
                    // First add domain.
                    if (previewResult._2.isDefined) {
                      items += previewResult._2.get
                    }
                    // Next add community.
                    items += previewResult._1.get
                    // Finally add system settings.
                    if (previewResult._3.isDefined) {
                      items += previewResult._3.get
                    }
                    importItems = items.toList
                    // Set the choice of all import items.
                    approveImportItems(importItems)
                    // Step 2 - Import.
                    importSettings.dataFilePath = Some(importPreviewManager.getPendingImportFile(preparationResult._4.get, preparationResult._3.get).get.toPath)
                    completeCommunityImport(exportData, importSettings, importItems, targetCommunityId, canDoAdminOperations = true, None).map { _ =>
                      // Avoid processing this archive again.
                      SandboxImportResult.complete()
                    }
                  }
                }
              } else if (preparationResult._2.get.getDomains != null && !preparationResult._2.get.getDomains.getDomain.isEmpty) {
                // Domain import.
                val exportedDomain = preparationResult._2.get.getDomains.getDomain.get(0)
                // Step 1 - prepare import.
                // Check to see if a domain can be matched by the defined (in the archive) API key.
                domainManager.getByApiKey(exportedDomain.getApiKey).flatMap { domain =>
                  val targetDomainId = domain.map(_.id)
                  importPreviewManager.previewDomainImport(exportedDomain, targetDomainId, canDoAdminOperations = true, new ImportSettings).flatMap { previewResult =>
                    val importItems = List(previewResult)
                    // Set the choice of all import items.
                    approveImportItems(importItems)
                    // Step 2 - Import.
                    importSettings.dataFilePath = Some(importPreviewManager.getPendingImportFile(preparationResult._4.get, preparationResult._3.get).get.toPath)
                    completeDomainImport(exportedDomain, importSettings, importItems, targetDomainId, canAddOrDeleteDomain = true).map { _ =>
                      // Avoid processing this archive again.
                      SandboxImportResult.complete()
                    }
                  }
                }
              } else if (preparationResult._2.get.getSettings != null) {
                // System settings import.
                val exportedSettings = preparationResult._2.get.getSettings
                // Step 1 - prepare import.
                importPreviewManager.previewSystemSettingsImport(exportedSettings).flatMap { previewResult =>
                  val importItems = List(previewResult._1)
                  // Set the choice of all import items.
                  approveImportItems(importItems)
                  // Step 2 - Import.
                  importSettings.dataFilePath = Some(importPreviewManager.getPendingImportFile(preparationResult._4.get, preparationResult._3.get).get.toPath)
                  completeSystemSettingsImport(exportedSettings, importSettings, importItems, canManageSettings = true, None).map { _ =>
                    // Avoid processing this archive again.
                    SandboxImportResult.complete()
                  }
                }
              } else if (preparationResult._2.get.getDeletions != null) {
                // Deletions import.
                val exportedDeletions = preparationResult._2.get.getDeletions
                // Step 1 - prepare import.
                importPreviewManager.previewDeletionsImport(exportedDeletions).flatMap { previewResult =>
                  // Set all import items to proceed (deletions are the sole purpose of such an archive).
                  approveImportItems(previewResult, deletionsArchive = true)
                  // Step 2 - Import.
                  importSettings.dataFilePath = Some(importPreviewManager.getPendingImportFile(preparationResult._4.get, preparationResult._3.get).get.toPath)
                  completeDeletionsImport(exportedDeletions, importSettings, previewResult).map { _ =>
                    // Avoid processing this archive again.
                    SandboxImportResult.complete()
                  }
                }
              } else {
                val result = SandboxImportResult.incomplete("Provided data archive is empty")
                logger.warn(result.errorMessage.get)
                Future.successful(result)
              }
            }
            task.andThen { _ =>
              if (preparationResult._4.isDefined) {
                FileUtils.deleteQuietly(preparationResult._4.get.toFile)
              }
            }
          }
        }
      }
    } yield (result, resultWithHash.hash)
    task.flatMap { taskOutput =>
      val recordTask = if (taskOutput._1.processingComplete && taskOutput._2.isDefined) {
        recordProcessedArchive(taskOutput._2.get)
      } else {
        Future.successful(())
      }
      recordTask.map { _ =>
        logger.info("Finished processing data archive ["+archive.getName+"]")
        taskOutput._1
      }
    }.recover {
      case e:Exception =>
        logger.warn("Unexpected exception while processing data archive ["+archive.getName+"]", e)
        SandboxImportResult.incomplete()
    }
  }

  private def dataUrlToTempFile(dataUrl: String, suffix: Option[String] = None): File = {
    Files.write(repositoryUtils.createTempFile("itb", suffix), Base64.decodeBase64(MimeUtil.getBase64FromDataURL(dataUrl))).toFile
  }

  private def stringToTempFile(content: String, suffix: Option[String] = None): File = {
    Files.writeString(repositoryUtils.createTempFile("itb", suffix), content).toFile
  }

  /**
   * The file of the archive that is referenced from the export XML.
   */
  private def referencedFile(importSettings: ImportSettings, reference: FileReference): Path = {
    ImportArchiveFiles.resolve(importSettings.dataFilePath.get.getParent, reference)
  }

  /**
   * Copy a referenced file of the archive to a temporary file (streamed, without loading it in memory).
   */
  private def referenceToTempFile(ctx: ImportContext, reference: FileReference, suffix: Option[String] = None): File = {
    Files.copy(referencedFile(ctx.importSettings, reference), repositoryUtils.createTempFile("itb", suffix), StandardCopyOption.REPLACE_EXISTING).toFile
  }

  /**
   * Write a binary content to a temporary file. The content is either a file of the archive (if referenced) or inline
   * (base64 or data URL).
   */
  private def binaryContentToTempFile(ctx: ImportContext, inlineContent: String, reference: FileReference, suffix: Option[String] = None): File = {
    if (reference != null) {
      referenceToTempFile(ctx, reference, suffix)
    } else {
      dataUrlToTempFile(inlineContent, suffix)
    }
  }

  /**
   * Write a text content to a temporary file. The content is either a file of the archive (if referenced) or inline.
   */
  private def textContentToTempFile(ctx: ImportContext, inlineContent: String, reference: FileReference, suffix: Option[String] = None): File = {
    if (reference != null) {
      referenceToTempFile(ctx, reference, suffix)
    } else {
      stringToTempFile(inlineContent, suffix)
    }
  }

  private def parameterFileMetadata(ctx: ImportContext, parameterType: PropertyType, isDomainParameter: Boolean, parameterValue: String, parameterFile: FileReference): (String, Option[String], Option[File]) = {
    val kind = propertyTypeToKind(parameterType, isDomainParameter)
    var fileToStore: Option[File] = None
    var contentType: Option[String] = None
    if (kind == PropertyKind.BINARY) {
      if (parameterFile != null) {
        fileToStore = Some(referenceToTempFile(ctx, parameterFile))
        // Use the recorded content type, or detect it if missing.
        contentType = Option(parameterFile.getContentType).filter(x => StringUtils.isNotBlank(x)).orElse(Option(MimeUtil.getMimeType(fileToStore.get.toPath)))
      } else {
        contentType = Some(MimeUtil.getMimeTypeFromDataURL(parameterValue))
        fileToStore = Some(dataUrlToTempFile(parameterValue))
      }
      ctx.onFailureCalls += (() => if (fileToStore.get.exists()) { FileUtils.deleteQuietly(fileToStore.get) })
      if (Configurations.ANTIVIRUS_SERVER_ENABLED) {
        val virusScanner = new ClamAVClient(Configurations.ANTIVIRUS_SERVER_HOST, Configurations.ANTIVIRUS_SERVER_PORT, Configurations.ANTIVIRUS_SERVER_TIMEOUT)
        require(ClamAVClient.isCleanReply(virusScanner.scan(fileToStore.get)), "A virus was found in one of the imported files")
      }
    }
    (kind, contentType, fileToStore)
  }

}
