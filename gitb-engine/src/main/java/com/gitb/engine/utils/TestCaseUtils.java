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
import com.gitb.core.Configuration;
import com.gitb.core.ErrorCode;
import com.gitb.core.StepStatus;
import com.gitb.engine.ModuleManager;
import com.gitb.engine.expr.StaticExpressionHandler;
import com.gitb.engine.expr.resolvers.VariableResolver;
import com.gitb.engine.testcase.StepStatusMapType;
import com.gitb.engine.testcase.TestCaseScope;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.repository.ITestCaseRepository;
import com.gitb.tdl.*;
import com.gitb.tdl.Process;
import com.gitb.tr.*;
import com.gitb.tr.ObjectFactory;
import com.gitb.types.*;
import com.gitb.utils.ErrorUtils;
import com.gitb.utils.XMLDateTimeUtils;
import jakarta.xml.bind.*;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gitb.utils.XMLUtils;
import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

import static org.owasp.html.Sanitizers.*;

/**
 * Created by senan on 10/13/14.
 */
public class TestCaseUtils {

    private static final ObjectFactory OBJECT_FACTORY_TR = new ObjectFactory();
    private static final JAXBContext REPORT_CONTEXT;
    private static final Logger LOG = LoggerFactory.getLogger(TestCaseUtils.class);
    private static final PolicyFactory LINKS_WITH_TARGET = new HtmlPolicyBuilder()
            .allowElements((elementName, attrs) -> {
                int targetIndex = attrs.indexOf("target");
                if (targetIndex < 0) {
                    attrs.add("target");
                    attrs.add("_blank");
                } else {
                    attrs.set(targetIndex + 1, "_blank");
                }
                return elementName;
            }, "a")
            .allowStandardUrlProtocols()
            .allowAttributes("href", "target").onElements("a").requireRelsOnLinks("noopener", "noreferrer", "nofollow")
            .toFactory();

    private static final PolicyFactory LISTS = new HtmlPolicyBuilder()
            .allowElements("ul", "ol", "li")
            .toFactory();
    private static final PolicyFactory INSTRUCTION_STEP_POLICY = BLOCKS.and(FORMATTING).and(LINKS_WITH_TARGET).and(STYLES).and(LISTS);

    static {
        try {
            REPORT_CONTEXT = JAXBContext.newInstance(TAR.class);
        } catch (JAXBException e) {
            throw new IllegalStateException("Unable to create JAXB context for TAR class", e);
        }
    }

	private static final Class<?>[] TEST_CONSTRUCTS_TO_REPORT = {
        com.gitb.tdl.MessagingStep.class, Verify.class, IfStep.class, RepeatUntilStep.class,
		ForEachStep.class, WhileStep.class, com.gitb.tdl.FlowStep.class, Process.class,
		CallStep.class, com.gitb.tdl.ExitStep.class, Group.class, UserInteraction.class
	};

    public static Properties getStepProperties(List<Configuration> properties, VariableResolver resolver) {
        Properties result = new Properties();
        if (properties != null && !properties.isEmpty()) {
            for (Configuration config: properties) {
                String value = config.getValue();
                if (VariableResolver.isVariableReference(value)) {
                    value = resolver.resolveVariableAsString(value).toString();
                }
                result.setProperty(config.getName(), value);
            }
        }
        return result;
    }

	public static boolean shouldBeReported(Class<?> stepClass) {
		for(Class<?> c : TEST_CONSTRUCTS_TO_REPORT) {
            Class<?> current = stepClass;
            while (current != null) {
                if(current.equals(c)) {
                    return true;
                }
                current = current.getSuperclass();
			}
		}

		return false;
	}

	private static Scriptlet lookupExternalScriptlet(String from, String testCaseId, String scriptletPath) {
        ITestCaseRepository repository = ModuleManager.getInstance().getTestCaseRepository();
        return repository.getScriptlet(from, testCaseId, scriptletPath);
    }

