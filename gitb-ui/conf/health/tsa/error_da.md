Tjenesten til tillidsfulde tidsstempler er aktiveret, men fungerer ikke korrekt. Tjenestekontrollen rapporterede følgende fejl:
```
%1$s
```

#### Hvad er konsekvensen?

En aktiveret, men ikke-fungerende tjeneste til tillidsfulde tidsstempler betyder, at PDF-rapporter, der er konfigureret til at medtage digitale signaturer, vil blive oprettet **uden et tillidsfuldt tidsstempel** i deres signaturer. Det betyder også, at data til langtidsvalidering (hvis `SIGNATURE_LT_ENABLED` er sat) ikke kan føjes til disse signaturer. Dette påvirker:

* Overensstemmelsesrapporter og -certifikater.
* Rapporter for testcases og testtrin.

Så længe problemet består, påvirkes udførelsen af tests, andre administrative handlinger og generering af PDF-rapporter ikke. Hver mislykket anmodning om tidsstempel logges som en advarsel af komponenten `gitb-ui`.

#### Hvordan løses dette?

Tjenesten til tidsstempler med tillid er aktiveret, fordi miljøvariablen `TSA_SERVER_ENABLED` er sat til `true`. En hurtig midlertidig løsning er at sætte denne til `false` for midlertidigt at deaktivere anmodninger om tidsstempler (PDF-rapporter vil så også blive signeret uden tidsstempler).

For at løse problemet fuldt ud bør det dog undersøges, hvorfor den konfigurerede tjeneste ikke er tilgængelig for komponenten `gitb-ui` eller ikke accepterer dens anmodninger. Tjenesten er i øjeblikket konfigureret som følger (alle indstillinger er miljøvariabler for komponenten `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Kontrollér, at adressen er korrekt, og at den kan nås af `gitb-ui` (også med hensyn til eventuel proxy).
* `TSA_SERVER_TIMEOUT`: %3$s sekunder. Dette er den maksimale ventetid på tjenesten (både for at oprette forbindelse og for at svare). Forøg værdien, hvis tjenesten svarer langsomt.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Hvis tjenesten kræver godkendelse, skal dette sættes til `true`, og legitimationsoplysningerne (HTTP-grundlæggende godkendelse) angives via `TSA_SERVER_USERNAME` og `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Hvis tjenesten kræver en bestemt tidsstempelpolitik, angives dens objektidentifikator (f.eks. `1.2.3.4`) her. Ellers lades feltet være tomt.

Yderligere opsætningsoplysninger findes i [afsnittet om tidsstempler](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
