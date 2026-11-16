Il-komunikazzjonijiet tal-interfaċja tal-utent **qed jiġu ttardjati**. Dan ifisser li l-komponent `gitb-ui` jista' jiftaħ
konnessjoni ta' avvenimenti mibgħuta mis-server (server-sent events) mal-frontend tiegħu (li jaħdem fil-browser tal-utent), iżda l-avvenimenti li jibgħat ma
jaslux immedjatament.

#### X'inhu l-impatt?

L-aġġornamenti mis-sessjonijiet tat-test li jkunu għaddejjin (eż. il-progress tal-passi tat-test, jew talbiet għal input mill-utent) se jaslu fl-interfaċja tal-utent
tard, jew f'daqqiet. Meta t-testijiet jitwettqu b'mod interattiv permezz tal-interfaċja tal-utent jistgħu jidhru li waqfu jew
jipprogressaw b'dewmien twil. Innota li xorta huwa possibbli li jitwettqu t-testijiet mingħajr ma wieħed jistrieħ fuq din il-komunikazzjoni:
* Permezz tal-interfaċja tal-utent, billi tagħżel li tibda t-testijiet fl-**isfond**.
* Permezz tal-**API REST** (jekk attivata).

#### Kif jissolva dan?

Dan normalment huwa dovut għal **reverse proxy** (jew komponent ieħor tan-netwerk) li jinsab bejn l-utenti u l-komponent `gitb-ui`
u li jaħżen it-tweġibiet fil-buffer. Trid tiddiżattiva l-buffering tat-tweġibiet għall-paths tat-Test Bed, per eżempju:
* Għal **nginx**, stabbilixxi `proxy_buffering off;` (it-Test Bed jibgħat ukoll header tat-tweġiba `X-Accel-Buffering: no` li
  jiddiżattiva l-buffering għal nginx awtomatikament, sakemm il-proxy ma jkunx ikkonfigurat biex jinjorah permezz ta' `proxy_ignore_headers`).
* Għal **Apache HTTP Server**, uża `flushpackets=on` fid-definizzjoni ta' `ProxyPass`.
* Għal **HAProxy**, tużax `option http-buffer-request` u ara li ma tiġi applikata ebda kompressjoni għat-tweġibiet `text/event-stream`.
* Għal **Kubernetes ingress controllers**, applika l-annotazzjonijiet ekwivalenti biex tiddiżattiva l-buffering tal-proxy.

Ara wkoll li kwalunkwe kompressjoni (eż. gzip) applikata mill-proxy mhijiex attivata għat-tweġibiet `text/event-stream`.

Għal aktar informazzjoni tista' tirreferi għall-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), u speċifikament għat-taqsima dwar
il-[konfigurazzjoni ta' reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
