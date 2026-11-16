Testa dzinēja atpakaļizsaukumi **nedarbojas pareizi**. Testa dzinēja `gitb-srv` pārbaudē tika ziņota šāda kļūda:
```
%s
```

#### Kāda ir ietekme?

Kamēr komponents `gitb-srv` nedarbojas:
* Lietotāji nevarēs **palaist testa sesijas**.
* Administratori nevarēs **skatīt testa gadījumu definīcijas**.

#### Kā to novērst?

Lai novērstu šo problēmu, veiciet šādus soļus secīgi:
1. Pārliecinieties, ka `gitb-srv` darbojas.
2. Pārbaudiet iekšējā tīkla uzstādījumus, lai pārliecinātos, ka nekas nebloķē piekļuvi starp `gitb-ui` un `gitb-srv`.

Plašāku informāciju skatiet [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
