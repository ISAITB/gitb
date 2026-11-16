Tjänsten för skanning mot skadlig kod är för närvarande **inaktiverad**. Detta anses inte vara ett problem eftersom instansen körs i **utvecklingsläge**. När tjänsten är aktiverad skannas alla filuppladdningar, till exempel:

* **Testsviter** från gemenskapsadministratörer.
* **Konfigurationsegenskaper** på alla nivåer (domän, organisation, system, överensstämmelseförklaring) som är av typen `binary`.
* **Administratörsuppladdningar**, till exempel gemenskaps- och systemresurser, märken och dataarkiv.
* **Testsessionsindata** för `interact`-steg som är filuppladdningar.

En instans av Test Bed som är tillgänglig för slutanvändare bör köras i **produktionsläge**. För en produktionsinstans rekommenderas starkt, men det är inte obligatoriskt, att tjänsten för skanning mot skadlig kod aktiveras.

#### Hur aktiveras tjänsten?

Tjänsten för skanning mot skadlig kod hanteras via miljövariabler. För att aktivera tjänsten bör konfigurationen för komponenten `gitb-ui` anpassas enligt följande (förutsatt användning av Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Sätt till true för att aktivera tjänsten.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Värdadressen där tjänsten för skanning mot skadlig kod kan nås av gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Porten som tjänsten för skanning mot skadlig kod lyssnar på.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Mer information finns i avsnittet om skanning mot skadlig kod i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning).
