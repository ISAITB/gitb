Adresy punktów końcowych wywołań zwrotnych silnika testów to **adresy localhost**. Oznacza to, że komponenty testowe i systemy
poddawane testom mogą wywoływać silnik testów `gitb-srv` tylko będąc na tym samym hoście, co zazwyczaj powoduje błędy, jeśli
oczekuje się takich wywołań. Jeśli bezpośrednie wywołania silnika testów nie są oczekiwane, nie spowoduje to żadnych problemów.

Wywołania zwrotne do silnika testów są wykorzystywane w dwóch przypadkach:
* Gdy przypadki testowe **odbierają wiadomości** od systemów poddawanych testom.
* Gdy używane są [niestandardowe usługi rozszerzające](https://www.itb.ec.europa.eu/docs/services/latest/) i dostarczają dane do
  **dzienników sesji testowych**.

Punkty końcowe silnika testów odpowiedzialne za to nasłuchują pod adresem zdefiniowanym w zmiennej `CALLBACK_ROOT_URL`
komponentu `gitb-srv` (przy założeniu użycia Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Główny adres URL wszystkich punktów końcowych wywołań zwrotnych do silnika testów.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Obecnie skonfigurowany `CALLBACK_ROOT_URL` to `%s`.

Jeśli oczekujesz wywołań silnika testów opisanych powyżej, upewnij się, że ten adres URL jest poprawnie skonfigurowany. Należy pamiętać, że
to, czy silnik testów powinien być dostępny publicznie, czy lokalnie, zależy od przypadków testowych i sposobu, w jaki
usługi testowe go wykorzystują. Więcej informacji znajduje się w [sekcji dotyczącej adresu dostępu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
