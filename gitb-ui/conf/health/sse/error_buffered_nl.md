De communicatie met de gebruikersinterface **wordt vertraagd**. Dit betekent dat het onderdeel `gitb-ui` een verbinding met server-sent events kan openen met de frontend (die in de browser van de gebruiker draait), maar dat de verzonden gebeurtenissen niet direct worden afgeleverd.

#### Wat is de impact?

Updates van lopende testsessies (bijvoorbeeld de voortgang van teststappen of verzoeken om invoer van gebruikers) bereiken de gebruikersinterface laat of in stoten. Wanneer tests interactief via de gebruikersinterface worden uitgevoerd, kan het lijken alsof ze blijven hangen of met lange vertragingen verdergaan. Let op: het is nog steeds mogelijk tests uit te voeren zonder op deze communicatie te vertrouwen:
* Via de gebruikersinterface, door te kiezen om tests op de **achtergrond** te starten.
* Via de **REST API** (indien ingeschakeld).

#### Hoe lost u dit op?

Dit komt doorgaans door een **reverse proxy** (of een ander netwerkonderdeel) tussen gebruikers en het onderdeel `gitb-ui`, die antwoorden bufferd. U moet de bufferopslag van antwoorden voor de paden van het Test Bed uitschakelen, bijvoorbeeld:
* Voor **nginx** stelt u `proxy_buffering off;` in (het Test Bed stuurt ook een antwoordheader `X-Accel-Buffering: no` die bufferen voor nginx standaard uitschakelt, tenzij de proxy is geconfigureerd om die te negeren via `proxy_ignore_headers`).
* Voor **Apache HTTP Server** gebruikt u `flushpackets=on` in de `ProxyPass`-definitie.
* Voor **HAProxy** gebruikt u geen `option http-buffer-request` en past u geen compressie toe op `text/event-stream`-antwoorden.
* Voor **Kubernetes ingress-controllers** past u de equivalente annotaties toe om proxybuffering uit te schakelen.

Zorg er ook voor dat eventuele compressie (bijvoorbeeld gzip) door de proxy niet is ingeschakeld voor `text/event-stream`-antwoorden.

Voor meer informatie kunt u de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen, en met name de sectie over
[het configureren van een reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
