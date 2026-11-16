Tjenesten til virusscanning er i øjeblikket **deaktiveret**. Da Test Bed kører i **produktionstilstand**, betragtes dette som en væsentlig sårbarhed, der bør håndteres.

#### Hvad er konsekvensen?

En deaktiveret tjeneste til virusscanning giver ingen fejl, men betyder, at brugeres filuploads ikke scannes. Sådanne uploads omfatter:

* **Testsuiter** uploadet af fællesskabsadministratorer.
* **Konfigurationsegenskaber** på alle niveauer (domæne, organisation, system, erklæring), der er af typen `binary`.
* **Uploads fra administratorer**, såsom fællesskabs- og systemressourcer, badges og dataarkiver.
* **Input til testsessioner** for `interact`-trin, der er filuploads.

Da Test Bed kører i **produktionstilstand**, forudsættes det, at slutbrugere har adgang til installationen. Afhængigt af konfigurationen af testene kan installationen være sårbar over for ondsindede filer, uploadet af brugere uden administratorrettigheder, som ikke vil blive opdaget.

#### Hvordan aktiveres tjenesten?

Tjenesten til virusscanning styres via miljøvariabler. For at aktivere tjenesten skal konfigurationen af komponenten `gitb-ui` tilpasses som følger (under forudsætning af brug af Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Angiv true for at aktivere tjenesten.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Værtsadressen, som tjenesten til virusscanning kan nås på af gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Porten, som tjenesten til virusscanning lytter på.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Yderligere oplysninger findes i [afsnittet om virusscanning](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
