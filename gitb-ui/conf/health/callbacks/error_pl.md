Wywołania zwrotne silnika testów **nie działają prawidłowo**. Sprawdzenie silnika testów `gitb-srv` zgłosiło następujący błąd:
```
%s
```

#### Jaki jest wpływ?

Dopóki komponent `gitb-srv` jest niedostępny:
* Użytkownicy nie będą mogli **uruchamiać sesji testowych**.
* Administratorzy nie będą mogli **przeglądać definicji przypadków testowych**.

#### Jak to naprawić?

Aby rozwiązać problem, wykonaj po kolei następujące kroki:
1. Upewnij się, że `gitb-srv` działa.
2. Sprawdź konfigurację sieci wewnętrznej, aby upewnić się, że nic nie blokuje dostępu między `gitb-ui` a `gitb-srv`.

Więcej informacji znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
