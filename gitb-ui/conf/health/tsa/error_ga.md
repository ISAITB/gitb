Tá an tseirbhís iontaofa stampaí ama cumasaithe, ach níl sí ag obair i gceart. Thuairisc seiceáil na seirbhíse an earráid seo a leanas:
```
%1$s
```

#### Cad é an tionchar?

Ciallaíonn seirbhís iontaofa stampaí ama atá cumasaithe ach nach bhfeidhmíonn go ngintear tuarascálacha PDF atá cumraithe chun sínithe digiteacha a chur san áireamh **gan stampa ama iontaofa** ina sínithe. Ciallaíonn sé seo freisin nach féidir sonraí bailíochtaithe fadtéarmacha a chur leis na sínithe seo (má tá `SIGNATURE_LT_ENABLED` socraithe). Téann sé seo i bhfeidhm ar:

* Tuarascálacha agus teastais chomhréireachta.
* Tuarascálacha cásanna tástála agus céimeanna tástála.

Fad a mhaireann an fhadhb seo, ní bheidh aon tionchar ar thástálacha a rith, ar ghníomhartha riaracháin eile ná ar thuarascálacha PDF a ghiniúint. Déantar gach iarratas stampa ama a theip a logáil mar rabhadh ag an gcomhpháirt `gitb-ui`.

#### Conas é seo a réiteach?

Tá an tseirbhís iontaofa stampaí ama cumasaithe toisc go bhfuil an athróg timpeallachta `TSA_SERVER_ENABLED` socraithe go `true`. Réiteach tapa is ea é seo a shocrú go `false` chun na hiarratais stampa ama a dhíghníomhachtú go sealadach (sínítear tuarascálacha ansin gan stampaí ama freisin).

Chun an fhadhb seo a réiteach go hiomlán, ba cheart imscrúdú a dhéanamh ar an gcúis nach bhfuil an tseirbhís chumraithe inrochtana don chomhpháirt `gitb-ui` nó nach nglacann sí a hiarratais. Tá an tseirbhís cumraithe mar seo a leanas (is athróga timpeallachta de chomhpháirt `gitb-ui` na socruithe go léir):

* `TSA_SERVER_URL`: `%2$s`. Seiceáil go bhfuil an seoladh seo ceart agus go bhfuil sé inrochtana ag `gitb-ui` (ag cur aon seachfhreastalaí san áireamh).
* `TSA_SERVER_TIMEOUT`: %3$s soicind. Is é seo an t-uaslíon ama le fanacht leis an tseirbhís (le ceangal a dhéanamh agus freagra a fháil). Méadaigh é más mall a fhreagraíonn an tseirbhís.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Má éilíonn an tseirbhís fíordheimhniú, socraigh go `true` é agus soláthair na dintiúir (fíordheimhniú bunúsach HTTP) trí `TSA_SERVER_USERNAME` agus `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Má éilíonn an tseirbhís beartas stampa ama ar leith, socraigh a haitheantóir oibiachta (m.sh. `1.2.3.4`) anseo. Seachas sin, fág folamh é.

Tá tuilleadh eolais ar fáil sa [roinn a bhaineann le stampaí ama](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
