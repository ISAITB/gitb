Pielāgotais %s pakalpojums ar identifikatoru `%s` **nedarbojas pareizi**. Pakalpojuma pārbaudē tika ziņota šāda kļūda:
```
%s
```

#### Kāda ir ietekme?

Ja šis testa pakalpojums tiek aktīvi izmantots testa gadījumos kā attiecīgo testa soļu apstrādātājs, šie soļi beigsies
ar kļūmēm. Lai noteiktu, kur šis pakalpojums tiek izmantots, meklējiet %s soļus, kuru atribūtā `handler` ir definēts `$DOMAIN{%s}`.

#### Kā to novērst?

Lai novērstu šo problēmu:
1. Pārliecinieties, ka pakalpojums ir sasniedzams adresē `%s`.
2. Pārliecinieties, ka pakalpojuma darbība `getModuleDefinition()` ir ieviesta.

Ja šis pakalpojums netiek izmantots testos vai ir paredzēts, ka tas ir bezsaistē, tas jāiestata kā **neuzraudzīts**. To
var izdarīt, [rediģējot pakalpojuma informāciju](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Plašāku informāciju par statusa pārbaudei izmantoto darbību `getModuleDefinition()` skatiet
[GITB testa pakalpojumu dokumentācijā](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
