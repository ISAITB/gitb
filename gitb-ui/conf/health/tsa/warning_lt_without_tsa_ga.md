Tá an tseirbhís iontaofa stampaí ama **díchumasaithe** faoi láthair, ach tá an Test Bed cumraithe chun sonraí bailíochtaithe fadtéarmacha a chur i sínithe PDF (tá an athróg timpeallachta `SIGNATURE_LT_ENABLED` socraithe go `true`).

#### Cad é an tionchar?

Ní féidir sonraí bailíochtaithe fadtéarmacha (teastais agus faisnéis chúlghairme, rud a fhágann go mbíonn sínithe ag leibhéal PAdES **B-LT**) a chur ach le sínithe a bhfuil stampa ama iontaofa acu. Toisc nach bhfuil aon tseirbhís stampaí ama cumasaithe, **ní bhainfear** an leibhéal B-LT atá cumraithe amach. Gintear agus sínítear tuarascálacha PDF atá cumraithe chun sínithe digiteacha a chur san áireamh fós, ach amháin ar an leibhéal bunúsach **B-B** agus gan aon sonraí bailíochtaithe. Tá sínithe digiteacha roghnach, mar sin ní chuireann sé seo isteach ar oibríochtaí an Test Bed ar chor ar bith.

#### Conas é seo a réiteach?

Ba cheart duit an tseirbhís iontaofa stampaí ama a chumasú nó, mura bhfuil sonraí bailíochtaithe fadtéarmacha ag teastáil, `SIGNATURE_LT_ENABLED` a shocrú go `false`. Bainistítear an tseirbhís iontaofa stampaí ama trí athróga timpeallachta. Chun í a chumasú, oiriúnaigh cumraíocht na comhpháirte `gitb-ui` mar seo a leanas (ag glacadh leis go n-úsáidtear Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Socraigh go true chun an tseirbhís a chumasú.
     - TSA_SERVER_ENABLED = true
     # Seoladh an óstaigh ar féidir leis an gcomhpháirt gitb-ui an tseirbhís stampaí ama a bhaint amach.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Roghnach: an t-uaslíon ama (i soicindí) le fanacht leis an tseirbhís stampaí ama (réamhshocrú 30).
     - TSA_SERVER_TIMEOUT = 30
     # Roghnach: socraigh go true más rud é go n-éilíonn an tseirbhís stampaí ama fíordheimhniú (fíordheimhniú bunúsach HTTP).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Roghnach: aitheantóir oibiachta an bheartais stampa ama le hiarraidh, má éilíonn an tseirbhís beartas áirithe.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Is iad `TSA_SERVER_ENABLED` agus `TSA_SERVER_URL` amháin is riachtanach. Is roghnach na socruithe eile agus is gá iad ach amháin má éilíonn an tseirbhís stampaí ama iad.

Tá tuilleadh eolais ar fáil sa [roinn a bhaineann le stampaí ama](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
