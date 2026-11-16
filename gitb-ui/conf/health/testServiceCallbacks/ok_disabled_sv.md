Återanrop från [anpassade testtjänster](https://www.itb.ec.europa.eu/docs/services/latest/) är **inaktiverade**. Sådana återanrop skulle göras under testsessioner för att:

- Meddela testmotorn att slutföra väntande `receive`-steg (eller `interact`-steg med hanterare).
- Skicka meddelanden som ska läggas till i **testsessionens logg**.

#### Hur hanteras inställningarna för återanrop?

För att visa och hantera inställningarna för återanrop från testtjänster, gå till [skärmen för systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativt kan återanrop hanteras via miljövariabler för komponenten `gitb-ui` enligt följande:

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

Mer information om tillgängliga miljövariabler finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
