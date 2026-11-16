Callbacks fra [tilpassede testtjenester](https://www.itb.ec.europa.eu/docs/services/latest/) er **deaktiveret**. Sådanne callbacks ville under testsessioner blive foretaget for at:

- Underrette testmotoren om at fuldføre ventende `receive`-trin (eller `interact`-trin med håndtering).
- Sende meddelelser, der skal tilføjes til **loggen for testsessionen**.

#### Hvordan administreres indstillinger for callbacks?

For at se og administrere indstillinger for callbacks fra testtjenester gås til [skærmen for systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativt kan callbacks også administreres via miljøvariabler for komponenten `gitb-ui` som følger:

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
  ...
```

Yderligere oplysninger om de tilgængelige miljøvariabler findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
