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

import com.gitb.tr.TestResultType
import controllers.dto.ParameterInfo
import managers.CsvExportManager.ExportContext
import models.Enums.{LabelType, ReportType, UserRole}
import models.{CommunityLabels, ConformanceStatementFull, ReportFileInfo, TestResult}
import org.apache.commons.io.FileUtils
import org.apache.pekko.NotUsed
import org.apache.pekko.stream.Materializer
import org.apache.pekko.stream.scaladsl.Source
import persistence.db.PersistenceSchema
import play.api.db.slick.DatabaseConfigProvider
import utils.{CsvUtil, ReportNameResolver, RepositoryUtils, TimeUtil}

import javax.inject.{Inject, Singleton}
import scala.concurrent.{ExecutionContext, Future}

object CsvExportManager {

  /**
   * The information that determines the texts, columns and file name of an export.
   *
   * @param role The requesting user's role.
   * @param communityDomain The domain the user's community is linked to (if any).
   * @param labels The labels of the user's community in the export's language.
   * @param settingsCommunityId The community whose report settings determine the file name.
   */
  private case class ExportContext(role: Short, communityDomain: Option[Long], labels: Map[Short, CommunityLabels], settingsCommunityId: Long) {
    def isCommunityAdmin: Boolean = role == UserRole.CommunityAdmin.id.toShort
  }

}

/**
 * Builds the CSV exports of the test session and conformance statement search results, with headers and values in the
 * requested language. Exports are written to a file in the report temp folder (to be deleted once sent).
 *
 * The file name follows the report settings of the community the export relates to, in the same way as for other
 * reports (the community of the report's subject, otherwise the requesting user's community): the community the
 * search is limited to, or the community of the organisation it is limited to, or else the user's community.
 */
