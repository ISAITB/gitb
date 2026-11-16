Usługa zaufanego znacznika czasu jest obecnie **wyłączona**. Nie stanowi to problemu, ponieważ zaufane znaczniki czasu są
w pełni opcjonalne.

Włączenie usługi spowoduje dołączanie zaufanych znaczników czasu do wszystkich generowanych raportów PDF, w tym:
* Raportów zgodności i certyfikatów.
* Raportów przypadków testowych i kroków testowych.

Przy działaniu w **trybie produkcyjnym** dołączanie zaufanych znaczników czasu do (opcjonalnych) podpisów jest dobrą praktyką. Pamiętaj jednak, że znaczniki czasu, podobnie jak podpisy cyfrowe jako całość, są w pełni opcjonalne, a ich pominięcie nie wpływa w żaden sposób na działanie Test Bed.

#### Jak włączyć usługę?

Usługa zaufanego znacznika czasu jest zarządzana zmiennymi środowiskowymi. Aby ją włączyć, zmień konfigurację
komponentu `gitb-ui` w następujący sposób (przy założeniu użycia Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Ustaw na true, aby włączyć usługę.
     - TSA_SERVER_ENABLED = true
     # Adres hosta, pod którym usługa znaczników czasu jest dostępna dla gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Opcjonalnie: maksymalny czas (w sekundach) oczekiwania na usługę znaczników czasu (domyślnie 30).
     - TSA_SERVER_TIMEOUT = 30
     # Opcjonalnie: ustaw na true, jeśli usługa znaczników czasu wymaga uwierzytelnienia (HTTP basic).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Opcjonalnie: identyfikator obiektu polityki znacznika czasu do zażądania, jeśli usługa wymaga konkretnej.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Wymagane są tylko `TSA_SERVER_ENABLED` i `TSA_SERVER_URL`. Pozostałe ustawienia są opcjonalne i potrzebne tylko wtedy, gdy Twoja
usługa znaczników czasu ich wymaga.

Więcej informacji znajduje się w [sekcji dotyczącej znaczników czasu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
