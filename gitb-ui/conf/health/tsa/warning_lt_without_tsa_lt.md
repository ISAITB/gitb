Patikima laiko žymų paslauga šiuo metu **išjungta**, o Test Bed sukonfigūruotas taip, kad PDF parašuose būtų įtraukiami ilgalaikio patvirtinimo duomenys (aplinkos kintamasis `SIGNATURE_LT_ENABLED` nustatytas į `true`).

#### Koks poveikis?

Ilgalaikio validavimo duomenys (sertifikatai ir atšaukimo informacija, lemianti PAdES **B-LT** lygio parašus) gali būti pridedami tik prie parašų, kuriuose yra patikima laiko žyma. Kadangi nėra įjungtos laiko žymų paslaugos, sukonfigūruotas B-LT lygis **nebus pasiektas**. PDF ataskaitos, sukonfigūruotos įtraukti skaitmeninius parašus, vis tiek bus sugeneruotos ir pasirašytos, bet tik pagrindiniu **B-B** lygiu ir be validavimo duomenų. Skaitmeniniai parašai neprivalomi, todėl tai jokiu būdu nepaveikia Test Bed veikimo.

#### Kaip tai ištaisyti?

Turėtumėte arba įjungti patikimą laiko žymų paslaugą, arba, jei ilgalaikio validavimo duomenų nereikia, nustatyti `SIGNATURE_LT_ENABLED` į `false`. Patikima laiko žymų paslauga valdoma aplinkos kintamaisiais. Norėdami ją įjungti, pakeiskite `gitb-ui` komponento konfigūraciją taip (darant prielaidą, kad naudojamas Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nustatykite true, kad paslauga būtų įjungta.
     - TSA_SERVER_ENABLED = true
     # Pagrindinio kompiuterio adresas, kuriuo gitb-ui gali pasiekti laiko žymų paslaugą.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Neprivaloma: maksimalus laikas (sekundėmis) laukti laiko žymų paslaugos (numatytasis 30).
     - TSA_SERVER_TIMEOUT = 30
     # Neprivaloma: nustatykite true, jei laiko žymų paslauga reikalauja autentifikacijos (HTTP basic autentifikacija).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Neprivaloma: prašomos laiko žymos politikos objekto identifikatorius, jei paslauga reikalauja konkrečios.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Tik `TSA_SERVER_ENABLED` ir `TSA_SERVER_URL` yra privalomi. Likę nustatymai neprivalomi ir reikalingi tik tuo atveju, jei laiko žymų paslauga jų reikalauja.

Daugiau informacijos rasite [laiko žymoms skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
