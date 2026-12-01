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

package com.gitb.tbs;

import com.gitb.engine.SessionManager;
import com.gitb.engine.SessionRecovery;
import com.gitb.engine.TestEngine;
import com.gitb.engine.TestbedService;
import com.gitb.engine.actors.SessionActor;
import com.gitb.engine.actors.processors.TestCaseProcessorActor;
import com.gitb.engine.actors.supervisors.SessionSupervisor;
import com.gitb.engine.commands.interaction.StopCommand;
import com.gitb.engine.commands.interaction.UnexpectedErrorCommand;
import com.gitb.engine.messaging.MessagingContext;
import com.gitb.engine.testcase.TestCaseContext;
import com.gitb.messaging.IMessagingHandler;
import com.gitb.tbs.impl.TestbedServiceCallbackHandler;
import com.gitb.tr.TestResultType;
import org.apache.pekko.actor.ActorInitializationException;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.PoisonPill;
import org.apache.pekko.actor.SupervisorStrategy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static com.gitb.tbs.TdlTestHelper.assertSuccess;
import static com.gitb.tbs.TdlTestHelper.runAsync;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Checks that a failure concerning one test session never takes down, or leaves stranded, that or any other session.
 */
class SessionResilienceTest extends BaseIntegrationTest {

    @BeforeAll
    static void stubFixtures() {
        stubTdl("res-bystander", "tdl/res/res-bystander.xml");
        stubTdl("res-waiting", "tdl/res/res-waiting.xml");
        stubTdl("res-preliminary", "tdl/res/res-preliminary.xml");
    }

    @Test
    void stopOfSessionWithoutActorDoesNotAffectOtherSessions() throws Exception {
        var bystander = runAsync("res-bystander", null, List.of());
        TestEngine.getInstance().getEngineActorSystem().getSessionSupervisor()
                .tell(new StopCommand(UUID.randomUUID().toString(), true), ActorRef.noSender());
        assertSuccess(bystander.result().get(15, TimeUnit.SECONDS).status());
    }

    @Test
    void startOfUnknownSessionDoesNotAffectOtherSessions() throws Exception {
        var bystander = runAsync("res-bystander", null, List.of());
        TestbedService.start(UUID.randomUUID().toString());
        assertSuccess(bystander.result().get(15, TimeUnit.SECONDS).status());
    }

    @Test
    void sessionCanBeStoppedBeforeItsPreliminaryPhase() throws Exception {
        var session = configure("res-preliminary");
        TestbedService.stop(session.sessionId(), false);
        assertEnded(session, TestResultType.UNDEFINED);
    }

    @Test
    void sessionCanBeStoppedDuringItsPreliminaryPhase() throws Exception {
        var client = new TestCapturingClient();
        // The user never replies to the preliminary interaction.
        client.respondToInteractionsWith(request -> {
            sleep(60000);
            return List.of();
        });
        var session = configure("res-preliminary", client);
        TestbedService.initiatePreliminary(session.sessionId());
        sleep(1000);
        TestbedService.stop(session.sessionId(), false);
        assertEnded(session, TestResultType.UNDEFINED);
    }

    @Test
    void unexpectedInternalErrorEndsTheSessionAsFailed() throws Exception {
        var run = runAsync("res-waiting", null, List.of());
        sleep(1000);
        TestEngine.getInstance().getEngineActorSystem().getActorSystem()
                .actorSelection(SessionActor.getPath(run.sessionId()))
                .tell(new UnexpectedErrorCommand(run.sessionId()), ActorRef.noSender());
        var result = run.result().get(10, TimeUnit.SECONDS);
        assertEquals(TestResultType.FAILURE, result.status().getReport().getResult());
        waitUntil(() -> SessionManager.getInstance().notExists(run.sessionId()));
    }

    @Test
    void failingMessagingServiceDoesNotPreventSessionCleanup() throws Exception {
        var run = runAsync("res-waiting", null, List.of());
        sleep(1000);
        var handler = mock(IMessagingHandler.class);
        doThrow(new IllegalStateException("The messaging service is unreachable")).when(handler).endSession(anyString());
        addMessagingContext(run.sessionId(), "failing-handler", new MessagingContext(handler, "failing-handler", UUID.randomUUID().toString(), List.of()));
        TestbedService.stop(run.sessionId(), false);
        var result = run.result().get(10, TimeUnit.SECONDS);
        assertEquals(TestResultType.UNDEFINED, result.status().getReport().getResult());
        waitUntil(() -> SessionManager.getInstance().notExists(run.sessionId()));
    }

