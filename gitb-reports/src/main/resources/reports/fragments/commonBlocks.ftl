<#macro subTitle text link="">
    <div class="sub-title">
        <div class="sub-title-text">${escape(text)}</div>
        <#if link != "">
            <div class="sub-title-link"><a href="#${link}">${t('report.common.top')}</a></div>
        </#if>
    </div>
</#macro>
<#--
    The page of a test case with its overview and executed steps.
    - title: the title of the page.
    - topLink: the ID of the element the "Top" link of the title leads to (empty for no link).
-->
<#macro testCaseReport testSuite testCase anchorId title topLink>
    <div id="${anchorId}" class="test-case-report">
        <@subTitle title topLink/>
        <div class="section">
            <div class="section-title">
                <div>${t('report.common.overview')}</div>
            </div>
            <div class="section-content">
                <div class="columns">
                    <div class="column left">
                        <table>
                            <tr>
                                <td class="cell-label">${t('report.statement.testCase')}</td>
                                <td class="cell-value">${escape(testCase.testName)}</td>
                            </tr>
                        </table>
                    </div>
                    <div class="column right">
                        <table>
                            <tr>
                                <td class="cell-label">${t('report.statement.testSuite')}</td>
                                <td class="cell-value">${escape(testSuite.testSuiteName)}</td>
                            </tr>
                        </table>
                    </div>
                </div>
                <#if testCase.testDescription??>
                    <div class="columns">
                        <div class="column single">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.common.description')}</td>
                                    <td class="cell-value">${escape(testCase.testDescription)}</td>
                                </tr>
                            </table>
                        </div>
                    </div>
                </#if>
                <#if testCase.specReference?? || testCase.specDescription?? || testCase.specLink??>
                    <div class="separator"></div>
                    <div class="columns">
                        <div class="column single">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.common.reference')}</td>
                                    <td class="cell-value"><@specificationInfo testCase.specReference testCase.specDescription testCase.specLink/></td>
                                </tr>
                            </table>
                        </div>
                    </div>
                </#if>
                <div class="separator"></div>
                <div class="session-result">
                    <div class="columns">
                        <div class="column left">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.common.result')}</td>
                                    <td class="cell-value"><div class="value-inline result background-${testCase.reportResult}">${printResult(testCase.reportResult)}</div></td>
                                </tr>
                            </table>
                        </div>
                        <div class="column right">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.common.startTime')}</td>
                                    <td class="cell-value">${testCase.startTime}</td>
                                    <#if testCase.endTime??>
                                        <td class="cell-label-end-time">${t('report.common.endTime')}</td>
                                        <td class="cell-value">${testCase.endTime}</td>
                                    </#if>
                                </tr>
                                <#if testCase.sessionId??>
                                    <tr>
                                        <td class="cell-label">${t('report.common.sessionId')}</td>
                                        <td class="cell-value"<#if testCase.endTime??> colspan="3"</#if>>${testCase.sessionId}</td>
                                    </tr>
                                </#if>
                            </table>
                        </div>
                    </div>
                    <#if testCase.outputMessages??>
                        <div class="row output-message ${testCase.reportResult}"><#t>
                            <#list testCase.outputMessages as message><#t>
                                <div>${escape(message)}</div><#t>
                            </#list><#t>
                        </div><#t>
                    </#if>
                </div>
            </div>
        </div>
        <#if testCase.steps??>
            <div class="section">
                <div class="section-title">
                    <div>${t('report.statement.steps')}</div>
                </div>
                <div class="section-content">
                    <@printStepsOverview testCase.steps false />
                </div>
            </div>
        </#if>
    </div>
</#macro>
<#macro printStepsOverview steps withLinks=false>
    <div class="step-pills"><#list steps as step><#assign index = step?counter><div class="step-pill">
        <div class="step-text value-inline"><#if withLinks><a class="page-link" href="#step-${index}">${escape(step.title?keep_before(":"))}</a><#else>${escape(step.title?keep_before(":"))}</#if><#if (step.title?keep_after(":"))?has_content>: </#if>${escape(step.title?keep_after(":"))}</div>
        <div class="step-icon icon value-inline"><img class="icon-img" src="classpath:reports/images/icon-${step.reportResult}.svg"/></div>
    </div></#list></div>
