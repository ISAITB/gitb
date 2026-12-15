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

export class Constants {

  public static readonly MAX_PROVIDE_INPUT_FILES = 10;
  public static readonly MAX_PROVIDE_INPUT_VALUES = 10;

	public static readonly THEME_CSS_LINK_ID = "themeCssLink"
	public static readonly THEME_FAVICON_LINK_ID = "themeFaviconLink"

  public static readonly TABLE_PAGE_SIZE = 10
	public static readonly DEFAULT_COMMUNITY_ID = 0
	public static readonly TOOLTIP_DELAY = 500
  public static readonly SUPPORTED_PAGE_SIZES: number[] = [10, 25, 50, 100]
  public static readonly PREPARE_FOR_SHUTDOWN_ERROR_CODE = "402"

  public static readonly TOKEN_COOKIE_EXPIRE = 2592000000 // 1 month in millis
	public static readonly ACCESS_TOKEN_COOKIE_KEY = 'tat'

	public static readonly TEST_ENGINE_ACTOR_ID = 'com.gitb.TestEngine'
	public static readonly TESTER_ACTOR_ID = 'com.gitb.Operator'
	public static readonly ADMINISTRATOR_ACTOR_ID = 'com.gitb.Administrator'

  public static readonly SESSION_DATA = {
    VIEW_RETURN: 'viewReturn',
    CACHED_TAGS_DOMAIN_ID: 'cachedTagsDomainId',
    CACHED_TAGS_DOMAIN_VALUE: 'cachedTagsDomainValue',
    CACHED_TAGS_COMMUNITY_ID: 'cachedTagsCommunityId',
    CACHED_TAGS_COMMUNITY_VALUE: 'cachedTagsCommunityValue'
  }

