Niestandardowa usługa %s o identyfikatorze `%s` **nie działa prawidłowo**. Sprawdzenie usługi zgłosiło następujący błąd:
```
%s
```

#### Jaki jest wpływ?

Jeśli ta usługa testowa jest aktywnie używana w przypadkach testowych jako obsługa odpowiednich kroków testowych, kroki te
zakończą się niepowodzeniem. Aby ustalić, gdzie używana jest ta usługa, wyszukaj kroki %s, które w atrybucie
`handler` definiują `$DOMAIN{%s}`.

#### Jak to naprawić?

Aby rozwiązać problem:
1. Upewnij się, że usługa jest dostępna pod adresem `%s`.
2. Upewnij się, że operacja `getModuleDefinition()` usługi jest zaimplementowana.

Jeśli ta usługa nie jest używana w testach lub ma być offline, należy ustawić ją jako **niemonitorowaną**. Można to zrobić,
[edytując informacje o usłudze](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Więcej informacji o operacji `getModuleDefinition()` używanej do sprawdzania stanu znajduje się w
[dokumentacji usług testowych GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
