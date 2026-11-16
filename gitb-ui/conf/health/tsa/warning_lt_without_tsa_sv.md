Tjänsten för betrodda tidsstämplar är för närvarande **inaktiverad**, men Test Bed är konfigurerad att inkludera data för långtidsvalidering i PDF-signaturer (miljövariabeln `SIGNATURE_LT_ENABLED` är satt till `true`).

#### Vad är konsekvensen?

Data för långtidsvalidering (certifikat och återkallelseinformation, vilket ger signaturer på PAdES-nivån **B-LT**) kan bara läggas till signaturer som innehåller en betrodd tidsstämpel. Eftersom ingen tidsstämpeltjänst är aktiverad **kommer den konfigurerade nivån B-LT inte att uppnås**. PDF-rapporter som är konfigurerade att inkludera digitala signaturer kommer fortfarande att genereras och signeras, men endast på grundnivån **B-B** och utan valideringsdata. Digitala signaturer är valfria, så detta påverkar inte Test Bed-driften på något sätt.

#### Hur åtgärdas detta?

Du bör antingen aktivera tjänsten för betrodda tidsstämplar eller, om data för långtidsvalidering inte behövs, sätta `SIGNATURE_LT_ENABLED` till `false`. Tjänsten för betrodda tidsstämplar hanteras via miljövariabler. För att aktivera den bör konfigurationen för komponenten `gitb-ui` anpassas enligt följande (förutsatt användning av Docker Compose):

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
