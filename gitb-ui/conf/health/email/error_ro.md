Serviciul de e-mail (SMTP) este activat, dar nu funcționează corect. Verificarea serviciului a raportat următoarea eroare:
```
%s
```

#### Care este impactul?

Operațiunile Test Bed vor continua să funcționeze, indiferent dacă trimiterea e-mailurilor eșuează. Totuși, există cazuri în care acest lucru poate crea probleme:

* E-mailurile administrative, cum ar fi notificările de înregistrare proprie și mementourile pentru datele de intrare ale sesiunilor de testare, nu vor fi trimise.
* Dacă asistența prin contact este activată (în prezent **%s**), utilizatorii vor primi erori la trimiterea formularului de contact.

#### Cum se remediază?

Accesați [ecranul de administrare a sistemului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) și corectați setările actuale ale e-mailului. E-mailurile pot fi, de asemenea, dezactivate ca soluție temporară. Prin aceasta, notificările nu vor mai fi trimise, iar utilizatorii nu vor mai vedea linkul **contactați asistența**.