</#macro>
<#macro specificationInfo reference="" description="" link=""><#if reference != ""><span class="spec-reference"><#if link != ""><a href="${link}"></#if>${escape(reference)}<#if link != ""></a></#if></span><#elseif link != ""><a href="${link}">${t('report.common.link')}</a></#if><#if description != ""><#if reference != "" || link != ""><span class="inline-text-separator">|</span></#if><span class="spec-description">${escape(description)}</#if></#macro>
<#macro statementOverview data labelDomain labelSpecification labelSpecificationGroup labelSpecificationInGroup labelActor labelOrganisation labelSystem includeTestStatus organisation system reportDate includeOptionalTests=false>
    <div class="section details">
        <div class="section-title">
            <div>${t('report.common.overview')}</div>
        </div>
        <div class="section-content">
            <div class="columns">
                <div class="column left">
                    <table>
                        <tr>
                            <td class="cell-label">${escape(labelDomain)}:</td>
                            <td class="cell-value">${escape(data.testDomain)}</td>
                        </tr>
                        <#if data.testSpecificationGroup??>
                            <tr>
                                <td class="cell-label">${escape(labelSpecificationGroup)}:</td>
                                <td class="cell-value">${escape(data.testSpecificationGroup)}</td>
                            </tr>
                            <tr>
                                <td class="cell-label">${escape(labelSpecificationInGroup)}:</td>
                                <td class="cell-value">${escape(data.testSpecification)}</td>
                            </tr>
                        <#else>
                            <tr>
                                <td class="cell-label">${escape(labelSpecification)}:</td>
                                <td class="cell-value">${escape(data.testSpecification)}</td>
                            </tr>
                        </#if>
                        <#if data.testActor??>
                            <tr>
                                <td class="cell-label">${escape(labelActor)}:</td>
                                <td class="cell-value">${escape(data.testActor)}</td>
                            </tr>
                        </#if>
                    </table>
                </div>
                <div class="column right">
                    <table>
                        <tr>
                            <td class="cell-label">${escape(labelOrganisation)}:</td>
                            <td class="cell-value">${escape(organisation)}</td>
                        </tr>
                        <tr>
                            <td class="cell-label">${escape(labelSystem)}:</td>
                            <td class="cell-value">${escape(system)}</td>
                        </tr>
                    </table>
                </div>
            </div>
            <div class="separator"></div>
            <div class="columns">
                <div class="column left">
                    <table>
                        <#if reportDate != "">
                            <tr>
                                <td class="cell-label">${t('report.common.reportDate')}</td>
                                <td class="cell-value">${reportDate}</td>
                            </tr>
                        </#if>
                        <#if includeTestStatus>
                            <tr>
                                <td class="cell-label">${t('report.common.status')}</td>
                                <td class="cell-value"><div class="value-inline result background-${data.overallStatus}">${printResult(data.overallStatus)}</div></td>
                            </tr>
                        </#if>
                    </table>
                </div>
                <div class="column right">
                    <#if includeTestStatus>
                        <table>
                            <#if includeOptionalTests && data.hasIgnoredTests()>
                                <tr>
                                    <td class="cell-label">${t('report.common.requiredTests')}</td>
                                    <td class="cell-value">${data.requiredTestStatus}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label"></td>
                                    <td class="cell-value">${coverageBlock(data.completedTests, data.failedTests, data.undefinedTests, 350)}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label">${t('report.common.optionalTests')}</td>
                                    <td class="cell-value">${data.optionalTestStatus}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label"></td>
                                    <td class="cell-value">${coverageBlock(data.completedTestsIgnored, data.failedTestsIgnored, data.undefinedTestsIgnored, 350)}</td>
                                </tr>
                            <#else>
                                <tr>
                                    <td class="cell-label">${t('report.common.testResults')}</td>
                                    <td class="cell-value">${data.testStatus}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label">${t('report.common.resultRatio')}</td>
                                    <td class="cell-value">${coverageBlock(data.completedTests, data.failedTests, data.undefinedTests, 350)}</td>
                                </tr>
                            </#if>
                        </table>
                    </#if>
                </div>
            </div>
        </div>
    </div>
