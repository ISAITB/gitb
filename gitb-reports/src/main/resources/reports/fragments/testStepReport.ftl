<#import "commonBlocks.ftl" as common>
<#macro styles>
    .report-item {
        margin-top: 10px;
        margin-bottom: 10px;
        border-radius: 4px;
        page-break-inside: avoid;
    }
    .step-report .section.overview td.cell-label {
        min-width: inherit;
        padding-left: 20px;
    }
    .step-report .details .metadata .row .label {
        margin-right: 10px;
    }
    .report-item-container {
        margin-left:5px;
        border-bottom-right-radius: 4px;
        border-top-right-radius: 4px;
        border-bottom-left-radius: 0px;
        border-top-left-radius: 0px;
        padding: 8px;
    }
    .report-item-container .metadata {
        margin-top: 10px;
    }
    .report-item-container .metadata .row {
        margin-top: 5px;
    }
    .step-report .description {
        display: inline;
    }
    .context-item {
        border-radius: 5px;
        padding: 10px;
        margin-top: 10px;
    }

    .context-item-key {
        font-weight: bold;
    }

    .context-item-value {
        margin-top: 5px;
        padding: 5px;
        border: 1px solid #000000;
        font-family: "FreeMono";
        font-size: 12px;
        word-wrap: break-word;
        overflow-wrap: break-word;
    }

    .context-item-preformatted {
        white-space: pre-wrap;
        word-wrap: break-word;
    }

    .context-item-with-image {
        page-break-inside: avoid;
    }

    .context-item-image img {
        display: block;
    }
</#macro>
<#macro printStep report id subTitle="" subTitleLink="">
    <div class="step-report">
        <div id="${id}" class="section overview page-break-avoid <#if subTitle?? && subTitle != "">no-margin</#if>">
            <#if subTitle?? && subTitle != "">
                <@common.subTitle subTitle subTitleLink />
            </#if>
            <div class="section-title">
                <div>${t('report.common.overview')}</div>
            </div>
            <div class="section-content">
                <table>
                    <tr>
                        <td class="cell-label">${t('report.step.date')}</td>
                        <td class="cell-value">${report.reportDate}</td>
                    </tr>
                    <tr>
                        <td class="cell-label">${t('report.common.result')}</td>
                        <td class="cell-value"><div class="value-inline result background-${report.reportResult}">${printResult(report.reportResult)}</div></td>
                    </tr>
                    <#if (report.errorCount?? && report.errorCount > 0) || (report.warningCount?? && report.warningCount > 0) || (report.messageCount?? && report.messageCount > 0)>
                        <tr>
                            <td class="cell-label">${t('report.step.findings')}</td>
                            <td class="cell-value">${t('report.step.findingsSummary', 'errors', report.errorCount!0, 'warnings', report.warningCount!0, 'messages', report.messageCount!0)}</td>
                        </tr>
                    </#if>
                </table>
            </div>
        </div>
        <#if report.reportItems??>
            <div class="section details">
                <div class="section-title">
                    <div>${t('report.step.details')}</div>
                </div>
                <div class="section-content">
                    <#list report.reportItems as item>
                        <div class="report-item background-strong-${item.level}">
                            <div class="report-item-container background-${item.level} border-${item.level}">
                                <div class="row">
                                    <div class="icon"><img src="classpath:reports/images/${item.level}.svg"/></div>
                                    <div class="description">${escape(item.description)}</div>
                                </div>
                                <#if item.location?? || item.test??>
                                    <div class="metadata">
                                        <#if item.location??>
                                            <div class="row">
                                                <div class="label">${t('report.step.location')}</div>
                                                <div class="value-inline">${escape(item.location)}</div>
                                            </div>
                                        </#if>
                                        <#if item.test??>
                                            <div class="row">
                                                <div class="label">${t('report.step.test')}</div>
                                                <div class="value-inline">${escape(item.test)}</div>
                                            </div>
                                        </#if>
                                    </div>
                                </#if>
                            </div>
                        </div>
                    </#list>
                </div>
            </div>
        </#if>
        <#if report.contextItems??>
            <div class="section context">
                <div class="section-title">
                    <div>${t('report.step.data')}</div>
                </div>
                <div class="section-content">
                    <#list report.contextItems as contextItem>
                        <@printItem contextItem />
                    </#list>
                </div>
            </div>
        </#if>
    </div>
</#macro>
<#macro printItem item>
    <div class="context-item border-normal context-item-background-${item.styleLevel}<#if item.withImage> context-item-with-image</#if>">
        <#if item.imageUri??>
            <#if item.key?? && item.key != "">
                <div class="context-item-key">${escape(item.key)}</div>
            </#if>
            <div class="context-item-value context-item-image background-normal"><img src="${escape(item.imageUri)}" width="${item.imageWidth?c}" height="${item.imageHeight?c}"/></div>
        <#elseif !item.value?? && !item.items??>
            <div>${escape(item.key)}</div>
        <#else>
            <#if item.key?? && item.key != "">
                <div class="context-item-key">${escape(item.key)}</div>
            </#if>
            <#if item.value??>
                <#if item.preformatted>
                    <div class="context-item-value context-item-preformatted background-normal">${escape(item.value)}</div>
                <#elseif item.skipEscape>
                    <div class="context-item-value background-normal">${item.value}</div>
                <#else>
                    <div class="context-item-value background-normal">${escape(item.value)}</div>
                </#if>
            <#else>
                <div class="context-items">
                    <#list item.items as child>
                        <@printItem child />
                    </#list>
                </div>
            </#if>
        </#if>
    </div>
</#macro>
