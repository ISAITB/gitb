Testavimo variklio atgalinių iškvietimų galiniai taškai yra **localhost adresai**. Tai reiškia, kad testavimo komponentai ir
testuojamos sistemos gali kreiptis į `gitb-srv` testavimo variklį tik tuo atveju, jei yra tame pačiame kompiuteryje, o jei tokių kreipimųsi
tikimasi, paprastai kils klaidų. Jei tiesioginių kreipimųsi į testavimo variklį nesitikima, problemų nebus.

Atgaliniai iškvietimai į testavimo variklį naudojami dviem atvejais:
* Kai testavimo atvejai **gauna pranešimus** iš testuojamų sistemų.
* Kai naudojamos [pasirinktinės plėtinių paslaugos](https://www.itb.ec.europa.eu/docs/services/latest/) ir jos pateikia duomenis 
  **testavimo sesijų žurnalams**.

Už tai atsakingi testavimo variklio galiniai taškai veikia pagal `CALLBACK_ROOT_URL`, apibrėžtą kaip `gitb-srv` komponento kintamasis
(darant prielaidą, kad naudojamas Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Visų testavimo variklio atgalinių iškvietimų galinių taškų šakninis URL.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Šiuo metu sukonfigūruotas `CALLBACK_ROOT_URL` yra `%s`.

Jei tikitės anksčiau aprašytų kreipimųsi į testavimo variklį, įsitikinkite, kad šis URL sukonfigūruotas teisingai. Atkreipkite dėmesį, kad
tai, ar testavimo variklis turi būti pasiekiamas viešai, ar tik vietoje, priklauso nuo Jūsų testavimo atvejų ir nuo to, kaip prie testavimo variklio prisijungia
palaikančios testavimo paslaugos. Daugiau informacijos rasite [prieigos URL skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).