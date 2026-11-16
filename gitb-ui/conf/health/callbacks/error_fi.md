Testimoottorin takaisinkutsut **eivät toimi oikein**. `gitb-srv`-testimoottorin tarkistus ilmoitti seuraavan virheen:
```
%s
```

#### Mikä on vaikutus?

Kun `gitb-srv`-komponentti ei ole käytettävissä:
* Käyttäjät eivät voi **käynnistää testi-istuntoja**.
* Ylläpitäjät eivät voi **tarkastella testitapausten määrityksiä**.

#### Miten tämä korjataan?

Ratkaise ongelma seuraavilla vaiheilla tässä järjestyksessä:
1. Varmista, että `gitb-srv` on käynnissä.
2. Tarkista sisäinen verkkoasetuksesi varmistaaksesi, ettei mikään estä yhteyttä `gitb-ui`- ja `gitb-srv`-komponenttien välillä.

Lisätietoja on [tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
