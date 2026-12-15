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

package com.gitb;

import java.util.Set;

public class PropertyConstants {

    public static final String LOG_EVENT_STEP_ID = "-999";

    public static final String AUTH_USERNAMETOKEN_USERNAME = "auth.token.username";
    public static final String AUTH_USERNAMETOKEN_PASSWORD = "auth.token.password";
    public static final String AUTH_USERNAMETOKEN_PASSWORDTYPE = "auth.token.password.type";
    public static final String AUTH_USERNAMETOKEN_PASSWORDTYPE_VALUE_TEXT = "text";
    public static final String AUTH_USERNAMETOKEN_PASSWORDTYPE_VALUE_DIGEST = "digest";
    public static final String AUTH_BASIC_USERNAME = "auth.basic.username";
    public static final String AUTH_BASIC_PASSWORD = "auth.basic.password";
    public static final String AUTH_HEADER_NAME = "auth.header.name";
    public static final String AUTH_HEADER_VALUE = "auth.header.value";

    public static final String TEST_SESSION_ID = "TEST_SESSION_ID";
    public static final String TEST_CASE_ID = "TEST_CASE_ID";
    public static final String TEST_STEP_ID = "TEST_STEP_ID";
    /**
     * The locale (language) of the test session. Used as a session setting and as a property of calls to test services.
     */
    public static final String LOCALE = "LOCALE";

    public static final String TEST_SERVICE_CALLBACKS_SOAP_ENABLED = "TEST_SERVICE_CALLBACKS_SOAP_ENABLED";
    public static final String TEST_SERVICE_CALLBACKS_REST_ENABLED = "TEST_SERVICE_CALLBACKS_REST_ENABLED";
    public static final String TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED = "TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED";
    public static final String TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL = "TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL";

    public static final String TEST_SERVICE_API_TYPE = "TEST_SERVICE_API_TYPE";
    public static final String TEST_SERVICE_API_TYPE_SOAP = "SOAP";
    public static final String TEST_SERVICE_API_TYPE_REST = "REST";
    public static final String TEST_SERVICE_API_KEY = "TEST_SERVICE_API_KEY";

    public static final String ACTOR_MAP = "ACTOR";
    public static final String DOMAIN_MAP = "DOMAIN";
    public static final String ORGANISATION_MAP = "ORGANISATION";
    public static final String SYSTEM_MAP = "SYSTEM";
    public static final String SESSION_MAP = "SESSION";

    public static final String ACTOR_CONFIG_DOMAIN = "com.gitb.DOMAIN";
    public static final String ACTOR_CONFIG_ORGANISATION = "com.gitb.ORGANISATION";
    public static final String ACTOR_CONFIG_SYSTEM = "com.gitb.SYSTEM";
    public static final String ACTOR_CONFIG_TEST_SERVICE = "com.gitb.TEST_SERVICE";
    public static final String ACTOR_CONFIG_VARIABLES = "com.gitb.VARIABLES";
    public static final String ACTOR_CONFIG_SETTINGS = "com.gitb.SETTINGS";
    public static final char ACTOR_CONFIG_TEST_SERVICE_SEPARATOR = '|';

    /**
     * The map containing the success flags for each executed step.
     */
    public static final String STEP_SUCCESS_MAP = "STEP_SUCCESS";

    /**
     * The map containing the status values for all steps.
     */
    public static final String STEP_STATUS_MAP = "STEP_STATUS";

    /**
     * The map containing the path identifiers for the TAR step reports.
     */
    public static final String STEP_REPORT_MAP = "com.gitb.STEP_REPORT";

    /**
     * The scope variable holding the overall result of the test session.
     */
    public static final String TEST_SUCCESS = "TEST_SUCCESS";

    public static final String SESSION_MAP_TEST_SESSION_ID = "sessionId";
    public static final String SESSION_MAP_TEST_CASE_ID = "testCaseId";
    public static final String SESSION_MAP_TEST_ENGINE_VERSION = "testEngineVersion";
    public static final String SESSION_MAP_LOCALE = "locale";

    public static final String SYSTEM_MAP_API_KEY = "apiKey";

    /*
     * The keys of the metadata tokens ("key=value" pairs separated with ";") of report items (AnyContent), through which the
     * test engine passes presentation hints to the UI and to the PDF reports.
     */
    public static final String REPORT_METADATA_LEVEL = "level";
    public static final String REPORT_METADATA_SANITIZED = "sanitized";
    public static final String REPORT_METADATA_SHOW_CONTROLS = "showControls";
    public static final String REPORT_METADATA_FORCE_DISPLAY = "forceDisplay";
    /**
     * Set to "true" for content to display inline in PDF reports.
     */
    public static final String REPORT_METADATA_REPORT_INLINE = "reportInline";
    public static final String REPORT_METADATA_REPORT_INLINE_MAX_WIDTH = "reportInlineMaxWidth";
    public static final String REPORT_METADATA_REPORT_INLINE_MAX_HEIGHT = "reportInlineMaxHeight";
    public static final String REPORT_METADATA_REPORT_INLINE_MAX_LINES = "reportInlineMaxLines";

    private static final Set<String> BUILT_IN_PROPERTIES = Set.of(ACTOR_MAP, DOMAIN_MAP, ORGANISATION_MAP, SYSTEM_MAP, SESSION_MAP, STEP_STATUS_MAP, STEP_SUCCESS_MAP, TEST_SUCCESS);

    public static boolean isBuiltInProperty(String name) {
        return name != null && BUILT_IN_PROPERTIES.contains(name);
    }
}
