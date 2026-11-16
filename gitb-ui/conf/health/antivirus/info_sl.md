Storitev protivirusnega pregledovanja je trenutno **onemogočena**. To ni težava, saj trenutno deluje
**razvojni način**. Ko je storitev omogočena, pregleda vsa nalaganja datotek, kot so:

* **Nabori testov** skrbnikov skupnosti.
* **Konfiguracijske lastnosti** na vseh ravneh (domena, organizacija, sistem, izjava) vrste `binary`.
* **Nalaganja skrbnikov**, kot so viri skupnosti in sistema, značke in arhivi podatkov.
* **Vnosi testnih sej** za korake `interact`, ki so nalaganja datotek. 

Primerek orodja Test Bed, ki je izpostavljen končnim uporabnikom, mora delovati v **produkcijskem načinu**. Za produkcijski primerek
je omogočitev storitve protivirusnega pregledovanja močno priporočena, čeprav ni obvezna.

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

