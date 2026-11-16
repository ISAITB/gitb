Comunicațiile interfeței utilizatorului **sunt întârziate**. Aceasta înseamnă că componenta `gitb-ui` poate deschide o conexiune cu evenimente trimise de server (server-sent events) cu interfața sa (care rulează în browserul utilizatorului), dar evenimentele trimise nu sunt livrate imediat.

#### Care este impactul?

Actualizările din sesiunile de testare în curs (de exemplu, progresul pașilor de testare sau cererile de date de intrare din partea utilizatorului) vor ajunge în interfața utilizatorului cu întârziere sau în rafale. Atunci când testele sunt executate interactiv prin interfața utilizatorului, acestea pot părea blocate sau pot progresa cu întârzieri mari. Rețineți că este în continuare posibil să executați teste fără a depinde de această comunicare:
* Prin interfața utilizatorului, selectând lansarea testelor în **fundal**.
* Prin **API-ul REST** (dacă este activat).

#### Cum se remediază?

Aceasta se datorează, de regulă, unui **proxy invers** (sau altei componente de rețea) situat între utilizatori și componenta `gitb-ui`, care stochează în memorie tampon răspunsurile. Trebuie să dezactivați stocarea în memorie tampon a răspunsurilor pentru căile Test Bed, de exemplu:
* Pentru **nginx**, setați `proxy_buffering off;` (Test Bed trimite și un antet de răspuns `X-Accel-Buffering: no`, care dezactivează implicit stocarea în memorie tampon pentru nginx, cu excepția cazului în care proxy-ul este configurat să ignore acest antet prin `proxy_ignore_headers`).
* Pentru **Apache HTTP Server**, utilizați `flushpackets=on` în definiția `ProxyPass`.
* Pentru **HAProxy**, nu utilizați `option http-buffer-request` și asigurați-vă că nu se aplică nicio compresie pentru răspunsurile `text/event-stream`.
* Pentru **controlerele de ingress Kubernetes**, aplicați adnotările echivalente pentru a dezactiva stocarea în memorie tampon a proxy-ului.

Asigurați-vă, de asemenea, că orice compresie (de exemplu, gzip) aplicată de proxy nu este activată pentru răspunsurile `text/event-stream`.

Pentru mai multe informații, consultați [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), și în special secțiunea despre
[configurarea unui proxy invers](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
