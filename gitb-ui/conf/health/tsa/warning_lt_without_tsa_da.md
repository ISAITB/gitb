Tjenesten til tillidsfulde tidsstempler er i øjeblikket **deaktiveret**, men Test Bed er konfigureret til at medtage langtidsvalideringsdata i PDF-signaturer (miljøvariablen `SIGNATURE_LT_ENABLED` er sat til `true`).

#### Hvad er konsekvensen?

Langtidsvalideringsdata (certifikater og tilbagekaldelsesoplysninger, hvilket resulterer i signaturer på PAdES-niveauet **B-LT**) kan kun tilføjes signaturer, der indeholder et tidsstempel med tillid. Da der ikke er aktiveret en tjeneste til tidsstempler, **vil det konfigurerede B-LT-niveau ikke blive nået**. PDF-rapporter, der er konfigureret til at medtage digitale signaturer, vil stadig blive genereret og signeret, men kun med det grundlæggende niveau **B-B** og uden valideringsdata. Digitale signaturer er valgfri, så dette påvirker på ingen måde driften af Test Bed.

#### Hvordan løses dette?

Du bør enten aktivere tjenesten til tidsstempler med tillid eller, hvis langtidsvalideringsdata ikke er nødvendige, sætte `SIGNATURE_LT_ENABLED` til `false`. Tjenesten til tidsstempler med tillid styres via miljøvariabler. For at aktivere den skal konfigurationen af komponenten `gitb-ui` tilpasses som følger (under forudsætning af brug af Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Angiv true for at aktivere tjenesten.
     - TSA_SERVER_ENABLED = true
     # Værtsadressen, som tidsstempeltjenesten kan nås på af gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Valgfrit: den maksimale ventetid (i sekunder) på tidsstempeltjenesten (standard 30).
     - TSA_SERVER_TIMEOUT = 30
     # Valgfrit: angiv true, hvis tidsstempeltjenesten kræver godkendelse (HTTP-grundlæggende godkendelse).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Valgfrit: objektidentifikatoren for den tidsstempelpolitik, der skal anmodes om, hvis tjenesten kræver en bestemt.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Kun `TSA_SERVER_ENABLED` og `TSA_SERVER_URL` er påkrævet. De øvrige indstillinger er valgfrie og er kun nødvendige, hvis din tidsstempeltjeneste kræver dem.

Yderligere oplysninger findes i [afsnittet om tidsstempler](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
