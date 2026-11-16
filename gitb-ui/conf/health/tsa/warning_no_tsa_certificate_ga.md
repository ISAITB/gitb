Tá an tseirbhís iontaofa stampaí ama **cumasaithe** agus **ag obair**, ach **níl teastas na seirbhíse** san áireamh sna stampaí ama a sholáthraíonn sí. Ag an am céanna, tá an Test Bed cumraithe chun sonraí bailíochtaithe fadtéarmacha a chur i sínithe PDF (tá an athróg timpeallachta `SIGNATURE_LT_ENABLED` socraithe go `true`).

#### Cad é an tionchar?

Bailítear sonraí bailíochtaithe fadtéarmacha (teastais agus faisnéis chúlghairme, rud a fhágann go mbíonn sínithe ag leibhéal PAdES **B-LT**) freisin don teastas na seirbhíse a d'eisigh an stampa ama iontaofa. Toisc nach soláthraíonn an tseirbhís a teastas, **ní féidir sonraí bailíochtaithe a chur leis an stampa ama**. Gintear agus sínítear tuarascálacha PDF atá cumraithe chun sínithe digiteacha a chur san áireamh fós, le stampa ama iontaofa agus le sonraí bailíochtaithe theastas an tsínitheora. Ach féadfaidh bailíochtóirí nach bhfuil in ann teastas na seirbhíse stampaí ama a fháil ar dhóigh eile gan an stampa ama a fhíorú. Tá sínithe digiteacha roghnach, mar sin ní chuireann sé seo isteach ar oibríochtaí an Test Bed ar chor ar bith.

#### Conas é seo a réiteach?

Cuireann iarratais stampaí ama iarraidh ar an tseirbhís i gcónaí a teastas a chur san áireamh, mar sin is rogha de chuid na seirbhíse a bhfuil tú ag úsáid í é seo. Ba cheart seirbhís a úsáid a chuireann a teastas san áireamh sna stampaí ama a eisíonn sí, nó, mura bhfuil sonraí bailíochtaithe fadtéarmacha ag teastáil, `SIGNATURE_LT_ENABLED` a shocrú go `false`. Tá an tseirbhís cumraithe mar seo a leanas (is athróga timpeallachta de chomhpháirt `gitb-ui` na socruithe go léir):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s soicind
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Tá tuilleadh eolais shocraithe ar fáil sa [roinn a bhaineann le stampaí ama](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
