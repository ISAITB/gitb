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

package com.gitb.engine.actors.processors;

import com.gitb.PropertyConstants;
import com.gitb.common.AliasManager;
import com.gitb.core.ErrorCode;
import com.gitb.core.StepStatus;
import com.gitb.core.TestRole;
import com.gitb.core.TestRoleEnumeration;
import com.gitb.engine.actors.Actor;
import com.gitb.engine.commands.interaction.PrepareForStopCommand;
import com.gitb.engine.commands.interaction.RestartCommand;
import com.gitb.engine.commands.interaction.StartCommand;
import com.gitb.engine.commands.interaction.StopCommand;
import com.gitb.engine.events.TestStepStatusEventBus;
import com.gitb.engine.events.model.*;
import com.gitb.engine.expr.PossibleDomainIdentifier;
import com.gitb.engine.expr.resolvers.VariableResolver;
import com.gitb.engine.testcase.TestCaseContext;
import com.gitb.engine.testcase.TestCaseScope;
import com.gitb.engine.utils.SessionLog;
import com.gitb.engine.utils.StepContext;
import com.gitb.engine.utils.TestCaseUtils;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.tdl.*;
import com.gitb.tdl.Process;
import com.gitb.tr.*;
import com.gitb.tr.ObjectFactory;
import com.gitb.types.MapType;
import com.gitb.utils.RemoteResourceBudget;
import com.gitb.utils.RemoteResourceLimitException;
import com.gitb.utils.ThrowingRunnable;
import com.gitb.utils.XMLDateTimeUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.reflect.ConstructorUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.PoisonPill;
import org.apache.pekko.actor.Props;
import org.apache.pekko.dispatch.Futures;
import org.apache.pekko.japi.Creator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;
import scala.concurrent.ExecutionContext;
import scala.concurrent.Future;

import javax.xml.datatype.DatatypeConfigurationException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import static com.gitb.engine.utils.TestCaseUtils.createReportForException;

/**
 * Created by serbay on 9/11/14.
 */
public abstract class AbstractTestStepActor<T> extends Actor {
	private static final Logger logger = LoggerFactory.getLogger(AbstractTestStepActor.class);

	public static final String STEP_SEPARATOR = ".";
	// Applied to error messages that may come from test services, so matching must remain linear: the package prefix can
	// only start at a word boundary and does not backtrack, and the length of the class name is limited.
	public static final String EXCEPTION_SANITIZATION_EXPRESSION =  "(?:(?<![a-z\\d_.])(?:[a-z][a-z\\d_]*+\\.)++)?(?:([A-Z]\\S{0,200})(?:Exception|Error|Fault))";

	protected final T step;
	protected final TestCaseScope scope;
	protected final String stepId;
	protected final StepContext stepContext;
	private ExitScopeType exitScopeToReport;
	protected boolean receivedPrepareForStop = false;
	protected boolean receivedStop = false;
	// The limits on the remote resources loaded by the work of this step (shared by all of its messages and futures).
	private final RemoteResourceBudget remoteBudget = RemoteResourceBudget.create();

	public AbstractTestStepActor(T step, TestCaseScope scope, String stepId, StepContext stepContext) {
		this.scope = scope;
		this.stepId = stepId;
		this.step = step;
		this.stepContext = stepContext;
	}

	/**
	 * Carry out synchronous work within this actor.
	 * <p>
	 * This method is a central placeholder for all subclasses to use to apply specific additional behaviours. It must be
	 * used for all work of the actor that evaluates expressions or invokes handlers, i.e. the processing of messages and of
	 * futures (with {@link #doFutureWork(Callable, ExecutionContext)}), as these are processed on different threads. Work
	 * that bypasses these methods (e.g. by calling {@code Futures.future} directly) is not subject to the behaviours below.
	 * <p>
	 * The current behaviour applied is to limit the remote resources that this actor can load. The limits apply to the
	 * work of this actor only, and not to that of the child actors it creates.
	 * <p>
	 * If further behaviours are added they should be composed within this method (and the future variant), so that the
	 * order in which they apply is defined in a single place.
	 *
	 * @param work The work to perform.
	 * @throws Exception If the work fails.
	 * @throws RemoteResourceLimitException If a remote resource lookup limit was reached resulting in a failure.
	 */
	protected void doWork(ThrowingRunnable work) throws Exception {
		remoteBudget.run(work);
	}

