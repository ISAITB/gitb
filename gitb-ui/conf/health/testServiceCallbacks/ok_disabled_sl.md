Povratni klici [testnih storitev po meri](https://www.itb.ec.europa.eu/docs/services/latest/) so **onemogočeni**. Takšni povratni klici bi se opravljali med testnimi sejami za:

- Obveščanje testnega pogona o dokončanju čakajočih korakov `receive` (ali korakov `interact` z omogočenim obdelovalnikom).
- Pošiljanje sporočil za dodajanje v **dnevnik testne seje**.

#### Kako upravljati nastavitve povratnih klicev?

Nastavitve povratnih klicev testnih storitev si lahko ogledate in jih upravljate na [zaslonu sistemske administracije](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Povratne klice lahko upravljate tudi prek spremenljivk okolja komponente `gitb-ui` na naslednji način:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Več informacij o razpoložljivih spremenljivkah okolja je v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

