Tá aisghlaonna ó [sheirbhísí tástála saincheaptha](https://www.itb.ec.europa.eu/docs/services/latest/) **cumasaithe** agus ceanglaíonn siad **eochracha API** bailí a chur i láthair. Déantar aisghlaonna den sórt sin le linn seisiún tástála chun:

- Fógra a thabhairt don inneall tástála chun céimeanna `receive` ar feitheamh (nó céimeanna `interact` a bhfuil láimhseálaí cumasaithe acu) a chur i gcrích.
- Teachtaireachtaí a sheoladh le cur le **logchlár an tseisiúin thástála**.

Ciallaíonn an chumraíocht reatha:

- Tá aisghlaonna REST %s.
- Tá aisghlaonna SOAP %s.
- Ní mór do sheirbhísí tástála an ceanntásc HTTP `ITB-API-KEY` a chur san áireamh le heochair API bhailí chun aisghlaonna a dhéanamh.

#### Conas socruithe aisghlaonna a bhainistiú?

Chun socruithe aisghlaonna seirbhíse tástála a fheiceáil agus a bhainistiú, téigh go dtí an [scáileán riaracháin córais](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Nó is féidir leat aisghlaonna a bhainistiú trí athróga timpeallachta atá socraithe ar an gcomhpháirt `gitb-ui` mar seo a leanas:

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
  ...
```

Tá tuilleadh eolais maidir leis na hathróga timpeallachta atá ar fáil sa [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

