De eindpunten voor callbacks van de testengine zijn **localhost-adressen**. Dit betekent dat testcomponenten en systemen onder test die de testengine `gitb-srv` aanroepen, dit alleen kunnen doen wanneer ze op dezelfde host staan. Dit leidt meestal tot fouten wanneer dergelijke aanroepen wel worden verwacht. Als er geen directe aanroepen van de testengine worden verwacht, zal dit geen problemen veroorzaken.

Callbacks naar de testengine worden in twee gevallen gebruikt:
* Wanneer testgevallen **berichten ontvangen** van systemen onder test.
* Wanneer [aangepaste uitbreidingsservices](https://www.itb.ec.europa.eu/docs/services/latest/) worden gebruikt en invoer leveren voor de **logboeken van testsessies**.

De eindpunten van de testengine die hiervoor verantwoordelijk zijn, luisteren onder een `CALLBACK_ROOT_URL`, die als variabele is gedefinieerd in het onderdeel `gitb-srv` (uitgaande van het gebruik van Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # De hoofd-URL van alle callback-eindpunten van de testengine.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

De momenteel geconfigureerde `CALLBACK_ROOT_URL` is `%s`.

Als u aanroepen naar de testengine verwacht zoals hierboven beschreven, controleer dan of deze URL correct is geconfigureerd. Let op: of de testengine publiekelijk of lokaal toegankelijk moet zijn, hangt af van uw testgevallen en van de manier waarop de testengine wordt benaderd door eventuele ondersteunende testservices. Voor meer informatie raadpleegt u de [sectie over de toegangs-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
van de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