	/**
	 * Carry out synchronous work within this actor to process a message (see {@link #doWork(ThrowingRunnable)}).
	 * <p>
	 * All implementations of {@code onReceive} must use this method. A failure of the processing, including one caused
	 * by an applied limit, is reported as a failure of the step. It must not escape from {@code onReceive}: the default
	 * supervision restarts the actor, losing the state of the step (e.g. its promise), which would leave the step stuck.
	 *
	 * @param work The work to perform.
	 */
	protected void doMessageWork(ThrowingRunnable work) {
		try {
			doWork(work);
		} catch (Exception e) {
			error(e);
		}
	}

	/**
	 * Carry out asynchronous work within this actor.
	 * <p>
	 * This method is the equivalent of {@link #doWork(ThrowingRunnable)} for work carried out in a future, and the same
	 * considerations apply.
	 *
	 * @param work The work.
	 * @param executor The executor to use to carry out the work.
	 * @return The future of the work's result.
	 * @param <R> The result type.
	 */
	protected <R> Future<R> doFutureWork(Callable<R> work, ExecutionContext executor) {
		return Futures.future(() -> remoteBudget.call(work), executor);
	}

	protected void setExitScopeToReport(ExitScopeType exitScopeToReport) {
		this.exitScopeToReport = exitScopeToReport;
	}

	protected String sessionId() {
		return scope.getContext().getSessionId();
	}

	protected Marker addMarker() {
		return MarkerFactory.getDetachedMarker(scope.getContext().getSessionId());
	}

	/**
	 * Initialize the Processor in this function
	 *
     */
	protected abstract void init() throws Exception;

	/**
	 * Put your processing logic in this function
	 *
     */
	protected abstract void start() throws Exception;

	/**
	 * Stop your execution
	 */
	protected void stop() {
		this.receivedStop = true;
	}

	/**
	 * Prepare to stop the execution
	 */
	protected void prepareForStop(PrepareForStopCommand command) {
		this.receivedPrepareForStop = true;
		for (ActorRef child : getContext().getChildren()) {
			try {
				if (!child.equals(command.getOriginalSource())) {
					child.tell(command, self());
				}
			} catch (Exception e) {
				throw new IllegalStateException(e);
			}
		}
		reactToPrepareForStop();
	}

	protected void reactToPrepareForStop() {
		stop();
	}

	/**
	 * If step is waiting input in some phase, implement this to handle the input event
	 *
     */
	protected void handleInputEvent(InputEvent event) {
	}

	/**
	 * If step is a container step waiting status events from its children, implement this
	 *
     */
	protected void handleStatusEvent(StatusEvent event) throws Exception {
        inform(event);
	}

	/**
	 * Initialization of processor before any processing occurs
	 * (Subscribe to events)
	 */
	@Override
	public void preStart() {
		try {
			super.preStart();
			doWork(this::init);
		} catch (Exception e) {
			error(e);
		}
	}

	/**
	 * Commands and Events for TestStep Processors
	 *
     */
	@Override
	public void onReceive(Object message) {
		doMessageWork(() -> processMessage(message));
	}

