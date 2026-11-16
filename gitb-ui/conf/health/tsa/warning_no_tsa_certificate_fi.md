Luotettu aikaleimapalvelu on **käytössä** ja **toimii**, mutta sen toimittamat aikaleimat **eivät sisällä palvelun varmennetta**. Samalla Test Bed on määritetty sisällyttämään PDF-allekirjoituksiin pitkän aikavälin validointitiedot (ympäristömuuttujan `SIGNATURE_LT_ENABLED` arvo on `true`).

#### Mikä on vaikutus?

Pitkän aikavälin validointitiedot (varmenteet ja peruutustiedot, jotka tuottavat PAdES-tason **B-LT** mukaisia allekirjoituksia) kerätään myös sen palvelun varmenteelle, joka on myöntänyt luotetun aikaleiman. Koska palvelu ei toimita varmennettaan, **aikaleimalle ei voida lisätä validointitietoja**. Digitaalisia allekirjoituksia sisältävät PDF-raportit luodaan ja allekirjoitetaan edelleen, ja niissä on luotettu aikaleima sekä allekirjoitusvarmenteen validointitiedot. Validoijat, jotka eivät muuten pysty noutamaan aikaleimapalvelun varmennetta, eivät kuitenkaan välttämättä pysty vahvistamaan aikaleimaa. Digitaaliset allekirjoitukset ovat valinnaisia, joten tämä ei vaikuta millään tavalla Test Bedin toimintaan.

#### Miten tämä korjataan?

Aikaleimapyynnöissä pyydetään aina palvelua sisällyttämään varmenteensa, joten tämä on käyttämäsi palvelun valinta. Joko käytät palvelua, joka sisällyttää varmenteensa myöntämiinsä aikaleimoihin, tai, jos pitkän aikavälin validointitietoja ei tarvita, asetat `SIGNATURE_LT_ENABLED` arvoon `false`. Palvelu on tällä hetkellä määritetty seuraavasti (kaikki asetukset ovat `gitb-ui`-komponentin ympäristömuuttujia):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekuntia
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Lisätietoja asetuksista on [aikaleimoja käsittelevässä osiossa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[tuotantoasennuksen oppaassa](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
