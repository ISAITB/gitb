Viirusetõrje skannimisteenus on lubatud, kuid ei tööta õigesti. Teenuse kontroll teatas järgmisest veast:
```
%s
```

#### Milline on mõju?

Lubatud, kuid mittetoimiv viirusetõrjeteenus põhjustab kasutajate kõigi failide üleslaadimise **ebaõnnestumise**. Selliste üleslaadimiste hulka kuuluvad:
* Kogukonna administraatorite **testikomplektid**.
* Kõigi tasandite (valdkond, organisatsioon, süsteem, deklaratsioon) **konfiguratsiooniomadused**, mis on tüübist `binary`.
* **Administraatorite üleslaadimised**, nagu kogukonna ja süsteemi ressursid, märgid ja andmearhiivid.
* **Testsessiooni sisendid** `interact`-sammude jaoks, mis on failide üleslaadimised. 

Toimingud, mis ei hõlma failide üleslaadimist, jätkavad töötamist. Pange tähele ka seda, et testsessioonide täitmine, mis ei
nõua kasutajate üleslaadimisi, töötab samuti.

#### Kuidas seda lahendada?

Viirusetõrjeteenus on lubatud, kuna keskkonnamuutuja `ANTIVIRUS_SERVER_ENABLED` on seatud väärtusele `true`.
Kiire lahendus on seada see väärtusele `false`, et viirusekontrollid ajutiselt välja lülitada.

Täielikuks lahendamiseks tuleks aga uurida, miks seadistatud teenus on võrguühenduseta või komponendile `gitb-ui`
kättesaamatu. Praegune seadistus (määratud keskkonnamuutujate kaudu) on järgmine:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Veenduge, et teie viirusetõrjeteenus töötab ja on komponendile `gitb-ui` esitatud keskkonnamuutujate alusel kättesaadav.
Võite vaadata ka [viirusetõrjega seotud jaotist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
