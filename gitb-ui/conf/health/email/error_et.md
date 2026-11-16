E-posti (SMTP) teenus on lubatud, kuid ei tööta õigesti. Teenuse kontroll teatas järgmisest veast:
```
%s
```

#### Milline on mõju?

Test Bedi toimingud töötavad edasi sõltumata sellest, kas seotud e-kirjade saatmine ebaõnnestub. Siiski on 
juhtumeid, kus see võib probleeme tekitada:

* Administraatorite e-kirju, nagu enesregistreerimise teavitused ja testsessiooni sisendi meeldetuletused, ei saadeta.
* Kui toega ühenduse võtmine on lubatud (praegu **%s**), saavad kasutajad kontaktivormi esitamisel vigu.   

#### Kuidas seda lahendada?

Minge [süsteemihalduse vaatesse](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) ja parandage praegused e-posti seaded. E-kirjad saab ajutise lahendusena ka
keelata. Sel juhul teavitusi ei saadeta ja kasutajad ei näe enam linki
**Võta ühendust toega**.
