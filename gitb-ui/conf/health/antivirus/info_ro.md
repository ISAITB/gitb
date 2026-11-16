Serviciul de scanare antivirus este în prezent **dezactivat**. Acest lucru nu este considerat o problemă, deoarece rulați în prezent în **modul de dezvoltare**. Atunci când va fi activat, serviciul va scana toate încărcările de fișiere, cum ar fi:

* **Seturile de teste** încărcate de administratorii comunității.
* **Proprietățile de configurare** de la toate nivelurile (domeniu, organizație, sistem, declarație) care sunt de tip `binary`.
* **Încărcările administratorilor**, cum ar fi resursele comunității și ale sistemului, insignele și arhivele de date.
* **Intrările sesiunilor de testare** pentru pașii `interact` care sunt încărcări de fișiere.

O instanță Test Bed expusă utilizatorilor finali ar trebui să funcționeze în **modul de producție**. Pentru o instanță de producție, se recomandă cu tărie, deși nu este obligatoriu, activarea serviciului de scanare antivirus.

#### Cum se activează serviciul?

Serviciul antivirus este gestionat prin variabile de mediu. Pentru a activa serviciul, adaptați configurarea componentei `gitb-ui` după cum urmează (presupunând utilizarea Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Setați la true pentru a activa serviciul.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Adresa gazdei la care serviciul antivirus poate fi accesat de gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Portul pe care serviciul antivirus este în așteptare.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Informații suplimentare sunt disponibile în [secțiunea privind antivirusul](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