  public static readonly BUTTON_ICON = {
    ACTIONS: 'fa-solid fa-bars',
    ACTIVATE: 'fa-solid fa-circle-check',
    ACTIVE: 'fa-solid fa-toggle-on',
    ACTOR: 'fa-solid fa-circle-user',
    ALL: 'fa-solid fa-check-double',
    API_KEY: 'fa-solid fa-key',
    ARCHIVE: 'fa-solid fa-box-archive',
    BACK: 'fa-solid fa-arrow-left',
    CANCEL: 'fa-solid fa-xmark',
    CLIPBOARD: 'fa-solid fa-clipboard',
    COLLAPSE: 'fa-solid fa-angles-up',
    COLLAPSE_CIRCLE: 'fa-solid fa-chevron-circle-down',
    COLUMNS: 'fa-solid fa-table-columns',
    COMMENT: 'fa-solid fa-comment',
    COMMUNITY: 'fa-solid fa-people-group',
    COMMUNITY_MANAGEMENT: 'fa-solid fa-people-group',
    CONFIGURATION_PROPERTIES: 'fa-solid fa-sliders',
    CONFORMANCE_CERTIFICATE: 'fa-solid fa-award',
    CONFORMANCE_DASHBOARD: 'fa-solid fa-gauge-simple-high',
    CONFORMANCE_STATEMENT: 'fa-solid fa-award',
    CONFIRM: 'fa-solid fa-check',
    COPY: 'fa-solid fa-clone',
    COPY_LINK: 'fa-solid fa-link',
    CUSTOM_CONTENT: 'fa-solid fa-object-group',
    CUSTOM_TEST_SERVICES: 'fa-solid fa-gears',
    DATE: 'fa-solid fa-calendar',
    DEFAULT: 'fa-solid fa-star',
    DELETE: 'fa-solid fa-trash',
    DISABLED: 'fa-solid fa-ban',
    DOCUMENTATION: 'fa-solid fa-info-circle',
    DOMAIN: 'fa-solid fa-sitemap',
    DOWNLOAD: 'fa-solid fa-download',
    DISCONNECT: 'fa-solid fa-power-off',
    EDIT: 'fa-solid fa-pencil',
    ENABLED: 'fa-solid fa-circle-check',
    ERROR_TEMPLATE: 'fa-solid fa-bug',
    EXECUTE: 'fa-solid fa-play',
    EXECUTION_OPTIONS: 'fa-solid fa-cog',
    EXPAND: 'fa-solid fa-angles-down',
    EXPAND_CIRCLE: 'fa-solid fa-chevron-circle-right',
    FILE_OPEN: 'fa-solid fa-folder-open',
    FILTER: 'fa-solid fa-filter',
    FILTER_CLEAR: 'fa-solid fa-filter-circle-xmark',
    FLAG: 'fa-solid fa-flag',
    GO: 'fa-solid fa-arrow-right',
    GO_IN_NEW_TAB: 'fa-solid fa-arrow-up-right-from-square',
    HEALTH_DASHBOARD: 'fa-solid fa-heart-pulse',
    HELP: 'fa-solid fa-question-circle',
    HIDE: 'fa-solid fa-eye-slash',
    IN_EXPORTS: 'fa-solid fa-file-csv',
    LABELS: 'fa-solid fa-tag',
    LANDING_PAGE: 'fa-solid fa-house',
    LEGAL_NOTICE: 'fa-solid fa-scale-balanced',
    LINK_ACCOUNT: 'fa-solid fa-user-plus',
    LOGIN: 'fa-solid fa-arrow-right-to-bracket',
    LANGUAGE: 'fa-solid fa-globe',
    LOGOUT: 'fa-solid fa-power-off',
    MANAGE_TESTS: 'fa-solid fa-award',
    MAXIMIZE: 'fa-solid fa-up-right-and-down-left-from-center',
    MERGE: 'fa-solid fa-code-merge',
    MESSAGE: 'fa-solid fa-envelope',
    MESSAGE_IMPORTANT: 'fa-solid fa-exclamation',
    MESSAGE_NEW: 'fa-solid fa-pen-to-square',
    MESSAGE_READ: 'fa-solid fa-envelope-open',
    MESSAGE_UNREAD: 'fa-solid fa-envelope',
    MESSAGING_SERVICE: 'fa-solid fa-paper-plane',
    MINIMIZE: 'fa-solid fa-down-left-and-up-right-to-center',
    MY_SESSION_DASHBOARD: 'fa-regular fa-rectangle-list',
    MORE: 'fa-solid fa-plus-circle',
    MOVE: 'fa-solid fa-arrow-right',
    NEW: 'fa-solid fa-plus',
    NEXT: 'fa-solid fa-arrow-right',
    NONE: 'fa-regular fa-square',
    NOT_IN_TESTS: 'fa-solid fa-ban',
    OPTIONAL: 'fa-regular fa-circle',
    ORGANISATION: 'fa-solid fa-building',
    PASSWORD: 'fa-solid fa-key',
    PENDING: 'fa-solid fa-spinner fa-spin-override fa-lg',
    PENDING_SMALL: 'fa-solid fa-spinner fa-spin-override',
    PLAY: 'fa-solid fa-play',
    PRETTY_PRINT: 'fa-solid fa-indent',
    PREVIEW: 'fa-solid fa-magnifying-glass',
    PROCESS: 'fa-solid fa-gear',
    PROCESSING_SERVICE: 'fa-solid fa-gear',
    PROFILE: 'fa-solid fa-user-pen',
    REMOVE: 'fa-solid fa-minus',
    REORDER: 'fa-solid fa-arrows-up-down',
    REPLY: 'fa-solid fa-reply',
    REQUIRED: 'fa-regular fa-circle-dot',
    RESET: 'fa-solid fa-arrows-rotate',
    RESOURCE: 'fa-solid fa-image',
    REPLACE: 'fa-solid fa-arrow-right-arrow-left',
    REPORT: 'fa-solid fa-file-lines',
    REPORT_CSV: 'fa-solid fa-file-csv',
    REPORT_PDF: 'fa-solid fa-file-pdf',
    REPORT_XML: 'fa-solid fa-file-code',
    REPORT_ZIP: 'fa-solid fa-file-zipper',
    SAVE: 'fa-solid fa-floppy-disk',
    SEVERITY_ERROR: 'fa-solid fa-times-circle',
    SEVERITY_INFO: 'fa-solid fa-info-circle',
    SEVERITY_WARNING: 'fa-solid fa-warning',
    SEVERITY_DEBUG: 'fa-solid fa-bug',
    SELECT: 'fa-regular fa-square-check',
    SELF_REGISTRATION: 'fa-solid fa-user-plus',
    SHARED: 'fa-solid fa-share-nodes',
    SEND: 'fa-solid fa-paper-plane',
    SESSION_DASHBOARD: 'fa-solid fa-rectangle-list',
    SHOW: 'fa-solid fa-eye',
    SIGNATURE: 'fa-solid fa-file-signature',
    SKIP: 'fa-solid fa-ban',
    SNAPSHOT: 'fa-solid fa-flag',
    SORT: 'fa-solid fa-sort',
    SORT_ASCENDING: 'fa-solid fa-caret-up',
    SORT_DESCENDING: 'fa-solid fa-caret-down',
    SPECIFICATION: 'fa-solid fa-list-check',
    STOP: 'fa-solid fa-stop',
    SYSTEM: 'fa-solid fa-cube',
    SYSTEM_ADMINISTRATION: 'fa-solid fa-gear',
    TAIL: 'fa-solid fa-arrow-down-wide-short',
    TEMPLATE: 'fa-solid fa-layer-group',
    TEST: 'fa-solid fa-circle-check',
    TEST_CASE: 'fa-solid fa-list-ul',
    TEST_SERVICE: 'fa-solid fa-play',
    TEST_SUITE: 'fa-solid fa-box-archive',
    THEME: 'fa-solid fa-palette',
    TIME: 'fa-solid fa-clock',
    TODAY: 'fa-solid fa-calendar-day',
    TRANSLATE: 'fa-solid fa-globe',
    TRIGGER: 'fa-solid fa-bolt',
    UNFLAGGED: 'fa-solid fa-ban',
    UNGROUP: 'fa-solid fa-arrow-up-from-bracket',
    USER: 'fa-solid fa-user',
    USER_ADMIN: 'fa-solid fa-user-shield',
    VALIDATION_SERVICE: 'fa-solid fa-award',
    VIEW: 'fa-solid fa-magnifying-glass',
    VIEW_INTERACTIONS: 'fa-solid fa-user',
    VIEW_LOG: 'fa-solid fa-file-lines',
    UNLINK_ACCOUNT: 'fa-solid fa-user-minus',
    UPLOAD: 'fa-solid fa-upload',
    WAITING: 'fa-solid fa-hourglass'
  }

