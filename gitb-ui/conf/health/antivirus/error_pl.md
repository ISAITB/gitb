Usługa skanowania antywirusowego jest włączona, ale nie działa prawidłowo. Sprawdzenie usługi zgłosiło następujący błąd:
```
%s
```

#### Jaki jest wpływ?

Włączona, ale niedziałająca usługa antywirusowa spowoduje **niepowodzenie** wszystkich wczytywań plików przez użytkowników. Dotyczy to:
* **Zestawów testów** wczytywanych przez administratorów społeczności.
* **Właściwości konfiguracji** na wszystkich poziomach (domena, organizacja, system, oświadczenie), będących typu `binary`.
* **Wczytywań administratorów**, takich jak zasoby społeczności i systemu, odznaki i archiwa danych.
* **Danych wejściowych sesji testowych** dla kroków `interact`, będących wczytywaniem plików.

Czynności niewymagające wczytywania plików nadal będą działać. Wykonywanie sesji testowych, które nie wymagają wczytywania plików przez użytkowników, również będzie działać.

#### Jak to naprawić?

Usługa antywirusowa jest włączona, ponieważ zmienna środowiskowa `ANTIVIRUS_SERVER_ENABLED` ma wartość `true`.
Szybkim obejściem jest ustawienie jej na `false`, co tymczasowo wyłączy skanowanie antywirusowe.

Aby rozwiązać problem w pełni, należy jednak sprawdzić, dlaczego skonfigurowana usługa jest niedostępna lub nieosiągalna
dla komponentu `gitb-ui`. Obecna konfiguracja (definiowana zmiennymi środowiskowymi) jest następująca:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Upewnij się, że usługa antywirusowa działa i jest dostępna dla `gitb-ui` zgodnie z podanymi zmiennymi środowiskowymi. Można także zapoznać się z
[sekcją dotyczącą antywirusa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