</#macro>
<#macro statementTestCases data includeTestCaseReports=false idPrefix="">
    <div id="${idPrefix}test-cases" class="section test-suites">
        <div class="section-title">
            <div>${t('report.common.testCases')}</div>
        </div>
        <div class="section-content">
            ${data.prepareTestCaseGroups()}
            <#assign overallIndex = 0>
            <#list data.testSuites as testSuite>
                <#assign tsIndex = testSuite?counter>
                <div class="test-suite-container">
                    <div class="test-suite-header">
                        <div class="test-suite-first-line"><#t>
                            <div class="test-suite-name">${escape(testSuite.testSuiteName)}</div><#t>
                            <div class="test-suite-status icon"><#t>
                                <img src="classpath:reports/images/icon-${testSuite.overallStatus}.svg"/><#t>
                            </div><#t>
                        </div>
                        <#if testSuite.testSuiteDescription?has_content>
                            <div class="test-suite-description">${escape(testSuite.testSuiteDescription)}</div>
                        </#if>
                    </div>
                    <div class="test-suite-content">
                        <#list testSuite.testCases as testCase>
                            <#assign index = testCase?counter>
                            <#assign overallIndex = overallIndex + 1>
                            <#if testCase.inGroup && testCase.firstInGroup>
                                <div class="test-case-group-overall-container"><#t>
                            </#if>
                            <div class="test-case-container<#if testCase.disabled> disabled</#if><#if testCase.inGroup> in-group</#if>"><#t>
                                <#if testCase.inGroup>
                                    <#assign group = data.getTestCaseGroup(testSuite.testSuiteId, testCase.getGroup())>
                                    <div class="group-marker background-<#if group.result??>${group.result}<#else>NONE</#if><#if testCase.firstInGroup> group-first</#if><#if testCase.lastInGroup> group-last</#if>"></div><#t>
                                </#if>
                                <div class="test-case-content<#if testCase.inGroup> in-group</#if><#if testCase.firstInGroup> group-first</#if><#if testCase.lastInGroup> group-last</#if>">
                                    <div class="test-case-first-line"><#t>
                                        <#if data.hasOptionalTests() || data.hasDisabledTests()>
                                            <div class="test-case-prescription-level icon"><#t>
                                                <img src="classpath:reports/images/icon-<#if testCase.disabled>disabled<#elseif testCase.optional>optional<#else>required</#if>.svg"/><#t>
                                            </div><#t>
                                        </#if>
                                        <#if testCase.inGroup>
                                            <#assign group = data.getTestCaseGroup(testSuite.testSuiteId, testCase.getGroup())>
                                            <#if group?? && group.name??>
                                                <div class="test-case-group-container"><#t>
                                                    <div class="test-case-group"><#t>
                                                        ${escape(group.name)}<#t>
                                                    </div><#t>
                                                </div><#t>
                                            </#if>
                                        </#if><#t>
                                        <div class="test-case-name<#if !includeTestCaseReports> without-link</#if>"><#t>
                                            <#if includeTestCaseReports><a class="page-link" href="#${idPrefix}test-${tsIndex}-${index}"></#if><#t>
                                                ${escape(testCase.testName)}<#t>
                                            <#if includeTestCaseReports></a></#if>
                                        </div><#t>
                                        <#if testCase.tags??>
                                            <div class="test-case-tags"><#t>
                                                <#list testCase.tags as tag>
                                                    <div class="test-case-tag" style="background-color: ${tag.background()}; color: ${tag.foreground()}">${escape(tag.name())}</div><#t>
                                                </#list>
                                            </div><#t>
                                        </#if><#t>
                                        <div class="test-case-status icon"><#t>
                                            <img src="classpath:reports/images/icon-${testCase.reportResult}.svg"/><#t>
                                        </div><#t>
                                    </div><#t>
                                    <#if testCase.testDescription?? && testCase.testDescription != "">
                                        <div class="test-case-description"><#t>
                                            <div>${escape(testCase.testDescription)}</div><#t>
                                        </div><#t>
                                    </#if>
                                    <#if testCase.specReference?? || testCase.specDescription?? || testCase.specLink??>
                                        <div class="test-suite-test-case-spec-info"><#t>
                                            <div class="spec-reference-container"><#t>
                                                <@common.specificationInfo testCase.specReference testCase.specDescription testCase.specLink/><#t>
                                            </div><#t>
                                        </div><#t>
                                    </#if>
                                </div><#t>
                            </div><#t>
                            <#if testCase.inGroup && testCase.lastInGroup>
                                </div><#t>
                            </#if>
                        </#list>
                    </div>
                    <#if testSuite.specReference?? || testSuite.specDescription?? || testSuite.specLink??>
                        <div class="test-suite-spec-info">
                            <@common.specificationInfo testSuite.specReference testSuite.specDescription testSuite.specLink/>
                        </div>
                    </#if>
                </div>
            </#list>
            <#if data.hasOptionalTests() || data.hasDisabledTests() || data.hasTags()>
                <div class="test-case-legend">
                    <div class="legend-highlight"><img src="classpath:reports/images/icon-legend.svg"/></div>
                    <div class="legend-content">
                        <#if data.hasOptionalTests() || data.hasDisabledTests()>
                            <div class="legend-prescription-div">
                                <table class="legend-prescription-table">
                                    <tr>
                                        <#if data.hasRequiredTests()>
                                            <td class="legend-prescription-icon icon"><img class="icon-img" src="classpath:reports/images/icon-required.svg"/></td>
                                            <td class="legend-prescription-text">${t('report.legend.required')}</td>
                                        </#if>
                                        <#if data.hasOptionalTests()>
                                            <td class="legend-prescription-icon icon"><img class="icon-img" src="classpath:reports/images/icon-optional.svg"/></td>
                                            <td class="legend-prescription-text">${t('report.legend.optional')}</td>
                                        </#if>
                                        <#if data.hasDisabledTests()>
                                            <td class="legend-prescription-icon icon"><img class="icon-img" src="classpath:reports/images/icon-disabled.svg"/></td>
                                            <td class="legend-prescription-text">${t('report.legend.disabled')}</td>
                                        </#if>
                                    </tr>
                                </table>
                            </div>
                        </#if>
                        <#if data.hasTags()>
                            <div class="legend-tags-div <#if data.hasOptionalTests() || data.hasDisabledTests()>with-padding</#if>">
                                <table class="legend-tag-table">
                                    <#list data.getDistinctTags() as tag>
                                        <tr>
                                            <td class="legend-tag-pill"><div class="test-case-tag" style="background-color: ${tag.background()}; color: ${tag.foreground()}"
                                            >${escape(tag.name())}</div></td>
                                            <td class="legend-tag-description">${escape(tag.description())}</td>
                                        </tr>
                                    </#list>
                                </table>
                            </div>
                        </#if>
                    </div>
                </div>
            </#if>
        </div>
    </div>