	public static readonly EMBEDDING_METHOD = {
		BASE64: 'BASE64',
		STRING: 'STRING',
		URI: 'URI'
	}

	public static readonly FILTER_TYPE = {
		DOMAIN: 'domain',
		SPECIFICATION: 'specification',
		ACTOR: 'actor',
		TEST_SUITE: 'test_suite',
		TEST_CASE: 'test_case',
		COMMUNITY: 'community',
		ORGANISATION: 'organisation',
		SYSTEM: 'system',
		RESULT: 'result',
		START_TIME: 'start_time',
		END_TIME: 'end_time',
		SESSION: 'session',
		COMMENTS: 'comments',
		ORGANISATION_PROPERTY: 'org_property',
		SYSTEM_PROPERTY: 'sys_property',
		SPECIFICATION_GROUP: 'specification_group',
		FLAG: 'flag',
	}

	public static readonly ORDER = {
		ASC: 'asc',
		DESC: 'desc'
	}

    public static readonly USER_ROLE = {
		VENDOR_ADMIN: 1,
		VENDOR_USER : 2,
		DOMAIN_USER : 3,
		SYSTEM_ADMIN: 4,
		COMMUNITY_ADMIN: 5
    }

	// Mirrors models.Enums.MessageTargetType (gitb-ui backend) - values must stay in the same order.
	public static readonly MESSAGE_TARGET_TYPE = {
		OWN_ORGANISATION: 1,
		COMMUNITY_ADMIN: 2,
		TESTBED_ADMIN: 3,
		ALL_COMMUNITY_MEMBERS: 4,
		ORGANISATION: 5,
		ALL_COMMUNITY_ADMINS: 6,
		ALL_ORGANISATIONS: 7,
		ALL_USERS: 8,
    ALL_COMMUNITY_USERS: 9
	}

	// Mirrors models.Enums.UserJobStatus (gitb-ui backend) - values must stay in the same order.
	public static readonly USER_JOB_STATUS = {
		QUEUED: 1,
		RUNNING: 2,
		COMPLETED: 3,
		FAILED: 4
	}

	public static readonly LABEL_TYPE = {
		DOMAIN: 1,
		SPECIFICATION: 2,
		ACTOR: 3,
		ENDPOINT: 4,
		ORGANISATION: 5,
		SYSTEM: 6,
		SPECIFICATION_IN_GROUP: 7,
		SPECIFICATION_GROUP: 8
  }

