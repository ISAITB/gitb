Käyttöliittymän viestintä **viivästyy**. Tämä tarkoittaa, että `gitb-ui`-komponentti pystyy avaamaan
palvelinlähtöisten tapahtumien (server-sent events) yhteyden käyttöliittymäänsä (joka toimii käyttäjän selaimessa), mutta se lähettämiä tapahtumia
ei toimiteta välittömästi.

#### Mikä on vaikutus?

Käynnissä olevien testi-istuntojen päivitykset (esim. testivaiheen eteneminen tai käyttäjän syötepyynnöt) saapuvat käyttöliittymään
myöhässä tai purskeina. Kun testejä suoritetaan interaktiivisesti käyttöliittymän kautta, ne voivat näyttää jumittuneilta tai
etenevän pitkin viivein. Testejä voi silti suorittaa turvautumatta tähän viestintään:
* Käyttöliittymässä valitsemalla testien käynnistys **taustalla**.
* **REST-rajapinnan** kautta (jos käytössä).

#### Miten tämä korjataan?

Syy on tyypillisesti **käänteinen välityspalvelin** (tai muu verkkokomponentti) käyttäjien ja `gitb-ui`-komponentin välissä,
joka puskuroi vastauksia. Vastausten puskurointi on poistettava käytöstä Test Bedin poluilla, esimerkiksi:
* **nginx**: aseta `proxy_buffering off;` (Test Bed lähettää myös `X-Accel-Buffering: no` -vastausotsikon, joka
  poistaa puskuroinnin käytöstä nginxissä oletuksena, ellei välityspalvelinta ole määritetty ohittamaan sitä `proxy_ignore_headers`-asetuksella).
* **Apache HTTP Server**: käytä `flushpackets=on` `ProxyPass`-määrityksessä.
* **HAProxy**: älä käytä `option http-buffer-request` -asetusta ja varmista, ettei `text/event-stream`-vastauksiin
  sovelleta pakkausta.
* **Kubernetes-ingress-ohjaimet**: käytä vastaavia huomautuksia (annotations) välityspalvelimen puskuroinnin poistamiseksi käytöstä.

Varmista myös, ettei välityspalvelimen käyttämää pakkausta (esim. gzip) ole otettu käyttöön `text/event-stream`-vastauksille.

Lisätietoja on [tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), erityisesti osiossa
[käänteisen välityspalvelimen määrittäminen](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
