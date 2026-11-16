Serviciul de marcaj temporal de încredere este în prezent **dezactivat**. Acest lucru nu este o problemă, deoarece marcajele temporale de încredere sunt complet opționale.

Activarea serviciului va include marcaje temporale de încredere în toate rapoartele PDF generate, inclusiv:
* Rapoartele și certificatele de conformitate.
* Rapoartele cazurilor de testare și ale pașilor de testare.

Atunci când rulează în **modul de producție**, includerea marcajelor temporale de încredere ca parte a semnăturilor (opționale) ar fi o practică bună. Rețineți că marcajele temporale, și semnăturile digitale în ansamblu, sunt complet opționale, iar omiterea lor nu va afecta în niciun fel operațiunile Test Bed.

#### Cum se activează serviciul?

Serviciul de marcaj temporal de încredere este gestionat prin variabile de mediu. Pentru a activa serviciul, adaptați configurarea componentei `gitb-ui` după cum urmează (presupunând utilizarea Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Setați la true pentru a activa serviciul.
     - TSA_SERVER_ENABLED = true
     # Adresa gazdei la care serviciul de marcaj temporal poate fi accesat de gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Opțional: timpul maxim (în secunde) de așteptare pentru serviciul de marcaj temporal (30 implicit).
     - TSA_SERVER_TIMEOUT = 30
     # Opțional: setați la true dacă serviciul de marcaj temporal necesită autentificare (autentificare HTTP basic).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Opțional: identificatorul de obiect al politicii de marcaj temporal de solicitat, dacă serviciul necesită una specifică.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Doar `TSA_SERVER_ENABLED` și `TSA_SERVER_URL` sunt obligatorii. Celelalte setări sunt opționale și sunt necesare doar dacă serviciul de marcaj temporal le solicită.

Informații suplimentare sunt disponibile în [secțiunea privind marcajele temporale](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
