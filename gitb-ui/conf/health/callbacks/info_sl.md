Končne točke povratnih klicev testnega pogona so **naslovi localhost**. To pomeni, da lahko testne komponente in testirani sistemi
kličejo testni pogon `gitb-srv` samo, če so na istem gostitelju, kar bo običajno povzročilo napake, če so taki klici pričakovani.
Če neposredni klici testnega pogona niso pričakovani, to ne povzroča težav.

Povratni klici testnega pogona se uporabljajo v dveh primerih:
* Ko testni primeri **prejemajo sporočila** od testiranih sistemov.
* Ko se uporabljajo [razširitvene storitve po meri](https://www.itb.ec.europa.eu/docs/services/latest/), ki zapisujejo podatke v 
  **dnevnike testnih sej**.

Končne točke testnega pogona, ki so za to odgovorne, poslušajo pod naslovom `CALLBACK_ROOT_URL`, določenim kot spremenljivka
komponente `gitb-srv` (ob predpostavki uporabe Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Korenski URL vseh končnih točk povratnih klicev testnega pogona.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Trenutno konfigurirani `CALLBACK_ROOT_URL` je `%s`.

Če pričakujete klice testnega pogona, kot je opisano zgoraj, zagotovite, da je ta URL pravilno konfiguriran. Upoštevajte, da
je javna ali lokalna dostopnost testnega pogona odvisna od vaših testnih primerov in od tega, kako do testnega pogona dostopajo 
podporne testne storitve. Več informacij je v [razdelku o dostopnem naslovu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
