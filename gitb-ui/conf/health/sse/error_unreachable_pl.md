Komunikacja interfejsu użytkownika **nie działa prawidłowo**. Oznacza to, że komponent `gitb-ui` nie może nawiązać
połączeń zdarzeń wysyłanych przez serwer (server-sent events) z interfejsem użytkownika (działającym w przeglądarce).

#### Jaki jest wpływ?

Gdy takich połączeń nie można nawiązać, sesje testowe nie będą mogły się rozpocząć przy interaktywnym wykonywaniu przez
interfejs użytkownika (testy będą wydawać się zawieszone i nigdy nie przejdą dalej). Należy pamiętać, że mimo to
można je uruchomić:

* Przez interfejs użytkownika, wybierając uruchomienie testów w **tle**.
* Przez **REST API** (jeśli jest włączone).

#### Jak to naprawić?

Problemy z komunikacją są zwykle spowodowane jednym z poniższych:
* Błędnie skonfigurowanymi **zmiennymi środowiskowymi** dotyczącymi publicznej ścieżki udostępnienia Test Bed.
* Błędnie skonfigurowanym **odwrotnym serwerem proxy** lub **zaporą sieciową** znajdującą się między użytkownikami a komponentem `gitb-ui`.

Zacznij od **zmiennych środowiskowych** i upewnij się, że komponent `gitb-ui` poprawnie definiuje:
* Zmienną `TESTBED_HOME_LINK`, określającą pełną publiczną ścieżkę, pod którą użytkownicy uzyskują dostęp do Test Bed. Obecnie
  ustawiona na `%s`.
* Zmienną `AUTHENTICATION_COOKIE_PATH`, określającą ścieżkę, na którą mapowany jest plik cookie sesji użytkowników. Obecnie
  ustawiona na `%s`.
* (Opcjonalnie) zmienną `WEB_CONTEXT_ROOT`, określającą wewnętrzny kontekst główny komponentu `gitb-ui`. Obecnie
  ustawioną na `%s`.

Jeśli chodzi o te zmienne, upewnij się, że:
1. Wszystkie zmienne mają oczekiwane wartości.
2. Zmienna `TESTBED_HOME_LINK` kończy się ścieżką `AUTHENTICATION_COOKIE_PATH`.
3. Jeśli definiujesz `WEB_CONTEXT_ROOT` i [używasz odwrotnego serwera proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   upewnij się, że proxy poprawnie mapuje publiczną ścieżkę na wewnętrzną.
4. Żadna z tych właściwości nie zawiera zbędnych końcowych ukośników, które sprawiałyby, że są niespójne.

Jeśli masz pewność, że te zmienne są poprawnie ustawione, pozostałą przyczyną jest błędnie skonfigurowany **odwrotny serwer proxy
lub zapora**. Zdarzenia wysyłane przez serwer to zwykłe, długotrwałe odpowiedzi HTTP (typu `text/event-stream`), dlatego należy upewnić się, że:
* Żadne proxy ani zapora nie blokuje ani nie przerywa długotrwałych odpowiedzi HTTP (sprawdź limity czasu odczytu i bezczynności proxy, które powinny wynosić co najmniej kilka minut).
* Żadne proxy nie buforuje ani nie kompresuje odpowiedzi Test Bed (zobacz zalecenia dotyczące wyłączania buforowania proxy).
* Proxy przekazuje plik cookie sesji użytkownika do komponentu `gitb-ui`.

Należy pamiętać, że gdy użytkownicy otwierają wiele kart przeglądarki z Test Bed przez zwykły HTTP/1.1, przeglądarki ograniczają
liczbę połączeń na witrynę (zazwyczaj do 6), co może prowadzić do opóźnień. Użycie **HTTP/2** na odwrotnym serwerze proxy eliminuje to ograniczenie.
W zależności od konfiguracji błędy można także znaleźć w zakładce monitorowania sieci przeglądarki.

Więcej informacji znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), a szczególnie w sekcjach dotyczących
[ustalania adresu dostępu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[przygotowania podstawowej konfiguracji](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[konfiguracji odwrotnego serwera proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) oraz
[konfiguracji zapory](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
