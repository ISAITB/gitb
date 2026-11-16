**Níl** cumarsáid an innill tástála **ag obair i gceart**. Ciallaíonn sé seo nach bhfuil na comhpháirteanna `gitb-ui` agus `gitb-srv` in ann cumarsáid a dhéanamh lena chéile. Liostaítear thíos na tástálacha a rinneadh agus na hearráidí a tuairiscíodh.

**Tástáil 1:** Rochtain ó `gitb-ui` go `gitb-srv` - **%s**
```
%s
```

**Tástáil 2:** Rochtain ó `gitb-srv` go `gitb-ui` (nuashonruithe stádais seisiúin) - **%s**
```
%s
```

**Tástáil 3:** Rochtain ó `gitb-srv` go `gitb-ui` (cuardach acmhainne) - **%s**
```
%s
```

#### Cad é an tionchar?

Má tá cumarsáid idir `gitb-ui` agus `gitb-srv` as feidhm, ciallaíonn sé seo:
* Ní bheidh úsáideoirí in ann **seisiúin thástála a sheoladh**.
* Ní bheidh riarthóirí in ann **sainmhínithe cásanna tástála a fheiceáil**.

#### Conas é seo a réiteach?

Chun an fhadhb seo a réiteach, téigh trí na céimeanna seo a leanas in ord:
1. Cinntigh go bhfuil `gitb-srv` ag rith.
2. Más rud é go bhfuil [fréamh comhthéacs saincheaptha](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   socraithe agat do `gitb-ui` tríd an athróg `WEB_CONTEXT_ROOT`, cinntigh go bhfuil `REPOSITORY_ROOT_URL` de chuid `gitb-srv`
   socraithe dá réir. Tá siad seo socraithe faoi láthair mar `%s` agus `%s` faoi seach.
3. Cinntigh go meaitseálann na hathróga `HMAC_KEY` do `gitb-ui` agus `gitb-srv` a chéile. Faoi láthair, %s iad.
4. Seiceáil do shocrú líonraithe inmheánaigh chun a chinntiú nach gcuireann aon rud bac ar rochtain idir `gitb-ui` agus `gitb-srv`.

Chun tuilleadh eolais a fháil, féach an [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
