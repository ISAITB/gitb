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

package managers

import com.gitb.core.{Metadata, SpecificationInfo, StepStatus, Tags}
import com.gitb.reports.dto._
import com.gitb.reports.{ReportGenerator, ReportSpecs, dto}
import com.gitb.tbs.TestStepStatus
import com.gitb.tpl.TestCase
import com.gitb.tr
import com.gitb.tr._
import com.gitb.utils.{XMLDateTimeUtils, XMLUtils}
import config.Configurations
import exceptions.{AutomationApiException, ErrorCodes, NotFoundException, ServiceCallException, UnauthorizedAccessException}
import managers.ReportManager.{ActorInfo, XmlReportInputs}
import managers.translations.Translations.FieldTranslations
import models.Enums.ConformanceStatementItemType.ConformanceStatementItemType
import models.Enums.OverviewLevelType.OverviewLevelType
import models.Enums.ReportType.ReportType
import models.Enums.{ConformanceStatementItemType, OverviewLevelType, ReportType, TestResultStatus}
import models.automation.TestSessionStatus
import models.statement._
import models.{TestCaseGroup, _}
import org.apache.commons.codec.binary.Base64
import org.apache.commons.io.{FileUtils, IOUtils}
import org.apache.commons.lang3.StringUtils
import org.slf4j.LoggerFactory
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import utils._
import utils.signature.{CreateSignature, SigUtils}

import java.io.{File, FileOutputStream, StringReader}
import java.math.BigInteger
import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.nio.charset.StandardCharsets
import java.nio.file.{Files, Path, StandardCopyOption}
import java.sql.Timestamp
import java.time.format.DateTimeFormatter
import java.util
import java.util.regex.Pattern
import java.util.stream.Collectors
import java.util.{Calendar, Date, UUID}
import javax.inject.{Inject, Singleton}
import javax.xml.datatype.XMLGregorianCalendar
import javax.xml.transform.stax.StAXSource
import javax.xml.transform.stream.{StreamResult, StreamSource}
import javax.xml.transform.{OutputKeys, TransformerConfigurationException, TransformerException}
import scala.collection.immutable.ListMap
import scala.collection.mutable
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.jdk.CollectionConverters.{IterableHasAsJava, ListHasAsScala}
import scala.jdk.FutureConverters._
import scala.util.Using

object ReportManager {

  private case class ActorInfo(testSuiteMap: Map[Long, Map[Long, (ConformanceTestSuite, Map[Long, (TestCaseGroup, Counters)])]], lastUpdateMap: Map[Long, Timestamp])

  private case class XmlReportInputs(deleteInputWhenDone: Boolean, input: Option[Path]) {

    def cleanup(): Unit = {
      if (deleteInputWhenDone && input.isDefined) {
        FileUtils.deleteQuietly(input.get.toFile)
      }
    }

  }

}

