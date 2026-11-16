De communicatie met de gebruikersinterface werkt niet correct. Dit betekent dat het onderdeel `gitb-ui` geen verbindingen met server-sent events kan tot stand brengen met de frontend (die in de browser van de gebruiker draait).

#### Wat is de impact?

Wanneer dergelijke verbindingen niet tot stand kunnen worden gebracht, kunnen testsessies niet starten wanneer ze interactief via de gebruikersinterface worden uitgevoerd (tests lijken dan te blijven hangen en gaan nooit verder). Let op: hoewel testsessies niet interactief kunnen worden gestart, is het nog steeds mogelijk dit te doen:

* Via de gebruikersinterface, door te kiezen om tests op de **achtergrond** te starten.
* Via de **REST API** (indien ingeschakeld).

#### Hoe lost u dit op?

Communicatieproblemen worden doorgaans veroorzaakt door:
* Verkeerd geconfigureerde **omgevingsvariabelen** in de opzet van het Test Bed met betrekking tot de openbare padblootstelling.
* Een verkeerd geconfigureerde **reverse proxy** of **firewall** tussen de gebruikers die het Test Bed openen en het onderdeel `gitb-ui`.

Begin met de **omgevingsvariabelen** en controleer of het onderdeel `gitb-ui` het volgende correct definieert:
* Variabele `TESTBED_HOME_LINK` die het volledige openbare pad definieert waarop gebruikers het Test Bed openen. Deze is momenteel ingesteld op
  `%s`.
* Variabele `AUTHENTICATION_COOKIE_PATH` die het pad definieert waarop de sessiecookie van de gebruikers wordt toegewezen. Deze is momenteel ingesteld op
  `%s`.
* (Optioneel) variabele `WEB_CONTEXT_ROOT` die de interne web-context-root van het onderdeel `gitb-ui` definieert. Deze is momenteel ingesteld op
  `%s`.

Controleer met betrekking tot deze variabelen het volgende:
1. Alle variabelen zijn ingesteld op de waarden die u verwacht.
2. De variabele `TESTBED_HOME_LINK` eindigt op `AUTHENTICATION_COOKIE_PATH`.
3. Als u een `WEB_CONTEXT_ROOT` definieert en [een reverse proxy gebruikt](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   controleer dan of de proxy correct tussen het openbare pad en het interne pad vertaalt.
4. Er staan geen extra slashes aan het einde van een van deze eigenschappen die ze inconsistent zouden maken.

Als u zeker weet dat deze variabelen correct zijn ingesteld, is de overgebleven oorzaak een verkeerd geconfigureerde **reverse proxy of firewall**. Server-sent events zijn gewone langlevende HTTP-antwoorden (van het type `text/event-stream`), dus u moet ervoor zorgen dat:
* Geen enkele proxy of firewall langlevende HTTP-antwoorden blokkeert of beëindigt (controleer eventuele lees- of inactiviteits-time-outs van de proxy, die minimaal enkele minuten moeten zijn).
* Geen enkele proxy de antwoorden van het Test Bed bufferd of comprimeert (zie de aanbevelingen voor het uitschakelen van proxybuffering).
* De proxy de sessiecookie van de gebruikers doorgeeft aan het onderdeel `gitb-ui`.

Let op: wanneer gebruikers veel browsertabbladen van het Test Bed openen via gewoon HTTP/1.1, beperken browsers het aantal verbindingen per site (doorgaans tot 6), wat tot vertragingen kan leiden. Het gebruik van **HTTP/2** bij uw reverse proxy voorkomt deze beperking.
Afhankelijk van de configuratie kunt u relevante fouten ook vinden in het netwerkoverzicht van uw browser.

Voor meer informatie kunt u de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen, en met name de secties over
[het bepalen van de toegangs-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[het voorbereiden van de basisconfiguratie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[het configureren van een reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), en
[het configureren van uw firewall](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
