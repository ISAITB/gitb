Comunicațiile interfeței utilizatorului nu funcționează corect. Aceasta înseamnă că componenta `gitb-ui` nu poate stabili conexiuni cu evenimente trimise de server cu interfața sa (care rulează în browserul utilizatorului).

#### Care este impactul?

Atunci când aceste conexiuni nu pot fi stabilite, sesiunile de testare nu vor putea porni atunci când sunt executate interactiv prin interfața utilizatorului (testele vor părea blocate și nu vor progresa niciodată). Rețineți că, deși sesiunile de testare nu pot fi lansate interactiv, este totuși posibil să le lansați:

* Prin interfața utilizatorului, selectând lansarea testelor în **fundal**.
* Prin **API-ul REST** (dacă este activat).

#### Cum se remediază?

Problemele de comunicare se datorează, de regulă, fie:
* Variabilelor de mediu configurate greșit în configurarea Test Bed privind expunerea căii publice.
* Unui **proxy invers** sau unui **firewall** configurat greșit, situat între utilizatorii care accesează Test Bed și componenta `gitb-ui`.

Începând cu **variabilele de mediu**, trebuie să vă asigurați că componenta `gitb-ui` definește corect:
* Variabila `TESTBED_HOME_LINK`, care definește calea publică completă prin care utilizatorii accesează Test Bed. Aceasta este setată în prezent la `%s`.
* Variabila `AUTHENTICATION_COOKIE_PATH`, care definește calea la care este mapat cookie-ul de sesiune al utilizatorilor. Aceasta este setată în prezent la `%s`.
* (Opțional) variabila `WEB_CONTEXT_ROOT`, care definește rădăcina internă a contextului web a componentei `gitb-ui`. Aceasta este setată în prezent la `%s`.

În ceea ce privește aceste variabile, asigurați-vă că:
1. Toate variabilele sunt setate la valorile așteptate.
2. Variabila `TESTBED_HOME_LINK` se termină cu `AUTHENTICATION_COOKIE_PATH`.
3. Dacă definiți un `WEB_CONTEXT_ROOT` și [utilizați un proxy invers](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   asigurați-vă că proxy-ul face corect corespondența între calea publică și cea internă.
4. Nu există bare oblice finale suplimentare în niciuna dintre aceste proprietăți, care le-ar face inconsistente.

Dacă sunteți sigur că aceste variabile sunt configurate corect, cauza rămasă ar fi un **proxy invers sau un firewall configurat greșit**. Evenimentele trimise de server sunt simple răspunsuri HTTP de lungă durată (de tip `text/event-stream`), prin urmare trebuie să vă asigurați că:
* Niciun proxy sau firewall instalat nu blochează sau nu întrerupe răspunsurile HTTP de lungă durată (verificați eventualele timeout-uri de citire sau de inactivitate ale proxy-ului, care ar trebui să fie setate cel puțin la câteva minute).
* Niciun proxy nu stochează în memorie tampon și nu comprimă răspunsurile Test Bed (consultați recomandările pentru dezactivarea stocării în memorie tampon a proxy-ului).
* Proxy-ul transmite cookie-ul de sesiune al utilizatorilor către componenta `gitb-ui`.

Rețineți că atunci când utilizatorii deschid multe file ale browserului cu Test Bed prin HTTP/1.1 simplu, browserele limitează numărul de conexiuni per site (de regulă la 6), ceea ce poate duce la întârzieri. Utilizarea **HTTP/2** la proxy-ul invers evită această limitare. În funcție de configurare, este posibil să găsiți erori relevante și în fila de monitorizare a rețelei din browserul dumneavoastră.

Pentru mai multe informații, consultați [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), și în special secțiunile despre
[determinarea URL-ului de acces](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[pregătirea configurării de bază](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[configurarea unui proxy invers](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) și
[configurarea firewall-ului](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
