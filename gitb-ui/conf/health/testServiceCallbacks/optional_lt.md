Atgaliniai iškvietimai iš [pasirinktinių testavimo paslaugų](https://www.itb.ec.europa.eu/docs/services/latest/) yra **įjungti**, o **API raktai** nustatyti kaip **neprivalomi**. Tokie atgaliniai iškvietimai atliekami testavimo sesijų metu, siekiant:

- Pranešti testavimo varikliui, kad būtų užbaigti laukiantys `receive` žingsniai (arba `interact` žingsniai su apdorotoju).
- Siųsti pranešimus, kurie bus pridėti į **testavimo sesijos žurnalą**.

Dabartinė konfigūracija reiškia, kad:

- REST atgaliniai iškvietimai: %s.
- SOAP atgaliniai iškvietimai: %s.
- Testavimo paslaugos gali įtraukti HTTP antraštę `ITB-API-KEY` su savo API raktu, atlikdamos atgalinius iškvietimus. Jei raktas pateiktas, jis patikrinamas, o iškvietimas atmetamas, jei raktas netinkamas. Jei API raktas nepateiktas, atgalinis iškvietimas vis tiek priimamas.

Tai **pereinamasis etapas**, skirtas leisti esamoms testavimo paslaugoms palaipsniui atnaujinti ir pateikti savo API raktą.

#### Koks yra poveikis?

Kol API raktai yra neprivalomi, bet kuri išorinė paslauga gali siųsti pranešimą bet kuriai aktyviai testavimo sesijai, jei žino jos testavimo sesijos identifikatorių. Dėl šios priežasties šis nustatymas turėtų būti laikomas laikinu.

Atgaliniai iškvietimai, priimti be API rakto, pateikiami kaip įspėjimai testavimo variklio žurnale (kartą vienai testavimo sesijai ir iškvietėjui), todėl galite nustatyti paslaugas, kurias dar reikia atnaujinti. Jie į testavimo sesijų žurnalus neįtraukiami.

#### Kaip užbaigti perėjimą?

Kai visos testavimo paslaugos pateiks savo API raktą, išjunkite parinktį **API raktai yra neprivalomi**, kad API raktai būtų privalomi visiems atgaliniams iškvietimams. Testavimo paslaugų atgalinių iškvietimų nustatymus galite peržiūrėti ir tvarkyti [sistemos administravimo ekrane](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Be to, atgalinius iškvietimus galite tvarkyti ir per aplinkos kintamuosius, nustatytus `gitb-ui` komponente, taip:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Daugiau informacijos apie galimus aplinkos kintamuosius pateikta [diegimo gamybinėje aplinkoje vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
