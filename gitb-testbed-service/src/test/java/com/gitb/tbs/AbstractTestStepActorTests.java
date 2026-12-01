package com.gitb.tbs;

import com.gitb.engine.actors.processors.AbstractTestStepActor;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests for common test step functionality.
 */
class AbstractTestStepActorTests {

    @Test
    void exceptionNamesAreSanitised() {
        assertEquals("IllegalState", sanitise("java.lang.IllegalStateException"));
        assertEquals("SOAPFault: A problem.", sanitise("jakarta.xml.ws.soap.SOAPFaultException: A problem."));
        assertEquals("Soap", sanitise("org.apache.cxf.binding.soap.SoapFault"));
        assertEquals("RemoteService", sanitise("com.gitb.remote.RemoteServiceException"));
        assertEquals("StackOverflow", sanitise("StackOverflowError"));
        assertEquals("A message about example.org and Something else.", sanitise("A message about example.org and Something else."));
    }

    @Test
    void sanitizationOfLongMessagesIsFast() {
        // Messages are provided by test services, and the session log appender processes them while holding a lock.
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (var token : List.of("a", "A", "a.", "aA", "a1_", "A.a")) {
                var message = token.repeat(100000);
                assertEquals(message, sanitise(message));
            }
        });
    }

    private static String sanitise(String message) {
        return message.replaceAll(AbstractTestStepActor.EXCEPTION_SANITIZATION_EXPRESSION, "$1");
    }

}
