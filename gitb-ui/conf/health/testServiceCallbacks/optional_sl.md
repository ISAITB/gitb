Povratni klici iz [storitev po meri](https://www.itb.ec.europa.eu/docs/services/latest/) so **omogočeni**, **ključi API** pa so **neobvezni**. Ti klici se izvajajo med testnimi sejami, da:

- Obvestijo testni motor o dokončanju čakajočih korakov `receive` (ali korakov `interact`, ki jih obdeluje handler).
- Pošljejo sporočila, ki se dodajo v **dnevnik testne seje**.

Trenutna konfiguracija pomeni, da:

- REST povratni klici so %s.
- SOAP povratni klici so %s.
- Testne storitve lahko pri klicih povratnih klicev v glavi HTTP `ITB-API-KEY` pošljejo svoj ključ API. Če je ključ API podan, se preveri in klic je zavrnjen, če je neveljaven. Če ključ API ni podan, je klic še vedno sprejet.

Gre za **prehodno fazo**, ki omogoča, da se obstoječe testne storitve postopoma posodobijo, tako da bodo zagotavljale svoj ključ API.

#### Kakšen je vpliv?

Dokler so ključi API neobvezni, lahko zunanja storitev pošlje obvestilo za katero koli aktivno testno sejo, če pozna njen identifikator. Zato je to nastavitev treba obravnavati kot začasno.

Povratni klici, sprejeti brez ključa API, so v **dnevniku testnega motorja** zabeleženi kot opozorila (enkrat na testno sejo in klicatelja), kar omogoča prepoznavanje storitev, ki jih je treba še posodobiti. V dnevnikih testnih sej niso vključeni.

#### Kako dokončati prehod?

Ko vse testne storitve zagotovijo svoj ključ API, onemogočite možnost **API ključi so neobvezni**, da bodo ključi API zahtevani za vse povratne klice. Nastavitve povratnih klicev testnih storitev si lahko ogledate in upravljate na [zaslonu za sistemsko administracijo](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Povratne klice lahko upravljate tudi prek okoljskih spremenljivk, nastavljenih na komponenti `gitb-ui`, kot sledi:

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
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Več informacij o razpoložljivih okoljskih spremenljivkah je na voljo v [vodniku za namestitev v produkcijskem okolju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
