Naudotojo sąsajos ryšys neveikia tinkamai. Tai reiškia, kad `gitb-ui` komponentas negali
užmegzti serverio siunčiamų įvykių (server-sent events) ryšių su savo sąsaja (veikiančia naudotojo naršyklėje).

#### Kokia įtaka?

Kai tokių ryšių užmegzti nepavyksta, testavimo sesijos negalės prasidėti, kai jos vykdomos interaktyviai per
naudotojo sąsają (testai atrodys užstrigę ir niekada nepasistūmės į priekį). Atkreipkite dėmesį, kad nors testavimo sesijų
interaktyviai paleisti negalima, jas vis tiek galima paleisti:

* Per naudotojo sąsają pasirinkus paleisti testus **fone**.
* Per **REST API** (jei įjungtas).

#### Kaip tai ištaisyti?

Ryšio problemas dažniausiai lemia viena iš šių priežasčių:
* Neteisingai sukonfigūruoti Test Bed sąrankos **aplinkos kintamieji**, susiję su jo viešu kelio pateikimu.
* Neteisingai sukonfigūruotas **atvirkštinis tarpinis serveris** arba **užkarda**, esantys tarp Test Bed naudotojų ir `gitb-ui` komponento.

Pradėkite nuo **aplinkos kintamųjų**: turite užtikrinti, kad `gitb-ui` komponentas teisingai apibrėžia:
* Kintamąjį `TESTBED_HOME_LINK`, apibrėžiantį visą viešą kelią, kuriuo naudotojai pasiekia Test Bed. Šiuo metu jis nustatytas 
  į `%s`.
* Kintamąjį `AUTHENTICATION_COOKIE_PATH`, apibrėžiantį kelią, prie kurio priskirtas naudotojų sesijos slapukas. Šiuo metu jis 
  nustatytas į `%s`.
* (Neprivalomą) kintamąjį `WEB_CONTEXT_ROOT`, apibrėžiantį vidinę `gitb-ui` komponento žiniatinklio konteksto šaknį. Šiuo metu jis
  nustatytas į `%s`.

Dėl šių kintamųjų užtikrinkite, kad:
1. Visi kintamieji nustatyti į Jūsų tikėtas reikšmes.
2. Kintamasis `TESTBED_HOME_LINK` baigiasi `AUTHENTICATION_COOKIE_PATH`.
3. Jei apibrėžiate `WEB_CONTEXT_ROOT` ir [naudojate atvirkštinį tarpinį serverį](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   įsitikinkite, kad tarpinis serveris teisingai susieja viešą ir vidinį kelią.
4. Nė vienoje iš šių savybių nėra papildomų baigiamųjų pasvirųjų brūkšnių, dėl kurių jos taptų nenuoseklios.

Jei esate tikri, kad šie kintamieji nustatyti teisingai, likusi priežastis būtų **neteisingai sukonfigūruotas atvirkštinis tarpinis serveris
arba užkarda**. Serverio siunčiami įvykiai yra paprasti ilgai trunkantys HTTP atsakai (tipo `text/event-stream`), todėl turite užtikrinti,
kad:
* Joks tarpinis serveris ar užkarda neblokuoja ir nenutraukia ilgai trunkančių HTTP atsakų (patikrinkite tarpinio serverio skaitymo ar neveiklumo
  skirtąjį laiką, kuris turėtų būti bent kelios minutės).
* Joks tarpinis serveris nebuferizuoja ir nesuspaudžia Test Bed atsakų (žr. rekomendacijas dėl tarpinio serverio buferizavimo išjungimo).
* Tarpinis serveris perduoda naudotojų sesijos slapuką `gitb-ui` komponentui.

Atkreipkite dėmesį, kad kai naudotojai atidaro daug Test Bed naršyklės skirtukų per paprastą HTTP/1.1, naršyklės riboja ryšių skaičių
vienai svetainei (paprastai iki 6), todėl gali atsirasti vėlavimų. Naudojant **HTTP/2** Jūsų atvirkštiniame tarpiniame serveryje šio apribojimo išvengiama.
Priklausomai nuo konfigūracijos, atitinkamų klaidų taip pat galite rasti naršyklės tinklo stebėsenos skirtuke.

Daugiau informacijos rasite [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), ypač skyriuose apie
[prieigos URL nustatymą](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[pagrindinės konfigūracijos parengimą](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[atvirkštinio tarpinio serverio konfigūravimą](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) ir 
[užkardos konfigūravimą](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).