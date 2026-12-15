Tá aisghlaonna ó [sheirbhísí tástála saincheaptha](https://www.itb.ec.europa.eu/docs/services/latest/) **cumasaithe** agus **eochracha API** socraithe mar **roghnach**. Déantar na haisghlaonna seo le linn seisiúin tástála chun:

- Fógra a thabhairt don innill tástála chun céimeanna `receive` atá ar feitheamh a chríochnú (nó céimeanna `interact` le láimhseálaí).
- Teachtaireachtaí a sheoladh le cur leis an **logchomhad seisiúin tástála**.

Ciallaíonn an chumraíocht reatha go:

- Tá aisghlaonna REST: %s.
- Tá aisghlaonna SOAP: %s.
- Féadfaidh seirbhísí tástála an ceanntásc HTTP `ITB-API-KEY` a chur san áireamh lena n-eochair API nuair a dhéanann siad aisghlaonna. Má sholáthraítear é, déantar an eochair API a fhíorú, agus diúltaítear don aisghlao más neamhbhailí í. Mura soláthraítear eochair API, glactar leis an aisghlao fós.

Is **céim idirthrasnach** é seo, atá beartaithe chun ligean do sheirbhísí tástála atá ann cheana a nuashonrú de réir a chéile agus a n-eochair API a sholáthar.

#### Cad é an tionchar?

Fad a bhíonn eochracha API roghnach, d'fhéadfadh seirbhís sheachtrach fógra a sheoladh le haghaidh seisiún tástála gníomhach ar bith, a bhfuil a aitheantóir seisiúin tástála ar eolas aici. Dá bhrí sin, ba cheart an socrú seo a mheas mar shealadach.

Tuairiscítear aisghlaonna a glacadh gan eochair API mar bharráin i logchomhad an innill tástála (uair amháin in aghaidh an seisiúin tástála agus an ghlaoiteora), rud a ligeann duit na seirbhísí a bhfuil nuashonrú fós de dhíth orthu a aithint. Ní chuirtear san áireamh iad i logchomhaid na seisiún tástála.

#### Conas an t-aistriú a chríochnú?

Nuair a sholáthraíonn gach seirbhís tástála a heochair API, díchumasaigh an rogha **Tá eochracha API roghnach**, ionas go mbeidh eochracha API riachtanach do gach aisghlao. Is féidir leat socruithe aisghlaonna na seirbhísí tástála a fheiceáil agus a bhainistiú sa [scáileán riaracháin córais](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

As an gcéad dul síos, is féidir leat aisghlaonna a bhainistiú freisin trí athróga timpeallachta atá socraithe ar an gcomhpháirt `gitb-ui` mar seo a leanas:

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

Tá tuilleadh eolais maidir leis na hathróga timpeallachta atá ar fáil sa [treoir shuiteála do tháirgeadh](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
