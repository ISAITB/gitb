Usługa zaufanego znacznika czasu jest **włączona** i **działa**, ale znaczniki czasu, które dostarcza, **nie zawierają certyfikatu usługi**. Jednocześnie Test Bed jest skonfigurowany tak, aby dołączać do podpisów PDF dane walidacji długoterminowej (zmienna środowiskowa `SIGNATURE_LT_ENABLED` ma wartość `true`).

#### Jaki jest wpływ?

Dane walidacji długoterminowej (certyfikaty i informacje o unieważnieniu, skutkujące podpisami na poziomie PAdES **B-LT**) są zbierane również dla certyfikatu usługi, która wystawiła zaufany znacznik czasu. Ponieważ usługa nie dostarcza swojego certyfikatu, **dla znacznika czasu nie można dodać żadnych danych walidacji**. Raporty PDF skonfigurowane z podpisami cyfrowymi będą nadal generowane i podpisywane, z zaufanym znacznikiem czasu oraz danymi walidacji certyfikatu podpisującego. Walidatory, które nie są w stanie w inny sposób pobrać certyfikatu usługi znaczników czasu, mogą jednak nie być w stanie zweryfikować znacznika czasu. Podpisy cyfrowe są opcjonalne, więc nie wpływa to w żaden sposób na działanie Test Bed.

#### Jak to naprawić?

Żądania znaczników czasu zawsze proszą usługę o dołączenie jej certyfikatu, więc jest to decyzja usługi, z której korzystasz. Należy albo użyć usługi, która dołącza swój certyfikat do wystawianych znaczników czasu, albo, jeśli dane walidacji długoterminowej nie są potrzebne, ustawić `SIGNATURE_LT_ENABLED` na `false`. Usługa jest obecnie skonfigurowana w następujący sposób (wszystkie ustawienia to zmienne środowiskowe komponentu `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekund
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Więcej informacji o konfiguracji znajdziesz w [sekcji dotyczącej znaczników czasu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
