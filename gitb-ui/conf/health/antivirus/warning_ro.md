Serviciul de scanare antivirus este în prezent **dezactivat**. Dat fiind că rulați în **modul de producție**, aceasta este considerată o vulnerabilitate importantă, care trebuie remediată.

#### Care este impactul?

Un serviciu de scanare antivirus dezactivat nu generează erori, dar înseamnă că încărcările de fișiere ale utilizatorilor nu sunt scanate în prezent. Astfel de încărcări includ:

* **Seturile de teste** încărcate de administratorii comunității.
* **Proprietățile de configurare** de la toate nivelurile (domeniu, organizație, sistem, declarație) care sunt de tip `binary`.
* **Încărcările administratorilor**, cum ar fi resursele comunității și ale sistemului, insignele și arhivele de date.
* **Intrările sesiunilor de testare** pentru pașii `interact` care sunt încărcări de fișiere.

Întrucât rulați în **modul de producție**, se presupune că utilizatorii finali accesează instanța dumneavoastră Test Bed. În funcție de configurarea testelor, este posibil să fiți vulnerabili la fișiere malițioase încărcate de utilizatori care nu sunt administratori și care nu vor fi detectate.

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
