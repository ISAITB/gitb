Tá an tseirbhís scanta frithvíris **díchumasaithe** faoi láthair. Ós rud é go bhfuil tú ag rith i **mód táirgthe**, meastar gur leochaileacht thábhachtach é seo atá le réiteach.

#### Cad é an tionchar?

Ní ardóidh seirbhís scanta frithvíris dhíchumasaithe earráidí ach ciallaíonn sé nach scanltar uaslódálacha comhad na n-úsáideoirí faoi láthair. Folaíonn uaslódálacha den sórt sin:

* **Sraitheanna tástála** ó riarthóirí pobail.
* **Airíonna cumraíochta** ar gach leibhéal (fearann, eagraíocht, córas, ráiteas) de chineál `binary`.
* **Uaslódálacha riarthóra** ar nós acmhainní pobail agus córais, suaitheantais, agus cartlanna sonraí.
* **Ionchuir seisiúin thástála** do chéimeanna `interact` ar uaslódálacha comhad iad.

Ós rud é go bhfuil tú ag rith i **mód táirgthe**, glactar leis go bhfuil úsáideoirí deiridh ag rochtain ar do chás den Test Bed. Ag brath ar chumraíocht do thástálacha, d'fhéadfá a bheith leochaileach do chomhaid mhailíseacha a uaslódálann úsáideoirí neamhriarthóra nach mbraithfear.

#### Conas an tseirbhís a chumasú?

Bainistítear an tseirbhís frithvíris trí athróga timpeallachta. Chun an tseirbhís a chumasú ba cheart duit cumraíocht na comhpháirte `gitb-ui` a oiriúnú mar seo a leanas (agus Docker Compose in úsáid):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Socraigh go true chun an tseirbhís a chumasú.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Seoladh an óstaigh ar féidir le gitb-ui an tseirbhís scanta frithvíris a bhaint amach air.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # An calafort ar a bhfuil an tseirbhís scanta frithvíris ag éisteacht.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Tá tuilleadh eolais ar fáil sa [roinn a bhaineann le frithvíreas](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
