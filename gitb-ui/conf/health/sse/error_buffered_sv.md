Kommunikationen med användargränssnittet **fördröjs**. Detta innebär att komponenten `gitb-ui` kan öppna en anslutning för server-sända händelser (server-sent events) med sitt användargränssnitt (som körs i användarens webbläsare), men att händelserna inte levereras omedelbart.

#### Vad är konsekvensen?

Uppdateringar från pågående testsessioner (till exempel teststegens förlopp eller förfrågningar om användarindata) når användargränssnittet sent eller i skurar. När tester körs interaktivt via användargränssnittet kan de verka hänga sig eller fortskrida med långa fördröjningar. Observera att det fortfarande är möjligt att köra tester utan att förlita sig på denna kommunikation:
* Via användargränssnittet, genom att välja att starta tester i **bakgrunden**.
* Via **REST-API:et** (om det är aktiverat).

#### Hur åtgärdas detta?

Detta beror vanligtvis på en **omvänd proxy** (eller annan nätverkskomponent) mellan användarna och komponenten `gitb-ui` som buffrar svaren. Buffring av svar behöver inaktiveras för Test Bed-sökvägarna, till exempel:
* För **nginx**, sätt `proxy_buffering off;` (Test Bed skickar även svarshuvudet `X-Accel-Buffering: no` som stänger av buffring för nginx som standard, om inte proxyn är konfigurerad att ignorera det via `proxy_ignore_headers`).
* För **Apache HTTP Server**, använd `flushpackets=on` i `ProxyPass`-definitionen.
* För **HAProxy**, använd inte `option http-buffer-request` och säkerställ att ingen komprimering tillämpas på svar av typen `text/event-stream`.
* För **Kubernetes ingress-controllers**, tillämpa motsvarande annoteringar för att inaktivera proxybuffring.

Säkerställ också att eventuell komprimering (till exempel gzip) som proxyn tillämpar inte är aktiverad för svar av typen `text/event-stream`.

Mer information finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), särskilt avsnittet om [konfiguration av en omvänd proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
