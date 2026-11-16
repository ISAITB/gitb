Usluga antivirusne provjere trenutačno je **onemogućena**. Budući da radite u **produkcijskom načinu**,
to se smatra važnom ranjivošću koju treba otkloniti. 

#### Kakav je utjecaj?

Onemogućena usluga antivirusne provjere neće uzrokovati pogreške, ali znači da se datoteke koje korisnici učitavaju trenutačno
ne provjeravaju. Takva učitavanja uključuju:

* **Skupove testova** koje učitavaju administratori zajednice.
* **Konfiguracijska svojstva** na svim razinama (domena, organizacija, sustav, izjava) vrste `binary`.
* **Učitavanja administratora**, poput resursa zajednice i sustava, značaka i arhiva podataka.
* **Unose testne sesije** za korake `interact` koji su učitavanja datoteka. 

Budući da radite u **produkcijskom načinu**, pretpostavlja se da krajnji korisnici pristupaju Vašoj instanci sustava Test Bed.
Ovisno o konfiguraciji Vaših testova, mogli biste biti izloženi zlonamjernim datotekama koje učitavaju korisnici koji nisu administratori
i koje će proći neprimijećeno.

#### Kako omogućiti uslugu?

Antivirusnom uslugom upravlja se putem varijabli okruženja. Za omogućavanje usluge trebate prilagoditi konfiguraciju
komponente `gitb-ui` na sljedeći način (uz pretpostavku korištenja alata Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Postavite na true za omogućivanje usluge.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Adresa poslužitelja na kojoj gitb-ui može doseći antivirusnu uslugu provjere.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Port na kojem antivirusna usluga provjere osluškuje.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Više informacija dostupno je u [odjeljku o antivirusu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
