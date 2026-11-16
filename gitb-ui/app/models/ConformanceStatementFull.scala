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

import utils.TimeUtil

import java.sql.Timestamp

class ConformanceStatementFull(
    val communityId: Long,
    val communityName: String,
    val organizationId: Long,
    val organizationName: String,
    systemId: Long,
    val systemName: String,
    val systemBadgeKey: String,
    val systemDescription: Option[String],
    val systemVersion: Option[String],
    domainId: Long,
    domainName: String,
    domainNameFull: String,
    domainDescription: Option[String],
    domainReportMetadata: Option[String],
    actorId: Long,
    actorName: String,
    actorFull: String,
    actorDescription: Option[String],
    actorReportMetadata: Option[String],
    val actorApiKey: String,
    specificationId: Long,
    specificationName: String,
    specificationNameFull: String,
    specificationDescription: Option[String],
    specificationReportMetadata: Option[String],
    specificationDisplayOrder: Short,
    specificationGroupId: Option[Long],
    specificationGroupName: Option[String],
    specificationGroupDescription: Option[String],
    specificationGroupReportMetadata: Option[String],
    val specificationGroupNameFull: Option[String],
    specificationGroupDisplayOrder: Option[Short],
    val specificationGroupOptionName: String,
    val specificationGroupOptionNameFull: String,
    val testSuiteId: Option[Long],
    val testSuiteName: Option[String],
    val testSuiteDescription: Option[String],
    val testSuiteSpecReference: Option[String],
    val testSuiteSpecDescription: Option[String],
    val testSuiteSpecLink: Option[String],
    val testSuiteVersion: String,
    val testSuiteOrder: Option[Short],
    val testCaseId: Option[Long],
    val testCaseName: Option[String],
    val testCaseDescription: Option[String],
    val testCaseOptional: Option[Boolean],
    val testCaseDisabled: Option[Boolean],
    val testCaseTags: Option[String],
    val testCaseOrder: Option[Short],
    val testCaseSpecReference: Option[String],
    val testCaseSpecDescription: Option[String],
    val testCaseSpecLink: Option[String],
    val testCaseVersion: String,
    val testCaseGroupId: Option[Long],
    val testCaseGroupIdentifier: Option[String],
    val testCaseGroupName: Option[String],
    val testCaseGroupDescription: Option[String],
    result: String,
    val outputMessage: Option[String],
    val sessionId: Option[String],
    updateTime: Option[Timestamp],
    completedTests: Long,
    failedTests: Long,
    undefinedTests: Long,
    completedOptionalTests: Long,
    failedOptionalTests: Long,
    undefinedOptionalTests: Long,
    completedTestsToConsider: Long,
    failedTestsToConsider: Long,
    undefinedTestsToConsider: Long
) extends ConformanceStatement(
  domainId, domainName, domainNameFull, domainDescription, domainReportMetadata,
  actorId, actorName, actorFull, actorDescription, actorReportMetadata,
  specificationId, specificationName, specificationNameFull, specificationDescription, specificationReportMetadata, systemId,
  result, updateTime,
  completedTests, failedTests, undefinedTests,
  completedOptionalTests, failedOptionalTests, undefinedOptionalTests,
  completedTestsToConsider, failedTestsToConsider, undefinedTestsToConsider,
  specificationGroupId, specificationGroupName, specificationGroupDescription, specificationGroupReportMetadata, specificationDisplayOrder, specificationGroupDisplayOrder) {


  override def copy(): ConformanceStatementFull = {
    copyWithDomain(this.domainName, this.domainNameFull, this.domainDescription)
  }

  /**
   * A copy of this statement with the given texts for its domain (e.g. their translations).
   */
  def copyWithDomain(domainName: String, domainNameFull: String, domainDescription: Option[String]): ConformanceStatementFull = {
    copyWithTexts(domainName, domainNameFull, domainDescription, this.specificationName, this.specificationNameFull, this.specificationDescription,
      this.specificationGroupName, this.specificationGroupDescription, this.specificationGroupNameFull, this.specificationGroupOptionName, this.specificationGroupOptionNameFull,
      this.actorFull, this.actorDescription)
  }

  /**
   * A copy of this statement with the given texts for its actor (e.g. their translations).
   */
  def copyWithActor(actorFull: String, actorDescription: Option[String]): ConformanceStatementFull = {
    copyWithTexts(this.domainName, this.domainNameFull, this.domainDescription, this.specificationName, this.specificationNameFull, this.specificationDescription,
      this.specificationGroupName, this.specificationGroupDescription, this.specificationGroupNameFull, this.specificationGroupOptionName, this.specificationGroupOptionNameFull,
      actorFull, actorDescription)
  }

  /**
   * A copy of this statement with the given texts for its specification and specification group (e.g. their
   * translations). The names of the specification are those that are presented (that may include the group's name).
   */
  def copyWithSpecification(specificationName: String, specificationNameFull: String, specificationDescription: Option[String],
                            specificationGroupName: Option[String], specificationGroupDescription: Option[String], specificationGroupNameFull: Option[String],
                            specificationGroupOptionName: String, specificationGroupOptionNameFull: String): ConformanceStatementFull = {
    copyWithTexts(this.domainName, this.domainNameFull, this.domainDescription, specificationName, specificationNameFull, specificationDescription,
      specificationGroupName, specificationGroupDescription, specificationGroupNameFull, specificationGroupOptionName, specificationGroupOptionNameFull,
      this.actorFull, this.actorDescription)
  }

  /**
   * A copy of this statement with the given texts for its test suite and test case (e.g. their translations).
   */
  def copyWithTests(testSuiteName: Option[String], testSuiteDescription: Option[String], testSuiteSpecDescription: Option[String],
                    testCaseName: Option[String], testCaseDescription: Option[String], testCaseTags: Option[String], testCaseSpecDescription: Option[String],
                    testCaseGroupName: Option[String] = this.testCaseGroupName, testCaseGroupDescription: Option[String] = this.testCaseGroupDescription): ConformanceStatementFull = {
    copyWithTexts(this.domainName, this.domainNameFull, this.domainDescription, this.specificationName, this.specificationNameFull, this.specificationDescription,
      this.specificationGroupName, this.specificationGroupDescription, this.specificationGroupNameFull, this.specificationGroupOptionName, this.specificationGroupOptionNameFull,
      this.actorFull, this.actorDescription,
      testSuiteName, testSuiteDescription, testSuiteSpecDescription, testCaseName, testCaseDescription, testCaseTags, testCaseSpecDescription,
      testCaseGroupName, testCaseGroupDescription)
  }

  private def copyWithTexts(domainName: String, domainNameFull: String, domainDescription: Option[String],
                            specificationName: String, specificationNameFull: String, specificationDescription: Option[String],
                            specificationGroupName: Option[String], specificationGroupDescription: Option[String], specificationGroupNameFull: Option[String],
                            specificationGroupOptionName: String, specificationGroupOptionNameFull: String,
                            actorFull: String, actorDescription: Option[String],
                            testSuiteName: Option[String] = this.testSuiteName, testSuiteDescription: Option[String] = this.testSuiteDescription, testSuiteSpecDescription: Option[String] = this.testSuiteSpecDescription,
                            testCaseName: Option[String] = this.testCaseName, testCaseDescription: Option[String] = this.testCaseDescription, testCaseTags: Option[String] = this.testCaseTags,
                            testCaseSpecDescription: Option[String] = this.testCaseSpecDescription,
                            testCaseGroupName: Option[String] = this.testCaseGroupName, testCaseGroupDescription: Option[String] = this.testCaseGroupDescription): ConformanceStatementFull = {
    new ConformanceStatementFull(
      this.communityId,
      this.communityName,
      this.organizationId,
      this.organizationName,
      this.systemId,
      this.systemName,
      this.systemBadgeKey,
      this.systemDescription,
      this.systemVersion,
      this.domainId,
      domainName,
      domainNameFull,
      domainDescription,
      this.domainReportMetadata,
      this.actorId,
      this.actorName,
      actorFull,
      actorDescription,
      this.actorReportMetadata,
      this.actorApiKey,
      this.specificationId,
      specificationName,
      specificationNameFull,
      specificationDescription,
      this.specificationReportMetadata,
      this.specificationDisplayOrder,
      this.specificationGroupId,
      specificationGroupName,
      specificationGroupDescription,
      this.specificationGroupReportMetadata,
      specificationGroupNameFull,
      this.specificationGroupDisplayOrder,
      specificationGroupOptionName,
      specificationGroupOptionNameFull,
      this.testSuiteId,
      testSuiteName,
      testSuiteDescription,
      this.testSuiteSpecReference,
      testSuiteSpecDescription,
      this.testSuiteSpecLink,
      this.testSuiteVersion,
      this.testSuiteOrder,
      this.testCaseId,
      testCaseName,
      testCaseDescription,
      this.testCaseOptional,
      this.testCaseDisabled,
      testCaseTags,
      this.testCaseOrder,
      this.testCaseSpecReference,
      testCaseSpecDescription,
      this.testCaseSpecLink,
      this.testCaseVersion,
      this.testCaseGroupId,
      this.testCaseGroupIdentifier,
      testCaseGroupName,
      testCaseGroupDescription,
      this.result,
      this.outputMessage,
      this.sessionId,
      TimeUtil.copyTimestamp(this.updateTime),
      this.completedTests,
      this.failedTests,
      this.undefinedTests,
      this.completedOptionalTests,
      this.failedOptionalTests,
      this.undefinedOptionalTests,
      this.completedTestsToConsider,
      this.failedTestsToConsider,
      this.undefinedTestsToConsider
    )
  }

}