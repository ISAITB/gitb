Storitev protivirusnega pregledovanja je trenutno **onemogočena**. Ker deluje **produkcijski način**,
to velja za pomembno ranljivost, ki jo je treba odpraviti. 

#### Kakšen je vpliv?

Onemogočena storitev protivirusnega pregledovanja ne povzroča napak, vendar pomeni, da se nalaganja datotek uporabnikov trenutno
ne pregledujejo. Takšna nalaganja vključujejo:

* **Nabore testov** skrbnikov skupnosti.
* **Konfiguracijske lastnosti** na vseh ravneh (domena, organizacija, sistem, izjava) vrste `binary`.
* **Nalaganja skrbnikov**, kot so viri skupnosti in sistema, značke in arhivi podatkov.
* **Vnose testnih sej** za korake `interact`, ki so nalaganja datotek. 

Ker deluje **produkcijski način**, se predpostavlja, da do vašega primerka orodja Test Bed dostopajo končni uporabniki.
Glede na konfiguracijo vaših testov ste lahko izpostavljeni zlonamernim datotekam, ki jih naložijo uporabniki, ki niso skrbniki,
in ostanejo neodkrite.

#### Kako omogočiti storitev?

Protivirusna storitev se upravlja prek spremenljivk okolja. Za omogočitev storitve prilagodite konfiguracijo
komponente `gitb-ui` na naslednji način (ob predpostavki uporabe Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavite na true za omogočitev storitve.
     - ANTIVIRUS_SERVER_ENABLED = true
     # Naslov gostitelja, na katerem je protivirusna storitev pregledovanja dosegljiva za gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Vrata, na katerih protivirusna storitev pregledovanja posluša.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Več informacij je na voljo v [razdelku o protivirusnem pregledovanju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
