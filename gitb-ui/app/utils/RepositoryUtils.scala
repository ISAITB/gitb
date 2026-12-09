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

import com.gitb.core._
import com.gitb.tdl.TestCaseEntry
import com.gitb.utils.{TranslationBundles, XMLUtils}
import config.Configurations
import managers.testsuite.{BundleTexts, TdlBundles, TdlTextBuilder, TdlTextCollector, TestSuiteTdlTexts}
import managers.translations.{TagTranslations, TranslationValidator}
import managers.{BaseManager, DataTranslationManager, TestSuiteManager}
import models.Enums.ReportType.ReportType
import models.Enums.{ReportType, TestResultStatus}
import models._
import org.apache.commons.codec.binary.Base64
import org.apache.commons.io.{FileUtils, FilenameUtils, IOUtils}
import org.apache.commons.lang3.{RandomStringUtils, StringUtils, Strings}
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import tools.jackson.databind.json.JsonMapper
import utils.RepositoryUtils.{ParsedTestCase, TdlTestSuiteInfo, TestCaseGroupWithIndexes, TestCaseInfo}

import java.io.{File, StringWriter}
import java.nio.charset.Charset
import java.nio.file._
import java.nio.file.attribute.BasicFileAttributes
import java.sql.Timestamp
import java.time.LocalDateTime
import java.util
import java.util.UUID
import javax.inject.{Inject, Singleton}
import javax.xml.transform.stream.StreamSource
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.jdk.StreamConverters._
import scala.util.Using
import scala.xml.XML

object RepositoryUtils {

	case class TdlTestSuiteInfo(testSuite: com.gitb.tdl.TestSuite, archivePath: Path)
	case class TestCaseInfo(testCases: Option[List[TestCases]], testCaseGroups: Option[List[TestCaseGroup]], testCaseUpdateApproach: Option[Map[String, Update]])
	case class ParsedTestCase(testCase: TestCases, updateApproach: Option[Update], definition: com.gitb.tdl.TestCase)
	case class TestCaseGroupWithIndexes(group: TestCaseGroup, testCaseEntryIndexes: ListBuffer[Int])

	private final val PENDING_ID_PATTERN = java.util.regex.Pattern.compile("^[A-Za-z0-9]{1,64}$")

	/**
	 * Resolve the folder of a pending item (data import or test suite) from its client-provided identifier.
	 *
	 * The identifier is accepted only if it is a plain alphanumeric name and the resulting path is a direct child of
	 * the pending root, so that it can never point outside it.
	 *
	 * @param pendingRoot The root folder of pending items.
	 * @param pendingId The identifier of the pending item.
	 * @return The item's folder, or None if the identifier is invalid.
	 */
	def resolvePendingFolder(pendingRoot: File, pendingId: String): Option[Path] = {
		if (pendingId != null && PENDING_ID_PATTERN.matcher(pendingId).matches()) {
			val root = pendingRoot.toPath.toAbsolutePath.normalize()
			val folder = root.resolve(pendingId).normalize()
			if (folder.getParent == root) {
				Some(folder)
			} else {
				None
			}
		} else {
			None
		}
	}

}