	/**
	 * The name of each label type, used to build translation keys (label.[name].singular, label.[name].plural,
	 * label.type.[name]) and the automatic message parameters ({name}, {nameLower},
	 * {names}, {namesLower}).
	 */
	public static readonly LABEL_TYPE_KEY: {[key: number]: string} = {
		1: 'domain',
		2: 'specification',
		3: 'actor',
		4: 'endpoint',
		5: 'organisation',
		6: 'system',
		7: 'specificationInGroup',
		8: 'specificationGroup'
	}

	public static readonly SELF_REGISTRATION_TYPE = {
		NOT_SUPPORTED: 1,
		PUBLIC_LISTING: 2,
		PUBLIC_LISTING_WITH_TOKEN: 3,
		TOKEN: 4
	}

	public static readonly SELF_REGISTRATION_RESTRICTION = {
		NO_RESTRICTION: 1,
		USER_EMAIL: 2,
		USER_EMAIL_DOMAIN: 3
	}

	public static readonly LOGIN_OPTION = {
		NONE: "none",
		REGISTER: "register",
    REGISTER_INTERNAL: "register_internal", // In case the user is already authenticated
		DEMO: "demo",
		MIGRATE: "migrate",
		LINK_ACCOUNT: "link",
    LINK_ACCOUNT_INTERNAL: "link_internal", // In case the user is already authenticated
		FORCE_CHOICE: "force"
	}

  public static readonly DISPLAY_STATE_KEY_PREFIX: string = "state|";
  public static readonly DISPLAY_STATE_KEY = {
    CONFORMANCE_STATEMENT: "ConformanceStatement",
    CONFORMANCE_STATEMENTS: "ConformanceStatements",
    CONFORMANCE_STATEMENTS_LIST: "ConformanceStatementsList",
    CONFORMANCE_DASHBOARD: "ConformanceDashboard",
    CONFORMANCE_DASHBOARD_LIST: "ConformanceDashboardList",
    SESSION_DASHBOARD: "SessionDashboard",
    ORGANISATION_TESTS: "OrganisationTests",
    COMMUNITY_ORGANISATIONS: "CommunityOrganisations",
    DOMAIN_SPECIFICATIONS: "DomainSpecifications",
    DOMAIN_SHARED_TEST_SUITES: "DomainSharedTestSuites",
    SPECIFICATION_TEST_SUITES: "SpecificationTestSuites",
    SPECIFICATION_ACTORS: "SpecificationActors",
    TEST_SUITE_TEST_CASES: "TestSuiteTestCases",
    DOMAINS: "Domains",
    COMMUNITIES: "Communities"
  }

	public static readonly PLACEHOLDER__ERROR_DESCRIPTION = "$ERROR_DESCRIPTION"
	public static readonly PLACEHOLDER__ERROR_ID = "$ERROR_ID"
	public static readonly PLACEHOLDER__ORGANISATION = "$ORGANISATION"
	public static readonly PLACEHOLDER__SYSTEM = "$SYSTEM"
	public static readonly PLACEHOLDER__SPECIFICATION = "$SPECIFICATION"
	public static readonly PLACEHOLDER__SPECIFICATION_GROUP = "$SPECIFICATION_GROUP"
	public static readonly PLACEHOLDER__SPECIFICATION_GROUP_OPTION = "$SPECIFICATION_GROUP_OPTION"
	public static readonly PLACEHOLDER__ACTOR = "$ACTOR"
	public static readonly PLACEHOLDER__DOMAIN = "$DOMAIN"
	public static readonly PLACEHOLDER__BADGE = "$BADGE"
	public static readonly PLACEHOLDER__BADGES = "$BADGES"
  public static readonly PLACEHOLDER__LAST_UPDATE_DATE = "$LAST_UPDATE_DATE"
  public static readonly PLACEHOLDER__REPORT_DATE = "$REPORT_DATE"
  public static readonly PLACEHOLDER__SNAPSHOT = "$SNAPSHOT"
  public static readonly PLACEHOLDER__PAGE_BREAK = "$PAGE_BREAK"

	public static readonly TEST_STATUS = {
		UNKNOWN: null,
		PROCESSING : 0,
		SKIPPED : 1,
		WAITING : 2,
		ERROR : 3,
		WARNING: 4,
		COMPLETED: 5
	}

	public static readonly TEST_CASE_STATUS = {
		READY: 0,
		PROCESSING: 1,
		PENDING : 2,
		ERROR : 3,
		COMPLETED: 4,
		STOPPED: 5,
		CONFIGURING: 6
	}

