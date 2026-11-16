Usługa skanowania antywirusowego jest obecnie **wyłączona**. Nie jest to uznawane za problem, ponieważ instancja działa w **trybie deweloperskim**. Po włączeniu usługa będzie skanować wszystkie wczytywane pliki, takie jak:

* **Zestawy testów** wczytywane przez administratorów społeczności.
* **Właściwości konfiguracji** na wszystkich poziomach (domena, organizacja, system, oświadczenie), będące typu `binary`.
* **Wczytywania administratorów**, takie jak zasoby społeczności i systemu, odznaki i archiwa danych.
* **Dane wejściowe sesji testowych** dla kroków `interact`, będące wczytywaniem plików.

Instancja Test Bed udostępniana użytkownikom końcowym powinna działać w **trybie produkcyjnym**. Dla instancji produkcyjnej
zdecydowanie zaleca się, choć nie jest to obowiązkowe, włączenie usługi skanowania antywirusowego.

#### Jak włączyć usługę?

Usługa antywirusowa jest zarządzana zmiennymi środowiskowymi. Aby ją włączyć, należy zmienić konfigurację
komponentu `gitb-ui` w następujący sposób (przy założeniu użycia Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Ustaw na true, aby włączyć usługę.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Adres hosta, pod którym usługa antywirusowa jest dostępna dla gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Port, na którym nasłuchuje usługa antywirusowa.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Więcej informacji znajduje się w
[sekcji dotyczącej antywirusa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[przewodnika instalacji produkcyjnej](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
