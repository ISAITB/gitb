Povratni klici [testnih storitev po meri](https://www.itb.ec.europa.eu/docs/services/latest/) so **omogočeni**, vendar brez zahteve po veljavnih **ključih API**. Takšni povratni klici se opravljajo med testnimi sejami za:

- Obveščanje testnega pogona o dokončanju čakajočih korakov `receive` (ali korakov `interact` z omogočenim obdelovalnikom).
- Pošiljanje sporočil za dodajanje v **dnevnik testne seje**.

Trenutna konfiguracija pomeni, da:

- Povratni klici REST so %s.
- Povratni klici SOAP so %s.
- Testne storitve ne potrebujejo veljavnega ključa API za opravljanje povratnih klicev.

Ker deluje **produkcijski način**, to velja za potencialno ranljivost, ki jo je treba odpraviti.

#### Kakšen je vpliv?

Kadar so API za povratne klice testnih storitev omogočeni, ključi API pa niso zahtevani, lahko zunanja storitev pošlje obvestilo za katero koli aktivno testno sejo, če pozna njen identifikator. Poleg tega bo testni pogon, tudi če določene testne seje niso prizadete, obdelal dohodne zahteve na svojih API za povratne klice, preden jih zavrne, kar vodi v nepotrebno porabo virov.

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