	public static readonly TEST_CASE_RESULT = {
		SUCCESS : "SUCCESS",
		FAILURE : "FAILURE",
		UNDEFINED : "UNDEFINED",
		WARNING : "WARNING"
	}

	// The value of the conformance statement status filter through which archived statements are requested.
	public static readonly ARCHIVED_STATUS = "ARCHIVED"

	public static readonly STATUS = {
		NONE: 0,
		PENDING: 1,
		FINISHED: 2
	}

	public static readonly REPORT_OPTION_CHOICE = {
		CERTIFICATE: 1,
		REPORT: 2,
		DETAILED_REPORT: 3
	}

	public static readonly MERGE_OPERATION = {
		MERGE_ORGANISATIONS: 'merge_organisations',
		MERGE_SYSTEMS: 'merge_systems',
		MOVE_SYSTEMS: 'move_systems'
	}

	public static readonly MERGE_SYSTEM_ACTION = {
		KEEP: 'keep',
		MOVE: 'move',
		MERGE: 'merge',
		DELETE: 'delete'
	}

	public static readonly CREATE_ACCOUNT_OPTION = {
		LINK: 1,
		SELF_REGISTER: 2,
		MIGRATE: 3
	}

	public static readonly DISCONNECT_ROLE_OPTION = {
		CURRENT_PARTIAL: 1,
		CURRENT_FULL: 2,
		ALL: 3
	}

	public static readonly ERROR_CODES = {
		INVALID_CREDENTIALS: 104
	}

	public static readonly TRIGGER_SERVICE_TYPE = {
		GITB: 1,
		JSON: 2,
    GITB_REST: 3
	}

	public static readonly TRIGGER_EVENT_TYPE = {
		ORGANISATION_CREATED: 1,
		SYSTEM_CREATED: 2,
		CONFORMANCE_STATEMENT_CREATED: 3,
		ORGANISATION_UPDATED: 4,
		SYSTEM_UPDATED: 5,
		CONFORMANCE_STATEMENT_UPDATED: 6,
		TEST_SESSION_SUCCEEDED: 7,
		TEST_SESSION_FAILED: 8,
		CONFORMANCE_STATEMENT_SUCCEEDED: 9,
		TEST_SESSION_STARTED: 10,
	}

	public static readonly TRIGGER_DATA_TYPE = {
		COMMUNITY: 1,
		ORGANISATION: 2,
		SYSTEM: 3,
		SPECIFICATION: 4,
		ACTOR: 5,
		ORGANISATION_PARAMETER: 6,
		SYSTEM_PARAMETER: 7,
		DOMAIN_PARAMETER: 8,
		TEST_SESSION: 9,
		STATEMENT_PARAMETER: 10,
		TEST_REPORT: 11
	}

	public static readonly IMPORT_ITEM_TYPE = {
		DOMAIN: 1,
		DOMAIN_PARAMETER: 2,
		SPECIFICATION: 3,
		ACTOR: 4,
		ENDPOINT: 5,
		ENDPOINT_PARAMETER: 6,
		TEST_SUITE: 7,
		COMMUNITY: 8,
		ADMINISTRATOR: 9,
		CUSTOM_LABEL: 10,
		ORGANISATION_PROPERTY: 11,
		SYSTEM_PROPERTY: 12,
		LANDING_PAGE: 13,
		LEGAL_NOTICE: 14,
		ERROR_TEMPLATE: 15,
		ORGANISATION: 16,
		ORGANISATION_USER: 17,
		ORGANISATION_PROPERTY_VALUE: 18,
		SYSTEM: 19,
		SYSTEM_PROPERTY_VALUE: 20,
		STATEMENT: 21,
		STATEMENT_CONFIGURATION: 22,
		TRIGGER: 23,
		RESOURCE: 24,
		SPECIFICATION_GROUP: 25,
		SYSTEM_SETTINGS: 26,
		THEME: 27,
		DEFAULT_LANDING_PAGE: 28,
		DEFAULT_LEGAL_NOTICE: 29,
		DEFAULT_ERROR_TEMPLATE: 30,
		SYSTEM_ADMINISTRATOR: 31,
		SYSTEM_CONFIGURATION: 32,
    SYSTEM_RESOURCE: 33,
    TEST_SERVICE: 34,
    TEST_FLAG: 35,
    TRANSLATION_OVERRIDE: 36
	}

	public static readonly IMPORT_ITEM_MATCH = {
		ARCHIVE_ONLY: 1,
		BOTH: 2,
		DB_ONLY: 3
	}

