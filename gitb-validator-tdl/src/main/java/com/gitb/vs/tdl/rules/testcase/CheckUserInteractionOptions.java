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

package com.gitb.vs.tdl.rules.testcase;

import com.gitb.core.InputRequestInputType;
import com.gitb.core.ValueEmbeddingEnumeration;
import com.gitb.tdl.Instruction;
import com.gitb.tdl.InstructionOrRequest;
import com.gitb.tdl.UserInteraction;
import com.gitb.tdl.UserRequest;
import com.gitb.vs.tdl.ErrorCode;
import com.gitb.vs.tdl.util.Utils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.util.HashSet;
import java.util.Set;

public class CheckUserInteractionOptions extends AbstractTestCaseObserver {

    // The maximum bounds applied by the report generator (see InlineContentRenderer in gitb-reports).
    private static final int REPORT_INLINE_MAX_WIDTH = 900;
    private static final int REPORT_INLINE_MAX_HEIGHT = 560;
    private static final int REPORT_INLINE_MAX_LINES = 200;

    @Override
    public void handleStep(Object step) {
        super.handleStep(step);
        if (currentStep instanceof UserInteraction interaction) {
            if (interaction.getInstructOrRequest() != null) {
                boolean hasInputRequests = false;
                Set<String> requestNames = new HashSet<>();
                for (InstructionOrRequest ir : interaction.getInstructOrRequest()) {
                    if (ir instanceof UserRequest ur && ur.getName() != null) {
                        requestNames.add(ur.getName());
                    }
                }
                for (InstructionOrRequest ir : ((UserInteraction) step).getInstructOrRequest()) {
                    checkDependency(ir, requestNames);
                    checkReportInline(ir);
                    if (ir instanceof UserRequest ur) {
                        hasInputRequests = true;
                        boolean hasNoOptions = StringUtils.isBlank(ur.getOptions());
                        boolean radioOrCheckbox = ur.getInputType() == InputRequestInputType.RADIO_BUTTON || ur.getInputType() == InputRequestInputType.CHECKBOX;
                        if (radioOrCheckbox && StringUtils.isNotBlank(ur.getMultiple())) {
                            addReportItem(ErrorCode.INVALID_MULTIPLE_ATTRIBUTE_FOR_CHOICE, currentTestCase.getId());
                        }
                        if (hasNoOptions) {
                            if (ur.getInputType() == InputRequestInputType.RADIO_BUTTON) {
                                addReportItem(ErrorCode.RADIO_BUTTON_WITHOUT_OPTIONS, currentTestCase.getId());
                            }
                            if (StringUtils.isNotBlank(ur.getOptionLabels())) {
                                addReportItem(ErrorCode.MISSING_INTERACTION_OPTIONS, currentTestCase.getId(), "optionLabels", "optionLabels");
                            }
                            if (StringUtils.isNotBlank(ur.getMultiple()) && (ur.getInputType() == InputRequestInputType.SELECT_SINGLE || ur.getInputType() == InputRequestInputType.SELECT_MULTIPLE)) {
                                addReportItem(ErrorCode.INVALID_MULTIPLE_ATTRIBUTE, currentTestCase.getId());
                            }
                        } else {
                            if (ur.getContentType() != null && ur.getContentType() != ValueEmbeddingEnumeration.STRING) {
                                addReportItem(ErrorCode.INTERACTION_OPTIONS_FOR_NON_STRING_INPUT, currentTestCase.getId(), ur.getContentType().value());
                            }
                            boolean variableReferenceForOptions = Utils.isVariableExpression(ur.getOptions());
                            if (!variableReferenceForOptions) {
                                int optionCount = StringUtils.countMatches(ur.getOptions(), ',') + 1;
                                if (StringUtils.isNotBlank(ur.getOptionLabels())) {
                                    boolean variableReferenceForLabels = Utils.isVariableExpression(ur.getOptionLabels());
                                    if (!variableReferenceForLabels) {
                                        // Both options and labels are provided as static texts. Check to see that their token counts match.
                                        int labelCount = StringUtils.countMatches(ur.getOptionLabels(), ',') + 1;
                                        if (optionCount != labelCount) {
                                            addReportItem(ErrorCode.INTERACTION_OPTIONS_AND_LABELS_MISMATCH, currentTestCase.getId(), String.valueOf(optionCount), String.valueOf(labelCount));
                                        }
                                    }
                                }
                                // A single checkbox option is valid (e.g. a consent).
                                if (optionCount == 1 && ur.getInputType() != InputRequestInputType.CHECKBOX) {
                                    addReportItem(ErrorCode.INTERACTION_OPTIONS_SINGLE_OPTION, currentTestCase.getId());
                                }
                            }
                        }
                    }
                }
                if (hasInputRequests && interaction.getBlocking() != null && !interaction.getBlocking().equalsIgnoreCase("true")) {
                    if (Utils.isVariableExpression(interaction.getBlocking())) {
                        addReportItem(ErrorCode.INTERACTION_WITH_INPUTS_MIGHT_BE_NON_BLOCKING, currentTestCase.getId());
                    } else {
                        addReportItem(ErrorCode.INTERACTION_WITH_INPUTS_IS_NON_BLOCKING, currentTestCase.getId());
                    }
                }
            }
            if (Strings.CI.equals("false", interaction.getHandlerEnabled())) {
                // We know we never delegate to a handler.
                if (interaction.getHandler() != null) {
                    addReportItem(ErrorCode.INTERACTION_WITH_UNEXPECTED_HANDLER, currentTestCase.getId());
                }
                if (interaction.getHandlerConfig() != null) {
                    addReportItem(ErrorCode.INTERACTION_WITH_UNEXPECTED_HANDLER_INPUTS, currentTestCase.getId());
                }
            } else {
                // We may delegate to a handler.
                if (interaction.getHandler() == null) {
                    addReportItem(ErrorCode.INTERACTION_WITHOUT_EXPECTED_HANDLER, currentTestCase.getId());
                }
            }
        }
    }

