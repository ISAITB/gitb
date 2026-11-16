<#import "fragments/commonStyles.ftl" as commonStyles>
<#import "fragments/testStepReport.ftl" as testStepReport>
<#import "fragments/commonBlocks.ftl" as common>
<html>
	<head>
	    <style>
	        <@commonStyles.basic />
	        <@commonStyles.testResult />
	        <@testStepReport.styles />

            .party-metadata {
                margin-top:20px;
            }
            .log-content {
                font-family: "FreeMono";
                font-size: 12px;
                border: 1px solid #000000;
                padding: 5px;
            }
            .log-message.level-1 {
               color: #000000;
            }
            .log-message.level-2 {
               font-weight:bold;
               color: #f0ad4e;
            }
            .log-message.level-3 {
               font-weight:bold;
               color: #c9302c;
            }
            .step {
                margin-bottom: 30px;
            }
            .comment-container {
              border-radius: 5px;
              border: 1px solid #000000;
            }
            .comment-header {
              display: table;
              padding: 10px;
              border-top-left-radius: 5px;
              border-top-right-radius: 5px;
              border-bottom: 1px solid #000000;
              background-color: #ededed;
              width: 100%;
            }
            .comment-spacer {
              margin-top: 4px;
              height: 22px;
              margin-bottom: 4px;
              margin-left: 30px;
              border-left: 1px solid #000000;
            }
            .comment-header-icon {
              display: table-cell;
              width: 22px;
              white-space: nowrap;
            }
            .comment-header-icon > img {
              width: 10px;
            }
            .comment-header-author {
              display: table-cell;
              margin-left: 10px;
              vertical-align: middle;
              padding-top: 5px;
              padding-bottom: 5px;
            }
            .comment-header-date-container, .comment-header-forced-container {
              display: table-cell;
              margin-left: 10px;
              width: 1px;
            }
            .comment-header-date, .comment-header-forced {
              border-radius: 8px;
              border: 1px solid #000000;
              background: #FFFFFF;
              padding: 4px 8px;
              white-space: nowrap;
              margin-left: 10px;
            }
            .comment-content {
              padding-left: 10px;
              padding-right: 10px;
              padding-top: 4px;
              padding-bottom: 4px;
            }
            .comment-container.admin .comment-header {
              background-color: #d9edf7;
            }
            .comment-container.admin .comment-header-icon > img {
              width: 16px;
            }
            .flag-tag {
              display: inline-block;
              border: 1px solid #e5e5e5;
              border-radius: 5px;
              background: #ffffff;
              color: #777777;
              padding: 1px 6px;
              margin-left: 0;
              margin-top: -2px;
            }
            .flag-text {
              white-space: nowrap;
            }
            .flag-icon {
              width: 16px;
              height: 16px;
              vertical-align: -0.05em;
              margin-right: 0.4em;
            }
	    </style>
    </head>
    <body id="top">
        <div class="title">${title}</div>
        <div class="section">
            <div class="section-title">
                <div>${t('report.common.overview')}</div>
            </div>
            <div class="section-content">
                <div class="party-metadata">
                    <div class="columns">
                        <div class="column left">
                            <table>
                                <tr>
                                    <td class="cell-label">${escape(labelOrganisation)}:</td>
                                    <td class="cell-value">${escape(organisation)}</td>
                                </tr>
                            </table>
                        </div>
                        <div class="column right">
                            <table>
                                <tr>
                                    <td class="cell-label">${escape(labelSystem)}:</td>
                                    <td class="cell-value">${escape(system)}</td>
                                </tr>
                            </table>
                        </div>
                    </div>
                </div>
                <div class="separator"></div>
                <div class="test-metadata">
                    <div class="columns">
                        <div class="column left">
                            <table>
                                <tr>
                                    <td class="cell-label">${escape(labelDomain)}:</td>
                                    <td class="cell-value">${escape(testDomain)}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label">${escape(labelSpecification)}:</td>
                                    <td class="cell-value">${escape(testSpecification)}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label">${escape(labelActor)}:</td>
                                    <td class="cell-value">${escape(testActor)}</td>
                                </tr>
                            </table>
                        </div>
                        <div class="column right">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.testCase.testName')}</td>
                                    <td class="cell-value">${escape(testName)}</td>
                                </tr>
                                <tr>
                                    <td class="cell-label">${t('report.common.description')}</td>
                                    <td class="cell-value">${escape(testDescription)}</td>
                                </tr>
                           </table>
                        </div>
                    </div>
                </div>

                <#if specReference?? || specDescription?? || specLink??>
                    <div class="separator"></div>
                    <div class="spec-info">
                        <div class="columns">
                            <div class="column single">
                                <table>
                                    <tr>
                                        <td class="cell-label">${t('report.common.reference')}</td>
                                        <td class="cell-value"><@common.specificationInfo specReference specDescription specLink/>
                                    </tr>
                                </table>
                            </div>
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
                                    <td class="cell-value"><#t>
                                        <div class="value-inline result background-${reportResult}">${printResult(reportResult)}</div><#t>
                                    </td>
                                </tr>
                            </table>
                        </div>
                        <div class="column right">
                            <table>
                                <tr>
                                    <td class="cell-label">${t('report.common.startTime')}</td>
                                    <td class="cell-value">${startTime}</td>
                                    <#if endTime??>
                                        <td class="cell-label-end-time">${t('report.common.endTime')}</td>
                                        <td class="cell-value">${endTime}</td>
                                    </#if>
                                </tr>
                                <#if sessionId??>
                                    <tr>
                                        <td class="cell-label">${t('report.common.sessionId')}</td>
                                        <td class="cell-value"<#if endTime??> colspan="3"</#if>>${sessionId}</td>
                                    </tr>
                                </#if>
                                <#if flag??>
                                    <tr>
                                        <td class="cell-label">${t('report.testCase.flag')}</td>
                                        <td class="cell-value"><#t>
                                            <div class="value-inline flag-tag"><#t>
                                                <table><#t>
                                                    <tr><#t>
                                                        <td><svg class="flag-icon" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 448 512"><path fill="${flag.colour()}" d="M64 32C64 14.3 49.7 0 32 0S0 14.3 0 32L0 64 0 368 0 480c0 17.7 14.3 32 32 32s32-14.3 32-32l0-128 64.3-16.1c41.1-10.3 84.6-5.5 122.5 13.4c44.2 22.1 95.5 24.8 141.7 7.4l34.7-13c12.5-4.7 20.8-16.6 20.8-30l0-247.7c0-23-24.2-38-44.8-27.7l-9.6 4.8c-46.3 23.2-100.8 23.2-147.1 0c-35.1-17.6-75.4-22-113.5-12.5L64 48l0-16z"/></svg></td><#t>
                                                        <td><div class="flag-text">${escape(flag.name())}</div></td><#t>
                                                    </tr><#t>
                                                </table><#t>
                                            </div><#t>
                                        </td>
                                    </tr>
                                </#if>
                            </table>
                        </div>
                    </div>
                    <#if outputMessages??>
                        <div class="row output-message ${reportResult}"><#t>
                            <#list outputMessages as message><#t>
                                <div>${escape(message)}</div><#t>
                            </#list><#t>
                        </div><#t>
                    </#if>
                </div>
            </div>
        </div>

        <#if documentation?? || logMessages??>
            <div class="section">
                <div class="section-title">
                    <div>${t('report.testCase.references')}</div>
                </div>
                <div class="section-content">
                    <table>
                        <tr>
                            <td class="cell-label">${t('report.testCase.annexes')}</td>
                            <td class="cell-value"><#t>
                                <div class="value-inline"><#t>
                                    <#if userComment?? || adminComment??><#t>
                                      <a class="page-link" href="#annex-comments">${t('report.testCase.comments')}</a><#t>
                                    </#if><#t>
                                    <#if documentation??><#t>
                                      <#if userComment?? || adminComment??><span class="inline-text-separator">|</span></#if><#t>
                                      <a class="page-link" href="#annex-documentation">${t('report.testCase.documentation')}</a><#t>
                                    </#if><#t>
                                    <#if logMessages??><#t>
                                      <#if userComment?? || adminComment?? || documentation??><span class="inline-text-separator">|</span></#if><#t>
                                      <a class="page-link" href="#annex-log">${t('report.testCase.log')}</a><#t>
                                    </#if><#t>
                                </div><#t>
                            </td>
                        </tr>
                    </table>
                </div>
            </div>
        </#if>

        <#if steps??>
            <page-before/>
            <div id="step-reports" class="title">${t('report.testCase.stepReports')}</div>
            <div class="section">
                <div class="section-content">
                    <@common.printStepsOverview steps true />
                </div>
            </div>
            <div class="steps">
                <#list steps as step>
                    <div class="step">
                        <@testStepReport.printStep step "step-"+(step?counter) step.title "step-reports" />
                    </div>
                </#list>
            </div>
        </#if>

        <#if userComment?? || adminComment??>
            <page-before/>
            <div id="annex-comments" class="comments">
                <div class="title">${t('report.testCase.comments')}</div>
                <div class="comments-content">
                  <#if userComment?? && adminComment??>
                    <#if adminComment.showFirst()>
                      <@common.printAdminComment adminComment />
                      <div class="comment-spacer"></div><#t>
                      <@common.printUserComment userComment organisation />
                    <#else>
                      <@common.printUserComment userComment organisation />
                      <div class="comment-spacer"></div><#t>
                      <@common.printAdminComment adminComment />
                    </#if>
                  <#elseif userComment??>
                    <@common.printUserComment userComment organisation />
                  <#elseif adminComment??>
                    <@common.printAdminComment adminComment />
                  </#if>
                </div><#t>
            </div>
        </#if>

        <#if documentation??>
            <page-before/>
            <div id="annex-documentation" class="documentation">
                <div class="title">${t('report.testCase.documentation')}</div>
                <div class="documentation-content">
                    ${documentation}
                </div>
            </div>
        </#if>

        <#if logMessages??>
            <page-before/>
            <div id="annex-log" class="log">
                <div class="title">${t('report.testCase.log')}</div>
                <div class="log-content background-normal">
                    <#list logMessages as message>
                        <div class="log-message level-${message.level}">${escape(message.text)}</div>
                    </#list>
                </div>
            </div>
        </#if>
    </body>
</html>