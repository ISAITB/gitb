<#import "fragments/commonStyles.ftl" as commonStyles>
<#import "fragments/commonBlocks.ftl" as common>
<html>
	<head>
	    <style>
	        <@commonStyles.basic data.includePageNumbers/>
	        <@commonStyles.testResult />
	        <@commonStyles.testCoverage />
	        <@commonStyles.conformanceStatement />
	    </style>
    </head>
    <body>
        <#if data.title??><div class="title">${escape(data.title)}</div></#if>
        <#if data.includeMessage?? && data.includeMessage && data.message??>
            <div class="report-message">
                ${data.message}
            </div>
        </#if>
        <#if data.includeDetails?? && data.includeDetails>
            <@common.statementOverview data=data labelDomain=data.labelDomain labelSpecification=data.labelSpecification labelSpecificationGroup=data.labelSpecificationGroup labelSpecificationInGroup=data.labelSpecificationInGroup labelActor=data.labelActor labelOrganisation=data.labelOrganisation labelSystem=data.labelSystem includeTestStatus=data.includeTestStatus organisation=data.organisation system=data.system reportDate=data.reportDate includeOptionalTests=data.includeOptionalTests/>
        </#if>
        <#if data.testSuites??>
            <@common.statementTestCases data=data includeTestCaseReports=data.includeTestCases/>
            <#if data.includeTestCases?? && data.includeTestCases>
                <div class="test-case-reports">
                    <#list data.testSuites as testSuite>
                        <#assign tsIndex = testSuite?counter>
                        <#list testSuite.testCases as testCase>
                            <#assign index = testCase?counter>
                            <page-before/>
                            <div id="test-${tsIndex}-${index}" class="test-case-report">
                                <@common.subTitle testCase.title "test-cases"/>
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
                                                            <td class="cell-value"><@common.specificationInfo testCase.specReference testCase.specDescription testCase.specLink/>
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
                                            <@common.printStepsOverview testCase.steps false />
                                        </div>
                                    </div>
                                </#if>
                            </div>
                        </#list>
                    </#list>
                </div>
            </#if>
        </#if>
    </body>
</html>
