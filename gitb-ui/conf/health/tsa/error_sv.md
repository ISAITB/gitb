Tjänsten för betrodda tidsstämplar är aktiverad men fungerar inte korrekt. Tjänstekontrollen rapporterade följande fel:
```
%1$s
```

#### Vad är konsekvensen?

En aktiverad men icke fungerande tjänst för betrodda tidsstämplar innebär att PDF-rapporter som är konfigurerade att inkludera digitala signaturer skapas **utan betrodd tidsstämpel** i sina signaturer. Det innebär också att data för långtidsvalidering (om `SIGNATURE_LT_ENABLED` är satt) inte kan läggas till i dessa signaturer. Detta påverkar:

* Överensstämmelserapporter och certifikat.
* Rapporter för testfall och teststeg.

Så länge problemet kvarstår påverkas inte körning av tester, andra administrativa åtgärder eller skapandet av PDF-rapporter. Varje misslyckad förfrågan om tidsstämpel loggas som en varning av komponenten `gitb-ui`.

#### Hur åtgärdas detta?

Tjänsten för betrodda tidsstämplar är aktiverad eftersom miljövariabeln `TSA_SERVER_ENABLED` är satt till `true`.
En snabb lösning är att sätta den till `false` för att tillfälligt inaktivera tidsstämpelförfrågningarna (rapporter signeras då även utan tidsstämplar).

För en fullständig åtgärd bör man dock undersöka varför den konfigurerade tjänsten inte är åtkomlig för komponenten `gitb-ui` eller inte accepterar dess förfrågningar. Tjänsten är för närvarande konfigurerad på följande sätt (alla inställningar är miljövariabler för komponenten `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Kontrollera att adressen är korrekt och att den kan nås av `gitb-ui` (även med hänsyn till eventuell proxy).
* `TSA_SERVER_TIMEOUT`: %3$s sekunder. Detta är maximal tid att vänta på tjänsten (för att ansluta och få svar). Öka värdet om tjänsten svarar långsamt.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Om tjänsten kräver autentisering ska värdet sättas till `true` och inloggningsuppgifterna (HTTP-grundläggande autentisering) anges via `TSA_SERVER_USERNAME` och `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Om tjänsten kräver en specifik tidsstämpelpolicy anger du dess objektidentifierare (t.ex. `1.2.3.4`) här. Annars lämnas fältet tomt.

Mer information om uppsättningen finns i [avsnittet om tidsstämplar](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
