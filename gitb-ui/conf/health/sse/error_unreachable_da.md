Kommunikationen med brugerfladen fungerer **ikke korrekt**. Det betyder, at komponenten `gitb-ui` ikke kan etablere forbindelser med server-sent events til sin frontend (som kører i brugerens browser).

#### Hvad er konsekvensen?

Når sådanne forbindelser ikke kan etableres, kan testsessioner ikke starte, når de udføres interaktivt via brugerfladen (tests vil se ud til at hænge og aldrig fortsætte). Bemærk, at selvom testsessioner ikke kan startes interaktivt, er det stadig muligt at gøre det:

* Via brugerfladen, ved at vælge at starte tests i **baggrunden**.
* Via **REST-API'et** (hvis det er aktiveret).

#### Hvordan løses dette?

Kommunikationsproblemer skyldes typisk enten:
* Forkert konfigurerede **miljøvariabler** i Test Bed's opsætning vedrørende dens offentlige sti.
* En forkert konfigureret **reverse proxy** eller **firewall**, der er placeret mellem brugerne, der tilgår Test Bed, og komponenten `gitb-ui`.

Med udgangspunkt i **miljøvariablerne** skal det sikres, at komponenten `gitb-ui` definerer følgende korrekt:
* Variablen `TESTBED_HOME_LINK`, der definerer den fulde offentlige sti, brugerne tilgår Test Bed via. Den er aktuelt sat til `%s`.
* Variablen `AUTHENTICATION_COOKIE_PATH`, der definerer den sti, som brugernes sessionscookie er knyttet til. Den er aktuelt sat til `%s`.
* (Valgfri) variablen `WEB_CONTEXT_ROOT`, der definerer den interne web-kontekstrod for komponenten `gitb-ui`. Den er aktuelt sat til `%s`.

For disse variabler skal det sikres, at:
1. Alle variabler er sat til de værdier, der forventes.
2. Variablen `TESTBED_HOME_LINK` ender med `AUTHENTICATION_COOKIE_PATH`.
3. Hvis der defineres en `WEB_CONTEXT_ROOT`, og der [anvendes en reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), skal det sikres, at proxyen korrekt mapper mellem den offentlige sti og den interne.
4. Der ikke er overflødige skråstreger til sidst i nogen af disse egenskaber, som ville gøre dem inkonsistente.

Hvis det er sikkert, at disse variabler er korrekt opsat, er den resterende årsag en **forkert konfigureret reverse proxy eller firewall**. Server-sent events er almindelige langvarige HTTP-svar (af typen `text/event-stream`), så det skal sikres, at:
* Ingen proxy eller firewall blokerer eller afbryder langvarige HTTP-svar (kontrollér eventuelle timeouts for læsning eller inaktivitet i proxyen, som bør være sat til mindst et par minutter).
* Ingen proxy buffer'er eller komprimerer svarene fra Test Bed (se anbefalingerne om deaktivering af proxy-buffering).
* Proxyen videresender brugernes sessionscookie til komponenten `gitb-ui`.

Bemærk, at når brugere åbner mange browserfaner til Test Bed over almindelig HTTP/1.1, begrænser browsere antallet af forbindelser pr. websted (typisk til 6), hvilket kan medføre forsinkelser. Brug af **HTTP/2** i reverse proxyen undgår denne begrænsning. Afhængigt af konfigurationen kan der også findes relevante fejl i browserens netværksovervågning.

Yderligere oplysninger findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), og især afsnittene om [bestemmelse af adgangs-URL'en](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[forberedelse af den grundlæggende konfiguration](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[opsætning af en reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) og
[opsætning af firewall](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
