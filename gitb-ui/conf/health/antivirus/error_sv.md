Tjänsten för skanning mot skadlig kod är aktiverad men fungerar inte korrekt. Tjänstekontrollen rapporterade följande fel:
```
%s
```

#### Vad är konsekvensen?

En aktiverad men icke fungerande tjänst för skanning mot skadlig kod gör att alla filuppladdningar av användare **misslyckas**. Sådana uppladdningar omfattar:
* **Testsviter** från gemenskapsadministratörer.
* **Konfigurationsegenskaper** på alla nivåer (domän, organisation, system, överensstämmelseförklaring) som är av typen `binary`.
* **Administratörsuppladdningar**, till exempel gemenskaps- och systemresurser, märken och dataarkiv.
* **Testsessionsindata** för `interact`-steg som är filuppladdningar.

Åtgärder som inte innebär filuppladdningar fungerar fortsatt. Körning av testsessioner som inte begär uppladdningar av användare fungerar också.

#### Hur åtgärdas detta?

Tjänsten för skanning mot skadlig kod är aktiverad eftersom miljövariabeln `ANTIVIRUS_SERVER_ENABLED` är satt till `true`.
En snabb lösning är att sätta den till `false` för att tillfälligt inaktivera skanningarna.

För en fullständig åtgärd bör man dock undersöka varför den konfigurerade tjänsten är offline eller inte kan nås från komponenten `gitb-ui`. Den aktuella konfigurationen (som definieras via miljövariabler) är följande:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Kontrollera att tjänsten för skanning mot skadlig kod körs och kan nås från `gitb-ui` utifrån de angivna miljövariablerna.
Mer information finns i avsnittet om skanning mot skadlig kod i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning).
