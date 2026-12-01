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

package com.gitb.engine.actors;

import com.gitb.PropertyConstants;
import com.gitb.core.LogLevel;
import com.gitb.core.StepStatus;
import com.gitb.engine.CallbackAuthorizer;
import com.gitb.engine.SessionConfigurationData;
import com.gitb.engine.SessionManager;
import com.gitb.engine.TestEngine;
import com.gitb.engine.TestbedService;
import com.gitb.engine.actors.processors.TestCaseProcessorActor;
import com.gitb.engine.actors.supervisors.SessionSupervisor;
import com.gitb.engine.commands.interaction.*;
import com.gitb.engine.events.model.TestStepStatusEvent;
import com.gitb.engine.testcase.TestCaseContext;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.SessionLog;
import com.gitb.engine.utils.SessionStatusUtils;
import com.gitb.engine.utils.TestCaseUtils;
import com.gitb.tbs.SUTConfiguration;
import com.gitb.tr.TestStepReportType;
import com.gitb.utils.RemoteResourceBudget;
import org.apache.pekko.actor.AbstractActor;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.PoisonPill;
import org.apache.pekko.actor.Props;
import org.apache.pekko.dispatch.Futures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MarkerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

import static com.gitb.engine.testcase.TestCaseContext.TestCaseStateEnum.*;

/**
 * Actor that controls the test execution session.
 */
public class SessionActor extends AbstractActor {

    private static final Logger logger = LoggerFactory.getLogger(SessionActor.class);

    @Override
    public Receive createReceive() {
        return active(new State(TestCaseProcessorActor.create(getContext(), getSessionId())));
    }

    private Receive active(State state) {
        return receiveBuilder()
                .match(LogCommand.class, (msg) -> withContext(msg, state, this::handleLogCommand))
                .match(SendUpdateCommand.class, (msg) -> withContext(msg, state, this::handleSendUpdateCommand))
                .match(UpdateSentEvent.class, (msg) -> withContext(msg, state, this::handleUpdateSentEvent))
                .match(ConnectionClosedEvent.class, (msg) -> withContext(msg, state, this::handleConnectionClosedEvent))
                .match(ConfigureCommand.class, (msg) -> withContext(msg, state, this::handleConfigureCommand))
                .match(StopCommand.class, (msg) -> withContext(msg, state, this::handleStopCommand))
                .match(InitiatePreliminaryCommand.class, (msg) -> withContext(msg, state, this::handleInitiatePreliminaryCommand))
                .match(TestStepStatusEvent.class, (msg) -> withContext(msg, state, this::handleTestStepStatusEvent))
                .match(StartCommand.class, (msg) -> withContext(msg, state, this::handleStartCommand))
                .match(PrepareForStopCommand.class, (msg) -> withContext(msg, state, this::handlePrepareForStopCommand))
                .match(TestSessionFinishedCommand.class, (msg) -> withContext(msg, state, this::handleTestSessionFinishedCommand))
                .match(UnexpectedErrorCommand.class, (msg) -> withContext(msg, state, this::handleUnexpectedErrorCommand))
                .match(RestartCommand.class, (msg) -> withContext(msg, state, this::handleRestartCommand))
                .match(SessionCleanupCommand.class, this::handleSessionCleanupCommand)
                .matchAny((msg) -> withContext(msg, state, this::handleUnexpected))
                .build();
    }

    private <T> void withContext(T message, State state, Consumer<Context<T>> handler) {
        if (!state.isCleanupPhase()) {
            TestCaseContext testCaseContext = SessionManager.getInstance().getContext(getSessionId());
            if (testCaseContext != null) {
                try {
                    handler.accept(new Context<>(message, testCaseContext, state));
                } catch (Exception e) {
                    handleCommandFailure(message, testCaseContext, state, e);
                }
            }
        }
    }

