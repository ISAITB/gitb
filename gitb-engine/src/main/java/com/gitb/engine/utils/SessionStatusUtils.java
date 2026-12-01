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

package com.gitb.engine.utils;

import com.gitb.PropertyConstants;
import com.gitb.core.AnyContent;
import com.gitb.core.LogLevel;
import com.gitb.core.StepStatus;
import com.gitb.engine.actors.processors.TestCaseProcessorActor;
import com.gitb.tbs.TestStepStatus;
import com.gitb.tr.SR;
import com.gitb.tr.TAR;
import com.gitb.tr.TestResultType;
import com.gitb.tr.TestStepReportType;
import com.gitb.utils.XMLDateTimeUtils;

import javax.xml.datatype.DatatypeConfigurationException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Construction of the status updates that are sent to the test engine's client.
 */
public final class SessionStatusUtils {

    // Matches the pattern of the TEST_SESSION log appender.
    private static final DateTimeFormatter LOG_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SessionStatusUtils() {
    }

    /**
     * A status update for a test step. If no report is provided for a final status, a default one is added.
     */
    public static TestStepStatus status(String sessionId, String stepId, StepStatus status, TestStepReportType report) {
        if (report == null && (status == StepStatus.COMPLETED || status == StepStatus.ERROR || status == StepStatus.SKIPPED || status == StepStatus.WARNING)) {
            report = new SR();
            try {
                report.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime());
            } catch (DatatypeConfigurationException e) {
                throw new IllegalStateException(e);
            }
            report.setResult(switch (status) {
                case COMPLETED -> TestResultType.SUCCESS;
                case ERROR -> TestResultType.FAILURE;
                case WARNING -> TestResultType.WARNING;
                default -> TestResultType.UNDEFINED;
            });
        }
        TestStepStatus testStepStatus = new TestStepStatus();
        testStepStatus.setTcInstanceId(sessionId);
        testStepStatus.setStepId(stepId);
        testStepStatus.setStatus(status);
        testStepStatus.setReport(report);
        return testStepStatus;
    }

    /**
     * The status update that signals the end of a test session.
     *
     * @param externallyTriggered Whether the session was ended from outside the test case's execution.
     */
    public static TestStepStatus sessionEnd(String sessionId, StepStatus result, TestStepReportType report, boolean externallyTriggered) {
        var stepId = externallyTriggered ? TestCaseProcessorActor.TEST_SESSION_END_EXTERNAL_STEP_ID : TestCaseProcessorActor.TEST_SESSION_END_STEP_ID;
        return status(sessionId, stepId, result, report);
    }

    /**
     * A test session log line, for the cases where it cannot be recorded through the session's actor.
     */
    public static TestStepStatus logLine(String sessionId, LogLevel level, String message) {
        var report = new TAR();
        report.setContext(new AnyContent());
        report.getContext().setValue("[%s] %-5s - %s%n".formatted(LOG_TIME_FORMAT.format(LocalDateTime.now()), level == LogLevel.WARNING ? "WARN" : level.name(), message));
        var testStepStatus = new TestStepStatus();
        testStepStatus.setTcInstanceId(sessionId);
        testStepStatus.setStepId(PropertyConstants.LOG_EVENT_STEP_ID);
        testStepStatus.setStatus(StepStatus.PROCESSING);
        testStepStatus.setReport(report);
        return testStepStatus;
    }

}