	public static readonly IMPORT_ITEM_CHOICE = {
		SKIP: 1,
		SKIP_PROCESS_CHILDREN: 2,
		SKIP_DUE_TO_PARENT: 3,
		PROCEED: 4
	}

	public static readonly OPERATION = {
		UPDATE: 1,
		ADD: 2,
		DELETE: 3
	}

	public static readonly TAB = {
		DOMAIN: {
			SPECIFICATIONS: 0,
			TEST_SUITES: 1,
			PARAMETERS: 2,
      TEST_SERVICES: 3
		},
		SPECIFICATION: {
			TEST_SUITES: 0,
			ACTORS: 1
		},
    TEST_SUITE: {
      TEST_CASES: 0,
      SPECIFICATIONS: 1
    },
    ACTOR: {
      PARAMETERS: 0
    },
    ENDPOINT: {
      PARAMETERS: 0
    },
    COMMUNITY: {
      ORGANISATIONS: 0,
      ADMINISTRATORS: 1,
      CUSTOM_CONTENT: 2,
      TRIGGERS: 3,
      RESOURCES: 4,
      TEST_FLAGS: 5
    },
    ORGANISATION: {
      SYSTEMS: 0,
      USERS: 1,
      API_KEYS: 2
    },
    SYSTEM_ADMINISTRATION: {
      ADMINISTRATORS: 0,
      CUSTOM_CONTENT: 1,
      THEMES: 2,
      RESOURCES: 3
    },
    CONFORMANCE_STATEMENT: {
      TESTS: 0,
      CONFIGURATION: 1
    }
	}

	public static readonly TEST_CASE_UPLOAD_MATCH = {
		IN_ARCHIVE_ONLY: 1,
		IN_DB_ONLY: 2,
		IN_ARCHIVE_AND_DB : 3
	}

	public static readonly TEST_SUITE_SOURCE = {
		DISK: 1,
		URI: 2
	}

	public static readonly CONFORMANCE_STATEMENT_ITEM_TYPE = {
		DOMAIN: 1,
		SPECIFICATION_GROUP: 2,
		SPECIFICATION: 3,
		ACTOR: 4
	}

	public static readonly NAVIGATION_QUERY_PARAM = {
		TEST_SESSION_ID: 'session',
		TEST_SESSION_TO_EXPAND: 'expand',
		SPECIFICATION_GROUP_ID: 'group',
		VIEW_PROPERTIES: 'viewProperties',
    COMMUNITY_ID: 'community',
    ORGANISATION_ID: 'organisation',
		SYSTEM_ID: 'system',
		TEST_CASE_ID: 'tc',
		TEST_SUITE_ID: 'ts',
		COPY: 'copy',
		COPY_DEFAULT: 'copyDefault',
		SNAPSHOT_ID: 'snapshot',
    TAB: 'tab'
	}

	public static readonly NAVIGATION_PATH_PARAM = {
		DOMAIN_ID: 'domain_id',
		SPECIFICATION_GROUP_ID: 'group_id',
		SPECIFICATION_ID: 'spec_id',
		ACTOR_ID: 'actor_id',
		ENDPOINT_ID: 'endpoint_id',
		TEST_SUITE_ID: 'testsuite_id',
		TEST_CASE_ID: 'testcase_id',
		COMMUNITY_ID: 'community_id',
		ORGANISATION_ID: 'org_id',
		SYSTEM_ID: 'sys_id',
		USER_ID: 'user_id',
		LANDING_PAGE_ID: 'page_id',
		LEGAL_NOTICE_ID: 'notice_id',
		ERROR_TEMPLATE_ID: 'template_id',
		TRIGGER_ID: 'trigger_id',
		THEME_ID: 'theme_id',
		SNAPSHOT_ID: 'snapshot_id',
		SNAPSHOT_LABEL: 'snapshot_label',
		TAB: 'snapshot_id'
	}

  public static readonly NAVIGATION_DATA = {
    IMPLICIT_COMMUNITY_ID: 'implicitCommunityId'
  }

