Serviciul de marcaj temporal de încredere este în prezent **dezactivat**, dar Test Bed este configurată să includă date de validare pe termen lung în semnăturile PDF (variabila de mediu `SIGNATURE_LT_ENABLED` este setată la `true`).

#### Care este impactul?

Datele de validare pe termen lung (certificate și informații de revocare, care produc semnături de nivel **B-LT** al PAdES baseline) pot fi adăugate doar semnăturilor care includ un marcaj temporal de încredere. Deoarece niciun serviciu de marcaj temporal nu este activat, nivelul B-LT configurat **nu va fi atins**. Rapoartele PDF configurate să includă semnături digitale vor fi în continuare generate și semnate, dar doar la nivelul de bază **B-B**, fără date de validare. Semnăturile digitale sunt opționale, deci acest lucru nu afectează în niciun fel operațiunile Test Bed.

#### Cum se remediază?

Trebuie fie să activați serviciul de marcaj temporal de încredere, fie, dacă datele de validare pe termen lung nu sunt necesare, să setați `SIGNATURE_LT_ENABLED` la `false`. Serviciul de marcaj temporal de încredere este gestionat prin variabile de mediu. Pentru a-l activa, adaptați configurarea componentei `gitb-ui` după cum urmează (presupunând utilizarea Docker Compose):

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
