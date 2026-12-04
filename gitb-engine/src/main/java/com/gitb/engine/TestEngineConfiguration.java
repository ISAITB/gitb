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

import com.gitb.CoreConfiguration;
import com.gitb.engine.messaging.handlers.server.Configuration;
import com.gitb.engine.utils.rdf.RdfContentRestrictions;
import com.gitb.utils.HmacUtils;
import com.gitb.utils.RemoteResourceLimits;
import com.gitb.utils.UriAuthorizer;
import com.jayway.jsonpath.Option;
import com.jayway.jsonpath.spi.json.Jackson3JsonProvider;
import com.jayway.jsonpath.spi.json.JsonProvider;
import com.jayway.jsonpath.spi.mapper.Jackson3MappingProvider;
import com.jayway.jsonpath.spi.mapper.MappingProvider;
import org.apache.commons.configuration2.CompositeConfiguration;
import org.apache.commons.configuration2.EnvironmentConfiguration;
import org.apache.commons.configuration2.SystemConfiguration;
import org.apache.commons.configuration2.ex.ConfigurationException;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static com.gitb.utils.ConfigUtils.getPropertiesConfiguration;

/**
 * Created by serbay on 9/8/14.
 * Configuration Handler for the TestEngine
 */
public class TestEngineConfiguration {

	private static final Logger logger = LoggerFactory.getLogger(TestEngineConfiguration.class);

	public static int ITERATION_LIMIT;
	public static String ROOT_CALLBACK_URL;
	public static Boolean TEMP_STORAGE_ENABLED;
	public static String TEMP_STORAGE_LOCATION;
	public static Boolean TEMP_STORAGE_BINARY_ENABLED;
	public static Boolean TEMP_STORAGE_STRING_ENABLED;
	public static Boolean TEMP_STORAGE_XML_ENABLED;
	public static Long TEMP_STORAGE_BINARY_THRESHOLD_BYTES;
	public static Long TEMP_STORAGE_STRING_THRESHOLD_CHARS;
	public static Long TEMP_STORAGE_XML_THRESHOLD_BYTES;
	public static String TEST_CASE_REPOSITORY_URL;
	public static String TEST_RESOURCE_REPOSITORY_URL;
	public static String REPOSITORY_HEALTHCHECK_URL;
	public static String REPOSITORY_ROOT_URL;
	public static String TEST_ID_PARAMETER;
	public static String RESOURCE_ID_PARAMETER;
	public static Configuration DEFAULT_MESSAGING_CONFIGURATION;
	public static String HANDLER_API_ROOT;
	public static long CALLBACK_WAIT_TIMEOUT;
	public static int CALLBACK_WAIT_LIMIT;
	public static String TEMP_LOCATION;
	public static Boolean TEMP_CALLBACK_STORAGE_ENABLED;
	public static String TEMP_CALLBACK_STORAGE_LOCATION;
	public static RdfContentRestrictions RDF_CONTENT_RESTRICTIONS = RdfContentRestrictions.NONE;

