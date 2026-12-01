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

package com.gitb.remote;

import com.gitb.PropertyConstants;
import com.gitb.core.ErrorCode;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.utils.ErrorUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.cxf.BusFactory;
import org.apache.cxf.endpoint.Client;
import org.apache.cxf.frontend.ClientProxy;
import org.apache.cxf.transport.http.HTTPConduit;
import org.apache.cxf.transports.http.configuration.HTTPClientPolicy;
import org.apache.cxf.wsdl.WSDLManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.*;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.function.Function;
import java.util.function.Supplier;

public abstract class RemoteServiceClient {

    private static final Logger LOG = LoggerFactory.getLogger(RemoteServiceClient.class);

    private final Properties callProperties;
    protected URL serviceURL;
    protected final String testSessionId;
    protected final Supplier<ClientConfiguration> clientConfigurationProvider;
    protected final boolean useAddressing;

    protected RemoteServiceClient(URL serviceURL, Properties callProperties, String sessionId, String testCaseIdentifier, Supplier<ClientConfiguration> clientConfigurationProvider, boolean useAddressing) {
        this.serviceURL = serviceURL;
        this.testSessionId = sessionId;
        this.clientConfigurationProvider = clientConfigurationProvider;
        this.callProperties = Objects.requireNonNullElseGet(callProperties, Properties::new);
        if (sessionId != null) {
            this.callProperties.put(PropertyConstants.TEST_SESSION_ID, sessionId);
        }
        if (testCaseIdentifier != null) {
            this.callProperties.put(PropertyConstants.TEST_CASE_ID, testCaseIdentifier);
        }
        this.useAddressing = useAddressing;
    }

    protected RemoteServiceClient(URL serviceURL, Properties callProperties, String sessionId, String testCaseIdentifier, Supplier<ClientConfiguration> clientConfigurationProvider) {
        this(serviceURL, callProperties, sessionId, testCaseIdentifier, clientConfigurationProvider, true);
    }

    protected RemoteServiceClient(URL serviceURL, Properties callProperties, String sessionId, String testCaseIdentifier, ClientConfiguration clientConfiguration) {
        this(serviceURL, callProperties, sessionId, testCaseIdentifier, () -> clientConfiguration);
    }

    protected abstract String getServiceLocation();

