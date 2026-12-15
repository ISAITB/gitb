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

package com.gitb.engine.testcase;

import com.gitb.PropertyConstants;
import com.gitb.core.*;
import com.gitb.core.LogLevel;
import com.gitb.engine.*;
import com.gitb.engine.expr.StaticExpressionHandler;
import com.gitb.engine.expr.resolvers.VariableResolver;
import com.gitb.engine.messaging.MessagingContext;
import com.gitb.engine.messaging.handlers.layer.AbstractMessagingHandler;
import com.gitb.engine.processing.ProcessingContext;
import com.gitb.engine.utils.EngineTexts;
import com.gitb.engine.utils.HandlerUtils;
import com.gitb.engine.utils.SessionLog;
import com.gitb.engine.utils.ScriptletCache;
import com.gitb.engine.utils.ScriptletInfo;
import com.gitb.engine.utils.TestCaseUtils;
import com.gitb.exceptions.GITBEngineInternalError;
import com.gitb.messaging.IMessagingHandler;
import com.gitb.ms.InitiateResponse;
import com.gitb.remote.ClientConfiguration;
import com.gitb.remote.messaging.RemoteMessagingModuleClient;
import com.gitb.remote.messaging.RemoteMessagingModuleRestClient;
import com.gitb.tbs.SUTConfiguration;
import com.gitb.tdl.*;
import com.gitb.tr.TestResultType;
import com.gitb.types.DataType;
import com.gitb.types.DataTypeFactory;
import com.gitb.types.MapType;
import com.gitb.utils.ActorUtils;
import com.gitb.utils.DataTypeUtils;
import com.gitb.utils.ErrorUtils;
import com.gitb.utils.map.Tuple;
import org.apache.commons.codec.binary.Base64;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.commons.lang3.StringUtils;
import java.util.function.Supplier;

import static com.gitb.CoreConfiguration.TEST_ENGINE_VERSION;
import static com.gitb.PropertyConstants.*;

/**
 * Created by serbay on 9/3/14.
 * <p>
 * Class that encapsulates all the necessary information for a test case execution session
 */
public class TestCaseContext {

	private static final Logger logger = LoggerFactory.getLogger(TestCaseContext.class);

    /**
     * Test case to be executed
     */
    private final TestCase testCase;

    /**
     * Test session id given to the testbed service client to control the execution
     */
    private final String sessionId;
	/**
	 * Test case identifier as stated in its TDL definition
	 */
	private final String testCaseIdentifier;

	/**
     * Test case scope where all the variables, artifacts are stored and accessed.
     */
    private TestCaseScope scope;

    /**
     * Configurations of SUTs which are provided by the users. Map key is set to (actorId, endpointName) tuples.
     * Note that in the case of an actor having just one endpoint, an empty endpoint value is possible. In this
     * case, the key part will be in the (actorId, null) form.
     */
    private final Map<Tuple<String>, ActorConfiguration> sutConfigurations;

    /**
     * MessagingContext for each handler used in the TestCase
     */
    private final Map<String, MessagingContext> messagingContexts;

	/**
	 * ProcessingContext for the processing transactions (for each transaction)
	 */
	private final Map<String, ProcessingContext> processingContexts;

    /**
     * Roles defined in the TestCase
     */
    private final Map<String, TestRole> actorRoles;
	private final Optional<TestRole> sutActor;
	private final Optional<TestRole> nonSutActor;
	private final boolean hasMultipleNonSutActors;
	private boolean hasMultipleNonSutActorsLogged = false;

    /**
     * Corresponding simulated actor configurations for each SUT (key: actor name & actor endpoint of SUT)
     * Map key is set to (actorId, endpointName) tuples whereas value is set to simulated actor configurations
     * for the (actorId, endpointName) tuple. Note that in the case of an actor having just one endpoint,
     * the key part will be in the (actorId, null) form.
     */
    private final Map<Tuple<String>, List<ActorConfiguration>> sutHandlerConfigurations;

    private final ScriptletCache scriptletCache = new ScriptletCache();
    private final TranslationRegistry translations = new TranslationRegistry(this);
    /**
     * The locale (language) of the session, or null if none was provided.
     */
    private volatile String locale;
    /**
     * Whether the test case's test suite declares suite-level translation bundles: false means that the test suite's
     * definition needs not be looked up, null that this is not known (and it needs to be looked up).
     */
    private volatile Boolean suiteTranslations;
	private final VariableResolver variableResolver;

    /**
     * Current state of the test case execution
     */
    private TestCaseStateEnum currentState;

	private StaticExpressionHandler staticExpressionHandler;

	/**
	 * Test session state enumeration
	 */
    public enum TestCaseStateEnum {
		/**
		 * Just initialized, waiting for configuration
		 */
        IDLE,
		/**
		 * Configured, waiting for preliminary initiation
		 */
        CONFIGURATION,
		/**
		 * Preliminary requirements are sent to SUTs, waiting for inputs
		 */
        PRELIMINARY,
		/**
		 * Preliminary phase completed, waiting for execution
		 */
        READY,
		/**
		 * Execution is in progress
		 */
        EXECUTION,
		/**
		 * Output calculation is in progress
		 */
		OUTPUT,
		/**
		 * Execution is completed or stopped by user or exit with some error
		 */
        STOPPED,
		/**
		 * Execution is in the process of stopping
		 */
		STOPPING
    }

	private final Map<String, ResourceInfo> resourceCache = new ConcurrentHashMap<>();
    private final Map<String, TestServiceInformation> registeredTestServices = new ConcurrentHashMap<>();
	private boolean resourceCacheLoaded = false;

