Saziņa ar lietotāja saskarni **tiek aizkavēta**. Tas nozīmē, ka komponents `gitb-ui` spēj atvērt
servera sūtīto notikumu savienojumu ar savu priekšgalu (kas darbojas lietotāja pārlūkprogrammā), taču
tā sūtītie notikumi netiek piegādāti nekavējoties.

#### Kāda ir ietekme?

Atjauninājumi no darbojošām testa sesijām (piem., testa soļu progress vai pieprasījumi pēc lietotāja ievades) lietotāja saskarni sasniegs
ar kavēšanos vai pa porcijām. Ja testi tiek izpildīti interaktīvi, izmantojot lietotāja saskarni, var šķist, ka tie uzkaras vai
norit ar lielu kavēšanos. Ņemiet vērā, ka testus joprojām var izpildīt, nepaļaujoties uz šo saziņu:
* Izmantojot lietotāja saskarni, izvēloties palaist testus **fonā**.
* Izmantojot **REST API** (ja iespējots).

#### Kā to novērst?

Tas parasti ir saistīts ar **reverso starpniekserveri** (vai citu tīkla komponentu), kas atrodas starp lietotājiem un komponentu `gitb-ui`
un buferizē atbildes. Jums jāatspējo atbilžu buferizācija Test Bed ceļiem, piemēram:
* **nginx** gadījumā iestatiet `proxy_buffering off;` (Test Bed nosūta arī atbildes galveni `X-Accel-Buffering: no`, kas
  pēc noklusējuma izslēdz buferizāciju nginx, ja vien starpniekserveris nav konfigurēts to ignorēt, izmantojot `proxy_ignore_headers`).
* **Apache HTTP Server** gadījumā izmantojiet `flushpackets=on` definīcijā `ProxyPass`.
* **HAProxy** gadījumā neizmantojiet `option http-buffer-request` un pārliecinieties, ka `text/event-stream`
  atbildēm netiek lietota saspiešana.
* **Kubernetes ingress kontrolieriem** lietojiet līdzvērtīgas anotācijas, lai atspējotu starpniekservera buferizāciju.

Pārliecinieties arī, ka starpniekservera lietotā saspiešana (piem., gzip) nav iespējota `text/event-stream` atbildēm.

Plašāku informāciju skatiet [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), un it īpaši sadaļā par
[reversā starpniekservera konfigurēšanu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
