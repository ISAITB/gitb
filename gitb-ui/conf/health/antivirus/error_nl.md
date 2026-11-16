De service voor antivirusscans is ingeschakeld maar werkt niet correct. De servicecontrole meldde de volgende fout:
```
%s
```

#### Wat is de impact?

Een ingeschakelde maar niet-werkende antivirusservice zorgt ervoor dat alle bestandsuploads door gebruikers **mislukken**. Het gaat om de volgende uploads:
* **Testsuites** door community-beheerders.
* **Configuratie-eigenschappen** op alle niveaus (domein, organisatie, systeem, verklaring) van het type `binary`.
* **Uploads door beheerders**, zoals bronnen van de community en het systeem, badges en gegevensarchieven.
* **Testsessie-invoer** voor `interact`-stappen die bestandsuploads zijn.

Acties die geen bestandsupload omvatten, blijven werken. Let op: de uitvoering van testsessies die geen uploads van gebruikers vragen, werkt ook.

#### Hoe lost u dit op?

De antivirusservice is ingeschakeld omdat de omgevingsvariabele `ANTIVIRUS_SERVER_ENABLED` op `true` is ingesteld.
Een snelle tijdelijke oplossing is deze op `false` te zetten, zodat de antivirusscans tijdelijk worden uitgeschakeld.

Om dit volledig op te lossen, moet u onderzoeken waarom de geconfigureerde service offline is of niet toegankelijk is
voor het onderdeel `gitb-ui`. De huidige configuratie (gedefinieerd via omgevingsvariabelen) is als volgt:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Controleer of uw antivirusservice draait en toegankelijk is voor `gitb-ui`, op basis van de opgegeven omgevingsvariabelen. U kunt ook de [sectie over antivirusscans](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen.
