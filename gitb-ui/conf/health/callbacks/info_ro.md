Adresele la care se primesc apelurile inverse ale motorului de testare sunt **adrese localhost**. Aceasta înseamnă că componentele de testare și sistemele supuse testării care apelează motorul de testare `gitb-srv` pot face acest lucru doar dacă se află pe aceeași gazdă, ceea ce va duce, de regulă, la erori dacă se așteaptă astfel de apeluri. Dacă nu se așteaptă apeluri directe către motorul de testare, aceasta nu va cauza probleme.

Apelurile inverse către motorul de testare sunt utilizate în două cazuri:
* Atunci când cazurile de testare **primesc mesaje** de la sistemele supuse testării.
* Atunci când sunt utilizate [servicii de extensie personalizate](https://www.itb.ec.europa.eu/docs/services/latest/) și furnizează date pentru **jurnalele sesiunilor de testare**.

Punctele finale ale motorului de testare responsabile pentru acestea ascultă sub un `CALLBACK_ROOT_URL`, definit ca variabilă a componentei `gitb-srv` (presupunând utilizarea Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # URL-ul rădăcină al tuturor punctelor finale pentru apelurile inverse către motorul de testare.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

`CALLBACK_ROOT_URL` configurat în prezent este `%s`.

Dacă așteptați apeluri către motorul de testare, așa cum s-a descris anterior, asigurați-vă că acest URL este configurat corect. Rețineți că dacă motorul de testare trebuie să fie accesibil public sau local depinde de cazurile dumneavoastră de testare și de modul în care sunt accesate motorul de testare de către eventualele servicii de testare de sprijin. Pentru mai multe informații, consultați [secțiunea privind URL-ul de acces](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
