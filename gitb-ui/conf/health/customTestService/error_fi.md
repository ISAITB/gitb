Mukautettu palvelu (%s), jonka tunniste on `%s`, **ei toimi oikein**. Palvelun tarkistus ilmoitti seuraavan virheen:
```
%s
```

#### Mikä on vaikutus?

Jos tätä testipalvelua käytetään aktiivisesti testitapauksissa asianomaisten testivaiheiden käsittelijänä, nämä vaiheet
epäonnistuvat. Selvitä palvelun käyttökohdat etsimällä %s-vaiheita, joiden `handler`-attribuuttina on `$DOMAIN{%s}`.

#### Miten tämä korjataan?

Ratkaise ongelma seuraavasti:
1. Varmista, että palvelu on tavoitettavissa osoitteessa `%s`.
2. Varmista, että palvelun `getModuleDefinition()`-toiminto on toteutettu.

Jos palvelua ei käytetä testeissä tai sen odotetaan olevan pois verkosta, aseta se tilaan **ei seurata**. Tämä
onnistuu [palvelun tietoja muokattaessa](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Lisätietoja tilatarkistuksessa käytettävästä `getModuleDefinition()`-toiminnosta on
[GITB-testipalvelujen dokumentaatiossa](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