    private void handleCommandFailure(Object message, TestCaseContext context, State state, Exception failure) {
        if (message instanceof StartCommand || message instanceof InitiatePreliminaryCommand || message instanceof PrepareForStopCommand
                || message instanceof TestSessionFinishedCommand || message instanceof StopCommand || message instanceof UnexpectedErrorCommand) {
            // The session's lifecycle cannot proceed. Ignoring this would leave the session stuck.
            failSession(context, state, failure);
        } else {
            logger.warn("Failure while processing [{}] for session [{}]", message.getClass().getSimpleName(), getSessionId(), failure);
        }
    }

    /**
     * End the session as failed due to an internal error.
     *
     * @param context The session's context.
     * @param state The actor's state.
     * @param failure The cause of the failure (optional, e.g. when it has already been logged).
     */
    private void failSession(TestCaseContext context, State state, Exception failure) {
        if (context.getCurrentState() == STOPPED) {
            // The session is already ending.
            logger.error("Failure while ending session [{}]", getSessionId(), failure);
        } else {
            var message = EngineTexts.text(EngineTexts.locale(context), "log.session.failed");
            if (failure != null) {
                SessionLog.error(logger, getSessionId(), failure, "log.session.failed");
            }
            // The session's log messages are no longer processed once stopping, so this is added to the pending updates.
            var stateToUse = state.newWithNewEvent(new UpdateMessage(SessionStatusUtils.logLine(getSessionId(), LogLevel.ERROR, message)));
            var endMessage = new UpdateMessage(SessionStatusUtils.sessionEnd(getSessionId(), StepStatus.ERROR, null, false));
            stopTestSession(context, stateToUse, endMessage, "an internal error");
        }
    }

    private <T> void allowForStates(Action handler, Context<T> ctx, TestCaseContext.TestCaseStateEnum... acceptedStates) {
        var currentState = ctx.testCaseContext().getCurrentState();
        if (acceptedStates != null) {
            boolean accepted = false;
            for (var acceptedState: acceptedStates) {
                if (currentState == acceptedState) {
                    handler.execute();
                    accepted = true;
                    break;
                }
            }
            if (!accepted) {
                unexpectedCommand(ctx.message(), ctx.testCaseContext());
            }
        }
    }

    private State updateState(State newState) {
        getContext().become(active(newState), true);
        return newState;
    }

    private void handleLogCommand(Context<LogCommand> ctx) {
        if (shouldSignalLogEvent(ctx.message(), ctx.testCaseContext())) {
            scheduleNextMessage(new UpdateMessage(ctx.message().getTestStepStatus()), ctx);
        }
    }

    private void handleSendUpdateCommand(Context<SendUpdateCommand> ctx) {
        if (ctx.testCaseContext().getCurrentState() != TestCaseContext.TestCaseStateEnum.STOPPED) {
            if (ctx.state().noEventBeingProcessed()) {
                if (!ctx.state().getEventOutbox().isEmpty()) {
                    updateState(ctx.state().newWithSetEventProcessingFlag(true));
                    sendUpdateSync(ctx.state().getEventOutbox().values().iterator().next(), true);
                }
            }
        }
    }

    private void handleUpdateSentEvent(Context<UpdateSentEvent> ctx) {
        var activeState = updateState(ctx.state().newWithRemovedEvent(ctx.message().getEventUuid()));
        if (ctx.testCaseContext().getCurrentState() != TestCaseContext.TestCaseStateEnum.STOPPED) {
            activeState = updateState(activeState.newWithSetEventProcessingFlag(false));
            if (activeState.getSessionEndEvent() != null) {
                self().tell(new StopCommand(getSessionId()), self());
            } else {
                // Send the next update (if existing).
                self().tell(new SendUpdateCommand(), self());
            }
        }
    }

    private void handleConnectionClosedEvent(Context<ConnectionClosedEvent> ctx) {
        if (ctx.testCaseContext().getCurrentState() == TestCaseContext.TestCaseStateEnum.READY) {
            // In all other statuses we ignore a closed connection. In this case however we need to clean up the test session.
            stopTestSession(ctx.testCaseContext(), ctx.state(), null, "its connection was closed before it started");
        }
    }

