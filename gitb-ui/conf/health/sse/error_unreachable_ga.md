Níl cumarsáid an chomhéadain úsáideora ag obair i gceart. Ciallaíonn sé seo nach bhfuil an chomhpháirt `gitb-ui` in ann naisc teagmhas arna seoladh ag an bhfreastalaí a bhunú lena tosaphointe (atá ag rith i mbrabhsálaí an úsáideora).

#### Cad é an tionchar?

Nuair nach féidir naisc den sórt sin a bhunú, ní bheidh seisiúin thástála in ann tosú nuair a dhéantar iad a rith go hidirghníomhach tríd an gcomhéadan úsáideora (beidh cuma chrochta ar thástálacha agus ní rachaidh siad ar aghaidh choíche). Tabhair faoi deara cé nach féidir seisiúin thástála a sheoladh go hidirghníomhach, go bhfuil sé fós indéanta é sin a dhéanamh:

* Tríd an gcomhéadan úsáideora, ag roghnú tástálacha a sheoladh sa **chúlra**.
* Tríd an **API REST** (má tá sé cumasaithe).

#### Conas é seo a réiteach?

De ghnáth is de bharr ceann amháin díobh seo a leanas atá fadhbanna cumarsáide:
* **Athróga timpeallachta** mícumraithe i socrú an Test Bed maidir lena nochtadh cosáin phoiblí.
* **Sirtháscaire droim ar ais** nó **balla dóiteáin** mícumraithe atá suite idir úsáideoirí a rochtain ar an Test Bed agus an chomhpháirt `gitb-ui`.

Ag tosú leis na **hathróga timpeallachta**, ní mór duit a chinntiú go sainíonn an chomhpháirt `gitb-ui` i gceart:
* An athróg `TESTBED_HOME_LINK` a shainíonn an cosán poiblí iomlán lena rochtanaíonn úsáideoirí an Test Bed. Tá sé seo socraithe
  go `%s` faoi láthair.
* An athróg `AUTHENTICATION_COOKIE_PATH` a shainíonn an cosán a mhapáiltear fianán seisiúin na n-úsáideoirí air. Tá sé seo
  socraithe go `%s` faoi láthair.
* (Roghnach) an athróg `WEB_CONTEXT_ROOT` a shainíonn fréamh comhthéacs gréasáin inmheánach na comhpháirte `gitb-ui`. Tá sé seo
  socraithe go `%s` faoi láthair.

Maidir leis na hathróga seo, cinntigh go bhfuil:
1. Gach athróg socraithe leis na luachanna a bhfuil tú ag súil leo.
2. An athróg `TESTBED_HOME_LINK` ag críochnú leis an `AUTHENTICATION_COOKIE_PATH`.
3. Má shainíonn tú `WEB_CONTEXT_ROOT` agus [má úsáideann tú sirtháscaire droim ar ais](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   cinntigh go mapálann an sirtháscaire i gceart idir an cosán poiblí agus an ceann inmheánach.
4. Níl aon slaiseanna breise ar an gcúl in aon cheann de na hairíonna seo a dhéanfadh neamhchomhsheasmhach iad.

Má tá tú cinnte go bhfuil na hathróga seo socraithe i gceart, is é **sirtháscaire droim ar ais nó balla dóiteáin mícumraithe** an chúis eile. Is freagraí HTTP fadsaolacha simplí (de chineál `text/event-stream`) iad teagmhais arna seoladh ag an bhfreastalaí, mar sin ní mór duit a chinntiú go bhfuil:
* Aon sirtháscaire nó balla dóiteáin atá i bhfeidhm nach gcuireann bac ar fhreagraí HTTP fadsaolacha nó nach gcuireann deireadh leo (seiceáil aon teorainneacha ama léite nó díomhaoin sirtháscaire, ba cheart iad a shocrú go cúpla nóiméad ar a laghad).
* Aon sirtháscaire nach stórálann freagraí an Test Bed sa mhaolán ná nach gcomhbhrúann iad (féach na moltaí chun maolánú sirtháscaire a dhíchumasú).
* An sirtháscaire ag cur fhianán seisiúin na n-úsáideoirí ar aghaidh chuig an gcomhpháirt `gitb-ui`.

Tabhair faoi deara nuair a osclaíonn úsáideoirí go leor cluaisíní brabhsálaí den Test Bed thar HTTP/1.1 simplí, go gcuireann brabhsálaithe teorainn le líon na naisc in aghaidh an tsuímh (6 de ghnáth), rud a d'fhéadfadh moilleanna a chruthú. Seachnaíonn úsáid **HTTP/2** ag do shirtháscaire droim ar ais an teorainn seo.
Ag brath ar an gcumraíocht, d'fhéadfá earráidí ábhartha a aimsiú freisin i gcluaisín monatóireachta líonra do bhrabhsálaí.

Chun tuilleadh eolais a fháil, féach an [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), agus go sonrach na ranna ar
[an URL rochtana a chinneadh](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[an bunchumraíocht a ullmhú](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[sirtháscaire droim ar ais a chumrú](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), agus 
[do bhalla dóiteáin a chumrú](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
