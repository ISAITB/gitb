Tá an tseirbhís iontaofa stampaí ama **díchumasaithe** faoi láthair. Ní fadhb é seo toisc go bhfuil stampaí ama iontaofa go hiomlán roghnach.

Cuirfidh cumasú na seirbhíse stampaí ama iontaofa san áireamh i ngach tuarascáil PDF a ghintear, lena n-áirítear:
* Tuarascálacha agus teastais chomhréireachta.
* Tuarascálacha cásanna tástála agus céimeanna tástála.

Nuair a bhítear ag rith i **mód táirgthe**, is cleachtas maith stampaí ama iontaofa a chur san áireamh sna sínithe (roghnacha). Tabhair faoi deara go bhfuil stampaí ama, agus sínithe digiteacha ina n-iomláine, go hiomlán roghnach agus nach gcuireann a scipeáil isteach ar oibríochtaí an Test Bed ar chor ar bith.

#### Conas an tseirbhís a chumasú?

Bainistítear an tseirbhís iontaofa stampaí ama trí athróga timpeallachta. Chun an tseirbhís a chumasú, ní mór cumraíocht an chomhpháirt `gitb-ui` a oiriúnú mar seo a leanas (ag glacadh leis go n-úsáidtear Docker Compose):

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
