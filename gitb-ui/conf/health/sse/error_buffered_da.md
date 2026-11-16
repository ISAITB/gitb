Kommunikationen med brugerfladen **forsinkes**. Det betyder, at komponenten `gitb-ui` kan åbne en forbindelse med server-sent events til sin frontend (som kører i brugerens browser), men at de hændelser, den sender, ikke leveres med det samme.

#### Hvad er konsekvensen?

Opdateringer fra kørende testsessioner (f.eks. fremskridt i testtrin eller anmodninger om brugerinput) når brugerfladen forsinket eller i bølger. Når tests udføres interaktivt via brugerfladen, kan de se ud til at hænge eller skride frem med lange forsinkelser. Bemærk, at det stadig er muligt at udføre tests uden at afhænge af denne kommunikation:
* Via brugerfladen, ved at vælge at starte tests i **baggrunden**.
* Via **REST-API'et** (hvis det er aktiveret).

#### Hvordan løses dette?

Dette skyldes typisk en **reverse proxy** (eller en anden netværkskomponent), der er placeret mellem brugerne og komponenten `gitb-ui`, og som buffer svarene. Buffering af svar skal deaktiveres for Test Bed's stier, for eksempel:
* For **nginx** sættes `proxy_buffering off;` (Test Bed sender også en svar-header `X-Accel-Buffering: no`, der som standard slår buffering fra for nginx, medmindre proxyen er konfigureret til at ignorere den via `proxy_ignore_headers`).
* For **Apache HTTP Server** anvendes `flushpackets=on` i `ProxyPass`-definitionen.
* For **HAProxy** anvendes ikke `option http-buffer-request`, og det sikres, at der ikke anvendes komprimering på `text/event-stream`-svar.
* For **Kubernetes ingress-controllere** anvendes de tilsvarende annotationer for at deaktivere proxy-buffering.

Det skal også sikres, at komprimering (f.eks. gzip), som proxyen anvender, ikke er aktiveret for `text/event-stream`-svar.

Yderligere oplysninger findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), og især afsnittet om [opsætning af en reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