@Singleton
class RepositoryUtils @Inject() (dbConfigProvider: DatabaseConfigProvider)
																(implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

	import dbConfig.profile.api._

	import scala.jdk.CollectionConverters._

	private final val logger = LoggerFactory.getLogger("RepositoryUtils")
	private final val objectMapper = JsonMapper.shared()

	private final val TEST_SUITE_ELEMENT_LABEL: String = "testsuite"
	private final val TEST_CASE_ELEMENT_LABEL: String = "testcase"
	private final val FILES_PATH: String = "files"
	private final val FILES_DP_PATH: String = "dp"
	private final val FILES_OP_PATH: String = "op"
	private final val FILES_SP_PATH: String = "sp"
	private final val FILES_EP_PATH: String = "ep"
	private final val FILES_CR_PATH: String = "cr"
	private final val FILES_XSLT_PATH: String = "xslt"
	private final val FILES_THEMES_PATH: String = "themes"
	private final val FILES_BADGES_PATH: String = "badges"
	private final val FILES_BADGES_LATEST_PATH: String = "latest"
	private final val FILES_BADGES_SNAPSHOT_PATH: String = "snapshot"
	private final val DATA_PATH: String = "data"
	private final val DATA_PATH_IN: String = "in"
	private final val DATA_PATH_LOCK: String = "data.lock"
	private final val STATUS_UPDATES_PATH: String = "status-updates"

	// The report types that support a custom XSLT stylesheet (all others - e.g. the PDF-only
	// documentation reports and the test data archive - have no stylesheet/XML customisation
	// option at all, so there's no point probing the filesystem or computing a filename for them).
	private final val REPORT_TYPES_WITH_STYLESHEETS: Set[ReportType] = Set(
		ReportType.ConformanceStatementReport, ReportType.ConformanceOverviewReport,
		ReportType.TestCaseReport, ReportType.TestStepReport,
		ReportType.ConformanceStatementCertificate, ReportType.ConformanceOverviewCertificate,
		ReportType.ConformanceStatementDocumentationReport
	)

	private def isChildPath(expectedParent: Path, expectedChild: Path): Boolean = {
		expectedChild.normalize().toAbsolutePath.startsWith(expectedParent.normalize().toAbsolutePath)
	}

	private def getCommunityReportStylesheetFolder(communityId: Long): Path = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_XSLT_PATH, communityId.toString)
	}

	def hasCommunityReportStylesheets(communityId: Long): Boolean = {
		var report = getCommunityReportStylesheet(communityId, ReportType.ConformanceOverviewReport)
		if (report.isEmpty) {
			report = getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementReport)
			if (report.isEmpty) {
				report = getCommunityReportStylesheet(communityId, ReportType.TestCaseReport)
				if (report.isEmpty) {
					report = getCommunityReportStylesheet(communityId, ReportType.TestStepReport)
					if (report.isEmpty) {
						report = getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementDocumentationReport)
					}
				}
			}
		}
		report.isDefined
	}

	def getCommunityReportStylesheet(communityId: Long, reportType: ReportType): Option[Path] = {
		if (REPORT_TYPES_WITH_STYLESHEETS.contains(reportType)) {
			val stylesheetFolder = getCommunityReportStylesheetFolder(communityId)
			val filePath = stylesheetFolder.resolve(stylesheetName(reportType))
			Some(filePath).filter(Files.exists(_))
		} else {
			None
		}
	}

	private def stylesheetName(reportType: ReportType): String = {
		reportType match {
			case ReportType.ConformanceStatementReport => "conformance_statement.xslt"
			case ReportType.ConformanceOverviewReport => "conformance_overview.xslt"
			case ReportType.TestCaseReport => "test_case.xslt"
			case ReportType.TestStepReport => "test_step.xslt"
			case ReportType.ConformanceStatementCertificate => "conformance_statement_certificate.xslt"
			case ReportType.ConformanceOverviewCertificate => "conformance_overview_certificate.xslt"
			case ReportType.ConformanceStatementDocumentationReport => "conformance_statement_documentation.xslt"
			case _ => throw new IllegalArgumentException("Unsupported report type %s".formatted(reportType.id))
		}
	}

	def saveCommunityReportStylesheet(communityId: Long, reportType: ReportType, fileToSave: Path): Path = {
		val stylesheetFolder = getCommunityReportStylesheetFolder(communityId)
		if (Files.notExists(stylesheetFolder)) {
			Files.createDirectories(stylesheetFolder)
		}
		val targetPath = stylesheetFolder.resolve(stylesheetName(reportType))
		Files.copy(fileToSave, targetPath, StandardCopyOption.REPLACE_EXISTING)
	}

	def deleteCommunityReportStylesheet(communityId: Long, reportType: ReportType): Unit = {
		val path = getCommunityReportStylesheet(communityId, reportType)
		if (path.isDefined) {
			FileUtils.deleteQuietly(path.get.toFile)
		}
	}

	def deleteCommunityReportStylesheets(communityId: Long): Unit = {
		val path = getCommunityReportStylesheetFolder(communityId)
		FileUtils.deleteQuietly(path.toFile)
	}

	def getThemeResource(themeId: Long, name: String): Option[File] = {
		val resourceFolder = Path.of(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_THEMES_PATH, themeId.toString)
		val resourcePath = resourceFolder.resolve(name)
		if (Files.exists(resourcePath) && isChildPath(resourceFolder, resourcePath)) {
			Some(resourcePath.toFile)
		} else {
			None
		}
	}

	def deleteThemeResource(themeId: Long, name: String): Unit = {
		FileUtils.deleteQuietly(Path.of(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_THEMES_PATH, themeId.toString, name).toFile)
	}

	def deleteThemeResources(themeId: Long): Unit = {
		FileUtils.deleteQuietly(Path.of(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_THEMES_PATH, themeId.toString).toFile)
	}

	def saveThemeResource(themeId: Long, targetName: String, source: File): File = {
		val themeFolder = Path.of(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_THEMES_PATH, themeId.toString)
		if (Files.notExists(themeFolder)) {
			Files.createDirectories(themeFolder)
		}
		val targetPath = themeFolder.resolve(Path.of(targetName))
		Files.copy(source.toPath, targetPath, StandardCopyOption.REPLACE_EXISTING).toFile
	}

	def getConformanceBadge(specificationId: Long, actorId: Option[Long], snapshotId: Option[Long], status: String, exactMatch: Boolean, forReport: Boolean): Option[File] = {
		/*
		 Structure is as follows (folders in square brackets):
		 [badges]
     	[latest]
      	[SPEC_ID]
          SUCCESS/FAILURE/UNDEFINED
          [ACTOR_ID]
						SUCCESS/FAILURE/UNDEFINED
      [snapshot]
        [SNAPSHOT_ID]
          [SPEC_ID]
            SUCCESS/FAILURE/UNDEFINED
            [ACTOR_ID]
              SUCCESS/FAILURE/UNDEFINED
		 */
		val pathParts = new ListBuffer[String]
		pathParts += FILES_PATH
		pathParts += FILES_BADGES_PATH
		if (snapshotId.isDefined) {
			pathParts += FILES_BADGES_SNAPSHOT_PATH
			pathParts += snapshotId.get.toString
		} else {
			pathParts += FILES_BADGES_LATEST_PATH
		}
		pathParts += Math.abs(specificationId).toString
		val specificationFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, pathParts.toList:_*)
		var badge: Option[Path] = None
		if (actorId.isDefined) {
			val actorFolder = specificationFolder.resolve(actorId.get.toString)
			badge = findBadge(actorFolder, status, exactMatch, forReport).headOption
			if (badge.isEmpty && !exactMatch) {
				badge = findBadge(specificationFolder, status, exactMatch, forReport).headOption
			}
		} else {
			badge = findBadge(specificationFolder, status, exactMatch, forReport).headOption
		}
		badge.map(_.toFile)
	}

	private def findBadgeFile(badgeFolder: Path, status: String, forReport: Boolean): List[Path] = {
		val baseFileName = if (forReport) {
			status+".report"
		} else {
			status
		}
		Files.find(badgeFolder, 1, { (file, _) =>
			baseFileName.equals(FilenameUtils.getBaseName(file.getFileName.toString))
		}).toList.asScala.toList
	}

	private def findBadgeFileForStatus(badgeFolder: Path, status: String, exactMatch: Boolean, forReport: Boolean): List[Path] = {
		var path = findBadgeFile(badgeFolder, status, forReport)
		if (path.isEmpty && !exactMatch && forReport) {
			// See if we have a non-report badge as a fallback.
			path = findBadgeFile(badgeFolder, status, forReport = false)
		}
		path
	}

	private def findBadge(badgeFolder: Path, status: String, exactMatch: Boolean, forReport: Boolean): List[Path] = {
		if (Files.exists(badgeFolder)) {
			val statusValue = TestResultStatus.withName(status)
			val pathToReturn = if (statusValue == TestResultStatus.FAILURE) {
				// Return the failure badge if this is defined.
				var failurePath = findBadgeFileForStatus(badgeFolder, status, exactMatch, forReport)
				if (failurePath.isEmpty && !exactMatch) {
					// If not defined return the other/incomplete badge.
					failurePath = findBadgeFileForStatus(badgeFolder, TestResultStatus.UNDEFINED.toString, exactMatch, forReport)
				}
				failurePath
			} else {
				findBadgeFileForStatus(badgeFolder, status, exactMatch, forReport)
			}
			pathToReturn
		} else {
			List.empty
		}
	}

	private def badgeFileName(baseName: String, reference: NamedFile, forReport: Boolean): String = {
		val baseNameToUse = if (forReport) {
			baseName+".report"
		} else {
			baseName
		}
		val extension = FilenameUtils.getExtension(reference.name)
		if (StringUtils.isBlank(extension)) {
			baseNameToUse
		} else {
			baseNameToUse + FilenameUtils.EXTENSION_SEPARATOR + extension
		}
	}

	def setSpecificationBadge(specificationId: Long, badge: NamedFile, status: String, forReport: Boolean): Unit = {
		val specificationFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString)
		if (Files.notExists(specificationFolder)) {
			Files.createDirectories(specificationFolder)
		}
		_setFile(specificationFolder.resolve(badgeFileName(status, badge, forReport)).toFile, badge.file, copy = false)
	}

	def setActorBadge(specificationId: Long, actorId: Long, badge: NamedFile, status: String, forReport: Boolean): Unit = {
		val actorFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString, actorId.toString)
		if (Files.notExists(actorFolder)) {
			Files.createDirectories(actorFolder)
		}
		_setFile(actorFolder.resolve(badgeFileName(status, badge, forReport)).toFile, badge.file, copy = false)
	}

	def deleteSpecificationBadges(specificationId: Long): Unit = {
		_deleteFile(Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString).toFile)
	}

	def deleteSpecificationBadge(specificationId: Long, status: String, forReport: Boolean): Unit = {
		val specificationFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString)
		if (Files.exists(specificationFolder)) {
			findBadge(specificationFolder, status, exactMatch = true, forReport).foreach { badge =>
				_deleteFile(badge.toFile)
			}
		}
	}

	def deleteActorBadges(specificationId: Long, actorId: Long): Unit = {
		_deleteFile(Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString, actorId.toString).toFile)
	}

	def deleteActorBadge(specificationId: Long, actorId: Long, status: String, forReport: Boolean): Unit = {
		val actorFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString, actorId.toString)
		if (Files.exists(actorFolder)) {
			findBadge(actorFolder, status, exactMatch = true, forReport).foreach { badge =>
				_deleteFile(badge.toFile)
			}
		}
	}

	def deleteSnapshotBadges(snapshotId: Long): Unit = {
		_deleteFile(Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_SNAPSHOT_PATH, snapshotId.toString).toFile)
	}

	def addBadgesToConformanceSnapshot(specificationId: Long, snapshotId: Long): Unit = {
		val specificationFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_LATEST_PATH, specificationId.toString)
		if (Files.exists(specificationFolder)) {
			val snapshotFolder = Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_BADGES_PATH, FILES_BADGES_SNAPSHOT_PATH, snapshotId.toString)
			if (Files.notExists(snapshotFolder)) {
				Files.createDirectories(snapshotFolder)
			}
			FileUtils.copyDirectoryToDirectory(specificationFolder.toFile, snapshotFolder.toFile)
		}
	}

	def setCommunityResourceFile(communityId: Long, resourceId: Long, content: File): Unit = {
		_setFile(getCommunityResource(communityId, resourceId), content, copy = false)
	}

	def getCommunityResource(communityId: Long, resourceId: Long): File = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_CR_PATH, communityId.toString, resourceId.toString).toFile
	}

	def deleteCommunityResource(communityId: Long, resourceId: Long): Unit = {
		_deleteFile(getCommunityResource(communityId, resourceId))
	}

	private def getDomainParametersFolder(domainId: Long): File = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_DP_PATH, domainId.toString).toFile
	}

	def getDomainParameterFile(domainId: Long, parameterId: Long): File = {
		Paths.get(getDomainParametersFolder(domainId).getAbsolutePath, parameterId.toString).toFile
	}

	def deleteDomainParameterFile(domainId: Long, parameterId: Long): Unit = {
		_deleteFile(getDomainParameterFile(domainId, parameterId))
	}

	def setDomainParameterFile(domainId: Long, parameterId: Long, newFile: File): Unit = {
		setDomainParameterFile(domainId, parameterId, newFile, copy = false)
	}

	def setDomainParameterFile(domainId: Long, parameterId: Long, newFile: File, copy: Boolean): Unit = {
		_setFile(getDomainParameterFile(domainId, parameterId), newFile, copy)
	}

	private def getOrganisationPropertiesFolder(parameterId: Long): File = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_OP_PATH, parameterId.toString).toFile
	}

	def getOrganisationPropertyFile(parameterId: Long, organisationId: Long): File = {
		Paths.get(getOrganisationPropertiesFolder(parameterId).getAbsolutePath, s"${organisationId}_${parameterId}").toFile
	}

	def deleteOrganisationPropertiesFolder(parameterId: Long): Unit = {
		val folder = getOrganisationPropertiesFolder(parameterId)
		if (folder.exists()) {
			FileUtils.deleteQuietly(folder)
		}
	}

	def deleteOrganisationPropertyFile(parameterId: Long, organisationId: Long): Unit = {
		_deleteFile(getOrganisationPropertyFile(parameterId, organisationId))
	}

	def setOrganisationPropertyFile(parameterId: Long, organisationId: Long, newFile: File): Unit = {
		setOrganisationPropertyFile(parameterId, organisationId, newFile, copy = false)
	}

	def setOrganisationPropertyFile(parameterId: Long, organisationId: Long, newFile: File, copy: Boolean): Unit = {
		_setFile(getOrganisationPropertyFile(parameterId, organisationId), newFile, copy)
	}

	private def getSystemPropertiesFolder(parameterId: Long): File = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_SP_PATH, parameterId.toString).toFile
	}

	def getSystemPropertyFile(parameterId: Long, systemId: Long): File = {
		Paths.get(getSystemPropertiesFolder(parameterId).getAbsolutePath, s"${systemId}_${parameterId}").toFile
	}

	def deleteSystemPropertiesFolder(parameterId: Long): Unit = {
		val folder = getSystemPropertiesFolder(parameterId)
		if (folder.exists()) {
			FileUtils.deleteQuietly(folder)
		}
	}

	def deleteSystemPropertyFile(parameterId: Long, systemId: Long): Unit = {
		_deleteFile(getSystemPropertyFile(parameterId, systemId))
	}

	def setSystemPropertyFile(parameterId: Long, systemId: Long, newFile: File): Unit = {
		setSystemPropertyFile(parameterId: Long, systemId: Long, newFile: File, copy = false)
	}

	def setSystemPropertyFile(parameterId: Long, systemId: Long, newFile: File, copy: Boolean): Unit = {
		_setFile(getSystemPropertyFile(parameterId, systemId), newFile, copy)
	}

	private def getStatementParametersFolder(parameterId: Long): File = {
		Paths.get(Configurations.TEST_CASE_REPOSITORY_PATH, FILES_PATH, FILES_EP_PATH, parameterId.toString).toFile
	}

	def getStatementParameterFile(parameterId: Long, systemId: Long): File = {
		Paths.get(getStatementParametersFolder(parameterId).getAbsolutePath, s"${systemId}_${parameterId}").toFile
	}

	def deleteStatementParametersFolder(parameterId: Long): Unit = {
		val folder = getStatementParametersFolder(parameterId)
		if (folder.exists()) {
			FileUtils.deleteQuietly(folder)
		}
	}

	def deleteStatementParameterFile(parameterId: Long, systemId: Long): Unit = {
		_deleteFile(getStatementParameterFile(parameterId, systemId))
	}

	def setStatementParameterFile(parameterId: Long, systemId: Long, newFile: File): Unit = {
		setStatementParameterFile(parameterId, systemId, newFile, copy = false)
	}

	def setStatementParameterFile(parameterId: Long, systemId: Long, newFile: File, copy: Boolean): Unit = {
		_setFile(getStatementParameterFile(parameterId, systemId), newFile, copy)
	}

	private def _setFile(target: File, newFile: File, copy: Boolean): Unit = {
		if (newFile.exists()) {
			Files.createDirectories(target.getParentFile.toPath)
			if (copy) {
				Files.copy(newFile.toPath, target.toPath, StandardCopyOption.REPLACE_EXISTING)
			} else {
				Files.move(newFile.toPath, target.toPath, StandardCopyOption.REPLACE_EXISTING)
			}
		}
	}

	private def _deleteFile(target: File): Unit = {
		if (target.exists()) {
			FileUtils.deleteQuietly(target)
		}
		// Delete the parameter folder if empty.
		val parentContents = target.getParentFile.list()
		if (parentContents == null || parentContents.isEmpty) {
			FileUtils.deleteQuietly(target.getParentFile)
		}
	}

	private def getRepositoryPath(): File = {
		new File(Configurations.TEST_CASE_REPOSITORY_PATH)
	}

	def getStatusUpdatesFolder(): File = {
		new File(getRepositoryPath(), STATUS_UPDATES_PATH)
	}

	def getTempFolder(): File = {
		new File(getRepositoryPath(), "tmp")
	}

	/**
	 * The working folder of operations that create throwaway files and folders (and delete them once done). Nothing is
	 * created directly in the temp folder: whatever an interrupted or failed operation leaves here is removed by a periodic
	 * cleanup (see hooks.PostStartHook).
	 */
	def getWorkFolder(): File = {
		new File(getTempFolder(), "work")
	}

	/**
	 * Create a new empty file in the application's work folder (never the OS temp folder). Callers are responsible for
	 * deleting the file once it is no longer needed.
	 */
	def createTempFile(prefix: String, suffix: Option[String] = None): Path = {
		Files.createTempFile(Files.createDirectories(getWorkFolder().toPath), prefix, suffix.orNull)
	}

	/**
	 * Create a new empty folder in the application's work folder (never the OS temp folder). Callers are responsible for
	 * deleting the folder once it is no longer needed.
	 */
	def createTempFolder(prefix: String): Path = {
		Files.createTempDirectory(Files.createDirectories(getWorkFolder().toPath), prefix)
	}

	/**
	 * The root folder of uploaded (or fetched) test suite archives while they are validated and deployed. An archive
	 * awaiting the user's confirmation is moved (with its folder) to the pending folder.
	 */
	def getTestSuiteUploadFolder(): File = {
		new File(getTempFolder(), "test-suite-uploads")
	}

	/**
	 * A new (not yet existing) file for an uploaded test suite archive, in its own folder of the test suite upload folder
	 * (the folder's name serves as the pending test suite's identifier). Callers delete the folder once done.
	 */
	def newTestSuiteUploadFile(): File = {
		val folder = new File(getTestSuiteUploadFolder(), RandomStringUtils.secure().next(10, false, true))
		Files.createDirectories(folder.toPath)
		new File(folder, "ts_" + RandomStringUtils.secure().next(10, false, true) + ".zip")
	}

	def getTempReportFolder(): File = {
		new File(getTempFolder(), "reports")
	}

	def getRestApiDocsDocumentation(): File = {
		new File(getTempFolder(), "openapi.json")
	}

	def getDevelopmentApiKeyFile(): File = {
		new File(getRepositoryPath(), "development-api-key.txt")
	}

	/**
	 * Persist (or remove) the development API key file on the repository volume.
	 * <p/>
	 * The file is only ever written when running in development mode, to keep this file system location free of
	 * secrets on production instances. If the instance is not (or no longer) in development mode, any existing
	 * file is removed instead.
	 */
	def updateDevelopmentApiKeyFile(value: Option[String]): Unit = {
		val keyFile = getDevelopmentApiKeyFile()
		if (value.isDefined && Configurations.TESTBED_MODE == Constants.DevelopmentMode) {
			Files.createDirectories(keyFile.getParentFile.toPath)
			Files.writeString(keyFile.toPath, value.get, Charset.forName("UTF-8"))
		} else {
			FileUtils.deleteQuietly(keyFile)
		}
	}

	def getTempArchivedSessionWorkspaceFolder(): File = {
		new File(getTempFolder(), "session_archive")
	}

	def getPendingFolder(): File = {
		new File(getTempFolder(), "pending")
	}

	/**
	 * The folder of a pending test suite, or None if the identifier is invalid (see RepositoryUtils.resolvePendingFolder).
	 */
	def getPendingFolder(pendingId: String): Option[Path] = {
		RepositoryUtils.resolvePendingFolder(getPendingFolder(), pendingId)
	}

	/**
	 * The root folder of pending data imports (archives whose preview awaits confirmation or cancellation).
	 */
	def getPendingImportFolder(): File = {
		new File(getTempFolder(), "pending-imports")
	}

	/**
	 * The folder of a pending data import, or None if the identifier is invalid (see RepositoryUtils.resolvePendingFolder).
	 */
	def getPendingImportFolder(pendingImportId: String): Option[Path] = {
		RepositoryUtils.resolvePendingFolder(getPendingImportFolder(), pendingImportId)
	}

	/**
	 * The root folder of the background user jobs' working folders (see managers.UserJobManager).
	 */
	def getUserJobsFolder(): File = {
		new File(getTempFolder(), "jobs")
	}

	def getUserJobFolder(jobId: String): File = {
		new File(getUserJobsFolder(), jobId)
	}

	def getTmpValidationFolder(): File = {
		new File(getTempFolder(), "ts_validation")
	}

	private def getDataRootFolder(): File = {
		new File(getRepositoryPath(), DATA_PATH)
	}

	def createDataLockFile(): Boolean = {
		val lockFile = getDataLockFile()
		if (!lockFile.exists()) {
			lockFile.getParentFile.mkdirs()
			lockFile.createNewFile()
		} else {
			false
		}
	}

	def getDataLockFile(): File = {
		getDataRootFolder().toPath.resolve(DATA_PATH_LOCK).toFile
	}

	def getDataInFolder(): File = {
		getDataRootFolder().toPath.resolve(DATA_PATH_IN).toFile
	}

	private def getTestSuitesRootFolder(): File = {
		new File(getRepositoryPath(), TestSuiteManager.TEST_SUITES_PATH)
	}

	def getDomainTestSuitesPath(domainId: Long): File = {
		val path = Paths.get(
			getTestSuitesRootFolder().getAbsolutePath,
			String.valueOf(domainId)
		)
		path.toFile
	}

	def getTestSuitePath(domainId: Long, testSuiteFileName: String): File = {
		Paths.get(
			getDomainTestSuitesPath(domainId).toString,
			testSuiteFileName
		).toFile
	}

	/**
		* Extracts the test suite resources in the <code>file</code> into the <code>targetFolder</code>
	 *
		* @return id->path maps for the test case files
		*/
	def extractTestSuiteFilesFromZipToFolder(targetFolder: File, file: File): (Option[String], Map[String, String]) = {

		//target folder needs to be deleted due to an unknown exception thrown
		if (targetFolder.exists()) {
			FileUtils.forceDelete(targetFolder)
		}
		logger.info("Creating folder [{}]", targetFolder)
		targetFolder.mkdirs()

		var testSuitePath: Option[String] = None
		val testCasePaths = collection.mutable.HashMap[String, String]()

		if (!targetFolder.exists) {
			throw new Exception("Target folder does not exists")
		}

		if (!targetFolder.isDirectory) {
			throw new Exception("Target folder is not a directory")
		}

		if (!file.exists) {
			throw new Exception("Zip file does not exists")
		}

		val targetFolderPath = targetFolder.toPath
		Using.resource(FileSystems.newFileSystem(file.toPath)) { zip =>
			val zipRoot = zip.getPath("/")
			Using.resource(Files.walk(zipRoot)) { paths =>
				paths.toScala(Iterator).foreach { zipEntry =>
					val newFile = targetFolderPath.resolve(zipRoot.relativize(zipEntry).toString).normalize() // Convert to String to avoid filesystem provider incompatibility.
					if (newFile.startsWith(targetFolderPath)) {
						// The entry is contained within the archive path.
						if (Files.isDirectory(zipEntry)) {
							if (zipEntry != zipRoot) {
								logger.debug("Creating folder [{}]", newFile)
								Files.createDirectories(newFile)
							}
						} else if (!Files.isSymbolicLink(zipEntry)) {
							if (!Files.exists(newFile)) {
								Files.createDirectories(newFile.getParent)
								logger.debug("Creating file [{}]", newFile)
								if (isTestCasePath(zipEntry)) {
									val testCase: com.gitb.tdl.TestCase = getTestCase(zipEntry)
									logger.debug("File [{}] is a test case file", newFile)
									testCasePaths.update(testCase.getId, targetFolderPath.getParent.toUri.relativize(newFile.toUri).getPath)
								} else if (isTestSuitePath(zipEntry)) {
									logger.debug("File [{}] is a test suite file", newFile)
									val path = Strings.CS.removeStart(targetFolderPath.getParent.toUri.relativize(newFile.toUri).getPath, targetFolderPath.getFileName.toString+"/")
									testSuitePath = Some(path)
								}
								Files.copy(zipEntry, newFile)
								logger.debug("Wrote [{}]", newFile)
							} else {
								logger.debug("File [{}] already exists", newFile)
							}
						}
					} else {
						logger.warn("Illegal ZIP entry [{}]", zipEntry)
					}
				}
			}
		}
		(testSuitePath, testCasePaths.toMap)
	}

	def generateTestSuiteFileName(): String = {
		val fileName = "ts_"+RandomStringUtils.secure().next(10, false, true)
		fileName
	}

	private def resolveTestSuiteResource(testSuiteRootFolder: Path, testSuiteDefinitionFile: Option[Path], resourcePath: String): Option[Path] = {
		// First attempt to resolve against the test suite root.
		var resolvedPath: Option[Path] = Some(testSuiteRootFolder.resolve(resourcePath))
		if (!Files.exists(resolvedPath.get)) {
			// If not found, attempt to resolve against the test suite definition file.
			if (testSuiteDefinitionFile.isDefined) {
				resolvedPath = Some(testSuiteDefinitionFile.get.resolveSibling(resourcePath))
				if (!Files.exists(resolvedPath.get)) {
					resolvedPath = None
				}
			} else {
				resolvedPath = None
			}
		}
		resolvedPath
	}

	private def resolveTestSuiteResourceWithOptionalIdentifierPrefix(testSuiteIdentifier: String, testSuiteRootFolder: Path, testSuiteDefinitionFile: Option[Path], resourcePath: String): Option[Path] = {
		// Remove leading path separator (if present).
		val resourcePathToUse = StringUtils.removeStart(resourcePath, '/')
		// First resolve the resource relative to the test suite root or test suite definition file.
		var resolvedPath = resolveTestSuiteResource(testSuiteRootFolder, testSuiteDefinitionFile, resourcePathToUse)
		if (resolvedPath.isEmpty) {
			// If not found then also consider the case that the resource path is prefixed with the test suite identifier.
			val testSuiteIdentifierPath = testSuiteIdentifier+"/";
			if (resourcePathToUse.startsWith(testSuiteIdentifierPath)) {
				val pathWithoutTestSuiteIdentifier = resourcePathToUse.substring(testSuiteIdentifierPath.length())
				resolvedPath = resolveTestSuiteResource(testSuiteRootFolder, testSuiteDefinitionFile, pathWithoutTestSuiteIdentifier)
			}
		}
		// Check to ensure that we remain within the test suite folder.
		resolvedPath.find(path => path.normalize().startsWith(testSuiteRootFolder.normalize()))
	}

	def lookupTestCaseDefinition(domainId: Long, testCasePath: String): Option[Path] = {
		var retrievedResource = getDomainTestSuitesPath(domainId).toPath.resolve(testCasePath) // The path is always prefixed with the test suite root folder.
		if (Files.notExists(retrievedResource)) {
			// Backwards compatibility: Lookup directly under the test-suites folder
			retrievedResource = getTestSuitesRootFolder().toPath.resolve(testCasePath)
			if (Files.notExists(retrievedResource)) {
				None
			} else {
				Some(retrievedResource)
			}
		} else {
			Some(retrievedResource)
		}
	}

	def lookupTestSuiteDefinition(domainId: Long, testSuite: TestSuites): Option[Path] = {
		val testSuiteRootFolder = getDomainTestSuitesPath(domainId).toPath.resolve(testSuite.filename)
		testSuite.definitionPath.map(path => testSuiteRootFolder.resolve(path)).filter(path => Files.isRegularFile(path))
	}

	def lookupTestSuiteResource(domainId: Long, testSuite: TestSuites, resourcePath: String): Option[Path] = {
		val testSuiteRootFolder = getDomainTestSuitesPath(domainId).toPath.resolve(testSuite.filename)
		val testSuiteDefinitionFile = testSuite.definitionPath.map(path => testSuiteRootFolder.resolve(path))
		var retrievedResource = resolveTestSuiteResourceWithOptionalIdentifierPrefix(testSuite.identifier, testSuiteRootFolder, testSuiteDefinitionFile, resourcePath)
		if (retrievedResource.isEmpty) {
			// Backwards compatibility: Lookup directly under the test-suites folder
			retrievedResource = resolveTestSuiteResourceWithOptionalIdentifierPrefix(testSuite.identifier, getTestSuitesRootFolder().toPath, None, resourcePath)
		}
		retrievedResource
	}

	/**
	 * Read the documentation of an entity as defined in a TDL: inline text (that may be a reference to a translation bundle
	 * text) or an import (that may be marked as localised).
	 *
	 * @param field The name of the field of the entity that the documentation is for (for its translations).
	 * @param builder The builder to record the translations of the documentation to.
	 * @return The (sanitised) documentation in the default language.
	 */
	private def getDocumentation(testSuiteId: String, documentation: Documentation, archiveRoot: Path, specification: Option[Long], domain: Long, testSuitePath: Path, field: String, builder: TdlTextBuilder): Future[Option[String]] = {
		for {
			documentationText <- {
				if (documentation != null) {
					if (documentation.getValue != null && !documentation.getValue.isBlank) {
						Future.successful {
							Some(builder.resolve(field, documentation.getValue.trim))
						}
					} else if (documentation.getImport != null) {
						for {
							documentationPath <- resolveTestSuiteResourceFile(testSuiteId, Option(documentation.getFrom), documentation.getImport, archiveRoot, specification, domain, testSuitePath)
							documentationText <- Future.successful {
								if (documentationPath.isEmpty) {
									logger.warn("Documentation import resource ["+documentation.getImport+"] was not found.")
									None
								} else {
									var encoding = Charset.defaultCharset()
									if (documentation.getEncoding != null && !documentation.getEncoding.isBlank) {
										encoding = Charset.forName(documentation.getEncoding)
									}
									if (documentation.isLocalised) {
										Some(readLocalisedDocumentation(documentationPath.get, encoding, field, builder))
									} else {
										Some(new String(Files.readAllBytes(documentationPath.get), encoding))
									}
								}
							}
						} yield documentationText
					} else {
						Future.successful(None)
					}
				} else {
					Future.successful(None)
				}
			}
			documentationText <- {
				Future.successful {
					documentationText.map(HtmlUtil.sanitizeEditorContent)
				}
			}
		} yield documentationText
	}

	/**
	 * Find the file of a resource of a test suite: in the archive being deployed or, if another test suite is referenced,
	 * in that test suite as already deployed in the domain.
	 */
	private def resolveTestSuiteResourceFile(testSuiteId: String, from: Option[String], resourcePath: String, archiveRoot: Path, specification: Option[Long], domain: Long, testSuitePath: Path): Future[Option[Path]] = {
		val resolvedPath = if (from.forall(x => StringUtils.isBlank(x) || x.equals(testSuiteId))) {
			// Look up from current test suite.
			Future.successful {
				resolveTestSuiteResourceWithOptionalIdentifierPrefix(testSuiteId, archiveRoot, Some(testSuitePath), resourcePath)
			}
		} else {
			// Look up from another test suite in the domain.
			findTestSuiteByIdentifier(from.get, domain, specification).map { testSuite =>
				testSuite.flatMap(ts => lookupTestSuiteResource(domain, ts, resourcePath))
			}
		}
		resolvedPath.map(_.filter(path => Files.isRegularFile(path)))
	}

	/**
	 * The names of the files next to a file (in its folder).
	 */
	private def listSiblingNames(path: Path): Set[String] = {
		Using.resource(Files.list(path.getParent)) { paths =>
			paths.toScala(List).map(_.getFileName.toString).toSet
		}
	}

	/**
	 * Read the documentation of a localised import: the text in the default language is that of the most specific variant
	 * of the file (e.g. "doc_fr.html" for "doc.html"), otherwise the base file. The texts of the other variants are
	 * recorded as translations of the field (as long as they are different).
	 */
	private def readLocalisedDocumentation(basePath: Path, encoding: Charset, field: String, builder: TdlTextBuilder): String = {
		val defaultLanguage = Configurations.LANGUAGE_SETTINGS.defaultLanguage
		val fileName = basePath.getFileName.toString
		val siblingNames = listSiblingNames(basePath)
		def read(name: String): String = new String(Files.readAllBytes(basePath.resolveSibling(name)), encoding)
		val baseText = read(TranslationBundles.localisedPaths(fileName, defaultLanguage).asScala.find(name => siblingNames.contains(name)).getOrElse(fileName))
		val translations = TranslationBundles.languages(fileName, siblingNames.asJava).asScala
			.filter(language => language != defaultLanguage && TranslationValidator.isValidLanguage(language))
			.flatMap { language =>
				val text = read(TranslationBundles.variantPath(fileName, language))
				if (text != baseText && text.trim.nonEmpty) Some(language -> text) else None
			}.toMap
		builder.addManaged(field, translations)
		baseText
	}

	/**
	 * Read the texts of a translation bundle file: the base file and its language variants.
	 */
	private def readBundleLayer(path: Path): BundleTexts = {
		val fileName = path.getFileName.toString
		val siblingNames = listSiblingNames(path)
		def read(name: String): Map[String, String] = TranslationBundles.parse(Files.readAllBytes(path.resolveSibling(name))).asScala.toMap
		BundleTexts(
			read(fileName),
			TranslationBundles.languages(fileName, siblingNames.asJava).asScala.map(language => language -> read(TranslationBundles.variantPath(fileName, language))).toMap
		)
	}

	/**
	 * Load the translation bundles declared by a test suite or test case.
	 *
	 * @param translations The declarations of the TDL (may be null).
	 * @param parent The bundles of the outer level (the test suite for a test case).
	 */
	private def loadBundles(translations: com.gitb.tdl.Translations, parent: Option[TdlBundles], testSuiteId: String, archiveRoot: Path, specification: Option[Long], domain: Long, testSuitePath: Path): Future[TdlBundles] = {
		if (translations == null || translations.getBundle.isEmpty) {
			Future.successful(TdlBundles(Map.empty, parent))
		} else {
			Future.sequence {
				translations.getBundle.asScala.toList.map { bundle =>
					val bundlePath = bundle.getValue.trim
					resolveTestSuiteResourceFile(testSuiteId, Option(bundle.getFrom), bundlePath, archiveRoot, specification, domain, testSuitePath).map { path =>
						if (path.isEmpty) {
							logger.warn("Translation bundle [{}] was not found.", bundlePath)
							None
						} else {
							try {
								Some(bundle.getName -> readBundleLayer(path.get))
							} catch {
								case e: java.io.IOException =>
									logger.warn("Translation bundle [{}] could not be read: {}", bundlePath, e.getMessage)
									None
							}
						}
					}
				}
			}.map { layers =>
				TdlBundles(layers.flatten.groupMap(_._1)(_._2), parent)
			}
		}
	}

	/**
	 * Load the translation bundles of the test cases (by test case identifier), which extend those of the test suite.
	 */
	private def loadTestCaseBundles(tdlTestCases: List[com.gitb.tdl.TestCase], suiteBundles: TdlBundles, tdlTestSuiteInfo: TdlTestSuiteInfo, zipRoot: Path, specification: Option[Long], domain: Long): Future[Map[String, TdlBundles]] = {
		Future.sequence {
			tdlTestCases.map { tdlTestCase =>
				loadBundles(tdlTestCase.getTranslations, Some(suiteBundles), tdlTestSuiteInfo.testSuite.getId, zipRoot, specification, domain, tdlTestSuiteInfo.archivePath).map { bundles =>
					tdlTestCase.getId -> bundles
				}
			}
		}.map(_.toMap)
	}

	def getTestSuiteFromZip(domain: Long, specification: Option[Long], file: File): Future[Option[TestSuite]] = {
		getTestSuiteFromZip(domain, specification, file, completeParse = true)
	}

	private def toActorList(actors: com.gitb.core.Actors): List[com.gitb.core.Actor] = {
		val results = new ListBuffer[com.gitb.core.Actor]()
		if (actors != null) {
			actors.getActor.forEach { actor =>
				results += actor
			}
		}
		results.toList
	}

	/**
	 * The actors of a test suite as defined in its TDL.
	 *
	 * @param collector Resolves the texts that are references to translation bundles, recording their translations (by default nothing is resolved).
	 */
	def testSuiteActorInfo(tdlTestSuite: com.gitb.tdl.TestSuite, collector: TdlTextCollector = TdlTextCollector.disabled(Configurations.LANGUAGE_SETTINGS.defaultLanguage)): List[models.Actor] = {
		val tdlActors = toActorList(tdlTestSuite.getActors)
		val actors = tdlActors.map { tdlActor =>
			val endpoints = tdlActor.getEndpoint.asScala.map { tdlEndpoint => // construct actor endpoints
				val parameters = tdlEndpoint.getConfig.asScala.map { tdlParameter =>
					var dependsOn = Option(tdlParameter.getDependsOn)
					var dependsOnValue = Option(tdlParameter.getDependsOnValue)
					if (dependsOn.isDefined && dependsOn.get.trim.equals("")) {
						dependsOn = None
					}
					if (dependsOn.isEmpty || (dependsOnValue.isDefined && dependsOnValue.get.trim.equals(""))) {
						dependsOnValue = None
					}
					val allowedValues = getAllowedValuesStr(tdlParameter)
					var labelToUse = tdlParameter.getLabel
					if (labelToUse == null) {
						labelToUse = tdlParameter.getName
					}
					var parameterDisplayOrder: Short = 0
					if (tdlParameter.getDisplayOrder != null) {
						parameterDisplayOrder = tdlParameter.getDisplayOrder
					}
					val parameterTexts = collector.parameter(tdlActor.getId, tdlEndpoint.getName, tdlParameter.getName)
					models.Parameters(0L, parameterTexts.resolve(DataTranslationManager.FieldName, labelToUse), tdlParameter.getName, Option(parameterTexts.resolve(DataTranslationManager.FieldDescription, tdlParameter.getDesc)), tdlParameter.getUse.value(), tdlParameter.getKind.value(), tdlParameter.isAdminOnly, tdlParameter.isNotForTests, tdlParameter.isHidden, allowedValues, parameterDisplayOrder, dependsOn, dependsOnValue, Option(tdlParameter.getDefaultValue), 0L)
				}.toList
				new models.Endpoint(models.Endpoints(0L, tdlEndpoint.getName, Option(tdlEndpoint.getDesc), 0L), parameters)
			}.toList
			var displayOrder: Option[Short] = None
			if (tdlActor.getDisplayOrder != null) {
				displayOrder = Some(tdlActor.getDisplayOrder)
			}
			val actorTexts = collector.actor(tdlActor.getId)
			new models.Actor(0L, tdlActor.getId, actorTexts.resolve(DataTranslationManager.FieldName, tdlActor.getName), Option(actorTexts.resolve(DataTranslationManager.FieldDescription, tdlActor.getDesc)), Option(tdlActor.getReportMetadata), Option(tdlActor.isDefault), tdlActor.isHidden, displayOrder, None, Some(endpoints), None, None, false, false)
		}
		actors
	}

	private def resolveActorEndpointDocumentation(tdlTestSuite: com.gitb.tdl.TestSuite, actors: List[models.Actor], archiveRoot: Path, specification: Option[Long], domain: Long, testSuitePath: Path, collector: TdlTextCollector): Future[List[models.Actor]] = {
		val tdlActorsById = toActorList(tdlTestSuite.getActors).map(a => a.getId -> a).toMap
		Future.sequence {
			actors.map { actor =>
				tdlActorsById.get(actor.actorId).flatMap(a => Option(a.getEndpointDocumentation)) match {
					case Some(endpointDocumentation) =>
						getDocumentation(tdlTestSuite.getId, endpointDocumentation, archiveRoot, specification, domain, testSuitePath, DataTranslationManager.FieldPropertyDocumentation, collector.actor(actor.actorId)).map { resolved =>
							actor.propertyDocumentation = resolved
							actor
						}
					case None => Future.successful(actor)
				}
			}
		}
	}

	/**
	 * The actors of an already deployed test suite as defined in its TDL, processed as when it was uploaded (texts that
	 * are references to translation bundles are resolved, and endpoint documentation is read).
	 *
	 * @return The actors and the texts of the TDL that are managed by it.
	 */
	def getDeployedTestSuiteActors(domain: Long, testSuiteFolder: String, testSuiteDefinitionPath: String): Future[(List[models.Actor], TestSuiteTdlTexts)] = {
		val rootPath = getTestSuitePath(domain, testSuiteFolder).toPath
		val definitionPath = getTestSuiteDefinitionFile(domain, testSuiteFolder, testSuiteDefinitionPath).toPath
		val tdlTestSuite = getTestSuite(definitionPath.toFile)
		for {
			suiteBundles <- loadBundles(tdlTestSuite.getTranslations, None, tdlTestSuite.getId, rootPath, None, domain, definitionPath)
			collector = new TdlTextCollector(suiteBundles, Configurations.LANGUAGE_SETTINGS.defaultLanguage)
			actors <- resolveActorEndpointDocumentation(tdlTestSuite, testSuiteActorInfo(tdlTestSuite, collector), rootPath, None, domain, definitionPath, collector)
		} yield (actors, collector.build())
	}

	def getTestSuiteFromZip(domainId :Long, specificationId: Option[Long], file: File, completeParse: Boolean): Future[Option[TestSuite]] = {
		if (file.exists()) {
			val zip = FileSystems.newFileSystem(file.toPath)
			val zipRoot = zip.getPath("/")
			val parseTask = for {
				tdlTestSuiteInfo <- {
					Future.successful {
							Using.resource(Files.walk(zipRoot)) { paths =>
								paths
									.toScala(Iterator)
									.find(isTestSuitePath)
									.map(path => TdlTestSuiteInfo(getTestSuite(path), path))
							}
					}
				}
				suiteBundles <- tdlTestSuiteInfo.map(info => loadBundles(info.testSuite.getTranslations, None, info.testSuite.getId, zipRoot, specificationId, domainId, info.archivePath)).getOrElse(Future.successful(TdlBundles.empty))
					collector = new TdlTextCollector(suiteBundles, Configurations.LANGUAGE_SETTINGS.defaultLanguage)
					testSuiteCase <- {
					if (tdlTestSuiteInfo.isDefined) {
						parseTestSuite(tdlTestSuiteInfo.get, completeParse, zipRoot, specificationId, domainId, collector).map(Some(_))
					} else {
						Future.successful(None)
					}
				}
				testCaseInfo <- {
					if (tdlTestSuiteInfo.isDefined && testSuiteCase.isDefined && completeParse) {
						val tdlTestCases = Using.resource(Files.walk(zipRoot)) { paths =>
							paths
								.toScala(Iterator)
								.filter(isTestCasePath)
								.map(getTestCase)
								.toList
						}
						val tdlTestCaseEntries = tdlTestSuiteInfo.get.testSuite.getTestcase.asScala.toList
						// Map groups to test case indexes
						val groupMap = parseTestCaseGroupInfo(tdlTestSuiteInfo.get.testSuite, tdlTestCaseEntries, collector)
						// Read test cases and order them considering their groups
						loadTestCaseBundles(tdlTestCases, suiteBundles, tdlTestSuiteInfo.get, zipRoot, specificationId, domainId).flatMap { testCaseBundles =>
							val testCases = parseTestCases(tdlTestCases, tdlTestCaseEntries, groupMap, tdlTestSuiteInfo.get.testSuite.getTranslations != null, collector, testCaseBundles)
							/*
							 * Process test cases
							 */
							for {
								testCasesWithDocumentation <- addDocumentationToTestCases(tdlTestSuiteInfo.get, testCases, zipRoot, specificationId, domainId, collector, testCaseBundles)
								testCaseInfoToReturn <- Future.successful {
									val testCaseGroups = if (groupMap.nonEmpty) {
										Some(groupMap.filter(_._2.testCaseEntryIndexes.nonEmpty).map { entry =>
											entry._2.group
										}.toList)
									} else {
										None
									}
									val testCaseUpdateApproachTemp = new mutable.HashMap[String, Update]()
									testCasesWithDocumentation.foreach { info =>
										if (info.updateApproach.isDefined) {
											testCaseUpdateApproachTemp += (info.testCase.identifier -> info.updateApproach.get)
										}
									}
									TestCaseInfo(Some(testCasesWithDocumentation.map(_.testCase)), testCaseGroups, Some(testCaseUpdateApproachTemp.toMap))
								}
							} yield testCaseInfoToReturn
						}
					} else {
						Future.successful(TestCaseInfo(None, None, None))
					}
				}
				testSuite <- {
					if (testSuiteCase.isDefined && tdlTestSuiteInfo.isDefined) {
						for {
							actorsWithDocumentation <- resolveActorEndpointDocumentation(
								tdlTestSuiteInfo.get.testSuite, testSuiteActorInfo(tdlTestSuiteInfo.get.testSuite, collector),
								zipRoot, specificationId, domainId, tdlTestSuiteInfo.get.archivePath, collector
							)
							testSuite <- Future.successful {
								val testSuite = new TestSuite(
									testSuiteCase.get,
									Some(actorsWithDocumentation),
									testCaseInfo.testCases,
									testCaseInfo.testCaseGroups
								)
								testSuite.updateApproach = Option(tdlTestSuiteInfo.get.testSuite.getMetadata.getUpdate)
								testSuite.testCaseUpdateApproach = testCaseInfo.testCaseUpdateApproach
								testSuite.tdlTexts = Some(collector.build())
								Some(testSuite)
							}
						} yield testSuite
					} else {
						Future.successful(None)
					}
				}
			} yield testSuite
			parseTask.andThen { _ =>
				if (zip != null) {
					zip.close()
				}
			}
		} else {
			Future.successful(None)
		}
	}

	private def parseTestSuite(tdlTestSuiteInfo: TdlTestSuiteInfo, completeParse: Boolean, zipRoot: Path, specification: Option[Long], domain: Long, collector: TdlTextCollector): Future[TestSuites] = {
		val tdlTestSuite = tdlTestSuiteInfo.testSuite
		val identifier: String = tdlTestSuite.getId
		val order: Short = Option(tdlTestSuite.getOrder).map(_.toShort).getOrElse(0)
		val name: String = collector.suite.resolve(DataTranslationManager.FieldName, tdlTestSuite.getMetadata.getName)
		val version: String = tdlTestSuite.getMetadata.getVersion
		val authors: String = tdlTestSuite.getMetadata.getAuthors
		val originalDate: String = tdlTestSuite.getMetadata.getPublished
		val modificationDate: String = tdlTestSuite.getMetadata.getLastModified
		val description: String = collector.suite.resolve(DataTranslationManager.FieldDescription, tdlTestSuite.getMetadata.getDescription)
		val tdlTestCaseEntries = tdlTestSuite.getTestcase.asScala
		val folderName = generateTestSuiteFileName()
		val specificationInfo = Option(tdlTestSuite.getMetadata.getSpecification)
		for {
			testSuiteDocumentation <- {
				if (completeParse && tdlTestSuite.getMetadata.getDocumentation != null) {
					getDocumentation(tdlTestSuite.getId, tdlTestSuite.getMetadata.getDocumentation, zipRoot, specification, domain, tdlTestSuiteInfo.archivePath, DataTranslationManager.FieldDocumentation, collector.suite)
				}	else {
					Future.successful(None)
				}
			}
			testSuite <- {
				Future.successful {
					TestSuites(0L, name, name, Option(version).getOrElse(""), order, Option(authors), Option(originalDate), Option(modificationDate), Option(description), None,
						folderName, testSuiteDocumentation.isDefined, testSuiteDocumentation, identifier, tdlTestCaseEntries.isEmpty, shared = false, domain, None,
						specificationInfo.flatMap(x => Option(x.getReference)),
						specificationInfo.flatMap(x => Option(collector.suite.resolve(DataTranslationManager.FieldSpecDescription, x.getDescription))),
						specificationInfo.flatMap(x => Option(x.getLink))
					)
				}
			}
		} yield testSuite
	}

	private def addDocumentationToTestCases(tdlTestSuiteInfo: TdlTestSuiteInfo, testCases: List[ParsedTestCase], zipRoot: Path, specification: Option[Long], domain: Long, collector: TdlTextCollector, testCaseBundles: Map[String, TdlBundles]): Future[List[ParsedTestCase]] = {
		val result = Future.sequence {
			testCases.map { testCaseInfo =>
				for {
					documentation <- {
						if (testCaseInfo.definition.getMetadata.getDocumentation != null) {
							getDocumentation(tdlTestSuiteInfo.testSuite.getId, testCaseInfo.definition.getMetadata.getDocumentation, zipRoot, specification, domain, tdlTestSuiteInfo.archivePath, DataTranslationManager.FieldDocumentation, collector.testCase(testCaseInfo.testCase.identifier, testCaseBundles.getOrElse(testCaseInfo.testCase.identifier, TdlBundles(Map.empty, Some(collector.suiteBundles)))))
						} else {
							Future.successful(None)
						}
					}
					testCase <- Future.successful {
              testCaseInfo.copy(
                testCase = testCaseInfo.testCase.copy(hasDocumentation = documentation.isDefined, documentation = documentation)
              )
            }
				} yield testCase
			}
		}
		result
	}

	private def parseTestCaseGroupInfo(tdlTestSuite: com.gitb.tdl.TestSuite, tdlTestCaseEntries: Iterable[TestCaseEntry], collector: TdlTextCollector): Map[String, TestCaseGroupWithIndexes] = {
		val groupMap = new mutable.HashMap[String, TestCaseGroupWithIndexes]() // Group identifier to group data and list of test case indexes.
		if (tdlTestSuite.getGroups != null && !tdlTestSuite.getGroups.getGroup.isEmpty) {
			val definedGroups = new mutable.HashMap[String, TestCaseGroup]()
			var counter = 0
			tdlTestSuite.getGroups.getGroup.forEach { tdlGroup =>
				definedGroups += (tdlGroup.getId -> TestCaseGroup(counter, tdlGroup.getId, Option(collector.group(tdlGroup.getId).resolve(DataTranslationManager.FieldName, tdlGroup.getName)), Option(collector.group(tdlGroup.getId).resolve(DataTranslationManager.FieldDescription, tdlGroup.getDesc)), 0L))
				counter += 1
			}
			counter = 0
			tdlTestCaseEntries.foreach { testCase =>
				if (testCase.getGroup != null && !testCase.getGroup.isBlank && definedGroups.contains(testCase.getGroup)) {
					val indexes = if (!groupMap.contains(testCase.getGroup)) {
						val newGroup = TestCaseGroupWithIndexes(definedGroups(testCase.getGroup), new ListBuffer[Int])
						groupMap += testCase.getGroup -> newGroup
						newGroup.testCaseEntryIndexes
					} else {
						groupMap(testCase.getGroup).testCaseEntryIndexes
					}
					indexes += counter
				}
				counter += 1
			}
		}
		groupMap.toMap
	}

	private def parseTestCases(tdlTestCases: List[com.gitb.tdl.TestCase], tdlTestCaseEntries: List[TestCaseEntry], groupMap: Map[String, TestCaseGroupWithIndexes], suiteTranslations: Boolean, collector: TdlTextCollector, testCaseBundles: Map[String, TdlBundles]): List[ParsedTestCase] = {
		val orderedTestCaseEntries = new util.LinkedList[TestCaseEntry]()
		val processedTestCaseEntries = new mutable.HashSet[String]()
		tdlTestCaseEntries.foreach { entry =>
			if (!processedTestCaseEntries.contains(entry.getId)) {
				if (entry.getGroup != null && !entry.getGroup.isBlank) {
					if (groupMap.contains(entry.getGroup)) {
						var processed = false
						groupMap(entry.getGroup).testCaseEntryIndexes.foreach { testCaseIndex =>
							if (testCaseIndex < tdlTestCaseEntries.length) {
								val testCaseAtIndex = tdlTestCaseEntries(testCaseIndex)
								if (!processedTestCaseEntries.contains(testCaseAtIndex.getId)) {
									processed = true
									orderedTestCaseEntries.addLast(testCaseAtIndex)
									processedTestCaseEntries.add(testCaseAtIndex.getId)
								}
							}
						}
						if (!processed) {
							// We should normally never reach this case
							orderedTestCaseEntries.addLast(entry)
							processedTestCaseEntries.add(entry.getId)
						}
					} else {
						// We should normally never reach this case
						orderedTestCaseEntries.addLast(entry)
						processedTestCaseEntries.add(entry.getId)
					}
				} else {
					orderedTestCaseEntries.addLast(entry)
					processedTestCaseEntries.add(entry.getId)
				}
			}
		}
		var testCaseCounter = 0
		orderedTestCaseEntries.stream().map { entry =>
			testCaseCounter += 1
			val tdlTestCase = tdlTestCases.find(_.getId == entry.getId).get
			val actorString = new StringBuilder
			tdlTestCase.getActors.getActor.asScala.foreach(role => {
				actorString.append(role.getId)
				if (role.getRole == TestRoleEnumeration.SUT) {
					actorString.append("[SUT]")
				}
				actorString.append(',')
			})
			actorString.deleteCharAt(actorString.length - 1)
			val testCaseType = Option(tdlTestCase.getMetadata.getType).getOrElse(TestCaseType.CONFORMANCE)
			val testCaseSpecificationInfo = Option(tdlTestCase.getMetadata.getSpecification)
				val testCaseTexts = collector.testCase(tdlTestCase.getId, testCaseBundles.getOrElse(tdlTestCase.getId, TdlBundles(Map.empty, Some(collector.suiteBundles))))
				val testCaseName = testCaseTexts.resolve(DataTranslationManager.FieldName, tdlTestCase.getMetadata.getName)
			ParsedTestCase(
				TestCases(
					0L, testCaseName, testCaseName, Option(tdlTestCase.getMetadata.getVersion).getOrElse(""),
					Option(tdlTestCase.getMetadata.getAuthors), Option(tdlTestCase.getMetadata.getPublished),
					Option(tdlTestCase.getMetadata.getLastModified), Option(testCaseTexts.resolve(DataTranslationManager.FieldDescription, tdlTestCase.getMetadata.getDescription)),
					None, testCaseType.ordinal().toShort, null, Some(actorString.toString()), None,
					testCaseCounter.toShort, hasDocumentation = false, None, tdlTestCase.getId, isOptional = tdlTestCase.isOptional, isDisabled = tdlTestCase.isDisabled, getTagsStr(tdlTestCase, testCaseTexts),
					testCaseSpecificationInfo.flatMap(x => Option(x.getReference)),
					testCaseSpecificationInfo.flatMap(x => Option(testCaseTexts.resolve(DataTranslationManager.FieldSpecDescription, x.getDescription))),
					testCaseSpecificationInfo.flatMap(x => Option(x.getLink)),
					Option(entry.getGroup).filter(groupMap.get(_).exists(_.testCaseEntryIndexes.nonEmpty)).map(groupMap(_).group.id),
					suiteTranslations
				),
				Option(tdlTestCase.getMetadata.getUpdate),
				tdlTestCase
			)
		}.toList.asScala.toList
	}

	private def getTagsStr(testCase: com.gitb.tdl.TestCase, builder: TdlTextBuilder): Option[String] = {
		var result: Option[String] = None
		if (testCase != null && testCase.getMetadata != null && testCase.getMetadata.getTags != null && !testCase.getMetadata.getTags.getTag.isEmpty) {
			val tags = ListBuffer[TestCaseTag]()
			testCase.getMetadata.getTags.getTag.forEach { tdlTag =>
				// A tag is identified by its name (in the default language), under which its translations are recorded.
				val tagName = builder.resolve((resolvedName: String) => TagTranslations.NameEditPrefix + resolvedName, tdlTag.getName)
				val tagDescription = Option(tdlTag.getValue).map(value => builder.resolve(TagTranslations.DescriptionEditPrefix + tagName, value))
				tags += TestCaseTag(tagName, tagDescription, Option(tdlTag.getForeground), Option(tdlTag.getBackground))
			}
			result = Some(JsonUtil.jsTags(tags).toString)
		}
		result
	}

	private def getAllowedValuesStr(parameter: EndpointParameter): Option[String] = {
		var result: Option[String] = None
		if (parameter != null && parameter.getAllowedValues != null) {
			val values = StringUtils.split(parameter.getAllowedValues, ',').map(s => s.trim)
			var labels: Array[String] = null
			if (parameter.getAllowedValueLabels == null || parameter.getAllowedValueLabels.isBlank) {
				labels = values
			} else {
				labels = StringUtils.split(parameter.getAllowedValueLabels, ',').map(s => s.trim)
			}
			if (values.length == labels.length) {
				var counter = 0
				val pairs = ListBuffer[ValueWithLabel]()
				values.foreach { value =>
					pairs += new ValueWithLabel(value, labels(counter))
					counter += 1
				}
				val writer = new StringWriter()
				try {
					objectMapper.writeValue(writer, pairs.toArray)
					result = Some(writer.toString)
				} catch {
					case e: Exception =>
						logger.warn("Failed to generate allowed values as JSON", e)
						result = None
				}
			}
		}
		result
	}

	private def getTestSuite(path: Path): com.gitb.tdl.TestSuite = {
		Using.resource(Files.newInputStream(path)) { stream =>
			XMLUtils.unmarshal(classOf[com.gitb.tdl.TestSuite], new StreamSource(stream))
		}
	}

	def getTestSuiteDefinitionFile(domainId: Long, testSuiteFolder: String, testSuiteDefinitionPath: String): File = {
		Path.of(getTestSuitePath(domainId, testSuiteFolder).toPath.toString, testSuiteDefinitionPath).toFile
	}

	def getTestSuite(definitionFile: File): com.gitb.tdl.TestSuite = {
		var testSuite: com.gitb.tdl.TestSuite = null
		Using.resource(Files.newInputStream(definitionFile.toPath)) { stream =>
			testSuite = XMLUtils.unmarshal(classOf[com.gitb.tdl.TestSuite], new StreamSource(stream))
		}
		testSuite
	}

	private def getTestCase(path: Path): com.gitb.tdl.TestCase = {
		Using.resource(Files.newInputStream(path)) { stream =>
			XMLUtils.unmarshal(classOf[com.gitb.tdl.TestCase], new StreamSource(stream))
		}
	}

	private def isTestSuitePath(path: Path): Boolean = {
		testXMLElementTagInPath(path, TEST_SUITE_ELEMENT_LABEL)
	}

	private def isTestCasePath(path: Path): Boolean = {
		testXMLElementTagInPath(path, TEST_CASE_ELEMENT_LABEL)
	}

	private def testXMLElementTagInPath(path: Path, tag: String): Boolean = {
		val pathName = path.getFileName
		if (Files.isRegularFile(path) && pathName != null && pathName.toString.toLowerCase.endsWith(".xml")) {
			try {
				Using.resource(Files.newInputStream(path)) { stream =>
					val xml = XML.load(stream)
					xml.label == tag
				}
			} catch {
				case _: Exception => false
			}
		} else {
			false
		}
	}

	def deleteDomainTestSuiteFolder(domainId: Long): Unit = {
		val targetFolder = getDomainTestSuitesPath(domainId)
		FileUtils.deleteDirectory(targetFolder)
	}

	def undeployTestSuite(domainId: Long, testSuiteName: String): Unit = {
		var testSuiteRootFolder = getDomainTestSuitesPath(domainId).toPath.resolve(testSuiteName)
		if (Files.notExists(testSuiteRootFolder)) {
			// Backwards compatibility: Lookup directly under the test-suites folder
			testSuiteRootFolder = getTestSuitesRootFolder().toPath.resolve(testSuiteName)
		}
		FileUtils.deleteDirectory(testSuiteRootFolder.toFile)
	}

	def findTestSuiteByIdentifier(identifier: String, domain: Long, specificationToPrioritise: Option[Long]): Future[Option[TestSuites]] = {
		DB.run(
			for {
				testSuites <- PersistenceSchema.testSuites
					.filter(_.identifier === identifier)
					.filter(_.domain === domain)
					.result
				priorityTestSuiteId <- {
					if (testSuites.size > 1 && specificationToPrioritise.nonEmpty) {
						PersistenceSchema.specificationHasTestSuites
							.filter(_.testSuiteId inSet testSuites.map(_.id))
							.filter(_.specId === specificationToPrioritise.get)
							.map(x => x.testSuiteId)
							.result
							.headOption
					} else {
						DBIO.successful(None)
					}
				}
				testSuite <- {
					if (testSuites.nonEmpty) {
						var priorityTestSuite: Option[TestSuites] = None
						if (priorityTestSuiteId.isDefined) {
							priorityTestSuite = testSuites.find { ts =>
								ts.id == priorityTestSuiteId.get
							}
						}
						if (priorityTestSuite.isDefined) {
							DBIO.successful(priorityTestSuite)
						} else {
							DBIO.successful(Some(testSuites.head))
						}
					} else {
						DBIO.successful(None)
					}
				}
			} yield testSuite
		)
	}

	def getPathForTestSessionData(folderInfo: SessionFolderInfo, tempData: Boolean): Path = {
		getPathForTestSessionData(folderInfo.path, tempData)
	}

	def getPathForTestSessionData(sessionFolder: Path, tempData: Boolean): Path = {
		if (tempData) {
			Path.of(sessionFolder.toString, "data_temp")
		} else {
			Path.of(sessionFolder.toString, "data")
		}
	}

	def getPathForTestSessionWrapper(sessionId: String, isExpected: Boolean): Future[SessionFolderInfo] = {
		getPathForTestSession(sessionId, isExpected)
	}

	def getPathForTestSession(sessionId: String, isExpected: Boolean): Future[SessionFolderInfo] = {
		DB.run(PersistenceSchema.testResults.filter(_.testSessionId === sessionId).result.headOption).map { testResult =>
			var startTime: Option[Timestamp] = None
			if (testResult.isDefined) {
				startTime = Some(testResult.get.startTime)
			}
			getPathForTestSessionObj(sessionId, startTime, isExpected)
		}
	}

	def getPathForTestSessionObj(sessionId: String, sessionStartTime: Option[Timestamp], isExpected: Boolean): SessionFolderInfo = {
		var startTime: LocalDateTime = null
		if (sessionStartTime.isDefined) {
			// Interpreted in the application's configured/default timezone (see Configurations.TIME_ZONE) so that the
			// resulting folder bucketing matches what is displayed to users.
			startTime = sessionStartTime.get.toInstant.atZone(Configurations.TIME_ZONE).toLocalDateTime
		} else {
			// We have no DB entry only in the case of preliminary steps.
			startTime = LocalDateTime.now(Configurations.TIME_ZONE)
		}
		val statusUpdateFolderPath = getStatusUpdatesFolder().getAbsolutePath
		val path = Paths.get(
			statusUpdateFolderPath,
			String.valueOf(startTime.getYear),
			String.valueOf(startTime.getMonthValue),
			String.valueOf(startTime.getDayOfMonth),
			sessionId
		)
		if (isExpected && !Files.exists(path)) {
			// For backwards compatibility. Lookup session folder directly under status-updates folder
			val otherPath = Paths.get(statusUpdateFolderPath, sessionId)
			if (Files.exists(otherPath)) {
				SessionFolderInfo(otherPath, archived = false)
			} else {
				// Test sessions may be archived if old. Check to see if we have such an archive.
				val archivePath = Paths.get(
					statusUpdateFolderPath,
					String.valueOf(startTime.getYear),
					String.valueOf(startTime.getMonthValue)+".zip"
				)
				if (Files.exists(archivePath)) {
					// Unzip session folder from ZIP archive into temp folder.
					val zipFs = FileSystems.newFileSystem(archivePath)
					val pathInArchive = zipFs.getPath("/", String.valueOf(startTime.getDayOfMonth), sessionId)
					val targetPath = Path.of(getTempArchivedSessionWorkspaceFolder().getAbsolutePath, sessionId+"_"+System.currentTimeMillis().toString)
					if (Files.exists(pathInArchive)) {
						Files.walkFileTree(pathInArchive, new SimpleFileVisitor[Path]() {
							override def visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult = {
								// Conserve hierarchy.
								val relativePathInZip = pathInArchive.relativize(file)
								val extractPath = targetPath.resolve(relativePathInZip.toString)
								Files.createDirectories(extractPath.getParent)
								// Extract file.
								Files.copy(file, extractPath)
								FileVisitResult.CONTINUE
							}
						})
						SessionFolderInfo(targetPath, archived = true)
					} else {
						// This is for test sessions that have no report.
						SessionFolderInfo(path, archived = false)
					}
				} else {
					// This is for test sessions that have no report.
					SessionFolderInfo(path, archived = false)
				}
			}
		} else {
			SessionFolderInfo(path, archived = false)
		}
	}

	def decoupleLargeData(item: AnyContent, sessionFolder: Path, isTempData: Boolean): Unit = {
		if (item != null) {
			// We check first the length of the string as for large content this will already be over the threshold.
			if (item.getValue != null && (item.getValue.length > Configurations.TEST_SESSION_EMBEDDED_REPORT_DATA_THRESHOLD || item.getValue.getBytes.length > Configurations.TEST_SESSION_EMBEDDED_REPORT_DATA_THRESHOLD)) {
				if (item.getEmbeddingMethod == ValueEmbeddingEnumeration.BASE_64) {
					if (MimeUtil.isDataURL(item.getValue)) {
						writeValueToFile(item, isTempData, sessionFolder, file => { Files.write(file, Base64.decodeBase64(MimeUtil.getBase64FromDataURL(item.getValue))) })
					} else {
						writeValueToFile(item, isTempData, sessionFolder, file => { Files.write(file, Base64.decodeBase64(item.getValue)) })
					}
				} else {
					writeValueToFile(item, isTempData, sessionFolder, file => { Files.writeString(file, item.getValue) })
				}
			}
			// Check children.
			item.getItem.forEach { child =>
				decoupleLargeData(child, sessionFolder, isTempData)
			}
		}
	}

	private def writeValueToFile(item: AnyContent, isTempData: Boolean, sessionFolder: Path, writeFn: Path => Unit): Unit = {
		val dataFolder = getPathForTestSessionData(sessionFolder, isTempData)
		Files.createDirectories(dataFolder)
		val fileUuid = UUID.randomUUID().toString
		val dataFile = Path.of(dataFolder.toString, fileUuid)
		writeFn.apply(dataFile)
		item.setValue(s"___[[$fileUuid]]___")
	}

	def getReportTempFile(suffix: String): Path = {
		Paths.get(
			getTempReportFolder().getAbsolutePath,
			UUID.randomUUID().toString+suffix
		)
	}

}