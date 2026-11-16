Usługa e-mail (SMTP) jest włączona, ale nie działa prawidłowo. Sprawdzenie usługi zgłosiło następujący błąd:
```
%s
```

#### Jaki jest wpływ?

Działanie Test Bed będzie kontynuowane niezależnie od tego, czy wysyłanie powiązanych wiadomości e-mail się powiedzie. Istnieją jednak
przypadki, w których może to powodować problemy:

* Wiadomości e-mail dla administratorów, takie jak powiadomienia o samorejestracji i przypomnienia o oczekujących danych wejściowych sesji testowych, nie zostaną wysłane.
* Jeśli kontakt z wsparciem jest włączony (obecnie **%s**), użytkownicy będą otrzymywać błędy podczas wysyłania formularza kontaktowego.

#### Jak to naprawić?

Przejdź do [ekranu administracji systemem](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) i popraw bieżące ustawienia e-mail. Wiadomości e-mail można także
tymczasowo wyłączyć. Spowoduje to, że powiadomienia nie będą wysyłane, a użytkownicy nie zobaczą już odnośnika **kontakt z wsparciem**.
