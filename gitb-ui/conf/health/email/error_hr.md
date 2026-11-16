Usluga e-pošte (SMTP) je omogućena, ali ne radi ispravno. Provjera usluge prijavila je sljedeću pogrešku:
```
%s
```

#### Kakav je utjecaj?

Rad sustava Test Bed nastavit će se neovisno o tome uspijeva li slanje povezane e-pošte. Ipak, postoje 
slučajevi u kojima to može uzrokovati probleme:

* Poruke e-pošte administratorima, poput obavijesti o samoregistraciji i podsjetnika za unos u testnoj sesiji, neće biti poslane.
* Ako je kontaktiranje podrške omogućeno (trenutačno: **%s**), korisnici će dobivati pogreške pri slanju obrasca za kontakt.   

#### Kako to riješiti?

Otvorite [zaslon administracije sustava](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) i ispravite trenutačne postavke e-pošte. E-pošta se može
privremeno i onemogućiti. Tada obavijesti neće biti slane, a korisnici više neće vidjeti poveznicu
**Kontaktirajte podršku**.
