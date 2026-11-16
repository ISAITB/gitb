Služba e-mailu (SMTP) je povolena, ale nefunguje správně. Kontrola služby ohlásila následující chybu:
```
%s
```

#### Jaký je dopad?

Provoz Test Bed bude pokračovat bez ohledu na to, zda se související odesílání e-mailů nezdaří. Přesto mohou nastat
případy, kdy to způsobí problémy:

* Správcovské e-maily, jako jsou oznámení o samoregistraci a připomenutí vstupu do testovacích relací, nebudou odeslány.
* Pokud je kontakt s podporou povolen (aktuálně **%s**), uživatelé při odeslání kontaktního formuláře uvidí chyby.

#### Jak to opravit?

Přejděte na [obrazovku správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings)
a opravte aktuální nastavení e-mailu. Jako dočasné řešení lze e-maily také zakázat. Oznámení se pak nebudou odesílat
a uživatelé přestanou vidět odkaz **kontaktovat podporu**.