	private void processMessage(Object message) throws Exception {
		super.onReceive(message);
		if (message instanceof ErrorStatusEvent) {
			handleStatusEvent((StatusEvent) message);
		} else if (message instanceof StatusEvent) {
			handleStatusEvent((StatusEvent) message);
		} else if (message instanceof InputEvent) {
			handleInputEvent((InputEvent) message);
		} else if (message instanceof StartCommand) {
			if (skipStep()) {
				skipped();
			} else {
				start();
			}
		} else if (message instanceof StopCommand) {
			stop();
		} else if (message instanceof PrepareForStopCommand) {
			prepareForStop((PrepareForStopCommand)message);
		} else if (message instanceof RestartCommand) {
			stop();
			init();
			start();
		} else {
			throw new GITBEngineInternalError("Invalid command [" + message.getClass().getName() + "]");
		}
	}

	protected boolean skipStep() {
		String flagToCheck = null;
		if (step instanceof TestConstruct testConstruct) {
			flagToCheck = testConstruct.getSkipped();
		} else if (step instanceof Assign assignStep) {
			flagToCheck = assignStep.getSkipped();
		} else if (step instanceof Log logStep) {
			flagToCheck = logStep.getSkipped();
		}
		return TestCaseUtils.resolveBooleanFlag(flagToCheck, false, () -> new VariableResolver(scope));
	}

	protected void waiting() {
		waiting(null);
	}

	protected void waiting(TestStepReportType testStepReport) {
		updateTestStepStatus(StepStatus.WAITING, testStepReport);
	}

	protected void processing() {
		processing(null);
	}

	protected void processing(TestStepReportType testStepReport) {
		updateTestStepStatus(StepStatus.PROCESSING, testStepReport);
	}

	protected void skipped() {
		updateTestStepStatus(StepStatus.SKIPPED, null);
	}

	protected void completed() {
		completed(null);
	}

	protected void completed(TestStepReportType testStepReport) {
		updateTestStepStatus(StepStatus.COMPLETED, testStepReport);
	}

	protected void childrenHasWarning() {
		updateTestStepStatus(new StatusEvent(StepStatus.WARNING, scope, self()), null);
	}

	protected void childrenHasError() {
		updateTestStepStatus(new StatusEvent(StepStatus.ERROR, scope, self()), null);
	}

	protected void error(Throwable throwable) {
		error(throwable, null);
	}

	protected void error(Throwable throwable, TestStepReportType testStepReport) {
		updateTestStepStatus(throwable, testStepReport);
	}

	protected void inform(StatusEvent event) {
		inform(event, null);
	}

	protected void inform(StatusEvent event, TestStepReportType testStepReport) {
		updateTestStepStatus(event, testStepReport);
	}

	protected void updateTestStepStatus(Throwable throwable, TestStepReportType report) {
		ErrorStatusEvent statusEvent = new ErrorStatusEvent(throwable, scope, self());

		updateTestStepStatus(statusEvent, report);
	}

	protected void updateTestStepStatus(StepStatus status, TestStepReportType report) {
		StatusEvent statusEvent = new StatusEvent(status, scope, self());
		updateTestStepStatus(statusEvent, report);
	}

	protected void updateTestStepStatus(StatusEvent statusEvent, TestStepReportType report) {
		updateTestStepStatus(getContext(), statusEvent, report);
	}

	protected void updateTestStepStatus(ActorContext context, StepStatus status, TestStepReportType report) {
		StatusEvent statusEvent = new StatusEvent(status, scope, self());
		updateTestStepStatus(context, statusEvent, report);
	}

	protected void updateTestStepStatus(ActorContext context, StatusEvent statusEvent, TestStepReportType report) {
		updateTestStepStatus(context, statusEvent, report, true);
	}

	protected void updateTestStepStatus(ActorContext context, StatusEvent statusEvent, TestStepReportType report, boolean reportTestStepStatus) {
		updateTestStepStatus(context, statusEvent, report, reportTestStepStatus, true);
	}

	protected MapType getStepSuccessMap() {
		return ((MapType)(scope.getVariable(PropertyConstants.STEP_SUCCESS_MAP, true).getValue()));
	}

	protected MapType getStepStatusMap() {
		return ((MapType)(scope.getVariable(PropertyConstants.STEP_STATUS_MAP, true).getValue()));
	}

