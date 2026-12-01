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

package com.gitb.engine;

import com.gitb.core.LogLevel;
import com.gitb.core.StepStatus;
import com.gitb.engine.actors.ActorSystem;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.SessionStatusUtils;
import com.gitb.tbs.TestbedClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Handles lost test sessions, i.e. sessions that the test engine's client considers active but that cannot be executed
 * anymore. Such sessions are cleaned up and reported as ended (with an undefined result), without affecting any other
 * session. Note that a missing session is not an error: commands can refer to sessions that have since ended.
 * <p>
 * No logging here uses a test session marker, as log lines with a marker are forwarded to the session's actor, which by
 * definition does not exist.
 * <p>
 * This is deliberately not an actor. Its only state is the set of sessions being recovered, while its work blocks (e.g.
 * calls to remote services and to the client) and would have to run outside an actor's message processing anyway.
 */
public final class SessionRecovery {

    private static final Logger logger = LoggerFactory.getLogger(SessionRecovery.class);
    private static final Set<String> IN_PROGRESS = ConcurrentHashMap.newKeySet();

    private SessionRecovery() {
    }

    /**
     * End a session for which the engine still holds a context, but that has no actor to execute it. This does nothing
     * if the session has no context. It is safe to call repeatedly. The work takes place asynchronously.
     *
     * @param sessionId The session ID.
     * @param reason The reason, for the application log.
     */
    public static void endOrphanedSession(String sessionId, String reason) {
        endOrphanedSession(sessionId, reason, null);
    }

    /**
     * As {@link #endOrphanedSession(String, String)} but also carrying out an action before the session is ended.
     *
     * @param sessionId The session ID.
     * @param reason The reason, for the application log.
     * @param beforeEnd The action to carry out first (optional).
     */
    public static void endOrphanedSession(String sessionId, String reason, Runnable beforeEnd) {
        if (SessionManager.getInstance().exists(sessionId) && IN_PROGRESS.add(sessionId)) {
            runInBackground(() -> {
                try {
                    var context = SessionManager.getInstance().getContext(sessionId);
                    if (context != null) {
                        logger.warn("Removing test session [{}] as lost: {}", sessionId, reason);
                        var message = EngineTexts.text(EngineTexts.locale(context), "log.session.lost");
                        var callbackHandle = TestEngine.getInstance().getTbsCallbackHandle();
                        var client = callbackHandle == null ? null : callbackHandle.getTestbedClient(sessionId);
                        if (beforeEnd != null) {
                            attempt(sessionId, "prepare its removal", beforeEnd);
                        }
                        attempt(sessionId, "release its callback registrations", () -> CallbackManager.getInstance().sessionEnded(sessionId));
                        attempt(sessionId, "release its resources", () -> SessionManager.getInstance().endSession(sessionId));
                        if (client != null) {
                            attempt(sessionId, "add to its log", () -> client.updateStatus(SessionStatusUtils.logLine(sessionId, LogLevel.ERROR, message)));
                            signalEnd(sessionId, client);
                        }
                        if (callbackHandle != null) {
                            callbackHandle.releaseTestbedClient(sessionId);
                        }
                    }
                } finally {
                    IN_PROGRESS.remove(sessionId);
                }
            });
        }
    }

    /**
     * React to a command for a session of which the engine holds no context, by informing the client that sent it that
     * the session is over.
     * <p>
     * A session that is in the process of ending no longer has a context, but still has a registered client until its
     * final result is sent. In this case nothing is done, so that the actual result is not replaced.
     *
     * @param sessionId The session ID.
     * @param requester The client that sent the command (optional). This is retrieved immediately, on the calling thread.
     * @param reason The reason, for the application log.
     */
    public static void handleUnknownSession(String sessionId, Supplier<TestbedClient> requester, String reason) {
        if (SessionManager.getInstance().notExists(sessionId)) {
            var callbackHandle = TestEngine.getInstance().getTbsCallbackHandle();
            if (callbackHandle != null && callbackHandle.getTestbedClient(sessionId) != null) {
                logger.debug("Ignoring command for test session [{}] that is ending: {}", sessionId, reason);
            } else {
                logger.info("Command for unknown test session [{}]: {}", sessionId, reason);
                if (requester != null) {
                    attempt(sessionId, "signal that it is over", () -> {
                        var client = requester.get();
                        if (client != null) {
                            runInBackground(() -> signalEnd(sessionId, client));
                        }
                    });
                }
            }
        }
    }

    private static void signalEnd(String sessionId, TestbedClient client) {
        attempt(sessionId, "signal its end", () -> client.updateStatus(SessionStatusUtils.sessionEnd(sessionId, StepStatus.SKIPPED, null, true)));
    }

    private static void attempt(String sessionId, String description, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            logger.warn("Unable to {} for test session [{}]", description, sessionId, e);
        }
    }

    private static void runInBackground(Runnable work) {
        // The cleanup and the calls to the client may block, and must not delay the handling of other sessions.
        TestEngine.getInstance()
                .getEngineActorSystem()
                .getActorSystem()
                .dispatchers()
                .lookup(ActorSystem.BLOCKING_DISPATCHER)
                .execute(work);
    }

}
