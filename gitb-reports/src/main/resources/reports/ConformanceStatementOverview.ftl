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
        <div id="report-top"></div>
        <#assign showListing = data.testSuites?? && (!data.includeTestCaseListing?? || data.includeTestCaseListing)>
        <#-- The title alone does not justify a page break before the first test case page. -->
        <#assign hasContentBefore = (data.includeMessage?? && data.includeMessage && data.message??) || (data.includeDetails?? && data.includeDetails) || showListing>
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
            <#if showListing>
                <@common.statementTestCases data=data includeTestCaseReports=data.includeTestCases/>
            </#if>
            <#if data.includeTestCases?? && data.includeTestCases>
                <#assign topLink = showListing?then("test-cases", "report-top")>
                <div class="test-case-reports">
                    <#list data.testSuites as testSuite>
                        <#assign tsIndex = testSuite?counter>
                        <#list testSuite.testCases as testCase>
                            <#assign index = testCase?counter>
                            <#if hasContentBefore || tsIndex gt 1 || index gt 1>
                                <page-before/>
                            </#if>
                            <#assign hasContentBefore = true>
                            <@common.testCaseReport testSuite=testSuite testCase=testCase anchorId="test-${tsIndex}-${index}" title=testCase.title topLink=topLink/>
                        </#list>
                    </#list>
                </div>
            </#if>
        </#if>
    </body>
</html>