    private void handleConfigureCommand(Context<ConfigureCommand> ctx) {
        allowForStates(() -> {
            var context = ctx.testCaseContext();
            try {
                // We update at this point the general settings, even though these are of a global (not per session) scope.
                // We do this as a fail-safe to avoid cases where the test engine did not receive the settings earlier
                // or lost it's state due to a restart.
                CallbackAuthorizer.getInstance().updateSettings(ctx.message().getSettings());
                // The session's language (if provided) is needed to resolve the test case's translations during configuration.
                context.setLocale(SessionConfigurationData.getLocale(ctx.message().getSettings()));
                // The configuration (including the retrieval of inputs provided by reference) has its own limits on the remote resources it can load.
                List<SUTConfiguration> sutConfigurations = RemoteResourceBudget.create().call(() -> {
                    List<SUTConfiguration> configurations = context.configure(
                            ctx.message().getActorConfigurations(),
                            ctx.message().getDomainConfiguration(),
                            ctx.message().getOrganisationConfiguration(),
                            ctx.message().getSystemConfiguration(),
                            ctx.message().getTestServiceConfigurations()
                    );
                    context.addInputs(ctx.message().getInputs());
                    return configurations;
                });
                if (context.getTestCase().getPreliminary() != null) {
                    context.setCurrentState(TestCaseContext.TestCaseStateEnum.CONFIGURATION);
                } else {
                    context.setCurrentState(TestCaseContext.TestCaseStateEnum.READY);
                }
                sendConfigurationResult(sutConfigurations);
            } catch (Exception e) {
                logger.warn("Error while preparing configuration for test session [{}]", getSessionId(), e);
                SessionLog.error(logger, getSessionId(), e, "log.session.configurationError");
                sendConfigurationFailure(e);
            }
        }, ctx, IDLE);
    }

    private void handleStopCommand(Context<StopCommand> ctx) {
        allowForStates(() -> {
            UpdateMessage endMessage = ctx.state().getSessionEndEvent();
            String reason = (endMessage == null) ? "it was requested to stop" : "it finished";
            if (endMessage == null && ctx.message().isExternalStop()) {
                endMessage = createSessionEndMessage(StepStatus.SKIPPED, null, true);
            }
            stopTestSession(ctx.testCaseContext(), ctx.state(), endMessage, reason);
        }, ctx, IDLE, CONFIGURATION, PRELIMINARY, READY, STOPPING, EXECUTION, OUTPUT);
    }

    private void handleInitiatePreliminaryCommand(Context<InitiatePreliminaryCommand> ctx) {
        allowForStates(() -> {
            for (ActorRef actorRef : getContext().getChildren()) {
                actorRef.tell(ctx.message(), self());
            }
            ctx.testCaseContext().setCurrentState(TestCaseContext.TestCaseStateEnum.PRELIMINARY);
        }, ctx, CONFIGURATION);
    }

    private void handleTestStepStatusEvent(Context<TestStepStatusEvent> ctx) {
        allowForStates(() -> {
            var tcContext = ctx.testCaseContext();
            if (tcContext.getCurrentState() == PRELIMINARY) {
                var event = ctx.message();
                if (event.getStepId().equals(TestCaseProcessorActor.PRELIMINARY_STEP_ID) && event.getStatus() == StepStatus.COMPLETED) {
                    tcContext.setCurrentState(TestCaseContext.TestCaseStateEnum.READY);
                }
                scheduleNextMessage(prepareStatusUpdate(event), ctx);
            } else if (tcContext.getCurrentState() == STOPPED) {
                ignoredStatusUpdate(ctx.message());
            } else {
                scheduleNextMessage(prepareStatusUpdate(ctx.message()), ctx);
            }
        }, ctx, PRELIMINARY, STOPPING, EXECUTION, OUTPUT, STOPPED);
    }

    private void handleStartCommand(Context<StartCommand> ctx) {
        allowForStates(() -> {
            ctx.state().getTestCaseProcessorActor().tell(ctx.message(), self());
            ctx.testCaseContext().setCurrentState(TestCaseContext.TestCaseStateEnum.EXECUTION);
        }, ctx, READY);
    }