	/** The entries of the system administration page's settings list (also the value of its "setting" query parameter). */
	public static readonly SYSTEM_SETTINGS_ENTRY = {
		ADMINISTRATORS: 'administrators',
		DEMO_ACCOUNT: 'demoAccount',
		RETENTION: 'retention',
		SELF_REGISTRATION: 'selfRegistration',
		CUSTOM_CONTENT: 'customContent',
		WELCOME_PAGE: 'welcomePage',
		LANGUAGE_SETTINGS: 'languageSettings',
		REPORT_SETTINGS: 'reportSettings',
		RESOURCES: 'resources',
		THEMES: 'themes',
		USAGE_TIPS: 'usageTips',
		EMAIL_SETTINGS: 'emailSettings',
		REST_API: 'restApi',
		SOFTWARE_CHECK: 'softwareCheck',
		TEST_SERVICE_CALLBACKS: 'testServiceCallbacks',
		STARTUP_WIZARD: 'startupWizard',
		SESSION_TIMEOUTS: 'sessionTimeouts'
	}

	/** The groups of the entries of the system administration page's settings list. */
	public static readonly SYSTEM_SETTINGS_GROUP = {
		ACCESS: 'access',
		CONTENT: 'content',
		INTEGRATIONS: 'integrations',
		OPERATION: 'operation'
	}

	/** The entries of the community report settings page's list (also the value of its "setting" query parameter). */
	public static readonly COMMUNITY_REPORT_ENTRY = {
		CONFORMANCE_STATEMENT_CERTIFICATE: 'conformanceStatementCertificate',
		CONFORMANCE_OVERVIEW_CERTIFICATE: 'conformanceOverviewCertificate',
		CONFORMANCE_STATEMENT_REPORT: 'conformanceStatementReport',
		CONFORMANCE_OVERVIEW_REPORT: 'conformanceOverviewReport',
		CONFORMANCE_STATEMENT_DOCUMENTATION: 'conformanceStatementDocumentation',
		TEST_SUITE_DOCUMENTATION: 'testSuiteDocumentation',
		TEST_CASE_DOCUMENTATION: 'testCaseDocumentation',
		TEST_CASE_REPORT: 'testCaseReport',
		TEST_STEP_REPORT: 'testStepReport',
		TEST_DATA_ARCHIVE: 'testDataArchive',
		ACTIVE_SESSIONS_EXPORT: 'activeSessionsExport',
		COMPLETED_SESSIONS_EXPORT: 'completedSessionsExport',
		CONFORMANCE_STATEMENTS_EXPORT: 'conformanceStatementsExport',
		DIGITAL_SIGNATURES: 'digitalSignatures'
	}

	/** The groups of the entries of the community report settings page's list. */
	public static readonly COMMUNITY_REPORT_GROUP = {
		CERTIFICATES: 'certificates',
		REPORTS: 'reports',
		EXPORTS: 'exports',
		GENERAL: 'general'
	}

	public static readonly SYSTEM_CONFIG = {
		SESSION_ALIVE_TIME: 'session_alive_time',
		REST_API_ENABLED: 'rest_api_enabled',
		REST_API_ADMIN_KEY: 'rest_api_admin_key',
    REST_API_DEVELOPMENT_KEY: 'rest_api_development_key',
    REST_API_RATE_LIMITS: 'rest_api_rate_limits',
		SELF_REGISTRATION_ENABLED: 'self_registration_enabled',
		DEMO_ACCOUNT: 'demo_account',
		WELCOME_MESSAGE: 'welcome',
    WELCOME_HIDDEN: 'welcome_hidden',
		ACCOUNT_RETENTION_PERIOD: 'account_retention_period',
		EMAIL_SETTINGS: 'email_settings',
    SOFTWARE_VERSION_CHECK: 'software_version_check',
    WELCOME_TEXTS: 'welcome_texts',
    STARTUP_WIZARD: 'startup_wizard',
    USAGE_TIPS: 'usage_tips',
    TEST_SERVICE_CALLBACKS: 'test_service_callbacks',
    REPORT_SETTINGS: 'report_settings',
    LANGUAGE_SETTINGS: 'language_settings'
	}

  public static readonly USAGE_TIP = {
    TEST_BED_ADMIN_CREATE_CONFORMANCE_STATEMENT: 1,
    TEST_BED_ADMIN_CREATE_SYSTEM: 2,
    TEST_BED_LANDING_PAGE: 3,
    TEST_BED_ADMIN_COMMUNITIES: 4,
    TEST_BED_ADMIN_DOMAINS: 5,
    HEALTH_DASHBOARD: 6,
    TEST_SERVICES: 7
  }

	public static readonly USER_SSO_STATUS = {
		NOT_MIGRATED: 1,
		NOT_LINKED: 2,
		LINKED: 3
	}

