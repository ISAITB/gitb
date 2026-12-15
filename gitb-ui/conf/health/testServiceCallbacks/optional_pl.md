Wywołania zwrotne z [niestandardowych usług testowych](https://www.itb.ec.europa.eu/docs/services/latest/) są **włączone**, a **klucze API** są **opcjonalne**. Takie wywołania są wykonywane w trakcie sesji testowych w celu:

- Powiadomienia silnika testów o zakończeniu oczekujących kroków `receive` (lub kroków `interact` obsługiwanych przez handler).
- Wysyłania wiadomości do dodania do **dziennika sesji testowej**.

Obecna konfiguracja oznacza, że:

- Wywołania zwrotne REST są %s.
- Wywołania zwrotne SOAP są %s.
- Usługi testowe mogą dołączać nagłówek HTTP `ITB-API-KEY` z kluczem API przy wykonywaniu wywołań zwrotnych. Jeśli klucz zostanie podany, jest weryfikowany, a wywołanie jest odrzucane, gdy jest nieprawidłowy. Jeśli klucz API nie zostanie podany, wywołanie jest nadal akceptowane.

Jest to **etap przejściowy**, który pozwala stopniowo aktualizować istniejące usługi testowe, tak aby przekazywały swój klucz API.

#### Jaki jest wpływ?

Dopóki klucze API są opcjonalne, zewnętrzna usługa może wysłać powiadomienie dla dowolnej aktywnej sesji testowej, o ile zna jej identyfikator. Z tego powodu to ustawienie należy traktować jako tymczasowe.

Wywołania zwrotne zaakceptowane bez klucza API są zgłaszane jako ostrzeżenia w **dzienniku silnika testów** (raz dla każdej sesji testowej i wywołującego), co pozwala zidentyfikować usługi, które nadal wymagają aktualizacji. Nie są one uwzględniane w dziennikach sesji testowych.

#### Jak zakończyć przejście?

Gdy wszystkie usługi testowe będą przekazywać swój klucz API, wyłącz opcję **Klucze API są opcjonalne**, aby klucze API były wymagane dla wszystkich wywołań zwrotnych. Wywołaniami zwrotnymi usług testowych można przeglądać i zarządzać na [ekranie administracji systemem](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Można też zarządzać wywołaniami zwrotnymi za pomocą zmiennych środowiskowych ustawianych w komponencie `gitb-ui` w następujący sposób:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Więcej informacji o dostępnych zmiennych środowiskowych znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
