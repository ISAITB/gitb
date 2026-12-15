Callbacks from [custom test services](https://www.itb.ec.europa.eu/docs/services/latest/) are **enabled** with **API keys** set as **optional**. Such callbacks are made during test sessions to:

- Notify the test engine to complete pending `receive` steps (or handler-enabled `interact` steps).
- Send messages to add to the **test session log**.

The current configuration means that:

- REST callbacks are %s.
- SOAP callbacks are %s.
- Test services may include the `ITB-API-KEY` HTTP header with their API key to make callbacks. If provided, the API key is verified and the callback is rejected if it is invalid. If no API key is provided the callback is still accepted.

This is a **transitional phase** intended to allow existing test services to be updated gradually to provide their API key.

#### What is the impact?

While API keys are optional, an external service could send a notification for any active test session as long as it knows its test session identifier. For this reason this setting should be considered temporary.

Callbacks that are accepted without an API key are reported as warnings in the **test engine log** (once per test session and caller), allowing you to identify the services that still need to be updated. These are not included in the test session logs.

#### How to complete the transition?

Once all test services provide their API key, disable the **API keys are optional** option so that API keys are required for all callbacks. You can view and manage test service callback settings in the [system administration screen](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternatively you can also manage callbacks through environment variables set on the `gitb-ui` component as follows:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

More information regarding the available environment variables is available in the [production installation guide](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
