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

package com.gitb.engine.actors.supervisors;

import com.gitb.engine.SessionRecovery;
import com.gitb.engine.TestbedService;
import com.gitb.engine.actors.SessionActor;
import com.gitb.engine.commands.interaction.*;
import com.gitb.engine.commands.session.CreateCommand;
import com.gitb.engine.commands.session.DestroyCommand;
import com.gitb.engine.events.TestStepStatusEventBus;
import org.apache.pekko.actor.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MarkerFactory;
import scala.PartialFunction;

import java.util.Optional;

/**
 * Created by serbay on 9/4/14.
 * <p>
 * The supervisor of a Test Case Execution instance.
 * <p>
 * All active sessions are children of this actor, so a failure here, or in one session, must never affect the others.
 * For this reason this actor never lets an exception escape (the default supervision would restart it, stopping all
 * sessions), and never restarts a session actor (this would discard its step actors, leaving the session stuck).
 */
public class SessionSupervisor extends com.gitb.engine.actors.Actor {

	private static final Logger logger = LoggerFactory.getLogger(SessionSupervisor.class);
	public static final String NAME = "session";

	// Built from a Scala partial function, as the Pekko Java helpers for this are deprecated.
	private static final OneForOneStrategy STRATEGY = new OneForOneStrategy(PartialFunction.fromFunction(SessionSupervisor::decide));

	/**
	 * The strategy applied to session actors that fail.
	 */
	public static OneForOneStrategy sessionStrategy() {
		return STRATEGY;
	}

	/**
	 * What to do when a session actor fails.
	 *
	 * @param failure The failure.
	 * @return The action to take.
	 */
	public static SupervisorStrategy.Directive decide(Throwable failure) {
		if (!(failure instanceof ActorInitializationException) && failure instanceof Exception) {
			// Ignore the failed message and continue with the session's state intact.
			return SupervisorStrategy.resume();
		} else {
			// The session cannot continue. It is cleaned up once its actor has terminated.
			return SupervisorStrategy.stop();
		}
	}

	@Override
	public SupervisorStrategy supervisorStrategy() {
		return STRATEGY;
	}

	@Override
	public void preRestart(Throwable reason, Optional<Object> message) {
		// Not expected to happen. The default implementation would stop all children, i.e. all active sessions.
		logger.error("The session supervisor is being restarted. Active sessions are not affected.", reason);
	}

	@Override
	public void onReceive(Object message) {
		try {
			/*
			 * The SessionSupervisor acts as a go-between for the specific session actors to make sure that all messages
			 * are received and processed in the correct order. Without this it could be that sessions starting in rapid
			 * succession have their messages processed out of sequence depending on arbitrary delivery times to each session
			 * actor (whereas going through the SessionSupervisor guarantees correct sequencing). In addition, while in the
			 * SessionSupervisor we can make direct child actor lookups that will return with no delay (as opposed to searching
			 * for actors by name outside the actor system that may have slight delays).
			 */
			process(message);
		} catch (Exception e) {
			logger.error("Unable to process command [{}]", message.getClass().getName(), e);
		}
	}

	private void process(Object message) {
        switch (message) {
            case CreateCommand command ->
                // Create a new session
                createSession(command.getSessionId());
            case ConfigureCommand command -> {
                // Configure a session
                String sessionId = command.getSessionId();
                forward(sessionId, command, () -> SessionRecovery.endOrphanedSession(sessionId, "it could not be configured", () -> TestbedService.sendConfigurationFailure(sessionId, new IllegalStateException("The test session is no longer available"))));
            }
            case InitiatePreliminaryCommand command -> {
                // Do the preliminary block
                String sessionId = command.getTestCaseId();
                forward(sessionId, command, () -> SessionRecovery.endOrphanedSession(sessionId, "its preliminary phase could not be initiated"));
            }
            case StartCommand command -> {
                // Start a test session
                String sessionId = command.getSessionId();
                forward(sessionId, command, () -> SessionRecovery.endOrphanedSession(sessionId, "it could not be started"));
            }
            case DestroyCommand command -> {
                // Destroy a session
                String sessionId = command.getSessionId();
                getContext().findChild(sessionId).ifPresentOrElse(
                        actor -> actor.tell(PoisonPill.getInstance(), self()),
                        () -> logger.warn("No actor found to destroy session [{}]", sessionId)
                );
            }
            case ConnectionClosedEvent command -> {
                // Handle connection closure
                String sessionId = command.getSessionId();
                forward(sessionId, command, () -> SessionRecovery.endOrphanedSession(sessionId, "its connection was closed"));
            }
            case StopCommand command -> {
                // Stop a test session
                String sessionId = command.getSessionId();
                forward(sessionId, command, () -> SessionRecovery.endOrphanedSession(sessionId, "it was requested to stop"));
            }
            case RestartCommand command -> {
                // Restart session.
                String sessionId = command.getSessionId();
                getContext().findChild(sessionId).ifPresentOrElse(actor -> {
                    actor.tell(command, self());
                    self().tell(new CreateCommand(command.getNewSessionId()), self());
                }, () -> logger.warn("No actor found to restart session [{}]", sessionId));
            }
            case Terminated terminated -> sessionTerminated(terminated.getActor());
            default -> logger.error("Invalid command [{}]", message.getClass().getName());
        }
	}

	private void createSession(String sessionId) {
		if (getContext().findChild(sessionId).isPresent()) {
			logger.warn("Ignoring request to create session [{}] as it already exists", sessionId);
		} else {
			try {
				ActorRef createdActor = SessionActor.create(getContext(), sessionId);
				getContext().watch(createdActor);
				TestStepStatusEventBus.getInstance().subscribe(createdActor, sessionId);
				logger.debug(MarkerFactory.getDetachedMarker(sessionId), "Created new test session [{}]", sessionId);
			} catch (Exception e) {
				logger.error("Unable to create session [{}]", sessionId, e);
				SessionRecovery.endOrphanedSession(sessionId, "it could not be created");
			}
		}
	}

	private void forward(String sessionId, Object command, Runnable onMissing) {
		getContext().findChild(sessionId).ifPresentOrElse(
				actor -> actor.tell(command, self()),
				() -> {
					logger.info("No actor found for session [{}] to process [{}]", sessionId, command.getClass().getSimpleName());
					onMissing.run();
				}
		);
	}

	private void sessionTerminated(ActorRef actor) {
		String sessionId = actor.path().name();
		TestStepStatusEventBus.getInstance().unsubscribe(actor, sessionId);
		// Sessions that end normally remove their context before terminating. This covers any other case.
		SessionRecovery.endOrphanedSession(sessionId, "its actor terminated unexpectedly");
	}

	public static ActorRef create(ActorSystem system) {
		return system.actorOf(Props.create(SessionSupervisor.class), NAME);
	}
}
