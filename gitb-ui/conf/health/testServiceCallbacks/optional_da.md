Callbacks fra [brugerdefinerede testtjenester](https://www.itb.ec.europa.eu/docs/services/latest/) er **aktiveret**, og **API-nøgler** er **valgfri**. Sådanne callbacks sendes under testsessioner for at:

- underrette testmotoren om, at ventende `receive`-trin (eller `interact`-trin med handler) kan fuldføres.
- sende beskeder, der tilføjes til **testsessionens log**.

Den aktuelle konfiguration betyder, at:

- REST-callbacks er %s.
- SOAP-callbacks er %s.
- Testtjenester kan medsende HTTP-headeren `ITB-API-KEY` med deres API-nøgle, når de laver callbacks. Hvis en API-nøgle medsendes, kontrolleres den, og callbacket afvises, hvis den er ugyldig. Hvis der ikke medsendes en API-nøgle, accepteres callbacket stadig.

Dette er en **overgangsfase**, der gør det muligt at opdatere eksisterende testtjenester gradvist, så de medsender deres API-nøgle.

#### Hvad er konsekvensen?

Så længe API-nøgler er valgfri, kan en ekstern tjeneste sende en underretning for enhver aktiv testsession, så længe den kender dens identifikator. Denne indstilling bør derfor betragtes som midlertidig.

Callbacks, der accepteres uden API-nøgle, rapporteres som advarsler i **testmotorens log** (én gang pr. testsession og afsender). De medtages ikke i testsessionernes logs. Dermed kan du identificere de tjenester, der stadig skal opdateres.

#### Hvordan afslutter man overgangen?

Når alle testtjenester medsender deres API-nøgle, skal du deaktivere indstillingen **API-nøgler er valgfri**, så API-nøgler kræves for alle callbacks. Du kan se og administrere callback-indstillingerne for testtjenester på [skærmbilledet for systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativt kan du også administrere callbacks via miljøvariabler, der er angivet på komponenten `gitb-ui`, som følger:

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

Yderligere oplysninger om de tilgængelige miljøvariabler findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