	public static readonly REPORT_TYPE = {
		CONFORMANCE_STATEMENT_REPORT: 1,
		CONFORMANCE_OVERVIEW_REPORT: 2,
		TEST_CASE_REPORT: 3,
		TEST_STEP_REPORT: 4,
		CONFORMANCE_STATEMENT_CERTIFICATE: 5,
		CONFORMANCE_OVERVIEW_CERTIFICATE: 6,
		CONFORMANCE_STATEMENT_DOCUMENTATION_REPORT: 7,
		TEST_SUITE_DOCUMENTATION_REPORT: 8,
		TEST_CASE_DOCUMENTATION_REPORT: 9,
		TEST_DATA_ARCHIVE: 10,
		ACTIVE_SESSIONS_EXPORT: 11,
		COMPLETED_SESSIONS_EXPORT: 12,
		CONFORMANCE_STATEMENTS_EXPORT: 13
	}

  public static readonly TRIGGER_FIRE_EXPRESSION_TYPE = {
    TEST_CASE_IDENTIFIER: 1,
    TEST_SUITE_IDENTIFIER: 2,
    ACTOR_IDENTIFIER: 3,
    SPECIFICATION_NAME: 4,
    SYSTEM_NAME: 5,
    ORGANISATION_NAME: 6
  }

	public static readonly FILTER_COMMAND = {
		TOGGLE: 1,
		CLEAR: 2,
		REFRESH: 3,
    HIDE_PENDING_INDICATOR: 4,
    CLEAR_WITHOUT_RELOAD: 5,
	}

  public static readonly TEST_FILTER = {
    SUCCEEDED: '0',
    FAILED: '1',
    INCOMPLETE: '2',
    OPTIONAL: '3',
    DISABLED: '4',
    UNTAGGED: '5'
  }

  public static readonly TEST_FILTER_TAG_KEY_PREFIX = 'tag:'

  public static readonly TEST_SERVICE_TYPE = {
    VALIDATION: 1,
    PROCESSING: 2,
    MESSAGING: 3
  }

  public static readonly TEST_SERVICE_API_TYPE = {
    SOAP: 1,
    REST: 2
  }

  public static readonly TEST_SERVICE_AUTH_TOKEN_PASSWORD_TYPE = {
    DIGEST: 1,
    TEXT: 2
  }

  public static readonly CUSTOM_CONTENT_TYPE = {
    LANDING_PAGE: 1,
    LEGAL_NOTICE: 2,
    ERROR_TEMPLATE: 3
  }

  public static readonly HOME_PAGE_TYPE = {
    LANDING_PAGE: 1,
    CONFORMANCE_DASHBOARD: 2
  }

	public static readonly PASSWORD_REGEX = /^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[\!\@\#\&\(\)\[\{\}\]\:\;\'\"\,\?\/\\\*\~\$\^\+\=\<\>\_\-]).{8,}$/
	public static readonly END_OF_TEST_STEP = "-1"
	public static readonly END_OF_TEST_STEP_EXTERNAL = "-2"
	public static readonly LOG_EVENT_TEST_STEP = "-999"
	public static readonly EMAIL_REGEX = /^(([^<>()[\]\\.,;:\s@\"]+(\.[^<>()[\]\\.,;:\s@\"]+)*)|(\".+\"))@((\[[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\])|(([a-zA-Z\-0-9]+\.)+[a-zA-Z]{2,}))$/
	public static readonly VARIABLE_NAME_REGEX = /^[a-zA-Z][a-zA-Z\-_\.0-9]*$/
	/** The prefix of the translation fields (by allowed value) of the labels of the allowed values of a property. */
	public static readonly ALLOWED_VALUE_TRANSLATION_PREFIX = 'allowedValue:'
	/** The prefixes of the translation fields (by tag name) of the names and descriptions of the tags of a test case. */
	public static readonly TAG_NAME_TRANSLATION_PREFIX = 'tagName:'
	public static readonly TAG_DESCRIPTION_TRANSLATION_PREFIX = 'tagDescription:'
	public static readonly LOG_LEVEL_REGEX = /^\[\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\] (DEBUG|ERROR|WARN|INFO) /
	public static readonly BADGE_PLACEHOLDER_REGEX = /(\$com\.gitb\.placeholder\.BadgeUrl\{[A-Z]+\|\-?\d+\|\-?\d+\|\-?\d+\|\-?\d+\})/g

}