	public static final String HANDLER_API_SEGMENT = "api";
	private static final String ENV_CALLBACK_ROOT_URL = "CALLBACK_ROOT_URL";
	private static final String ENV_CALLBACK_MESSAGING_URL = "CALLBACK_MESSAGING_URL";
	private static final String ENV_CALLBACK_VALIDATION_URL = "CALLBACK_VALIDATION_URL";
	private static final String ENV_CALLBACK_PROCESSING_URL = "CALLBACK_PROCESSING_URL";
	private static final String ENV_REPOSITORY_ROOT_URL = "REPOSITORY_ROOT_URL";
	private static final String ENV_REPOSITORY_TEST_CASE_URL = "remote.testcase.repository.url";
	private static final String ENV_REPOSITORY_TEST_RESOURCE_URL = "remote.testresource.repository.url";
	private static final String ENV_PROXY_ENABLED = "PROXY_SERVER_ENABLED";
	private static final String ENV_PROXY_HOST = "PROXY_SERVER_HOST";
	private static final String ENV_PROXY_PORT = "PROXY_SERVER_PORT";
	private static final String ENV_PROXY_AUTH_ENABLED = "PROXY_SERVER_AUTH_ENABLED";
	private static final String ENV_PROXY_NON_PROXY_HOSTS = "PROXY_SERVER_NON_PROXY_HOSTS";
	private static final String ENV_PROXY_AUTH_USERNAME = "PROXY_SERVER_AUTH_USERNAME";
	private static final String ENV_PROXY_AUTH_PASSWORD = "PROXY_SERVER_AUTH_PASSWORD";
	private static final String ENV_TEMP_STORAGE_ENABLED = "GITB_ENGINE_STORAGE_ENABLED";
	private static final String ENV_TEMP_STORAGE_LOCATION = "GITB_ENGINE_STORAGE_LOCATION";
	private static final String ENV_TEMP_STORAGE_BINARY_ENABLED = "GITB_ENGINE_STORAGE_BINARY_ENABLED";
	private static final String ENV_TEMP_STORAGE_STRING_ENABLED = "GITB_ENGINE_STORAGE_STRING_ENABLED";
	private static final String ENV_TEMP_STORAGE_XML_ENABLED = "GITB_ENGINE_STORAGE_XML_ENABLED";
	private static final String ENV_TEMP_STORAGE_BINARY_THRESHOLD = "GITB_ENGINE_STORAGE_BINARY_THRESHOLD";
	private static final String ENV_TEMP_STORAGE_STRING_THRESHOLD = "GITB_ENGINE_STORAGE_STRING_THRESHOLD";
	private static final String ENV_TEMP_STORAGE_XML_THRESHOLD = "GITB_ENGINE_STORAGE_XML_THRESHOLD";
	private static final String ENV_CALLBACK_WAIT_TIMEOUT = "CALLBACK_WAIT_TIMEOUT";
	private static final String ENV_CALLBACK_WAIT_LIMIT = "CALLBACK_WAIT_LIMIT";
	private static final String ENV_TEMP_LOCATION = "GITB_ENGINE_TEMP_LOCATION";
	private static final String ENV_TEMP_CALLBACK_STORAGE_ENABLED = "GITB_ENGINE_CALLBACK_STORAGE_ENABLED";
	private static final String ENV_TEMP_CALLBACK_STORAGE_LOCATION = "GITB_ENGINE_CALLBACK_STORAGE_LOCATION";
	public static final String ENV_RDF_CONTENT_WHITELIST = "RDF_CONTENT_WHITELIST";
	public static final String ENV_RDF_CONTENT_BLACKLIST = "RDF_CONTENT_BLACKLIST";
	private static final String ENV_FILE_SUFFIX = "_FILE";
	private static final String ENV_DEV_FILE_SUFFIX = "_FILE_DEV";
	private static final Path DEFAULT_EXTRA_CONFIGS_PATH = Path.of("/itbsrv/extra-configs");

	private static CompositeConfiguration newConfiguration() throws ConfigurationException, IOException {
		CompositeConfiguration config = new CompositeConfiguration();
		config.addConfiguration(new SystemConfiguration());
		config.addConfiguration(new EnvironmentConfiguration());
		config.addConfiguration(getPropertiesConfiguration("engine-module.properties"));
		return config;
	}

	private static String resolveTempLocation(CompositeConfiguration config) {
		var location = System.getenv().getOrDefault(ENV_TEMP_LOCATION, config.getString("gitb.engine.temp.location", "./temp/"));
		return Strings.CS.appendIfMissing(location, "/");
	}

	/**
	 * Direct the temporary files of the JVM and of the libraries in use to folders under the engine's general-purpose
	 * temp location, so that the OS temp folder is never used. This must be called first thing at startup, as the JDK
	 * and some libraries (e.g. CXF) read these settings only once.
	 * <p/>
	 * These folders only hold throwaway files and are emptied.
	 *
	 * @return The (absolute) temp location, for the caller to place further folders under it.
	 */
	public static Path configureTempFolders() {
		try {
			var root = Path.of(resolveTempLocation(newConfiguration())).toAbsolutePath().normalize();
			// Catch-all for any library that falls back to the JVM's temp folder (e.g. Tomcat, mimepull, veraPDF's default).
			System.setProperty("java.io.tmpdir", prepareTempFolder(root, "jvm", true).toString());
			// CXF caches large messages and attachments in files.
			System.setProperty("org.apache.cxf.io.CachedOutputStream.OutputDirectory", prepareTempFolder(root, "cxf", true).toString());
			return root;
		} catch (ConfigurationException | IOException e) {
			throw new IllegalStateException("Error loading configuration", e);
		}
	}

