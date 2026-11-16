Tjenesten til tillidsfuldt tidsstempel er i øjeblikket **deaktiveret**. Dette er ikke et problem, da tidsstempler med tillid er helt valgfri.

Aktivering af tjenesten medtager tidsstempler med tillid i alle genererede PDF-rapporter, herunder:
* Overensstemmelsesrapporter og -certifikater.
* Rapporter for testcases og testtrin.

Når der køres i **produktionstilstand**, anbefales det at medtage tidsstempler med tillid som en del af de (valgfri) signaturer. Bemærk, at tidsstempler og digitale signaturer som helhed er helt valgfri, og at udeladelse af dem ikke på nogen måde påvirker driften af Test Bed.

#### Hvordan aktiveres tjenesten?

Tjenesten til tidsstempler med tillid styres via miljøvariabler. For at aktivere tjenesten skal konfigurationen af komponenten `gitb-ui` tilpasses som følger (under forudsætning af brug af Docker Compose):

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

Kun `TSA_SERVER_ENABLED` og `TSA_SERVER_URL` er påkrævet. De øvrige indstillinger er valgfrie og er kun nødvendige, hvis din
tidsstempeltjeneste kræver dem.

Yderligere oplysninger findes i [afsnittet om tidsstempler](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
