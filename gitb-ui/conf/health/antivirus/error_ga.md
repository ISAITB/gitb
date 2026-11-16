Tá an tseirbhís scanta frithvíris cumasaithe ach níl sí ag obair i gceart. Thuairisc seiceáil na seirbhíse an earráid seo a leanas:
```
%s
```

#### Cad é an tionchar?

Má tá seirbhís frithvíris cumasaithe ach gan feidhmiú, **teipfidh** ar aon uaslódáil comhad ag úsáideoirí. Folaíonn uaslódálacha den sórt sin:
* **Sraitheanna tástála** ó riarthóirí pobail.
* **Airíonna cumraíochta** ar gach leibhéal (fearann, eagraíocht, córas, ráiteas) de chineál `binary`.
* **Uaslódálacha riarthóra** ar nós acmhainní pobail agus córais, suaitheantais, agus cartlanna sonraí.
* **Ionchuir seisiúin thástála** do chéimeanna `interact` ar uaslódálacha comhad iad.

Leanfaidh gníomhartha nach mbaineann le huaslódáil comhad d'oibriú. Tabhair faoi deara freisin go n-oibreoidh rith seisiún tástála nach n-iarrann uaslódálacha úsáideora.

#### Conas é seo a réiteach?

Tá an tseirbhís frithvíris cumasaithe toisc go bhfuil an athróg timpeallachta `ANTIVIRUS_SERVER_ENABLED` socraithe go `true`.
Réiteach tapa is ea é seo a shocrú go `false` chun na scanadh frithvíris a dhíghníomhachtú go sealadach.

Chun é seo a réiteach go hiomlán, áfach, ba cheart duit imscrúdú a dhéanamh ar an gcúis go bhfuil an tseirbhís chumraithe as líne nó nach bhfuil rochtain ag an gcomhpháirt `gitb-ui` uirthi. Seo a leanas an chumraíocht reatha (sainithe trí athróga timpeallachta):
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Cinntigh go bhfuil do sheirbhís frithvíris ag rith agus inrochtana ag `gitb-ui` bunaithe ar na hathróga timpeallachta a soláthraíodh. Is féidir leat tagairt a dhéanamh freisin don [roinn a bhaineann le frithvíreas](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
