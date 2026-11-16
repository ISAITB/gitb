Wywołania zwrotne z [niestandardowych usług testowych](https://www.itb.ec.europa.eu/docs/services/latest/) są **włączone**, ale nie wymagają podawania prawidłowych **kluczy API**. Takie wywołania są wykonywane w trakcie sesji testowych w celu:

- Powiadomienia silnika testów o zakończeniu oczekujących kroków `receive` (lub kroków `interact` obsługiwanych przez handler).
- Wysyłania wiadomości do dodania do **dziennika sesji testowej**.

Obecna konfiguracja oznacza, że:

- Wywołania zwrotne REST są %s.
- Wywołania zwrotne SOAP są %s.
- Usługi testowe nie muszą podawać prawidłowego klucza API, aby wykonywać wywołania zwrotne.

Wyłączenie kluczy API jest oczekiwanym ustawieniem, ponieważ instancja działa w **trybie deweloperskim**. Dla instancji produkcyjnej zdecydowanie zaleca się, choć nie jest to obowiązkowe, wyłączenie nieużywanych interfejsów API wywołań zwrotnych oraz wymaganie kluczy API, jeśli wywołania zwrotne są oczekiwane.

#### Jak zarządzać ustawieniami wywołań zwrotnych?

Aby wyświetlić i zarządzać ustawieniami wywołań zwrotnych usług testowych, przejdź do [ekranu administracji systemem](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Można też zarządzać wywołaniami zwrotnymi zmiennymi środowiskowymi komponentu `gitb-ui` w następujący sposób:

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
  ...
```

Więcej informacji o dostępnych zmiennych środowiskowych znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
