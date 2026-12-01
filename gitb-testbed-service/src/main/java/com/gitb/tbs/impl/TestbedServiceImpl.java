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

package com.gitb.tbs.impl;

import com.gitb.PropertyConstants;
import com.gitb.core.Actor;
import com.gitb.core.ErrorCode;
import com.gitb.engine.CallbackAuthorizer;
import com.gitb.engine.TestCaseManager;
import com.gitb.engine.TestEngineConfiguration;
import com.gitb.engine.utils.SessionLog;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.tbs.*;
import com.gitb.tbs.Error;
import com.gitb.tbs.Void;
import com.gitb.tpl.TestCase;
import com.gitb.utils.ErrorUtils;
import com.gitb.utils.RemoteResourceBudget;
import jakarta.annotation.Resource;
import jakarta.xml.ws.WebServiceContext;
import jakarta.xml.ws.soap.Addressing;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Created by senan on 9/4/14.
 */
@Component
@Addressing(required = true)
public class TestbedServiceImpl implements TestbedService {

    private static final Logger logger = LoggerFactory.getLogger(TestbedServiceImpl.class);

    @Resource
    private WebServiceContext wsc;

    @Override
    public GetTestCaseDefinitionResponse getTestCaseDefinition(GetTestCaseDefinitionRequest parameters) throws Error {
        try {
            // The preparation of the presentation (that evaluates expressions) has its own limits on the remote resources it can load.
            TestCase testCase = RemoteResourceBudget.create().call(() -> {
                if (parameters.getTcInstanceId() != null) {
                    return TestCaseManager.getTestCasePresentationBySessionId(parameters.getTcInstanceId(), parameters.getConfigs());
                } else {
                    return TestCaseManager.getTestCasePresentationByTestCaseId(parameters.getTcId(), parameters.getConfigs());
                }
            });
            //Construct Response
            GetTestCaseDefinitionResponse response = new GetTestCaseDefinitionResponse();
            response.setTestcase(testCase);
            return response;
        } catch (GITBEngineInternalError e) {
            logger.error("An error occurred", e);
            throw new Error(e.getMessage(), e.getErrorInfo());
        } catch (Exception e) {
            logger.error("An error occurred", e);
            Throwable root = e;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String message = "Unexpected error while loading the test case definition: %s".formatted(StringUtils.defaultIfBlank(root.getMessage(), root.getClass().getSimpleName()));
            throw new Error(message, ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR, message), e);
        }
    }

    @Override
    public GetActorDefinitionResponse getActorDefinition(GetActorDefinitionRequest parameters) {
        /*
         * The getActorDefinition operation is deprecated for use in test sessions. However, as it is never
         * called for test sessions we are taking advantage of it to use as a general-purpose maintenance
         * channel without needing to add a separate operation that would modify the published API. The
         * "actorId" parameter is repurposed as a call type, and the result is returned as the actor's
         * description (as a plain string or a JSON string depending on the call type).
         */
        String result;
        if ("callbacks".equals(parameters.getActorId())) {
            result = TestEngineConfiguration.ROOT_CALLBACK_URL;
        } else if ("dead-sessions".equals(parameters.getActorId())) {
            // Given the "|"-delimited active session IDs known to gitb-ui (in tcId), return the ones unknown to this engine.
            result = com.gitb.engine.TestbedService.deadSessions(parameters.getTcId());
        } else {
            result = com.gitb.engine.TestbedService.healthCheck((msg) -> {
                TestbedServiceCallbackHandler.getInstance()
                        .createClient(wsc)
                        .updateStatus(msg);
            });
        }
        // Prepare result
        GetActorDefinitionResponse response = new GetActorDefinitionResponse();
        response.setActor(new Actor());
        response.getActor().setDesc(result);
        return response;
    }

    @Override
    public InitiateResponse initiate(InitiateRequest parameters) throws Error {
        String sessionId = null;
        try {
            //Call the real TestbedService
            sessionId = com.gitb.engine.TestbedService.initiate(parameters.getTcId(), parameters.getTcInstanceId());
            //Save the WSAddressing properties so we can use callbacks
            TestbedServiceCallbackHandler.getInstance().createClient(sessionId, wsc);
            //Construct Response
            InitiateResponse response = new InitiateResponse();
            response.setTcInstanceId(sessionId);
            return response;
        } catch (GITBEngineInternalError e) {
            if (StringUtils.isBlank(sessionId)) {
                logger.error("An error occurred", e);
            } else {
                SessionLog.error(logger, sessionId, e, "log.messaging.error");
            }
            throw new Error(e.getMessage(), e.getErrorInfo());
        } catch (Exception e) {
            if (StringUtils.isBlank(sessionId)) {
                logger.error("An error occurred", e);
            } else {
                SessionLog.error(logger, sessionId, e, "log.messaging.error");
            }
            throw new Error("An error occurred.", ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR), e);
        }
    }

    private void handleSettingsUpdate(ConfigureRequest parameters) {
        if (parameters.getConfigs().isEmpty()) {
            logger.warn("Setting update received with no payload.");
        } else {
            CallbackAuthorizer.getInstance().updateSettings(parameters.getConfigs().getFirst());
            logger.info("Updated settings.");
        }
    }

    @Override
    public Void configure(ConfigureRequest parameters) throws Error {
        String sessionId = null;
        try {
            sessionId = parameters.getTcInstanceId();
            if (PropertyConstants.ACTOR_CONFIG_SETTINGS.equals(sessionId)) {
                handleSettingsUpdate(parameters);
            } else {
                // Call the real TestbedService
                logger.debug("Received configure request for session [{}]", sessionId);
                com.gitb.engine.TestbedService.configure(sessionId, parameters.getConfigs(), parameters.getInputs());
            }
            return new Void();
        } catch (GITBEngineInternalError e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error(e.getMessage(), e.getErrorInfo());
        } catch (Exception e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error("An error occurred.", ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR), e);
        }
    }

    @Override
    public Void provideInput(ProvideInputRequest parameters) throws Error {
        String sessionId = null;
        try {
            sessionId = parameters.getTcInstanceId();
            String interactionStepId = parameters.getStepId();
            List<UserInput> userInputs= parameters.getInput();
            //Call the real TestbedService
            com.gitb.engine.TestbedService.provideInput(sessionId, interactionStepId, userInputs, parameters.isAdmin());
            return new Void();
        } catch (GITBEngineInternalError e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error(e.getMessage(), e.getErrorInfo());
        } catch (Exception e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error("An error occurred.", ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR), e);
        }
    }

    @Override
    public Void initiatePreliminary(BasicCommand parameters) throws Error {
        String sessionId = null;
        try {
            sessionId = parameters.getTcInstanceId();
            //Call the real TestbedService
            com.gitb.engine.TestbedService.initiatePreliminary(sessionId, this::requesterClient);
            return new Void();
        } catch (GITBEngineInternalError e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error(e.getMessage(), e.getErrorInfo());
        } catch (Exception e) {
            SessionLog.error(logger, sessionId, e, "log.messaging.error");
            throw new Error("An error occurred.", ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR), e);
        }
    }


    @Override
    public Void start(BasicCommand parameters) {
        String sessionId = parameters.getTcInstanceId();
        //Call the real TestbedService
        com.gitb.engine.TestbedService.start(sessionId, this::requesterClient);
        //Construct Response
        return new Void();
    }

    @Override
    public Void stop(BasicCommand parameters) {
        // The received string may be a request to terminate multiple sessions.
        String[] signalledSessionIds = StringUtils.split(parameters.getTcInstanceId(), '|');
        if (signalledSessionIds.length > 0) {
            boolean isClosedConnectionSignal = "CONNECTION_CLOSED".equals(signalledSessionIds[0]);
            int startIndex = 0;
            if (isClosedConnectionSignal) {
                startIndex = 1;
            }
            for (int i = startIndex; i < signalledSessionIds.length; i++) {
                com.gitb.engine.TestbedService.stop(signalledSessionIds[i], isClosedConnectionSignal, this::requesterClient);
            }
        }
        return new Void();
    }

    /**
     * The client making the current request. It is not registered for any session.
     */
    private TestbedClient requesterClient() {
        return TestbedServiceCallbackHandler.getInstance().createClient(wsc);
    }

    @Override
    public Void restart(BasicCommand parameters) {
        String sessionId = parameters.getTcInstanceId();
        //Call the real TestbedService
        com.gitb.engine.TestbedService.restart(sessionId);
        //Construct Response
        return new Void();
    }
}