@Singleton
class ReportManager @Inject() (communityManager: CommunityManager,
                               apiHelper: AutomationApiHelper,
                               organizationManager: OrganizationManager,
                               systemManager: SystemManager,
                               domainParameterManager: DomainParameterManager,
                               reportHelper: ReportHelper,
                               testCaseReportProducer: TestCaseReportProducer,
                               testSuiteManager: TestSuiteManager,
                               testCaseManager: TestCaseManager,
                               specificationManager: SpecificationManager,
                               conformanceManager: ConformanceManager,
                               dbConfigProvider: DatabaseConfigProvider,
                               communityLabelManager: CommunityLabelManager,
                               repositoryUtils: RepositoryUtils,
                               testResultManager: TestResultManager,
                               testResultTextsManager: TestResultTextsManager,
                               dataTranslationManager: DataTranslationManager,
                               i18nManager: I18nManager)
                              (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  private val LOGGER = LoggerFactory.getLogger(classOf[ReportManager])

  private val PLACEHOLDER_DOMAIN_WITH_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderDomain+"\\{(\\d+)\\})")
  private val PLACEHOLDER_SPECIFICATION_GROUP_WITH_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderSpecificationGroup+"\\{(\\d+)\\})")
  private val PLACEHOLDER_SPECIFICATION_GROUP_OPTION_WITH_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderSpecificationGroupOption+"\\{(\\d+)\\})")
  private val PLACEHOLDER_SPECIFICATION_WITH_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderSpecification+"\\{(\\d+)\\})")
  private val PLACEHOLDER_ACTOR_WITH_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderActor+"\\{(\\d+)\\})")
  private val PLACEHOLDER_BADGE_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderBadge+"(?:\\{(\\d+)(?:\\|(\\d+))?\\})?)")
  private val PLACEHOLDER_BADGE_WITHOUT_INDEX_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderBadge+"(?:\\{(\\d+)\\})?)")
  private val PLACEHOLDER_BADGE_LIST_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderBadges+"\\{((?:horizontal)|(?:vertical))(?:\\|(\\d+))?\\})")
  private val PLACEHOLDER_LAST_UPDATE_DATE_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderLastUpdateDate+"\\{(.+)\\})")
  private val PLACEHOLDER_REPORT_DATE_REGEXP = Pattern.compile("(\\"+Constants.PlaceholderReportDate+"\\{(.+)\\})")
  private val BADGE_PREVIEW_URL_REGEXP = Pattern.compile("['\"](\\S*/?badgereportpreview/([A-Z]+)/(-?\\d+)/(-?\\d+)/(-?\\d+)(?:/(\\d+))?)['\"]")
  private val gitbTrObjectFactory = new com.gitb.tr.ObjectFactory
  private val gitbTplObjectFactory = new com.gitb.tpl.ObjectFactory
  private val gitbTbsObjectFactory = new com.gitb.tbs.ObjectFactory

  private def removeStepDocumentation(testCase: com.gitb.tpl.TestCase): Unit = {
    if (testCase.getSteps != null && testCase.getSteps.getSteps != null) {
      import scala.jdk.CollectionConverters._
      testCase.getSteps.getSteps.asScala.foreach { step =>
        step.setDocumentation(null)
      }
    }
  }

  /**
   * Completes the actors of a test case presentation that the test case itself does not name (or order) from the actors
   * of the specification, presented in the given language, and names the built-in engine and administrator roles when the
   * test case does not. This is done when a session is recorded so that the diagram of a session keeps showing the
   * names it was executed with, regardless of later changes of the language in use or of the actors' names.
   * The presentation is modified.
   */
  def completePresentationActorsAction(testCase: com.gitb.tpl.TestCase, specificationId: Long, language: String): DBIO[Unit] = {
    val roles = testCase.getActors
    if (roles == null) {
      DBIO.successful(())
    } else {
      import scala.jdk.CollectionConverters._
      val incompleteRoles = roles.getActor.asScala.exists(role => role.getName == null || role.getDisplayOrder == null)
      for {
        domainActors <- {
          if (incompleteRoles) {
            PersistenceSchema.actors
              .join(PersistenceSchema.specificationHasActors).on(_.id === _.actorId)
              .filter(_._2.specId === specificationId)
              .map(x => (x._1.id, x._1.actorId, x._1.name, x._1.displayOrder))
              .result
          } else {
            DBIO.successful(Seq.empty[(Long, String, String, Option[Short])])
          }
        }
        translatedTexts <- {
          if (domainActors.nonEmpty) {
            dataTranslationManager.actorTextsAction(domainActors.map(_._1), None, Some(language))
          } else {
            DBIO.successful(Map.empty[Long, DataTranslationManager.ActorTexts])
          }
        }
      } yield {
        roles.getActor.asScala.foreach { role =>
          domainActors.find(_._2 == role.getId).foreach { domainActor =>
            if (role.getName == null) {
              role.setName(translatedTexts.get(domainActor._1).flatMap(_.name).getOrElse(domainActor._3))
            }
            if (role.getDisplayOrder == null) {
              domainActor._4.foreach(order => role.setDisplayOrder(order))
            }
          }
        }
        if (roles.getEngineName == null) {
          roles.setEngineName(i18nManager.text(language, "diagram.actor.testEngine"))
        }
        if (roles.getAdminName == null) {
          roles.setAdminName(i18nManager.text(language, "diagram.actor.administrator"))
        }
      }
    }
  }

  /**
   * The same as completePresentationActorsAction, for a presentation that is not recorded.
   */
  def completePresentationActors(testCase: com.gitb.tpl.TestCase, specificationId: Long, language: String): Future[Unit] = {
    DB.run(completePresentationActorsAction(testCase, specificationId, language))
  }

  def createTestReport(sessionId: String, systemId: Long, testId: String, actorId: Long, testCasePresentation: com.gitb.tpl.TestCase, locale: String): Future[Unit] = {
    val initialStatus = TestResultType.UNDEFINED.value()
    val startTime = TimeUtil.getCurrentTimestamp()
    val testCaseId = testId.toLong
    DB.run(
      (for {
        // Load required data.
        system <- PersistenceSchema.systems.filter(_.id === systemId).map(x => (x.shortname, x.owner)).result.head
        organisation <- PersistenceSchema.organizations.filter(_.id === system._2).map(x => (x.shortname, x.community)).result.head
        communityName <- PersistenceSchema.communities.filter(_.id === organisation._2).map(_.shortname).result.head
        testCaseName <- PersistenceSchema.testCases.filter(_.id === testCaseId).map(_.shortname).result.head
        testSuite <- testSuiteManager.getTestSuiteOfTestCaseInternal(testCaseId)
        actorName <- PersistenceSchema.actors.filter(_.id === actorId).map(_.name).result.head
        specification <- specificationManager.getSpecificationOfActorInternal(actorId)
        // Fix the names of the actors in the presentation, in the language of the session.
        presentation <- completePresentationActorsAction(testCasePresentation, specification.id, Option(locale).getOrElse(i18nManager.defaultLanguage())).map { _ =>
          // Remove the step documentation because it can greatly increase the size without any use (documentation links are not displayed for non-active test sessions)
          removeStepDocumentation(testCasePresentation)
          XMLUtils.marshalToString(gitbTplObjectFactory.createTestcase(testCasePresentation))
        }
        specificationGroupName <- {
          if (specification.group.isDefined) {
            PersistenceSchema.specificationGroups.filter(_.id === specification.group.get).map(_.shortname).result.headOption
          } else {
            DBIO.successful(None)
          }
        }
        domainName <- PersistenceSchema.domains.filter(_.id === specification.domain).map(_.shortname).result.head
        // Record the translations of the names that are recorded with the session (as these names are never updated).
        recordedTexts <- testResultTextsManager.recordAction(specification.domain, specification.group, specificationGroupName, specification.id, specification.shortname, actorId, testSuite.id, testCaseId)
        // Insert test result.
        _ <- {
          var specificationName = specification.shortname
          if (specificationGroupName.nonEmpty) {
            specificationName = specificationGroupName.get + " - " + specificationName
          }
          PersistenceSchema.testResults += TestResult(
            sessionId, Some(systemId), Some(system._1), Some(system._2), Some(organisation._1),
            Some(organisation._2), Some(communityName), Some(testCaseId), Some(testCaseName), Some(testSuite.id), Some(testSuite.shortname),
            Some(actorId), Some(actorName), Some(specification.id), Some(specificationName), Some(specification.domain), Some(domainName),
            initialStatus, startTime, None, None, None, recordedTexts.map(_.id), Some(locale))
        }
        // Insert TPL definition.
        _ <- PersistenceSchema.testResultDefinitions += TestResultDefinition(sessionId, presentation)
        // Update also the conformance results for the system (unless they are linked to a session with a conformance priority flag)
        resultIdsToUpdate <- PersistenceSchema.conformanceResults
          .joinLeft(PersistenceSchema.testResults).on(_.testsession === _.testSessionId)
          .joinLeft(PersistenceSchema.testFlags).on((q, flag) => q._2.map(_.flagId).flatten === flag.id)
          .filter(_._1._1.sut === systemId)
          .filter(_._1._1.testcase === testCaseId)
          .filterNot(_._2.map(_.hasConformancePriority).getOrElse(false))
          .map(_._1._1.id)
          .result
        _ <- PersistenceSchema.conformanceResults
          .filter(_.id inSet resultIdsToUpdate)
          .map(c => (c.testsession, c.result, c.outputMessage, c.updateTime))
          .update(Some(sessionId), initialStatus, None, Some(startTime))
      } yield recordedTexts).transactionally
    ).map { recordedTexts =>
      // Remember the set of texts only now that the transaction was committed.
      recordedTexts.foreach(testResultTextsManager.cacheRecorded)
    }
  }

  def createTestStepReport(sessionId: String, step: TestStepStatus): Future[Option[String]] = {
    //save status reports only when step is concluded with either COMPLETED or ERROR state
    if (step.getReport != null && (step.getStatus == StepStatus.COMPLETED || step.getStatus == StepStatus.ERROR || step.getStatus == StepStatus.WARNING)) {
      // Check to see if we have already recorded this to avoid potential concurrency errors popping up that
      // would just lead to unique constraint errors.
      DB.run(PersistenceSchema.testStepReports.filter(_.testSessionId === sessionId).filter(_.testStepId === step.getStepId).result.headOption).flatMap { existingTestStepReport =>
        if (existingTestStepReport.isEmpty) {
          step.getReport.setId(step.getStepId)
          repositoryUtils.getPathForTestSession(sessionId, isExpected = false).flatMap { sessionFolder =>
            val sessionFolderPath = sessionFolder.path
            Files.createDirectories(sessionFolderPath)
            val testStepReportPath = step.getStepId + ".xml"
            // Write the report into a file
            if (step.getReport != null) {
              step.getReport match {
                case tar: TAR =>
                  repositoryUtils.decoupleLargeData(tar.getContext, sessionFolderPath, isTempData = false)
                case _ =>
              }
              val file = new File(sessionFolderPath.toFile, testStepReportPath)
              file.createNewFile()
              Using.resource(new FileOutputStream(file)) { stream =>
                stream.write(XMLUtils.marshalToString(gitbTbsObjectFactory.createUpdateStatusRequest(step)).getBytes)
              }
            }
            // Save the path of the report file to the DB
            val result = TestStepResult(sessionId, step.getStepId, step.getStatus.ordinal().toShort, testStepReportPath)
            DB.run((PersistenceSchema.testStepReports += result).transactionally).flatMap { _ =>
              // Flush the current log messages
              testResultManager.flushSessionLogs(sessionId, Some(sessionFolderPath.toFile)).map { _ =>
                // Return the path.
                Some(testStepReportPath)
              }
            }
          }
        } else {
          Future.successful(None)
        }
      }
    } else {
      Future.successful(None)
    }
  }

  def getTestStepResults(sessionId: String): Future[List[TestStepResult]] = {
    DB.run(PersistenceSchema.testStepReports.filter(_.testSessionId === sessionId).result.map(_.toList))
  }

  private def generateTestStepXmlReport(xmlFile: Path, xmlReport: Path, language: String): Path = {
    Using.resource(Files.newInputStream(xmlFile)) { fis =>
      Using.resource(Files.newOutputStream(xmlReport)) { fos =>
        ReportGenerator.getInstance().writeTestStepStatusXmlReport(fis, fos, false, language)
        fos.flush()
      }
    }
    xmlReport
  }

  private def generateTestStepPdfReport(xmlFile: Path, pdfReport: Path, language: String): Path = {
    Using.resource(Files.newInputStream(xmlFile)) { fis =>
      Using.resource(Files.newOutputStream(pdfReport)) { fos =>
        ReportGenerator.getInstance().writeTestStepStatusReport(fis, reportText(language, "report.step.title"), fos, reportHelper.createReportSpecs(None, language).withFileReferenceResolver(reportHelper.sessionFileReferenceResolver(xmlFile.getParent)))
        fos.flush()
      }
    }
    pdfReport
  }

  /**
   * Resolves the community owning a test session (used to determine which settings/overrides apply), together with
   * the report naming-context values (organisation/system/test case) already present on the same denormalised
   * test_results row - loaded together in one round trip so that report file naming never needs a second lookup
   * of data this same query already returns.
   */
  private def resolveTestSessionReportInfo(sessionId: String, userId: Option[Long]): Future[(Option[Long], ReportNameResolver.ReportNameContext)] = {
    DB.run(
      for {
        row <- PersistenceSchema.testResults
          .filter(_.testSessionId === sessionId)
          .map(x => (x.communityId, x.domainId, x.organization, x.sut, x.testCase))
          .result
          .headOption
        communityIdFromSession <- {
          val communityId = row.flatMap(_._1)
          val domainId = row.flatMap(_._2)
          if (communityId.exists(_ != Constants.DefaultCommunityId)) {
            // Community defined that is not the default community ID
            DBIO.successful(communityId)
          } else if ((communityId.contains(Constants.DefaultCommunityId) || communityId.isEmpty) && domainId.nonEmpty) {
            // The community ID is the default community - try to lookup based on the domain.
            for {
              domainCommunityIds <- PersistenceSchema.communities
                .filter(_.domain === domainId.get)
                .map(_.id)
                .result
              domainCommunityId <- {
                if (domainCommunityIds.size == 1) {
                  DBIO.successful(Some(domainCommunityIds.head))
                } else {
                  // We can't determine a single domain from the test session.
                  DBIO.successful(None)
                }
              }
            } yield domainCommunityId
          } else {
            DBIO.successful(None)
          }
        }
        communityIdToUse <- {
          if (communityIdFromSession.nonEmpty) {
            DBIO.successful(communityIdFromSession)
          } else if (userId.nonEmpty) {
            // Last resort is to look up based on the user's community.
            communityManager.getUserCommunityIdInternal(userId.get)
          } else {
            DBIO.successful(None)
          }
        }
      } yield {
        val ctx = ReportNameResolver.ReportNameContext(
          organisation = row.flatMap(_._3),
          system = row.flatMap(_._4),
          testCaseName = row.flatMap(_._5)
        )
        (communityIdToUse, ctx)
      }
    )
  }

  private def reportText(language: String, key: String, params: (String, Any)*): String = {
    reportHelper.text(language, key, params: _*)
  }

  private def getReportLabels(communityId: Long, language: String): Future[Map[Short, CommunityLabels]] = {
    communityLabelManager.getLabels(communityId, language)
  }

  private def createDemoTestCaseOverview(communityId: Long, source: TestCaseOverviewReportType, reportSpecs: ReportSpecs, language: String): Future[com.gitb.reports.dto.TestCaseOverview] = {
    getReportLabels(communityId, language).map { labels =>
      val overview = new com.gitb.reports.dto.TestCaseOverview
      overview.setTitle(reportText(language, "report.testCase.title"))
      // Labels
      overview.setLabelDomain(communityLabelManager.getLabel(labels, models.Enums.LabelType.Domain))
      overview.setLabelSpecification(communityLabelManager.getLabel(labels, models.Enums.LabelType.Specification))
      overview.setLabelActor(communityLabelManager.getLabel(labels, models.Enums.LabelType.Actor))
      overview.setLabelOrganisation(communityLabelManager.getLabel(labels, models.Enums.LabelType.Organisation))
      overview.setLabelSystem(communityLabelManager.getLabel(labels, models.Enums.LabelType.System))
      // Result
      overview.setReportResult(source.getResult.value())
      overview.setOutputMessages(source.getMessage)
      overview.setSessionId(UUID.randomUUID().toString)
      // Start time
      overview.setStartTime(TimeUtil.formatDateTime(source.getStartTime.toGregorianCalendar.getTime))
      // End time
      overview.setEndTime(overview.getStartTime)
      overview.setId("1")
      overview.setTestName(reportText(language, "report.sample.testCase"))
      overview.setSystem(reportText(language, "report.sample.system"))
      overview.setOrganisation(reportText(language, "report.sample.organisation"))
      overview.setTestActor(reportText(language, "report.sample.actor"))
      overview.setTestSpecification(reportText(language, "report.sample.specification"))
      overview.setTestDomain(reportText(language, "report.sample.domain"))
      overview.setTestDescription(reportText(language, "report.sample.testCaseDescription"))
      overview.setDocumentation("<p>%s</p>".formatted(reportText(language, "report.sample.testCaseDocumentation")))
      val logTime = TimeUtil.formatDate(source.getStartTime.toGregorianCalendar.getTime, "yyyy-MM-dd HH:mm:ss")
      overview.setLogMessages(util.List.of(
        "[%s] INFO %s".formatted(logTime, reportText(language, "report.sample.logInfo")),
        "[%s] WARN %s".formatted(logTime, reportText(language, "report.sample.logWarning")),
        "[%s] ERROR %s".formatted(logTime, reportText(language, "report.sample.logError"))
      ))
      overview.setSpecReference("SPEC1")
      overview.setSpecDescription(reportText(language, "report.sample.specificationReferenceDescription", "reference" -> "SPEC1"))
      overview.setSpecLink("https://link.to.spec1")
      source.getSteps.getStep.forEach { step =>
        overview.getSteps.add(ReportGenerator.getInstance().fromTestStepReportType(step.getReport, reportText(language, "report.sample.stepTitle", "id" -> step.getId), reportSpecs))
      }
      overview
    }
  }

  private def createDemoTestCaseOverviewReport(language: String): TestCaseOverviewReportType = {
    val report = new TestCaseOverviewReportType
    report.setLang(language)
    report.setResult(TestResultType.FAILURE)
    report.getMessage.add(reportText(language, "report.sample.sessionFailure"))
    report.setSessionId(UUID.randomUUID().toString)
    report.setStartTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime)
    report.setEndTime(report.getStartTime)
    // Test case metadata
    report.setMetadata(new Metadata)
    report.getMetadata.setName(reportText(language, "report.sample.testCase"))
    report.getMetadata.setDescription(reportText(language, "report.sample.description"))
    report.getMetadata.setSpecification(new SpecificationInfo)
    report.getMetadata.getSpecification.setReference("REF1")
    report.getMetadata.getSpecification.setLink("https://link.to.spec")
    report.getMetadata.getSpecification.setDescription(reportText(language, "report.sample.specificationDescription"))
    report.getMetadata.setTags(new Tags)
    val sampleTag = new com.gitb.core.Tag
    sampleTag.setName("security")
    sampleTag.setValue(reportText(language, "report.sample.securityTagDescription"))
    sampleTag.setForeground("#FFFFFF")
    sampleTag.setBackground("#000000")
    report.getMetadata.getTags.getTag.add(sampleTag)
    // Test case steps
    report.setSteps(new TestCaseStepsType)
    report.getSteps.getStep.add(createSimpleDemoSuccessStep(Some("1"), Some(report.getStartTime), language))
    val step2 = new TestCaseStepReportType
    step2.setId("2")
    step2.setDescription(reportText(language, "report.sample.secondStep"))
    step2.setReport(createDemoTAR(Some(step2.getId), Some(report.getStartTime), language))
    report.getSteps.getStep.add(step2)
    report
  }

  private def createDemoTAR(id: Option[String], time: Option[XMLGregorianCalendar], language: String): TAR = {
    val report = new TAR
    report.setId(id.orNull)
    report.setDate(time.getOrElse(XMLDateTimeUtils.getXMLGregorianCalendarDateTime))
    report.setName(reportText(language, "report.sample.validationReport"))
    report.setResult(TestResultType.FAILURE)
    report.setCounters(new ValidationCounters)
    report.getCounters.setNrOfErrors(BigInteger.ONE)
    report.getCounters.setNrOfWarnings(BigInteger.ONE)
    report.getCounters.setNrOfAssertions(BigInteger.ONE)
    report.setReports(new TestAssertionGroupReportsType)
    val errorContent = new BAR()
    errorContent.setDescription(reportText(language, "report.sample.errorMessage"))
    report.getReports.getInfoOrWarningOrError.add(gitbTrObjectFactory.createTestAssertionGroupReportsTypeError(errorContent))
    val warningContent = new BAR()
    warningContent.setDescription(reportText(language, "report.sample.warningMessage"))
    report.getReports.getInfoOrWarningOrError.add(gitbTrObjectFactory.createTestAssertionGroupReportsTypeWarning(warningContent))
    val infoContent = new BAR()
    infoContent.setDescription(reportText(language, "report.sample.infoMessage"))
    report.getReports.getInfoOrWarningOrError.add(gitbTrObjectFactory.createTestAssertionGroupReportsTypeInfo(infoContent))
    report
  }

  def generateDemoTestStepReport(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], language: String): Future[Path] = {
    for {
      _ <- {
        if (reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)) {
          // Delegate to external service. First create XML report.
          val tempXmlReport = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          // Generate the XML report and apply stylesheet if defined and needed.
          generateDemoTestStepReportInXML(tempXmlReport, transformer.filter(_ => reportSettings.customPdfsWithCustomXml), language).flatMap { _ =>
            // Call service.
            callCustomPdfGenerationService(reportSettings.customPdfService.get, tempXmlReport, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(tempXmlReport.toFile)
          }
        } else {
          // Create demo data.
          val reportSpecs = ReportSpecs.build().withZone(Configurations.TIME_ZONE).withDateTimeFormat(Configurations.DATE_FORMAT_DATETIME).withTranslator(reportHelper.translator(language))
          val reportData = createDemoTAR(None, None, language)
          // Write PDF report.
          Using.resource(Files.newOutputStream(reportPath)) { output =>
            ReportGenerator.getInstance().writeTARReport(reportData, reportText(language, "report.step.title"), output, reportSpecs)
            output.flush()
          }
          Future.successful(reportPath)
        }
      }
      // Sign if needed.
      report <- signReportIfNeeded(reportSettings, reportPath)
    } yield report
  }

  def generateDemoTestStepReportInXML(reportPath: Path, transformer: Option[Path], language: String): Future[Path] = {
    for {
      // Construct demo data
      report <- {
        val report = createDemoTAR(None, None, language)
        // Generate report
        Using.resource(Files.newOutputStream(reportPath)) { output =>
          ReportGenerator.getInstance().writeTestStepStatusXmlReport(report, output, false, language)
          output.flush()
        }
        applyXsltToReportAndPrettyPrint(reportPath, transformer)
        Future.successful(reportPath)
      }
    } yield report
  }

  def generateTestStepReport(reportPath: Path, sessionId: String, stepXmlFilePath: String, contentType: String, userId: Option[Long], language: String): Future[Option[ReportFileInfo]] = {
    val extension = if (contentType == Constants.MimeTypePDF) "pdf" else "xml"
    for {
      sessionInfo <- resolveTestSessionReportInfo(sessionId, userId)
      communityId = sessionInfo._1
      reportSettings <- {
        if (communityId.isDefined) {
          getReportSettings(communityId.get, ReportType.TestStepReport).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      sessionFolderInfo <- repositoryUtils.getPathForTestSessionWrapper(sessionId, isExpected = true)
      // Generate the input for the report
      reportInfo <- {
        if (contentType == Constants.MimeTypePDF && reportSettings.exists(x => x.customPdfs && x.customPdfService.isDefined)) {
          // We have a PDF report and need to delegate its generation to an external service. First generate (or retrieve) the XML report.
          val xmlInput = new File(sessionFolderInfo.path.toFile, stepXmlFilePath.toLowerCase().replace(".xml", ".report.xml")).toPath
          if (!Files.exists(xmlInput)) {
            val stepDataFile = new File(sessionFolderInfo.path.toFile, stepXmlFilePath)
            if (stepDataFile.exists()) {
              generateTestStepXmlReport(stepDataFile.toPath, xmlInput, language)
            } else {
              throw new IllegalStateException("Unable to retrieve report data")
            }
          }
          Future.successful(SessionReportPath(Some(xmlInput), sessionFolderInfo))
        } else {
          // Create the report.
          val reportData = contentType match {
            // The PDF report will always be unique and generated on the fly.
            case Constants.MimeTypePDF => (".report.pdf", (stepDataFile: File, report: File) => generateTestStepPdfReport(stepDataFile.toPath, report.toPath, language))
            // The XML report once generated will be cached as it will never change.
            case _ => (".report.xml", (stepDataFile: File, report: File) => generateTestStepXmlReport(stepDataFile.toPath, report.toPath, language))
          }
          val report = if (contentType == Constants.MimeTypePDF) {
            // This name will be unique to ensure that PDF reports are never cached.
            new File(sessionFolderInfo.path.toFile, UUID.randomUUID().toString + reportData._1).toPath
          } else {
            // XML reports are cached as they will never change.
            new File(sessionFolderInfo.path.toFile, stepXmlFilePath.toLowerCase().replace(".xml", reportData._1)).toPath
          }
          if (!Files.exists(report)) {
            // Generate report if not already defined.
            val stepDataFile = new File(sessionFolderInfo.path.toFile, stepXmlFilePath)
            if (stepDataFile.exists()) {
              reportData._2.apply(stepDataFile, report.toFile)
            }
          }
          Future.successful(SessionReportPath(Some(report), sessionFolderInfo))
        }
      }
      // Call custom PDF generation service (for PDFs), apply XSLT (for XML reports), sign (for PDF reports) and clean up.
      report <- finaliseTestSessionReport(reportPath, reportInfo, contentType, reportSettings, communityId, ReportType.TestStepReport, language)
    } yield {
      report.map { path =>
        ReportFileInfo(path, resolveReportFileName(ReportType.TestStepReport, reportSettings.flatMap(_.fileNameExpression), sessionInfo._2, extension))
      }
    }
  }

  private def createSimpleDemoSuccessStep(id: Option[String], date: Option[XMLGregorianCalendar], language: String): TestCaseStepReportType = {
    val step = new TestCaseStepReportType
    step.setId(id.getOrElse("1"))
    step.setDescription(reportText(language, "report.sample.step"))
    val simpleReport = new SR
    simpleReport.setId(step.getId)
    simpleReport.setResult(TestResultType.SUCCESS)
    simpleReport.setDate(date.getOrElse(XMLDateTimeUtils.getXMLGregorianCalendarDateTime))
    step.setReport(simpleReport)
    step
  }

  def generateDemoTestCaseReport(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], language: String): Future[Path] = {
    for {
      _ <- {
        if (reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)) {
          // Delegate to external service. First create XML report.
          val tempXmlReport = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          // Generate the XML report and apply stylesheet if defined and needed.
          generateDemoTestCaseReportInXML(tempXmlReport, transformer.filter(_ => reportSettings.customPdfsWithCustomXml), language).flatMap { _ =>
            // Call service.
            callCustomPdfGenerationService(reportSettings.customPdfService.get, tempXmlReport, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(tempXmlReport.toFile)
          }
        } else {
          // Create demo data.
          val reportSpecs = ReportSpecs.build().withZone(Configurations.TIME_ZONE).withDateTimeFormat(Configurations.DATE_FORMAT_DATETIME).withTranslator(reportHelper.translator(language))
          createDemoTestCaseOverview(reportSettings.community, createDemoTestCaseOverviewReport(language), reportSpecs, language).map { reportData =>
            // Write PDF report.
            Using.resource(Files.newOutputStream(reportPath)) { output =>
              ReportGenerator.getInstance().writeTestCaseOverviewReport(reportData, output, reportSpecs)
              output.flush()
            }
            reportPath
          }
        }
      }
      // Sign if needed.
      report <- signReportIfNeeded(reportSettings, reportPath)
    } yield report
  }

  def generateDemoTestCaseReportInXML(reportPath: Path, transformer: Option[Path], language: String): Future[Path] = {
    Future.successful {
      // Create demo data
      val reportData = createDemoTestCaseOverviewReport(language)
      // Generate report
      Using.resource(Files.newOutputStream(reportPath)) { output =>
        ReportGenerator.getInstance().writeTestCaseOverviewXmlReport(reportData, output)
        output.flush()
      }
      applyXsltToReportAndPrettyPrint(reportPath, transformer)
    }
  }

  private def generateCustomPdf(reportSettings: CommunityReportSettings, sessionReportPath: SessionReportPath, reportType: ReportType, language: String): Future[Path] = {
    if (sessionReportPath.report.isDefined) {
      for {
        xmlInputs <- {
          var xmlInputs = XmlReportInputs(deleteInputWhenDone = false, None)
          try {
            if (reportSettings.customPdfsWithCustomXml) {
              // Apply the custom stylesheet to the default XML report. This adapted XML report needs to be deleted when the PDF generation is finished.
              val reportStylesheet = repositoryUtils.getCommunityReportStylesheet(reportSettings.community, reportType)
              if (reportStylesheet.isDefined) {
                xmlInputs = XmlReportInputs(deleteInputWhenDone = true, Some(sessionReportPath.report.get.resolveSibling(UUID.randomUUID().toString + ".xml")))
                Files.copy(sessionReportPath.report.get, xmlInputs.input.get)
                applyXsltToReportAndPrettyPrint(xmlInputs.input.get, reportStylesheet)
              }
            }
            if (xmlInputs.input.isEmpty) {
              xmlInputs = XmlReportInputs(deleteInputWhenDone = false, sessionReportPath.report)
            }
            Future.successful(xmlInputs)
          } catch {
            case e: Exception =>
              xmlInputs.cleanup()
              throw e
          }
        }
        result <- {
          // Call remote service.
          val pdfPath = sessionReportPath.report.get.resolveSibling(UUID.randomUUID().toString + ".pdf")
          callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlInputs.input.get, pdfPath, language).map { _ =>
            pdfPath
          }.andThen { _ =>
            xmlInputs.cleanup()
          }
        }
      } yield result
    } else {
      throw new IllegalStateException("Unable to retrieve report data")
    }
  }

  def generateTestSessionDataArchive(archivePath: Path, sessionId: String, requestedCommunityId: Option[Long], requestedUserId: Option[Long], adminView: Boolean, language: String): Future[Option[ReportFileInfo]] = {
    for {
      sessionInfo <- resolveTestSessionReportInfo(sessionId, requestedUserId)
      communityId = requestedCommunityId.orElse(sessionInfo._1)
      reportSettings <- {
        if (communityId.isDefined) {
          getReportSettings(communityId.get, ReportType.TestDataArchive).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      // The PDF report included in the archive is a plain vanilla report (no custom PDF service, no
      // signing, no custom stylesheet) - only community terminology/labels are applied when known.
      export <- testCaseReportProducer.generateTestSessionDataExport(sessionId,
        () => if (communityId.isDefined) getReportLabels(communityId.get, language) else Future.successful(Map.empty[Short, CommunityLabels]),
        () => reportHelper.createReportSpecs(communityId, language), adminView, language)
      report <- finaliseTestSessionDataArchive(archivePath, export)
    } yield {
      report.map { path =>
        ReportFileInfo(path, resolveReportFileName(ReportType.TestDataArchive, reportSettings.flatMap(_.fileNameExpression), sessionInfo._2, "zip"))
      }
    }
  }

  /**
   * Assembles the test session data export archive from the XML/PDF reports and the (already renamed, per
   * [[TestSessionDataFileNamer]]) data folder produced by [[TestCaseReportProducer.generateTestSessionDataExport]].
   */
  private def finaliseTestSessionDataArchive(archivePath: Path, exportSpecs: TestCaseReportProducer.TestSessionDataExport): Future[Option[Path]] = {
    val task = if (exportSpecs.xmlReport.isDefined && exportSpecs.pdfReport.isDefined) {
      val tempFolder = archivePath.getParent.resolve("temp")
      Files.createDirectories(tempFolder)
      Files.copy(exportSpecs.xmlReport.get, tempFolder.resolve("test_case.xml"))
      Files.copy(exportSpecs.pdfReport.get, tempFolder.resolve("test_case.pdf"))
      // The data folder is flat (one file per decoupled value) - copy each file under its resolved name,
      // falling back to the original name for any file that turned out not to be referenced from the report.
      val sourceData = repositoryUtils.getPathForTestSessionData(exportSpecs.sessionFolderInfo, tempData = false)
      if (Files.exists(sourceData) || exportSpecs.inlineFileContents.nonEmpty) {
        val destinationData = tempFolder.resolve("data")
        Files.createDirectories(destinationData)
        if (Files.exists(sourceData)) {
          Using.resource(Files.list(sourceData)) { stream =>
            stream.forEach { sourcePath =>
              val destinationFileName = exportSpecs.fileNames.getOrElse(sourcePath.getFileName.toString, sourcePath.getFileName.toString)
              Files.copy(sourcePath, destinationData.resolve(destinationFileName))
            }
          }
        }
        // Values that were embedded inline (too small to have been decoupled to their own file) have
        // nothing to copy from - write their content out as new files instead.
        exportSpecs.inlineFileContents.foreach { case (uuid, content) =>
          val destinationFileName = exportSpecs.fileNames.getOrElse(uuid, uuid)
          Files.write(destinationData.resolve(destinationFileName), content)
        }
      }
      new ZipArchiver(tempFolder, archivePath).zip()
      Future.successful(Some(archivePath))
    } else {
      Future.successful(None)
    }
    task.andThen { _ =>
      // Clean up the intermediate report files that were generated directly in the (live) session folder.
      exportSpecs.xmlReport.foreach(path => FileUtils.deleteQuietly(path.toFile))
      exportSpecs.pdfReport.foreach(path => FileUtils.deleteQuietly(path.toFile))
      if (exportSpecs.sessionFolderInfo.archived) {
        FileUtils.deleteQuietly(exportSpecs.sessionFolderInfo.path.toFile)
      }
    }
  }

  def generateTestCaseReport(reportPath: Path, sessionId: String, contentType: String, requestedCommunityId: Option[Long], requestedUserId: Option[Long], adminView: Boolean, language: String): Future[Option[ReportFileInfo]] = {
    val extension = if (contentType == Constants.MimeTypePDF) "pdf" else "xml"
    for {
      sessionInfo <- resolveTestSessionReportInfo(sessionId, requestedUserId)
      communityId = requestedCommunityId.orElse(sessionInfo._1)
      reportSettings <- {
        if (communityId.isDefined) {
          getReportSettings(communityId.get, ReportType.TestCaseReport).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      // Generate the input for the report
      reportInfo <- {
        if (contentType == Constants.MimeTypePDF && reportSettings.exists(x => x.customPdfs && x.customPdfService.isDefined)) {
          testCaseReportProducer.generateDetailedTestCaseReport(sessionId, Some(Constants.MimeTypeXML), None, None, adminView, language)
        } else {
          // Create the report.
          val labelProvider = if (communityId.isDefined) {
            Some(() => getReportLabels(communityId.get, language))
          } else if (requestedUserId.isDefined) {
            Some(() => communityLabelManager.getLabelsByUserId(requestedUserId.get, language))
          } else {
            None
          }
          // ReportSpec provider
          val reportSpecProvider = if (communityId.isDefined) {
            Some(() => reportHelper.createReportSpecs(communityId, language))
          } else {
            None
          }
          testCaseReportProducer.generateDetailedTestCaseReport(sessionId, Some(contentType), labelProvider, reportSpecProvider, adminView, language)
        }
      }
      // Call custom PDF generation service (for PDFs), apply XSLT (for XML reports), sign (for PDF reports) and clean up.
      report <- finaliseTestSessionReport(reportPath, reportInfo, contentType, reportSettings, communityId, ReportType.TestCaseReport, language)
    } yield {
      report.map { path =>
        ReportFileInfo(path, resolveReportFileName(ReportType.TestCaseReport, reportSettings.flatMap(_.fileNameExpression), sessionInfo._2, extension))
      }
    }
  }

  private def finaliseTestSessionReport(reportPath: Path, reportInfo: SessionReportPath, contentType: String, reportSettings: Option[CommunityReportSettings], communityId: Option[Long], reportType: ReportType, language: String): Future[Option[Path]] = {
    val task = if (reportInfo.report.isDefined) {
      if (contentType == Constants.MimeTypePDF) {
        for {
          pdfReport <- {
            // Call the custom PDF generation service
            if (reportSettings.exists(x => x.customPdfs && x.customPdfService.isDefined)) {
              generateCustomPdf(reportSettings.get, reportInfo, reportType, language)
            } else {
              Future.successful(reportInfo.report.get)
            }
          }
          pdfReport <- {
            if (communityId.isDefined && reportSettings.exists(_.signPdfs)) {
              // Sign the produced PDF report.
              communityManager.getCommunityKeystore(communityId.get, decryptKeys = true).map { keystore =>
                if (keystore.isDefined) {
                  signReport(keystore.get, pdfReport, reportPath)
                } else {
                  // PDF reports are not cached.
                  Files.move(pdfReport, reportPath)
                }
                Some(reportPath)
              }
            } else {
              // PDF reports are not cached.
              Files.move(pdfReport, reportPath)
              Future.successful(Some(reportPath))
            }
          }
        } yield pdfReport
      } else {
        // XML reports are cached (i.e. keep the original).
        Files.copy(reportInfo.report.get, reportPath)
        if (communityId.isDefined) {
          // Apply custom report stylesheet if one is defined for the relevant community.
          applyXsltToReportAndPrettyPrint(
            reportPath,
            repositoryUtils.getCommunityReportStylesheet(communityId.get, ReportType.TestCaseReport)
          )
        }
        Future.successful(Some(reportPath))
      }
    } else {
      Future.successful(None)
    }
    task.andThen { _ =>
      reportInfo.cleanup()
    }
  }

  private def getSampleConformanceStatement(addPrefixes: Boolean, testSuiteIndex: Int, testCaseIndex: Int, labels: Map[Short, CommunityLabels], domainId: Long, groupId: Long, specificationId: Long, actorId: Long, language: String): ConformanceStatementFull = {
    def sampleName(labelType: models.Enums.LabelType.LabelType, id: Option[Long] = None): String = {
      reportText(language, "report.sample.label", "label" -> communityLabelManager.getLabel(labels, labelType, single = true, lowercase = true)) + id.map(" " + _).getOrElse("")
    }
    def sampleDescription(name: String): String = reportText(language, "report.sample.descriptionOf", "name" -> name)
    def sampleMetadata(name: String): String = reportText(language, "report.sample.metadataOf", "name" -> name)
    val domainName = sampleName(models.Enums.LabelType.Domain, Some(domainId).filter(_ => addPrefixes))
    val groupName = sampleName(models.Enums.LabelType.SpecificationGroup, Some(groupId).filter(_ => addPrefixes))
    val specificationName = sampleName(models.Enums.LabelType.Specification, Some(specificationId).filter(_ => addPrefixes))
    val actorName = sampleName(models.Enums.LabelType.Actor, Some(actorId).filter(_ => addPrefixes))
    val systemName = sampleName(models.Enums.LabelType.System)
    new ConformanceStatementFull(
      0L, reportText(language, "report.sample.community"),
      0L, sampleName(models.Enums.LabelType.Organisation),
      0L, systemName, "", Some(sampleDescription(systemName)), Some("v1.0.0"),
      domainId, domainName, domainName, Some(sampleDescription(domainName)), Some(sampleMetadata(domainName)),
      actorId, actorName, actorName, Some(sampleDescription(actorName)), Some(sampleMetadata(actorName)) ,"",
      specificationId, specificationName, specificationName, Some(sampleDescription(specificationName)), Some(sampleMetadata(specificationName)), 0,
      Some(groupId), Some(groupName), Some(sampleDescription(groupName)), Some(sampleMetadata(groupName)),
      Some(groupName), Option(0), specificationName, specificationName,
      Some(testSuiteIndex), Some(reportText(language, "report.sample.testSuiteNumbered", "index" -> testSuiteIndex)), Some(reportText(language, "report.sample.testSuiteDescriptionNumbered", "index" -> testSuiteIndex)), None, None, None, "1.0", Some(0),
      Some(testCaseIndex), Some(reportText(language, "report.sample.testCaseNumbered", "index" -> testCaseIndex)), Some(reportText(language, "report.sample.testCaseDescriptionNumbered", "index" -> testCaseIndex)), Some(false), Some(false), None,  None, None, None, None, "1.0",
      None, None, None, None,
      "SUCCESS", Some(reportText(language, "report.sample.sessionOutputMessage")),
      None, Some(new Timestamp(Calendar.getInstance().getTimeInMillis)), 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L)
  }

  def generateDemoConformanceCertificate(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], certificateSettings: Option[ConformanceCertificateInfo], communityId: Long, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      report <- {
        val conformanceInfo = createDemoDataForConformanceStatementReport(labels, language)
        generateConformanceCertificate(reportPath, reportSettings, transformer, certificateSettings, conformanceInfo, communityId, Some(labels), None, isDemo = true, language)
      }
    } yield report.file
  }

  def generateDemoConformanceOverviewCertificate(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], certificateSettings: Option[ConformanceCertificateInfo], communityId: Long, level: OverviewLevelType, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      conformanceData <- createDemoDataForConformanceOverviewReport(communityId, level, labels, language)
      report <- generateConformanceOverviewReport(conformanceData, ReportType.ConformanceOverviewCertificate, reportSettings, transformer, certificateSettings, reportPath, Some(labels), communityId, isDemo = true, None, language)
    } yield report.file
  }

  /**
   * Generate the conformance statement certificate for a user downloading it for their own organisation's statement.
   * This is only allowed if the statement is successful, unless the community allows certificates for any status.
   */
  def generateOwnConformanceCertificate(reportPath: Path, actorId: Long, systemId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    DB.run(
      for {
        communityId <- systemManager.getCommunityIdOfSystemInternal(systemId)
        anyStatus <- communityManager.allowCertificateDownloadAnyStatusInternal(communityId)
      } yield (communityId, anyStatus)
    ).flatMap { data =>
      generateConformanceCertificate(reportPath, None, actorId, systemId, data._1, snapshotId, language, requireSuccess = !data._2)
    }
  }

  /**
   * Generate the conformance overview certificate for a user downloading it for their own organisation's system.
   * This is only allowed if certificates are enabled for the overview's level and the overview is successful (unless
   * the community allows certificates for any status).
   */
  def generateOwnConformanceOverviewCertificate(reportPath: Path, systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    val level = if (domainId.isDefined) {
      OverviewLevelType.DomainLevel
    } else if (groupId.isDefined) {
      OverviewLevelType.SpecificationGroupLevel
    } else if (specificationId.isDefined) {
      OverviewLevelType.SpecificationLevel
    } else {
      OverviewLevelType.OrganisationLevel
    }
    DB.run(
      for {
        communityId <- systemManager.getCommunityIdOfSystemInternal(systemId)
        levelEnabled <- communityManager.conformanceOverviewCertificateEnabledInternal(communityId, level)
        anyStatus <- communityManager.allowCertificateDownloadAnyStatusInternal(communityId)
      } yield (communityId, levelEnabled, anyStatus)
    ).flatMap { data =>
      if (data._2) {
        generateConformanceOverviewCertificate(reportPath, None, systemId, domainId, groupId, specificationId, data._1, snapshotId, language, requireSuccess = !data._3)
      } else {
        Future.failed(UnauthorizedAccessException("Overview certificates are not enabled for the requested level"))
      }
    }
  }

  def generateConformanceCertificate(reportPath: Path, certificateSettings: Option[ConformanceCertificateInfo], actorId: Long, systemId: Long, communityId: Long, snapshotId: Option[Long], language: String, requireSuccess: Boolean = false): Future[ReportFileInfo] = {
    getReportSettings(communityId, ReportType.ConformanceStatementCertificate).zip(
      conformanceManager.getConformanceStatementsResultBuilder(None, None, None, Some(List(actorId)), None, None, Some(List(systemId)), None, None, None, None, snapshotId, prefixSpecificationNameWithGroup = false).flatMap { builder =>
        // The overall status of the statement and its detailed results.
        val overallStatus = builder.getOverview(None).headOption.map(_.result)
        conformanceManager.translateStatements(builder.getDetails(None), snapshotId, language).map(details => (details, overallStatus))
      }
    ).flatMap { data =>
      val statements = data._2._1
      if (statements.isEmpty) {
        // The statement does not exist (e.g. it is not part of the requested snapshot).
        Future.failed(NotFoundException(ErrorCodes.SYSTEM_NOT_FOUND, I18nMessage.of("error.conformanceStatement.notFound")))
      } else if (requireSuccess && !data._2._2.contains(TestResultType.SUCCESS.value())) {
        // Non-administrators can only obtain a certificate for a successful statement.
        Future.failed(UnauthorizedAccessException("User cannot download a conformance certificate for a statement that is not successful"))
      } else {
        generateConformanceCertificate(reportPath, data._1, None, certificateSettings, statements, communityId, None, snapshotId: Option[Long], isDemo = false, language)
      }
    }
  }

  private def generateConformanceCertificate(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], loadedCertificateSettings: Option[ConformanceCertificateInfo], conformanceInfo: List[ConformanceStatementFull], communityId: Long, labels: Option[Map[Short, CommunityLabels]], snapshotId: Option[Long], isDemo: Boolean, language: String): Future[ReportFileInfo] = {
    val isDelegated = reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)
    val conformanceData = conformanceInfo.head
    for {
      // Not needed for content when delegated (the delegate branch never renders the report body locally) -
      // in that case only resolve it if the naming expression actually needs the conformance target.
      displayActor <- {
        if (!isDelegated || needsConformanceTarget(ReportType.ConformanceStatementCertificate, reportSettings.fileNameExpression)) {
          resolveDisplayActor(conformanceData, snapshotId, isDemo)
        } else {
          Future.successful(false)
        }
      }
      certificateSettings <- {
        if (!isDelegated) {
          if (loadedCertificateSettings.isDefined) {
            Future.successful(loadedCertificateSettings)
          } else {
            // The stored settings are presented in the report language.
            communityManager.getConformanceCertificateSettingsForExport(communityId, snapshotId).flatMap { settings =>
              dataTranslationManager.statementCertificateTexts(communityId, snapshotId, language).map { texts =>
                Some(settings.copy(title = texts.titleFor(settings.title), message = texts.messageFor(settings.message)))
              }
            }
          }
        } else {
          Future.successful(None)
        }
      }
      keystoreToSignWith <- {
        if (isDelegated && reportSettings.signPdfs) {
          communityManager.getCommunityKeystore(communityId, decryptKeys = true)
        } else if (!isDelegated && certificateSettings.exists(x => x.includeSignature && x.keystore.isDefined)) {
          Future.successful(certificateSettings.get.keystore)
        } else {
          Future.successful(None)
        }
      }
      _ <- {
        if (isDelegated) {
          // We have a PDF report and need to delegate its generation to an external service. First generate (or retrieve) the XML report.
          var transformerToUse: Option[Path] = None
          if (reportSettings.customPdfsWithCustomXml) {
            transformerToUse = transformer.orElse(repositoryUtils.getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementCertificate))
          }
          val xmlReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          generateDemoConformanceStatementReportInXML(xmlReportPath, transformerToUse, addTestCases = true, communityId, language).flatMap { _ =>
            callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlReportPath, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(xmlReportPath.toFile)
          }
        } else {
          val title = if (certificateSettings.get.includeTitle) {
            if (certificateSettings.get.title.isDefined && !StringUtils.isBlank(certificateSettings.get.title.get)) {
              Some(certificateSettings.get.title.get.trim)
            } else {
              Some(reportText(language, "report.conformanceStatement.certificateTitle"))
            }
          } else {
            None
          }
          labels.map(Future.successful).getOrElse(getReportLabels(communityId, language)).flatMap { labelsToUse =>
            // The test cases are listed if tests are included. The details of test cases (their pages) are added if requested, with or without the listing.
            generateCoreConformanceReport(reportPath, addTestCases = certificateSettings.get.includeTestDetails, title, addDetails = certificateSettings.get.includeDetails, addTestCaseResults = certificateSettings.get.includeItems || certificateSettings.get.includeTestDetails, addTestStatus = certificateSettings.get.includeItemStatus,
              addMessage = certificateSettings.get.includeMessage, addPageNumbers = certificateSettings.get.includePageNumbers, addOptionalTests = certificateSettings.get.includeOptionalTests, certificateSettings.get.message,
              conformanceInfo, labelsToUse, communityId, snapshotId, isDemo, displayActor, language, addTestCaseListing = certificateSettings.get.includeItems
            ).map { _ =>
              reportPath
            }
          }
        }
      }
      // Sign if needed
      report <- {
        // Add signature if needed.
        if (keystoreToSignWith.isDefined) {
          signReport(keystoreToSignWith.get, reportPath)
        }
        Future.successful(reportPath)
      }
    } yield ReportFileInfo(report, resolveReportFileName(ReportType.ConformanceStatementCertificate, reportSettings.fileNameExpression, statementReportNameContext(conformanceData, displayActor), "pdf"))
  }

  private def signReportIfNeeded(reportSettings: CommunityReportSettings, reportPath: Path): Future[Path] = {
    if (reportSettings.signPdfs) {
      communityManager.getCommunityKeystore(reportSettings.community, decryptKeys = true).map { communityKeystore =>
        if (communityKeystore.isDefined) {
          signReport(communityKeystore.get, reportPath)
        }
        reportPath
      }
    } else {
      Future.successful(reportPath)
    }
  }

  private def signReport(communityKeystore: CommunityKeystore, reportPath: Path): Path = {
    val signedReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".sign.pdf")
    signReport(communityKeystore, reportPath, signedReportPath)
    Files.move(signedReportPath, reportPath, StandardCopyOption.REPLACE_EXISTING)
    reportPath
  }

  private def signReport(communityKeystore: CommunityKeystore, tempPdfPath: Path, finalPdfPath: Path): Path = {
    val keystore = SigUtils.loadKeystore(
      Base64.decodeBase64(MimeUtil.getBase64FromDataURL(communityKeystore.keystoreFile)),
      communityKeystore.keystoreType,
      communityKeystore.keystorePassword.toCharArray
    )
    val signer = new CreateSignature(keystore, communityKeystore.keyPassword.toCharArray)
    var validationTempFile: Option[Path] = None
    try {
      val tsaSettings = Configurations.tsaSettings()
      // Long-term validation data (PAdES B-LT) builds on the timestamp, so it is only added if the TSA is enabled.
      val addValidationInformation = Configurations.TSA_SERVER_ENABLED && Configurations.SIGNATURE_LT_ENABLED
      if (addValidationInformation) {
        // Holds the signed document while the validation data is added (so that it is never held in memory).
        validationTempFile = Some(repositoryUtils.createTempFile("signature_", Some(".pdf")))
      }
      Using.resource(Files.newOutputStream(finalPdfPath)) { output =>
        signer.signDetached(tempPdfPath, output, tsaSettings, addValidationInformation, validationTempFile.orNull)
        output.flush()
      }
    } finally {
      FileUtils.deleteQuietly(tempPdfPath.toFile)
      validationTempFile.foreach(file => FileUtils.deleteQuietly(file.toFile))
    }
    finalPdfPath
  }

  private def generateHtmlDocumentationReport(reportPath: Path, communityId: Long, documentation: String, title: String, language: String): Path = {
    Files.createDirectories(reportPath.getParent)
    val fos = Files.newOutputStream(reportPath)
    try {
      ReportGenerator.getInstance().writeHtmlReport(documentation, title, fos, reportHelper.createReportSpecs(Some(communityId), language))
      fos.flush()
    } catch {
      case e: Exception =>
        throw new IllegalStateException("Unable to generate PDF report", e)
    } finally {
      if (fos != null) fos.close()
    }
    reportPath
  }

  def generateTestCaseDocumentationReport(reportPath: Path, communityId: Long, documentation: String, testCaseId: Long, language: String): Future[ReportFileInfo] = {
    for {
      reportSettings <- getReportSettings(communityId, ReportType.TestCaseDocumentationReport)
      testCase <- testCaseManager.getTestCase(testCaseId.toString)
      signedPath <- {
        generateHtmlDocumentationReport(reportPath, communityId, documentation, "Test Case Documentation", language)
        signReportIfNeeded(reportSettings, reportPath)
      }
    } yield {
      val ctx = ReportNameResolver.ReportNameContext(testCaseName = testCase.map(_.fullname))
      ReportFileInfo(signedPath, resolveReportFileName(ReportType.TestCaseDocumentationReport, reportSettings.fileNameExpression, ctx, "pdf"))
    }
  }

  def generateTestSuiteDocumentationReport(reportPath: Path, communityId: Long, documentation: String, testSuiteId: Long, language: String): Future[ReportFileInfo] = {
    for {
      reportSettings <- getReportSettings(communityId, ReportType.TestSuiteDocumentationReport)
      testSuite <- testSuiteManager.getById(testSuiteId)
      signedPath <- {
        generateHtmlDocumentationReport(reportPath, communityId, documentation, "Test Suite Documentation", language)
        signReportIfNeeded(reportSettings, reportPath)
      }
    } yield {
      val ctx = ReportNameResolver.ReportNameContext(testSuiteName = testSuite.map(_.fullname))
      ReportFileInfo(signedPath, resolveReportFileName(ReportType.TestSuiteDocumentationReport, reportSettings.fileNameExpression, ctx, "pdf"))
    }
  }

  def generateTestCaseDocumentationPreviewReport(reportPath: Path, communityId: Long, documentation: String, language: String): Path = {
    generateHtmlDocumentationReport(reportPath, communityId, documentation, "Test Case Documentation", language)
  }

  def generateTestSuiteDocumentationPreviewReport(reportPath: Path, communityId: Long, documentation: String, language: String): Path = {
    generateHtmlDocumentationReport(reportPath, communityId, documentation, "Test Suite Documentation", language)
  }

  def generateDemoTestCaseDocumentationReport(reportPath: Path, communityId: Long, reportSettings: CommunityReportSettings, language: String): Future[Unit] = {
    for {
      _ <- Future { generateHtmlDocumentationReport(reportPath, communityId, "<p>Sample documentation for a test case, illustrating how the produced PDF report will be structured.</p>", "Test Case Documentation", language) }
      _ <- signReportIfNeeded(reportSettings, reportPath)
    } yield ()
  }

  def generateDemoTestSuiteDocumentationReport(reportPath: Path, communityId: Long, reportSettings: CommunityReportSettings, language: String): Future[Unit] = {
    for {
      _ <- Future { generateHtmlDocumentationReport(reportPath, communityId, "<p>Sample documentation for a test suite, illustrating how the produced PDF report will be structured.</p>", "Test Suite Documentation", language) }
      _ <- signReportIfNeeded(reportSettings, reportPath)
    } yield ()
  }

  private def getConformanceDataForOverviewReport(conformanceInfoBuilder: ConformanceStatusBuilder[ConformanceStatementFull], reportLevel: OverviewLevelType, communityId: Long, actorIdsToDisplay: Option[Set[Long]], snapshotId: Option[Long], language: Option[String]): Future[ConformanceData] = {
    for {
      // The overview is a list of aggregated conformance statements (presented with the domain translated to the report language).
      conformanceOverview <- translateDomains(conformanceInfoBuilder.getOverview(None), snapshotId, language)
      // The details is a list of the detailed conformance results (at test case level).
      conformanceDetails <- translateDomains(conformanceInfoBuilder.getDetails(None), snapshotId, language)
      data <- buildConformanceDataForOverviewReport(conformanceOverview, conformanceDetails, reportLevel, communityId, actorIdsToDisplay, snapshotId)
    } yield data
  }

  private def translateDomains(statements: List[ConformanceStatementFull], snapshotId: Option[Long], language: Option[String]): Future[List[ConformanceStatementFull]] = {
    language.map(conformanceManager.translateStatements(statements, snapshotId, _)).getOrElse(Future.successful(statements))
  }

  private def buildConformanceDataForOverviewReport(conformanceOverview: List[ConformanceStatementFull], conformanceDetails: List[ConformanceStatementFull], reportLevel: OverviewLevelType, communityId: Long, actorIdsToDisplay: Option[Set[Long]], snapshotId: Option[Long]): Future[ConformanceData] = {
    for {
      actorIdMap <- {
        val actorIdMap = new mutable.HashMap[Long, ConformanceStatementFull]
        conformanceOverview.foreach { aggregatedStatement =>
          actorIdMap += (aggregatedStatement.actorId -> aggregatedStatement)
        }
        Future.successful(actorIdMap.toMap)
      }
      // Actor info maps
      actorInfo <- {
        // Map actor IDs to test suites.
        val actorTestSuiteMap = new mutable.LinkedHashMap[Long, mutable.LinkedHashMap[Long, (ConformanceTestSuite, mutable.LinkedHashMap[Long, (TestCaseGroup, Counters)])]]() // Actor ID to test suite map -- test suite map maps test suite ID to group map (group ID to (group, counters))
        val actorLastUpdateTime = new mutable.HashMap[Long, Timestamp]()
        conformanceDetails.foreach { statement =>
          var actorTestSuites = actorTestSuiteMap.get(statement.actorId)
          if (actorTestSuites.isEmpty) {
            actorTestSuites = Some(new mutable.LinkedHashMap[Long, (ConformanceTestSuite, mutable.LinkedHashMap[Long, (TestCaseGroup, Counters)])])
            actorTestSuiteMap += (statement.actorId -> actorTestSuites.get)
          }
          var testSuite = actorTestSuites.get.get(statement.testSuiteId.get)
          if (testSuite.isEmpty) {
            testSuite = Some(new ConformanceTestSuite(
              statement.testSuiteId.get, statement.testSuiteName.get, statement.testSuiteDescription, Some(statement.testSuiteVersion), false, statement.testSuiteSpecReference, statement.testSuiteSpecDescription, statement.testSuiteSpecLink,
              TestResultType.UNDEFINED, 0, 0, 0, 0, 0, 0, 0, 0, 0, hasDisabled = false, new ListBuffer[ConformanceTestCase], new ListBuffer[models.TestCaseGroup]),
              new mutable.LinkedHashMap[Long, (TestCaseGroup, Counters)]()
            )
            actorTestSuites.get += (testSuite.get._1.id -> testSuite.get)
          }
          var testCaseGroup: Option[(TestCaseGroup, Counters)] = None
          if (statement.testCaseGroupId.isDefined) {
            testCaseGroup = testSuite.get._2.get(statement.testCaseGroupId.get)
            if (testCaseGroup.isEmpty) {
              testCaseGroup = Some(TestCaseGroup(statement.testCaseGroupId.get, statement.testCaseGroupIdentifier.get, statement.testCaseGroupName, statement.testCaseGroupDescription, testSuite.get._1.id), new Counters(0, 0, 0))
              testSuite.get._2 += (statement.testCaseGroupId.get -> testCaseGroup.get)
              testSuite.get._1.testCaseGroups.asInstanceOf[mutable.ListBuffer[models.TestCaseGroup]] += testCaseGroup.get._1
            }
          }
          val testCase = new ConformanceTestCase(
            statement.testCaseId.get, statement.testCaseName.get, statement.testCaseDescription, Some(statement.testCaseVersion), statement.sessionId, statement.updateTime, statement.outputMessage, false,
            statement.testCaseOptional.get, statement.testCaseDisabled.get, TestResultType.fromValue(statement.result), statement.testCaseTags,
            statement.testCaseSpecReference, statement.testCaseSpecDescription, statement.testCaseSpecLink, statement.testCaseGroupId, None
          )
          testSuite.get._1.testCases.asInstanceOf[ListBuffer[ConformanceTestCase]] += testCase
          // Record result to counters
          if (testCase.disabled) {
            testSuite.get._1.hasDisabled = true
          } else {
            if (testCase.optional) {
              if (testCase.result == TestResultType.SUCCESS) {
                testSuite.get._1.completedOptional += 1
              } else if (testCase.result == TestResultType.FAILURE) {
                testSuite.get._1.failedOptional += 1
              } else {
                testSuite.get._1.undefinedOptional += 1
              }
            } else {
              if (testCase.result == TestResultType.SUCCESS) {
                testSuite.get._1.completed += 1
                if (testCase.group.isEmpty) {
                  testSuite.get._1.completedToConsider += 1
                } else {
                  groupResult(testSuite.get._2, testCaseGroup.get._1).successes += 1
                }
              } else if (testCase.result == TestResultType.FAILURE) {
                testSuite.get._1.failed += 1
                if (testCase.group.isEmpty) {
                  testSuite.get._1.failedToConsider += 1
                } else {
                  groupResult(testSuite.get._2, testCaseGroup.get._1).failures += 1
                }
              } else {
                testSuite.get._1.undefined += 1
                if (testCase.group.isEmpty) {
                  testSuite.get._1.undefinedToConsider += 1
                } else {
                  groupResult(testSuite.get._2, testCaseGroup.get._1).other += 1
                }
              }
            }
          }
          // Calculate last update time.
          if (statement.updateTime.isDefined) {
            if (actorLastUpdateTime.contains(statement.actorId)) {
              if (actorLastUpdateTime(statement.actorId).before(statement.updateTime.get)) {
                actorLastUpdateTime += (statement.actorId -> statement.updateTime.get)
              }
            } else {
              actorLastUpdateTime += (statement.actorId -> statement.updateTime.get)
            }
          }
        }
        // Set the status of the collected test suites
        actorTestSuiteMap.values.foreach { testSuites =>
          testSuites.values.foreach { testSuite =>
            // Process groups
            if (testSuite._2.nonEmpty) {
              // We have groups
              testSuite._2.values.foreach { group =>
                if (group._2.successes > 0) {
                  testSuite._1.completedToConsider += 1
                } else if (group._2.failures > 0) {
                  testSuite._1.failedToConsider += 1
                } else if (group._2.other > 0) {
                  testSuite._1.undefinedToConsider += 1
                }
              }
            }
            // Calculate test suite result
            if (testSuite._1.failedToConsider > 0) {
              testSuite._1.result = TestResultType.FAILURE
            } else if (testSuite._1.undefinedToConsider > 0) {
              testSuite._1.result = TestResultType.UNDEFINED
            } else if (testSuite._1.completedToConsider > 0) {
              testSuite._1.result = TestResultType.SUCCESS
            } else {
              testSuite._1.result = TestResultType.UNDEFINED
            }
          }
        }
        Future.successful {
          ActorInfo(
            testSuiteMap = ListMap.from(actorTestSuiteMap.view.mapValues { innerMap1 =>
              ListMap.from(innerMap1.view.mapValues { innerMap2 =>
                (innerMap2._1, ListMap.from(innerMap2._2))
              })
            }),
            lastUpdateMap = ListMap.from(actorLastUpdateTime)
          )
        }
      }
      conformanceItemTree <- {
        conformanceManager.createConformanceItemTree(ConformanceItemTreeData(conformanceOverview, actorIdsToDisplay), withResults = true, snapshotId, testSuiteMapper = Some((statement: models.ConformanceStatement) => {
          if (actorInfo.testSuiteMap.contains(statement.actorId)) {
            actorInfo.testSuiteMap(statement.actorId).values.map(_._1).toList
          } else {
            List.empty
          }
        }))
      }
      // Check to see if only one domain can ever apply for the community (in which case it should be hidden).
      displayDomainInStatementTree <- communityManager.getCommunityDomain(communityId).map(_.isEmpty)
      // Construct the DTOs expected by the report template.
      conformanceItems <- {
        val conformanceItems = toConformanceItems(conformanceItemTree, None, new ReportData(!displayDomainInStatementTree))
        // Set also the correct IDs.
        ConformanceItem.flattenStatements(conformanceItems).forEach { statementData =>
          val idData = actorIdMap(statementData.getActorId)
          statementData.setSpecificationId(idData.specificationId)
          statementData.setSystemId(idData.systemId)
        }
        Future.successful(conformanceItems)
      }
      // Return results.
      result <- {
        Future.successful {
          ConformanceData(
            reportLevel,
            conformanceOverview.headOption.map(_.domainNameFull),
            conformanceOverview.headOption.flatMap(_.domainDescription),
            conformanceOverview.headOption.flatMap(_.domainReportMetadata),
            conformanceOverview.headOption.flatMap(_.specificationGroupNameFull),
            conformanceOverview.headOption.flatMap(_.specificationGroupDescription),
            conformanceOverview.headOption.flatMap(_.specificationGroupReportMetadata),
            conformanceOverview.headOption.map(_.specificationGroupOptionNameFull),
            conformanceOverview.headOption.flatMap(_.specificationDescription),
            conformanceOverview.headOption.flatMap(_.specificationReportMetadata),
            conformanceOverview.headOption.map(_.organizationId),
            conformanceOverview.headOption.map(_.organizationName),
            conformanceOverview.headOption.map(_.systemId),
            conformanceOverview.headOption.map(_.systemName),
            conformanceOverview.headOption.flatMap(_.systemVersion),
            conformanceOverview.headOption.flatMap(_.systemDescription),
            displayDomainInStatementTree,
            getOverallConformanceOverviewStatus(conformanceItems),
            conformanceItems,
            conformanceItemTree,
            actorInfo.lastUpdateMap,
            Calendar.getInstance().getTime
          )
        }
      }
    } yield result
  }

  private def getConformanceDataForOverviewReport(systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], snapshotId: Option[Long], communityId: Long, language: Option[String]): Future[ConformanceData] = {
    val reportLevel = if (domainId.isDefined) {
      OverviewLevelType.DomainLevel
    } else if (groupId.isDefined) {
      OverviewLevelType.SpecificationGroupLevel
    } else if (specificationId.isDefined) {
      OverviewLevelType.SpecificationLevel
    } else {
      OverviewLevelType.OrganisationLevel
    }
    for {
      // Archived statements are only included in the overview of an archived specification.
      archived <- specificationId match {
        case Some(id) => conformanceManager.isSpecificationArchived(id, snapshotId).map(if (_) ArchivedStatements.Include else ArchivedStatements.Exclude)
        case None => Future.successful(ArchivedStatements.Exclude)
      }
      // Load conformance data.
      conformanceInfoBuilder <- conformanceManager.getConformanceStatementsResultBuilder(domainId.map(List(_)), specificationId.map(List(_)), groupId.map(List(_)), None, None, None, Some(List(systemId)), None, None, None, None, snapshotId, prefixSpecificationNameWithGroup = false, archived)
      data <- getConformanceDataForOverviewReport(conformanceInfoBuilder, reportLevel, communityId, None, snapshotId, language)
    } yield data
  }

  private def getOverallConformanceOverviewStatus(items: util.List[ConformanceItem]): String = {
    val counters = new Counters(0, 0, 0)
    items.forEach { item =>
      val status = TestResultType.fromValue(item.getOverallStatus)
      if (status == TestResultType.SUCCESS) {
        counters.successes += 1
      } else if (status == TestResultType.FAILURE) {
        counters.failures += 1
      } else {
        counters.other += 1
      }
    }
    counters.resultStatus()
  }

  def generateConformanceOverviewCertificate(reportPath: Path, certificateSettingsWithMessages: Option[ConformanceOverviewCertificateWithMessages], systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], communityId: Long, snapshotId: Option[Long], language: String, requireSuccess: Boolean = false): Future[ReportFileInfo] = {
    for {
      reportSettings <- getReportSettings(communityId, ReportType.ConformanceOverviewCertificate)
      conformanceData <- getConformanceDataForOverviewReport(systemId, domainId, groupId, specificationId, snapshotId, communityId, Some(language))
      _ <- {
        if (requireSuccess && conformanceData.overallResult != TestResultType.SUCCESS.value()) {
          // Non-administrators can only obtain a certificate for a successful overview.
          Future.failed(UnauthorizedAccessException("User cannot download a conformance overview certificate for an overview that is not successful"))
        } else {
          Future.successful(())
        }
      }
      certificateSettings <- {
        if (reportSettings.customPdfs) {
          Future.successful(None)
        } else if (certificateSettingsWithMessages.isDefined) {
          Future.successful(certificateSettingsWithMessages)
        } else {
          communityManager.getConformanceOverviewCertificateSettingsWrapper(communityId, defaultIfMissing = true, snapshotId, None, None)
        }
      }
      certificateInfo <- {
        if (certificateSettings.isDefined) {
          // Get the message (if needed) for the specific level
          var reportIdentifier: Option[Long] = None
          var reportLevel: Option[OverviewLevelType] = None
          if (domainId.isDefined) {
            reportIdentifier = domainId
            reportLevel = Some(OverviewLevelType.DomainLevel)
          } else if (groupId.isDefined) {
            reportIdentifier = groupId
            reportLevel = Some(OverviewLevelType.SpecificationGroupLevel)
          } else if (specificationId.isDefined) {
            reportIdentifier = specificationId
            reportLevel = Some(OverviewLevelType.SpecificationLevel)
          } else {
            reportLevel = Some(OverviewLevelType.OrganisationLevel)
          }
          val customMessage = certificateSettings.get.messageToUse(reportLevel.get, reportIdentifier)
          // Get the keystore (if needed) to use for the signature
          val keystoreTask = if (certificateSettings.get.settings.includeSignature) {
            communityManager.getCommunityKeystore(communityId, decryptKeys = true)
          } else {
            Future.successful(None)
          }
          keystoreTask.flatMap { keystore =>
            val info = certificateSettings.get.settings.toConformanceCertificateInfo(customMessage, keystore)
            if (certificateSettingsWithMessages.isEmpty) {
              // The stored settings are presented in the report language (settings provided by the caller are used as they are).
              dataTranslationManager.overviewCertificateTexts(communityId, customMessage.map(_.id), snapshotId, language).map { texts =>
                Some(info.copy(title = texts.titleFor(info.title), message = texts.messageFor(info.message)))
              }
            } else {
              Future.successful(Some(info))
            }
          }
        } else {
          Future.successful(None)
        }
      }
      report <- generateConformanceOverviewReport(conformanceData, ReportType.ConformanceOverviewCertificate, reportSettings, None, certificateInfo, reportPath, None, communityId, isDemo = false, snapshotId, language)
    } yield report
  }

  def generateConformanceOverviewReport(reportPath: Path, systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], communityId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    for {
      reportSettings <- getReportSettings(communityId, ReportType.ConformanceOverviewReport)
      conformanceData <- getConformanceDataForOverviewReport(systemId, domainId, groupId, specificationId, snapshotId, communityId, Some(language))
      report <- generateConformanceOverviewReport(conformanceData, ReportType.ConformanceOverviewReport, reportSettings, None, None, reportPath, None, communityId, isDemo = false, snapshotId, language)
    } yield report
  }

  private def statementItemToXmlConformanceItemOverview(item: ConformanceStatementItem, tracker: ConformanceOverviewTracker): com.gitb.tr.ConformanceItemOverview = {
    var xmlItem: Option[com.gitb.tr.ConformanceItemOverview] = None
    var hasChildWithFailures = false
    var hasChildWithIncomplete = false
    item.itemType match {
      case ConformanceStatementItemType.DOMAIN =>
        xmlItem = Some(new DomainOverview)
        if (item.items.nonEmpty) {
          item.items.get.foreach { child =>
            val childXmlItem = statementItemToXmlConformanceItemOverview(child, tracker)
            if (childXmlItem.getResult == TestResultType.FAILURE) hasChildWithFailures = true
            if (childXmlItem.getResult == TestResultType.UNDEFINED) hasChildWithIncomplete = true
            // We can have specifications or groups under a domain
            xmlItem.get.asInstanceOf[DomainOverview].getSpecificationGroupOrSpecification.add(childXmlItem)
          }
        }
      case ConformanceStatementItemType.SPECIFICATION_GROUP =>
        xmlItem = Some(new SpecificationGroupOverview)
        if (item.items.nonEmpty) {
          item.items.get.foreach { child =>
            val childXmlItem = statementItemToXmlConformanceItemOverview(child, tracker)
            if (childXmlItem.getResult == TestResultType.FAILURE) hasChildWithFailures = true
            if (childXmlItem.getResult == TestResultType.UNDEFINED) hasChildWithIncomplete = true
            // We can only have specifications under a group
            xmlItem.get.asInstanceOf[SpecificationGroupOverview].getSpecification.add(childXmlItem.asInstanceOf[SpecificationOverview])
          }
        }
      case ConformanceStatementItemType.SPECIFICATION =>
        xmlItem = Some(new SpecificationOverview)
        if (item.items.nonEmpty) {
          item.items.get.foreach { child =>
            val childXmlItem = statementItemToXmlConformanceItemOverview(child, tracker)
            if (childXmlItem.getResult == TestResultType.FAILURE) hasChildWithFailures = true
            if (childXmlItem.getResult == TestResultType.UNDEFINED) hasChildWithIncomplete = true
            // We have actors under a specification
            xmlItem.get.asInstanceOf[SpecificationOverview].getActor.add(childXmlItem.asInstanceOf[ActorOverview])
          }
        }
      case _ =>
        xmlItem = Some(new ActorOverview) // ACTOR
        if (tracker.withIndexes) {
          xmlItem.get.asInstanceOf[ActorOverview].setStatement(tracker.nextIndex().toString)
        }
    }
    if (item.items.isDefined && item.items.get.nonEmpty) {
      // We have children - calculate the result from their results
      if (hasChildWithFailures) {
        xmlItem.get.setResult(TestResultType.FAILURE)
      } else if (hasChildWithIncomplete) {
        xmlItem.get.setResult(TestResultType.UNDEFINED)
      } else {
        xmlItem.get.setResult(TestResultType.SUCCESS)
      }
    } else if (item.results.nonEmpty) {
      // We have results
      if (item.results.get.failedTestsToConsider > 0) {
        xmlItem.get.setResult(TestResultType.FAILURE)
      } else if (item.results.get.undefinedTestsToConsider > 0) {
        xmlItem.get.setResult(TestResultType.UNDEFINED)
      } else {
        xmlItem.get.setResult(TestResultType.SUCCESS)
      }
      // This is a "leaf" item where we have a conformance statement - notify the tracker to maintain the statistics
      tracker.addResult(xmlItem.get.getResult)
    } else {
      // Not normal
      xmlItem.get.setResult(TestResultType.UNDEFINED)
    }
    xmlItem.get.setName(item.name)
    xmlItem.get.setDescription(item.description.orNull)
    xmlItem.get.setMetadata(item.reportMetadata.orNull)
    xmlItem.get
  }

  private def getStatementTreeForXmlReport(conformanceData: ConformanceData, tracker: ConformanceOverviewTracker): com.gitb.tr.ConformanceStatementOverview = {
    val overview = new com.gitb.tr.ConformanceStatementOverview
    if (conformanceData.conformanceItemTree.nonEmpty) {
      conformanceData.conformanceItemTree.foreach { item =>
        val xmlItem = statementItemToXmlConformanceItemOverview(item, tracker)
        xmlItem match {
          case domainOverview: DomainOverview => overview.getDomain.add(domainOverview)
          case groupOverview: SpecificationGroupOverview => overview.setSpecificationGroup(groupOverview)
          case specificationOverview: SpecificationOverview => overview.setSpecification(specificationOverview)
          case _ => // Not normal
        }
      }
    }
    overview
  }

  private def createDemoDataForConformanceOverviewReport(communityId: Long, level: OverviewLevelType, labels: Map[Short, CommunityLabels], language: String): Future[ConformanceData] = {
    // Generate demo data
    val builder = new ConformanceStatusBuilder[ConformanceStatementFull](true)
    var actorIdsToDisplay: Option[Set[Long]] = None
    if (level == OverviewLevelType.SpecificationLevel) {
      // Actor 1
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 1, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 2, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 3, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      // Actor 2
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 1, labels, 1L, 1L, 1L, 2L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 2, labels, 1L, 1L, 1L, 2L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 3, labels, 1L, 1L, 1L, 2L, language), isOptional = false, isDisabled = false, None)
      actorIdsToDisplay = Some(Set(1L, 2L))
    } else {
      // Specification 1
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 1, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 2, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 1, 3, labels, 1L, 1L, 1L, 1L, language), isOptional = false, isDisabled = false, None)
      // Specification 2
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 2, 4, labels, 1L, 1L, 2L, 2L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 2, 5, labels, 1L, 1L, 2L, 2L, language), isOptional = false, isDisabled = false, None)
      builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 2, 6, labels, 1L, 1L, 2L, 2L, language), isOptional = false, isDisabled = false, None)
      if (level == OverviewLevelType.OrganisationLevel || level == OverviewLevelType.DomainLevel) {
        // Group 2
        // Specification 3
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 7, labels, 1L, 2L, 3L, 3L, language), isOptional = false, isDisabled = false, None)
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 8, labels, 1L, 2L, 3L, 3L, language), isOptional = false, isDisabled = false, None)
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 9, labels, 1L, 2L, 3L, 3L, language), isOptional = false, isDisabled = false, None)
        // Specification 4
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 7, labels, 1L, 2L, 4L, 4L, language), isOptional = false, isDisabled = false, None)
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 8, labels, 1L, 2L, 4L, 4L, language), isOptional = false, isDisabled = false, None)
        builder.addConformanceResult(getSampleConformanceStatement(addPrefixes = true, 3, 9, labels, 1L, 2L, 4L, 4L, language), isOptional = false, isDisabled = false, None)
      }
      actorIdsToDisplay = Some(Set.empty)
    }
    // Construct the report data
    getConformanceDataForOverviewReport(builder, level, communityId, actorIdsToDisplay, None, None)
  }

  def generateDemoConformanceOverviewReport(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], communityId: Long, level: OverviewLevelType, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      conformanceData <- createDemoDataForConformanceOverviewReport(communityId, level, labels, language)
      report <- generateConformanceOverviewReport(conformanceData, ReportType.ConformanceOverviewReport, reportSettings, transformer, None, reportPath, Some(labels), communityId, isDemo = true, None, language)
    } yield report.file
  }

  def generateDemoConformanceOverviewReportInXML(reportPath: Path, transformer: Option[Path], communityId: Long, level: OverviewLevelType, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      conformanceData <- createDemoDataForConformanceOverviewReport(communityId, level, labels, language)
      report <- generateConformanceOverviewReportInXML(reportPath, transformer, communityId, conformanceData, isDemo = true, language)
    } yield report
  }

  def generateConformanceOverviewReportInXML(reportPath: Path, systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], communityId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    for {
      conformanceData <- getConformanceDataForOverviewReport(systemId, domainId, groupId, specificationId, snapshotId, communityId, Some(language))
      fileNameOverride <- getReportSettings(communityId, ReportType.ConformanceOverviewReport).map(_.fileNameExpression)
      report <- {
        val transformer = repositoryUtils.getCommunityReportStylesheet(communityId, ReportType.ConformanceOverviewReport)
        generateConformanceOverviewReportInXML(reportPath, transformer, communityId, conformanceData, isDemo = false, language)
      }
    } yield ReportFileInfo(report, resolveReportFileName(ReportType.ConformanceOverviewReport, fileNameOverride, overviewReportNameContext(conformanceData), "xml"))
  }

  private def generateConformanceOverviewReportInXML(reportPath: Path, transformer: Option[Path], communityId: Long, conformanceData: ConformanceData, isDemo: Boolean, language: String): Future[Path] = {
    for {
      partyDefinition <- getPartyDefinitionForXmlReport(conformanceData.organisationId.get, conformanceData.organisationName.get, conformanceData.systemId.get, conformanceData.systemName.get, conformanceData.systemVersion, conformanceData.systemDescription, communityId, isDemo)
      report <- {
        val report = new ConformanceOverviewReportType
        report.setLang(language)
        // Metadata
        report.setMetadata(new com.gitb.tr.ReportMetadata)
        report.getMetadata.setReportTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime)
        report.setOverview(new com.gitb.tr.ConformanceOverview)
        // Definition
        report.getOverview.setDefinition(new ConformanceOverviewDefinition)
        if (conformanceData.reportLevel != OverviewLevelType.OrganisationLevel) {
          if (conformanceData.domainName.isDefined) {
            report.getOverview.getDefinition.setDomain(new ConformanceItemInformation)
            report.getOverview.getDefinition.getDomain.setName(conformanceData.domainName.orNull)
            report.getOverview.getDefinition.getDomain.setDescription(conformanceData.domainDescription.orNull)
            report.getOverview.getDefinition.getDomain.setMetadata(conformanceData.domainReportMetadata.orNull)
          }
          if (conformanceData.reportLevel == OverviewLevelType.SpecificationGroupLevel) {
            if (conformanceData.groupName.isDefined) {
              report.getOverview.getDefinition.setSpecificationGroup(new ConformanceItemInformation)
              report.getOverview.getDefinition.getSpecificationGroup.setName(conformanceData.groupName.orNull)
              report.getOverview.getDefinition.getSpecificationGroup.setDescription(conformanceData.groupDescription.orNull)
              report.getOverview.getDefinition.getSpecificationGroup.setMetadata(conformanceData.groupReportMetadata.orNull)
            }
          } else if (conformanceData.reportLevel == OverviewLevelType.SpecificationLevel) {
            if (conformanceData.specificationName.isDefined) {
              if (conformanceData.groupName.isDefined) {
                report.getOverview.getDefinition.setSpecificationGroup(new ConformanceItemInformation)
                report.getOverview.getDefinition.getSpecificationGroup.setName(conformanceData.groupName.orNull)
                report.getOverview.getDefinition.getSpecificationGroup.setDescription(conformanceData.groupDescription.orNull)
                report.getOverview.getDefinition.getSpecificationGroup.setMetadata(conformanceData.groupReportMetadata.orNull)
              }
              report.getOverview.getDefinition.setSpecification(new ConformanceItemInformation)
              report.getOverview.getDefinition.getSpecification.setName(conformanceData.specificationName.orNull)
              report.getOverview.getDefinition.getSpecification.setDescription(conformanceData.specificationDescription.orNull)
              report.getOverview.getDefinition.getSpecification.setMetadata(conformanceData.specificationReportMetadata.orNull)
            }
          }
        }
        // Party information
        report.getOverview.getDefinition.setParty(partyDefinition)
        // Statement overview
        val tracker = new ConformanceOverviewTracker(true)
        report.getOverview.setStatementOverview(getStatementTreeForXmlReport(conformanceData, tracker))
        // Summary
        report.getOverview.setSummary(new ResultSummary)
        report.getOverview.getSummary.setStatus(tracker.aggregateStatus())
        report.getOverview.getSummary.setFailed(BigInteger.valueOf(tracker.failureCount))
        report.getOverview.getSummary.setIncomplete(BigInteger.valueOf(tracker.incompleteCount))
        report.getOverview.getSummary.setSucceeded(BigInteger.valueOf(tracker.successCount))
        // Statement details
        val conformanceStatements = conformanceData.getConformanceStatements()
        if (!conformanceStatements.isEmpty) {
          report.getOverview.setStatementDetails(new com.gitb.tr.ConformanceStatements)
          var statementIndex = 0
          conformanceStatements.forEach { conformanceStatement =>
            statementIndex = statementIndex + 1
            val statement = new com.gitb.tr.ConformanceStatement
            statement.setId(statementIndex.toString)
            // Definition
            statement.setDefinition(new ConformanceStatementDefinition)
            // Domain
            statement.getDefinition.setDomain(new ConformanceItemInformation)
            statement.getDefinition.getDomain.setName(conformanceStatement.getTestDomain)
            statement.getDefinition.getDomain.setDescription(conformanceStatement.getTestDomainDescription)
            statement.getDefinition.getDomain.setMetadata(conformanceStatement.getTestDomainReportMetadata)
            // Specification group
            if (conformanceStatement.getTestSpecificationGroup != null) {
              statement.getDefinition.setSpecificationGroup(new ConformanceItemInformation)
              statement.getDefinition.getSpecificationGroup.setName(conformanceStatement.getTestSpecificationGroup)
              statement.getDefinition.getSpecificationGroup.setDescription(conformanceStatement.getTestSpecificationGroupDescription)
              statement.getDefinition.getSpecificationGroup.setMetadata(conformanceStatement.getTestSpecificationGroupReportMetadata)
            }
            // Specification
            statement.getDefinition.setSpecification(new ConformanceItemInformation)
            statement.getDefinition.getSpecification.setName(conformanceStatement.getTestSpecification)
            statement.getDefinition.getSpecification.setDescription(conformanceStatement.getTestSpecificationDescription)
            statement.getDefinition.getSpecification.setMetadata(conformanceStatement.getTestSpecificationReportMetadata)
            // Actor
            statement.getDefinition.setActor(new ConformanceItemInformation)
            statement.getDefinition.getActor.setName(conformanceStatement.getTestActorInternal) // We use getTestActorInternal as it is always populated
            statement.getDefinition.getActor.setDescription(conformanceStatement.getTestActorDescription)
            statement.getDefinition.getActor.setMetadata(conformanceStatement.getTestActorReportMetadata)
            // Party information
            statement.getDefinition.setParty(partyDefinition)
            // Last update
            if (conformanceData.actorLastUpdateTime.contains(conformanceStatement.getActorId)) {
              statement.setLastUpdate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(conformanceData.actorLastUpdateTime(conformanceStatement.getActorId)))
            }
            // Summary
            statement.setSummary(new ResultSummaryWithIgnoredResults)
            statement.getSummary.setStatus(TestResultType.fromValue(conformanceStatement.getOverallStatus))
            statement.getSummary.setSucceeded(BigInteger.valueOf(conformanceStatement.getCompletedTests))
            statement.getSummary.setFailed(BigInteger.valueOf(conformanceStatement.getFailedTests))
            statement.getSummary.setIncomplete(BigInteger.valueOf(conformanceStatement.getUndefinedTests))
            statement.getSummary.setSucceededIgnored(BigInteger.valueOf(conformanceStatement.getCompletedTestsIgnored))
            statement.getSummary.setFailedIgnored(BigInteger.valueOf(conformanceStatement.getFailedTestsIgnored))
            statement.getSummary.setIncompleteIgnored(BigInteger.valueOf(conformanceStatement.getUndefinedTestsIgnored))
            // Test overview
            statement.setTestOverview(new TestSuiteOverviews)
            conformanceStatement.getTestSuites.forEach { testSuiteInfo =>
              // Statement test suites
              val testSuite = new com.gitb.tr.TestSuiteOverview
              testSuite.setMetadata(new Metadata)
              testSuite.getMetadata.setName(testSuiteInfo.getTestSuiteName)
              testSuite.getMetadata.setDescription(testSuiteInfo.getTestSuiteDescription)
              testSuite.getMetadata.setVersion(testSuiteInfo.getVersion)
              if (testSuiteInfo.getSpecReference != null || testSuiteInfo.getSpecLink != null || testSuiteInfo.getSpecDescription != null) {
                testSuite.getMetadata.setSpecification(new SpecificationInfo)
                testSuite.getMetadata.getSpecification.setReference(testSuiteInfo.getSpecReference)
                testSuite.getMetadata.getSpecification.setLink(testSuiteInfo.getSpecLink)
                testSuite.getMetadata.getSpecification.setDescription(testSuiteInfo.getSpecDescription)
              }
              testSuite.setResult(TestResultType.fromValue(testSuiteInfo.getOverallStatus))
              // Test suite test case groups
              if (testSuiteInfo.getTestCaseGroups != null && !testSuiteInfo.getTestCaseGroups.isEmpty) {
                testSuite.setTestCaseGroups(new TestCaseGroups)
                testSuiteInfo.getTestCaseGroups.forEach { group =>
                  val testCaseGroup = new tr.TestCaseGroup
                  testCaseGroup.setId(group.getId)
                  testCaseGroup.setName(group.getName)
                  testCaseGroup.setDescription(group.getDescription)
                  testSuite.getTestCaseGroups.getGroup.add(testCaseGroup)
                }
              }
              // Test suite test cases
              testSuite.setTestCases(new TestCaseOverviews)
              if (!testSuiteInfo.getTestCases.isEmpty) {
                testSuite.setTestCases(new TestCaseOverviews)
                testSuiteInfo.getTestCases.forEach { testCaseInfo =>
                  val testCase = new com.gitb.tr.TestCaseOverview()
                  testCase.setGroup(testCaseInfo.getGroup)
                  testCase.setMetadata(new Metadata)
                  testCase.getMetadata.setName(testCaseInfo.getTestName)
                  testCase.getMetadata.setDescription(testCaseInfo.getTestDescription)
                  testCase.getMetadata.setVersion(testCaseInfo.getVersion)
                  if (testCaseInfo.getSpecReference != null || testCaseInfo.getSpecLink != null || testCaseInfo.getSpecDescription != null) {
                    testCase.getMetadata.setSpecification(new SpecificationInfo)
                    testCase.getMetadata.getSpecification.setReference(testCaseInfo.getSpecReference)
                    testCase.getMetadata.getSpecification.setLink(testCaseInfo.getSpecLink)
                    testCase.getMetadata.getSpecification.setDescription(testCaseInfo.getSpecDescription)
                  }
                  if (testCaseInfo.getTags != null && !testCaseInfo.getTags.isEmpty) {
                    testCase.getMetadata.setTags(new Tags)
                    testCaseInfo.getTags.forEach { tagInfo =>
                      val tag = new com.gitb.core.Tag
                      tag.setName(tagInfo.name())
                      tag.setValue(tagInfo.description())
                      tag.setBackground(tagInfo.background())
                      tag.setForeground(tagInfo.foreground())
                      testCase.getMetadata.getTags.getTag.add(tag)
                    }
                  }
                  if (testCaseInfo.getEndTimeInternal != null) {
                    testCase.setLastUpdate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testCaseInfo.getEndTimeInternal))
                  }
                  testCase.setResult(TestResultType.fromValue(testCaseInfo.getReportResult))
                  if (testCaseInfo.isOptional) testCase.setOptional(testCaseInfo.isOptional)
                  if (testCaseInfo.isDisabled) testCase.setDisabled(testCaseInfo.isDisabled)
                  testSuite.getTestCases.getTestCase.add(testCase)
                }
              }
              statement.getTestOverview.getTestSuite.add(testSuite)
            }
            report.getOverview.getStatementDetails.getStatement.add(statement)
          }
        }
        // Produce XML report
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeConformanceOverviewXmlReport(report, fos)
          fos.flush()
        }
        // Apply XSLT if needed
        applyXsltToReportAndPrettyPrint(reportPath, transformer)
        Future.successful(reportPath)
      }
    } yield report
  }

  private def generateConformanceOverviewReport(conformanceData: ConformanceData, reportType: ReportType, reportSettings: CommunityReportSettings, transformer: Option[Path], certificateSettings: Option[ConformanceCertificateInfo], reportPath: Path, loadedLabels: Option[Map[Short, CommunityLabels]], communityId: Long, isDemo: Boolean, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    val isDelegated = reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)
    val includeCustomMessage = !isDelegated && certificateSettings.exists(x => x.includeMessage && x.message.isDefined)
    // The pages of test cases are only possible if the pages of statements are included.
    val includeTestDetails = certificateSettings.exists(x => x.includeItems && x.includeItemDetails && x.includeTestDetails)
    for {
      keystoreToSignWith <- {
        if (isDelegated && reportSettings.signPdfs) {
          communityManager.getCommunityKeystore(communityId, decryptKeys = true)
        } else if (!isDelegated && certificateSettings.exists(x => x.includeSignature && x.keystore.isDefined)) {
          Future.successful(certificateSettings.get.keystore)
        } else {
          Future.successful(None)
        }
      }
      customMessage <- {
        if (includeCustomMessage) {
          // Replace message placeholders
          resolveConformanceOverviewCertificateMessage(certificateSettings.get.message.get, conformanceData, communityId, snapshotId, isDemo, useUrlPlaceholders = false, Some(language)).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      labels <- {
        if (!isDelegated) {
          if (loadedLabels.isEmpty) {
            getReportLabels(communityId, language).map(Some(_))
          } else {
            Future.successful(loadedLabels)
          }
        } else {
          Future.successful(None)
        }
      }
      // The sessions of the test cases, needed only if their details are to be included (in one query for all statements).
      testResultMap <- {
        if (!isDelegated && !isDemo && includeTestDetails) {
          val sessionIds = ConformanceItem.flattenStatements(conformanceData.conformanceItems).asScala
            .filter(_.getTestSuites != null)
            .flatMap(_.getTestSuites.asScala)
            .flatMap(_.getTestCases.asScala)
            .flatMap(testCase => Option(testCase.getSessionId))
          testResultManager.getTestResultsForSessions(sessionIds).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      _ <- {
        if (isDelegated) {
          // We have a PDF report and need to delegate its generation to an external service. First generate (or retrieve) the XML report.
          var transformerToUse: Option[Path] = None
          if (reportSettings.customPdfsWithCustomXml) {
            transformerToUse = transformer.orElse(repositoryUtils.getCommunityReportStylesheet(communityId, reportType))
          }
          val xmlReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          generateDemoConformanceOverviewReportInXML(xmlReportPath, transformerToUse, communityId, conformanceData.reportLevel, language).flatMap { _ =>
            callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlReportPath, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(xmlReportPath.toFile)
          }
        } else {
          val overview = new com.gitb.reports.dto.ConformanceOverview()
          val specs = reportHelper.createReportSpecs(Some(communityId), language)
          // Labels
          overview.setLabelDomain(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.Domain))
          overview.setLabelSpecificationGroup(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.SpecificationGroup))
          overview.setLabelSpecificationInGroup(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.SpecificationInGroup))
          overview.setLabelSpecification(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.Specification))
          overview.setLabelActor(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.Actor))
          overview.setLabelOrganisation(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.Organisation))
          overview.setLabelSystem(communityLabelManager.getLabel(labels.get, models.Enums.LabelType.System))
          if (conformanceData.reportLevel != OverviewLevelType.OrganisationLevel) {
            overview.setTestDomain(conformanceData.domainName.orNull)
            if (conformanceData.reportLevel == OverviewLevelType.SpecificationGroupLevel) {
              overview.setTestSpecificationGroup(conformanceData.groupName.orNull)
            } else if (conformanceData.reportLevel == OverviewLevelType.SpecificationLevel) {
              overview.setTestSpecificationGroup(conformanceData.groupName.orNull)
              overview.setTestSpecification(conformanceData.specificationName.orNull)
            }
          }
          if (certificateSettings.isDefined) {
            if (certificateSettings.get.includeTitle) {
              overview.setTitle(certificateSettings.get.title.getOrElse(reportText(language, "report.overview.certificateTitle")))
            }
          } else {
            overview.setTitle(reportText(language, "report.overview.title"))
          }
          overview.setReportDate(TimeUtil.formatDateTime(conformanceData.reportDate))
          overview.setOrganisation(conformanceData.organisationName.getOrElse("-"))
          overview.setSystem(conformanceData.systemName.getOrElse("-"))
          if (certificateSettings.isDefined) {
            overview.setIncludeMessage(includeCustomMessage)
            overview.setIncludeDetails(certificateSettings.get.includeDetails)
            overview.setIncludeConformanceItems(certificateSettings.get.includeItems)
            overview.setIncludeTestCases(certificateSettings.get.includeItemDetails)
            overview.setIncludePageNumbers(certificateSettings.get.includePageNumbers)
            overview.setIncludeTestStatus(certificateSettings.get.includeItemStatus)
            overview.setIncludeOptionalTests(certificateSettings.get.includeOptionalTests)
            if (includeCustomMessage && customMessage.isDefined) {
              overview.setMessage(customMessage.get)
            }
          }
          if (certificateSettings.isEmpty) {
            overview.setIncludeOptionalTests(reportSettings.includeOptionalTests)
          }
          overview.setConformanceItems(conformanceData.conformanceItems)
          overview.setIncludeTestDetails(includeTestDetails)
          if (includeTestDetails) {
            // Add the execution information (times and steps) to the test cases of all statements.
            overview.getConformanceStatements.asScala.filter(_.getTestSuites != null).foreach { statement =>
              statement.getTestSuites.asScala.foreach { testSuite =>
                testSuite.getTestCases.asScala.foreach { testCase =>
                  populateTestCaseExecution(testCase, Option(testCase.getSessionId), testResultMap, specs, isDemo, language)
                }
              }
            }
          }
          overview.setOverallStatus(conformanceData.overallResult)
          // Create PDF.
          Files.createDirectories(reportPath.getParent)
          Using.resource(Files.newOutputStream(reportPath)) { fos =>
            ReportGenerator.getInstance().writeConformanceOverviewReport(overview, fos, specs)
            fos.flush()
          }
          Future.successful(reportPath)
        }
      }
      // Sign if needed
      report <- {
        // Add signature if needed.
        if (keystoreToSignWith.isDefined) {
          signReport(keystoreToSignWith.get, reportPath)
        }
        Future.successful(reportPath)
      }
    } yield ReportFileInfo(report, resolveReportFileName(reportType, reportSettings.fileNameExpression, overviewReportNameContext(conformanceData), "pdf"))
  }

  def resolveConformanceOverviewCertificateMessage(rawMessage: String, systemId: Long, domainId: Option[Long], groupId: Option[Long], specificationId: Option[Long], snapshotId: Option[Long], communityId: Long, language: Option[String] = None): Future[String] = {
    for {
      conformanceData <- getConformanceDataForOverviewReport(systemId, domainId, groupId, specificationId, snapshotId, communityId, language)
      message <- resolveConformanceOverviewCertificateMessage(rawMessage, conformanceData, communityId, snapshotId, isDemo = false, useUrlPlaceholders = true, language)
    } yield message
  }

  private def resolveConformanceOverviewCertificateMessage(rawMessage: String, conformanceData: ConformanceData, communityId: Long, snapshotId: Option[Long], isDemo: Boolean, useUrlPlaceholders: Boolean, language: Option[String]): Future[String] = {
    val dataLocator = conformanceData.createLocator()
    for {
      message <- {
        var messageToUse = rawMessage
        messageToUse = replacePlaceholdersByIndex(messageToUse, dataLocator, PLACEHOLDER_DOMAIN_WITH_INDEX_REGEXP, ConformanceStatementItemType.DOMAIN) // Before we look for domain parameters
        messageToUse = replacePlaceholdersByIndex(messageToUse, dataLocator, PLACEHOLDER_SPECIFICATION_GROUP_WITH_INDEX_REGEXP, ConformanceStatementItemType.SPECIFICATION_GROUP)
        messageToUse = replacePlaceholdersByIndex(messageToUse, dataLocator, PLACEHOLDER_SPECIFICATION_GROUP_OPTION_WITH_INDEX_REGEXP, ConformanceStatementItemType.SPECIFICATION)
        messageToUse = replacePlaceholdersByIndex(messageToUse, dataLocator, PLACEHOLDER_SPECIFICATION_WITH_INDEX_REGEXP, ConformanceStatementItemType.SPECIFICATION)
        messageToUse = replacePlaceholdersByIndex(messageToUse, dataLocator, PLACEHOLDER_ACTOR_WITH_INDEX_REGEXP, ConformanceStatementItemType.ACTOR)
        Future.successful(messageToUse)
      }
      message <- replaceDomainParameters(message, communityId, snapshotId)
      message <- replaceOrganisationPropertyPlaceholders(message, isDemo, communityId, conformanceData.organisationId, snapshotId)
      message <- replaceSystemPropertyPlaceholders(message, isDemo, communityId, conformanceData.systemId, snapshotId)
      message <- replaceSimplePlaceholders(message, communityId, None, conformanceData.specificationName, conformanceData.specificationName, conformanceData.groupName, conformanceData.domainName, conformanceData.organisationName, conformanceData.systemName, snapshotId, language)
      message <- {
        var messageToUse = message
        messageToUse = replaceBadgeListPlaceholders(messageToUse, isDemo, conformanceData, snapshotId, useUrlPlaceholders)
        messageToUse = replaceBadgePlaceholdersByIndex(messageToUse, isDemo, conformanceData, snapshotId, useUrlPlaceholders)
        messageToUse = replaceDatePlaceholder(messageToUse, Some(conformanceData.reportDate), PLACEHOLDER_REPORT_DATE_REGEXP)
        messageToUse = replaceDatePlaceholder(messageToUse, conformanceData.getOverallLastUpdateTime(), PLACEHOLDER_LAST_UPDATE_DATE_REGEXP)
        if (!useUrlPlaceholders) {
          messageToUse = replaceBadgePreviewUrls(messageToUse, snapshotId)
        }
        Future.successful(messageToUse)
      }
    } yield message
  }

  private def replacePlaceholdersByIndex(message: String, locator: ConformanceDataLocator, pattern: Pattern, itemType: ConformanceStatementItemType): String = {
    var messageToUse = message
    val matches = pattern.matcher(message).results().collect(Collectors.toList())
    // Collect the indexes we are looking for.
    val indexes = new ListBuffer[Int]()
    matches.forEach(result => indexes += result.group(2).toInt)
    if (indexes.nonEmpty) {
      // Locate the values to use corresponding to the indexes.
      val valuesToUse = locator.itemTypeNameByIndex(indexes, itemType)
      matches.forEach(result => {
        // Replace each indexed placeholder with the relevant value (if found).
        val valueToUse = valuesToUse.get(result.group(2).toInt)
        if (valueToUse.isDefined) {
          messageToUse = messageToUse.replace(result.group(1), valueToUse.get)
        }
      })
    }
    messageToUse
  }

  private def replaceDomainParameters(message: String, communityId: Long, snapshotId: Option[Long]): Future[String] = {
    if (message.contains(Constants.PlaceholderDomain+"{")) {
      // We are referring to domain parameters.
      if (snapshotId.isEmpty) {
        domainParameterManager.getDomainParametersByCommunityId(communityId, onlySimple = true, loadValues = true).map { params =>
          var messageToUse = message
          params.foreach { param =>
            messageToUse = messageToUse.replace(Constants.PlaceholderDomain+"{"+param.name+"}", param.value.getOrElse(""))
          }
          messageToUse
        }
      } else {
        conformanceManager.getSnapshotDomainParameters(snapshotId.get).map { params =>
          var messageToUse = message
          params.foreach { param =>
            messageToUse = messageToUse.replace(Constants.PlaceholderDomain + "{" + param.paramKey + "}", param.paramValue)
          }
          messageToUse
        }
      }
    } else {
      Future.successful(message)
    }
  }

  private def replaceOrganisationPropertyPlaceholders(message: String, isDemo: Boolean, communityId: Long, organisationId: Option[Long], snapshotId: Option[Long]): Future[String] = {
    if (message.contains(Constants.PlaceholderOrganisation+"{")) {
      // We are referring to organisation parameters.
      if (isDemo) {
        communityManager.getOrganisationParameters(communityId, Some(true), onlyPublic = false).map { params =>
          var messageToUse = message
          params.foreach { param =>
            messageToUse = messageToUse.replace(Constants.PlaceholderOrganisation+"{"+param.testKey+"}", param.testKey)
          }
          messageToUse
        }
      } else if (organisationId.isDefined) {
        if (snapshotId.isEmpty) {
          organizationManager.getOrganisationParameterValues(organisationId.get, Some(true)).map { params =>
            var messageToUse = message
            params.foreach { param =>
              messageToUse = messageToUse.replace(Constants.PlaceholderOrganisation+"{"+param.parameter.testKey+"}", param.value.map(_.value).getOrElse(""))
            }
            messageToUse
          }
        } else {
          conformanceManager.getSnapshotOrganisationProperties(snapshotId.get, organisationId.get).map { params =>
            var messageToUse = message
            params.foreach { param =>
              messageToUse = messageToUse.replace(Constants.PlaceholderOrganisation+"{"+param.propertyKey+"}", param.propertyValue)
            }
            messageToUse
          }
        }
      } else {
        Future(message)
      }
    } else {
      Future(message)
    }
  }

  private def replaceSystemPropertyPlaceholders(message: String, isDemo: Boolean, communityId: Long, systemId: Option[Long], snapshotId: Option[Long]): Future[String] = {
    if (message.contains(Constants.PlaceholderSystem+"{")) {
      // We are referring to system parameters.
      if (isDemo) {
        communityManager.getSystemParameters(communityId, Some(true), onlyPublic = false).map { params =>
          var messageToUse = message
          params.foreach { param =>
            messageToUse = messageToUse.replace(Constants.PlaceholderSystem+"{"+param.testKey+"}", param.testKey)
          }
          messageToUse
        }
      } else if (systemId.isDefined) {
        if (snapshotId.isEmpty) {
          systemManager.getSystemParameterValues(systemId.get, Some(true)).map { params =>
            var messageToUse = message
            params.foreach { param =>
              messageToUse = messageToUse.replace(Constants.PlaceholderSystem+"{"+param.parameter.testKey+"}", param.value.map(_.value).getOrElse(""))
            }
            messageToUse
          }
        } else {
          conformanceManager.getSnapshotSystemProperties(snapshotId.get, systemId.get).map { properties =>
            var messageToUse = message
            properties.foreach { param =>
              messageToUse = messageToUse.replace(Constants.PlaceholderSystem+"{"+param.propertyKey+"}", param.propertyValue)
            }
            messageToUse
          }
        }
      } else {
        Future.successful(message)
      }
    } else {
      Future.successful(message)
    }
  }

  private def replaceSimplePlaceholders(message: String, communityId: Long, actor: Option[String], specification: Option[String],
                                        option: Option[String], group: Option[String], domain: Option[String],
                                        organisation: Option[String], system: Option[String], snapshotId: Option[Long], language: Option[String]): Future[String] = {
    for {
      messageToUse <- {
        var messageToUse = message
        if (actor.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderActor, actor.get)
        if (domain.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderDomain, domain.get)
        if (organisation.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderOrganisation, organisation.get)
        if (option.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderSpecificationGroupOption, option.get)
        if (group.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderSpecificationGroup, group.get)
        if (specification.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderSpecification, specification.get)
        if (system.isDefined) messageToUse = messageToUse.replace(Constants.PlaceholderSystem, system.get)
        Future.successful(messageToUse)
      }
      messageToUse <- {
        if (messageToUse.contains(Constants.PlaceholderSnapshot)) {
          conformanceManager.getPublicSnapshotLabel(communityId, snapshotId, language).map { snapshotLabel =>
            messageToUse.replace(Constants.PlaceholderSnapshot, snapshotLabel.getOrElse(""))
          }
        } else {
          Future.successful(messageToUse)
        }
      }
    } yield messageToUse
  }

  private def getBadgeListPlaceholders(message: String): List[BadgeListPlaceholderInfo] = {
    val placeholders = new ListBuffer[BadgeListPlaceholderInfo]
    val matches = PLACEHOLDER_BADGE_LIST_REGEXP.matcher(message).results().collect(Collectors.toList())
    matches.forEach { result =>
      placeholders += BadgeListPlaceholderInfo(result.group(1), result.group(2) == "horizontal", Option(result.group(3)).map(_.toInt))
    }
    placeholders.toList
  }

  private def getBadgePlaceholders(message: String, indexedBadges: Boolean): List[BadgePlaceholderInfo] = {
    val placeholders = new ListBuffer[BadgePlaceholderInfo]
    if (indexedBadges) {
      val matches = PLACEHOLDER_BADGE_REGEXP.matcher(message).results().collect(Collectors.toList())
      matches.forEach { result =>
        placeholders += BadgePlaceholderInfo(result.group(1), Option(result.group(2)).map(_.toShort), Option(result.group(3)).map(_.toInt))
      }
    } else {
      val matches = PLACEHOLDER_BADGE_WITHOUT_INDEX_REGEXP.matcher(message).results().collect(Collectors.toList())
      matches.forEach { result =>
        placeholders += BadgePlaceholderInfo(result.group(1), None, Option(result.group(2)).map(_.toInt))
      }
    }
    placeholders.toList
  }

  private def replaceBadgePlaceholder(message: String, placeholderInfo: BadgePlaceholderInfo, isDemo: Boolean, specificationId: Option[Long], actorId: Option[Long], snapshotId: Option[Long], status: String, useActualInDemo: Boolean, useUrlPlaceholders: Boolean, systemId: Option[Long]): String = {
    var messageToUse = message
    var imagePath: Option[String] = None
    if (isDemo) {
      var badge: Option[File] = None
      if (useActualInDemo && specificationId.isDefined && actorId.isDefined) {
        badge = repositoryUtils.getConformanceBadge(specificationId.get, actorId, snapshotId, status, exactMatch = false, forReport = true)
      }
      if (badge.isEmpty) {
        imagePath = Some("classpath:reports/images/demo-badge.png")
      } else {
        imagePath = Some(badge.get.toURI.toString)
      }
    } else if (specificationId.isDefined && actorId.isDefined) {
      val badge = repositoryUtils.getConformanceBadge(specificationId.get, actorId, snapshotId, status, exactMatch = false, forReport = true)
      if (useUrlPlaceholders) {
        // This is a placeholder for a preview by the frontend. We create this as a placeholder with all information needed to create the image URL.
        if (systemId.isDefined && specificationId.isDefined && actorId.isDefined && badge.isDefined) {
          imagePath = Some("$com.gitb.placeholder.BadgeUrl{%s|%s|%s|%s|%s}".formatted(status, systemId.get, specificationId.get, actorId.get, snapshotId.getOrElse(0L)))
        } else {
          imagePath = None
        }
      } else {
        imagePath = badge.map(_.toURI.toString)
      }
    }
    if (imagePath.isDefined) {
      if (placeholderInfo.width.isDefined) {
        // With specific width.
        messageToUse = messageToUse.replace(placeholderInfo.placeholder, "<img width=\"%s\" src=\"%s\"/>".formatted(placeholderInfo.width.get, imagePath.get))
      } else {
        // With original image width.
        messageToUse = messageToUse.replace(placeholderInfo.placeholder, "<img src=\"%s\"/>".formatted(imagePath.get))
      }
    }
    messageToUse
  }

  private def replaceBadgeListPlaceholders(message: String, isDemo: Boolean, data: ConformanceData, snapshotId: Option[Long], useUrlPlaceholders: Boolean): String = {
    var messageToUse = message
    val placeholders = getBadgeListPlaceholders(message)
    val placeholdersToProcess = new ListBuffer[(BadgePlaceholderInfo, ConformanceStatementData)]
    val statements = data.getConformanceStatements()
    if (!statements.isEmpty) {
      placeholders.foreach { placeholder =>
        // Additions: 1: before all, 2: before each, 3: after each, 4: after all
        val additions = if (placeholder.horizontal) {
          ("<tr>", "", "", "</tr>")
        } else {
          ("", "<tr>", "</tr>", "")
        }
        val placeholderTable = new StringBuilder()
        placeholderTable.append("<table style='margin-left:auto;margin-right:auto'>")
        placeholderTable.append(additions._1)
        var index = 0
        statements.forEach { statement =>
          val badge = repositoryUtils.getConformanceBadge(statement.getSpecificationId, Some(statement.getActorId), snapshotId, statement.getOverallStatus, exactMatch = false, forReport = true)
          if (badge.isDefined) {
            // When generating a badge list we will only include badges for the specifications/actors that have a badge configured.
            val placeholderText = Constants.PlaceholderBadge+"{"+index+placeholder.width.map("|"+_).getOrElse("")+"}"
            placeholderTable
              .append(additions._2)
              .append("<td class='placeholder-badge-td'>")
              .append(placeholderText)
              .append("</td>")
              .append(additions._3)
            placeholdersToProcess.addOne((BadgePlaceholderInfo(placeholderText, Some(index.toShort), placeholder.width), statement))
          }
          index += 1
        }
        placeholderTable.append(additions._4)
        placeholderTable.append("</table>")
        messageToUse = messageToUse.replace(placeholder.placeholder, placeholderTable)
      }
    }
    placeholdersToProcess.foreach { placeholderInfo =>
      messageToUse = replaceBadgePlaceholder(messageToUse, placeholderInfo._1, isDemo, Some(placeholderInfo._2.getSpecificationId), Some(placeholderInfo._2.getActorId), snapshotId, placeholderInfo._2.getOverallStatus, useActualInDemo = false, useUrlPlaceholders, data.systemId)
    }
    messageToUse
  }

  private def replaceBadgePlaceholdersByIndex(message: String, isDemo: Boolean, data: ConformanceData, snapshotId: Option[Long], useUrlPlaceholders: Boolean): String = {
    var messageToUse = message
    val statements = data.getConformanceStatements()
    val statementSize = statements.size()
    getBadgePlaceholders(message, indexedBadges = true).filter(_.index.isDefined).foreach { indexedPlaceholder =>
      // Get the statement for the given index.
      val statement = if (statementSize > indexedPlaceholder.index.get) {
        Option(statements.get(indexedPlaceholder.index.get))
      } else {
        None
      }
      if (statement.isDefined) {
        messageToUse = replaceBadgePlaceholder(messageToUse, indexedPlaceholder, isDemo, Some(statement.get.getSpecificationId), Some(statement.get.getActorId), snapshotId, statement.get.getOverallStatus, useActualInDemo = false, useUrlPlaceholders, Some(statement.get.getSystemId))
      } else if (isDemo) {
        // A conformance statement at the given index was not found. If this is a demo report then replace it with the demo badge.
        messageToUse = replaceBadgePlaceholder(messageToUse, indexedPlaceholder, isDemo, None, None, snapshotId, data.overallResult, useActualInDemo = false, useUrlPlaceholders = false, None)
      }
    }
    messageToUse
  }

  private def getDateFormatter(format: String): Option[DateTimeFormatter] = {
      try {
        Some(DateTimeFormatter.ofPattern(format).withZone(Configurations.TIME_ZONE))
      } catch {
        case e: Exception =>
          LOGGER.warn("Invalid date format {}", format, e)
          None
      }
  }

  private def replaceDatePlaceholder(message: String, dateValue: Option[Date], placeHolderPattern: Pattern): String = {
    var messageToUse = message
    val matches = placeHolderPattern.matcher(message).results().collect(Collectors.toList())
    if (matches.size() > 0) {
      if (dateValue.isDefined) {
        matches.forEach { result =>
          val textToSet = getDateFormatter(result.group(2)).map(_.format(dateValue.get.toInstant)).getOrElse("")
          messageToUse = message.replace(result.group(1), textToSet)
        }
      } else {
        matches.forEach { result =>
          messageToUse = message.replace(result.group(1), "")
        }
      }
    }
    messageToUse
  }

  private def replaceBadgePlaceholders(message: String, isDemo: Boolean, specificationId: Option[Long], actorId: Option[Long], snapshotId: Option[Long], overallStatus: String, useUrlPlaceholders: Boolean, systemId: Option[Long]): String = {
    var messageToUse = message
    // Replace badge placeholders
    val placeholders = getBadgePlaceholders(message, indexedBadges = false)
    placeholders.filter(p => p.width.isDefined).foreach { placeholderInfo =>
      messageToUse = replaceBadgePlaceholder(messageToUse, placeholderInfo, isDemo, specificationId, actorId, snapshotId, overallStatus, useActualInDemo = false, useUrlPlaceholders, systemId)
    }
    placeholders.filter(p => p.width.isEmpty).foreach { placeholderInfo =>
      messageToUse = replaceBadgePlaceholder(messageToUse, placeholderInfo, isDemo, specificationId, actorId, snapshotId, overallStatus, useActualInDemo = false, useUrlPlaceholders, systemId)
    }
    messageToUse
  }

  private def replaceBadgePreviewUrls(message: String, snapshotId: Option[Long]): String = {
    // Replace badge preview URLs. This applies if an administrator is previewing a certificate message in which case the badge placeholders have been replaced with preview URLs. Note that
    // as IDs are provided directly here we need to ensure that they are valid for the requester.
    // URL format is: /badgereportpreview/:status/:systemId/:specId/:actorId/:snapshotId
    val badgeMap = new mutable.HashMap[String, String]()
    val matches = BADGE_PREVIEW_URL_REGEXP.matcher(message).results().collect(Collectors.toList())
    matches.forEach { result =>
      if (result.groupCount() >= 5) {
        val badgeUrl = result.group(1)
        val status = result.group(2)
        val specificationId = result.group(4).toLong
        val actorId = result.group(5).toLong
        val badgePath = repositoryUtils.getConformanceBadge(specificationId, Some(actorId), snapshotId, status, exactMatch = false, forReport = true).map(_.toURI.toString)
        if (badgePath.isDefined) {
          badgeMap += (badgeUrl -> badgePath.get)
        }
      }
    }
    var messageToUse = message
    badgeMap.foreach { entry =>
      messageToUse = messageToUse.replace(entry._1, entry._2)
    }
    messageToUse
  }

  private def toConformanceItems(items: Iterable[ConformanceStatementItem], parentItem: Option[ConformanceItem], reportData: ReportData): util.List[ConformanceItem] = {
    val newItems = new util.ArrayList[ConformanceItem]
    items.foreach { item =>
      val newItem = toConformanceItem(item, reportData)
      if (item.actorToShow || parentItem.isEmpty) {
        if (item.itemType == ConformanceStatementItemType.DOMAIN && reportData.skipDomain) {
          // Skip the domain and include the children directly.
          newItems.addAll(newItem.getItems)
        } else {
          newItems.add(newItem)
        }
      } else {
        // This is a hidden actor under a parent item - add all details to the parent.
        parentItem.get.setOverallStatus(newItem.getOverallStatus)
        parentItem.get.setData(newItem.getData)
      }
    }
    newItems
  }

  private def toConformanceItem(item: ConformanceStatementItem, reportData: ReportData): ConformanceItem  = {
    val newItem = new ConformanceItem
    newItem.setName(item.name)
    newItem.setDescription(item.description.orNull)
    newItem.setReportMetadata(item.reportMetadata.orNull)
    /*
     * Record names of conformance items before we iterate children. Like this e.g. a spec will always have the name of its domain and group.
     * The only case where we will use these names is when we record the results at leaf level in which case we'll have everything available.
     */
    if (item.itemType == ConformanceStatementItemType.DOMAIN) {
      reportData.domainName = Some(newItem.getName)
      reportData.domainDescription = Option(newItem.getDescription)
      reportData.domainReportMetadata = Option(newItem.getReportMetadata)
    } else if (item.itemType == ConformanceStatementItemType.SPECIFICATION_GROUP) {
      reportData.groupName = Some(newItem.getName)
      reportData.groupDescription = Option(newItem.getDescription)
      reportData.groupReportMetadata = Option(newItem.getReportMetadata)
    } else if (item.itemType == ConformanceStatementItemType.SPECIFICATION) {
      reportData.specName = Some(newItem.getName)
      reportData.specDescription = Option(newItem.getDescription)
      reportData.specReportMetadata = Option(newItem.getReportMetadata)
    } else if (item.itemType == ConformanceStatementItemType.ACTOR) {
      reportData.actorName = Some(newItem.getName)
      reportData.actorDescription = Option(newItem.getDescription)
      reportData.actorReportMetadata = Option(newItem.getReportMetadata)
    }
    if (item.items.isDefined) {
      val children = toConformanceItems(item.items.get, Some(newItem), reportData)
      if (!children.isEmpty) {
        newItem.setItems(children)
        // The status may already be set in toConformanceItems() if all children were hidden.
        val counters = new Counters(0, 0, 0)
        children.forEach { child =>
          val childStatus = TestResultStatus.withName(child.getOverallStatus)
          if (childStatus == TestResultStatus.SUCCESS) {
            counters.successes += 1
          } else if (childStatus == TestResultStatus.FAILURE) {
            counters.failures += 1
          } else {
            counters.other += 1
          }
        }
        newItem.setOverallStatus(counters.resultStatus())
      }
    } else if (item.results.isDefined) {
      val counters = new Counters(item.results.get.completedTests, item.results.get.failedTests, item.results.get.undefinedTests)
      val countersToConsider = new Counters(item.results.get.completedTestsToConsider, item.results.get.failedTestsToConsider, item.results.get.undefinedTestsToConsider)
      val countersOptional = new Counters(item.results.get.completedOptionalTests, item.results.get.failedOptionalTests, item.results.get.undefinedOptionalTests)
      newItem.setOverallStatus(countersToConsider.resultStatus())
      newItem.setData(new ConformanceStatementData())
      newItem.getData.setOverallStatus(newItem.getOverallStatus)
      if (item.itemType == ConformanceStatementItemType.ACTOR) {
        newItem.getData.setActorId(item.id)
      }
      // Set counters
      newItem.getData.setCompletedTests(countersToConsider.successes.toInt)
      newItem.getData.setFailedTests(countersToConsider.failures.toInt)
      newItem.getData.setUndefinedTests(countersToConsider.other.toInt)
      newItem.getData.setCompletedTestsIgnored(counters.successes.toInt - countersToConsider.successes.toInt + countersOptional.successes.toInt)
      newItem.getData.setFailedTestsIgnored(counters.failures.toInt - countersToConsider.failures.toInt + countersOptional.failures.toInt)
      newItem.getData.setUndefinedTestsIgnored(counters.other.toInt - countersToConsider.other.toInt + countersOptional.other.toInt)
      // Set context
      newItem.getData.setTestDomain(reportData.domainName.orNull)
      newItem.getData.setTestDomainDescription(reportData.domainDescription.orNull)
      newItem.getData.setTestDomainReportMetadata(reportData.domainReportMetadata.orNull)
      newItem.getData.setTestSpecificationGroup(reportData.groupName.orNull)
      newItem.getData.setTestSpecificationGroupDescription(reportData.groupDescription.orNull)
      newItem.getData.setTestSpecificationGroupReportMetadata(reportData.groupReportMetadata.orNull)
      newItem.getData.setTestSpecification(reportData.specName.orNull)
      newItem.getData.setTestSpecificationDescription(reportData.specDescription.orNull)
      newItem.getData.setTestSpecificationReportMetadata(reportData.specReportMetadata.orNull)
      if (item.itemType == ConformanceStatementItemType.ACTOR && item.actorToShow) {
        newItem.getData.setTestActor(reportData.actorName.orNull)
      }
      newItem.getData.setTestActorInternal(reportData.actorName.orNull)
      newItem.getData.setTestActorDescription(reportData.actorDescription.orNull)
      newItem.getData.setTestActorReportMetadata(reportData.actorReportMetadata.orNull)
      if (item.results.get.testSuites.isDefined) {
        newItem.getData.setTestSuites(new util.ArrayList[com.gitb.reports.dto.TestSuiteOverview]())
        item.results.get.testSuites.get.foreach { testSuite =>
          val testSuiteOverview = new com.gitb.reports.dto.TestSuiteOverview()
          newItem.getData.getTestSuites.add(testSuiteOverview)
          testSuiteOverview.setTestSuiteId(testSuite.id)
          testSuiteOverview.setOverallStatus(testSuite.result.value())
          testSuiteOverview.setTestSuiteName(testSuite.name)
          testSuiteOverview.setTestSuiteDescription(testSuite.description.orNull)
          testSuiteOverview.setVersion(testSuite.version.orNull)
          testSuiteOverview.setSpecReference(testSuite.specReference.orNull)
          testSuiteOverview.setSpecLink(testSuite.specLink.orNull)
          testSuiteOverview.setSpecDescription(testSuite.specDescription.orNull)
          val groupMap = new mutable.HashMap[Long, String] // Group ID to group identifier
          if (testSuite.testCaseGroups.nonEmpty) {
            testSuiteOverview.setTestCaseGroups(new util.ArrayList[com.gitb.reports.dto.TestCaseGroup]())
            testSuite.testCaseGroups.foreach { group =>
              val testCaseGroup = new com.gitb.reports.dto.TestCaseGroup()
              testSuiteOverview.getTestCaseGroups.add(testCaseGroup)
              testCaseGroup.setId(group.identifier)
              testCaseGroup.setName(group.name.orNull)
              testCaseGroup.setDescription(group.description.orNull)
              groupMap += (group.id -> group.identifier)
            }
          }
          testSuiteOverview.setTestCases(new util.ArrayList[com.gitb.reports.dto.TestCaseOverview]())
          testSuite.testCases.foreach { testCase =>
            val testCaseOverview = new com.gitb.reports.dto.TestCaseOverview()
            testSuiteOverview.getTestCases.add(testCaseOverview)
            testCaseOverview.setGroup(testCase.group.flatMap(groupMap.get).orNull)
            testCaseOverview.setTestName(testCase.name)
            testCaseOverview.setReportResult(testCase.result.value())
            testCaseOverview.setEndTimeInternal(testCase.updateTime.orNull)
            testCaseOverview.setTestName(testCase.name)
            testCaseOverview.setTestDescription(testCase.description.orNull)
            testCaseOverview.setVersion(testCase.version.orNull)
            testCaseOverview.setSpecReference(testCase.specReference.orNull)
            testCaseOverview.setSpecLink(testCase.specLink.orNull)
            testCaseOverview.setSpecDescription(testCase.specDescription.orNull)
            testCaseOverview.setOptional(testCase.optional)
            testCaseOverview.setDisabled(testCase.disabled)
            testCaseOverview.setSessionId(testCase.sessionId.orNull)
            testCase.outputMessage.foreach { msgs =>
              testCaseOverview.setOutputMessages(new util.ArrayList())
              msgs.split('\n').foreach { msg =>
                testCaseOverview.getOutputMessages.add(msg)
              }
            }
            if (testCase.tags.isDefined) {
              testCaseOverview.setTags(parseTestCaseTags(testCase.tags.get))
            }
          }
        }
      }
    }
    newItem
  }

  /**
   * Set the execution information of a test case's overview page: the session, its times and the overview of its executed steps.
   * In a demo report (preview) a sample session is generated, otherwise the information comes from the recorded session
   * (a placeholder is set if there is none).
   */
  private def populateTestCaseExecution(testCaseOverview: com.gitb.reports.dto.TestCaseOverview, sessionId: Option[String], testResultMap: Option[Map[String, (models.TestResult, String)]], specs: ReportSpecs, isDemo: Boolean, language: String): Unit = {
    if (isDemo) {
      testCaseOverview.setSessionId(UUID.randomUUID().toString)
      testCaseOverview.setStartTime(TimeUtil.formatDateTime(Calendar.getInstance().getTime))
      testCaseOverview.setEndTime(testCaseOverview.getStartTime)
      Seq("report.sample.stepSendMessage", "report.sample.stepValidateMessage", "report.sample.stepReturnResponse").zipWithIndex.foreach { case (descriptionKey, index) =>
        val step = createSimpleDemoSuccessStep(Some((index + 1).toString), None, language)
        testCaseOverview.getSteps.add(ReportGenerator.getInstance().fromTestStepReportType(step.getReport, reportText(language, "report.step.titleWithDescription", "number" -> (index + 1), "description" -> reportText(language, descriptionKey)), specs))
      }
    } else if (sessionId.exists(session => testResultMap.exists(_.contains(session)))) {
      val testResult = testResultMap.get(sessionId.get)
      testCaseOverview.setSessionId(sessionId.get)
      testCaseOverview.setStartTime(TimeUtil.formatDateTime(testResult._1.startTime))
      if (testResult._1.endTime.isDefined) {
        testCaseOverview.setEndTime(TimeUtil.formatDateTime(testResult._1.endTime.get))
      }
      val testcasePresentation = XMLUtils.unmarshal(classOf[TestCase], new StreamSource(new StringReader(testResult._2)))
      val sessionFolderInfo = repositoryUtils.getPathForTestSessionObj(sessionId.get, Some(testResult._1.startTime), isExpected = true)
      try {
        val list = testCaseReportProducer.getListOfTestSteps(testcasePresentation, sessionFolderInfo.path.toFile, language)
        // The specs are used synchronously here for one session at a time.
        specs.withFileReferenceResolver(reportHelper.sessionFileReferenceResolver(sessionFolderInfo.path))
        for (stepReport <- list) {
          testCaseOverview.getSteps.add(ReportGenerator.getInstance().fromTestStepReportType(stepReport.getWrapped, stepReport.getTitle, specs))
        }
        if (testCaseOverview.getSteps.isEmpty) {
          testCaseOverview.setSteps(null)
        }
      } finally {
        if (sessionFolderInfo.archived) {
          FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
        }
      }
    } else {
      testCaseOverview.setSessionId("-")
      testCaseOverview.setStartTime("-")
      testCaseOverview.setEndTime("-")
      testCaseOverview.setSteps(null)
    }
  }

  private def parseTestCaseTags(tags: String): util.List[com.gitb.reports.dto.TestCaseOverview.Tag] = {
    val parsedTags = JsonUtil.parseJsTags(tags).map(x => new com.gitb.reports.dto.TestCaseOverview.Tag(x.name, x.description.orNull, x.foreground.getOrElse("#777777"), x.background.getOrElse("#FFFFFF")))
    new util.ArrayList(parsedTags.asJavaCollection)
  }

  private def createDemoDataForConformanceStatementReport(labels: Map[Short, CommunityLabels], language: String): List[ConformanceStatementFull] = {
    val conformanceInfo = new ListBuffer[ConformanceStatementFull]
    conformanceInfo += getSampleConformanceStatement(addPrefixes = false, 1, 1, labels, 0L, 0L, 0L, 0L, language)
    conformanceInfo += getSampleConformanceStatement(addPrefixes = false, 1, 2, labels, 0L, 0L, 0L, 0L, language)
    conformanceInfo += getSampleConformanceStatement(addPrefixes = false, 1, 3, labels, 0L, 0L, 0L, 0L, language)
    conformanceInfo += getSampleConformanceStatement(addPrefixes = false, 1, 4, labels, 0L, 0L, 0L, 0L, language)
    conformanceInfo += getSampleConformanceStatement(addPrefixes = false, 1, 5, labels, 0L, 0L, 0L, 0L, language)
    conformanceInfo.toList
  }

  def generateDemoConformanceStatementReportInXML(reportPath: Path, transformer: Option[Path], addTestCases: Boolean, communityId: Long, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      report <- {
        val conformanceInfo = createDemoDataForConformanceStatementReport(labels, language)
        generateConformanceStatementReportInXML(reportPath, transformer, addTestCases, conformanceInfo, isDemo = true, language)
      }
    } yield report
  }

  /**
   * Generates the report and returns, alongside the report path, the resolved system/actor/community identifiers
   * (so that callers can determine the file name to use without a further lookup of the API keys).
   */
  def generateConformanceStatementReportViaApi(reportPath: Path, organisationKey: String, systemKey: String, actorKey: String, snapshotKey: Option[String], contentType: String, language: String): Future[ReportFileInfo] = {
    DB.run(
      for {
        // Load statement IDs.
        statementIds <- apiHelper.getStatementIdsForApiKeys(organisationKey, Some(systemKey), Some(actorKey), snapshotKey, None, None)
        // Check that snapshot key was correct.
        _ <- if (snapshotKey.isDefined && statementIds.snapshotId.isEmpty) {
          throw AutomationApiException(ErrorCodes.API_SNAPSHOT_DOES_NOT_EXIST, "Unable to find conformance snapshot based on provided API key")
        } else {
          DBIO.successful(())
        }
        // Check to see if statement already exists
        statementExists <- if (statementIds.snapshotId.isEmpty) {
          PersistenceSchema.systemImplementsActors
          .filter(_.systemId === statementIds.systemId)
          .filter(_.actorId === statementIds.actorId)
          .exists
          .result
        } else {
          PersistenceSchema.conformanceSnapshotResults
            .join(PersistenceSchema.conformanceSnapshots).on(_.snapshotId === _.id)
            .filter(_._1.systemId === statementIds.systemId)
            .filter(_._1.actorId === statementIds.actorId)
            .filter(_._1.organisationId === statementIds.organisationId)
            .filter(_._2.community === statementIds.communityId)
            .filter(_._2.id === statementIds.snapshotId.get)
            .exists
            .result
        }
        _ <- {
          if (statementExists) {
            DBIO.successful(())
          } else {
            throw AutomationApiException(ErrorCodes.API_STATEMENT_DOES_NOT_EXIST, "Unable to find conformance statement based on provided API keys")
          }
        }
      } yield statementIds
    ).flatMap { idsForReport =>
      if (contentType == Constants.MimeTypePDF) {
        getReportLabels(idsForReport.communityId, language).flatMap { labels =>
          generateConformanceStatementReport(reportPath, addTestCases = true, idsForReport.actorId, idsForReport.systemId, labels, idsForReport.communityId, idsForReport.snapshotId, language)
        }
      } else {
        generateConformanceStatementReportInXML(reportPath, addTestCases = true, idsForReport.actorId, idsForReport.systemId, idsForReport.communityId, idsForReport.snapshotId, language)
      }
    }
  }

  def generateConformanceStatementReportInXML(reportPath: Path, addTestCases: Boolean, actorId: Long, systemId: Long, communityId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    for {
      conformanceInfo <- conformanceManager.getConformanceStatementsResultBuilder(None, None, None, Some(List(actorId)), None, None, Some(List(systemId)), None, None, None, None, snapshotId, prefixSpecificationNameWithGroup = false).flatMap(x => conformanceManager.translateStatements(x.getDetails(None), snapshotId, language))
      conformanceData = conformanceInfo.head
      fileNameOverride <- getReportSettings(communityId, ReportType.ConformanceStatementReport).map(_.fileNameExpression)
      displayActor <- {
        if (needsConformanceTarget(ReportType.ConformanceStatementReport, fileNameOverride)) {
          resolveDisplayActor(conformanceData, snapshotId, isDemo = false)
        } else {
          Future.successful(false)
        }
      }
      report <- {
        val transformer = repositoryUtils.getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementReport)
        generateConformanceStatementReportInXML(reportPath, transformer, addTestCases, conformanceInfo, isDemo = false, language)
      }
    } yield ReportFileInfo(report, resolveReportFileName(ReportType.ConformanceStatementReport, fileNameOverride, statementReportNameContext(conformanceData, displayActor), "xml"))
  }

  private def getPartyDefinitionForXmlReport(organisationId: Long, organisationName: String, systemId: Long, systemName: String, systemVersion: Option[String], systemDescription: Option[String], communityId: Long, isDemo: Boolean): Future[PartyDefinition] = {
    for {
      organisationProperties <- {
        if (isDemo) {
          communityManager.getSimpleOrganisationParameters(communityId, Some(true)).map { params =>
            params.map { param =>
              val property = new PartyProperty
              property.setName(param.testKey)
              property.setValue("Value for "+param.testKey)
              property
            }
          }
        } else {
          organizationManager.getOrganisationParameterValues(organisationId, Some(true), Some(true)).map { params =>
            params.filter(_.value.isDefined).map { param =>
              val property = new PartyProperty
              property.setName(param.parameter.testKey)
              property.setValue(param.value.get.value)
              property
            }
          }
        }
      }
      systemProperties <- {
        if (isDemo) {
          communityManager.getSimpleSystemParameters(communityId, Some(true)).map { params =>
            params.map { param =>
              val property = new PartyProperty
              property.setName(param.testKey)
              property.setValue("Value for "+param.testKey)
              property
            }
          }
        } else {
          systemManager.getSystemParameterValues(systemId, Some(true), Some(true)).map { params =>
            params.filter(_.value.isDefined).map { param =>
              val property = new PartyProperty
              property.setName(param.parameter.testKey)
              property.setValue(param.value.get.value)
              property
            }
          }
        }
      }
      party <- {
        val party = new PartyDefinition
        party.setOrganisation(new com.gitb.tr.Organisation)
        party.getOrganisation.setName(organisationName)
        if (organisationProperties.nonEmpty) {
          party.getOrganisation.setProperties(new PartyProperties)
          organisationProperties.foreach { property =>
            party.getOrganisation.getProperties.getProperty.add(property)
          }
        }
        party.setSystem(new com.gitb.tr.System)
        party.getSystem.setName(systemName)
        party.getSystem.setVersion(systemVersion.orNull)
        party.getSystem.setDescription(systemDescription.orNull)
        if (systemProperties.nonEmpty) {
          party.getSystem.setProperties(new PartyProperties)
          systemProperties.foreach { property =>
            party.getSystem.getProperties.getProperty.add(property)
          }
        }
        Future.successful(party)
      }
    } yield party
  }

  private def generateConformanceStatementReportInXML(reportPath: Path, transformer: Option[Path], addTestCases: Boolean, conformanceInfo: List[ConformanceStatementFull], isDemo: Boolean, language: String): Future[Path] = {
    // Load the conformance data
    val conformanceData = conformanceInfo.head
    for {
      partyDefinition <- getPartyDefinitionForXmlReport(conformanceData.organizationId, conformanceData.organizationName, conformanceData.systemId, conformanceData.systemName, conformanceData.systemVersion, conformanceData.systemDescription, conformanceData.communityId, isDemo)
      testResultMap <- {
        if (isDemo) {
          Future.successful(None)
        } else {
          testResultManager.getTestResultsForSessions(conformanceInfo.filter(_.sessionId.isDefined).map(_.sessionId.get)).map(Some(_))
        }
      }
      report <- {
        // Build the report
        val report = new ConformanceStatementReportType
        report.setLang(language)
        // Metadata
        report.setMetadata(new com.gitb.tr.ReportMetadata)
        report.getMetadata.setReportTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime)
        report.setStatement(new com.gitb.tr.ConformanceStatement)
        // Definition
        report.getStatement.setDefinition(new ConformanceStatementDefinition)
        report.getStatement.getDefinition.setDomain(new ConformanceItemInformation)
        report.getStatement.getDefinition.getDomain.setName(conformanceData.domainNameFull)
        report.getStatement.getDefinition.getDomain.setDescription(conformanceData.domainDescription.orNull)
        report.getStatement.getDefinition.getDomain.setMetadata(conformanceData.domainReportMetadata.orNull)
        if (conformanceData.specificationGroupNameFull.isDefined) {
          report.getStatement.getDefinition.setSpecificationGroup(new ConformanceItemInformation)
          report.getStatement.getDefinition.getSpecificationGroup.setName(conformanceData.specificationGroupNameFull.orNull)
          report.getStatement.getDefinition.getSpecificationGroup.setDescription(conformanceData.specificationGroupDescription.orNull)
          report.getStatement.getDefinition.getSpecificationGroup.setMetadata(conformanceData.specificationGroupReportMetadata.orNull)
        }
        report.getStatement.getDefinition.setSpecification(new ConformanceItemInformation)
        report.getStatement.getDefinition.getSpecification.setName(conformanceData.specificationNameFull)
        report.getStatement.getDefinition.getSpecification.setDescription(conformanceData.specificationDescription.orNull)
        report.getStatement.getDefinition.getSpecification.setMetadata(conformanceData.specificationReportMetadata.orNull)
        report.getStatement.getDefinition.setActor(new ConformanceItemInformation)
        report.getStatement.getDefinition.getActor.setName(conformanceData.actorFull)
        report.getStatement.getDefinition.getActor.setDescription(conformanceData.actorDescription.orNull)
        report.getStatement.getDefinition.getActor.setMetadata(conformanceData.actorReportMetadata.orNull)
        // Party information
        report.getStatement.getDefinition.setParty(partyDefinition)
        // Test overview
        var failedTests = 0
        var completedTests = 0
        var undefinedTests = 0
        var failedTestsIgnored = 0
        var completedTestsIgnored = 0
        var undefinedTestsIgnored = 0
        var index = 0
        val testMap = new mutable.LinkedHashMap[Long, (com.gitb.tr.TestSuiteOverview, Counters, mutable.LinkedHashMap[Long, (TestCaseGroup, Counters)])]
        if (addTestCases) {
          report.getStatement.setTestDetails(new TestCaseDetails)
        }
        conformanceInfo.foreach { info =>
          val result = TestResultStatus.withName(info.result)
          // Test case
          val testCaseOverview = new com.gitb.tr.TestCaseOverview()
          testCaseOverview.setMetadata(new Metadata)
          testCaseOverview.getMetadata.setName(info.testCaseName.orNull)
          testCaseOverview.getMetadata.setDescription(info.testCaseDescription.orNull)
          testCaseOverview.getMetadata.setVersion(StringUtils.trimToNull(info.testCaseVersion))
          if (info.testCaseSpecReference.isDefined || info.testCaseSpecLink.isDefined || info.testCaseSpecDescription.isDefined) {
            testCaseOverview.getMetadata.setSpecification(new SpecificationInfo)
            if (info.testCaseSpecReference.isDefined) testCaseOverview.getMetadata.getSpecification.setReference(info.testCaseSpecReference.get)
            if (info.testCaseSpecLink.isDefined) testCaseOverview.getMetadata.getSpecification.setLink(info.testCaseSpecLink.get)
            if (info.testCaseSpecDescription.isDefined) testCaseOverview.getMetadata.getSpecification.setDescription(info.testCaseSpecDescription.get)
          }
          if (info.testCaseTags.isDefined) {
            testCaseOverview.getMetadata.setTags(new Tags)
            JsonUtil.parseJsTags(info.testCaseTags.get).map(tag => {
              val tagToExport = new com.gitb.core.Tag
              tagToExport.setName(tag.name)
              tagToExport.setValue(tag.description.orNull)
              tagToExport.setBackground(tag.background.orNull)
              tagToExport.setForeground(tag.foreground.orNull)
              tagToExport
            }).foreach(testCaseOverview.getMetadata.getTags.getTag.add(_))
          }
          testCaseOverview.setGroup(info.testCaseGroupIdentifier.orNull)
          testCaseOverview.setResult(TestResultType.fromValue(info.result))
          testCaseOverview.setLastUpdate(info.updateTime.map(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(_)).orNull)
          val optional = info.testCaseOptional.getOrElse(false)
          if (optional) testCaseOverview.setOptional(optional)
          val disabled = info.testCaseDisabled.getOrElse(false)
          if (disabled) testCaseOverview.setDisabled(disabled)
          // Add test session details
          if (addTestCases && (isDemo || info.sessionId.isDefined)) {
            index += 1
            testCaseOverview.setRef(index.toString)
            val testCaseReport = new TestCaseOverviewReportType
            testCaseReport.setId(testCaseOverview.getRef)
            testCaseReport.setMetadata(testCaseOverview.getMetadata)
            testCaseReport.setResult(testCaseOverview.getResult)
            info.outputMessage.foreach { msgs =>
              msgs.split('\n').foreach { msg =>
                testCaseReport.getMessage.add(msg)
              }
            }
            // Times and steps
            if (isDemo) {
              testCaseReport.setSessionId(UUID.randomUUID().toString)
              testCaseReport.setStartTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime())
              testCaseReport.setEndTime(testCaseReport.getStartTime)
              testCaseReport.setSteps(new TestCaseStepsType)
              testCaseReport.getSteps.getStep.add(createSimpleDemoSuccessStep(Some("1"), Some(testCaseReport.getStartTime), language))
              testCaseReport.getSteps.getStep.add(createSimpleDemoSuccessStep(Some("2"), Some(testCaseReport.getStartTime), language))
              testCaseReport.getSteps.getStep.add(createSimpleDemoSuccessStep(Some("3"), Some(testCaseReport.getStartTime), language))
            } else {
              if (info.sessionId.exists(session => testResultMap.exists(_.contains(session)))) {
                val testResult = testResultMap.get(info.sessionId.get)
                testCaseReport.setSessionId(testResult._1.sessionId)
                testCaseReport.setStartTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testResult._1.startTime))
                testCaseReport.setEndTime(testResult._1.endTime.map(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(_)).orNull)
                // Add test steps
                val testcasePresentation = XMLUtils.unmarshal(classOf[TestCase], new StreamSource(new StringReader(testResult._2)))
                val sessionFolderInfo = repositoryUtils.getPathForTestSessionObj(info.sessionId.get, Some(testResult._1.startTime), isExpected = true)
                try {
                  val list = testCaseReportProducer.getListOfTestSteps(testcasePresentation, sessionFolderInfo.path.toFile, language)
                  if (list.nonEmpty) {
                    testCaseReport.setSteps(new TestCaseStepsType)
                    list.foreach { stepReport =>
                      val report = new TestCaseStepReportType()
                      report.setId(stepReport.getWrapped.getId)
                      report.setDescription(stepReport.getTitle)
                      report.setReport(stepReport.getWrapped)
                      testCaseReport.getSteps.getStep.add(report)
                    }
                  }
                } finally {
                  if (sessionFolderInfo.archived) {
                    FileUtils.deleteQuietly(sessionFolderInfo.path.toFile)
                  }
                }
              }
            }
            report.getStatement.getTestDetails.getTestCase.add(testCaseReport)
          }
          // Test suite
          val testSuiteOverview = testMap.getOrElseUpdate(info.testSuiteId.get, {
            val testSuite = new com.gitb.tr.TestSuiteOverview
            testSuite.setMetadata(new Metadata)
            testSuite.getMetadata.setName(info.testSuiteName.get)
            testSuite.getMetadata.setDescription(info.testSuiteDescription.orNull)
            testSuite.getMetadata.setVersion(StringUtils.trimToNull(info.testSuiteVersion))
            if (info.testSuiteSpecReference.isDefined || info.testSuiteSpecLink.isDefined || info.testSuiteSpecDescription.isDefined) {
              testSuite.getMetadata.setSpecification(new SpecificationInfo)
              if (info.testSuiteSpecReference.isDefined) testSuite.getMetadata.getSpecification.setReference(info.testSuiteSpecReference.get)
              if (info.testSuiteSpecLink.isDefined) testSuite.getMetadata.getSpecification.setLink(info.testSuiteSpecLink.get)
              if (info.testSuiteSpecDescription.isDefined) testSuite.getMetadata.getSpecification.setDescription(info.testSuiteSpecDescription.get)
            }
            testSuite.setResult(TestResultType.UNDEFINED)
            testSuite.setTestCases(new TestCaseOverviews)
            (testSuite, new Counters(0, 0, 0), new mutable.LinkedHashMap[Long, (models.TestCaseGroup, Counters)]())
          })
          // Record the group information
          val group = info.testCaseGroupId.map { _ =>
            models.TestCaseGroup(info.testCaseGroupId.get, info.testCaseGroupIdentifier.get, info.testCaseGroupName, info.testCaseGroupDescription, info.testSuiteId.get)
          }
          if (group.nonEmpty) {
            groupResult(testSuiteOverview._3, group.get)
          }
          // Update the test suite's results.
          if (!info.testCaseDisabled.get) {
            if (info.testCaseOptional.get) {
              if (result == TestResultStatus.SUCCESS) {
                completedTestsIgnored += 1
              } else if (result == TestResultStatus.FAILURE) {
                failedTestsIgnored += 1
              } else {
                undefinedTestsIgnored += 1
              }
            } else {
              // Required test
              if (info.testCaseGroupId.isEmpty) {
                if (result == TestResultStatus.SUCCESS) {
                  completedTests += 1
                  testSuiteOverview._2.successes += 1
                } else if (result == TestResultStatus.FAILURE) {
                  failedTests += 1
                  testSuiteOverview._2.failures += 1
                } else {
                  undefinedTests += 1
                  testSuiteOverview._2.other += 1
                }
              } else {
                if (result == TestResultStatus.SUCCESS) {
                  groupResult(testSuiteOverview._3, group.get).successes += 1
                } else if (result == TestResultStatus.FAILURE) {
                  groupResult(testSuiteOverview._3, group.get).failures += 1
                } else {
                  groupResult(testSuiteOverview._3, group.get).other += 1
                }
              }
            }
          }
          testSuiteOverview._1.getTestCases.getTestCase.add(testCaseOverview)
        }
        if (testMap.nonEmpty) {
          // Set the status of the collected test suites
          testMap.values.foreach { testSuiteInfo =>
            // Process groups
            if (testSuiteInfo._3.nonEmpty) {
              testSuiteInfo._1.setTestCaseGroups(new TestCaseGroups)
              testSuiteInfo._3.values.foreach { group =>
                val reportGroup = new tr.TestCaseGroup
                reportGroup.setId(group._1.identifier)
                reportGroup.setName(group._1.name.orNull)
                reportGroup.setDescription(group._1.description.orNull)
                testSuiteInfo._1.getTestCaseGroups.getGroup.add(reportGroup)
                if (group._2.successes > 0) {
                  completedTests += 1
                  failedTestsIgnored += group._2.failures.toInt
                  undefinedTestsIgnored += group._2.other.toInt
                  testSuiteInfo._2.successes += 1
                } else if (group._2.failures > 0) {
                  failedTests += 1
                  undefinedTestsIgnored += group._2.other.toInt
                  testSuiteInfo._2.failures += 1
                } else if (group._2.other > 0) {
                  undefinedTests += 1
                  testSuiteInfo._2.other += 1
                }
              }
            }
            // Calculate test suite result
            if (testSuiteInfo._2.failures > 0) {
              testSuiteInfo._1.setResult(TestResultType.FAILURE)
            } else if (testSuiteInfo._2.other > 0) {
              testSuiteInfo._1.setResult(TestResultType.UNDEFINED)
            } else if (testSuiteInfo._2.successes > 0) {
              testSuiteInfo._1.setResult(TestResultType.SUCCESS)
            } else {
              testSuiteInfo._1.setResult(TestResultType.UNDEFINED)
            }
          }
          report.getStatement.setTestOverview(new TestSuiteOverviews)
          // Add to overall output
          testMap.values.map(_._1).foreach { testSuite =>
            report.getStatement.getTestOverview.getTestSuite.add(testSuite)
          }
        }
        // Summary
        report.getStatement.setSummary(new ResultSummaryWithIgnoredResults)
        report.getStatement.getSummary.setStatus(TestResultType.UNDEFINED)
        if (failedTests > 0) {
          report.getStatement.getSummary.setStatus(TestResultType.FAILURE)
        } else if (undefinedTests > 0) {
          report.getStatement.getSummary.setStatus(TestResultType.UNDEFINED)
        } else if (completedTests > 0) {
          report.getStatement.getSummary.setStatus(TestResultType.SUCCESS)
        }
        report.getStatement.setLastUpdate(conformanceData.updateTime.map(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(_)).orNull)
        report.getStatement.getSummary.setSucceeded(BigInteger.valueOf(completedTests))
        report.getStatement.getSummary.setFailed(BigInteger.valueOf(failedTests))
        report.getStatement.getSummary.setIncomplete(BigInteger.valueOf(undefinedTests))
        report.getStatement.getSummary.setSucceededIgnored(BigInteger.valueOf(completedTestsIgnored))
        report.getStatement.getSummary.setFailedIgnored(BigInteger.valueOf(failedTestsIgnored))
        report.getStatement.getSummary.setIncompleteIgnored(BigInteger.valueOf(undefinedTestsIgnored))
        // Produce XML report
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeConformanceStatementXmlReport(report, fos)
          fos.flush()
        }
        // Apply XSLT if needed
        applyXsltToReportAndPrettyPrint(reportPath, transformer)
        Future.successful(reportPath)
      }
    } yield report
  }

  private def groupResult(groupMap: mutable.Map[Long, (TestCaseGroup, Counters)], group: TestCaseGroup): Counters = {
    var groupResults = groupMap.get(group.id)
    if (groupResults.isEmpty) {
      groupResults = Some(group, new Counters(0, 0, 0))
      groupMap += (group.id -> groupResults.get)
    }
    groupResults.get._2
  }

  /**
   * Call the custom PDF generation service to produce a PDF from the provided XML report. The language of the report's
   * content is communicated to the service via the Gitb-Locale header (the report XML also records it as xml:lang).
   */
  private def callCustomPdfGenerationService(serviceUri: String, inputXmlPath: Path, outputPdfPath: Path, language: String): Future[Unit] = {
    val task = for {
      request <- {
        Future.successful {
          HttpRequest.newBuilder()
            .header("Content-Type", Constants.MimeTypeXML)
            .header("Accept", Constants.MimeTypePDF)
            .header(Constants.LocaleHeader, language)
            .POST(HttpRequest.BodyPublishers.ofInputStream(() => Files.newInputStream(inputXmlPath)))
            .uri(URI.create(serviceUri))
            .build()
        }
      }
      _ <- {
        val clientBuilder = HttpClient.newBuilder()
          .followRedirects(HttpClient.Redirect.ALWAYS)
        Using.resource(clientBuilder.build()) { client =>
          client.sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).asScala.map { response =>
            if (response.statusCode() >= 400) {
              throw ServiceCallException("PDF generation service call at [%s] returned status [%s]".formatted(serviceUri, response.statusCode()), None,
                Some(response.statusCode()),
                Option(response.headers().firstValue("Content-Type").orElse(null)),
                Option(IOUtils.toString(response.body(), StandardCharsets.UTF_8))
              )
            }
            Using.resource(Files.newOutputStream(outputPdfPath)) { output =>
              Using.resource(response.body()) { input =>
                IOUtils.copy(input, output)
              }
            }
          }
        }
      }
    } yield ()
    task.recover {
      case e: ServiceCallException =>
        throw e
      case e: Exception =>
        throw ServiceCallException("Failed to call custom PDF generation service at [%s]".formatted(serviceUri), Some(e), None, None, None)
    }
  }

  private def applyXsltToReportAndPrettyPrint(reportPath: Path, xsltPath: Option[Path]): Path = {
    if (xsltPath.isDefined) {
      val tempReportPath = reportPath.resolveSibling("temp."+reportPath.getFileName.toString)
      try {
        Using.resource(Files.newInputStream(xsltPath.get)) { xsltStream =>
          Using.resource(Files.newInputStream(reportPath)) { xmlStream =>
            val transformer = XMLUtils.getSecureTransformerFactory.newTransformer(
              new StAXSource(XMLUtils.getSecureXMLInputFactory.createXMLStreamReader(xsltStream))
            )
            transformer.setOutputProperty(OutputKeys.INDENT, "yes")
            transformer.transform(
              new StAXSource(XMLUtils.getSecureXMLInputFactory.createXMLStreamReader(xmlStream)),
              new StreamResult(tempReportPath.toFile))
          }
        }
      } catch {
        case e: TransformerConfigurationException =>
          throw new IllegalArgumentException("An error occurred while preparing the XSLT transformation", e)
        case e: TransformerException =>
          throw new IllegalArgumentException("An error occurred during the XSLT transformation", e)
      }
      Files.move(tempReportPath, reportPath, StandardCopyOption.REPLACE_EXISTING)
    } else {
      XMLUtils.prettyPrintXmlFile(reportPath)
    }
    reportPath
  }

  def generateDemoConformanceStatementReport(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], addTestCases: Boolean, communityId: Long, language: String): Future[Path] = {
    getReportLabels(communityId, language).flatMap { labels =>
      val conformanceInfo = createDemoDataForConformanceStatementReport(labels, language)
      val conformanceData = conformanceInfo.head
      resolveDisplayActor(conformanceData, None, isDemo = true).flatMap { displayActor =>
        for {
          _ <- {
            if (reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)) {
              // Delegate to external service. First create XML report.
              val tempXmlReport = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
              // Generate the XML report and apply stylesheet if defined and needed.
              generateConformanceStatementReportInXML(tempXmlReport, transformer.filter(_ => reportSettings.customPdfsWithCustomXml), addTestCases, conformanceInfo, isDemo = true, language).flatMap { _ =>
                // Call service.
                callCustomPdfGenerationService(reportSettings.customPdfService.get, tempXmlReport, reportPath, language).map { _ =>
                  reportPath
                }
              }.andThen { _ =>
                FileUtils.deleteQuietly(tempXmlReport.toFile)
              }
            } else {
              generateCoreConformanceReport(reportPath, addTestCases, Some(reportText(language, "report.conformanceStatement.title")), addDetails = true, addTestCaseResults = true, addTestStatus = true, addMessage = false, addPageNumbers = true, addOptionalTests = reportSettings.includeOptionalTests, None, conformanceInfo, labels, communityId, None, isDemo = true, displayActor, language)
            }
          }
          // Sign report if needed.
          report <- signReportIfNeeded(reportSettings, reportPath)
        } yield report
      }
    }
  }

  def generateConformanceStatementReport(reportPath: Path, addTestCases: Boolean, actorId: Long, systemId: Long, labels: Map[Short, CommunityLabels], communityId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    generateCoreConformanceReport(reportPath, addTestCases, None, actorId, systemId, labels, communityId, snapshotId, language)
  }

  private def generateCoreConformanceReport(reportPath: Path, addTestCases: Boolean, message: Option[String], actorId: Long, systemId: Long, labels: Map[Short, CommunityLabels], communityId: Long, snapshotId: Option[Long], language: String): Future[ReportFileInfo] = {
    for {
      // Load report data.
      conformanceInfo <- conformanceManager.getConformanceStatementsResultBuilder(None, None, None, Some(List(actorId)), None, None, Some(List(systemId)), None, None, None, None, snapshotId, prefixSpecificationNameWithGroup = false).flatMap(x => conformanceManager.translateStatements(x.getDetails(None), snapshotId, language))
      reportSettings <- getReportSettings(communityId, ReportType.ConformanceStatementReport)
      conformanceData = conformanceInfo.head
      isDelegated = reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)
      displayActor <- {
        // Not needed for content when delegated (the delegate branch never renders the report body locally) -
        // in that case only resolve it if the naming expression actually needs the conformance target.
        if (!isDelegated || needsConformanceTarget(ReportType.ConformanceStatementReport, reportSettings.fileNameExpression)) {
          resolveDisplayActor(conformanceData, snapshotId, isDemo = false)
        } else {
          Future.successful(false)
        }
      }
      _ <- {
        if (isDelegated) {
          // We have a PDF report and need to delegate its generation to an external service. First generate (or retrieve) the XML report.
          var transformer: Option[Path] = None
          if (reportSettings.customPdfsWithCustomXml) {
            transformer = repositoryUtils.getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementReport)
          }
          val xmlReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          generateConformanceStatementReportInXML(xmlReportPath, transformer, addTestCases, conformanceInfo, isDemo = false, language).flatMap { _ =>
            callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlReportPath, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(xmlReportPath.toFile)
          }
        } else {
          generateCoreConformanceReport(reportPath, addTestCases, Some(reportText(language, "report.conformanceStatement.title")), addDetails = true, addTestCaseResults = true, addTestStatus = true, addMessage = false, addPageNumbers = true, addOptionalTests = reportSettings.includeOptionalTests, message, conformanceInfo, labels, communityId, snapshotId, isDemo = false, displayActor, language)
        }
      }
      // Sign report if needed.
      report <- signReportIfNeeded(reportSettings, reportPath)
    } yield ReportFileInfo(report, resolveReportFileName(ReportType.ConformanceStatementReport, reportSettings.fileNameExpression, statementReportNameContext(conformanceData, displayActor), "pdf"))
  }

  private def generateCoreConformanceReport(reportPath: Path, addTestCases: Boolean, title: Option[String], addDetails: Boolean, addTestCaseResults: Boolean, addTestStatus: Boolean, addMessage: Boolean, addPageNumbers: Boolean, addOptionalTests: Boolean, message: Option[String], conformanceInfo: List[ConformanceStatementFull], labels: Map[Short, CommunityLabels], communityId: Long, snapshotId: Option[Long], isDemo: Boolean, displayActor: Boolean, language: String, addTestCaseListing: Boolean = true): Future[Path] = {
    val conformanceData = conformanceInfo.head
    val reportDate = Calendar.getInstance().getTime
    val specs = reportHelper.createReportSpecs(Some(communityId), language)
    for {
      testResultMap <- {
        if (addTestCases) {
          testResultManager.getTestResultsForSessions(conformanceInfo.filter(_.sessionId.isDefined).map(_.sessionId.get)).map(Some(_))
        } else {
          Future.successful(None)
        }
      }
      overview <- {
        val overview = new com.gitb.reports.dto.ConformanceStatementOverview()
        // Labels
        overview.setLabelDomain(communityLabelManager.getLabel(labels, models.Enums.LabelType.Domain))
        overview.setLabelSpecificationGroup(communityLabelManager.getLabel(labels, models.Enums.LabelType.SpecificationGroup))
        overview.setLabelSpecificationInGroup(communityLabelManager.getLabel(labels, models.Enums.LabelType.SpecificationInGroup))
        overview.setLabelSpecification(communityLabelManager.getLabel(labels, models.Enums.LabelType.Specification))
        overview.setLabelActor(communityLabelManager.getLabel(labels, models.Enums.LabelType.Actor))
        overview.setLabelOrganisation(communityLabelManager.getLabel(labels, models.Enums.LabelType.Organisation))
        overview.setLabelSystem(communityLabelManager.getLabel(labels, models.Enums.LabelType.System))

        overview.setIncludeTestCases(addTestCases)
        overview.setIncludeTestCaseListing(addTestCaseListing)
        overview.setTitle(title.orNull)
        overview.setTestDomain(conformanceData.domainNameFull)
        overview.setTestSpecificationGroup(conformanceData.specificationGroupNameFull.orNull)
        overview.setTestSpecification(conformanceData.specificationNameFull)

        if (displayActor) {
          overview.setTestActor(conformanceData.actorFull)
        }

        overview.setOrganisation(conformanceData.organizationName)
        overview.setSystem(conformanceData.systemName)
        overview.setIncludeDetails(addDetails)
        overview.setIncludeMessage(addMessage)
        overview.setIncludePageNumbers(addPageNumbers)

        if (addTestCaseResults) {
          overview.setTestSuites(new util.ArrayList[com.gitb.reports.dto.TestSuiteOverview]())
        }
        var failedTests = 0
        var completedTests = 0
        var undefinedTests = 0
        var failedTestsIgnored = 0
        var completedTestsIgnored = 0
        var undefinedTestsIgnored = 0
        var index = 1
        val testMap = new mutable.LinkedHashMap[Long, (com.gitb.reports.dto.TestSuiteOverview, Counters, mutable.LinkedHashMap[Long, (TestCaseGroup, Counters)])]
        conformanceInfo.foreach { info =>
          val result = TestResultStatus.withName(info.result)
          if (addTestCaseResults) {
            val testCaseOverview = new com.gitb.reports.dto.TestCaseOverview()
            testCaseOverview.setId(index.toString)
            testCaseOverview.setTestName(info.testCaseName.get)
            if (info.testCaseDescription.isDefined) {
              testCaseOverview.setTestDescription(info.testCaseDescription.get)
            } else {
              testCaseOverview.setTestDescription("-")
            }
            testCaseOverview.setGroup(info.testCaseGroupIdentifier.orNull)
            testCaseOverview.setSpecReference(info.testCaseSpecReference.orNull)
            testCaseOverview.setSpecDescription(info.testCaseSpecDescription.orNull)
            testCaseOverview.setSpecLink(info.testCaseSpecLink.orNull)
            testCaseOverview.setReportResult(info.result)
            info.outputMessage.foreach { msgs =>
              testCaseOverview.setOutputMessages(new util.ArrayList())
              msgs.split('\n').foreach { msg =>
                testCaseOverview.getOutputMessages.add(msg)
              }
            }
            testCaseOverview.setOptional(info.testCaseOptional.get)
            testCaseOverview.setDisabled(info.testCaseDisabled.get)
            if (info.testCaseTags.isDefined) {
              testCaseOverview.setTags(parseTestCaseTags(info.testCaseTags.get))
            }
            if (addTestCases) {
              testCaseOverview.setTitle(reportText(language, "report.conformanceStatement.testCaseReportTitle", "index" -> index))
              testCaseOverview.setOrganisation(info.organizationName)
              testCaseOverview.setSystem(info.systemName)
              testCaseOverview.setTestDomain(info.domainNameFull)
              testCaseOverview.setTestSpecification(info.specificationNameFull)
              testCaseOverview.setTestActor(info.actorFull)
              populateTestCaseExecution(testCaseOverview, info.sessionId, testResultMap, specs, isDemo, language)
            }
            val testSuiteOverview = testMap.getOrElseUpdate(info.testSuiteId.get, {
              val testSuite = new com.gitb.reports.dto.TestSuiteOverview
              testSuite.setTestSuiteId(info.testSuiteId.get)
              testSuite.setTestSuiteName(info.testSuiteName.get)
              testSuite.setTestSuiteDescription(info.testSuiteDescription.orNull)
              testSuite.setSpecReference(info.testSuiteSpecReference.orNull)
              testSuite.setSpecDescription(info.testSuiteSpecDescription.orNull)
              testSuite.setSpecLink(info.testSuiteSpecLink.orNull)
              testSuite.setOverallStatus("UNDEFINED")
              testSuite.setTestCases(new util.ArrayList[com.gitb.reports.dto.TestCaseOverview]())
              (testSuite, new Counters(0, 0, 0), new mutable.LinkedHashMap[Long, (models.TestCaseGroup, Counters)]())
            })
            // Record the group information
            val group = info.testCaseGroupId.map { _ =>
              models.TestCaseGroup(info.testCaseGroupId.get, info.testCaseGroupIdentifier.get, info.testCaseGroupName, info.testCaseGroupDescription, info.testSuiteId.get)
            }
            if (group.nonEmpty) {
              groupResult(testSuiteOverview._3, group.get)
            }
            // Update the test suite's results.
            if (!info.testCaseDisabled.get) {
              if (info.testCaseOptional.get) {
                if (result == TestResultStatus.SUCCESS) {
                  completedTestsIgnored += 1
                } else if (result == TestResultStatus.FAILURE) {
                  failedTestsIgnored += 1
                } else {
                  undefinedTestsIgnored += 1
                }
              } else {
                // Required test
                if (info.testCaseGroupId.isEmpty) {
                  if (result == TestResultStatus.SUCCESS) {
                    completedTests += 1
                    testSuiteOverview._2.successes += 1
                  } else if (result == TestResultStatus.FAILURE) {
                    failedTests += 1
                    testSuiteOverview._2.failures += 1
                  } else {
                    undefinedTests += 1
                    testSuiteOverview._2.other += 1
                  }
                } else {
                  if (result == TestResultStatus.SUCCESS) {
                    groupResult(testSuiteOverview._3, group.get).successes += 1
                  } else if (result == TestResultStatus.FAILURE) {
                    groupResult(testSuiteOverview._3, group.get).failures += 1
                  } else {
                    groupResult(testSuiteOverview._3, group.get).other += 1
                  }
                }
              }
            }
            testSuiteOverview._1.getTestCases.add(testCaseOverview)
            index += 1
          }
        }
        if (testMap.nonEmpty) {
          // Set the status of the collected test suites
          testMap.values.foreach { testSuiteInfo =>
            // Process groups
            if (testSuiteInfo._3.nonEmpty) {
              testSuiteInfo._1.setTestCaseGroups(new util.ArrayList[dto.TestCaseGroup]())
              testSuiteInfo._3.values.foreach { group =>
                val reportGroup = new dto.TestCaseGroup
                reportGroup.setId(group._1.identifier)
                reportGroup.setName(group._1.name.orNull)
                reportGroup.setDescription(group._1.description.orNull)
                testSuiteInfo._1.getTestCaseGroups.add(reportGroup)
                if (group._2.successes > 0) {
                  completedTests += 1
                  failedTestsIgnored += group._2.failures.toInt
                  undefinedTestsIgnored += group._2.other.toInt
                  testSuiteInfo._2.successes += 1
                } else if (group._2.failures > 0) {
                  failedTests += 1
                  undefinedTestsIgnored += group._2.other.toInt
                  testSuiteInfo._2.failures += 1
                } else if (group._2.other > 0) {
                  undefinedTests += 1
                  testSuiteInfo._2.other += 1
                }
              }
            }
            // Calculate test suite result
            if (testSuiteInfo._2.failures > 0) {
              testSuiteInfo._1.setOverallStatus(TestResultType.FAILURE.value())
            } else if (testSuiteInfo._2.other > 0) {
              testSuiteInfo._1.setOverallStatus(TestResultType.UNDEFINED.value())
            } else if (testSuiteInfo._2.successes > 0) {
              testSuiteInfo._1.setOverallStatus(TestResultType.SUCCESS.value())
            } else {
              testSuiteInfo._1.setOverallStatus(TestResultType.UNDEFINED.value())
            }
          }
          // Add to overall output
          overview.setTestSuites(new util.ArrayList[com.gitb.reports.dto.TestSuiteOverview](testMap.values.map(_._1).toList.asJavaCollection))
        }
        // Summary
        overview.setOverallStatus(TestResultType.UNDEFINED.value())
        if (failedTests > 0) {
          overview.setOverallStatus(TestResultType.FAILURE.value())
        } else if (undefinedTests > 0) {
          overview.setOverallStatus(TestResultType.UNDEFINED.value())
        } else if (completedTests > 0) {
          overview.setOverallStatus(TestResultType.SUCCESS.value())
        }
        overview.setCompletedTests(completedTests)
        overview.setFailedTests(failedTests)
        overview.setUndefinedTests(undefinedTests)
        overview.setCompletedTestsIgnored(completedTestsIgnored)
        overview.setFailedTestsIgnored(failedTestsIgnored)
        overview.setUndefinedTestsIgnored(undefinedTestsIgnored)
        overview.setIncludeTestStatus(addTestStatus)
        overview.setIncludeOptionalTests(addOptionalTests)
        overview.setReportDate(TimeUtil.formatDateTime(reportDate))
        Future.successful(overview)
      }
      // Add also custom message (doing here as we need the overall result to be calculated)
      overview <- {
        // Replace message placeholders
        if (addMessage && message.isDefined) {
          resolveConformanceStatementCertificateMessage(message.get, communityId, snapshotId, conformanceData, overview.getOverallStatus, isDemo, useUrlPlaceholders = false, reportDate, Some(language)).map { messageToUse =>
            overview.setMessage(messageToUse)
            overview
          }
        } else {
          Future.successful(overview)
        }
      }
      report <- {
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeConformanceStatementOverviewReport(overview, fos, specs)
          fos.flush()
        }
        Future.successful(reportPath)
      }
    } yield report
  }

  def resolveConformanceStatementCertificateMessage(rawMessage: String, actorId: Long, systemId: Long, communityId: Long, snapshotId: Option[Long], language: Option[String] = None): Future[String] = {
    for {
      conformanceInfo <- conformanceManager.getConformanceStatementsResultBuilder(None, None, None, Some(List(actorId)), None, None, Some(List(systemId)), None, None, None, None, snapshotId, prefixSpecificationNameWithGroup = false).flatMap { builder =>
        language.map(conformanceManager.translateStatements(builder.getDetails(None), snapshotId, _)).getOrElse(Future.successful(builder.getDetails(None)))
      }
      message <- {
        // Calculate overall status
        var failedTests = 0
        var completedTests = 0
        var undefinedTests = 0
        conformanceInfo.foreach { info =>
          val result = TestResultStatus.withName(info.result)
          if (!info.testCaseDisabled.get && !info.testCaseOptional.get) {
            if (result == TestResultStatus.SUCCESS) completedTests += 1
            else if (result == TestResultStatus.FAILURE) failedTests += 1
            else undefinedTests += 1
          }
        }
        val overallStatus = if (failedTests > 0) {
          "FAILURE"
        } else if (undefinedTests > 0) {
          "UNDEFINED"
        } else if (completedTests > 0) {
          "SUCCESS"
        } else {
          "UNDEFINED"
        }
        // Process placeholders
        val reportDate = Calendar.getInstance().getTime
        resolveConformanceStatementCertificateMessage(rawMessage, communityId, snapshotId, conformanceInfo.head, overallStatus, isDemo = false, useUrlPlaceholders = true, reportDate, language)
      }
    } yield message
  }

  private def resolveConformanceStatementCertificateMessage(rawMessage: String, communityId: Long, snapshotId: Option[Long], conformanceData: ConformanceStatementFull, overallStatus: String, isDemo: Boolean, useUrlPlaceholders: Boolean, reportDate: Date, language: Option[String]): Future[String] = {
    for {
      message <- Future.successful(rawMessage)
      message <- replaceDomainParameters(message, communityId, snapshotId)
      message <- replaceOrganisationPropertyPlaceholders(message, isDemo, communityId, Some(conformanceData.organizationId), snapshotId)
      message <- replaceSystemPropertyPlaceholders(message, isDemo, communityId, Some(conformanceData.systemId), snapshotId)
      message <- replaceSimplePlaceholders(message, communityId, Some(conformanceData.actorFull), Some(conformanceData.specificationNameFull), Some(conformanceData.specificationGroupOptionNameFull), conformanceData.specificationGroupNameFull, Some(conformanceData.domainNameFull), Some(conformanceData.organizationName), Some(conformanceData.systemName), snapshotId, language)
      message <- {
        var messageToUse = message
        messageToUse = replaceBadgePlaceholders(messageToUse, isDemo, Some(conformanceData.specificationId), Some(conformanceData.actorId), snapshotId, overallStatus, useUrlPlaceholders, Some(conformanceData.systemId))
        messageToUse = replaceDatePlaceholder(messageToUse, Some(reportDate), PLACEHOLDER_REPORT_DATE_REGEXP)
        messageToUse = replaceDatePlaceholder(messageToUse, conformanceData.updateTime, PLACEHOLDER_LAST_UPDATE_DATE_REGEXP)
        if (!useUrlPlaceholders) {
          messageToUse = replaceBadgePreviewUrls(messageToUse, snapshotId)
        }
        Future.successful(messageToUse)
      }
    } yield message
  }

  private def buildConformanceStatementDocumentationSuites(conformanceInfo: List[ConformanceStatementFull], suiteDocs: Map[Long, String], caseDocs: Map[Long, String]): util.List[com.gitb.reports.dto.TestSuiteDocumentation] = {
    val testSuiteList = new util.ArrayList[com.gitb.reports.dto.TestSuiteDocumentation]()
    val testSuiteIndex = new mutable.LinkedHashMap[Long, com.gitb.reports.dto.TestSuiteDocumentation]()
    conformanceInfo.foreach { info =>
      val suite = testSuiteIndex.getOrElseUpdate(info.testSuiteId.get, {
        val s = new com.gitb.reports.dto.TestSuiteDocumentation()
        s.setName(info.testSuiteName.get)
        s.setDocumentation(suiteDocs.get(info.testSuiteId.get).orNull)
        s.setTestCases(new util.ArrayList[com.gitb.reports.dto.TestCaseDocumentation]())
        testSuiteList.add(s)
        s
      })
      val testCase = new com.gitb.reports.dto.TestCaseDocumentation()
      testCase.setName(info.testCaseName.get)
      testCase.setDocumentation(caseDocs.get(info.testCaseId.get).orNull)
      suite.getTestCases.add(testCase)
    }
    testSuiteList
  }

  private def buildXmlTestSuiteDocumentationList(conformanceInfo: List[ConformanceStatementFull], suiteDocs: Map[Long, String], caseDocs: Map[Long, String]): com.gitb.tr.TestSuiteDocumentationList = {
    val list = new com.gitb.tr.TestSuiteDocumentationList
    val testSuiteIndex = new mutable.LinkedHashMap[Long, com.gitb.tr.TestSuiteDocumentation]()
    conformanceInfo.foreach { info =>
      val suite = testSuiteIndex.getOrElseUpdate(info.testSuiteId.get, {
        val s = new com.gitb.tr.TestSuiteDocumentation
        s.setName(info.testSuiteName.get)
        s.setDocumentation(suiteDocs.get(info.testSuiteId.get).orNull)
        s.setTestCases(new com.gitb.tr.TestCaseDocumentationList)
        list.getTestSuite.add(s)
        s
      })
      val testCase = new com.gitb.tr.TestCaseDocumentation
      testCase.setName(info.testCaseName.get)
      testCase.setDocumentation(caseDocs.get(info.testCaseId.get).orNull)
      suite.getTestCases.getTestCase.add(testCase)
    }
    list
  }

  private def generateCoreConformanceStatementDocumentationReport(reportPath: Path, actorId: Long, conformanceInfo: List[ConformanceStatementFull], labels: Map[Short, CommunityLabels], settings: ConformanceStatementDocumentationReportSettings, communityId: Long, isDemo: Boolean, displayActor: Boolean, language: String): Future[Path] = {
    val conformanceData = conformanceInfo.head
    for {
      statementDocumentation <- {
        if (settings.includeStatementDocumentation) {
          if (isDemo) {
            Future.successful(Some("<p>This is sample documentation for the conformance statement.</p>"))
          } else {
            conformanceManager.getConformanceStatementDocumentation(actorId, None, Some(language))
          }
        } else {
          Future.successful(None)
        }
      }
      suiteDocs <- {
        if (settings.includeTestSuiteDocumentation) {
          if (isDemo) {
            Future.successful(Map(1L -> "<p>This is sample documentation for a test suite.</p>"))
          } else {
            testSuiteManager.getTestSuiteDocumentationByIds(conformanceInfo.flatMap(_.testSuiteId).distinct, Some(language))
          }
        } else {
          Future.successful(Map.empty[Long, String])
        }
      }
      caseDocs <- {
        if (settings.includeTestCaseDocumentation) {
          if (isDemo) {
            Future.successful(Map(1L -> "<p>This is sample documentation for test case 1.</p>", 3L -> "<p>This is sample documentation for test case 3.</p>"))
          } else {
            testCaseManager.getTestCaseDocumentationByIds(conformanceInfo.flatMap(_.testCaseId).distinct, Some(language))
          }
        } else {
          Future.successful(Map.empty[Long, String])
        }
      }
      report <- {
        val data = new com.gitb.reports.dto.ConformanceStatementDocumentation()
        data.setTitle(reportText(language, "report.documentation.title"))
        data.setLabelDomain(communityLabelManager.getLabel(labels, models.Enums.LabelType.Domain))
        data.setLabelSpecificationGroup(communityLabelManager.getLabel(labels, models.Enums.LabelType.SpecificationGroup))
        data.setLabelSpecificationInGroup(communityLabelManager.getLabel(labels, models.Enums.LabelType.SpecificationInGroup))
        data.setLabelSpecification(communityLabelManager.getLabel(labels, models.Enums.LabelType.Specification))
        data.setLabelActor(communityLabelManager.getLabel(labels, models.Enums.LabelType.Actor))
        data.setTestDomain(conformanceData.domainNameFull)
        data.setTestSpecificationGroup(conformanceData.specificationGroupNameFull.orNull)
        data.setTestSpecification(conformanceData.specificationNameFull)
        if (displayActor) {
          data.setTestActor(conformanceData.actorFull)
        }
        data.setIncludeOverview(settings.includeOverview)
        data.setIncludeStatementDocumentation(settings.includeStatementDocumentation)
        data.setIncludeTestCaseListing(settings.includeTestCaseListing)
        data.setIncludeTestSuiteDocumentation(settings.includeTestSuiteDocumentation)
        data.setIncludeTestCaseDocumentation(settings.includeTestCaseDocumentation)
        statementDocumentation.foreach(data.setStatementDocumentation)
        data.setTestSuites(buildConformanceStatementDocumentationSuites(conformanceInfo, suiteDocs, caseDocs))
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeConformanceStatementDocumentationReport(data, fos, reportHelper.createReportSpecs(Some(communityId), language))
          fos.flush()
        }
        Future.successful(reportPath)
      }
    } yield report
  }

  private def generateConformanceStatementDocumentationReportInXML(reportPath: Path, transformer: Option[Path], actorId: Long, conformanceInfo: List[ConformanceStatementFull], settings: ConformanceStatementDocumentationReportSettings, isDemo: Boolean, language: Option[String] = None): Future[Path] = {
    val conformanceData = conformanceInfo.head
    for {
      statementDocumentation <- {
        if (settings.includeStatementDocumentation) {
          if (isDemo) {
            Future.successful(Some("<p>This is sample documentation for the conformance statement.</p>"))
          } else {
            conformanceManager.getConformanceStatementDocumentation(actorId, None, language)
          }
        } else {
          Future.successful(None)
        }
      }
      suiteDocs <- {
        if (settings.includeTestSuiteDocumentation) {
          if (isDemo) {
            Future.successful(Map(1L -> "<p>This is sample documentation for a test suite.</p>"))
          } else {
            testSuiteManager.getTestSuiteDocumentationByIds(conformanceInfo.flatMap(_.testSuiteId).distinct, language)
          }
        } else {
          Future.successful(Map.empty[Long, String])
        }
      }
      caseDocs <- {
        if (settings.includeTestCaseDocumentation) {
          if (isDemo) {
            Future.successful(Map(1L -> "<p>This is sample documentation for test case 1.</p>", 3L -> "<p>This is sample documentation for test case 3.</p>"))
          } else {
            testCaseManager.getTestCaseDocumentationByIds(conformanceInfo.flatMap(_.testCaseId).distinct, language)
          }
        } else {
          Future.successful(Map.empty[Long, String])
        }
      }
      report <- {
        val report = new ConformanceStatementDocumentationReportType
        language.foreach(report.setLang)
        report.setMetadata(new com.gitb.tr.ReportMetadata)
        report.getMetadata.setReportTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime)
        report.setStatement(new ConformanceStatementObject)
        report.getStatement.setDomain(new ConformanceItemInformation)
        report.getStatement.getDomain.setName(conformanceData.domainNameFull)
        report.getStatement.getDomain.setDescription(conformanceData.domainDescription.orNull)
        report.getStatement.getDomain.setMetadata(conformanceData.domainReportMetadata.orNull)
        if (conformanceData.specificationGroupNameFull.isDefined) {
          report.getStatement.setSpecificationGroup(new ConformanceItemInformation)
          report.getStatement.getSpecificationGroup.setName(conformanceData.specificationGroupNameFull.orNull)
          report.getStatement.getSpecificationGroup.setDescription(conformanceData.specificationGroupDescription.orNull)
          report.getStatement.getSpecificationGroup.setMetadata(conformanceData.specificationGroupReportMetadata.orNull)
        }
        report.getStatement.setSpecification(new ConformanceItemInformation)
        report.getStatement.getSpecification.setName(conformanceData.specificationNameFull)
        report.getStatement.getSpecification.setDescription(conformanceData.specificationDescription.orNull)
        report.getStatement.getSpecification.setMetadata(conformanceData.specificationReportMetadata.orNull)
        report.getStatement.setActor(new ConformanceItemInformation)
        report.getStatement.getActor.setName(conformanceData.actorFull)
        report.getStatement.getActor.setDescription(conformanceData.actorDescription.orNull)
        report.getStatement.getActor.setMetadata(conformanceData.actorReportMetadata.orNull)
        statementDocumentation.foreach(report.setDocumentation)
        if (conformanceInfo.exists(_.testSuiteId.isDefined)) {
          report.setTestSuites(buildXmlTestSuiteDocumentationList(conformanceInfo, suiteDocs, caseDocs))
        }
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeConformanceStatementDocumentationXmlReport(report, fos)
          fos.flush()
        }
        applyXsltToReportAndPrettyPrint(reportPath, transformer)
        Future.successful(reportPath)
      }
    } yield report
  }

  def generateDemoConformanceStatementDocumentationReportInXML(reportPath: Path, transformer: Option[Path], settings: ConformanceStatementDocumentationReportSettings, communityId: Long, language: String): Future[Path] = {
    for {
      labels <- getReportLabels(communityId, language)
      report <- {
        val conformanceInfo = createDemoDataForConformanceStatementReport(labels, language)
        generateConformanceStatementDocumentationReportInXML(reportPath, transformer, 0L, conformanceInfo, settings, isDemo = true, Some(language))
      }
    } yield report
  }

  def getConformanceStatementDocumentationReportSettings(communityId: Long): Future[ConformanceStatementDocumentationReportSettings] = {
    communityManager.getConformanceStatementDocumentationReportSettingsWrapper(communityId, defaultIfMissing = true).map(_.get)
  }

  def updateConformanceStatementDocumentationReportSettings(settings: ConformanceStatementDocumentationReportSettings, reportSettings: CommunityReportSettings, stylesheetPath: Option[Option[Path]]): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      _ <- updateReportSettingsInternal(reportSettings, stylesheetPath, onSuccessCalls)
      _ <- updateConformanceStatementDocumentationReportSettingsInternal(settings)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally)
  }

  def updateConformanceStatementDocumentationReportSettingsInternal(data: ConformanceStatementDocumentationReportSettings): DBIO[_] = {
    for {
      existingId <- PersistenceSchema.conformanceStatementDocumentationReportSettings.filter(_.community === data.community).map(_.id).result.headOption
      _ <- {
        if (existingId.isEmpty) {
          PersistenceSchema.insertConformanceStatementDocumentationReportSettings += data
        } else {
          PersistenceSchema.conformanceStatementDocumentationReportSettings.filter(_.id === existingId)
            .map(x => (x.enabled, x.includeOverview, x.includeStatementDocumentation, x.includeTestCaseListing, x.includeTestSuiteDocumentation, x.includeTestCaseDocumentation, x.includeSignature))
            .update((data.enabled, data.includeOverview, data.includeStatementDocumentation, data.includeTestCaseListing, data.includeTestSuiteDocumentation, data.includeTestCaseDocumentation, data.includeSignature))
        }
      }
    } yield ()
  }

  def generateConformanceStatementDocumentationReport(reportPath: Path, actorId: Long, systemId: Long, communityId: Long, language: String): Future[ReportFileInfo] = {
    for {
      reportSettings <- getReportSettings(communityId, ReportType.ConformanceStatementDocumentationReport)
      settings <- getConformanceStatementDocumentationReportSettings(communityId)
      conformanceInfo <- conformanceManager.getConformanceStatementsResultBuilder(None, None, None, Some(List(actorId)), None, None, Some(List(systemId)), None, None, None, None, None, prefixSpecificationNameWithGroup = false).flatMap(x => conformanceManager.translateStatements(x.getDetails(None), None, language))
      conformanceData = conformanceInfo.head
      labels <- getReportLabels(communityId, language)
      isDelegated = reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)
      // Not needed for content when delegated (the delegate branch never renders the report body locally) -
      // in that case only resolve it if the naming expression actually needs the conformance target.
      displayActor <- {
        if (!isDelegated || needsConformanceTarget(ReportType.ConformanceStatementDocumentationReport, reportSettings.fileNameExpression)) {
          resolveDisplayActor(conformanceData, None, isDemo = false)
        } else {
          Future.successful(false)
        }
      }
      _ <- {
        if (isDelegated) {
          var transformer: Option[Path] = None
          if (reportSettings.customPdfsWithCustomXml) {
            transformer = repositoryUtils.getCommunityReportStylesheet(communityId, ReportType.ConformanceStatementDocumentationReport)
          }
          val xmlReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          generateConformanceStatementDocumentationReportInXML(xmlReportPath, transformer, actorId, conformanceInfo, settings, isDemo = false, Some(language)).flatMap { _ =>
            callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlReportPath, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(xmlReportPath.toFile)
          }
        } else {
          generateCoreConformanceStatementDocumentationReport(reportPath, actorId, conformanceInfo, labels, settings, communityId, isDemo = false, displayActor, language)
        }
      }
      keystoreToSignWith <- {
        if ((isDelegated && reportSettings.signPdfs) || (!isDelegated && settings.includeSignature)) {
          communityManager.getCommunityKeystore(communityId, decryptKeys = true)
        } else {
          Future.successful(None)
        }
      }
      report <- {
        if (keystoreToSignWith.isDefined) {
          signReport(keystoreToSignWith.get, reportPath)
        }
        Future.successful(reportPath)
      }
    } yield ReportFileInfo(report, resolveReportFileName(ReportType.ConformanceStatementDocumentationReport, reportSettings.fileNameExpression, statementReportNameContext(conformanceData, displayActor), "pdf"))
  }

  def generateDemoConformanceStatementDocumentationReport(reportPath: Path, reportSettings: CommunityReportSettings, transformer: Option[Path], settings: ConformanceStatementDocumentationReportSettings, communityId: Long, language: String): Future[Path] = {
    val isDelegated = reportSettings.customPdfs && reportSettings.customPdfService.exists(StringUtils.isNotBlank)
    for {
      labels <- getReportLabels(communityId, language)
      conformanceInfo = createDemoDataForConformanceStatementReport(labels, language)
      _ <- {
        if (isDelegated) {
          val xmlReportPath = reportPath.resolveSibling(UUID.randomUUID().toString + ".xml")
          generateConformanceStatementDocumentationReportInXML(xmlReportPath, transformer.filter(_ => reportSettings.customPdfsWithCustomXml), 0L, conformanceInfo, settings, isDemo = true, Some(language)).flatMap { _ =>
            callCustomPdfGenerationService(reportSettings.customPdfService.get, xmlReportPath, reportPath, language).map { _ =>
              reportPath
            }
          }.andThen { _ =>
            FileUtils.deleteQuietly(xmlReportPath.toFile)
          }
        } else {
          generateCoreConformanceStatementDocumentationReport(reportPath, 0L, conformanceInfo, labels, settings, communityId, isDemo = true, displayActor = true, language)
        }
      }
      keystoreToSignWith <- {
        if ((isDelegated && reportSettings.signPdfs) || (!isDelegated && settings.includeSignature)) {
          communityManager.getCommunityKeystore(communityId, decryptKeys = true)
        } else {
          Future.successful(None)
        }
      }
      report <- {
        if (keystoreToSignWith.isDefined) {
          signReport(keystoreToSignWith.get, reportPath)
        }
        Future.successful(reportPath)
      }
    } yield report
  }

  def getAllReportSettings(communityId: Long): Future[List[CommunityReportSettings]] = {
    DB.run(
      PersistenceSchema.communityReportSettings
      .filter(_.community === communityId)
      .result
    ).map(_.toList)
  }

  def getReportSettings(communityId: Long, reportType: ReportType): Future[CommunityReportSettings] = {
    DB.run(
      PersistenceSchema.communityReportSettings
        .filter(_.community === communityId)
        .filter(_.reportType === reportType.id.toShort)
        .result
        .headOption
    ).map { persistedSettings =>
      persistedSettings.getOrElse(CommunityReportSettings(
        reportType.id.toShort, signPdfs = false, customPdfs = false, customPdfsWithCustomXml = false, None, None, communityId)
      )
    }
  }

  /**
   * Resolves the file name to use for a generated report, given its type, an optional community-specific naming
   * expression override, and the context to use to replace supported placeholders.
   */
  def resolveReportFileName(reportType: ReportType, fileNameOverride: Option[String], ctx: ReportNameResolver.ReportNameContext, extension: String): String = {
    ReportNameResolver.resolve(reportType.id.toShort, fileNameOverride, ctx, extension)
  }

  /**
   * Whether the naming expression that would apply for the given report type references the CONFORMANCE_TARGET
   * placeholder - used to decide whether it's worth resolving the "should the actor be displayed" data (a DB
   * lookup) purely for naming purposes when it isn't otherwise needed for the report's content.
   */
  private def needsConformanceTarget(reportType: ReportType, fileNameOverride: Option[String]): Boolean = {
    ReportNameResolver.usesConformanceTarget(reportType.id.toShort, fileNameOverride)
  }

  /**
   * Whether the actor of a conformance statement should be displayed (in the report body and its file name) - i.e.
   * whether its specification has more than one SUT actor to distinguish between. Always true for demo/preview
   * reports (sample data always has multiple sample actors to illustrate the report format).
   */
  private def resolveDisplayActor(conformanceData: ConformanceStatementFull, snapshotId: Option[Long], isDemo: Boolean): Future[Boolean] = {
    if (isDemo) {
      Future.successful(true)
    } else {
      conformanceManager.getActorIdsToDisplayInStatementsWrapper(List(conformanceData), snapshotId).map(_.contains(conformanceData.actorId))
    }
  }

  private def statementReportNameContext(conformanceData: ConformanceStatementFull, displayActor: Boolean): ReportNameResolver.ReportNameContext = {
    val targetParts = new ListBuffer[String]()
    conformanceData.specificationGroupNameFull.foreach(targetParts += _)
    targetParts += conformanceData.specificationNameFull
    if (displayActor) {
      targetParts += conformanceData.actorFull
    }
    ReportNameResolver.ReportNameContext(
      organisation = Some(conformanceData.organizationName),
      system = Some(conformanceData.systemName),
      conformanceTarget = Some(targetParts.mkString(" - "))
    )
  }

  /**
   * Builds the naming context for a conformance overview-level report (overview report/certificate), from the
   * `ConformanceData` already loaded as part of generating the report itself - no additional lookup, synchronous.
   */
  private def overviewReportNameContext(conformanceData: models.statement.ConformanceData): ReportNameResolver.ReportNameContext = {
    val conformanceTarget = conformanceData.reportLevel match {
      case OverviewLevelType.DomainLevel => conformanceData.domainName
      case OverviewLevelType.SpecificationGroupLevel => conformanceData.groupName
      case OverviewLevelType.SpecificationLevel =>
        val parts = new ListBuffer[String]()
        conformanceData.groupName.foreach(parts += _)
        conformanceData.specificationName.foreach(parts += _)
        if (parts.isEmpty) None else Some(parts.mkString(" - "))
      case _ => None // OrganisationLevel - overall aggregate, no target.
    }
    ReportNameResolver.ReportNameContext(
      organisation = conformanceData.organisationName,
      system = conformanceData.systemName,
      conformanceTarget = conformanceTarget
    )
  }

  /**
   * Builds a naming context using sample values, for use when generating report previews (where there is no
   * real organisation, system or test case to draw values from).
   */
  def getDemoReportNameContext(labels: Map[Short, CommunityLabels], language: String): ReportNameResolver.ReportNameContext = {
    ReportNameResolver.ReportNameContext(
      organisation = Some(reportText(language, "report.sample.label", "label" -> communityLabelManager.getLabel(labels, models.Enums.LabelType.Organisation, single = true, lowercase = true))),
      system = Some(reportText(language, "report.sample.label", "label" -> communityLabelManager.getLabel(labels, models.Enums.LabelType.System, single = true, lowercase = true))),
      conformanceTarget = Some(reportText(language, "report.sample.label", "label" -> communityLabelManager.getLabel(labels, models.Enums.LabelType.Specification, single = true, lowercase = true))),
      testCaseName = Some(reportText(language, "report.sample.testCase")),
      testSuiteName = Some(reportText(language, "report.sample.testSuite"))
    )
  }

  def updateReportSettingsInternal(reportSettings: CommunityReportSettings, stylesheetFile: Option[Option[Path]], onSuccessCalls: mutable.ListBuffer[() => _]): DBIO[_] = {
    for {
      // Check if we already have persisted settings.
      settingsExist <- PersistenceSchema.communityReportSettings
        .filter(_.community === reportSettings.community)
        .filter(_.reportType === reportSettings.reportType)
        .exists
        .result
      // Update settings in DB.
      _ <- {
        if (settingsExist) {
          // Update
          PersistenceSchema.communityReportSettings
            .filter(_.community === reportSettings.community)
            .filter(_.reportType === reportSettings.reportType)
            .map(x => (x.signPdfs, x.customPdfs, x.customPdfsWithCustomXml, x.customPdfService, x.fileNameExpression, x.includeOptionalTests))
            .update((reportSettings.signPdfs, reportSettings.customPdfs, reportSettings.customPdfsWithCustomXml, reportSettings.customPdfService, reportSettings.fileNameExpression, reportSettings.includeOptionalTests))
        } else {
          // Create
          PersistenceSchema.communityReportSettings += reportSettings
        }
      }
      // Update stylesheet.
      _ <- {
        if (stylesheetFile.isDefined) {
          onSuccessCalls += (() => {
            if (stylesheetFile.get.isEmpty) {
              repositoryUtils.deleteCommunityReportStylesheet(reportSettings.community, ReportType.apply(reportSettings.reportType))
            } else {
              repositoryUtils.saveCommunityReportStylesheet(reportSettings.community, ReportType.apply(reportSettings.reportType), stylesheetFile.flatten.get)
            }
          })
        }
        DBIO.successful(())
      }
    } yield ()
  }

  def updateReportSettings(reportSettings: CommunityReportSettings, stylesheetFile: Option[Option[Path]]): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val action = updateReportSettingsInternal(reportSettings, stylesheetFile, onSuccessCalls)
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, action).transactionally).map(_ => ())
  }

  def updateConformanceCertificateSettings(certificateSettings: ConformanceCertificate, reportSettings: CommunityReportSettings, stylesheetPath: Option[Option[Path]], translations: FieldTranslations): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      _ <- updateReportSettingsInternal(reportSettings, stylesheetPath, onSuccessCalls)
      _ <- updateConformanceCertificateSettingsInternal(certificateSettings)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceCertificate, certificateSettings.community.toString, translations)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).flatMap { _ =>
      dataTranslationManager.changed(DataTranslationManager.EntityConformanceCertificate, Some(certificateSettings.community.toString))
    }
  }

  def updateConformanceOverviewCertificateSettings(certificateSettings: ConformanceOverviewCertificateWithMessages, reportSettings: CommunityReportSettings, stylesheetPath: Option[Option[Path]], translations: ConformanceOverviewCertificateTranslations): Future[Unit] = {
    val onSuccessCalls = mutable.ListBuffer[() => _]()
    val dbAction = for {
      _ <- updateReportSettingsInternal(reportSettings, stylesheetPath, onSuccessCalls)
      _ <- updateConformanceOverviewCertificateSettingsInternal(certificateSettings, translations)
      _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceOverviewCertificate, certificateSettings.settings.community.toString, translations.settings)
    } yield ()
    DB.run(dbActionFinalisation(Some(onSuccessCalls), None, dbAction).transactionally).flatMap { _ =>
      for {
        _ <- dataTranslationManager.changed(DataTranslationManager.EntityConformanceOverviewCertificate, Some(certificateSettings.settings.community.toString))
        _ <- dataTranslationManager.changed(DataTranslationManager.EntityConformanceOverviewCertificateMessage, None)
      } yield ()
    }
  }

  def updateConformanceCertificateSettingsInternal(data: ConformanceCertificate): DBIO[_] = {
    for {
      existingId <- PersistenceSchema.conformanceCertificates.filter(_.community === data.community).map(_.id).result.headOption
      _ <- {
        if (existingId.isEmpty) {
          // Create settings
          PersistenceSchema.insertConformanceCertificate += data
        } else {
          // Update settings
          PersistenceSchema.conformanceCertificates.filter(_.id === existingId)
            .map(x => (x.title, x.message, x.includePageNumbers, x.includeTitle, x.includeDetails, x.includeMessage, x.includeSignature, x.includeTestCases, x.includeTestStatus, x.includeOptionalTests, x.includeTestDetails))
            .update((data.title, data.message, data.includePageNumbers, data.includeTitle, data.includeDetails, data.includeMessage, data.includeSignature, data.includeTestCases, data.includeTestStatus, data.includeOptionalTests, data.includeTestDetails))
        }
      }
    } yield ()
  }

  /**
   * Update the overview certificate settings and messages. The translations of the messages (if any) follow the order of
   * the messages; those of removed messages are deleted. Callers other than the settings update (e.g. the import) provide
   * no translations, in which case the translations of the messages that are kept are untouched.
   */
  def updateConformanceOverviewCertificateSettingsInternal(data: ConformanceOverviewCertificateWithMessages, translations: ConformanceOverviewCertificateTranslations = ConformanceOverviewCertificateTranslations.empty): DBIO[_] = {
    for {
      existingMessageIds <- PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.community === data.settings.community).map(_.id).result
      existingId <- PersistenceSchema.conformanceOverviewCertificates.filter(_.community === data.settings.community).map(_.id).result.headOption
      _ <- {
        if (existingId.isEmpty) {
          // Create settings
          PersistenceSchema.insertConformanceOverviewCertificate += data.settings
        } else {
          // Update settings
          PersistenceSchema.conformanceOverviewCertificates.filter(_.id === existingId)
            .map(x => (x.title, x.includePageNumbers, x.includeTitle, x.includeDetails, x.includeMessage, x.includeSignature, x.includeStatements, x.includeStatementDetails, x.includeStatementStatus, x.enableAllLevel, x.enableDomainLevel, x.enableGroupLevel, x.enableSpecificationLevel, x.includeOptionalTests, x.includeTestDetails))
            .update((data.settings.title, data.settings.includePageNumbers, data.settings.includeTitle, data.settings.includeDetails, data.settings.includeMessage, data.settings.includeSignature, data.settings.includeStatements, data.settings.includeStatementDetails, data.settings.includeStatementStatus, data.settings.enableAllLevel, data.settings.enableDomainLevel, data.settings.enableGroupLevel, data.settings.enableSpecificationLevel, data.settings.includeOptionalTests, data.settings.includeTestDetails))
        }
      }
      _ <- {
        val actions = new ListBuffer[DBIO[_]]()
        val updatedIds = new mutable.HashSet[Long]()
        val messagesWithTranslations = data.messages.toList.zipWithIndex.map { case (message, index) =>
          (message, translations.messages.lift(index).getOrElse(Map.empty[String, Map[String, String]]))
        }
        // Update matching messages
        if (data.settings.includeMessage) {
          messagesWithTranslations.foreach { case (message, messageTranslations) =>
            if (message.id != 0L) {
              updatedIds += message.id
              actions += PersistenceSchema.conformanceOverviewCertificateMessages.filter(_.id === message.id).map(_.message).update(message.message)
              actions += dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, message.id.toString, messageTranslations)
            }
          }
        }
        // Delete other existing messages (and their translations)
        actions += PersistenceSchema.conformanceOverviewCertificateMessages
          .filter(_.community === data.settings.community)
          .filterNot(_.id inSet updatedIds)
          .delete
        actions += dataTranslationManager.deleteAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, existingMessageIds.filterNot(updatedIds.contains).map(_.toString))
        // Insert new messages
        if (data.settings.includeMessage) {
          messagesWithTranslations.foreach { case (message, messageTranslations) =>
            if (message.id == 0L) {
              actions += (for {
                newId <- PersistenceSchema.insertConformanceOverviewCertificateMessage += message
                _ <- dataTranslationManager.replaceAction(DataTranslationManager.EntityConformanceOverviewCertificateMessage, newId.toString, messageTranslations)
              } yield ())
            }
          }
        }
        toDBIO(actions)
      }
    } yield ()
  }

  def processAutomationReportRequest(reportPath: Path, organisationKey: String, sessionId: String, contentType: String, language: String): Future[Option[ReportFileInfo]] = {
    DB.run(
      for {
        organisationData <- apiHelper.loadOrganisationDataForAutomationProcessing(organisationKey)
        _ <- apiHelper.checkOrganisationForAutomationApiUse(organisationData)
        sessionData <- PersistenceSchema.testResults
          .filter(_.organizationId === organisationData.get.organisationId)
          .filter(_.testSessionId === sessionId)
          .map(_.testSessionId)
          .result
          .headOption
      } yield (organisationData.get.communityId, sessionData)
    ).flatMap { result =>
      if (result._2.isDefined) {
        generateTestCaseReport(reportPath, result._2.get, contentType, Some(result._1), None, adminView = false, language)
      } else {
        Future.successful(None)
      }
    }
  }

  def processAutomationTestSessionDataRequest(archivePath: Path, apiKey: String, sessionId: String, language: String): Future[Option[ReportFileInfo]] = {
    DB.run(
      for {
        communityIdForKey <- PersistenceSchema.communities.filter(_.apiKey === apiKey).map(_.id).result.headOption
        // A community API key scopes the lookup to that community's sessions. A master API key (the only other
        // option accepted by canExportTestSessionDataThroughAutomationApi) is not tied to a community and can
        // therefore see any completed session.
        foundSessionId <- PersistenceSchema.testResults
          .filter(_.testSessionId === sessionId)
          .filter(_.endTime.isDefined)
          .filterOpt(communityIdForKey)((q, id) => q.communityId === id)
          .map(_.testSessionId)
          .result
         .headOption
      } yield (foundSessionId, communityIdForKey)
    ).flatMap {
      case (Some(foundSessionId), communityIdForKey) => generateTestSessionDataArchive(archivePath, foundSessionId, communityIdForKey, None, adminView = true, language)
      case (None, _) => Future.successful(None)
    }
  }

  def processAutomationStatusRequest(organisationKey: String, sessionIds: List[String], withLogs: Boolean, withReports: Boolean): Future[Seq[TestSessionStatus]] = {
    for {
      result <- {
        DB.run(
          for {
            organisationData <- apiHelper.loadOrganisationDataForAutomationProcessing(organisationKey)
            _ <- apiHelper.checkOrganisationForAutomationApiUse(organisationData)
            sessionData <- PersistenceSchema.testResults
              .filter(_.organizationId === organisationData.get.organisationId)
              .filter(_.testSessionId inSet sessionIds)
              .map(x => (x.testSessionId, x.startTime, x.endTime, x.result, x.outputMessage))
              .result
          } yield (organisationData.get.communityId, sessionData)
        )
      }
      report <- {
        val communityId = result._1
        val sessionData = result._2
        Future.traverse(sessionData) { session =>
          for {
            logs <- Future.successful {
              if (withLogs) {
                testResultManager.getTestSessionLog(session._1, session._2, isExpected = true)
              } else {
                None
              }
            }
            reportContent <- {
              if (withReports) {
                generateTestCaseReport(repositoryUtils.getReportTempFile(".xml"), session._1, Constants.MimeTypeXML, Some(communityId), None, adminView = false, i18nManager.defaultLanguage()).map(_.map(_.file)).map { report =>
                  try {
                    report.filter(Files.exists(_)).map(Files.readString)
                  } finally {
                    if (report.exists(Files.exists(_))) {
                      FileUtils.deleteQuietly(report.get.toFile)
                    }
                  }
                }
              } else {
                Future.successful(None)
              }
            }
            result <- Future.successful(TestSessionStatus(session._1, session._2, session._3, session._4, session._5, logs, reportContent))
          } yield result
        }
      }
    } yield report
  }

}

