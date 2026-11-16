Usluga antivirusne provjere trenutačno je **onemogućena**. To se ne smatra problemom jer trenutačno radite
u **razvojnom načinu**. Kada je omogućena, usluga će provjeravati sva učitavanja datoteka, poput:

* **Skupova testova** koje učitavaju administratori zajednice.
* **Konfiguracijskih svojstava** na svim razinama (domena, organizacija, sustav, izjava) vrste `binary`.
* **Učitavanja administratora**, poput resursa zajednice i sustava, značaka i arhiva podataka.
* **Unosa testne sesije** za korake `interact` koji su učitavanja datoteka. 

Instanca sustava Test Bed izložena krajnjim korisnicima trebala bi raditi u **produkcijskom načinu**. Za produkcijsku instancu
snažno se preporučuje, iako nije obavezno, omogućiti uslugu antivirusne provjere.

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