</#macro>
<#macro printUserComment comment author>
  <div class="comment-container"><#t>
    <div class="comment-header"><#t>
      <div class="comment-header-icon"><#t>
        <img src="classpath:reports/images/icon-comment-user.svg"/><#t>
      </div><#t>
      <div class="comment-header-author">${escape(author)}</div><#t>
      <div class="comment-header-date-container"><div class="comment-header-date">${escape(comment.date())}</div></div><#t>
    </div><#t>
    <div class="comment-content">${comment.content()}</div><#t>
  </div>
</#macro>
<#macro printAdminComment comment>
  <div class="comment-container admin"><#t>
    <div class="comment-header"><#t>
      <div class="comment-header-icon"><#t>
        <img src="classpath:reports/images/icon-comment-admin.svg"/><#t>
      </div><#t>
      <div class="comment-header-author">${t('report.comment.administrator')}</div><#t>
      <#if comment.forcedResult()><#t>
        <div class="comment-header-forced-container"><div class="comment-header-forced">${t('report.comment.forcedResult')}</div></div><#t>
      </#if><#t>
      <div class="comment-header-date-container"><div class="comment-header-date">${escape(comment.date())}</div></div><#t>
    </div><#t>
    <div class="comment-content">${comment.content()}</div><#t>
  </div>
</#macro>