private class ReportData(
  val skipDomain: Boolean,
  var domainName: Option[String] = None,
  var domainDescription: Option[String] = None,
  var domainReportMetadata: Option[String] = None,
  var groupName: Option[String] = None,
  var groupDescription: Option[String] = None,
  var groupReportMetadata: Option[String] = None,
  var specName: Option[String] = None,
  var specDescription: Option[String] = None,
  var specReportMetadata: Option[String] = None,
  var actorName: Option[String] = None,
  var actorDescription: Option[String] = None,
  var actorReportMetadata: Option[String] = None
) {}

private class ConformanceOverviewTracker(var withIndexes: Boolean) {

  private var index = 0
  var successCount = 0
  var failureCount = 0
  var incompleteCount = 0

  def nextIndex(): Int = {
    index = index + 1
    index
  }

  def aggregateStatus(): TestResultType = {
    if (failureCount > 0) {
      TestResultType.FAILURE
    } else if (incompleteCount > 0) {
      TestResultType.UNDEFINED
    } else {
      TestResultType.SUCCESS
    }
  }

  def addResult(result: TestResultType): Unit = {
    result match {
      case TestResultType.SUCCESS => successCount = successCount + 1
      case TestResultType.FAILURE => failureCount = failureCount + 1
      case _ => incompleteCount = incompleteCount + 1
    }
  }

}

private class Counters(var successes: Long, var failures: Long, var other: Long) extends ResultCountHolder {

  override def completedCount(): Long = successes

  override def failedCount(): Long = failures

  override def otherCount(): Long = other

}
