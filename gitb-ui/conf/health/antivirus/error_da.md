Tjenesten til virusscanning er aktiveret, men fungerer ikke korrekt. Tjenestekontrollen rapporterede følgende fejl:
```
%s
```

#### Hvad er konsekvensen?

En aktiveret, men ikke-fungerende tjeneste til virusscanning betyder, at alle filuploads fra brugere **mislykkes**. Sådanne uploads omfatter:
* **Testsuiter** uploadet af fællesskabsadministratorer.
* **Konfigurationsegenskaber** på alle niveauer (domæne, organisation, system, erklæring), der er af typen `binary`.
* **Uploads fra administratorer**, såsom fællesskabs- og systemressourcer, badges og dataarkiver.
* **Input til testsessioner** for `interact`-trin, der er filuploads.

Handlinger, der ikke omfatter filuploads, vil fortsat fungere. Bemærk også, at udførelse af testsessioner, som ikke anmoder om uploads fra brugere, også fungerer.

#### Hvordan løses dette?

Tjenesten til virusscanning er aktiveret, fordi miljøvariablen `ANTIVIRUS_SERVER_ENABLED` er sat til `true`. En hurtig midlertidig løsning er at sætte denne til `false` for midlertidigt at deaktivere virusscanningerne.

For at løse problemet fuldt ud bør det dog undersøges, hvorfor den konfigurerede tjeneste er offline eller ikke tilgængelig for komponenten `gitb-ui`. Den aktuelle konfiguration (defineret via miljøvariabler) er følgende:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Sørg for, at tjenesten til virusscanning kører, og at den er tilgængelig for `gitb-ui` ud fra de angivne miljøvariabler. Yderligere oplysninger findes i [afsnittet om virusscanning](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
