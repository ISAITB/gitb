Tjenesten til tillidsfulde tidsstempler er **aktiveret** og **fungerer**, men de tidsstempler, den leverer, **indeholder ikke tjenestens certifikat**. Samtidig er Test Bed konfigureret til at medtage langtidsvalideringsdata i PDF-signaturer (miljøvariablen `SIGNATURE_LT_ENABLED` er sat til `true`).

#### Hvad er konsekvensen?

Langtidsvalideringsdata (certifikater og tilbagekaldelsesoplysninger, hvilket resulterer i signaturer på PAdES-niveauet **B-LT**) indsamles også for certifikatet fra den tjeneste, der har udstedt tidsstemplet med tillid. Da tjenesten ikke leverer sit certifikat, **kan der ikke tilføjes valideringsdata for tidsstemplet**. PDF-rapporter, der er konfigureret til at medtage digitale signaturer, vil stadig blive genereret og signeret, med et tidsstempel med tillid og valideringsdata for signaturcertifikatet. Validatorer, der ikke på anden måde kan hente certifikatet fra tidsstempeltjenesten, kan dog være ude af stand til at verificere tidsstemplet. Digitale signaturer er valgfri, så dette påvirker på ingen måde driften af Test Bed.

#### Hvordan løses dette?

Tidsstempelanmodningerne beder altid tjenesten om at medtage sit certifikat, så dette er et valg, som den tjeneste, du bruger, træffer. Du bør enten bruge en tjeneste, der medtager sit certifikat i de tidsstempler, den udsteder, eller, hvis langtidsvalideringsdata ikke er nødvendige, sætte `SIGNATURE_LT_ENABLED` til `false`. Tjenesten er i øjeblikket konfigureret som følger (alle indstillinger er miljøvariabler for komponenten `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekunder
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Yderligere opsætningsoplysninger findes i [afsnittet om tidsstempler](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
