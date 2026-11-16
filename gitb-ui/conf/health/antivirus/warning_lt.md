Antivirusinės patikros paslauga šiuo metu **išjungta**. Kadangi veikiate **gamybos režimu**,
tai laikoma svarbiu pažeidžiamumu, kurį reikia pašalinti. 

#### Kokia įtaka?

Išjungta antivirusinės patikros paslauga neiššaukia klaidų, tačiau tai reiškia, kad naudotojų įkeliami failai šiuo metu
netikrinami. Tokie įkėlimai apima:

* Bendruomenės administratorių **testų rinkinius**.
* Visų lygmenų (srities, organizacijos, sistemos, deklaracijos) **konfigūracijos savybes**, kurių tipas `binary`.
* **Administratorių įkeliamus failus**, pvz., bendruomenės ir sistemos išteklius, ženklelius ir duomenų archyvus.
* **Testavimo sesijų įvestis** `interact` žingsniams, kuriuose įkeliami failai. 

Kadangi veikiate **gamybos režimu**, daroma prielaida, kad Jūsų Test Bed egzemplioriumi naudojasi galutiniai naudotojai.
Priklausomai nuo Jūsų testų konfigūracijos, galite būti pažeidžiami kenkėjiškų failų, kuriuos įkelia ne administratoriai
ir kurie liks neaptikti.

#### Kaip įjungti paslaugą?

Antivirusinė paslauga valdoma aplinkos kintamaisiais. Norėdami ją įjungti, turėtumėte pakeisti `gitb-ui` komponento
konfigūraciją taip (darant prielaidą, kad naudojamas Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nustatykite true, kad paslauga būtų įjungta.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Pagrindinio kompiuterio adresas, kuriuo gitb-ui gali pasiekti antivirusinės patikros paslaugą.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Prievadas, kuriuo antivirusinės patikros paslauga klausosi.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Daugiau informacijos rasite [antivirusinei patikrai skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
[gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).