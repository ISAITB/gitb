Callbacks fra [tilpassede testtjenester](https://www.itb.ec.europa.eu/docs/services/latest/) er **aktiveret**, men uden krav om, at gyldige **API-nøgler** angives. Sådanne callbacks foretages under testsessioner for at:

- Underrette testmotoren om at fuldføre ventende `receive`-trin (eller `interact`-trin med håndtering).
- Sende meddelelser, der skal tilføjes til **loggen for testsessionen**.

Den aktuelle konfiguration betyder, at:

- REST-callbacks er %s.
- SOAP-callbacks er %s.
- Testtjenester behøver ikke at angive en gyldig API-nøgle for at foretage callbacks.

At API-nøgler er deaktiveret, er en forventet indstilling, da Test Bed kører i **udviklingstilstand**. For en produktionsinstallation anbefales det kraftigt, men ikke obligatorisk, at deaktivere ubrugte callback-API'er og kræve API-nøgler, hvis der forventes callbacks.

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
