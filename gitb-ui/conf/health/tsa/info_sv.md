Tjänsten för betrodd tidsstämpel är för närvarande **inaktiverad**. Detta är inget problem, eftersom betrodda tidsstämplar är helt valfria.

Om tjänsten aktiveras inkluderas betrodda tidsstämplar i alla genererade PDF-rapporter, inklusive:
* Överensstämmelserapporter och certifikat.
* Rapporter för testfall och teststeg.

När instansen körs i **produktionsläge** är det god praxis att inkludera betrodda tidsstämplar som en del av de (valfria) signaturerna. Observera att tidsstämplar, och digitala signaturer i sin helhet, är helt valfria, och att utelämna dem inte påverkar driften av Test Bed.

#### Hur aktiveras tjänsten?

Tjänsten för betrodd tidsstämpel hanteras via miljövariabler. För att aktivera tjänsten bör konfigurationen för komponenten `gitb-ui` anpassas enligt följande (förutsatt användning av Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Sätt till true för att aktivera tjänsten.
     - TSA_SERVER_ENABLED = true
     # Värdadressen där tidsstämpeltjänsten kan nås av gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Valfritt: maximal tid (i sekunder) att vänta på tidsstämpeltjänsten (standard 30).
     - TSA_SERVER_TIMEOUT = 30
     # Valfritt: sätt till true om tidsstämpeltjänsten kräver autentisering (HTTP-grundläggande autentisering).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Valfritt: objektidentifieraren för den tidsstämpelpolicy som ska begäras, om tjänsten kräver en viss.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Endast `TSA_SERVER_ENABLED` och `TSA_SERVER_URL` krävs. Övriga inställningar är valfria och behövs bara om din tidsstämpeltjänst kräver dem.

Mer information finns i [avsnittet om tidsstämplar](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
