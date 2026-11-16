Usługa skanowania antywirusowego jest obecnie **wyłączona**. Ponieważ instancja działa w **trybie produkcyjnym**,
uznaje się to za istotną lukę wymagającą usunięcia.

#### Jaki jest wpływ?

Wyłączona usługa skanowania antywirusowego nie zgłasza błędów, ale oznacza, że wczytywane przez użytkowników pliki nie są
obecnie skanowane. Dotyczy to:

* **Zestawów testów** wczytywanych przez administratorów społeczności.
* **Właściwości konfiguracji** na wszystkich poziomach (domena, organizacja, system, oświadczenie), będących typu `binary`.
* **Wczytywań administratorów**, takich jak zasoby społeczności i systemu, odznaki i archiwa danych.
* **Danych wejściowych sesji testowych** dla kroków `interact`, będących wczytywaniem plików.

Ponieważ instancja działa w **trybie produkcyjnym**, zakłada się, że z Test Bed korzystają użytkownicy końcowi.
W zależności od konfiguracji testów instancja może być narażona na złośliwe pliki wczytywane przez użytkowników niebędących
administratorami, które pozostaną niewykryte.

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
