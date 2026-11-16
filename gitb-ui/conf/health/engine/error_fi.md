Testimoottorin viestintä **ei toimi oikein**. Tämä tarkoittaa, että `gitb-ui`- ja `gitb-srv`-komponentit eivät pysty
viestimään keskenään. Suoritetut testit ja ilmoitetut virheet on lueteltu alla.

**Testi 1:** Pääsy `gitb-ui`-komponentista `gitb-srv`-komponenttiin - **%s**
```
%s
```

**Testi 2:** Pääsy `gitb-srv`-komponentista `gitb-ui`-komponenttiin (istunnon tilapäivitykset) - **%s**
```
%s
```

**Testi 3:** Pääsy `gitb-srv`-komponentista `gitb-ui`-komponenttiin (resurssihaku) - **%s**
```
%s
```

#### Mikä on vaikutus?

Jos `gitb-ui`- ja `gitb-srv`-komponenttien välinen viestintä ei toimi, tämä tarkoittaa, että:
* Käyttäjät eivät voi **käynnistää testi-istuntoja**.
* Ylläpitäjät eivät voi **tarkastella testitapausten määrityksiä**.

#### Miten tämä korjataan?

Ratkaise ongelma seuraavilla vaiheilla tässä järjestyksessä:
1. Varmista, että `gitb-srv` on käynnissä.
2. Jos olet asettanut `gitb-ui`-komponentille [mukautetun kontekstijuuren](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   `WEB_CONTEXT_ROOT`-muuttujalla, varmista, että `gitb-srv`-komponentin `REPOSITORY_ROOT_URL` on
   asetettu vastaavasti. Nämä on tällä hetkellä asetettu arvoihin `%s` ja `%s`.
3. Varmista, että `gitb-ui`- ja `gitb-srv`-komponenttien `HMAC_KEY`-muuttujat täsmäävät. Ne tällä hetkellä %s.
4. Tarkista sisäinen verkkoasetuksesi varmistaaksesi, ettei mikään estä yhteyttä `gitb-ui`- ja `gitb-srv`-komponenttien välillä.

Lisätietoja on [tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
