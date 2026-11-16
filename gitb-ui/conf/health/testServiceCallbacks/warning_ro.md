Apelurile inverse din partea [serviciilor de testare personalizate](https://www.itb.ec.europa.eu/docs/services/latest/) sunt **activate**, dar nu necesită furnizarea unor **chei API** valide. Astfel de apeluri inverse sunt efectuate în timpul sesiunilor de testare pentru a:

- Notifica motorul de testare să finalizeze pașii `receive` aflați în așteptare (sau pașii `interact` activați prin gestionar).
- Trimite mesaje care vor fi adăugate în **jurnalul sesiunii de testare**.

Configurarea actuală înseamnă că:

- Apelurile inverse REST sunt %s.
- Apelurile inverse SOAP sunt %s.
- Serviciile de testare nu trebuie să furnizeze o cheie API validă pentru a efectua apeluri inverse.

Dat fiind că rulați în **modul de producție**, aceasta este considerată o potențială vulnerabilitate care trebuie remediată.

#### Care este impactul?

Atunci când API-urile de apel invers ale serviciilor de testare sunt activate, dar cheile API nu sunt necesare, un serviciu extern ar putea trimite o notificare pentru orice sesiune de testare activă, atâta timp cât cunoaște identificatorul sesiunii de testare. În plus, chiar dacă sesiunile de testare specifice nu sunt afectate, motorul de testare va procesa cererile primite pe API-urile sale de apel invers înainte de a le respinge, ceea ce duce la utilizarea inutilă a resurselor.

#### Cum se gestionează setările apelurilor inverse?

Pentru a vizualiza și gestiona setările apelurilor inverse ale serviciilor de testare, accesați [ecranul de administrare a sistemului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternativ, puteți gestiona apelurile inverse și prin variabile de mediu definite pentru componenta `gitb-ui`, după cum urmează:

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
  ...
```

Informații suplimentare despre variabilele de mediu disponibile sunt incluse în [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
