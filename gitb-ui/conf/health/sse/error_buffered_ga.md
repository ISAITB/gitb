Tá cumarsáid an chomhéadain úsáideora **á moill**. Ciallaíonn sé seo go bhfuil an chomhpháirt `gitb-ui` in ann nasc teagmhas arna sheoladh ag an bhfreastalaí a oscailt lena tosaphointe (atá ag rith i mbrabhsálaí an úsáideora), ach nach seachadtar na teagmhais a sheolann sí láithreach.

#### Cad é an tionchar?

Sroichfidh nuashonruithe ó sheisiúin thástála atá ag rith (e.g. dul chun cinn céimeanna tástála, nó iarratais ar ionchur úsáideora) an comhéadan úsáideora go déanach, nó i mbuillí. Nuair a dhéantar tástálacha go hidirghníomhach tríd an gcomhéadan úsáideora, d'fhéadfadh sé dealramh a bheith orthu go bhfuil siad crochta nó ag dul chun cinn le moilleanna fada. Tabhair faoi deara go bhfuil sé fós indéanta tástálacha a rith gan brath ar an gcumarsáid seo:
* Tríd an gcomhéadan úsáideora, ag roghnú tástálacha a sheoladh sa **chúlra**.
* Tríd an **API REST** (má tá sé cumasaithe).

#### Conas é seo a réiteach?

De ghnáth is de bharr **sirtháscaire droim ar ais** (nó comhpháirte líonra eile) atá suite idir úsáideoirí agus an chomhpháirt `gitb-ui` a stórálann freagraí sa maolán atá an fhadhb seo. Ní mór duit maolánú freagraí a dhíchumasú do chosáin an Test Bed, mar shampla:
* I gcás **nginx**, socraigh `proxy_buffering off;` (seolann an Test Bed ceanntásc freagra `X-Accel-Buffering: no` freisin
  a mhúchann maolánú do nginx de réir réamhshocraithe, mura bhfuil an sirtháscaire cumraithe chun neamhaird a dhéanamh de trí `proxy_ignore_headers`).
* I gcás **Apache HTTP Server**, úsáid `flushpackets=on` sa sainmhíniú `ProxyPass`.
* I gcás **HAProxy**, ná húsáid `option http-buffer-request` agus cinntigh nach gcuirtear aon chomhbhrú i bhfeidhm ar fhreagraí `text/event-stream`.
* I gcás **rialtóirí isteach Kubernetes**, cuir na nótaí coibhéiseacha i bhfeidhm chun maolánú sirtháscaire a dhíchumasú.

Cinntigh freisin nach bhfuil aon chomhbhrú (e.g. gzip) a chuireann an sirtháscaire i bhfeidhm cumasaithe do fhreagraí `text/event-stream`.

Chun tuilleadh eolais a fháil, féach an [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), agus go sonrach an roinn ar
[sirtháscaire droim ar ais a chumrú](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