    public static ScriptletInfo lookupScriptlet(String from, String path, com.gitb.tdl.TestCase testCase, boolean required) {
        Scriptlet foundScriptlet = null;
        boolean standalone = true;
        if (StringUtils.isBlank(path)) {
            throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INVALID_TEST_CASE, "No scriptlet path was provided."));
        }
        String scriptletPath = path.trim();
        if (StringUtils.isNotBlank(from)) {
            // Lookup from a specific test suite.
            foundScriptlet = lookupExternalScriptlet(from.trim(), testCase.getId(), path);
        } else {
            // Find scriptlet in the test case (if it is inline).
            if (testCase.getScriptlets() != null) {
                for (Scriptlet scriptlet: testCase.getScriptlets().getScriptlet()) {
                    if (scriptlet.getId().equals(scriptletPath)) {
                        foundScriptlet = scriptlet;
                        standalone = false;
                        break;
                    }
                }
            }
            if (foundScriptlet == null) {
                // Look also in the current test suite.
                foundScriptlet = lookupExternalScriptlet(null, testCase.getId(), path);
            }
        }
        if (foundScriptlet == null) {
            if (required) {
                if (from == null) {
                    throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INVALID_TEST_CASE, "Scriptlet definition [%s] not found.".formatted(scriptletPath)));
                } else {
                    throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INVALID_TEST_CASE, "Scriptlet definition from [%s] path [%s] not found.".formatted(Objects.toString(from, ""), scriptletPath)));
                }
            }
        }
        return new ScriptletInfo(foundScriptlet, standalone);
    }

    public static void applyStopOnErrorSemantics(TestCaseSteps steps) {
        applyStopOnErrorSemantics(steps, steps.isStopOnError(), steps.isStopOnChildError());
    }

    public static void applyStopOnErrorSemantics(CallStep callStep, Sequence steps) {
        applyStopOnErrorSemantics(steps, callStep.isStopOnError(), callStep.isStopOnChildError());
    }

    public static void applyStopOnErrorSemantics(ReceiveOrListen receiveStep, Sequence steps) {
        applyStopOnErrorSemantics(steps, receiveStep.isStopOnError(), null);
    }

    private static Pair<Boolean, Boolean> stopOnErrorChildFlags(Pair<Boolean, Boolean> parentFlags, Pair<Boolean, Boolean> ownFlags) {
        Boolean stopOnError;
        Boolean stopOnChildError;
        // Stop on error
        if (ownFlags.getLeft() != null) {
            stopOnError = ownFlags.getLeft();
        } else {
            stopOnError = Boolean.TRUE.equals(parentFlags.getLeft());
        }
        // Stop on child error
        if (ownFlags.getRight() != null) {
            stopOnChildError = ownFlags.getRight();
        } else if (parentFlags.getRight() != null) {
            stopOnChildError = parentFlags.getRight();
        } else {
            stopOnChildError = null;
        }
        return Pair.of(stopOnError, stopOnChildError);
    }

    private static void applyStopOnErrorSemantics(TestConstruct step, Boolean parentStopOnErrorSetting, Boolean parentStopChildOnErrorSetting) {
        if (step instanceof Sequence containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            for (Object childStep: containerStep.getSteps()) {
                if (childStep instanceof TestConstruct construct) {
                    applyStopOnErrorSemantics(construct, containerStep.isStopOnError(), containerStep.isStopOnChildError());
                }
            }
        } else if (step instanceof IfStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            applyStopOnErrorSemantics(containerStep.getThen(), containerStep.isStopOnError(), containerStep.isStopOnChildError());
            applyStopOnErrorSemantics(containerStep.getElse(), containerStep.isStopOnError(), containerStep.isStopOnChildError());
        } else if (step instanceof WhileStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            applyStopOnErrorSemantics(containerStep.getDo(), containerStep.isStopOnError(), containerStep.isStopOnChildError());
        } else if (step instanceof ForEachStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            applyStopOnErrorSemantics(containerStep.getDo(), containerStep.isStopOnError(), containerStep.isStopOnChildError());
        } else if (step instanceof RepeatUntilStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            applyStopOnErrorSemantics(containerStep.getDo(), containerStep.isStopOnError(), containerStep.isStopOnChildError());
        } else if (step instanceof FlowStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
            if (containerStep.getThread() != null) {
                for (Sequence thread: containerStep.getThread()) {
                    applyStopOnErrorSemantics(thread, containerStep.isStopOnError(), containerStep.isStopOnChildError());
                }
            }
        } else if (step instanceof CallStep containerStep) {
            var flags = stopOnErrorChildFlags(Pair.of(parentStopOnErrorSetting, parentStopChildOnErrorSetting), Pair.of(containerStep.isStopOnError(), containerStep.isStopOnChildError()));
            containerStep.setStopOnError(flags.getLeft());
            containerStep.setStopOnChildError(flags.getRight());
        } else if (step != null) {
            // Basic step
            if (step.isStopOnError() == null) {
                // Inherit parent configuration
                step.setStopOnError(Boolean.TRUE.equals(parentStopChildOnErrorSetting) || (parentStopChildOnErrorSetting == null && Boolean.TRUE.equals(parentStopOnErrorSetting)));
            }
        }
    }

    private static String qualifiedStepIdForStatusMaps(String stepId, TestCaseScope scope) {
        Objects.requireNonNull(stepId);
        String id = stepId;
        if (scope != null && StringUtils.isNotBlank(scope.getQualifiedScopeId())) {
            id = scope.getQualifiedScopeId()+"_"+stepId;
        }
        return id;
    }

    public static TAR retrieveStoredStepReport(String stepId, TestCaseScope scope) {
        StepStatusMapType reportMap = ((StepStatusMapType)(scope.getVariable(PropertyConstants.STEP_REPORT_MAP, true).getValue()));
        if (reportMap != null) {
            StringType reportIdentifier = (StringType) reportMap.getScopedItem(stepId, scope);
            if (reportIdentifier != null) {
                Path reportFile = scope.getContext().getDataFolder().resolve("reports").resolve(reportIdentifier.getValue());
                if (Files.exists(reportFile)) {
                    try (var in = Files.newInputStream(reportFile)) {
                        Unmarshaller unmarshaller = REPORT_CONTEXT.createUnmarshaller();
                        // Parse with the hardened parser (no DOCTYPE or external entities).
                        var reader = XMLUtils.getSecureXMLInputFactory().createXMLStreamReader(in);
                        try {
                            return unmarshaller.unmarshal(reader, TAR.class).getValue();
                        } finally {
                            reader.close();
                        }
                    } catch (JAXBException | IOException | XMLStreamException e) {
                        throw new RuntimeException(e);
                    }
                }
            }
        }
        return null;
    }

    private static String writeStepReport(TestCaseScope scope, StepStatus status, TestStepReportType report) {
        String reportIdentifier = null;
        if (scope.getContext().isRequiresPersistentReports()) {
            /*
             * We only record reports if doing so is required, to avoid unnecessary IO. This is determined
             * by whether the test case includes test steps that refer to other steps' reports.
             */
            if ((status == StepStatus.COMPLETED || status == StepStatus.ERROR || status == StepStatus.WARNING) && report instanceof TAR tarReport) {
                reportIdentifier = UUID.randomUUID().toString();
                try {
                    Path sessionReportFolder = scope.getContext().getDataFolder().resolve("reports");
                    Files.createDirectories(sessionReportFolder);
                    Path reportFile = sessionReportFolder.resolve(reportIdentifier);
                    Marshaller marshaller = REPORT_CONTEXT.createMarshaller();
                    try (var out = Files.newOutputStream(reportFile)) {
                        marshaller.marshal(new JAXBElement<>(new QName("", "tar"), TAR.class, tarReport), out);
                        out.flush();
                    }
                } catch (IOException | JAXBException e) {
                    throw new IllegalStateException("Unable to store report for step", e);
                }
            }
        }
        return reportIdentifier;
    }

    public static void updateStepStatusMaps(MapType stepSuccessMap, MapType stepStatusMap, MapType stepReportMap, TestConstruct step, TestCaseScope scope, StepStatus status, TestStepReportType report) {
        if (step != null && StringUtils.isNotBlank(step.getId())) {
            // We only record status for a step with an identifier.
            var stepId = step.getId();
            var qualifiedStepId = qualifiedStepIdForStatusMaps(stepId, scope);
            var successValue = new BooleanType(status == StepStatus.COMPLETED || status == StepStatus.WARNING);
            var statusValue = new StringType((status == null)?"":status.toString());
            String reportIdentifier = writeStepReport(scope, status, report);
            if (StringUtils.isNotBlank(qualifiedStepId)) {
                // Record the status using the qualified step ID.
                stepSuccessMap.addItem(qualifiedStepId, successValue);
                stepStatusMap.addItem(qualifiedStepId, statusValue);
                if (reportIdentifier != null) {
                    stepReportMap.addItem(qualifiedStepId, new StringType(reportIdentifier));
                }
            }
            if (!Objects.equals(step.getId(), qualifiedStepId)) {
                // Also record using the basic ID (if already existing one value - the latest - is maintained).
                stepSuccessMap.addItem(stepId, successValue);
                stepStatusMap.addItem(stepId, statusValue);
                if (reportIdentifier != null) {
                    stepReportMap.addItem(stepId, new StringType(reportIdentifier));
                }
            }
        }
    }

    public static void updateStepStatusMaps(MapType stepSuccessMap, MapType stepStatusMap, MapType stepReportMap, TestConstruct step, TestCaseScope scope, StepStatus status) {
        updateStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, step, scope, status, null);
    }

    public static void initialiseStepStatusMaps(MapType stepSuccessMap, MapType stepStatusMap, MapType stepReportMap, TestConstruct step, TestCaseScope scope) {
        if (step != null) {
            // Initialise for the step itself.
            updateStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, step, scope, null);
            if (step instanceof Sequence) {
                // Initialise for children.
                for (Object childStep: ((Sequence)step).getSteps()) {
                    if (childStep instanceof TestConstruct) {
                        initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, (TestConstruct)childStep, scope);
                    }
                }
            } else {
                // Initialise for other steps with internal sequences.
                if (step instanceof IfStep) {
                    initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, ((IfStep) step).getThen(), scope);
                    initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, ((IfStep) step).getElse(), scope);
                } else if (step instanceof WhileStep) {
                    initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, ((WhileStep) step).getDo(), scope);
                } else if (step instanceof ForEachStep) {
                    initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, ((ForEachStep) step).getDo(), scope);
                } else if (step instanceof RepeatUntilStep) {
                    initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, ((RepeatUntilStep) step).getDo(), scope);
                } else if (step instanceof FlowStep) {
                    if (((FlowStep) step).getThread() != null) {
                        for (Sequence thread: ((FlowStep) step).getThread()) {
                            initialiseStepStatusMaps(stepSuccessMap, stepStatusMap, stepReportMap, thread, scope);
                        }
                    }
                }
            }
        }
    }

    private static String extractStepName(Object step, TestCaseScope scope) {
        String name = step.getClass().getSimpleName();
        if (name.endsWith("Step")) {
            name = name.substring(0, name.indexOf("Step"));
        }
        return EngineTexts.textOrDefault(EngineTexts.locale(scope == null ? null : scope.getContext()), "step.type." + name, name);
    }

    public static String extractStepDescription(Object step, TestCaseScope scope) {
        String description = null;
        if (step instanceof TestStep) {
            description = ((TestStep) step).getDesc();
            if (description != null && description.isBlank()) {
                description = null;
            }
        }
        if (description == null) {
            description = extractStepName(step, scope);
        } else {
            if (VariableResolver.isVariableReference(description)) {
                description = (String) new VariableResolver(scope).resolveVariable(description).convertTo(DataType.STRING_DATA_TYPE).getValue();
            }
        }
        return description;
    }

    /**
     * The default value of a scriptlet parameter. A (full-value) reference to a translation bundle text, e.g.
     * "$TXT{key}", is looked up in the bundles that apply to the scriptlet. Any other default value is used as it is.
     *
     * @param parameter The parameter's definition.
     * @param scriptletScope The scope of the scriptlet, with its translations registered.
     * @return The value.
     */
    public static DataType parameterDefaultValue(Variable parameter, TestCaseScope scriptletScope) {
        if (parameter.getValue().size() == 1) {
            String value = parameter.getValue().getFirst().getValue();
            String referencedVariable = value != null && value.startsWith("$") ? VariableResolver.containerName(value) : null;
            if (referencedVariable != null && scriptletScope.getSymbolValue(referencedVariable) instanceof TranslationMapType) {
                return new VariableResolver(scriptletScope).resolveVariable(value).convertTo(parameter.getType());
            }
        }
        return DataTypeFactory.getInstance().create(parameter);
    }

    public static <T> T fixedOrVariableValue(String originalValue, Class<T> variableClass, LinkedList<Pair<CallStep, Scriptlet>> scriptletStepStack, StaticExpressionHandler expressionHandler) {
        if (originalValue != null) {
            String dataType;
            Supplier<T> nonVariableValueFn;
            if (String.class.equals(variableClass)) {
                dataType = DataType.STRING_DATA_TYPE;
                nonVariableValueFn = () -> variableClass.cast(originalValue);
            } else if (Boolean.class.equals(variableClass)) {
                dataType = DataType.BOOLEAN_DATA_TYPE;
                nonVariableValueFn = () -> variableClass.cast(Boolean.valueOf(originalValue));
            } else {
                throw new IllegalArgumentException("Unsupported variable class [%s]".formatted(variableClass));
            }
            // The reference is parsed once, and only for values that can be one.
            String referencedVariable = originalValue.startsWith("$") ? VariableResolver.containerName(originalValue) : null;
            if (referencedVariable != null && (!scriptletStepStack.isEmpty() || expressionHandler.isTranslationMap(referencedVariable))) {
                // The description may be set dynamically from the call inputs or looked up in a translation bundle.
                DataType value = expressionHandler.getVariableResolver().resolveVariable(originalValue);
                if (value != null) {
                    return variableClass.cast(value.convertTo(dataType).getValue());
                }
            }
            return nonVariableValueFn.get();
        } else {
            return null;
        }
    }

    public static TAR mergeReports(List<TAR> reports) {
        return mergeReports(reports.toArray(new TAR[0]));
    }

    public static TAR mergeReports(TAR[] reports) {
        TAR mergedReport = reports[0];
        if (reports.length > 1) {
            for(int i = 1; i < reports.length; ++i) {
                TAR report = reports[i];
                if (report != null) {
                    if (report.getCounters() != null) {
                        if (mergedReport.getCounters() == null) {
                            mergedReport.setCounters(new ValidationCounters());
                            mergedReport.getCounters().setNrOfAssertions(BigInteger.ZERO);
                            mergedReport.getCounters().setNrOfWarnings(BigInteger.ZERO);
                            mergedReport.getCounters().setNrOfErrors(BigInteger.ZERO);
                        }

                        if (report.getCounters().getNrOfAssertions() != null) {
                            mergedReport.getCounters().setNrOfAssertions(mergedReport.getCounters().getNrOfAssertions().add(report.getCounters().getNrOfAssertions()));
                        }

                        if (report.getCounters().getNrOfWarnings() != null) {
                            mergedReport.getCounters().setNrOfWarnings(mergedReport.getCounters().getNrOfWarnings().add(report.getCounters().getNrOfWarnings()));
                        }

                        if (report.getCounters().getNrOfErrors() != null) {
                            mergedReport.getCounters().setNrOfErrors(mergedReport.getCounters().getNrOfErrors().add(report.getCounters().getNrOfErrors()));
                        }
                    }

                    if (report.getReports() != null) {
                        if (mergedReport.getReports() == null) {
                            mergedReport.setReports(new TestAssertionGroupReportsType());
                        }

                        mergedReport.getReports().getInfoOrWarningOrError().addAll(report.getReports().getInfoOrWarningOrError());
                    }

                    if (mergedReport.getResult() == null) {
                        mergedReport.setResult(TestResultType.UNDEFINED);
                    }

                    if (report.getResult() != null && report.getResult() != TestResultType.UNDEFINED && (mergedReport.getResult() == TestResultType.UNDEFINED || mergedReport.getResult() == TestResultType.SUCCESS && report.getResult() != TestResultType.SUCCESS || mergedReport.getResult() == TestResultType.WARNING && report.getResult() == TestResultType.FAILURE)) {
                        mergedReport.setResult(report.getResult());
                    }

                    if (report.getContext() != null) {
                        if (mergedReport.getContext() == null) {
                            mergedReport.setContext(report.getContext());
                        } else if (report.getContext().getItem() != null) {
                            for (AnyContent item : report.getContext().getItem()) {
                                if (item.getName() != null) {
                                    List<AnyContent> matchedInputs = getInputFor(mergedReport.getContext().getItem(), item.getName());
                                    if (matchedInputs.isEmpty()) {
                                        mergedReport.getContext().getItem().add(item);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return mergedReport;
    }

    public static List<AnyContent> getInputFor(List<AnyContent> inputsToConsider, String name) {
        List<AnyContent> inputs = new ArrayList<>();
        if (inputsToConsider != null) {
            for (AnyContent anInput : inputsToConsider) {
                if (name.equals(anInput.getName())) {
                    inputs.add(anInput);
                }
            }
        }
        return inputs;
    }

    public static TAR createEmptyReport() {
        var report = new TAR();
        report.setResult(TestResultType.SUCCESS);
        try {
            report.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime());
        } catch (DatatypeConfigurationException e) {
            throw new IllegalStateException("Exception while creating XMLGregorianCalendar", e);
        }
        return report;
    }

    public static ErrorLevel resolveReportErrorLevel(String stepLevel, String sessionId, VariableResolver resolver) {
        var errorLevel = ErrorLevel.ERROR;
        if (VariableResolver.isVariableReference(stepLevel)) {
            var resolvedErrorLevel = resolver.resolveVariableAsString(stepLevel);
            try {
                errorLevel = ErrorLevel.valueOf(resolvedErrorLevel.getValue());
            } catch (NullPointerException e) {
                SessionLog.warn(LOG, sessionId, "log.severity.unresolved", stepLevel, ErrorLevel.ERROR.toString());
            } catch (IllegalArgumentException e) {
                SessionLog.warn(LOG, sessionId, "log.severity.invalid", resolvedErrorLevel.getValue(), stepLevel, ErrorLevel.ERROR.toString());
            }
        } else {
            errorLevel = ErrorLevel.valueOf(stepLevel);
        }
        return errorLevel;
    }

    public static void postProcessReport(boolean invert, ErrorLevel errorLevel, TestStepReportType report) {
        if (report != null) {
            // Invert the result if required to do so.
            if (invert) {
                if (report.getResult().equals(TestResultType.FAILURE)) {
                    report.setResult(TestResultType.SUCCESS);
                } else if (report.getResult().equals(TestResultType.SUCCESS)) {
                    report.setResult(TestResultType.FAILURE);
                }
            }
            // Transform errors to warnings if the step is at warning level.
            if (errorLevel == ErrorLevel.WARNING && report.getResult().equals(TestResultType.FAILURE)) {
                // Failed report but with step at warning level - mark as success and convert reported error items to warnings
                convertErrorItemsToWarnings(report);
            }
            if (report instanceof TAR tarReport) {
                // Complete the report's counters.
                completeReportCounters(tarReport);
                // Ensure the report date is present.
                if (tarReport.getDate() == null) {
                    try {
                        tarReport.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime());
                    } catch (DatatypeConfigurationException e) {
                        throw new IllegalStateException(e);
                    }
                }
            }
        }
    }

    public static void convertErrorItemsToWarnings(TestStepReportType report) {
        report.setResult(TestResultType.WARNING);
        if (report instanceof TAR) {
            // Set errors to warnings in counters.
            ValidationCounters counters = ((TAR)report).getCounters();
            if (counters != null) {
                long errorCount = 0;
                if (counters.getNrOfErrors() != null) {
                    errorCount = counters.getNrOfErrors().intValue();
                }
                long warningCount = 0;
                if (counters.getNrOfWarnings() != null) {
                    warningCount = counters.getNrOfWarnings().intValue();
                }
                counters.setNrOfErrors(BigInteger.ZERO);
                counters.setNrOfWarnings(BigInteger.valueOf(errorCount + warningCount));
            }
            // Set errors to warnings in report items.
            TestAssertionGroupReportsType reportsType = ((TAR)report).getReports();
            if (reportsType != null) {
                List<JAXBElement<TestAssertionReportType>> newReports = new ArrayList<>(reportsType.getInfoOrWarningOrError().size());
                for (JAXBElement<TestAssertionReportType> item: reportsType.getInfoOrWarningOrError()) {
                    if (item.getValue() instanceof BAR) {
                        if (item.getName().getLocalPart().equals("error")) {
                            newReports.add(OBJECT_FACTORY_TR.createTestAssertionGroupReportsTypeWarning(item.getValue()));
                        } else {
                            newReports.add(item);
                        }
                    }
                }
                reportsType.getInfoOrWarningOrError().clear();
                reportsType.getInfoOrWarningOrError().addAll(newReports);
            }
        }
    }

    public static void completeReportCounters(TAR report) {
        int errorCount = 0;
        int warningCount = 0;
        int infoCount = 0;
        TestAssertionGroupReportsType reportsType = report.getReports();
        if (reportsType != null) {
            for (JAXBElement<TestAssertionReportType> item : reportsType.getInfoOrWarningOrError()) {
                if (item.getValue() instanceof BAR) {
                    if (item.getName().getLocalPart().equals("error")) {
                        errorCount += 1;
                    } else if (item.getName().getLocalPart().equals("warning")) {
                        warningCount += 1;
                    } else {
                        infoCount += 1;
                    }
                }
            }
        }
        if (report.getCounters() == null) {
            report.setCounters(new ValidationCounters());
        }
        if (report.getCounters().getNrOfErrors() == null) {
            report.getCounters().setNrOfErrors(BigInteger.valueOf(errorCount));
        }
        if (report.getCounters().getNrOfWarnings() == null) {
            report.getCounters().setNrOfWarnings(BigInteger.valueOf(warningCount));
        }
        if (report.getCounters().getNrOfAssertions() == null) {
            report.getCounters().setNrOfAssertions(BigInteger.valueOf(infoCount));
        }
    }

    public static void applyContentTypes(DataType contentType, AnyContent reportItem) {
        if (contentType != null && reportItem != null) {
            if (contentType instanceof MapType) {
                for (var childItem: ((MapType) contentType).getItems().entrySet()) {
                    applyContentTypes(childItem.getValue(), reportItem.getItem().stream().filter(item -> Objects.equals(childItem.getKey(), item.getName())).findFirst().orElse(null));
                }
            } else if (contentType instanceof ListType) {
                var childContentItemIterator = ((ListType) contentType).iterator();
                var childReportItemIterator = reportItem.getItem().iterator();
                while (childContentItemIterator.hasNext() && childReportItemIterator.hasNext()) {
                    var childContentItem = childContentItemIterator.next();
                    var childReportItem = childReportItemIterator.next();
                    applyContentTypes(childContentItem, childReportItem);
                }
            } else if (contentType instanceof StringType) {
                // Apply the defined content type.
                reportItem.setMimeType((String) contentType.getValue());
            }
        }
    }

    public static boolean resolveBooleanFlag(String flagValue, boolean defaultIfEmpty, Supplier<VariableResolver> variableResolverSupplier) {
        if ("false".equalsIgnoreCase(flagValue)) {
            return false;
        } else if ("true".equalsIgnoreCase(flagValue)) {
            return true;
        } else if (VariableResolver.isVariableReference(flagValue)) {
            return variableResolverSupplier.get().resolveVariableAsBoolean(flagValue).getValue();
        } else {
            return defaultIfEmpty;
        }
    }

    public static TAR createReportForException(Throwable error) {
        TAR report = null;
        String message = null;
        Throwable currentError = error;
        // Get the most precise, non-empty error message from the stack trace.
        while (currentError != null) {
            if (currentError.getMessage() != null && !currentError.getMessage().isEmpty()) {
                message = currentError.getMessage();
            }
            currentError = currentError.getCause();
        }
        if (message != null) {
            report = createEmptyReport();
            report.setResult(TestResultType.FAILURE);
            report.setReports(new TestAssertionGroupReportsType());
            BAR item = new BAR();
            item.setDescription(message);
            report.getReports().getInfoOrWarningOrError().add(OBJECT_FACTORY_TR.createTestAssertionGroupReportsTypeError(item));
            report.setCounters(new ValidationCounters());
            report.getCounters().setNrOfErrors(BigInteger.ONE);
            report.getCounters().setNrOfWarnings(BigInteger.ZERO);
            report.getCounters().setNrOfAssertions(BigInteger.ZERO);
        }
        return report;
    }

    /**
     * Sanitize HTML content for a TDL instruction step or a rich text interaction input.
     *
     * @param unsanitizedInput The unsafe input.
     * @return The safe input.
     */
    public static String sanitizeRichTextValue(String unsanitizedInput) {
        return INSTRUCTION_STEP_POLICY.sanitize(unsanitizedInput);
    }

}
