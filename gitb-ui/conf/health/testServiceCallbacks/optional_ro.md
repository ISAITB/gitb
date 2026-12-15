Apelurile inverse de la [serviciile de testare personalizate](https://www.itb.ec.europa.eu/docs/services/latest/) sunt **activate**, iar **cheile API** sunt **opționale**. Aceste apeluri inverse sunt efectuate în timpul sesiunilor de testare pentru a:

- Notifica motorul de testare să finalizeze pașii `receive` în așteptare (sau pașii `interact` gestionați de un handler).
- Trimite mesaje de adăugat în **jurnalul sesiunii de testare**.

Configurația actuală înseamnă că:

- Apelurile inverse REST sunt %s.
- Apelurile inverse SOAP sunt %s.
- Serviciile de testare pot include antetul HTTP `ITB-API-KEY` cu cheia lor API pentru a efectua apeluri inverse. Dacă este furnizată, cheia API este verificată, iar apelul invers este respins dacă este invalidă. Dacă nu este furnizată nicio cheie API, apelul invers este totuși acceptat.

Aceasta este o **etapă de tranziție** destinată să permită actualizarea treptată a serviciilor de testare existente, astfel încât acestea să furnizeze cheia API.

#### Care este impactul?

Cât timp cheile API sunt opționale, un serviciu extern ar putea trimite o notificare pentru orice sesiune de testare activă, atât timp cât îi cunoaște identificatorul. Din acest motiv, această setare trebuie considerată temporară.

Apelurile inverse acceptate fără cheie API sunt raportate drept avertismente în **jurnalul motorului de testare** (o dată pentru fiecare sesiune de testare și apelant), ceea ce permite identificarea serviciilor care trebuie încă actualizate. Acestea nu sunt incluse în jurnalele sesiunilor de testare.

#### Cum se finalizează tranziția?

Odată ce toate serviciile de testare furnizează cheia API, dezactivați opțiunea **Cheile API sunt opționale**, astfel încât cheile API să fie obligatorii pentru toate apelurile inverse. Puteți vizualiza și gestiona setările apelurilor inverse ale serviciilor de testare în [ecranul de administrare a sistemului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativ, puteți gestiona apelurile inverse și prin variabile de mediu setate pe componenta `gitb-ui`, după cum urmează:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Informații suplimentare despre variabilele de mediu disponibile se găsesc în [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