	private com.gitb.core.LogLevel logLevelToSignal = LogLevel.INFO;
	private boolean logLevelIsExpression = false;
	private boolean reportedInvalidLogLevel = false;
	private TestResultType forcedFinalResult = null;
	private Path dataFolder;
    private boolean requiresPersistentReports = false;
	private final Set<String> registeredCallbackApiKeys = new HashSet<>();
	private final Set<String> callersWarnedForMissingApiKey = ConcurrentHashMap.newKeySet();
	/**
	 * The API key of the SUT system under test, as set on the SYSTEM map configuration. Used to correlate
	 * incoming asynchronous calls (e.g. HTTP/SOAP callbacks) to this test session.
	 */
	private String systemApiKey;

    public TestCaseContext(TestCase testCase, String testCaseIdentifier, String sessionId) {
        this.currentState = TestCaseStateEnum.IDLE;
        this.testCase = testCase;
		this.testCaseIdentifier = testCaseIdentifier;
        this.sessionId = sessionId;
        this.sutConfigurations = new ConcurrentHashMap<>();
        this.sutHandlerConfigurations = new ConcurrentHashMap<>();
        this.messagingContexts = new ConcurrentHashMap<>();
		this.processingContexts = new ConcurrentHashMap<>();
        this.scope = new TestCaseScope(this, testCase.getImports(), testCase.getNamespaces());
		this.variableResolver = new VariableResolver(scope);
		if (testCase.getSteps() != null) {
			this.logLevelIsExpression = VariableResolver.isVariableReference(testCase.getSteps().getLogLevel());
			if (!this.logLevelIsExpression) {
				this.logLevelToSignal = com.gitb.core.LogLevel.fromValue(testCase.getSteps().getLogLevel());
			}
		}
		/*
		 * Initialise storage folder. This is always created as it is used also for session files beyond the storage of
		 * large values (managed via TestEngineConfiguration.TEMP_STORAGE_ENABLED).
		 */
		try {
			dataFolder = Path.of(TestEngineConfiguration.TEMP_STORAGE_LOCATION, sessionId);
			Files.createDirectories(dataFolder);
		} catch (IOException e) {
			throw new IllegalStateException("Unable to create session data storage folder", e);
		}
        addStepStatus();
        processVariables();

		// Parse actor role information.
        actorRoles = new HashMap<>();
		TestRole detectedSut = null;
		TestRole detectedNonSut = null;
		int nonSutActors = 0;
        for (TestRole role : this.testCase.getActors().getActor()) {
			actorRoles.put(role.getId(), role);
			if (role.getRole() == TestRoleEnumeration.SUT) {
				detectedSut = role;
			} else if (role.getRole() == TestRoleEnumeration.SIMULATED) {
				if (detectedNonSut == null) {
					detectedNonSut = role;
				}
				nonSutActors += 1;
			}
		}
		sutActor = Optional.ofNullable(detectedSut);
		if (detectedNonSut == null) {
			nonSutActor = sutActor;
		} else {
			nonSutActor = Optional.of(detectedNonSut);
		}
		hasMultipleNonSutActors = nonSutActors > 1;
	}

    public boolean isRequiresPersistentReports() {
        return requiresPersistentReports;
    }

	/**
	 * Get the folder to use for throwaway temporary files (as opposed to the session data that needs to be preserved).
	 * Files created here should be deleted as soon as they are no longer needed, with the folder itself being deleted
	 * when the session completes.
	 *
	 * @return The (existing) folder path.
	 */
	public Path getTempFolder() {
		var tempFolder = dataFolder.resolve("tmp");
		try {
			Files.createDirectories(tempFolder);
		} catch (IOException e) {
			throw new IllegalStateException("Unable to create session temporary folder", e);
		}
		return tempFolder;
	}

    public Path getDataFolder() {
		return dataFolder;
	}

	public ScriptletCache getScriptletCache() {
    	return this.scriptletCache;
	}

	public TranslationRegistry getTranslations() {
		return translations;
	}

	/**
	 * @return The locale (language) of the session, or null if none was provided.
	 */
	public String getLocale() {
		return locale;
	}

	/**
	 * Set the locale (language) of the session. This must be done before the session is configured.
	 *
	 * @param locale The locale (null or blank if there is none).
	 */
	public void setLocale(String locale) {
		this.locale = StringUtils.trimToNull(locale);
	}

	/**
	 * @return Whether the test case's test suite declares suite-level translation bundles (null if this is not known).
	 */
	public Boolean getSuiteTranslations() {
		return suiteTranslations;
	}

	/**
	 * Set whether the test case's test suite declares suite-level translation bundles. This must be done before the
	 * session is configured.
	 *
	 * @param suiteTranslations The flag (null if this is not known).
	 */
	public void setSuiteTranslations(Boolean suiteTranslations) {
		this.suiteTranslations = suiteTranslations;
	}

	public Optional<ResourceInfo> getCachedResource(String uri, Supplier<Map<String, ResourceInfo>> cacheLoader) {
		if (uri != null) {
			if (!resourceCacheLoaded) {
				Map<String, ResourceInfo> resources = cacheLoader.get();
				if (resources != null) {
                    resourceCache.putAll(resources);
				}
				resourceCacheLoaded = true;
			}
			return Optional.ofNullable(resourceCache.get(uri));
		} else {
			return Optional.empty();
		}
	}

