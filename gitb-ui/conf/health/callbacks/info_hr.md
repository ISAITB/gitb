Krajnje točke povratnih poziva testnog mehanizma su **adrese localhosta**. To znači da testne komponente i sustavi koji se testiraju
mogu pozivati testni mehanizam `gitb-srv` samo ako se nalaze na istom računalu, što će obično uzrokovati pogreške ako se
takvi pozivi očekuju. Ako se izravni pozivi testnom mehanizmu ne očekuju, to neće uzrokovati nikakve probleme.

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