    @Test
    void commandsForSessionsWithoutActorEndOnlyThoseSessions() throws Exception {
        var bystander = runAsync("res-bystander", null, List.of());
        var stopped = orphan();
        var started = orphan();
        var initiated = orphan();
        var disconnected = orphan();
        TestbedService.stop(stopped.sessionId(), false);
        TestbedService.start(started.sessionId());
        TestbedService.initiatePreliminary(initiated.sessionId());
        TestbedService.stop(disconnected.sessionId(), true);
        for (var session : List.of(stopped, started, initiated, disconnected)) {
            assertEnded(session, TestResultType.UNDEFINED);
            assertTrue(session.client().logMessages().stream().anyMatch(line -> line.contains("no longer available")),
                    "The reason should be recorded in the session's log");
        }
        // Commands referring again to the sessions that are now gone remain harmless.
        TestbedService.stop(stopped.sessionId(), false);
        supervisor().tell(new StopCommand(started.sessionId(), true), ActorRef.noSender());
        supervisor().tell("an invalid command", ActorRef.noSender());
        assertSuccess(bystander.result().get(15, TimeUnit.SECONDS).status());
    }

    @Test
    void configurationOfSessionWithoutActorIsReportedAsFailed() throws Exception {
        var session = orphan();
        TestbedService.configure(session.sessionId(), TdlTestHelper.configurationsWithLocale(null), List.of());
        var configuration = session.client().configurationResult().get(10, TimeUnit.SECONDS);
        assertNotNull(configuration.getErrorCode());
        assertEnded(session, TestResultType.UNDEFINED);
    }

    @Test
    void commandsForUnknownSessionsInformTheRequester() throws Exception {
        List<Consumer<Supplier<TestbedClient>>> commands = List.of(
                requester -> TestbedService.start(UUID.randomUUID().toString(), requester),
                requester -> TestbedService.stop(UUID.randomUUID().toString(), false, requester),
                requester -> TestbedService.initiatePreliminary(UUID.randomUUID().toString(), requester)
        );
        for (var command : commands) {
            var requester = new TestCapturingClient();
            command.accept(() -> requester);
            var status = requester.sessionResult().get(10, TimeUnit.SECONDS);
            assertEquals(TestResultType.UNDEFINED, status.getReport().getResult());
            assertEquals(TestCaseProcessorActor.TEST_SESSION_END_EXTERNAL_STEP_ID, status.getStepId());
            // Nothing is added to the log, as the session may well have completed normally.
            assertTrue(requester.logMessages().isEmpty());
        }
    }

    @Test
    void closedConnectionOfUnknownSessionIsIgnored() {
        var requester = new TestCapturingClient();
        TestbedService.stop(UUID.randomUUID().toString(), true, () -> requester);
        sleep(1000);
        assertTrue(requester.allStatuses().isEmpty());
    }

    @Test
    void commandForSessionThatIsEndingDoesNotReplaceItsResult() {
        // A session that is ending has no context anymore, but still has a registered client to receive its result.
        String sessionId = UUID.randomUUID().toString();
        var sessionClient = new TestCapturingClient();
        var requester = new TestCapturingClient();
        TestbedServiceCallbackHandler.getInstance().registerForTest(sessionId, sessionClient);
        try {
            TestbedService.stop(sessionId, false, () -> requester);
            sleep(1000);
            assertTrue(sessionClient.allStatuses().isEmpty());
            assertTrue(requester.allStatuses().isEmpty());
        } finally {
            TestbedServiceCallbackHandler.getInstance().releaseTestbedClient(sessionId);
        }
    }

    @Test
    void stopRightAfterCompletionKeepsTheSessionsResult() throws Exception {
        var run = runAsync("res-bystander", null, List.of());
        var requester = new TestCapturingClient();
        var result = run.result().get(15, TimeUnit.SECONDS);
        TestbedService.stop(run.sessionId(), false, () -> requester);
        sleep(1000);
        assertSuccess(result.status());
        assertEquals(1, result.allStatuses().stream().filter(SessionResilienceTest::isSessionEnd).count());
    }

