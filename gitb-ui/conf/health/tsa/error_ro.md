Serviciul de marcaj temporal de încredere este activat, dar nu funcționează corect. Verificarea serviciului a raportat următoarea eroare:
```
%1$s
```

#### Care este impactul?

Un serviciu de marcaj temporal de încredere activat, dar care nu funcționează, înseamnă că rapoartele PDF configurate să includă semnături digitale vor fi generate **fără marcaj temporal de încredere** în semnăturile lor. Aceasta înseamnă, de asemenea, că datele de validare pe termen lung (dacă `SIGNATURE_LT_ENABLED` este setat) nu pot fi adăugate acestor semnături. Acest lucru afectează:

* Rapoartele și certificatele de conformitate.
* Rapoartele cazurilor de testare și ale pașilor de testare.

Atâta timp cât această problemă persistă, nu va exista niciun impact asupra executării testelor, a altor acțiuni administrative sau a generării rapoartelor PDF. Fiecare cerere de marcaj temporal eșuată este înregistrată ca avertisment de componenta `gitb-ui`.

#### Cum se remediază?

Serviciul de marcaj temporal de încredere este activat deoarece variabila de mediu `TSA_SERVER_ENABLED` este setată la `true`.
O soluție rapidă este setarea acesteia la `false`, pentru a dezactiva temporar cererile de marcaje temporale (rapoartele vor fi atunci semnate și fără marcaje temporale).

Pentru o rezolvare completă, însă, investigați de ce serviciul configurat nu este accesibil de componenta `gitb-ui` sau nu acceptă cererile sale. Serviciul este configurat în prezent astfel (toate setările sunt variabile de mediu ale componentei `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Verificați dacă această adresă este corectă și accesibilă de `gitb-ui` (ținând cont de eventualul proxy configurat).
* `TSA_SERVER_TIMEOUT`: %3$s secunde. Acesta este timpul maxim de așteptare pentru serviciu (pentru conectare și pentru răspuns). Măriți-l dacă serviciul răspunde lent.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Dacă serviciul necesită autentificare, setați această valoare la `true` și furnizați credențialele (autentificare HTTP basic) prin `TSA_SERVER_USERNAME` și `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Dacă serviciul necesită o politică specifică de marcaj temporal, indicați aici identificatorul său de obiect (de exemplu `1.2.3.4`). În caz contrar, lăsați câmpul gol.

Pentru mai multe informații despre configurare, puteți consulta și [secțiunea privind marcajele temporale](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
