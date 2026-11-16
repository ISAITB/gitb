Komunikacja interfejsu użytkownika **jest opóźniona**. Oznacza to, że komponent `gitb-ui` może otworzyć połączenie
zdarzeń wysyłanych przez serwer (server-sent events) z interfejsem użytkownika (działającym w przeglądarce), ale wysyłane zdarzenia
nie są dostarczane natychmiast.

#### Jaki jest wpływ?

Aktualizacje z uruchomionych sesji testowych (np. postęp kroków testu lub żądania danych od użytkownika) będą docierać do
interfejsu użytkownika z opóźnieniem lub partiami. Gdy testy są wykonywane interaktywnie przez interfejs użytkownika, mogą
wydawać się zawieszone lub postępować z długimi przerwami. Należy pamiętać, że nadal można wykonywać testy bez korzystania z tej komunikacji:
* Przez interfejs użytkownika, wybierając uruchomienie testów w **tle**.
* Przez **REST API** (jeśli jest włączone).

#### Jak to naprawić?

Zwykle przyczyną jest **odwrotny serwer proxy** (lub inny element sieci) znajdujący się między użytkownikami a komponentem
`gitb-ui`, który buforuje odpowiedzi. Należy wyłączyć buforowanie odpowiedzi dla ścieżek Test Bed, na przykład:
* Dla **nginx** ustaw `proxy_buffering off;` (Test Bed wysyła także nagłówek odpowiedzi `X-Accel-Buffering: no`, który
  domyślnie wyłącza buforowanie w nginx, chyba że proxy jest skonfigurowane do jego ignorowania przez `proxy_ignore_headers`).
* Dla **Apache HTTP Server** użyj `flushpackets=on` w definicji `ProxyPass`.
* Dla **HAProxy** nie używaj `option http-buffer-request` i upewnij się, że do odpowiedzi `text/event-stream` nie jest stosowana kompresja.
* Dla **kontrolerów ingress w Kubernetes** zastosuj odpowiedniki adnotacji wyłączających buforowanie proxy.

Upewnij się również, że kompresja (np. gzip) stosowana przez proxy nie jest włączona dla odpowiedzi `text/event-stream`.

Więcej informacji znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), a szczególnie w sekcji na temat
[konfiguracji odwrotnego serwera proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
