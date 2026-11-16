Komunikacija korisničkog sučelja **je odgođena**. To znači da komponenta `gitb-ui` može otvoriti vezu
događaja koje šalje poslužitelj (server-sent events) sa svojim frontendom (koji radi u korisnikovu pregledniku), ali događaji koje šalje
ne isporučuju se odmah.

#### Kakav je utjecaj?

Ažuriranja pokrenutih testnih sesija (npr. napredak koraka testa ili zahtjevi za unos korisnika) stizat će u korisničko sučelje
kasno ili u naletima. Kada se testovi izvršavaju interaktivno putem korisničkog sučelja, može se činiti da zastoje ili
napreduju s dugim kašnjenjima. Napominjemo da je testove i dalje moguće izvršavati bez oslanjanja na ovu komunikaciju:
* Putem korisničkog sučelja, odabirom pokretanja testova u **pozadini**.
* Putem **REST API-ja** (ako je omogućen).

#### Kako to riješiti?

To je obično posljedica **obrnutog proxyja** (ili druge mrežne komponente) smještenog između korisnika i komponente `gitb-ui`
koji sprema odgovore u međuspremnik. Potrebno je onemogućiti međuspremanje odgovora za putove sustava Test Bed, na primjer:
* Za **nginx** postavite `proxy_buffering off;` (Test Bed šalje i zaglavlje odgovora `X-Accel-Buffering: no` koje
  prema zadanim postavkama isključuje međuspremanje u nginxu, osim ako je proxy konfiguriran da ga zanemaruje putem `proxy_ignore_headers`).
* Za **Apache HTTP Server** koristite `flushpackets=on` u definiciji `ProxyPass`.
* Za **HAProxy** nemojte koristiti `option http-buffer-request` i provjerite da se na odgovore tipa `text/event-stream`
  ne primjenjuje kompresija.
* Za **Kubernetes ingress kontrolere** primijenite ekvivalentne anotacije za onemogućavanje međuspremanja proxyja.

Provjerite i da kompresija (npr. gzip) koju primjenjuje proxy nije omogućena za odgovore tipa `text/event-stream`.

Više informacija potražite u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), a posebno u odjeljku o
[konfiguriranju obrnutog proxyja](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
