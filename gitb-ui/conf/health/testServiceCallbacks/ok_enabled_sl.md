Povratni klici [testnih storitev po meri](https://www.itb.ec.europa.eu/docs/services/latest/) so **omogočeni** in zahtevajo predložitev veljavnih **ključev API**. Takšni povratni klici se opravljajo med testnimi sejami za:

- Obveščanje testnega pogona o dokončanju čakajočih korakov `receive` (ali korakov `interact` z omogočenim obdelovalnikom).
- Pošiljanje sporočil za dodajanje v **dnevnik testne seje**.

Trenutna konfiguracija pomeni, da:

- Povratni klici REST so %s.
- Povratni klici SOAP so %s.
- Testne storitve morajo za opravljanje povratnih klicev vključiti glavo HTTP `ITB-API-KEY` z veljavnim ključem API.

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

