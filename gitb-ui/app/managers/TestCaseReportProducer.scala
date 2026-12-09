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

import com.gitb.core.Metadata
import com.gitb.reports.dto.TestCaseOverview
import com.gitb.reports.{ReportGenerator, ReportSpecs}
import com.gitb.tbs.TestStepStatus
import com.gitb.tpl
import com.gitb.tpl._
import com.gitb.tr._
import com.gitb.utils.{XMLDateTimeUtils, XMLUtils}
import managers.TestCaseReportProducer.{ReportGenerationInput, TestSessionData, TestSessionDataExport}
import models.{CommunityLabels, Constants, SessionFolderInfo, SessionReportPath, TestFlags, TestResult, TestResultComments}
import org.apache.commons.codec.net.URLCodec
import org.apache.commons.lang3.{StringUtils, Strings}
import org.slf4j.{Logger, LoggerFactory}
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import utils.{RepositoryUtils, TimeUtil}

import java.io.{File, StringReader}
import java.nio.file.{Files, Path, Paths}
import java.util
import java.util.UUID
import javax.inject.{Inject, Singleton}
import javax.xml.transform.stream.StreamSource
import scala.collection.mutable.ListBuffer
import scala.concurrent.{ExecutionContext, Future}
import scala.jdk.CollectionConverters.SeqHasAsJava
import scala.util.Using

object TestCaseReportProducer {

  case class ReportGenerationInput(stepReports: List[TitledTestStepReportType], exportedReportPath: File, testCase: Option[models.TestCase], sessionId: String, keepStepContexts: Boolean)
  private case class TestSessionData(result: TestResult, presentation: com.gitb.tpl.TestCase, comments: Option[TestResultComments], flag: Option[TestFlags])
  /**
   * The two report artefacts produced for the test session data export archive (see
   * [[ReportManager.generateTestSessionDataArchive]]), plus the UUID -> user-friendly file name map that
   * was applied to both of them, needed by the caller to rename/write the underlying data files
   * consistently. `inlineFileContents` holds the decoded content for references that were never decoupled
   * to their own file (a small value embedded inline as a data URL) - the caller must write these out as
   * new files, keyed by the same UUID used in `fileNames`, since there is nothing to copy from disk.
   */
  case class TestSessionDataExport(xmlReport: Option[Path], pdfReport: Option[Path], fileNames: Map[String, String],
                                    inlineFileContents: Map[String, Array[Byte]], sessionFolderInfo: SessionFolderInfo)

}

