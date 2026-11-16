Usługa zaufanego znacznika czasu jest obecnie **wyłączona**, ale Test Bed jest skonfigurowany tak, aby dołączać do podpisów PDF dane walidacji długoterminowej (zmienna środowiskowa `SIGNATURE_LT_ENABLED` ma wartość `true`).

#### Jaki jest wpływ?

Dane walidacji długoterminowej (certyfikaty i informacje o unieważnieniu, skutkujące podpisami na poziomie PAdES **B-LT**) mogą zostać dodane tylko do podpisów zawierających zaufany znacznik czasu. Ponieważ żadna usługa znacznika czasu nie jest włączona, skonfigurowany poziom B-LT **nie zostanie osiągnięty**. Raporty PDF skonfigurowane z podpisami cyfrowymi będą nadal generowane i podpisywane, ale tylko na podstawowym poziomie **B-B** i bez jakichkolwiek danych walidacji. Podpisy cyfrowe są opcjonalne, więc nie wpływa to w żaden sposób na działanie Test Bed.

#### Jak to naprawić?

Należy albo włączyć usługę zaufanego znacznika czasu, albo, jeśli dane walidacji długoterminowej nie są potrzebne, ustawić `SIGNATURE_LT_ENABLED` na `false`. Usługa zaufanego znacznika czasu jest zarządzana zmiennymi środowiskowymi. Aby ją włączyć, zmień konfigurację komponentu `gitb-ui` w następujący sposób (przy założeniu użycia Docker Compose):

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

Wymagane są tylko `TSA_SERVER_ENABLED` i `TSA_SERVER_URL`. Pozostałe ustawienia są opcjonalne i potrzebne tylko wtedy, gdy Twoja usługa znaczników czasu ich wymaga.

Więcej informacji znajduje się w [sekcji dotyczącej znaczników czasu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
