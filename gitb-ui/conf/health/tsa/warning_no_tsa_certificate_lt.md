Patikima laiko žymų paslauga **įjungta** ir **veikia**, tačiau jos pateikiamose laiko žymose **nėra paslaugos sertifikato**. Tuo pat metu Test Bed sukonfigūruotas taip, kad PDF parašuose būtų įtraukiami ilgalaikio validavimo duomenys (aplinkos kintamasis `SIGNATURE_LT_ENABLED` nustatytas į `true`).

#### Koks poveikis?

Ilgalaikio validavimo duomenys (sertifikatai ir atšaukimo informacija, lemianti PAdES **B-LT** lygio parašus) renkami ir paslaugos, išdavusios patikimą laiko žymą, sertifikatui. Kadangi paslauga nepateikia savo sertifikato, **laiko žymai validavimo duomenų pridėti negalima**. PDF ataskaitos, sukonfigūruotos įtraukti skaitmeninius parašus, vis tiek bus sugeneruotos ir pasirašytos, su patikima laiko žyma ir pasirašančiojo sertifikato validavimo duomenimis. Tačiau patvirtintojai, kurie kitaip negali gauti laiko žymos paslaugos sertifikato, gali būti nepajėgūs patikrinti laiko žymos. Skaitmeniniai parašai neprivalomi, todėl tai jokiu būdu nepaveikia Test Bed veikimo.

#### Kaip tai ištaisyti?

Laiko žymos užklausos visada prašo paslaugos įtraukti savo sertifikatą, todėl tai yra jūsų naudojamos paslaugos pasirinkimas. Turėtumėte arba naudoti paslaugą, kuri įtraukia savo sertifikatą į išduodamas laiko žymas, arba, jei ilgalaikio validavimo duomenų nereikia, nustatyti `SIGNATURE_LT_ENABLED` į `false`. Paslauga sukonfigūruota taip (visi nustatymai yra `gitb-ui` komponento aplinkos kintamieji):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekundės
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Daugiau informacijos apie sąranką rasite [laiko žymoms skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
