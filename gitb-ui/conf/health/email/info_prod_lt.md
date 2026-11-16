El. pašto (SMTP) paslauga šiuo metu **išjungta**. Kadangi veikiate **gamybos režimu**, verta
apsvarstyti galimybę įjungti el. laiškus. 

Test Bed egzemplioriuje, veikiančiame **gamybos režimu**, el. laiškus gali būti pageidautina įjungti, ypač kad naudotojai galėtų naudotis
Test Bed funkcija **susisiekti su pagalba**.

#### Kaip įjungti paslaugą?

Norėdami peržiūrėti, valdyti ir išbandyti el. pašto nustatymus, eikite į [sistemos administravimo ekraną](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Arba el. pašto nustatymus galite nurodyti ir aplinkos kintamaisiais, nustatytais `gitb-ui` komponentui, taip:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Daugiau informacijos apie galimus aplinkos kintamuosius rasite [el. paštui skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
[gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).