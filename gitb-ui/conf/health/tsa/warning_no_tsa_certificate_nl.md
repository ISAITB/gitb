De service voor betrouwbare tijdstempels is **ingeschakeld** en **werkt**, maar de tijdstempels die zij levert **bevatten het certificaat van de service niet**. Tegelijkertijd is de Test Bed zo geconfigureerd dat PDF-handtekeningen gegevens voor langetermijnvalidatie bevatten (de omgevingsvariabele `SIGNATURE_LT_ENABLED` is op `true` ingesteld).

#### Wat is de impact?

Gegevens voor langetermijnvalidatie (certificaten en intrekkingsinformatie, wat leidt tot handtekeningen van het PAdES-niveau **B-LT**) worden ook verzameld voor het certificaat van de service die het betrouwbare tijdstempel heeft uitgegeven. Omdat de service haar certificaat niet levert, **kunnen er geen validatiegegevens voor het tijdstempel worden toegevoegd**. PDF-rapporten die zijn geconfigureerd om digitale handtekeningen op te nemen, worden nog steeds gemaakt en ondertekend, met een betrouwbaar tijdstempel en de validatiegegevens van het ondertekeningscertificaat. Validatoren die het certificaat van de tijdstempelservice niet op een andere manier kunnen ophalen, kunnen het tijdstempel echter mogelijk niet verifiëren. Digitale handtekeningen zijn optioneel, dus dit heeft geen enkele invloed op de werking van het Test Bed.

#### Hoe lost u dit op?

De tijdstempelaanvragen vragen de service altijd om haar certificaat op te nemen, dus dit is een keuze van de service die u gebruikt. U kunt een service gebruiken die haar certificaat in de tijdstempels opneemt of, als gegevens voor langetermijnvalidatie niet nodig zijn, `SIGNATURE_LT_ENABLED` op `false` zetten. De service is momenteel als volgt geconfigureerd (alle instellingen zijn omgevingsvariabelen van het onderdeel `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s seconden
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Voor meer informatie over de installatie kunt u ook de [sectie over tijdstempels](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen.