    private void handlePrepareForStopCommand(Context<PrepareForStopCommand> ctx) {
        allowForStates(() -> {
            ctx.testCaseContext().setCurrentState(TestCaseContext.TestCaseStateEnum.STOPPING);
            ctx.state().getTestCaseProcessorActor().tell(ctx.message(), self());
        }, ctx, STOPPING, EXECUTION, OUTPUT);
    }

    private void handleTestSessionFinishedCommand(Context<TestSessionFinishedCommand> ctx) {
        allowForStates(() -> {
            SessionLog.info(logger, getSessionId(), "log.session.finished", statusText(ctx.message().getStatus()));
            var endEvent = createSessionEndMessage(ctx.message().getStatus(), ctx.message().getResultReport(), false);
            var activeState = updateState(ctx.state().newWithSessionEndEvent(endEvent));
            if (activeState.noEventBeingProcessed()) {
                self().tell(new StopCommand(getSessionId()), self());
            }
        }, ctx, STOPPING, EXECUTION, OUTPUT);
    }

    private void handleUnexpectedErrorCommand(Context<UnexpectedErrorCommand> ctx) {
        // The failure's details have already been recorded in the session's log.
        failSession(ctx.testCaseContext(), ctx.state(), null);
    }

    private void handleRestartCommand(Context<RestartCommand> ctx) {
        allowForStates(() -> ctx.state().getTestCaseProcessorActor().tell(ctx.message(), self()), ctx, STOPPED);
    }

    private void handleSessionCleanupCommand(SessionCleanupCommand message) {
        var sessionEndEvent = message.getSessionEndMessage() == null
                ? createSessionEndMessage(StepStatus.SKIPPED, null, false)
                : message.getSessionEndMessage();
        logger.debug("Signalling end of session [{}]", getSessionId());
        var blockingDispatcher = getContext().system().dispatchers().lookup(ActorSystem.BLOCKING_DISPATCHER);
        var pendingUpdates = message.getPendingUpdates();
        var sessionId = getSessionId();
        Futures.future(() -> {
            try {
                for (UpdateMessage msg: pendingUpdates) {
                    sendUpdateSync(msg, false);
                }
            } catch (Exception e) {
                logger.error("Failed to send pending update for session [{}]", sessionId, e);
            } finally {
                try {
                    sendUpdateSync(sessionEndEvent, false);
                } catch (Exception e) {
                    logger.error("Failed to send session end event for session [{}]", sessionId, e);
                } finally {
                    TestEngine.getInstance().getTbsCallbackHandle().releaseTestbedClient(sessionId);
                }
            }
            return null;
        }, blockingDispatcher);
        self().tell(PoisonPill.getInstance(), self());
    }

    private void handleUnexpected(Context<?> ctx) {
        unexpectedCommand(ctx.message(), ctx.testCaseContext());
    }

    private void scheduleNextMessage(UpdateMessage message, Context<?> ctx) {
        updateState(ctx.state().newWithNewEvent(message));
        if (ctx.testCaseContext().getCurrentState() != TestCaseContext.TestCaseStateEnum.STOPPED) {
            // After stopping, any such updates will be handled in the final cleanup.
            self().tell(new SendUpdateCommand(), self());
        }
    }

    private String getSessionId() {
        return self().path().name();
    }

    private boolean shouldSignalLogEvent(LogCommand message, TestCaseContext context) {
        var logLevel = context.getLogLevelToSignal();
        return (logLevel == LogLevel.DEBUG) ||
                (logLevel == LogLevel.INFO && message.getLogLevel() != LogLevel.DEBUG) ||
                (logLevel == LogLevel.WARNING && (message.getLogLevel() == LogLevel.ERROR || message.getLogLevel() == LogLevel.WARNING)) ||
                (logLevel == LogLevel.ERROR && message.getLogLevel() == LogLevel.ERROR);
    }

