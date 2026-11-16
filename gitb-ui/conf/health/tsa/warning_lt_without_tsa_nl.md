De service voor betrouwbare tijdstempels is momenteel **uitgeschakeld**, maar de Test Bed is zo geconfigureerd dat PDF-handtekeningen gegevens voor langetermijnvalidatie bevatten (de omgevingsvariabele `SIGNATURE_LT_ENABLED` is op `true` ingesteld).

#### Wat is de impact?

Gegevens voor langetermijnvalidatie (certificaten en intrekkingsinformatie, wat leidt tot handtekeningen van het PAdES-niveau **B-LT**) kunnen alleen worden toegevoegd aan handtekeningen die een betrouwbaar tijdstempel bevatten. Omdat er geen tijdstempelservice is ingeschakeld, **wordt het geconfigureerde niveau B-LT niet bereikt**. PDF-rapporten die zijn geconfigureerd om digitale handtekeningen op te nemen, worden nog steeds gemaakt en ondertekend, maar alleen op het basisniveau **B-B** en zonder validatiegegevens. Digitale handtekeningen zijn optioneel, dus dit heeft geen enkele invloed op de werking van het Test Bed.

#### Hoe lost u dit op?

U kunt de service voor betrouwbare tijdstempels inschakelen of, als gegevens voor langetermijnvalidatie niet nodig zijn, `SIGNATURE_LT_ENABLED` op `false` zetten. De service voor betrouwbare tijdstempels wordt beheerd via omgevingsvariabelen. Om deze in te schakelen past u de configuratie van het onderdeel `gitb-ui` als volgt aan (uitgaande van het gebruik van Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Zet op true om de service in te schakelen.
     - TSA_SERVER_ENABLED = true
     # Het hostadres waarop de tijdstempelservice bereikbaar is voor gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Optioneel: de maximale wachttijd (in seconden) voor de tijdstempelservice (standaard 30).
     - TSA_SERVER_TIMEOUT = 30
     # Optioneel: zet op true als de tijdstempelservice authenticatie vereist (HTTP-basisauthenticatie).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Optioneel: de objectidentifier van het tijdstempelbeleid dat moet worden aangevraagd, als de service een specifiek beleid vereist.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Alleen `TSA_SERVER_ENABLED` en `TSA_SERVER_URL` zijn verplicht. De overige instellingen zijn optioneel en alleen nodig als uw tijdstempelservice ze vereist.

Meer informatie vindt u in de [sectie over tijdstempels](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