	private void addStepStatus() {
		var successMap = new StepStatusMapType();
		var statusMap = new StepStatusMapType();
        var reportMap = new StepStatusMapType();
		scope.createVariable(STEP_SUCCESS_MAP).setValue(successMap);
		scope.createVariable(STEP_STATUS_MAP).setValue(statusMap);
        scope.createVariable(STEP_REPORT_MAP).setValue(reportMap);
		TestCaseUtils.initialiseStepStatusMaps(successMap, statusMap, reportMap, testCase.getSteps(), scope);
	}

	private void processVariables() {
        //process variables to create test case scope symbols
        if (this.testCase.getVariables() != null) {
            for (Variable variable : this.testCase.getVariables().getVar()) {
                DataType value;
                try {
                    value = DataTypeFactory.getInstance().create(variable);
                } catch (Exception e) {
                    value = DataTypeFactory.getInstance().create(variable.getType());
                }
                this.scope.createVariable(variable.getName()).setValue(value);

            }
        }
    }

    /**
     * Configure simulated actors for the given SUT configurations
     * @param configurations SUT configurations
     * @return Simulated actor configurations for each (actorId, endpointName) tuple
     */
    public List<SUTConfiguration> configure(List<ActorConfiguration> configurations, ActorConfiguration domainConfiguration, ActorConfiguration organisationConfiguration, ActorConfiguration systemConfiguration, List<ActorConfiguration> testServiceConfigurations) {
		addSpecialConfiguration(DOMAIN_MAP, domainConfiguration);
		addSpecialConfiguration(ORGANISATION_MAP, organisationConfiguration);
		addSpecialConfiguration(SYSTEM_MAP, systemConfiguration);
        addRegisteredTestServices(testServiceConfigurations);
		addSessionMetadata();
		translations.registerForTestCase(scope);
		for (ActorConfiguration actorConfiguration : configurations) {
		    Tuple<String> actorIdEndpointTupleKey = new Tuple<>(new String[] {actorConfiguration.getActor(), actorConfiguration.getEndpoint()});
		    sutConfigurations.put(actorIdEndpointTupleKey, actorConfiguration);
		    sutHandlerConfigurations.put(actorIdEndpointTupleKey, new CopyOnWriteArrayList<>());
	    }
        // Traverse test case stes to determine information for the test execution
        var transactionInfoVisitor = new TransactionInfoVisitor();
        var persistentReportVisitor = new PersistentReportVisitor();
		var expressionHandlerStack = new LinkedList<StaticExpressionHandler>();
		expressionHandlerStack.addLast(new StaticExpressionHandler(scope));
        traverseSteps(testCase.getSteps(), new StepTraversalState(null, this, new LinkedList<>(), expressionHandlerStack, testCase), List.of(transactionInfoVisitor, persistentReportVisitor));
        requiresPersistentReports = persistentReportVisitor.isPersistentReportsNeeded();
        List<SUTConfiguration> sutConfigurations = configureDynamicActorProperties(testCase, configurations, transactionInfoVisitor.getTransactions());
		var actorConfigurationMap = bindActorConfigurationsToScope();
		addSpecialConfiguration(ACTOR_MAP, actorConfigurationMap);
        return sutConfigurations;
    }

	protected List<SUTConfiguration> configureDynamicActorProperties(TestCase testCase, List<ActorConfiguration> configurations, List<TransactionInfo> testCaseTransactions) {
		List<SUTConfiguration> sutConfigurations = configureSimulatedActorsForSUTs(configurations, testCaseTransactions);
		// Set the configuration parameters given in the test case definition if they are not set already
		for (TestRole role : testCase.getActors().getActor()) {
			for(Endpoint endpoint : role.getEndpoint()) {
				for(Parameter parameter : endpoint.getConfig()) {
					setSUTConfigurationParameter(sutConfigurations, role.getId(), endpoint.getName(), parameter);
				}
			}
		}
		return sutConfigurations;
	}

	private void addSessionMetadata() {
		DataTypeFactory factory = DataTypeFactory.getInstance();
		TestCaseScope.ScopedVariable variable = scope.createVariable(SESSION_MAP);
		var map = (MapType) factory.create(DataType.MAP_DATA_TYPE);
		var sessionId = factory.create(DataType.STRING_DATA_TYPE);
		sessionId.setValue(getSessionId());
		map.addItem(SESSION_MAP_TEST_SESSION_ID, sessionId);
		var testCaseId = factory.create(DataType.STRING_DATA_TYPE);
		testCaseId.setValue(getTestCaseIdentifier());
		map.addItem(SESSION_MAP_TEST_CASE_ID, testCaseId);
		var testEngineVersion = factory.create(DataType.STRING_DATA_TYPE);
		testEngineVersion.setValue(TEST_ENGINE_VERSION);
		map.addItem(SESSION_MAP_TEST_ENGINE_VERSION, testEngineVersion);
		var localeValue = factory.create(DataType.STRING_DATA_TYPE);
		localeValue.setValue(StringUtils.defaultString(getLocale()));
		map.addItem(SESSION_MAP_LOCALE, localeValue);
		variable.setValue(map);
	}