@Singleton
class CsvExportManager @Inject() (dbConfigProvider: DatabaseConfigProvider,
                                  i18nManager: I18nManager,
                                  communityLabelManager: CommunityLabelManager,
                                  reportManager: ReportManager,
                                  repositoryUtils: RepositoryUtils)
                                 (implicit ec: ExecutionContext, materializer: Materializer) extends BaseManager(dbConfigProvider) {

  import dbConfig.profile.api._

  /**
   * CSV export of test sessions.
   *
   * @param results The sessions to export (streamed).
   * @param completed Whether these are completed sessions (adds the end time, result and obsolete flag).
   * @param withOrganisation Whether to include the organisation (not for the sessions of a specific organisation).
   * @param parameterInfo The organisation and system properties to include (if any).
   * @param communityId The community the search is limited to (if a single one).
   * @param organisationId The organisation the search is limited to (if any).
   * @param userId The requesting user.
   * @param language The language of the export.
   */
  def testSessions(results: Source[TestResult, NotUsed], completed: Boolean, withOrganisation: Boolean, parameterInfo: Option[ParameterInfo],
                   communityId: Option[Long], organisationId: Option[Long], userId: Long, language: String): Future[ReportFileInfo] = {
    val reportType = if (completed) ReportType.CompletedSessionsExport else ReportType.ActiveSessionsExport
    exportContext(userId, communityId, organisationId, language).flatMap { context =>
      val headers = List.newBuilder[String]
      headers ++= List(
        text(language, "common.term.session"),
        label(context, LabelType.Domain),
        label(context, LabelType.Specification),
        label(context, LabelType.Actor),
        text(language, "common.term.testSuite"),
        text(language, "common.term.testCase")
      )
      if (withOrganisation) headers += label(context, LabelType.Organisation)
      headers ++= List(label(context, LabelType.System), text(language, "common.term.startTime"))
      if (completed) {
        headers ++= List(text(language, "common.term.endTime"), text(language, "common.term.result"), text(language, "common.term.obsolete"))
      }
      parameterInfo.foreach(info => headers ++= parameterHeaders(context, language, info))
      val rows = results.map { result =>
        val row = List.newBuilder[Option[String]]
        row ++= List(Some(result.sessionId), result.domain, result.specification, result.actor, result.testSuite, result.testCase)
        if (withOrganisation) row += result.organization
        row ++= List(result.system, Some(TimeUtil.serializeTimestamp(result.startTime)))
        if (completed) {
          row ++= List(
            result.endTime.map(TimeUtil.serializeTimestamp),
            Some(resultText(language, result.result)),
            Some(text(language, if (isObsolete(result)) "common.term.yes" else "common.term.no"))
          )
        }
        parameterInfo.foreach(info => row ++= parameterValues(info, result.organizationId, result.systemId))
        row.result()
      }
      writeExport(reportType, context, headers.result(), rows)
    }
  }

  /**
   * CSV export of conformance statements (one row per test case).
   *
   * @param statements The statements to export (streamed).
   * @param parameterInfo The organisation and system properties to include (if any).
   * @param communityId The community the search is limited to (if a single one).
   * @param organisationId The organisation the search is limited to (if any).
   * @param userId The requesting user.
   * @param language The language of the export.
   */
  def conformanceStatements(statements: Source[ConformanceStatementFull, NotUsed], parameterInfo: Option[ParameterInfo],
                            communityId: Option[Long], organisationId: Option[Long], userId: Long, language: String): Future[ReportFileInfo] = {
    exportContext(userId, communityId, organisationId, language).flatMap { context =>
      val withCommunity = !context.isCommunityAdmin
      val withDomain = !context.isCommunityAdmin || context.communityDomain.isEmpty
      val headers = List.newBuilder[String]
      if (withCommunity) headers += text(language, "common.term.community")
      headers += label(context, LabelType.Organisation)
      parameterInfo.foreach(info => headers ++= organisationParameterHeaders(context, language, info))
      headers += label(context, LabelType.System)
      parameterInfo.foreach(info => headers ++= systemParameterHeaders(context, language, info))
      if (withDomain) headers += label(context, LabelType.Domain)
      headers ++= List(
        label(context, LabelType.Specification),
        label(context, LabelType.Actor),
        text(language, "common.term.testSuite"),
        text(language, "common.term.testCase"),
        text(language, "common.term.result")
      )
      val rows = statements.map { statement =>
        val row = List.newBuilder[Option[String]]
        if (withCommunity) row += Some(statement.communityName)
        row += Some(statement.organizationName)
        parameterInfo.foreach(info => row ++= organisationParameterValues(info, Some(statement.organizationId)))
        row += Some(statement.systemName)
        parameterInfo.foreach(info => row ++= systemParameterValues(info, Some(statement.systemId)))
        if (withDomain) row += Some(statement.domainName)
        row ++= List(
          Some(statement.specificationName),
          Some(statement.actorFull),
          statement.testSuiteName,
          statement.testCaseName,
          Some(resultText(language, statement.result))
        )
        row.result()
      }
      writeExport(ReportType.ConformanceStatementsExport, context, headers.result(), rows)
    }
  }

  /**
   * Write the export to a file in the report temp folder (row by row, as they are streamed), named as defined by the
   * report settings.
   */
  private def writeExport(reportType: ReportType.ReportType, context: ExportContext, headers: Seq[String], rows: Source[Seq[Option[String]], NotUsed]): Future[ReportFileInfo] = {
    reportManager.getReportSettings(context.settingsCommunityId, reportType).flatMap { settings =>
      val file = repositoryUtils.getReportTempFile(".csv")
      Future(CsvUtil.open(file, headers))
        .flatMap { writer =>
          rows.runForeach(writer.writeLine).andThen(_ => writer.close())
        }
        .map { _ =>
          ReportFileInfo(file, reportManager.resolveReportFileName(reportType, settings.fileNameExpression, ReportNameResolver.ReportNameContext(), "csv"))
        }
        .recover {
          case e: Throwable =>
            FileUtils.deleteQuietly(file.toFile)
            throw e
        }
    }
  }

  private def exportContext(userId: Long, communityId: Option[Long], organisationId: Option[Long], language: String): Future[ExportContext] = {
    DB.run(for {
      userInfo <- PersistenceSchema.users
        .join(PersistenceSchema.organizations).on(_.organization === _.id)
        .join(PersistenceSchema.communities).on(_._2.community === _.id)
        .filter(_._1._1.id === userId)
        .map(x => (x._1._1.role, x._2.domain, x._2.id))
        .result
        .head
      labels <- communityLabelManager.getLabelsInternal(userInfo._3, language)
      settingsCommunityId <- {
        if (communityId.isDefined) {
          DBIO.successful(communityId)
        } else if (organisationId.isDefined) {
          PersistenceSchema.organizations.filter(_.id === organisationId.get).map(_.community).result.headOption
        } else {
          DBIO.successful(None)
        }
      }
    } yield ExportContext(userInfo._1, userInfo._2, labels, settingsCommunityId.getOrElse(userInfo._3)))
  }

  private def text(language: String, key: String, params: Map[String, Any] = Map.empty): String = {
    i18nManager.text(language, key, params)
  }

  private def label(context: ExportContext, labelType: LabelType.LabelType): String = {
    communityLabelManager.getLabel(context.labels, labelType)
  }

  private def resultText(language: String, result: String): String = {
    if (result == TestResultType.SUCCESS.value()) {
      text(language, "enum.testResult.success")
    } else if (result == TestResultType.FAILURE.value()) {
      text(language, "enum.testResult.failure")
    } else if (result == TestResultType.WARNING.value()) {
      text(language, "enum.testResult.warning")
    } else {
      text(language, "enum.testResult.incomplete")
    }
  }

  /**
   * A session is obsolete if any of the elements it relates to has been deleted (same as in its JSON representation).
   */
  private def isObsolete(result: TestResult): Boolean = {
    !(result.testSuiteId.isDefined && result.testCaseId.isDefined && result.systemId.isDefined && result.organizationId.isDefined
      && result.communityId.isDefined && result.domainId.isDefined && result.specificationId.isDefined && result.actorId.isDefined)
  }

  private def parameterHeaders(context: ExportContext, language: String, info: ParameterInfo): List[String] = {
    organisationParameterHeaders(context, language, info) ++ systemParameterHeaders(context, language, info)
  }

  private def organisationParameterHeaders(context: ExportContext, language: String, info: ParameterInfo): List[String] = {
    val organisationLabel = label(context, LabelType.Organisation)
    info.orgDefinitions.map(param => text(language, "sessions.dashboard.exportOrganisationProperty", Map("organisation" -> organisationLabel, "property" -> param.testKey)))
  }

  private def systemParameterHeaders(context: ExportContext, language: String, info: ParameterInfo): List[String] = {
    val systemLabel = label(context, LabelType.System)
    info.sysDefinitions.map(param => text(language, "sessions.dashboard.exportSystemProperty", Map("system" -> systemLabel, "property" -> param.testKey)))
  }

  private def parameterValues(info: ParameterInfo, organisationId: Option[Long], systemId: Option[Long]): List[Option[String]] = {
    organisationParameterValues(info, organisationId) ++ systemParameterValues(info, systemId)
  }

  private def organisationParameterValues(info: ParameterInfo, organisationId: Option[Long]): List[Option[String]] = {
    val values = organisationId.flatMap(info.orgValues.get).getOrElse(Map.empty)
    info.orgDefinitions.map(param => values.get(param.id))
  }

  private def systemParameterValues(info: ParameterInfo, systemId: Option[Long]): List[Option[String]] = {
    val values = systemId.flatMap(info.sysValues.get).getOrElse(Map.empty)
    info.sysDefinitions.map(param => values.get(param.id))
  }

}
