De service voor betrouwbare tijdstempels is momenteel **uitgeschakeld**. Dit is geen probleem, aangezien betrouwbare tijdstempels volledig optioneel zijn.

Het inschakelen van de service voegt betrouwbare tijdstempels toe aan alle gegenereerde PDF-rapporten, waaronder:
* Conformiteitsrapporten en -certificaten.
* Rapporten van testgevallen en teststappen.

Wanneer u in de **productiemodus** werkt, is het opnemen van betrouwbare tijdstempels als onderdeel van uw (optionele) handtekeningen een goede praktijk. Let op: tijdstempels en digitale handtekeningen als geheel zijn volledig optioneel, en het overslaan ervan heeft geen enkele invloed op de werking van het Test Bed.

#### Hoe schakelt u de service in?

De service voor betrouwbare tijdstempels wordt beheerd via omgevingsvariabelen. Om de service in te schakelen past u de configuratie van het onderdeel `gitb-ui` als volgt aan (uitgaande van het gebruik van Docker Compose):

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
     # Optioneel: de maximale tijd (in seconden) om op de tijdstempelservice te wachten (standaard 30).
     - TSA_SERVER_TIMEOUT = 30
     # Optioneel: zet op true als de tijdstempelservice authenticatie vereist (HTTP-basisauthenticatie).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Optioneel: de objectidentificatie van het tijdstempelbeleid dat moet worden aangevraagd, indien de service een specifiek beleid vereist.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Alleen `TSA_SERVER_ENABLED` en `TSA_SERVER_URL` zijn vereist. De overige instellingen zijn optioneel en alleen nodig als uw
tijdstempelservice ze vereist.

Meer informatie vindt u in de [sectie over tijdstempels](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
