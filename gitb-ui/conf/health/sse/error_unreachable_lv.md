Saziņa ar lietotāja saskarni nedarbojas pareizi. Tas nozīmē, ka komponents `gitb-ui` nespēj
izveidot servera sūtīto notikumu savienojumus ar savu priekšgalu (kas darbojas lietotāja pārlūkprogrammā).

#### Kāda ir ietekme?

Ja šādus savienojumus nevar izveidot, testa sesijas nevarēs sākties, kad tās tiek izpildītas interaktīvi, izmantojot
lietotāja saskarni (testi šķitīs uzkārušies un nekad neturpināsies). Ņemiet vērā, ka, lai gan testa sesijas nevar palaist
interaktīvi, to joprojām var izdarīt:

* Izmantojot lietotāja saskarni, izvēloties palaist testus **fonā**.
* Izmantojot **REST API** (ja iespējots).

#### Kā to novērst?

Saziņas problēmas parasti rodas šādu iemeslu dēļ:
* Nepareizi konfigurēti **vides mainīgie** Test Bed uzstādījumos attiecībā uz tā publisko ceļu.
* Nepareizi konfigurēts **reversais starpniekserveris** vai **ugunsmūris** starp lietotājiem, kas piekļūst Test Bed, un komponentu `gitb-ui`.

Sākot ar **vides mainīgajiem**, jāpārliecinās, ka komponents `gitb-ui` pareizi definē:
* Mainīgo `TESTBED_HOME_LINK`, kas definē pilno publisko ceļu, kurā lietotāji piekļūst Test Bed. Pašlaik tas ir iestatīts
  uz `%s`.
* Mainīgo `AUTHENTICATION_COOKIE_PATH`, kas definē ceļu, kuram ir piesaistīta lietotāju sesijas sīkdatne. Pašlaik tas ir
  iestatīts uz `%s`.
* (Neobligāti) mainīgo `WEB_CONTEXT_ROOT`, kas definē komponenta `gitb-ui` iekšējo tīmekļa konteksta sakni. Pašlaik tas ir
  iestatīts uz `%s`.

Attiecībā uz šiem mainīgajiem pārliecinieties, ka:
1. Visi mainīgie ir iestatīti uz Jūsu gaidītajām vērtībām.
2. Mainīgais `TESTBED_HOME_LINK` beidzas ar `AUTHENTICATION_COOKIE_PATH`.
3. Ja definējat `WEB_CONTEXT_ROOT` un [izmantojat reverso starpniekserveri](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   pārliecinieties, ka starpniekserveris pareizi veic atbilstību starp publisko un iekšējo ceļu.
4. Nevienā no šīm īpašībām nav liekas noslēdzošās slīpsvītras, kas radītu neatbilstību.

Ja esat pārliecināts, ka šie mainīgie ir iestatīti pareizi, atlikušais cēlonis ir **nepareizi konfigurēts reversais starpniekserveris
vai ugunsmūris**. Servera sūtītie notikumi ir vienkāršas ilgstošas HTTP atbildes (veida `text/event-stream`), tāpēc jāpārliecinās, ka:
* Neviens starpniekserveris vai ugunsmūris nebloķē vai nepārtrauc ilgstošas HTTP atbildes (pārbaudiet starpniekservera lasīšanas vai dīkstāves
  noildzes, kurām jābūt iestatītām uz vismaz dažām minūtēm).
* Neviens starpniekserveris nebuferizē vai nesaspiež Test Bed atbildes (skatiet ieteikumus par starpniekservera buferizācijas atspējošanu).
* Starpniekserveris nodod lietotāju sesijas sīkdatni komponentam `gitb-ui`.

Ņemiet vērā, ka, ja lietotāji atver daudzas Test Bed pārlūkprogrammas cilnes, izmantojot vienkāršu HTTP/1.1, pārlūkprogrammas ierobežo savienojumu skaitu
uz vietni (parasti līdz 6), kas var izraisīt aizkavēšanos. **HTTP/2** izmantošana reversajā starpniekserverī novērš šo ierobežojumu.
Atkarībā no konfigurācijas atbilstošās kļūdas varat atrast arī pārlūkprogrammas tīkla uzraudzības cilnē.

Plašāku informāciju skatiet [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), un it īpaši sadaļās par
[piekļuves URL noteikšanu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[pamatkonfigurācijas sagatavošanu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[reversā starpniekservera konfigurēšanu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) un 
[ugunsmūra konfigurēšanu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
