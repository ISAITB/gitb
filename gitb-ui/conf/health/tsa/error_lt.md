Patikima laiko žymų paslauga įjungta, bet veikia netinkamai. Paslaugos patikra pranešė apie šią klaidą:
```
%1$s
```

#### Koks poveikis?

Įjungta, bet neveikianti patikima laiko žymų paslauga reiškia, kad PDF ataskaitos, sukonfigūruotos įtraukti skaitmeninius parašus, bus sukuriamos **be patikimos laiko žymos** savo parašuose. Taip pat tai reiškia, kad prie šių parašų negalima pridėti ilgalaikio validavimo duomenų (jei nustatytas `SIGNATURE_LT_ENABLED`). Tai paveikia:

* Atitikties ataskaitas ir sertifikatus.
* Testavimo atvejų ir testo žingsnių ataskaitas.

Kol ši problema išlieka, testų vykdymas, kiti administraciniai veiksmai ar PDF ataskaitų generavimas nebus paveikti. Kiekviena nepavykusi laiko žymos užklausa registruojama kaip įspėjimas `gitb-ui` komponente.

#### Kaip tai ištaisyti?

Patikima laiko žymų paslauga įjungta, nes aplinkos kintamasis `TSA_SERVER_ENABLED` nustatytas į `true`. Greitas sprendimas – nustatyti jį į `false`, kad laiko žymų užklausos būtų laikinai išjungtos (tada ataskaitos bus pasirašomos ir be laiko žymų).

Tačiau norėdami problemą išspręsti visiškai, turėtumėte išsiaiškinti, kodėl sukonfigūruota paslauga nepasiekiama `gitb-ui` komponentui arba nepriima jo užklausų. Paslauga sukonfigūruota taip (visi nustatymai yra `gitb-ui` komponento aplinkos kintamieji):

* `TSA_SERVER_URL`: `%2$s`. Patikrinkite, ar šis adresas teisingas ir pasiekiamas `gitb-ui` (atsižvelgiant į bet kokį tarpinį serverį).
* `TSA_SERVER_TIMEOUT`: %3$s sekundės. Tai maksimalus laikas laukti paslaugos (prisijungimui ir atsakymui). Padidinkite jį, jei paslauga atsako lėtai.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Jei paslauga reikalauja autentifikacijos, nustatykite šį kintamąjį į `true` ir nurodykite prisijungimo duomenis (HTTP basic autentifikacija) per `TSA_SERVER_USERNAME` ir `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Jei paslauga reikalauja konkrečios laiko žymos politikos, čia nurodykite jos objekto identifikatorių (pvz., `1.2.3.4`). Priešingu atveju palikite tuščią.

Daugiau informacijos apie sąranką rasite [laiko žymoms skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
