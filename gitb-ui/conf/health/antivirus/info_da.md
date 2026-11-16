Tjenesten til virusscanning er i øjeblikket **deaktiveret**. Dette betragtes ikke som et problem, da Test Bed kører i **udviklingstilstand**. Når tjenesten er aktiveret, scannes alle filuploads, herunder:

* **Testsuiter** uploadet af fællesskabsadministratorer.
* **Konfigurationsegenskaber** på alle niveauer (domæne, organisation, system, erklæring), der er af typen `binary`.
* **Uploads fra administratorer**, såsom fællesskabs- og systemressourcer, badges og dataarkiver.
* **Input til testsessioner** for `interact`-trin, der er filuploads.

En Test Bed-installation, der er tilgængelig for slutbrugere, bør køre i **produktionstilstand**. For en produktionsinstallation anbefales det kraftigt, men ikke obligatorisk, at aktivere tjenesten til virusscanning.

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
