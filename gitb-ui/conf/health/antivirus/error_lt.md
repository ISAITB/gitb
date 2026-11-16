Antivirusinės patikros paslauga įjungta, bet neveikia tinkamai. Paslaugos patikra pranešė apie šią klaidą:
```
%s
```

#### Kokia įtaka?

Įjungta, bet neveikianti antivirusinė paslauga lemia, kad bet kokie naudotojų failų įkėlimai **nepavyks**. Tokie įkėlimai apima:
* Bendruomenės administratorių **testų rinkinius**.
* Visų lygmenų (srities, organizacijos, sistemos, deklaracijos) **konfigūracijos savybes**, kurių tipas `binary`.
* **Administratorių įkeliamus failus**, pvz., bendruomenės ir sistemos išteklius, ženklelius ir duomenų archyvus.
* **Testavimo sesijų įvestis** `interact` žingsniams, kuriuose įkeliami failai. 

Veiksmai, kuriems nereikia įkelti failų, toliau veiks. Taip pat veiks testavimo sesijų, kurioms nereikia naudotojų įkeliamų failų, vykdymas.

#### Kaip tai ištaisyti?

Antivirusinė paslauga įjungta, nes aplinkos kintamasis `ANTIVIRUS_SERVER_ENABLED` nustatytas į `true`.
Greitas sprendimas – nustatyti jį į `false`, kad antivirusinės patikros būtų laikinai išjungtos.

Tačiau norėdami problemą išspręsti visiškai, turėtumėte išsiaiškinti, kodėl sukonfigūruota paslauga neprisijungusi arba nepasiekiama
`gitb-ui` komponentui. Dabartinė konfigūracija (apibrėžta aplinkos kintamaisiais) yra tokia:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Įsitikinkite, kad Jūsų antivirusinė paslauga veikia ir yra pasiekiama `gitb-ui` pagal pateiktus aplinkos
kintamuosius. Taip pat galite remtis [antivirusinei patikrai skirtu skyriumi](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).