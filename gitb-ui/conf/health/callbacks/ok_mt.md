Is-sejħiet lura tal-magna tat-test jidhru li qed **jaħdmu sew**. Dan ifisser li l-komponenti esterni tat-test u s-sistemi li qed jiġu ttestjati
għandhom ikunu jistgħu jsejjħu l-magna tat-test `gitb-srv`.

Is-sejħiet lura lill-magna tat-test jintużaw f'żewġ każijiet:
* Meta l-każijiet tat-test **jirċievu messaġġi** minn sistemi li qed jiġu ttestjati.
* Meta jintużaw [servizzi ta' estensjoni personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) u jipprovdu input lir-
  **reġistri tas-sessjonijiet tat-test**.

Il-punti finali tal-magna tat-test responsabbli għal dan jisimgħu taħt `CALLBACK_ROOT_URL` definita bħala varjabbli
tal-komponent `gitb-srv` (b'assunzjoni li qed jintuża Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # L-URL għeruq tal-punti finali kollha tas-sejħiet lura lejn il-magna tat-test.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Il-`CALLBACK_ROOT_URL` ikkonfigurata bħalissa hija `%s`.

Jekk qed tistenna sejħiet lill-magna tat-test kif deskritt qabel, ara li dan l-URL huwa kkonfigurat sew. Innota li
jekk il-magna tat-test għandhiex tkun aċċessibbli pubblikament jew lokalment jiddependi mill-każijiet tat-test tiegħek, u minn kif il-magna tat-test tiġi aċċessata minn
kwalunkwe servizz tat-test ta' appoġġ. Għal aktar informazzjoni irreferi għat-[taqsima dwar l-URL tal-aċċess](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).