Komunikacja silnika testów **nie działa prawidłowo**. Oznacza to, że komponenty `gitb-ui` i `gitb-srv` nie mogą się
ze sobą komunikować. Wykonane testy i zgłoszone błędy są wymienione poniżej.

**Test 1:** Dostęp z `gitb-ui` do `gitb-srv` – **%s**
```
%s
```

**Test 2:** Dostęp z `gitb-srv` do `gitb-ui` (aktualizacje stanu sesji) – **%s**
```
%s
```

**Test 3:** Dostęp z `gitb-srv` do `gitb-ui` (wyszukiwanie zasobów) – **%s**
```
%s
```

#### Jaki jest wpływ?

Jeśli komunikacja między `gitb-ui` a `gitb-srv` jest przerwana, oznacza to, że:
* Użytkownicy nie będą mogli **uruchamiać sesji testowych**.
* Administratorzy nie będą mogli **przeglądać definicji przypadków testowych**.

#### Jak to naprawić?

Aby rozwiązać problem, wykonaj po kolei następujące kroki:
1. Upewnij się, że `gitb-srv` działa.
2. Jeśli ustawiono [niestandardowy kontekst główny](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   dla `gitb-ui` za pomocą zmiennej `WEB_CONTEXT_ROOT`, upewnij się, że `REPOSITORY_ROOT_URL` w `gitb-srv` jest
   odpowiednio ustawiony. Obecnie są one ustawione odpowiednio jako `%s` i `%s`.
3. Upewnij się, że zmienne `HMAC_KEY` dla `gitb-ui` i `gitb-srv` są takie same. Obecnie %s.
4. Sprawdź konfigurację sieci wewnętrznej, aby upewnić się, że nic nie blokuje dostępu między `gitb-ui` a `gitb-srv`.

Więcej informacji znajduje się w [przewodniku instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