@Singleton
class TestCaseReportProducer @Inject() (reportHelper: ReportHelper,
                                        testResultManager: TestResultManager,
                                        testCaseManager: TestCaseManager,
                                        communityLabelManager: CommunityLabelManager,
                                        repositoryUtils: RepositoryUtils,
                                        testSessionDataFileNamer: TestSessionDataFileNamer,
                                        dataTranslationManager: DataTranslationManager,
                                        testResultTextsManager: TestResultTextsManager,
                                        dbConfigProvider: DatabaseConfigProvider)
                                       (implicit ec: ExecutionContext) extends BaseManager(dbConfigProvider) {

  val logger: Logger = LoggerFactory.getLogger("TestCaseReportProducer")
  private val codec = new URLCodec()
  import dbConfig.profile.api._

  def generateDetailedTestCaseReport(sessionId: String, contentType: Option[String], labelSupplier: Option[() => Future[Map[Short, CommunityLabels]]], reportSpecSupplier: Option[() => ReportSpecs], adminView: Boolean, language: String): Future[SessionReportPath] = {
    for {
      // Load test session folder
      sessionFolderInfo <- {
        repositoryUtils.getPathForTestSession(codec.decode(sessionId), isExpected = true).map { sessionFolderInfo =>
          if (logger.isDebugEnabled) {
            logger.debug("Reading test case report [{}] from the file [{}]", codec.decode(sessionId), sessionFolderInfo)
          }
          sessionFolderInfo
        }
      }
      // Load test session data
      sessionData <- loadTestSessionDataForReport(sessionId, language)
      // Generate the report
      exportedReport <- {
        if (sessionData.isDefined) {
          val reportData = contentType match {
            case Some(Constants.MimeTypePDF) => (".report.pdf", (input: ReportGenerationInput) => {
              generateDetailedTestCaseReportPdf(input, sessionData.get, labelSupplier.getOrElse(() => Future.successful(Map.empty[Short, CommunityLabels])).apply(), reportSpecSupplier.getOrElse(() => reportHelper.createReportSpecs(None, language)).apply().withFileReferenceResolver(reportHelper.sessionFileReferenceResolver(sessionFolderInfo.path)), adminView, language)
            })
            case _ => (".report.xml", (input: ReportGenerationInput) => {
              generateDetailedTestCaseReportXml(input, sessionData.get, adminView, language)
            })
          }
          /*
           * The report name will be unique to ensure that reports never get cached. This is because:
           * - Pending test sessions will be expected to change.
           * - Completed test sessions may still have comment updates after having completed.
           */
          val exportedReport = new File(sessionFolderInfo.path.toFile, UUID.randomUUID().toString + reportData._1)
          // Given that reports never get cached, the `if` here is superfluous. However, we keep the then case in case we have a report caching case again.
          if (!exportedReport.exists() && sessionData.get.result.testCaseId.isDefined) {
            testCaseManager.getTestCase(sessionData.get.result.testCaseId.get.toString).flatMap(translateTestCase(_, language)).flatMap { testCase =>
              val list = getListOfTestSteps(sessionData.get.presentation, sessionFolderInfo.path.toFile, language)
              // The step contexts are only kept for the test session data export (see generateTestSessionDataExport).
              reportData._2.apply(ReportGenerationInput(list, exportedReport, testCase, sessionId, keepStepContexts = false)).map { _ =>
                Some(exportedReport)
              }
            }
          } else {
            Future.successful(Some(exportedReport))
          }
        } else {
          Future.successful(None)
        }
      }
      // Finalise the response
      result <- {
        if (exportedReport.exists(_.exists())) {
          Future.successful {
            SessionReportPath(Some(exportedReport.get.toPath), sessionFolderInfo)
          }
        } else {
          Future.successful {
            SessionReportPath(None, sessionFolderInfo)
          }
        }
      }
    } yield result
  }

  /**
   * Generates the XML and PDF report artefacts used for the test session data export archive. Unlike
   * [[generateDetailedTestCaseReport]], both artefacts are produced here from the *same* in-memory step
   * reports: before generating either, every file reference found in their contexts - a "___[[uuid]]___"
   * pointer to an already-decoupled file, or a small value still embedded inline as a data URL - is
   * rewritten in place to a resolved, user-friendly file name (see [[TestSessionDataFileNamer]]), so the
   * two reports cannot show different names for the same file.
   */
  def generateTestSessionDataExport(sessionId: String,
                                    labelSupplier: () => Future[Map[Short, CommunityLabels]],
                                    reportSpecSupplier: () => ReportSpecs,
                                    adminView: Boolean,
                                    language: String): Future[TestSessionDataExport] = {
    for {
      sessionFolderInfo <- repositoryUtils.getPathForTestSession(codec.decode(sessionId), isExpected = true)
      sessionData <- loadTestSessionDataForReport(sessionId, language)
      result <- {
        if (sessionData.isDefined && sessionData.get.result.testCaseId.isDefined) {
          testCaseManager.getTestCase(sessionData.get.result.testCaseId.get.toString).flatMap(translateTestCase(_, language)).flatMap { testCase =>
            val stepReports =getListOfTestSteps(sessionData.get.presentation, sessionFolderInfo.path.toFile, language)
            val references = testSessionDataFileNamer.collectReferences(stepReports)
            val dataFolder = repositoryUtils.getPathForTestSessionData(sessionFolderInfo, tempData = false)
            testSessionDataFileNamer.resolveNames(references, dataFolder).flatMap { fileNames =>
              // Rewrite the pointers once - the same mutated step reports feed both writers below.
              testSessionDataFileNamer.applyNames(references, fileNames)
              val inlineFileContents = testSessionDataFileNamer.inlineFileContents(references)
              // The names that now stand for the files, for the content displayed inline in the PDF report. The (small) contents
              // that were never stored in files are written to temporary files, deleted once the reports are produced.
              val temporaryFiles = ListBuffer[Path]()
              val namedFiles: Map[String, Path] = references.map { ref =>
                val file = ref.inlineContent match {
                  case Some(content) =>
                    val temporaryFile = repositoryUtils.getReportTempFile(".data")
                    Files.createDirectories(temporaryFile.getParent)
                    temporaryFiles += Files.write(temporaryFile, content)
                    temporaryFile
                  case None => dataFolder.resolve(ref.uuid)
                }
                s"[${fileNames.getOrElse(ref.uuid, ref.uuid)}]" -> file
              }.toMap
              val pdfInput = ReportGenerationInput(stepReports, new File(sessionFolderInfo.path.toFile, UUID.randomUUID().toString + ".reportData.pdf"), testCase, sessionId, keepStepContexts = true)
              val xmlInput = pdfInput.copy(exportedReportPath = new File(sessionFolderInfo.path.toFile, UUID.randomUUID().toString + ".reportData.xml"))
              val exportResult = for {
                labels <- labelSupplier.apply()
                pdfReportPath <- generateDetailedTestCaseReportPdf(pdfInput, sessionData.get, Future.successful(labels), reportSpecSupplier.apply().withFileReferenceResolver(reportHelper.sessionFileReferenceResolver(sessionFolderInfo.path, namedFiles)), adminView, language)
                xmlReportPath <- generateDetailedTestCaseReportXml(xmlInput, sessionData.get, adminView, language)
              } yield TestSessionDataExport(Some(xmlReportPath), Some(pdfReportPath), fileNames, inlineFileContents, sessionFolderInfo)
              exportResult.andThen { case _ => temporaryFiles.foreach(Files.deleteIfExists) }
            }
          }
        } else {
          Future.successful(TestSessionDataExport(None, None, Map.empty, Map.empty, sessionFolderInfo))
        }
      }
    } yield result
  }

  /**
   * Loads the data of a test session for its report. The test flag (if any) is presented in the report language: the
   * translations of its name and public name replace the stored ones (a missing translation of the public name leaves the
   * stored public name, never the translated name).
   */
  private def loadTestSessionDataForReport(testSessionId: String, language: String): Future[Option[TestSessionData]] = {
    loadTestSessionDataForReport(testSessionId).flatMap {
      // The names recorded with the session are presented with the translations recorded with it.
      case Some(data) => testResultTextsManager.translate(Option(data.result), language).map(result => Option(data.copy(result = result.get)))
      case None => Future.successful(None)
    }.flatMap {
      case Some(data) if data.flag.isDefined =>
        dataTranslationManager.testFlagTexts(List(data.flag.get.id), Some(language)).map { texts =>
          val translated = texts.get(data.flag.get.id).map { flagTexts =>
            data.flag.get.copy(
              name = flagTexts.name.getOrElse(data.flag.get.name),
              publicName = data.flag.get.publicName.map(publicName => flagTexts.publicName.getOrElse(publicName))
            )
          }
          Some(data.copy(flag = translated.orElse(data.flag)))
        }
      case other => Future.successful(other)
    }
  }

  /**
   * Presents the name, description and specification description of the (live) test case of a report in the report language.
   */
  private def translateTestCase(testCase: Option[models.TestCase], language: String): Future[Option[models.TestCase]] = {
    testCase match {
      case Some(tc) =>
        dataTranslationManager.testCaseTexts(Map(tc.id -> None), None, Some(language)).map { texts =>
          texts.get(tc.id).foreach { translated =>
            translated.name.foreach { name =>
              tc.shortname = name
              tc.fullname = name
            }
            translated.description.foreach(description => tc.description = Some(description))
            translated.specDescription.foreach(description => tc.specDescription = Some(description))
          }
          testCase
        }
      case None => Future.successful(None)
    }
  }

  private def loadTestSessionDataForReport(testSessionId: String): Future[Option[TestSessionData]] = {
    DB.run {
      PersistenceSchema.testResults
        .joinLeft(PersistenceSchema.testResultComments).on(_.testSessionId === _.testSessionId)
        .joinLeft(PersistenceSchema.testResultDefinitions).on(_._1.testSessionId === _.testSessionId)
        .joinLeft(PersistenceSchema.testFlags).on(_._1._1.flagId === _.id)
        .filter(_._1._1._1.testSessionId === testSessionId)
        .result
        .headOption
        .map {
          case Some(x) =>
            val testCasePresentation = x._1._2 match {
              case Some(presentation) =>
                XMLUtils.unmarshal(classOf[TestCase], new StreamSource(new StringReader(presentation.tpl)))
              case None =>
                throw new IllegalStateException("Test case definition not found for test session")
            }
            Some(TestSessionData(x._1._1._1, testCasePresentation, x._1._1._2, x._2))
          case None => None
        }
    }
  }

  /** Resolves the flag's name/colour for display, matching the effective values a viewer with the given
   * role would see (see [[models.TestFlags.effectiveName]]/[[models.TestFlags.effectiveColour]]). */
  private def resolveFlagDisplay(flag: TestFlags, adminView: Boolean): (String, String) = {
    if (adminView) {
      (flag.name, flag.colour)
    } else {
      (flag.effectiveName, flag.effectiveColour)
    }
  }

  private def generateDetailedTestCaseReportXml(input: ReportGenerationInput, testData: TestSessionData, adminView: Boolean, language: String): Future[Path] = {
    val reportPath = Paths.get(input.exportedReportPath.getAbsolutePath)
    for {
      overview <- Future.successful {
        val overview = new TestCaseOverviewReportType()
        overview.setLang(language)
        overview.setResult(TestResultType.fromValue(testData.result.result))
        testData.result.outputMessage.foreach { msgs =>
          msgs.split('\n').foreach { msg =>
            overview.getMessage.add(msg)
          }
        }
        overview.setSessionId(testData.result.sessionId)
        overview.setStartTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testData.result.startTime))
        if (testData.result.endTime.isDefined) {
          overview.setEndTime(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testData.result.endTime.get))
        }
        if (testData.comments.isDefined) {
          if (testData.comments.get.userComment.isDefined && testData.comments.get.userCommentTime.isDefined) {
            val comment = new TestCaseCommentType()
            comment.setComment(testData.comments.get.userComment.get)
            comment.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testData.comments.get.userCommentTime.get))
            overview.setUserComment(comment)
          }
          if (testData.comments.get.adminComment.isDefined && testData.comments.get.adminCommentTime.isDefined) {
            val comment = new TestCaseAdminCommentType()
            comment.setComment(testData.comments.get.adminComment.get)
            comment.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime(testData.comments.get.adminCommentTime.get))
            comment.setForcedResult(testData.comments.get.resultForced.nonEmpty)
            overview.setAdminComment(comment)
          }
        }
        if (testData.flag.isDefined) {
          val (name, _) = resolveFlagDisplay(testData.flag.get, adminView)
          overview.setFlag(name)
        }
        if (input.testCase.isDefined) {
          overview.setId(input.testCase.get.identifier)
          overview.setMetadata(new Metadata())
          overview.getMetadata.setName(input.testCase.get.fullname)
          overview.getMetadata.setDescription(input.testCase.get.description.orNull)
          overview.getMetadata.setVersion(StringUtils.trimToNull(input.testCase.get.version))
        }
        if (input.stepReports.nonEmpty) {
          overview.setSteps(new TestCaseStepsType())
          input.stepReports.foreach { stepReport =>
            val report = new TestCaseStepReportType()
            report.setId(stepReport.getWrapped.getId)
            report.setDescription(stepReport.getTitle)
            report.setReport(stepReport.getWrapped)
            overview.getSteps.getStep.add(report)
          }
        }
        overview
      }
      reportPath <- {
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          ReportGenerator.getInstance().writeTestCaseOverviewXmlReport(overview, fos, input.keepStepContexts)
          fos.flush()
        }
        Future.successful(reportPath)
      }
    } yield reportPath
  }

  private def generateDetailedTestCaseReportPdf(input: ReportGenerationInput, testData: TestSessionData, labels: Future[Map[Short, CommunityLabels]], specs: ReportSpecs, adminView: Boolean, language: String): Future[Path] = {
    val reportPath = Paths.get(input.exportedReportPath.getAbsolutePath)
    for {
      // Overview
      overview <- {
        val overview = new TestCaseOverview()
        overview.setTitle(reportHelper.text(language, "report.testCase.title"))
        // Labels
        labels.map { labels =>
          overview.setLabelDomain(communityLabelManager.getLabel(labels, models.Enums.LabelType.Domain))
          overview.setLabelSpecification(communityLabelManager.getLabel(labels, models.Enums.LabelType.Specification))
          overview.setLabelActor(communityLabelManager.getLabel(labels, models.Enums.LabelType.Actor))
          overview.setLabelOrganisation(communityLabelManager.getLabel(labels, models.Enums.LabelType.Organisation))
          overview.setLabelSystem(communityLabelManager.getLabel(labels, models.Enums.LabelType.System))
          overview
        }
      }
      // Result
      overview <- Future {
        // Test results
        val testResult = testData.result
        overview.setReportResult(testResult.result)
        testResult.outputMessage.foreach { msgs =>
          overview.setOutputMessages(new util.ArrayList())
          msgs.split('\n').foreach { msg =>
            overview.getOutputMessages.add(msg)
          }
        }
        overview.setSessionId(testResult.sessionId)
        // Start time
        val start = testResult.startTime
        overview.setStartTime(TimeUtil.formatDateTime(start))
        // End time
        if (testResult.endTime.isDefined) {
          val end = testResult.endTime.get
          overview.setEndTime(TimeUtil.formatDateTime(end))
        }
        // Comments
        if (testData.comments.isDefined) {
          if (testData.comments.get.userComment.isDefined && testData.comments.get.userCommentTime.isDefined) {
            overview.setUserComment(new TestCaseOverview.UserComment(
              testData.comments.get.userComment.get,
              TimeUtil.formatDateTime(testData.comments.get.userCommentTime.get)
            ))
          }
          if (testData.comments.get.adminComment.isDefined && testData.comments.get.adminCommentTime.isDefined) {
            overview.setAdminComment(new TestCaseOverview.AdminComment(
              testData.comments.get.adminComment.get,
              TimeUtil.formatDateTime(testData.comments.get.adminCommentTime.get),
              testData.comments.get.resultForced.nonEmpty,
              testData.comments.get.userCommentTime.isEmpty || testData.comments.get.userCommentTime.get.before(testData.comments.get.adminCommentTime.get)
            ))
          }
        }
        if (testData.flag.isDefined) {
          val (name, colour) = resolveFlagDisplay(testData.flag.get, adminView)
          overview.setFlag(new TestCaseOverview.Flag(name, colour))
        }
        if (testResult.testCase.isDefined) {
          overview.setTestName(testResult.testCase.get)
        } else {
          overview.setTestName("-")
        }
        if (testResult.system.isDefined) {
          overview.setSystem(testResult.system.get)
        } else {
          overview.setSystem("-")
        }
        if (testResult.organization.isDefined) {
          overview.setOrganisation(testResult.organization.get)
        } else {
          overview.setOrganisation("-")
        }
        if (testResult.actor.isDefined) {
          overview.setTestActor(testResult.actor.get)
        } else {
          overview.setTestActor("-")
        }
        if (testResult.specification.isDefined) {
          overview.setTestSpecification(testResult.specification.get)
        } else {
          overview.setTestSpecification("-")
        }
        if (testResult.domain.isDefined) {
          overview.setTestDomain(testResult.domain.get)
        } else {
          overview.setTestDomain("-")
        }
        if (input.testCase.isDefined) {
          if (input.testCase.get.description.isDefined) {
            overview.setTestDescription(input.testCase.get.description.get)
          }
          overview.setSpecReference(input.testCase.get.specReference.orNull)
          overview.setSpecDescription(input.testCase.get.specDescription.orNull)
          overview.setSpecLink(input.testCase.get.specLink.orNull)
        } else {
          // This is a deleted test case - get data as possible from TestResult
          overview.setTestDescription("-")
        }
        for (stepReport <- input.stepReports) {
          overview.getSteps.add(ReportGenerator.getInstance().fromTestStepReportType(stepReport.getWrapped, stepReport.getTitle, specs))
        }
        if (overview.getSteps.isEmpty) {
          overview.setSteps(null)
        }
        overview
      }
      // Documentation and logs
      overview <- {
        if (input.testCase.isDefined) {
          for {
            // Documentation
            overview <- {
              if (specs.isIncludeDocumentation) {
                testCaseManager.getTestCaseDocumentation(input.testCase.get.id).map { documentation =>
                  if (documentation.isDefined) {
                    overview.setDocumentation(documentation.get)
                  }
                  overview
                }
              } else {
                Future.successful(overview)
              }
            }
            // Logs
            overview <- {
              if (specs.isIncludeLogs) {
                testResultManager.getTestSessionLog(input.sessionId, isExpected = true).map { logContents =>
                  if (logContents.isDefined && logContents.get.nonEmpty) {
                    overview.setLogMessages(logContents.get.asJava)
                  }
                  overview
                }
              } else {
                Future.successful(overview)
              }
            }
          } yield overview
        } else {
          Future.successful(overview)
        }
      }
      reportPath <- {
        // Needed if no reports have been received.
        Files.createDirectories(reportPath.getParent)
        Using.resource(Files.newOutputStream(reportPath)) { fos =>
          try {
            ReportGenerator.getInstance().writeTestCaseOverviewReport(overview, fos, specs)
          } catch {
            case e: Exception =>
              throw new IllegalStateException("Unable to generate PDF report", e)
          }
        }
        Future.successful(reportPath)
      }
    } yield reportPath
  }

  private def getStepDescriptionForReport(testStep: TestStep): Option[String] = {
    if (StringUtils.isBlank(testStep.getDesc)) {
      testStep match {
        case step: tpl.Sequence => Option(step.getTitle)
        case step: FlowStep => Option(step.getTitle)
        case step: DecisionStep => Option(step.getTitle)
        case step: UserInteractionStep => Option(step.getTitle)
        case _ => None
      }
    } else {
      Some(testStep.getDesc)
    }
  }

  private def collectStepReports(testStep: TestStep, collectedSteps: ListBuffer[TitledTestStepReportType], folder: File, language: String): Unit = {
    val reportFile = new File(folder, testStep.getId + ".xml")
    if (reportFile.exists()) {
      val stepReport = new TitledTestStepReportType()
      val sequenceNumber = collectedSteps.size + 1
      getStepDescriptionForReport(testStep) match {
        case Some(stepDescription) => stepReport.setTitle(reportHelper.text(language, "report.step.titleWithDescription", "number" -> sequenceNumber, "description" -> stepDescription))
        case None => stepReport.setTitle(reportHelper.text(language, "report.step.titleWithNumber", "number" -> sequenceNumber))
      }
      Using (Files.newInputStream(Paths.get(reportFile.getAbsolutePath))) { stream =>
        val report = XMLUtils.unmarshal(classOf[TestStepStatus], new StreamSource(stream))
        stepReport.setWrapped(report.getReport)
        if (report.getReport != null && report.getReport.isInstanceOf[TAR]
          && report.getReport.asInstanceOf[TAR].getReports != null
          && report.getReport.asInstanceOf[TAR].getReports.getReports.isEmpty
          && report.getReport.asInstanceOf[TAR].getReports.getInfoOrWarningOrError.isEmpty) {
          // If not set to null this would result in an empty element that is not schema-valid.
          report.getReport.asInstanceOf[TAR].setReports(null)
        }
        collectedSteps += stepReport
      }
      //convert string in xml format into its object representation
      // Process child steps as well if applicable
      testStep match {
        case step: GroupStep =>
          collectStepReportsForSequence(step, collectedSteps, folder, language)
        case step: DecisionStep =>
          collectStepReportsForSequence(step.getThen, collectedSteps, folder, language)
          if (step.getElse != null) {
            collectStepReportsForSequence(step.getElse, collectedSteps, folder, language)
          }
        case step: FlowStep =>
          import scala.jdk.CollectionConverters._
          for (thread <- step.getThread.asScala) {
            collectStepReportsForSequence(thread, collectedSteps, folder, language)
          }
        case step: LoopStep =>
          /*
           The sequence contained in the loop are the set of steps from the test definition.
           We need to check for specific iterations (1-indexed) against the recorded step reports to see what we include.
           */
          import scala.jdk.CollectionConverters._
          var index = 1
          while (Files.exists(Path.of(folder.toString, step.getId+"["+index+"].xml"))) {
            // We have an iteration.
            for (childStep <- step.getSteps.asScala) {
              /*
               Child steps in the loop definition are set with a fixed index of "1". We replace these with the iteration's
               index and then check to see if we have reports to add.
               */
              val prefixToLookFor = step.getId+"[1]"
              val prefixToUse = step.getId+"["+index+"]"
              replaceIdPrefix(childStep, prefixToLookFor, prefixToUse)
              collectStepReports(childStep, collectedSteps, folder, language)
              // Reset the IDs for the next iteration.
              replaceIdPrefix(childStep, prefixToUse, prefixToLookFor)
            }
            index += 1
          }
        case _ =>
      }
    }
  }

  private def replaceIdPrefix(step: TestStep, prefixToLookFor: String, prefixToUse: String): Unit = {
    step.setId(prefixToUse+ Strings.CS.removeStart(step.getId, prefixToLookFor))
    step match {
      case step: GroupStep =>
        replaceIdPrefixForSequence(step, prefixToLookFor, prefixToUse)
      case step: DecisionStep =>
        replaceIdPrefixForSequence(step.getThen, prefixToLookFor, prefixToUse)
        if (step.getElse != null) {
          replaceIdPrefixForSequence(step.getElse, prefixToLookFor, prefixToUse)
        }
      case step: FlowStep =>
        import scala.jdk.CollectionConverters._
        for (thread <- step.getThread.asScala) {
          replaceIdPrefixForSequence(thread, prefixToLookFor, prefixToUse)
        }
      case step: LoopStep =>
        import scala.jdk.CollectionConverters._
        for (childStep <- step.getSteps.asScala) {
          replaceIdPrefix(childStep, prefixToLookFor, prefixToUse)
        }
      case _ =>
    }
  }

  private def replaceIdPrefixForSequence(stepSequence: com.gitb.tpl.Sequence, prefixToLookFor: String, prefixToUse: String): Unit = {
    import scala.jdk.CollectionConverters._
    for (step <- stepSequence.getSteps.asScala) {
      replaceIdPrefix(step, prefixToLookFor, prefixToUse)
    }
  }

  private def collectStepReportsForSequence(testStepSequence: com.gitb.tpl.Sequence, collectedSteps: ListBuffer[TitledTestStepReportType], folder: File, language: String): Unit = {
    import scala.jdk.CollectionConverters._
    for (testStep <- testStepSequence.getSteps.asScala) {
      collectStepReports(testStep, collectedSteps, folder, language)
    }
  }

  def getListOfTestSteps(testPresentation: TestCase, folder: File, language: String): List[TitledTestStepReportType] = {
    val buffer = ListBuffer[TitledTestStepReportType]()
    collectStepReportsForSequence(testPresentation.getSteps, buffer, folder, language)
    buffer.toList
  }

}
