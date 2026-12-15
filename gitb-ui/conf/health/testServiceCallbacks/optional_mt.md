Is-[sejħiet lura minn servizzi tat-test personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) huma **attivati**, u **iċ-ċavetti API** huma **fakultattivi**. Dawn is-sejħiet lura jsiru matul is-sessjonijiet tat-test biex:

- Jinnotifikaw lill-magna tat-test biex tlesti l-passi `receive` pendenti (jew il-passi `interact` ġestiti minn handler).
- Jibagħtu messaġġi biex jiżdiedu mar-**reġistru tas-sessjoni tat-test**.

Il-konfigurazzjoni attwali tfisser li:

- Is-sejħiet lura REST huma %s.
- Is-sejħiet lura SOAP huma %s.
- Is-servizzi tat-test jistgħu jinkludu l-intestatura HTTP `ITB-API-KEY` biċ-ċavetta API tagħhom biex jagħmlu sejħiet lura. Jekk tiġi pprovduta ċavetta API, din tiġi vverifikata u s-sejħa lura tiġi miċħuda jekk ma tkunx valida. Jekk ma tiġi pprovduta l-ebda ċavetta API, is-sejħa lura xorta waħda tiġi aċċettata.

Dan huwa **perjodu ta' tranżizzjoni** maħsub biex jippermetti li s-servizzi tat-test eżistenti jiġu aġġornati gradwalment biex jipprovdu ċ-ċavetta API tagħhom.

#### X'inhu l-impatt?

Sakemm iċ-ċavetti API ikunu fakultattivi, servizz estern jista' jibgħat notifika għal kull sessjoni tat-test attiva, sakemm ikun jaf l-identifikatur tagħha. Għalhekk, din is-setting għandha titqies bħala temporanja.

Is-sejħiet lura aċċettati mingħajr ċavetta API jiġu rrappurtati bħala twissijiet fir-**reġistru tal-magna tat-test** (darba għal kull sessjoni tat-test u kull min jagħmel is-sejħa), biex jiġu identifikati s-servizzi li għadhom jeħtieġu aġġornament. Dawn ma jiġux inklużi fir-reġistri tas-sessjonijiet tat-test.

#### Kif tlestu t-tranżizzjoni?

Ladarba s-servizzi tat-test kollha jipprovdu ċ-ċavetta API tagħhom, iddiżattivaw l-għażla **Iċ-ċavetti API huma fakultattivi** sabiex iċ-ċavetti API jiġu mitluba għas-sejħiet lura kollha. Tistgħu tarau u timmaniġġjaw l-issettjar tas-sejħiet lura tas-servizzi tat-test fl-[iskrin tal-amministrazzjoni tas-sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternattivament, tistgħu wkoll timmaniġġjaw is-sejħiet lura permezz ta' varjabbli tal-ambjent imposti fuq il-komponent `gitb-ui`, kif ġej:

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

Aktar informazzjoni dwar il-varjabbli tal-ambjent disponibbli tinsab fil-[gwida tal-installazzjoni fil-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