    protected URL getServiceURL() {
        if (serviceURL == null) {
            var serviceLocation = getServiceLocation();
            if (serviceLocation == null) {
                throw new IllegalStateException("Remote service module found but with no provided URL or module definition");
            } else {
                try {
                    serviceURL = new URI(serviceLocation).toURL();
                } catch (MalformedURLException e) {
                    throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR, "Remote test module with an malformed URL ["+serviceLocation+"]"), e);
                } catch (URISyntaxException e) {
                    throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR, "Remote test module with an invalid URI syntax ["+serviceLocation+"]"), e);
                }
            }
        }
        return serviceURL;
    }

    protected <Y, X> Y call(Supplier<X> clientSupplier, Function<X, Y> actionSupplier) {
        return call(clientSupplier, actionSupplier, null);
    }

    protected <Y, X> Y call(Supplier<X> clientSupplier, Function<X, Y> actionSupplier, Map<String, String> extraCallProperties) {
        Client client = null;
        try {
            var propertiesToUse = new Properties();
            propertiesToUse.putAll(getCallProperties());
            if (extraCallProperties != null) {
                propertiesToUse.putAll(extraCallProperties);
            }
            // Set before creating the client, as this retrieves the WSDL (which may require authentication).
            RemoteCallContext.setCallProperties(propertiesToUse);
            X port = clientSupplier.get();
            client = ClientProxy.getClient(port);
            return actionSupplier.apply(port);
        } catch (Exception e) {
            if (isTimeoutException(e)) {
                throw new HandlerTimeoutException(e);
            } else {
                throw new RuntimeException(e);
            }
        } finally {
            cleanUpSilent(client);
        }
    }

    private void cleanUpSilent(Client client) {
        try { if (client != null) client.destroy(); } catch (Exception e) { /* Ignore */  }
        try { RemoteCallContext.clearCallProperties(); } catch (Exception e) { /* Ignore */  }
    }

    private boolean isTimeoutException(Throwable cause) {
        if (cause instanceof HttpTimeoutException) {
            return true;
        } else if (cause != null) {
            return isTimeoutException(cause.getCause());
        } else {
            return false;
        }
    }

    protected Properties getCallProperties() {
        return callProperties;
    }

    protected Map<String, String> stepIdMap(String stepId) {
        if (stepId != null) {
            return Map.of(PropertyConstants.TEST_STEP_ID, stepId);
        }
        return null;
    }

    protected void prepareClient(Client client, boolean configureTimeouts) {
        if (client.getConduit() instanceof HTTPConduit httpConduit) {
            var clientPolicy = new HTTPClientPolicy();
            clientPolicy.setConnectionTimeout(30000L);
            long receiveTimeout = 0L;
            if (configureTimeouts && clientConfigurationProvider != null) {
                var clientConfiguration = clientConfigurationProvider.get();
                if (clientConfiguration.timeout() != null) {
                    long specificTimeout = clientConfiguration.timeout();
                    if (specificTimeout > 0L) {
                        receiveTimeout = specificTimeout;
                    }
                }
            }
            clientPolicy.setReceiveTimeout(receiveTimeout);
            httpConduit.setClient(clientPolicy);
        }
    }

    protected void prepareRemoteServiceLookup(Properties stepProperties) {
        if (stepProperties != null && !StringUtils.isBlank(stepProperties.getProperty(PropertyConstants.AUTH_BASIC_USERNAME))) {
            /*
            The configuration specifies that we have basic authentication. To allow this to go through even if
            the WSDL is protected we use a thread-safe (via ThreadLocal) authenticator. This is because the
            new MessagingServiceClient(getServiceURL()) call results in a call to the WSDL (that needs authentication).
             */
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    Properties callProperties = RemoteCallContext.getCallProperties();
                    if (callProperties == null) {
                        return null;
                    }
                    String username = callProperties.getProperty(PropertyConstants.AUTH_BASIC_USERNAME);
                    String password = callProperties.getProperty(PropertyConstants.AUTH_BASIC_PASSWORD);
                    if (username == null || password == null) {
                        return null;
                    }
                    return new PasswordAuthentication(
                            username,
                            password.toCharArray());
                }
            });
            verifyWsdlAccess(stepProperties);
        }
    }

    /**
     * Check, before CXF does so, that the WSDL can be retrieved with the configured basic authentication credentials.
     * <p>
     * When CXF fails to read a WSDL it also searches for its address in the classpath, which results in a request per
     * classpath entry, each repeated by the authenticator for as long as its credentials are rejected. With wrong
     * credentials this amounts to thousands of requests, exhausting the test engine's ports (also affecting other test
     * sessions). This check makes a single request and fails immediately. It is skipped if CXF has already cached the
     * WSDL, as in this case it will not be retrieved.
     */
    private void verifyWsdlAccess(Properties stepProperties) {
        URL wsdlUrl = getServiceURL();
        if (("http".equalsIgnoreCase(wsdlUrl.getProtocol()) || "https".equalsIgnoreCase(wsdlUrl.getProtocol())) && !isWsdlCached(wsdlUrl)) {
            String credentials = stepProperties.getProperty(PropertyConstants.AUTH_BASIC_USERNAME) + ":" + stepProperties.getProperty(PropertyConstants.AUTH_BASIC_PASSWORD, "");
            int status;
            try (HttpClient client = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(30))
                    .build()) {
                var request = HttpRequest.newBuilder(wsdlUrl.toURI())
                        .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)))
                        .GET()
                        .build();
                status = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            } catch (IOException | URISyntaxException | IllegalArgumentException e) {
                LOG.warn("Unable to retrieve the WSDL at [{}]", wsdlUrl, e);
                throw new RemoteServiceException("Unable to retrieve the WSDL of the test service" + (e.getMessage() == null ? "" : ": " + e.getMessage()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while retrieving the WSDL of the test service", e);
            }
            if (status < 200 || status >= 300) {
                LOG.warn("Retrieval of the WSDL at [{}] returned status code [{}]", wsdlUrl, status);
                throw new RemoteServiceException("Unable to retrieve the WSDL of the test service using the configured basic authentication credentials (HTTP status " + status + ")");
            }
        }
    }

    private boolean isWsdlCached(URL wsdlUrl) {
        var definitions = BusFactory.getThreadDefaultBus().getExtension(WSDLManager.class).getDefinitions();
        // CXF synchronizes on this map, and records WSDLs using their address.
        synchronized (definitions) {
            return definitions.containsKey(wsdlUrl.toString());
        }
    }

    protected void prepareClient(Client client) {
        prepareClient(client, true);
    }

}
