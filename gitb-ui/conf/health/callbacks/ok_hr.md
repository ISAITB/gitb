Čini se da povratni pozivi testnog mehanizma **ispravno rade**. To znači da vanjske testne komponente i sustavi koji se testiraju
trebaju moći pozivati testni mehanizam `gitb-srv`.

Povratni pozivi testnom mehanizmu koriste se u dva slučaja:
* Kada testni slučajevi **primaju poruke** od sustava koji se testiraju.
* Kada se koriste [prilagođene usluge proširenja](https://www.itb.ec.europa.eu/docs/services/latest/) koje dodaju unos u 
  **zapisnike testnih sesija**.

Krajnje točke testnog mehanizma zadužene za to osluškuju pod adresom `CALLBACK_ROOT_URL` definiranom kao varijabla
komponente `gitb-srv` (uz pretpostavku korištenja alata Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Korijenski URL svih krajnjih točaka povratnih poziva testnog mehanizma.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Trenutačno konfigurirani `CALLBACK_ROOT_URL` je `%s`.

Ako očekujete pozive testnom mehanizmu kako je prethodno opisano, provjerite je li ovaj URL ispravno konfiguriran. Napominjemo da
treba li testni mehanizam biti javno ili lokalno dostupan ovisi o Vašim testnim slučajevima i o tome kako mu pristupaju
pomoćne testne usluge. Više informacija potražite u [odjeljku o pristupnom URL-u](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