    private void stopTestSession(TestCaseContext context, State state, UpdateMessage sessionEndMessage, String reason) {
        context.setCurrentState(TestCaseContext.TestCaseStateEnum.STOPPED);
        String sessionId = getSessionId();
        logger.info("Removing test session [{}] as {}", sessionId, reason);
        try {
            SessionManager.getInstance().endSession(sessionId);
        } finally {
            // Always signal the session's end, even if releasing its resources failed.
            updateState(state.newForCleanupPhase());
            self().tell(new SessionCleanupCommand(sessionId, sessionEndMessage, state.getEventOutbox().values()), self());
        }
    }

    private UpdateMessage createSessionEndMessage(StepStatus result, TestStepReportType report, boolean isExternallyTriggered) {
        return new UpdateMessage(SessionStatusUtils.sessionEnd(getSessionId(), result, report, isExternallyTriggered));
    }

    private void sendConfigurationFailure(final Throwable error) {
        Futures.future(() -> {
            try {
                TestbedService.sendConfigurationFailure(getSessionId(), error);
            } catch (Exception e) {
                logger.error(MarkerFactory.getDetachedMarker(getSessionId()), "Error while sending configuration failure update", e);
            }
            return null;
        }, getContext().system().dispatchers().lookup(ActorSystem.BLOCKING_DISPATCHER));
    }

    private void sendConfigurationResult(final List<SUTConfiguration> sutConfigurations) {
        Futures.future(() -> {
            try {
                TestbedService.sendConfigurationSuccessResult(getSessionId(), sutConfigurations);
            } catch (Exception e) {
                logger.error(MarkerFactory.getDetachedMarker(getSessionId()), "Error while sending configuration completion update", e);
            }
            return null;
        }, getContext().system().dispatchers().lookup(ActorSystem.BLOCKING_DISPATCHER));
    }

    private void sendUpdateSync(final UpdateMessage msg, boolean sendConfirmation) {
        try {
            if (msg == null) {
                throw new IllegalArgumentException("Provided message was null");
            }
            TestbedService.sendStatusUpdate(getSessionId(), msg.getStatusMessage());
        } catch (Exception e) {
            if (msg != null) {
                if (PropertyConstants.LOG_EVENT_STEP_ID.equals(msg.getStatusMessage().getStepId())) {
                    logger.warn(MarkerFactory.getDetachedMarker(getSessionId()), "Error while recording log message in test session log", e);
                } else {
                    logger.warn(MarkerFactory.getDetachedMarker(getSessionId()), String.format("Error while sending update for message [%s] - step ID [%s] - status [%s])", msg.getUuid(), msg.getStatusMessage().getStepId(), msg.getStatusMessage().getStatus()), e);
                }
            } else {
                logger.warn(MarkerFactory.getDetachedMarker(getSessionId()), "Error while sending update - message was null", e);
            }
        } finally {
            if (sendConfirmation) {
                if (msg != null) {
                    self().tell(new UpdateSentEvent(msg.getUuid()), self());
                }
            }
        }
    }

    private UpdateMessage prepareStatusUpdate(TestStepStatusEvent event) {
        return prepareStatusUpdate(event.getSessionId(), event.getStepId(), event.getStatus(), event.getReport(), true, TestCaseUtils.extractStepDescription(event.getStep(), event.getScope()));
    }

    private UpdateMessage prepareStatusUpdate(String sessionId, String stepId, StepStatus status, TestStepReportType report, boolean sendLogMessage, String stepDescription) {
        if (sendLogMessage) {
            if (stepId != null && stepDescription != null) {
                SessionLog.debug(logger, sessionId, "log.session.statusUpdateStep", stepDescription, stepId, statusText(status));
            } else {
                SessionLog.debug(logger, sessionId, "log.session.statusUpdate", statusText(status));
            }
        } else {
            logger.debug("updateStatus ({}, {} , {}) ", sessionId, stepId, status);
        }
        return new UpdateMessage(SessionStatusUtils.status(sessionId, stepId, status, report));
    }

    private void ignoredStatusUpdate(TestStepStatusEvent message) {
        if (message.getStep() != null && message.getStepId() != null) {
            SessionLog.debug(logger, message.getSessionId(), "log.session.statusUpdateStepIgnored", TestCaseUtils.extractStepDescription(message.getStep(), message.getScope()), message.getStepId());
        } else {
            logger.debug(MarkerFactory.getDetachedMarker(message.getSessionId()), String.format("Ignoring status update [%s]", message));
        }
	}