    @Test
    void sessionWhoseActorTerminatesIsCleanedUp() throws Exception {
        var bystander = runAsync("res-bystander", null, List.of());
        var run = runAsync("res-waiting", null, List.of());
        sleep(1000);
        TestEngine.getInstance().getEngineActorSystem().getActorSystem()
                .actorSelection(SessionActor.getPath(run.sessionId()))
                .tell(PoisonPill.getInstance(), ActorRef.noSender());
        var result = run.result().get(10, TimeUnit.SECONDS);
        assertEquals(TestResultType.UNDEFINED, result.status().getReport().getResult());
        waitUntil(() -> SessionManager.getInstance().notExists(run.sessionId()));
        assertSuccess(bystander.result().get(15, TimeUnit.SECONDS).status());
    }

    @Test
    void repeatedStartIsIgnored() throws Exception {
        var run = runAsync("res-bystander", null, List.of());
        sleep(500);
        TestbedService.start(run.sessionId());
        assertSuccess(run.result().get(15, TimeUnit.SECONDS).status());
    }

    @Test
    void repeatedRecoveryEndsTheSessionOnce() throws Exception {
        var session = orphan();
        for (int i = 0; i < 5; i++) {
            SessionRecovery.endOrphanedSession(session.sessionId(), "of a test");
        }
        assertEnded(session, TestResultType.UNDEFINED);
        sleep(500);
        assertEquals(1, session.client().allStatuses().stream().filter(SessionResilienceTest::isSessionEnd).count());
    }

    @Test
    void failedSessionActorsAreNeverRestarted() {
        // Failures are ignored where the session can continue, and otherwise only that session is stopped.
        assertEquals(SupervisorStrategy.resume(), SessionSupervisor.decide(new IllegalStateException()));
        assertEquals(SupervisorStrategy.stop(), SessionSupervisor.decide(new AssertionError()));
        assertEquals(SupervisorStrategy.stop(), SessionSupervisor.decide(new ActorInitializationException(ActorRef.noSender(), "Failed", new IllegalStateException())));
        // The strategy that the supervisor actually applies follows these decisions, for any kind of failure.
        var decider = SessionSupervisor.sessionStrategy().decider();
        assertEquals(SupervisorStrategy.resume(), decider.apply(new IllegalStateException()));
        assertEquals(SupervisorStrategy.stop(), decider.apply(new AssertionError()));
        assertTrue(decider.isDefinedAt(new Throwable()));
    }

    private static ActorRef supervisor() {
        return TestEngine.getInstance().getEngineActorSystem().getSessionSupervisor();
    }

    private static boolean isSessionEnd(TestStepStatus status) {
        return TestCaseProcessorActor.TEST_SESSION_END_STEP_ID.equals(status.getStepId())
                || TestCaseProcessorActor.TEST_SESSION_END_EXTERNAL_STEP_ID.equals(status.getStepId());
    }

    /**
     * A session that is registered in the engine but has no actor to execute it.
     */
    private ConfiguredSession orphan() {
        String sessionId = SessionManager.getInstance().newSession("res-waiting", null);
        var client = new TestCapturingClient();
        TestbedServiceCallbackHandler.getInstance().registerForTest(sessionId, client);
        return new ConfiguredSession(sessionId, client);
    }

    private record ConfiguredSession(String sessionId, TestCapturingClient client) {}

    private ConfiguredSession configure(String testCaseId) throws Exception {
        return configure(testCaseId, new TestCapturingClient());
    }

    private ConfiguredSession configure(String testCaseId, TestCapturingClient client) throws Exception {
        String sessionId = TestbedService.initiate(testCaseId, null);
        TestbedServiceCallbackHandler.getInstance().registerForTest(sessionId, client);
        TestbedService.configure(sessionId, TdlTestHelper.configurationsWithLocale(null), List.of());
        client.configComplete().get(5, TimeUnit.SECONDS);
        return new ConfiguredSession(sessionId, client);
    }

    private void assertEnded(ConfiguredSession session, TestResultType expectedResult) throws Exception {
        var status = session.client().sessionResult().get(10, TimeUnit.SECONDS);
        assertEquals(expectedResult, status.getReport().getResult());
        waitUntil(() -> SessionManager.getInstance().notExists(session.sessionId()));
    }

    @SuppressWarnings("unchecked")
    private void addMessagingContext(String sessionId, String name, MessagingContext messagingContext) throws Exception {
        Field field = TestCaseContext.class.getDeclaredField("messagingContexts");
        field.setAccessible(true);
        ((Map<String, MessagingContext>) field.get(SessionManager.getInstance().getContext(sessionId))).put(name, messagingContext);
    }

    private static void waitUntil(BooleanSupplier condition) {
        long deadline = System.currentTimeMillis() + 10000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                fail("The expected condition was not met in time");
            }
            sleep(50);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
