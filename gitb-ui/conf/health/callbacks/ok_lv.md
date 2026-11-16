Testa dzinēja atpakaļizsaukumi, šķiet, **darbojas pareizi**. Tas nozīmē, ka ārējiem testa komponentiem un testējamām sistēmām
vajadzētu spēt izsaukt testa dzinēju `gitb-srv`.

Atpakaļizsaukumus uz testa dzinēju izmanto divos gadījumos:
* Kad testa gadījumi **saņem ziņojumus** no testējamām sistēmām.
* Kad tiek izmantoti [pielāgoti paplašinājumu pakalpojumi](https://www.itb.ec.europa.eu/docs/services/latest/), kas sniedz ievadi
  **testa sesiju žurnāliem**.

Par to atbildīgie testa dzinēja galapunkti darbojas zem `CALLBACK_ROOT_URL`, kas definēts kā komponenta `gitb-srv`
mainīgais (pieņemot, ka tiek izmantots Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Visu testa dzinēja atpakaļizsaukumu galapunktu saknes URL.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Pašlaik konfigurētais `CALLBACK_ROOT_URL` ir `%s`.

Ja gaidāt iepriekš aprakstītos izsaukumus uz testa dzinēju, pārliecinieties, ka šis URL ir konfigurēts pareizi. Ņemiet vērā, ka
tas, vai testa dzinējam jābūt publiski vai lokāli pieejamam, ir atkarīgs no Jūsu testa gadījumiem un no tā, kā testa dzinējam piekļūst
visi atbalsta testa pakalpojumi. Plašāku informāciju skatiet [piekļuves URL sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