	/**
	 * Create (and if requested, empty) a folder under the provided temp location.
	 *
	 * @return The folder's path.
	 */
	public static Path prepareTempFolder(Path root, String name, boolean empty) {
		var folder = root.resolve(name);
		try {
			if (empty) {
				FileUtils.deleteQuietly(folder.toFile());
			}
			return Files.createDirectories(folder);
		} catch (IOException e) {
			throw new IllegalStateException("Unable to create temp folder [%s]".formatted(folder), e);
		}
	}

    /**
     * Load the configurations from the configuration files
     */
	public static void load() {
		try {
			CompositeConfiguration config = newConfiguration();
			ITERATION_LIMIT = config.getInt("gitb.engine.iteration-limit", 1000);
			// Determine (and log) the internal addresses that resources referenced by artefacts and inputs may be looked up from.
			UriAuthorizer.global();
			// Determine (and log) the limits on the remote resources that a test step can load.
			RemoteResourceLimits.global();
			// Determine (and log) the restrictions on the RDF content types that are accepted when parsing RDF content.
			RDF_CONTENT_RESTRICTIONS = RdfContentRestrictions.of(config.getString(ENV_RDF_CONTENT_WHITELIST, null), config.getString(ENV_RDF_CONTENT_BLACKLIST, null));
			// Determine callback URLs - start.
			var rootCallbackUrl = config.getString(ENV_CALLBACK_ROOT_URL, "");
			var messagingCallbackUrl = config.getString(ENV_CALLBACK_MESSAGING_URL, "");
			var validationCallbackUrl = config.getString(ENV_CALLBACK_VALIDATION_URL, "");
			var processingCallbackUrl = config.getString(ENV_CALLBACK_PROCESSING_URL, "");
			// Backwards compatibility checks.
			if (messagingCallbackUrl.isEmpty()) {
				messagingCallbackUrl = config.getString("gitb.messaging.callbackURL", "");
			}
			if (validationCallbackUrl.isEmpty()) {
				validationCallbackUrl = config.getString("gitb.validation.callbackURL", "");
			}
			if (processingCallbackUrl.isEmpty()) {
				processingCallbackUrl = config.getString("gitb.processing.callbackURL", "");
			}
			if (rootCallbackUrl.isEmpty()) {
				// Ideally the root callback URL is the one configured. However if any of the other callback URLs are defined instead we can infer from them the root.
				String referenceToUse;
				if (!messagingCallbackUrl.isEmpty()) {
					referenceToUse = messagingCallbackUrl;
				} else if (!validationCallbackUrl.isEmpty()) {
					referenceToUse = validationCallbackUrl;
				} else if (!processingCallbackUrl.isEmpty()) {
					referenceToUse = processingCallbackUrl;
				} else {
					referenceToUse = config.getString("gitb.defaultCallbackURL", "");
				}
				if (referenceToUse.isEmpty()) {
					throw new IllegalStateException("No callback addresses were configured for test engine notifications. You must configure at least one of %s, %s, %s or %s the properties.".formatted(ENV_CALLBACK_ROOT_URL, ENV_CALLBACK_MESSAGING_URL, ENV_CALLBACK_VALIDATION_URL, ENV_CALLBACK_PROCESSING_URL));
				}
				rootCallbackUrl = inferCallbackURL("", referenceToUse);
			}
			// By default, infer the messaging, processing and validation callback URLs from the root callback URL to avoid requiring their explicit definition.
			rootCallbackUrl = Objects.requireNonNull(Strings.CS.appendIfMissing(rootCallbackUrl, "/"), "No root callback address could be determined. You must configure the %s property.".formatted(ENV_CALLBACK_ROOT_URL));
			if (messagingCallbackUrl.isEmpty()) {
				messagingCallbackUrl = inferCallbackURL("MessagingClient", rootCallbackUrl);
			}
			if (validationCallbackUrl.isEmpty()) {
				validationCallbackUrl = inferCallbackURL("ValidationClient", rootCallbackUrl);
			}
			if (processingCallbackUrl.isEmpty()) {
				processingCallbackUrl = inferCallbackURL("ProcessingClient", rootCallbackUrl);
			}
			ROOT_CALLBACK_URL = rootCallbackUrl;
			CoreConfiguration.MESSAGING_CALLBACK_URL = messagingCallbackUrl;
            CoreConfiguration.VALIDATION_CALLBACK_URL = validationCallbackUrl;
            CoreConfiguration.PROCESSING_CALLBACK_URL = processingCallbackUrl;
			HANDLER_API_ROOT = rootCallbackUrl+HANDLER_API_SEGMENT+"/";
			CoreConfiguration.GITB_REST_CALLBACK_API_ROOT = HANDLER_API_ROOT+"gitb";
			// Determine callback URLs - end.
			// General-purpose temp location - start.
			TEMP_LOCATION = resolveTempLocation(config);
			// General-purpose temp location - end.
			// Temp storage properties - start.
			TEMP_STORAGE_ENABLED = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_TEMP_STORAGE_ENABLED, config.getString("gitb.engine.storage.enabled", "true")));
			TEMP_STORAGE_LOCATION = System.getenv().getOrDefault(ENV_TEMP_STORAGE_LOCATION, config.getString("gitb.engine.storage.location", "./temp/session/"));
			TEMP_STORAGE_BINARY_ENABLED = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_TEMP_STORAGE_BINARY_ENABLED, config.getString("gitb.engine.storage.binary.enabled", "true")));
			TEMP_STORAGE_STRING_ENABLED = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_TEMP_STORAGE_STRING_ENABLED, config.getString("gitb.engine.storage.string.enabled", "true")));
			TEMP_STORAGE_XML_ENABLED = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_TEMP_STORAGE_XML_ENABLED, config.getString("gitb.engine.storage.xml.enabled", "true")));
			TEMP_STORAGE_BINARY_THRESHOLD_BYTES = Long.parseLong(System.getenv().getOrDefault(ENV_TEMP_STORAGE_BINARY_THRESHOLD, config.getString("gitb.engine.storage.binary.threshold", String.valueOf(50 * 1024L)))); // 50 KB
			TEMP_STORAGE_STRING_THRESHOLD_CHARS = Long.parseLong(System.getenv().getOrDefault(ENV_TEMP_STORAGE_STRING_THRESHOLD, config.getString("gitb.engine.storage.string.threshold", String.valueOf(50 * 512L)))); // 50 KB (considering 2-byte encoding)
			TEMP_STORAGE_XML_THRESHOLD_BYTES = Long.parseLong(System.getenv().getOrDefault(ENV_TEMP_STORAGE_XML_THRESHOLD, config.getString("gitb.engine.storage.xml.threshold", String.valueOf(50 * 1024L)))); // 50 KB
			// Temp storage properties - end.
			// Remote repository - start.
			if (System.getenv().containsKey(ENV_REPOSITORY_TEST_CASE_URL)) {
				TEST_CASE_REPOSITORY_URL = System.getenv().get(ENV_REPOSITORY_TEST_CASE_URL);
			} else if (System.getenv().containsKey(ENV_REPOSITORY_ROOT_URL)) {
				TEST_CASE_REPOSITORY_URL = Strings.CS.removeEnd(System.getenv(ENV_REPOSITORY_ROOT_URL), "/") + "/api/repository/tests/:test_id/definition";
			} else {
				TEST_CASE_REPOSITORY_URL = config.getString(ENV_REPOSITORY_TEST_CASE_URL);
			}
			if (System.getenv().containsKey(ENV_REPOSITORY_TEST_RESOURCE_URL)) {
				TEST_RESOURCE_REPOSITORY_URL = System.getenv().get(ENV_REPOSITORY_TEST_RESOURCE_URL);
			} else if (System.getenv().containsKey(ENV_REPOSITORY_ROOT_URL)) {
				TEST_RESOURCE_REPOSITORY_URL = Strings.CS.removeEnd(System.getenv(ENV_REPOSITORY_ROOT_URL), "/") + "/api/repository/resource/:test_id/:resource_id";
			} else {
				TEST_RESOURCE_REPOSITORY_URL = config.getString(ENV_REPOSITORY_TEST_RESOURCE_URL);
			}
			REPOSITORY_HEALTHCHECK_URL = Strings.CS.removeEnd(TEST_RESOURCE_REPOSITORY_URL, "/resource/:test_id/:resource_id") + "/healthCheck";
			REPOSITORY_ROOT_URL = Strings.CS.removeEnd(Strings.CS.removeEnd(StringUtils.getCommonPrefix(REPOSITORY_HEALTHCHECK_URL, TEST_CASE_REPOSITORY_URL, TEST_RESOURCE_REPOSITORY_URL), "/"), "/api/repository");
			TEST_ID_PARAMETER = System.getenv().getOrDefault("remote.testcase.test-id.parameter", config.getString("remote.testcase.test-id.parameter"));
			RESOURCE_ID_PARAMETER = System.getenv().getOrDefault("remote.testcase.resource-id.parameter", config.getString("remote.testcase.resource-id.parameter"));
			// Configure also the HMAC information used to authorize remote calls.
			String hmacKey = getFromFileConfigOrEnvironment("HMAC_KEY", "");
			if (hmacKey.isBlank()) {
				throw new IllegalStateException("No HMAC key could be determined. Configure one of HMAC_KEY_FILE, HMAC_KEY, or HMAC_KEY_FILE_DEV.");
			}
			String hmacKeyWindow = System.getenv().getOrDefault("HMAC_WINDOW", "10000");
			HmacUtils.configure(hmacKey, Long.valueOf(hmacKeyWindow));
			// Remote repository - end.
			// Embedded messaging handler configuration - start.
			DEFAULT_MESSAGING_CONFIGURATION = loadDefaultMessagingHandlerConfiguration(config);
			// Embedded messaging handler configuration - end.
			// Incoming call holding (race avoidance for HTTP/SOAP receive steps) - start.
			CALLBACK_WAIT_TIMEOUT = Long.parseLong(System.getenv().getOrDefault(ENV_CALLBACK_WAIT_TIMEOUT, config.getString("gitb.engine.callbacks.wait-timeout", "30000")));
			CALLBACK_WAIT_LIMIT = Integer.parseInt(System.getenv().getOrDefault(ENV_CALLBACK_WAIT_LIMIT, config.getString("gitb.engine.callbacks.wait-limit", "1000")));
			TEMP_CALLBACK_STORAGE_ENABLED = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_TEMP_CALLBACK_STORAGE_ENABLED, config.getString("gitb.engine.callbacks.storage.enabled", "true")));
			TEMP_CALLBACK_STORAGE_LOCATION = System.getenv().getOrDefault(ENV_TEMP_CALLBACK_STORAGE_LOCATION, config.getString("gitb.engine.callbacks.storage.location", TEMP_LOCATION + "callback-data/"));
			// Incoming call holding (race avoidance for HTTP/SOAP receive steps) - end.
			// JSON Path configuration
			configureJsonPath();
			// Proxy configuration
			setupProxy();
		} catch (ConfigurationException | IOException e) {
			throw new IllegalStateException("Error loading configuration", e);
		}
	}

	private static void configureJsonPath() {
		com.jayway.jsonpath.Configuration.setDefaults(new com.jayway.jsonpath.Configuration.Defaults() {

			private final JsonProvider jsonProvider = new Jackson3JsonProvider();
			private final MappingProvider mappingProvider = new Jackson3MappingProvider();

			@Override
			public JsonProvider jsonProvider() {
				return jsonProvider;
			}

			@Override
			public MappingProvider mappingProvider() {
				return mappingProvider;
			}

			@Override
			public Set<Option> options() {
				return EnumSet.noneOf(Option.class);
			}
		});
	}

	private static void setupProxy() {
		boolean proxyEnabled = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_PROXY_ENABLED, "false"));
		if (proxyEnabled) {
			String proxyHost = System.getenv(ENV_PROXY_HOST);
			String proxyPort = System.getenv(ENV_PROXY_PORT);
			System.setProperty("http.proxyHost", proxyHost);
			System.setProperty("http.proxyPort", proxyPort);
			System.setProperty("https.proxyHost", proxyHost);
			System.setProperty("https.proxyPort", proxyPort);
			// Build the non-proxy hosts list, always excluding localhost and the repository host.
			var nonProxyHosts = new LinkedHashSet<>(List.of("localhost", "127.*"));
			try {
				String repoHost = new URI(REPOSITORY_ROOT_URL).getHost();
				if (repoHost != null) {
					nonProxyHosts.add(repoHost);
				}
			} catch (Exception e) {
				// Ignore.
			}
			String userDefined = System.getenv().getOrDefault(ENV_PROXY_NON_PROXY_HOSTS, "");
			if (!userDefined.isBlank()) {
				for (String host : userDefined.split("\\|")) {
					String trimmed = host.trim();
					if (!trimmed.isEmpty()) {
						nonProxyHosts.add(trimmed);
					}
				}
			}
			String nonProxyHostsValue = String.join("|", nonProxyHosts);
			System.setProperty("http.nonProxyHosts", nonProxyHostsValue);
			System.setProperty("https.nonProxyHosts", nonProxyHostsValue);
			boolean proxyAuthEnabled = Boolean.parseBoolean(System.getenv().getOrDefault(ENV_PROXY_AUTH_ENABLED, "false"));
			if (proxyAuthEnabled) {
				System.setProperty("http.proxyUser", System.getenv(ENV_PROXY_AUTH_USERNAME));
				System.setProperty("http.proxyPassword", getFromFileConfigOrEnvironment(ENV_PROXY_AUTH_PASSWORD, ""));
			}
			logger.info("Configured proxy [{}] at port [{}] for HTTP/HTTPS calls.", proxyHost, proxyPort);
		}
	}

	private static String getFromFileConfigOrEnvironment(String baseName, String defaultValue) {
		String filePathName = baseName + ENV_FILE_SUFFIX;
		if (System.getenv().containsKey(filePathName)) {
			return readSecretFromFile(Path.of(System.getenv(filePathName)));
		}
		if (System.getenv().containsKey(baseName)) {
			return System.getenv(baseName);
		}
		String devFilePathName = baseName + ENV_DEV_FILE_SUFFIX;
		String devFilePath = System.getenv(devFilePathName);
		Path resolvedDevFilePath;
		if (devFilePath != null && !devFilePath.isBlank()) {
			resolvedDevFilePath = Path.of(devFilePath);
		} else {
			resolvedDevFilePath = DEFAULT_EXTRA_CONFIGS_PATH.resolve(baseName);
		}
		if (Files.isRegularFile(resolvedDevFilePath)) {
			return readSecretFromFile(resolvedDevFilePath);
		}
		return defaultValue;
	}

	private static String readSecretFromFile(Path path) {
		try {
			/*
			 * In the case of gitb-ui and file-based secrets, values are always trimmed of
			 * leading and trailing whitespace. Failing to do so in gitb-srv may lead to
			 * inconsistencies and failures (e.g. a HMAC key that doesn't match).
			 */
			return Files.readString(path).trim();
		} catch (IOException e) {
			throw new IllegalStateException("Error reading file", e);
		}
	}

	private static String inferCallbackURL(String endpointName, String referenceCallbackURL) {
		int index = referenceCallbackURL.lastIndexOf('/');
		if (index >= 0) {
			return referenceCallbackURL.substring(0, index) + "/" + endpointName;
		}
		return null;
	}

	private static Configuration loadDefaultMessagingHandlerConfiguration(CompositeConfiguration config) {
		return new Configuration(
				config.getInt("gitb.messaging.start-port", 8080),
				config.getInt("gitb.messaging.end-port", 9000),
				config.getString("gitb.messaging.server-ip-address"),
				config.getString("gitb.messaging.actor-name")
		);
	}

}