    private static EngineTexts.Localised statusText(StepStatus status) {
        return new EngineTexts.Localised("log.status." + (status == null ? "UNKNOWN" : status.name()));
    }

	private void unexpectedCommand(Object message, TestCaseContext context) {
        // Commands can arrive late or more than once (e.g. a repeated start). These must not disrupt the session.
        logger.warn("Ignoring command [{}] for session [{}] in state [{}]", message.getClass().getName(), context.getSessionId(), context.getCurrentState());
    }

    /**
     * Create the ActorRef object for this Session Actor
     *
     * @param context context
     * @param sessionId session id
     * @return actor reference
     */
    public static ActorRef create(ActorContext context, String sessionId) {
        return context.actorOf(Props.create(SessionActor.class), sessionId);
    }

    /**
     * Construct the actor system path string for this Session Actor given the session id
     *
     * @param sessionId session id
     * @return session actor path
     */
    public static String getPath(String sessionId) {
        return "/user/" + SessionSupervisor.NAME + "/" + sessionId;
    }

    static class State {

        private final ActorRef testCaseProcessorActor;
        private final LinkedHashMap<String, UpdateMessage> eventOutbox;
        private final boolean eventProcessingInProgress;
        private final UpdateMessage sessionEndEvent;
        private final boolean cleanupPhase;

        State(ActorRef testCaseProcessorActor) {
            // Empty initializer for default state.
            this(testCaseProcessorActor, new LinkedHashMap<>(), false, null, false);
        }

        private State(ActorRef testCaseProcessorActor, LinkedHashMap<String, UpdateMessage> eventOutbox, boolean eventProcessingInProgress, UpdateMessage sessionEndEvent, boolean cleanupPhase) {
            this.testCaseProcessorActor = testCaseProcessorActor;
            this.eventOutbox = eventOutbox;
            this.eventProcessingInProgress = eventProcessingInProgress;
            this.sessionEndEvent = sessionEndEvent;
            this.cleanupPhase = cleanupPhase;
        }

        ActorRef getTestCaseProcessorActor() {
            return testCaseProcessorActor;
        }

        LinkedHashMap<String, UpdateMessage> getEventOutbox() {
            return eventOutbox;
        }

        boolean noEventBeingProcessed() {
            return !eventProcessingInProgress;
        }

        UpdateMessage getSessionEndEvent() {
            return sessionEndEvent;
        }

        boolean isCleanupPhase() {
            return cleanupPhase;
        }

        State newWithNewEvent(UpdateMessage message) {
            var newOutbox = new LinkedHashMap<>(eventOutbox);
            newOutbox.put(message.getUuid(), message);
            return new State(testCaseProcessorActor, newOutbox, eventProcessingInProgress, sessionEndEvent, cleanupPhase);
        }

        State newWithSetEventProcessingFlag(boolean eventProcessingInProgress) {
            return new State(testCaseProcessorActor, eventOutbox, eventProcessingInProgress, sessionEndEvent, cleanupPhase);
        }

        State newWithRemovedEvent(String uuidToRemove) {
            var newOutbox = new LinkedHashMap<>(eventOutbox);
            newOutbox.remove(uuidToRemove);
            return new State(testCaseProcessorActor, newOutbox, eventProcessingInProgress, sessionEndEvent, cleanupPhase);
        }

        State newWithSessionEndEvent(UpdateMessage sessionEndEvent) {
            return new State(testCaseProcessorActor, eventOutbox, eventProcessingInProgress, sessionEndEvent, cleanupPhase);
        }

        State newForCleanupPhase() {
            return new State(testCaseProcessorActor, eventOutbox, eventProcessingInProgress, sessionEndEvent, true);
        }

    }

    record Context<T>(T message, TestCaseContext testCaseContext, State state) {}

    @FunctionalInterface
    interface Action {
        void execute();
    }
}
