Usługa zaufanego znacznika czasu jest włączona, ale nie działa prawidłowo. Sprawdzenie usługi zgłosiło następujący błąd:
```
%1$s
```

#### Jaki jest wpływ?

Włączona, ale niedziałająca usługa znacznika czasu oznacza, że raporty PDF skonfigurowane do zawierania podpisów cyfrowych
zostaną wygenerowane **bez zaufanego znacznika czasu** w ich podpisach. Oznacza to również, że dane walidacji długoterminowej
(jeśli ustawiono `SIGNATURE_LT_ENABLED`) nie mogą zostać dodane do tych podpisów. Dotyczy to:

* Raportów zgodności i certyfikatów.
* Raportów przypadków testowych i kroków testowych.

Dopóki problem będzie występował, nie wpłynie to na wykonywanie testów, inne czynności administracyjne ani generowanie raportów PDF.
Każde nieudane żądanie znacznika czasu jest zapisywane jako ostrzeżenie przez komponent `gitb-ui`.

#### Jak to naprawić?

Usługa zaufanego znacznika czasu jest włączona, ponieważ zmienna środowiskowa `TSA_SERVER_ENABLED` ma wartość `true`.
Szybkim obejściem jest ustawienie jej na `false`, co tymczasowo wyłączy żądania znaczników czasu (raporty PDF będą wtedy również podpisywane bez znaczników czasu).

Aby rozwiązać problem w pełni, należy jednak sprawdzić, dlaczego skonfigurowana usługa nie jest dostępna dla komponentu
`gitb-ui` lub nie przyjmuje jego żądań. Usługa jest obecnie skonfigurowana w następujący sposób (wszystkie ustawienia to
zmienne środowiskowe komponentu `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Sprawdź, czy ten adres jest poprawny i osiągalny dla `gitb-ui` (z uwzględnieniem ewentualnego serwera proxy).
* `TSA_SERVER_TIMEOUT`: %3$s sekund. To maksymalny czas oczekiwania na usługę (na nawiązanie połączenia i odpowiedź).
  Zwiększ go, jeśli usługa odpowiada wolno.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Jeśli usługa wymaga uwierzytelnienia, ustaw to na `true` i podaj dane logowania
  (uwierzytelnianie HTTP basic) w `TSA_SERVER_USERNAME` i `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Jeśli usługa wymaga określonej polityki znacznika czasu, ustaw tutaj jej identyfikator obiektu
  (np. `1.2.3.4`). W przeciwnym razie pozostaw pole puste.

Więcej informacji o konfiguracji znajdziesz w [sekcji dotyczącej znaczników czasu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
