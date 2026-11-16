Apelurile inverse din partea [serviciilor de testare personalizate](https://www.itb.ec.europa.eu/docs/services/latest/) sunt **dezactivate**. Astfel de apeluri inverse ar fi efectuate în timpul sesiunilor de testare pentru a:

- Notifica motorul de testare să finalizeze pașii `receive` aflați în așteptare (sau pașii `interact` activați prin gestionar).
- Trimite mesaje care vor fi adăugate în **jurnalul sesiunii de testare**.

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
