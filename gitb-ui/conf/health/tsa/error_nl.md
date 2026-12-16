De service voor betrouwbare tijdstempels is ingeschakeld maar werkt niet correct. De servicecontrole meldde de volgende fout:
```
%1$s
```

#### Wat is de impact?

Een ingeschakelde maar niet-werkende service voor betrouwbare tijdstempels betekent dat PDF-rapporten die zijn geconfigureerd om digitale handtekeningen op te nemen, **zonder betrouwbaar tijdstempel** worden gemaakt. Ook kunnen er dan geen gegevens voor langetermijnvalidatie (indien `SIGNATURE_LT_ENABLED` is ingesteld) aan deze handtekeningen worden toegevoegd. Dit heeft invloed op:

* Conformiteitsrapporten en -certificaten.
* Rapporten van testgevallen en teststappen.

Zolang dit probleem blijft bestaan, heeft dit geen invloed op het uitvoeren van tests, andere administratieve acties of het genereren van PDF-rapporten. Elke mislukte tijdstempelaanvraag wordt door het onderdeel `gitb-ui` als waarschuwing gelogd.

#### Hoe lost u dit op?

De service voor betrouwbare tijdstempels is ingeschakeld omdat de omgevingsvariabele `TSA_SERVER_ENABLED` op `true` is ingesteld.
Een snelle tijdelijke oplossing is deze op `false` te zetten, zodat de tijdstempelaanvragen tijdelijk worden uitgeschakeld (rapporten worden dan ook zonder tijdstempels ondertekend).

Om dit volledig op te lossen, moet u onderzoeken waarom de geconfigureerde service niet toegankelijk is voor het onderdeel `gitb-ui` of haar aanvragen niet accepteert. De service is momenteel als volgt geconfigureerd (alle instellingen zijn omgevingsvariabelen van het onderdeel `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Controleer of dit adres correct is en door `gitb-ui` kan worden bereikt (rekening houdend met eventuele proxy-instellingen).
* `TSA_SERVER_TIMEOUT`: %3$s seconden. Dit is de maximale wachttijd voor de service (om verbinding te maken en te antwoorden). Verhoog deze waarde als de service traag reageert.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Als de service authenticatie vereist, stelt u deze in op `true` en geeft u de inloggegevens (HTTP-basisauthenticatie) op via `TSA_SERVER_USERNAME` en `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Als de service een specifiek tijdstempelbeleid vereist, geeft u hier de objectidentifier op (bijvoorbeeld `1.2.3.4`). Laat dit anders leeg.

Voor meer informatie over de installatie kunt u ook de [sectie over tijdstempels](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen.
