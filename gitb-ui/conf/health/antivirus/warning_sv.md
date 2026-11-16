Tjänsten för skanning mot skadlig kod är för närvarande **inaktiverad**. Eftersom instansen körs i **produktionsläge** anses detta vara en viktig sårbarhet som bör åtgärdas.

#### Vad är konsekvensen?

En inaktiverad tjänst för skanning mot skadlig kod ger inga felmeddelanden, men innebär att användares filuppladdningar inte skannas. Sådana uppladdningar omfattar:

* **Testsviter** från gemenskapsadministratörer.
* **Konfigurationsegenskaper** på alla nivåer (domän, organisation, system, överensstämmelseförklaring) som är av typen `binary`.
* **Administratörsuppladdningar**, till exempel gemenskaps- och systemresurser, märken och dataarkiv.
* **Testsessionsindata** för `interact`-steg som är filuppladdningar.

Eftersom instansen körs i **produktionsläge** antas det att slutanvändare använder Test Bed-instansen. Beroende på hur testerna är konfigurerade kan instansen vara sårbar för skadliga filer som laddas upp av användare utan administratörsroll och som inte upptäcks.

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