    protected MapType getStepReportMap() {
        return ((MapType)(scope.getVariable(PropertyConstants.STEP_REPORT_MAP, true).getValue()));
    }

	protected void updateStepStatusMaps(StepStatus status, TestStepReportType report) {
		if (((TestConstruct)step).getId() != null) {
			TestCaseUtils.updateStepStatusMaps(getStepSuccessMap(), getStepStatusMap(), getStepReportMap(), (TestConstruct) step, scope, status, report);
		}
	}

	protected void updateTestStepStatus(ActorContext context, StatusEvent statusEvent, TestStepReportType report, boolean reportTestStepStatus, boolean logError) {

		if (logError && statusEvent instanceof ErrorStatusEvent) {
			SessionLog.error(logger, sessionId(), ((ErrorStatusEvent) statusEvent).getException(), "log.step.unexpectedError", TestCaseUtils.extractStepDescription(step, statusEvent.getScope()), stepId);
		}

		StepStatus status = statusEvent.getStatus();
		boolean isEndStatus = status == StepStatus.COMPLETED || status == StepStatus.ERROR || status == StepStatus.SKIPPED || status == StepStatus.WARNING;

		if (step instanceof TestConstruct) {
			updateStepStatusMaps(status, report);
		}

		// Notify the parent step.
		if (exitScopeToReport != null) {
			/*
			 * We have an exit to bubble up. Wrap the original event to add the scope of the exit for further processing
			 * by the step's parent.
			 */
			statusEvent = new ExitEvent(statusEvent, exitScopeToReport);
		}

		context.parent().tell(statusEvent, self());
		// Complete the current step's report for feedback (if needed).
		if (reportTestStepStatus && stepId != null && !stepId.isEmpty()) {
			if (isEndStatus && report == null) {
				switch (status) {
					case COMPLETED:
						report = constructDefaultReport(TestResultType.SUCCESS);
						break;
					case SKIPPED:
						report = constructDefaultReport(TestResultType.UNDEFINED);
						break;
					case WARNING:
						report = constructDefaultReport(TestResultType.WARNING);
						break;
					case ERROR:
						if (statusEvent instanceof ErrorStatusEvent
								&& ((ErrorStatusEvent) statusEvent).getException() != null) {
							report = constructDefaultErrorReport((ErrorStatusEvent) statusEvent);
						} else {
							report = constructDefaultReport(TestResultType.FAILURE);
						}
						break;
				}
			}
			final TestStepStatusEvent event = new TestStepStatusEvent(scope.getContext().getSessionId(), stepId, status, report, self(), step, scope);
			TestStepStatusEventBus.getInstance().publish(event);
		}
		// If this is the final status for the step stop the actor.
		if (isEndStatus) {
			self().tell(PoisonPill.getInstance(), self());
		}
	}

	protected TestStepReportType constructDefaultReport(TestResultType resultType) {
		TestStepReportType report = null;

		try {
			if (step instanceof IfStep) {
				report = new DR();
			} else {
				report = new SR();
			}
			report.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime());
			report.setResult(resultType);

		} catch (DatatypeConfigurationException e) {
            logger.error(addMarker(), "An error occurred while trying to construct a completed report for [{}] with id [{}]", step, stepId);
		}

