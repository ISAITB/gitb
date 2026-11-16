Is cosúil go bhfuil aisghlaonna an innill tástála **ag obair i gceart**. Ciallaíonn sé seo gur chóir go mbeadh comhpháirteanna seachtracha tástála agus córais atá faoi thástáil in ann glaoch ar an inneall tástála `gitb-srv`.

Úsáidtear aisghlaonna chuig an inneall tástála i dhá chás:
* Nuair a **fhaigheann** cásanna tástála **teachtaireachtaí** ó chórais atá faoi thástáil.
* Nuair a úsáidtear [seirbhísí síntí saincheaptha](https://www.itb.ec.europa.eu/docs/services/latest/) agus nuair a sholáthraíonn siad ionchur do
  **logchláir seisiún tástála**.

Éisteann críochphointí an innill tástála atá freagrach as seo faoi `CALLBACK_ROOT_URL` arna shainiú mar athróg
den chomhpháirt `gitb-srv` (agus Docker Compose in úsáid):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # URL fréimhe gach críochphointe aisghlaonna chuig an inneall tástála.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Is é `%s` an `CALLBACK_ROOT_URL` atá cumraithe faoi láthair.

Má tá tú ag súil le glaonna ar an inneall tástála mar a cuireadh síos orthu roimhe seo, cinntigh go bhfuil an URL seo cumraithe i gceart. Tabhair faoi deara go
bhraitheann an gá go mbeadh an t-inneall tástála inrochtana go poiblí nó go háitiúil ar do chásanna tástála, agus ar an gcaoi a n-éiríonn le seirbhísí tacaíochta tástála rochtain a fháil air. Chun tuilleadh eolais a fháil, féach an [roinn faoin URL rochtana](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
