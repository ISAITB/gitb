Usluga antivirusne provjere je omogućena, ali ne radi ispravno. Provjera usluge prijavila je sljedeću pogrešku:
```
%s
```

#### Kakav je utjecaj?

Omogućena, ali neispravna antivirusna usluga uzrokovat će **neuspjeh** svih učitavanja datoteka od strane korisnika. Takva učitavanja uključuju:
* **Skupove testova** koje učitavaju administratori zajednice.
* **Konfiguracijska svojstva** na svim razinama (domena, organizacija, sustav, izjava) vrste `binary`.
* **Učitavanja administratora**, poput resursa zajednice i sustava, značaka i arhiva podataka.
* **Unose testne sesije** za korake `interact` koji su učitavanja datoteka. 

Radnje koje ne uključuju učitavanje datoteka nastavit će raditi. Napominjemo i da će raditi izvršavanje testnih sesija
koje ne zahtijevaju učitavanje datoteka od korisnika.

#### Kako to riješiti?

Antivirusna usluga je omogućena jer je varijabla okruženja `ANTIVIRUS_SERVER_ENABLED` postavljena na `true`.
Brzo privremeno rješenje je postavljanje na `false` radi privremene deaktivacije antivirusnih provjera.

Za potpuno rješenje trebate istražiti zašto je konfigurirana usluga izvan mreže ili nedostupna
komponenti `gitb-ui`. Trenutačna konfiguracija (definirana putem varijabli okruženja) je sljedeća:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Provjerite da je Vaša antivirusna usluga pokrenuta i dostupna komponenti `gitb-ui` na temelju navedenih varijabli
okruženja. Možete pogledati i [odjeljak o antivirusu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
