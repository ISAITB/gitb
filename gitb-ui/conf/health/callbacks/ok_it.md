Le richiamate al motore di test sembrano funzionare **correttamente**. Ciò significa che i componenti di test esterni e i sistemi in test dovrebbero poter richiamare il motore di test `gitb-srv`.

Le richiamate verso il motore di test sono utilizzate in due casi:
* Quando i casi di test **ricevono messaggi** dai sistemi in test.
* Quando vengono utilizzati [servizi di estensione personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) che forniscono input ai **log delle sessioni di test**.

Gli endpoint del motore di test responsabili di ciò sono in ascolto sotto un `CALLBACK_ROOT_URL` definito come variabile del componente `gitb-srv` (supponendo l'uso di Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # L'URL radice di tutti gli endpoint di richiamata verso il motore di test.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Il `CALLBACK_ROOT_URL` attualmente configurato è `%s`.

Se si prevedono chiamate al motore di test come descritto in precedenza, assicurarsi che questo URL sia configurato correttamente. Si noti che se il motore di test debba essere accessibile pubblicamente o solo localmente dipende dai casi di test e da come il motore di test viene raggiunto dagli eventuali servizi di test di supporto. Per maggiori informazioni consultare la [sezione sull'URL di accesso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
della [guida all'installazione in produzione](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
