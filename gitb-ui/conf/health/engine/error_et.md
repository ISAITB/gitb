Testmootori side **ei tööta õigesti**. See tähendab, et komponendid `gitb-ui` ja `gitb-srv` ei saa omavahel
suhelda. Tehtud testid ja teatatud vead on loetletud allpool.

**Test 1:** Juurdepääs komponendilt `gitb-ui` komponendile `gitb-srv` – **%s**
```
%s
```

**Test 2:** Juurdepääs komponendilt `gitb-srv` komponendile `gitb-ui` (sessiooni oleku uuendused) – **%s**
```
%s
```

**Test 3:** Juurdepääs komponendilt `gitb-srv` komponendile `gitb-ui` (ressursi otsing) – **%s**
```
%s
```

#### Milline on mõju?

Kui side komponentide `gitb-ui` ja `gitb-srv` vahel ei tööta, tähendab see, et:
* Kasutajad ei saa **testsessioone käivitada**.
* Administraatorid ei saa **testjuhtumi definitsioone vaadata**.

#### Kuidas seda lahendada?

Probleemi lahendamiseks tehke järgmised sammud järjest:
1. Veenduge, et `gitb-srv` töötab.
2. Kui olete komponendile `gitb-ui` muutujaga `WEB_CONTEXT_ROOT` määranud [kohandatud kontekstijuure](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui),
   veenduge, et komponendi `gitb-srv` muutuja `REPOSITORY_ROOT_URL` on vastavalt seatud. Need on praegu vastavalt seatud väärtustele `%s` ja `%s`.
3. Veenduge, et komponentide `gitb-ui` ja `gitb-srv` muutujad `HMAC_KEY` ühtivad. Need praegu %s.
4. Kontrollige oma sisemist võrguseadistust, et miski ei blokeeriks ühendust komponentide `gitb-ui` ja `gitb-srv` vahel.

Lisateavet leiate [tootmispaigalduse juhendist](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
