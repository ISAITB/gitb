Wykryto problemy z tłumaczeniami **języka domyślnego** oraz **dostępnych języków** (języków używanych przez użytkowników):

%s
#### Jaki jest wpływ?

Test Bed nadal działa, ponieważ problemy są obsługiwane przez przejście do innych tekstów:

- **Teksty z błędami** (np. nieprawidłowe symbole zastępcze lub znaczniki) nie są używane. Zamiast nich używany jest wbudowany tekst lub, w przypadku języka dodanego przez administratora, tekst języka domyślnego.
- **Brakujące teksty** języka dodanego przez administratora są pobierane z języka domyślnego.
- **Zastąpione teksty ze zmienionym tekstem domyślnym** mogą nie pasować do nowego tekstu domyślnego i powinny zostać sprawdzone.
- **Teksty dla nieznanych kluczy** nie są używane przez Test Bed i można je usunąć.

#### Jak to naprawić?

Aby sprawdzić tłumaczenia języka, przejdź do sekcji **Języki** [ekranu administracji systemem](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Wybierz język, aby zobaczyć teksty wymagające uwagi, pobierz plik z podanymi tekstami, popraw go i prześlij ponownie. Ponowne przesłanie sprawdzonego pliku usuwa też wskazanie, że domyślny tekst się zmienił.