	public void addInputs(List<AnyContent> inputs) {
		if (inputs != null) {
			for (var input: inputs) {
				if (input != null) {
					if (input.getName() == null) {
						logger.warn("Session [{}] received input with no name", getSessionId());
					} else if (input.getName().equals(DOMAIN_MAP) || input.getName().equals(ORGANISATION_MAP) || input.getName().equals(SYSTEM_MAP) || input.getName().equals(SESSION_MAP) || input.getName().equals(ACTOR_MAP)) {
						logger.warn("Session [{}] received input with reserved name [{}]", getSessionId(), input.getName());
					} else {
						// Add the input to the scope. Note that this may override existing (a) actor configs, (b) imports, or (c) variables
						var variable = getScope().getVariable(input.getName());
						if (variable.isDefined()) {
							input.setType(variable.getValue().getType()); // Make sure we don't change the declared variable type.
						} else {
							variable = getScope().createVariable(input.getName());
						}
						variable.setValue(DataTypeUtils.convertAnyContentToDataType(input));
					}
				}
			}
		}
	}

    private void addRegisteredTestServices(List<ActorConfiguration> servicesConfiguration) {
        if (servicesConfiguration != null) {
            for (ActorConfiguration serviceConfiguration : servicesConfiguration) {
                String testKey = serviceConfiguration.getActor();
                if (testKey != null && !serviceConfiguration.getConfig().isEmpty()) {
                    Properties authenticationProperties = new Properties();
                    serviceConfiguration.getConfig().stream().filter(c -> c.getName() != null && c.getValue() != null && !PropertyConstants.TEST_SERVICE_API_TYPE.equals(c.getName())).forEach(config -> authenticationProperties.setProperty(config.getName(), config.getValue()));
					HandlerApiType apiType = serviceConfiguration.getConfig().stream()
							.filter(c -> PropertyConstants.TEST_SERVICE_API_TYPE.equals(c.getName()))
							.findAny()
							.map(c -> {
								if (TEST_SERVICE_API_TYPE_REST.equals(c.getValue())) {
									return HandlerApiType.REST;
								} else if (TEST_SERVICE_API_TYPE_SOAP.equals(c.getValue())) {
									return HandlerApiType.SOAP;
								} else {
									throw new IllegalStateException("Unexpected test service API type [%s]".formatted(c.getValue()));
								}
							})
							.orElse(HandlerApiType.SOAP);
					// Record callback handling settings if needed
					if (CallbackAuthorizer.getInstance().areCallbackApiKeysEnabled()) {
						serviceConfiguration.getConfig().stream()
								.filter(c -> PropertyConstants.TEST_SERVICE_API_KEY.equals(c.getName()) && c.getValue() != null)
								.findAny()
								.ifPresent(c -> registeredCallbackApiKeys.add(c.getValue()));
					}
                    registeredTestServices.put(testKey, new TestServiceInformation(authenticationProperties, apiType));
                }
            }
        }
    }

	private void addSpecialConfiguration(String mapVariableName, MapType configurationMap) {
		if (configurationMap != null) {
			TestCaseScope.ScopedVariable variable = scope.createVariable(mapVariableName);
			variable.setValue(configurationMap);
		}
	}

	private void addSpecialConfiguration(String mapVariableName, ActorConfiguration configurationData) {
		if (configurationData != null) {
			DataTypeFactory factory = DataTypeFactory.getInstance();
			MapType map = (MapType) factory.create(DataType.MAP_DATA_TYPE);
			for (Configuration configuration : configurationData.getConfig()) {
				DataType configurationValue;
				if (configuration.getValue() != null && configuration.getValue().startsWith("data:") && configuration.getValue().contains(";base64,")) {
					// Data URL
					String base64 = configuration.getValue().substring(configuration.getValue().indexOf(",")+1);
					configurationValue = factory.create(DataType.BINARY_DATA_TYPE);
					configurationValue.setValue(Base64.decodeBase64(base64));
				} else {
					// String
					configurationValue = factory.create(DataType.STRING_DATA_TYPE);
					configurationValue.setValue(configuration.getValue());
				}
				map.addItem(configuration.getName(), configurationValue);
				if (SYSTEM_MAP.equals(mapVariableName) && SYSTEM_MAP_API_KEY.equals(configuration.getName())) {
					systemApiKey = configuration.getValue();
				}
			}
			addSpecialConfiguration(mapVariableName, map);
		}
	}

	/**
	 * @return The API key of the SUT system under test for this session, or {@code null} if not (yet) configured.
	 */
	public String getSystemApiKey() {
		return systemApiKey;
	}

	private void setSUTConfigurationParameter(List<SUTConfiguration> sutConfigurations, String id, String endpoint, Parameter parameter) {
		for(SUTConfiguration sutConfiguration : sutConfigurations) {
			for(ActorConfiguration actorConfiguration : sutConfiguration.getConfigs()) {
				if(id.equals(actorConfiguration.getActor()) &&
                        ((endpoint != null && actorConfiguration.getEndpoint() != null && endpoint.equals(actorConfiguration.getEndpoint()))
                        || actorConfiguration.getEndpoint() == null)) {

					boolean configurationExists = false;
					for(Configuration configuration : actorConfiguration.getConfig()) {
						if(configuration.getName().equals(parameter.getName())) {
							configurationExists = true;
							break;
						}
					}

					if(!configurationExists) {
						Configuration configuration = new Configuration();
						configuration.setName(parameter.getName());
						configuration.setValue(parameter.getValue());

						actorConfiguration.getConfig().add(configuration);
					}

					break;
				}
			}
		}
	}

