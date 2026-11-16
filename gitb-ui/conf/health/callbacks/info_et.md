Testmootori tagasikutse lõpp-punktid on **localhosti aadressid**. See tähendab, et testkomponendid ja testitavad süsteemid,
mis testmootorit `gitb-srv` kutsuvad, saavad seda teha ainult samast hostist, mis põhjustab tavaliselt vigu,
kui selliseid kutseid oodatakse. Kui otseseid testmootori kutseid ei oodata, ei tekita see probleeme.

Testmootori tagasikutseid kasutatakse kahel juhul:
* Kui testjuhtumid **võtavad vastu sõnumeid** testitavatelt süsteemidelt.
* Kui kasutatakse [kohandatud laiendusteenuseid](https://www.itb.ec.europa.eu/docs/services/latest/), mis annavad sisendit 
  **testsessioonide logidesse**.

Testmootori selle eest vastutavad lõpp-punktid kuulavad aadressi `CALLBACK_ROOT_URL` all, mis on määratud komponendi
`gitb-srv` muutujana (eeldades Docker Compose'i kasutamist):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Kõigi testmootori tagasikutse lõpp-punktide juur-URL.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Praegu seadistatud `CALLBACK_ROOT_URL` on `%s`.

Kui ootate testmootori kutseid, nagu eespool kirjeldatud, veenduge, et see URL on õigesti seadistatud. Pange tähele, et see,
kas testmootor peaks olema avalikult või kohalikult kättesaadav, sõltub teie testjuhtumitest ja sellest, kuidas
toetavad testteenused testmootorile juurde pääsevad. Lisateavet leiate [juurdepääsu URL-i jaotisest](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[tootmispaigalduse juhendis](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
