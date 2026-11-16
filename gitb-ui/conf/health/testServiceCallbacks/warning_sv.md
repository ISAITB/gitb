Återanrop från [anpassade testtjänster](https://www.itb.ec.europa.eu/docs/services/latest/) är **aktiverade** men utan krav på giltiga **API-nycklar**. Sådana återanrop görs under testsessioner för att:

- Meddela testmotorn att slutföra väntande `receive`-steg (eller `interact`-steg med hanterare).
- Skicka meddelanden som ska läggas till i **testsessionens logg**.

Den aktuella konfigurationen innebär att:

- REST-återanrop är %s.
- SOAP-återanrop är %s.
- Testtjänster krävs inte att ange en giltig API-nyckel för att göra återanrop.

Eftersom instansen körs i **produktionsläge** anses detta vara en potentiell sårbarhet som bör åtgärdas.

#### Vad är konsekvensen?

När API:erna för återanrop för testtjänster är aktiverade men API-nycklar inte krävs, kan en extern tjänst skicka en notis för varje aktiv testsession så länge den känner till testsessionens identifierare. Även om specifika testsessioner inte påverkas kommer testmotorn dessutom att bearbeta inkommande förfrågningar på sina API:er för återanrop innan de avvisas, vilket leder till onödig resursanvändning.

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