    private void checkReportInline(InstructionOrRequest ir) {
        boolean reportInline;
        boolean reported;
        String maxWidth;
        String maxHeight;
        String maxLines;
        if (ir instanceof Instruction instruction) {
            reportInline = instruction.isReportInline();
            reported = instruction.isReport();
            maxWidth = instruction.getReportInlineMaxWidth();
            maxHeight = instruction.getReportInlineMaxHeight();
            maxLines = instruction.getReportInlineMaxLines();
        } else if (ir instanceof UserRequest request) {
            reportInline = request.isReportInline();
            reported = request.isReport();
            maxWidth = request.getReportInlineMaxWidth();
            maxHeight = request.getReportInlineMaxHeight();
            maxLines = request.getReportInlineMaxLines();
        } else {
            return;
        }
        if (reportInline) {
            if (!reported) {
                addReportItem(ErrorCode.REPORT_INLINE_WITHOUT_REPORT, currentTestCase.getId());
            }
        } else {
            if (maxWidth != null) addReportItem(ErrorCode.REPORT_INLINE_OPTIONS_WITHOUT_REPORT_INLINE, currentTestCase.getId(), "reportInlineMaxWidth");
            if (maxHeight != null) addReportItem(ErrorCode.REPORT_INLINE_OPTIONS_WITHOUT_REPORT_INLINE, currentTestCase.getId(), "reportInlineMaxHeight");
            if (maxLines != null) addReportItem(ErrorCode.REPORT_INLINE_OPTIONS_WITHOUT_REPORT_INLINE, currentTestCase.getId(), "reportInlineMaxLines");
        }
        checkReportInlineBound("reportInlineMaxWidth", maxWidth, REPORT_INLINE_MAX_WIDTH);
        checkReportInlineBound("reportInlineMaxHeight", maxHeight, REPORT_INLINE_MAX_HEIGHT);
        checkReportInlineBound("reportInlineMaxLines", maxLines, REPORT_INLINE_MAX_LINES);
    }

    private void checkReportInlineBound(String attribute, String value, int limit) {
        // Variable references can only be checked at runtime (invalid values are then ignored).
        if (value != null && !Utils.isVariableExpression(value)) {
            try {
                int number = Integer.parseInt(value.trim());
                if (number <= 0) {
                    addReportItem(ErrorCode.REPORT_INLINE_INVALID_BOUND, currentTestCase.getId(), attribute, value);
                } else if (number > limit) {
                    addReportItem(ErrorCode.REPORT_INLINE_BOUND_OVER_LIMIT, currentTestCase.getId(), attribute, value, String.valueOf(limit));
                }
            } catch (NumberFormatException e) {
                addReportItem(ErrorCode.REPORT_INLINE_INVALID_BOUND, currentTestCase.getId(), attribute, value);
            }
        }
    }

    private void checkDependency(InstructionOrRequest ir, Set<String> requestNames) {
        boolean hasDependsOn = StringUtils.isNotBlank(ir.getDependsOn());
        boolean hasDependsOnValue = StringUtils.isNotBlank(ir.getDependsOnValue());
        if (hasDependsOn != hasDependsOnValue) {
            addReportItem(ErrorCode.INTERACTION_DEPENDENCY_INCOMPLETE, currentTestCase.getId());
        } else if (hasDependsOn && !requestNames.contains(ir.getDependsOn())) {
            addReportItem(ErrorCode.INTERACTION_DEPENDENCY_INVALID_REFERENCE, currentTestCase.getId(), ir.getDependsOn());
        }
    }

}
