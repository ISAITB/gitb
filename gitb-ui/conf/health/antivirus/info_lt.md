Antivirusinės patikros paslauga šiuo metu **išjungta**. Tai nelaikoma problema, nes šiuo metu veikiate
**kūrimo režimu**. Kai paslauga įjungta, ji tikrina visus įkeliamus failus, pvz.:

* Bendruomenės administratorių **testų rinkinius**.
* Visų lygmenų (srities, organizacijos, sistemos, deklaracijos) **konfigūracijos savybes**, kurių tipas `binary`.
* **Administratorių įkeliamus failus**, pvz., bendruomenės ir sistemos išteklius, ženklelius ir duomenų archyvus.
* **Testavimo sesijų įvestis** `interact` žingsniams, kuriuose įkeliami failai. 

Test Bed egzempliorius, prieinamas galutiniams naudotojams, turėtų veikti **gamybos režimu**. Gamybiniam egzemplioriui
primygtinai rekomenduojama, nors ir neprivaloma, įjungti antivirusinės patikros paslaugą.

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
