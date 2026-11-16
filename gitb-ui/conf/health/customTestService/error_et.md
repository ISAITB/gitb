Kohandatud %s teenus tunnusega `%s` **ei tööta õigesti**. Teenuse kontroll teatas järgmisest veast:
```
%s
```

#### Milline on mõju?

Kui seda testteenust kasutatakse aktiivselt testjuhtumites asjakohaste testisammude töötlejana, ebaõnnestuvad need
sammud. Selle teenuse kasutuskohtade leidmiseks otsige %s samme, mis määravad atribuudi `handler` väärtuseks `$DOMAIN{%s}`.

#### Kuidas seda lahendada?

Probleemi lahendamiseks:
1. Veenduge, et teenus on kättesaadav aadressil `%s`.
2. Veenduge, et teenuse operatsioon `getModuleDefinition()` on realiseeritud. 

Kui seda teenust testides ei kasutata või see on eeldatavalt võrguühenduseta, peaksite selle seadma **seiramata**. Seda
saab teha [teenuse teabe muutmisel](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Olekukontrolliks kasutatava operatsiooni `getModuleDefinition()` kohta leiate lisateavet
[GITB testteenuste dokumentatsioonist](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