	private MapType bindActorConfigurationsToScope() {
		DataTypeFactory factory = DataTypeFactory.getInstance();
		MapType map = null;
		for (ActorConfiguration actorConfiguration : sutConfigurations.values()) {
			TestCaseScope.ScopedVariable variable = scope.createVariable(actorConfiguration.getActor());
			map = (MapType) factory.create(DataType.MAP_DATA_TYPE);
			for (Configuration configuration : actorConfiguration.getConfig()) {
				DataType configurationValue;
				if (configuration.getValue() != null && configuration.getValue().startsWith("data:") && configuration.getValue().contains(";base64,")) {
					// Data URL
					String base64 = configuration.getValue().substring(configuration.getValue().indexOf(",")+1);
					configurationValue = factory.create(DataType.BINARY_DATA_TYPE);
					configurationValue.setValue(Base64.decodeBase64(base64));
				} else {
					// String
					configurationValue = factory.create(DataType.STRING_DATA_TYPE);
					configurationValue.setValue(configuration.getValue());
				}
				map.addItem(configuration.getName(), configurationValue);
			}
			List<ActorConfiguration> actorSUTConfigurations = sutHandlerConfigurations.get(new Tuple<>(new String[] {actorConfiguration.getActor(), actorConfiguration.getEndpoint()}));
			if (actorSUTConfigurations != null) {
				for (ActorConfiguration sutConfiguration : actorSUTConfigurations) {
					if (sutConfiguration != null) {
						MapType sutConfigurationMap = (MapType) factory.create(DataType.MAP_DATA_TYPE);
						for(Configuration configuration : sutConfiguration.getConfig()) {
							DataType configurationValue;
							if (configuration.getValue() != null && configuration.getValue().startsWith("data:") && configuration.getValue().contains(";base64,")) {
								// Data URL
								String base64 = configuration.getValue().substring(configuration.getValue().indexOf(",")+1);
								configurationValue = factory.create(DataType.BINARY_DATA_TYPE);
								configurationValue.setValue(Base64.decodeBase64(base64));
							} else {
								// String
								configurationValue = factory.create(DataType.STRING_DATA_TYPE);
								configurationValue.setValue(configuration.getValue());
							}
							sutConfigurationMap.addItem(configuration.getName(), configurationValue);
						}
						map.addItem(sutConfiguration.getActor(), sutConfigurationMap);
					}
				}
			}
			variable.setValue(map);
		}
		return map;
	}

	private TestRoleEnumeration actorRole(TestRole role) {
		if (role != null && role.getRole() != null) {
			return role.getRole();
		}
		return TestRoleEnumeration.SIMULATED;
	}

