Povratni pozivi testnog mehanizma **ne rade ispravno**. Provjera testnog mehanizma `gitb-srv` prijavila je sljedeću pogrešku:
```
%s
```

#### Kakav je utjecaj?

Dok komponenta `gitb-srv` ne radi:
* Korisnici neće moći **pokretati testne sesije**.
* Administratori neće moći **pregledavati definicije testnih slučajeva**.

#### Kako to riješiti?

Za rješavanje ovog problema slijedite sljedeće korake redom:
1. Provjerite da je `gitb-srv` pokrenut.
2. Provjerite svoje postavke internog umrežavanja kako biste osigurali da ništa ne blokira pristup između `gitb-ui` i `gitb-srv`.

Više informacija potražite u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