		return report;
	}

	protected TestStepReportType constructDefaultErrorReport(ErrorStatusEvent statusEvent) {
		TAR report = new TAR();
		try {
			ObjectFactory trObjectFactory = new ObjectFactory();
			report.setResult(TestResultType.FAILURE);
            report.setDate(XMLDateTimeUtils.getXMLGregorianCalendarDateTime());
			report.setReports(new TestAssertionGroupReportsType());

			BAR error = new BAR();
			Exception exception = (Exception) statusEvent.getException();
			String message;
			if (exception instanceof GITBEngineInternalError && exception.getCause() != null) {
				message = exception.getCause().getMessage();
			} else {
				message = exception.getMessage();
			}
			if (message != null) {
				error.setDescription(message.replaceAll(EXCEPTION_SANITIZATION_EXPRESSION, "$1"));
			}

			report.getReports().getInfoOrWarningOrError().add(trObjectFactory.createTestAssertionGroupReportsTypeError(error));

		} catch (DatatypeConfigurationException e) {
            logger.error(addMarker(), "An error occurred while trying to construct a report for exception [{}]", statusEvent.getException(), e);
		}
		return report;
	}

	public static <T, S extends AbstractTestStepActor<T>> ActorRef create(final Class<S> clazz, ActorContext context, T step, TestCaseScope scope, String stepId, StepContext stepContext) throws Exception {
		String name = (String) FieldUtils.readStaticField(clazz, "NAME");
		if (name == null) {
			return context.actorOf(props(clazz, step, scope, stepId, stepContext));
		} else {
			return context.actorOf(props(clazz, step, scope, stepId, stepContext), getName(name));
		}
	}

	public static <T, S extends AbstractTestStepActor<T>> Props props(final Class<S> clazz, final T step, final TestCaseScope scope, final String stepId) {
		return Props.create(clazz, (Creator<S>) () -> ConstructorUtils.invokeConstructor(clazz, step, scope, stepId));
	}

	public static <T, S extends AbstractTestStepActor<T>> Props props(final Class<S> clazz, final T step, final TestCaseScope scope, final String stepId, final StepContext stepContext) {
		return Props.create(clazz, (Creator<S>) () -> ConstructorUtils.invokeConstructor(clazz, step, scope, stepId, stepContext));
	}

	public static String getName(String actorName) {
		return actorName + "-" + RandomStringUtils.secure().next(5, true, true);
	}

	TestRole getSUTActor() {
		return getSUTActors().getFirst();
	}

	List<TestRole> getSUTActors() {
		List<TestRole> sutActors = new ArrayList<>();
		if (scope.getContext().getTestCase() != null && scope.getContext().getTestCase().getActors() != null && scope.getContext().getTestCase().getActors().getActor() != null) {
			for (TestRole role: scope.getContext().getTestCase().getActors().getActor()) {
				if (role.getRole() == TestRoleEnumeration.SUT) {
					sutActors.add(role);
				}
			}
		}
		return Collections.unmodifiableList(sutActors);
	}

	protected void handleFutureFailure(Throwable failure) {
		if (failure instanceof GITBEngineInternalError && ((GITBEngineInternalError)failure).getErrorInfo() != null && ((GITBEngineInternalError)failure).getErrorInfo().getErrorCode() == ErrorCode.CANCELLATION) {
			// This is a cancelled step due to a session being stopped.
			updateTestStepStatus(getContext(), new StatusEvent(StepStatus.SKIPPED, scope, self()), null, true, false);
		} else {
			// Unexpected error.
            TAR report = null;
            if (step instanceof Verify || step instanceof MessagingStep || step instanceof Process) {
                report = createReportForException(failure);
            }
			updateTestStepStatus(getContext(), new ErrorStatusEvent(failure, scope, self()), report, true, true);
		}
	}

	protected PossibleDomainIdentifier resolveProcessingHandler(String handlerValue, Supplier<VariableResolver> variableResolverSupplier) {
		if (VariableResolver.isVariableReference(handlerValue)) {
			return variableResolverSupplier.get().resolveAsPossibleDomainIdentifier(handlerValue);
        } else {
            return new PossibleDomainIdentifier(null, AliasManager.getInstance().resolveProcessingHandler(handlerValue));
        }
	}

	protected boolean isRunnable() {
		return !receivedPrepareForStop && !receivedStop && scope.getContext().getCurrentState() != TestCaseContext.TestCaseStateEnum.STOPPING && scope.getContext().getCurrentState() != TestCaseContext.TestCaseStateEnum.STOPPED;
	}

}