	private List<SUTConfiguration> configureSimulatedActorsForSUTs(List<ActorConfiguration> configurations, List<TransactionInfo> testCaseTransactions) {
		Map<String, MessagingContextBuilder> messagingContextBuilders = new HashMap<>();

        // collect all transactions needed to configure the messaging handlers
		for (TransactionInfo transactionInfo : testCaseTransactions) {
			var fromRole = actorRole(actorRoles.get(transactionInfo.fromActorId()));
			var toRole = actorRole(actorRoles.get(transactionInfo.toActorId()));

			if (!messagingContextBuilders.containsKey(transactionInfo.handler())) {
				messagingContextBuilders.put(transactionInfo.handler(), new MessagingContextBuilder(transactionInfo));
			}

			MessagingContextBuilder builder = messagingContextBuilders.get(transactionInfo.handler());

			if (fromRole == TestRoleEnumeration.SUT
				&& toRole == TestRoleEnumeration.SUT) {
				// both of them are SUTs, messaging handler acts as a proxy between them
				builder.addActorConfiguration(transactionInfo.toActorId(), transactionInfo.toEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.fromActorId(), transactionInfo.fromEndpointName()))
					   .addActorConfiguration(transactionInfo.fromActorId(), transactionInfo.fromEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.toActorId(), transactionInfo.toEndpointName()));
			} else if (fromRole == TestRoleEnumeration.SUT && toRole == TestRoleEnumeration.SIMULATED) {
				// just one of them is SUT, messaging handler acts as the simulated actor
				builder.addActorConfiguration(transactionInfo.toActorId(), transactionInfo.toEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.fromActorId(), transactionInfo.fromEndpointName()));
			} else if (fromRole == TestRoleEnumeration.SIMULATED && toRole == TestRoleEnumeration.SUT) {
				// just one of them is SUT, messaging handler acts as the simulated actor
				builder.addActorConfiguration(transactionInfo.fromActorId(), transactionInfo.fromEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.toActorId(), transactionInfo.toEndpointName()));
			} else {
				// both of them are simulated actors
				builder.addActorConfiguration(transactionInfo.toActorId(), transactionInfo.toEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.fromActorId(), transactionInfo.fromEndpointName()))
						.addActorConfiguration(transactionInfo.fromActorId(), transactionInfo.fromEndpointName(), ActorUtils.getActorConfiguration(configurations, transactionInfo.toActorId(), transactionInfo.toEndpointName()));
			}
		}

		List<SUTConfiguration> handlerConfigurations = new ArrayList<>();

		for (MessagingContextBuilder builder : messagingContextBuilders.values()) {
			MessagingContext messagingContext = builder.build(sessionId);
			handlerConfigurations.addAll(messagingContext.getSutHandlerConfigurations());
			messagingContexts.put(builder.getHandler(), messagingContext);
			SessionManager.getInstance().mapMessagingSessionToTestSession(messagingContext.getSessionId(), sessionId);
		}

        List<SUTConfiguration> configurationsBySUTActor = groupGeneratedSUTConfigurationsBySUTActor(handlerConfigurations);

        for (SUTConfiguration sutConfiguration : configurationsBySUTActor) {
            List<ActorConfiguration> actorConfigurations = sutHandlerConfigurations.get(new Tuple<>(new String[] {sutConfiguration.getActor(), sutConfiguration.getEndpoint()}));

            actorConfigurations.addAll(sutConfiguration.getConfigs());
        }

        return configurationsBySUTActor;

	}

	private List<SUTConfiguration> groupGeneratedSUTConfigurationsBySUTActor(List<SUTConfiguration> sutHandlerConfigurations) {
		Map<Tuple<String>, SUTConfiguration> groups = new HashMap<>();

		for(SUTConfiguration sutConfiguration : sutHandlerConfigurations) {
			Tuple<String> actorTuple = new Tuple<>(new String[]{sutConfiguration.getActor(), sutConfiguration.getEndpoint()});
			if(!groups.containsKey(actorTuple)) {
				SUTConfiguration groupedSUTConfiguration = new SUTConfiguration();
				groupedSUTConfiguration.setActor(actorTuple.getContents()[0]);
				groupedSUTConfiguration.setEndpoint(actorTuple.getContents()[1]);
				groups.put(actorTuple, groupedSUTConfiguration);
			}

			SUTConfiguration groupedSUTConfiguration = groups.get(actorTuple);
			groupedSUTConfiguration.getConfigs().addAll(sutConfiguration.getConfigs());
		}

		return new ArrayList<>(groups.values());
	}

    /**
     * Run through all test case steps and call the defined visitors for each step.
     *
     * @param sequence The sequence to traverse.
     * @param state The traversal state.
     * @param visitors The visitors to call per step.
     */
    private void traverseSteps(Sequence sequence, StepTraversalState state, List<StepTraversalVisitor> visitors) {
        if (sequence != null) {
            sequence.getSteps().forEach(step -> {
                visitors.forEach(visitor -> visitor.visit(step, state));
                if (step instanceof Sequence sequenceStep) {
                    traverseSteps(sequenceStep, state, visitors);
                } else if (step instanceof IfStep ifStep) {
                    traverseSteps(ifStep.getThen(), state, visitors);
                    traverseSteps(ifStep.getElse(), state, visitors);
                } else if (step instanceof WhileStep whileStep) {
                    traverseSteps(whileStep.getDo(), state, visitors);
                } else if (step instanceof ForEachStep forEachStep) {
                    traverseSteps(forEachStep.getDo(), state, visitors);
                } else if (step instanceof RepeatUntilStep repeatUntilStep) {
                    traverseSteps(repeatUntilStep.getDo(), state, visitors);
                } else if (step instanceof FlowStep flowStep) {
                    flowStep.getThread().forEach(thread -> {
                        traverseSteps(thread, state, visitors);
                    });
                } else if (step instanceof CallStep callStep) {
                    String testSuiteContextToUse = callStep.getFrom();
                    if (testSuiteContextToUse == null && state.testSuiteContext() != null) {
                        testSuiteContextToUse = state.testSuiteContext();
                    }
                    Scriptlet scriptlet = getScriptlet(testSuiteContextToUse, callStep.getPath(), true).scriptlet();
					state.scriptletStart(scriptlet, callStep, testSuiteContextToUse);
                    traverseSteps(scriptlet.getSteps(), state.newForScriptlet(testSuiteContextToUse), visitors);
					state.scriptletEnd();
                }
            });
        }
    }

	public String getDefaultSutActor() {
		return sutActor.map(TestRole::getId).orElseThrow(() -> new IllegalStateException("Unable to determine default SUT actor."));
	}

	public String getDefaultNonSutActor() {
		return getDefaultNonSutActor(false);
	}

	public String getDefaultNonSutActor(boolean skipLog) {
		if (!skipLog && !hasMultipleNonSutActorsLogged && hasMultipleNonSutActors) {
			hasMultipleNonSutActorsLogged = true;
			SessionLog.warn(logger, getSessionId(), "log.testCase.multipleSimulatedActors");
		}
		return nonSutActor.map(TestRole::getId).orElseThrow(() -> new IllegalStateException("Unable to determine default simulated actor."));
	}

    public ScriptletInfo getScriptlet(String testSuiteContext, String path, boolean required) {
    	return scriptletCache.getScriptlet(testSuiteContext, path, testCase, required);
	}

    public TestCase getTestCase() {
        return testCase;
    }

    public TestCaseScope getScope() {
        return scope;
    }

    public void setScope(TestCaseScope scope) {
        this.scope = scope;
    }

    public String getSessionId() {
        return sessionId;
    }

	public String getTestCaseIdentifier() {
		return testCaseIdentifier;
	}

	public com.gitb.core.LogLevel getLogLevelToSignal() {
		if (logLevelIsExpression) {
			com.gitb.core.LogLevel resolvedLevel;
			String resolvedValue = (String) variableResolver.resolveVariable(testCase.getSteps().getLogLevel()).convertTo(DataType.STRING_DATA_TYPE).getValue();
			String warningKey = null;
			String warningValue = null;
			if (resolvedValue == null || resolvedValue.isBlank()) {
				resolvedLevel = LogLevel.INFO;
				warningKey = "log.testCase.logLevelUnresolved";
				warningValue = testCase.getSteps().getLogLevel();
			} else {
				try {
					resolvedLevel = com.gitb.core.LogLevel.fromValue(resolvedValue);
					if (reportedInvalidLogLevel) {
						reportedInvalidLogLevel = false;
					}
				} catch (Exception e) {
					resolvedLevel = LogLevel.INFO;
					warningKey = "log.testCase.logLevelInvalid";
					warningValue = resolvedValue;
				}
			}
			if (warningKey != null && !reportedInvalidLogLevel) {
				reportedInvalidLogLevel = true;
				SessionLog.warn(logger, getSessionId(), warningKey, String.valueOf(warningValue), new EngineTexts.Localised("log.level." + resolvedLevel.name()));
			}
			return resolvedLevel;
		} else {
			return logLevelToSignal;
		}
	}

	public MessagingContext getMessagingContext(String handler) {
        return messagingContexts.get(handler);
    }

	public TestCaseStateEnum getCurrentState() {
		return currentState;
	}

	public void setCurrentState(TestCaseStateEnum currentState) {
		this.currentState = currentState;
	}

	public TestResultType getForcedFinalResult() {
		return forcedFinalResult;
	}

	public void setForcedFinalResult(TestResultType forcedFinalResult) {
		this.forcedFinalResult = forcedFinalResult;
	}

	public void destroy() {
		if (dataFolder != null && Files.exists(dataFolder)) {
			try {
				FileUtils.deleteDirectory(dataFolder.toFile());
			} catch (IOException e) {
				logger.warn("Unable to delete data folder for session [{}]", sessionId, e);
			}
		}
        destroyMessagingContexts();
    }

	private void destroyMessagingContexts() {
		for(MessagingContext messagingContext:messagingContexts.values()){
			try {
				messagingContext.getHandler().endSession(messagingContext.getSessionId());
			} catch (Exception e) {
				// E.g. a remote messaging service that cannot be reached. This must not interrupt the session's cleanup.
				logger.warn("Unable to end the messaging session [{}] of handler [{}] for session [{}]", messagingContext.getSessionId(), messagingContext.getHandlerIdentifier(), sessionId, e);
			}
            messagingContext.cleanup();
			SessionManager.getInstance().removeMessagingSession(messagingContext.getSessionId());
		}
		messagingContexts.clear();
	}

    public Collection<MessagingContext> getMessagingContexts() {
        return messagingContexts.values();
    }

	public void addProcessingContext(String txId, ProcessingContext ctx) {
		processingContexts.put(txId, ctx);
		SessionManager.getInstance().mapProcessingSessionToTestSession(ctx.getSession(), sessionId);
	}

	public ProcessingContext getProcessingContext(String txId) {
		return processingContexts.get(txId);
	}

	public void removeProcessingContext(String txId) {
		if (txId != null && processingContexts.containsKey(txId)) {
			var context = processingContexts.get(txId);
			if (context != null) {
				SessionManager.getInstance().removeProcessingSession(context.getSession());
				processingContexts.remove(txId);
			}
		}
	}

	public TestServiceInformation getRegisteredTestServiceInformation(String serviceTestKey) {
		if (serviceTestKey == null) {
			return null;
		}
		return registeredTestServices.get(serviceTestKey);
	}

	public Properties prepareRemoteServiceCallProperties(Properties stepProperties, TestServiceInformation testService) {
		Properties propertiesToUse = new Properties();
		if (stepProperties != null) {
			propertiesToUse.putAll(stepProperties);
		}
		if (testService != null) {
			// Use putIfAbsent, as the configuration coming from the test case supersedes the registered services.
			testService.authenticationProperties().forEach(propertiesToUse::putIfAbsent);
		}
		if (getLocale() != null) {
			// Communicated to the service via the Gitb-Locale header.
			propertiesToUse.put(PropertyConstants.LOCALE, getLocale());
		}
		return propertiesToUse;
	}

	public boolean isApiKeyExpectedForTestSession(String apiKey) {
		if (apiKey != null) {
			return registeredCallbackApiKeys.contains(apiKey);
		}
		return false;
	}

	/**
	 * Record that a callback without an API key was accepted for this session from the given caller.
	 *
	 * @param caller The caller (e.g. its remote address).
	 * @return True if this is the first such callback from the caller for this session (i.e. it should be reported).
	 */
	public boolean markCallbackWithoutApiKey(String caller) {
		return callersWarnedForMissingApiKey.add(caller == null ? "" : caller);
	}

	private static class MessagingContextBuilder {
		private final TransactionInfo transactionInfo;
		private final Map<Tuple<String>, ActorConfiguration> sutConfigurations;

		public MessagingContextBuilder(TransactionInfo transactionInfo) {
			this.transactionInfo = transactionInfo;
			this.sutConfigurations = new HashMap<>();
		}

		public MessagingContextBuilder addActorConfiguration(String actorIdToBeSimulated, String endpointNameToBeSimulated,
		                                                     ActorConfiguration sutActorConfiguration) {
			if (sutActorConfiguration != null) {
				Tuple<String> actorTuple = new Tuple<>(new String[]{
						actorIdToBeSimulated, endpointNameToBeSimulated,
						sutActorConfiguration.getActor(), sutActorConfiguration.getEndpoint()
				});

				if(!sutConfigurations.containsKey(actorTuple)) {
					sutConfigurations.put(actorTuple, sutActorConfiguration);
				}
			}

			return this;
		}

		private boolean isURL(String handler) {
			try {
				new URI(handler).toURL();
			} catch (Exception e) {
				return false;
			}
			return true;
		}

		private IMessagingHandler getRemoteMessagingHandler(TransactionInfo transactionInfo, String sessionId) {
            TestCaseContext context = SessionManager.getInstance().getContext(sessionId);
			TestServiceInformation serviceInformation = context.getRegisteredTestServiceInformation(transactionInfo.handlerDomainIdentifier());
			HandlerApiType apiType = HandlerUtils.determineHandlerApiType(serviceInformation, transactionInfo.handlerApiType());
			try {
				switch (apiType) {
					case REST -> {
						return new RemoteMessagingModuleRestClient(
								URI.create(transactionInfo.handler()),
								context.prepareRemoteServiceCallProperties(transactionInfo.properties(), serviceInformation),
								sessionId,
								context.getTestCaseIdentifier(),
								() -> {
									var resolver = new VariableResolver(SessionManager.getInstance().getContext(sessionId).getScope());
									Long handlerTimeout = HandlerUtils.getHandlerTimeout(transactionInfo.handlerTimeoutExpression(), resolver);
									return new ClientConfiguration(handlerTimeout);
								},
								(completedTestSession) -> CallbackManager.getInstance().sessionEnded(sessionId)
						);
					}
					case SOAP -> {
						return new RemoteMessagingModuleClient(
								URI.create(transactionInfo.handler()).toURL(),
								context.prepareRemoteServiceCallProperties(transactionInfo.properties(), serviceInformation),
								sessionId,
								context.getTestCaseIdentifier(),
								() -> {
									var resolver = new VariableResolver(SessionManager.getInstance().getContext(sessionId).getScope());
									Long handlerTimeout = HandlerUtils.getHandlerTimeout(transactionInfo.handlerTimeoutExpression(), resolver);
									return new ClientConfiguration(handlerTimeout);
								},
								(completedTestSession) -> CallbackManager.getInstance().sessionEnded(sessionId)
						);
					}
					default -> throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR, "Unsupported handler API type [%s]".formatted(apiType)));
				}
			} catch (MalformedURLException e) {
				throw new GITBEngineInternalError(ErrorUtils.errorInfo(ErrorCode.INTERNAL_ERROR, "Remote messaging module found with an malformed URL [%s]".formatted(transactionInfo.handler())), e);
			}
		}

		public MessagingContext build(String sessionId) {
			IMessagingHandler messagingHandler;
			if (isURL(transactionInfo.handler())) {
				messagingHandler = getRemoteMessagingHandler(transactionInfo, sessionId);
			} else {
				messagingHandler = ModuleManager.getInstance().getMessagingHandler(transactionInfo.handler());
			}
			if (messagingHandler == null) {
				throw new IllegalStateException("Messaging handler for ["+transactionInfo.handler()+"] could not be resolved");
			}

			List<ActorConfiguration> configurations = new ArrayList<>(sutConfigurations.values());
			Map<Tuple<String>, SUTConfiguration> sutHandlerConfigurations = new HashMap<>();

			InitiateResponse initiateResponse;
			if (messagingHandler instanceof AbstractMessagingHandler) {
				initiateResponse = ((AbstractMessagingHandler) messagingHandler).initiateWithSession(configurations, sessionId);
			} else {
				initiateResponse = messagingHandler.initiate(configurations);
			}
			if (!configurations.isEmpty()) {
				for(Map.Entry<Tuple<String>, ActorConfiguration> entry : sutConfigurations.entrySet()) {
					ActorConfiguration simulatedActor = ActorUtils.getActorConfiguration(initiateResponse.getActorConfiguration(), entry.getValue().getActor(), entry.getValue().getEndpoint());
					if (simulatedActor != null) {
						Tuple<String> actorTuple = entry.getKey();
						String actorIdToBeSimulated = actorTuple.getContents()[0];
						String endpointNameToBeSimulated = actorTuple.getContents()[1];

						simulatedActor.setActor(actorIdToBeSimulated);
						simulatedActor.setEndpoint(endpointNameToBeSimulated);
					}
				}

				for(Map.Entry<Tuple<String>, ActorConfiguration> entry : sutConfigurations.entrySet()) {
					Tuple<String> concatenatedActorTuple = entry.getKey();

					String actorIdToBeSimulated = concatenatedActorTuple.getContents()[0];
					String endpointNameToBeSimulated = concatenatedActorTuple.getContents()[1];

					String sutActorId = concatenatedActorTuple.getContents()[2];
					String sutEndpointName = concatenatedActorTuple.getContents()[3];

					ActorConfiguration simulatedActor = ActorUtils.getActorConfiguration(initiateResponse.getActorConfiguration(), actorIdToBeSimulated, endpointNameToBeSimulated);
					if (simulatedActor != null) {
						Tuple<String> sutActorTuple = new Tuple<>(new String[] {sutActorId, sutEndpointName});

						if(!sutHandlerConfigurations.containsKey(sutActorTuple)) {
							SUTConfiguration sutHandlerConfiguration = new SUTConfiguration();
							sutHandlerConfiguration.setActor(sutActorId);
							sutHandlerConfiguration.setEndpoint(sutEndpointName);

							sutHandlerConfigurations.put(sutActorTuple, sutHandlerConfiguration);
						}

						SUTConfiguration sutHandlerConfiguration = sutHandlerConfigurations.get(sutActorTuple);

						sutHandlerConfiguration.getConfigs().add(simulatedActor);
					}
				}
			}
			if (initiateResponse.getSessionId() == null) {
				throw new IllegalStateException("The remote messaging service must return a session identifier");
			}
			return new MessagingContext(messagingHandler, transactionInfo.handler(), initiateResponse.getSessionId(),
				new ArrayList<>(sutHandlerConfigurations.values()));
		}

		public String getHandler() {
			return transactionInfo.handler();
		}
	}

}
