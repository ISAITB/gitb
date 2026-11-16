Is-sejħiet lura minn [servizzi tat-test personalizzati](https://www.itb.ec.europa.eu/docs/services/latest/) huma **attivati** u jeħtieġu li jiġu ppreżentati **ċwievet API** validi. Sejħiet lura bħal dawn isiru matul is-sessjonijiet tat-test biex:

- Tinforma lill-magna tat-test biex tikkompleta passi `receive` pendenti (jew passi `interact` b'handler attivat).
- Jintbagħtu messaġġi li jiżdiedu mar-**reġistru tas-sessjoni tat-test**.

Il-konfigurazzjoni attwali tfisser li:

- Is-sejħiet lura REST huma %s.
- Is-sejħiet lura SOAP huma %s.
- Is-servizzi tat-test iridu jinkludu l-header HTTP `ITB-API-KEY` b'ċavetta API valida biex jagħmlu sejħiet lura.

#### Kif tiġġestixxi l-impostazzjonijiet tas-sejħiet lura?

Biex tara u tiġġestixxi l-impostazzjonijiet tas-sejħiet lura tas-servizzi tat-test mur fl-[iskrin tal-amministrazzjoni tas-sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternattivament tista' wkoll tiġġestixxi s-sejħiet lura permezz ta' varjabbli tal-ambjent stabbiliti fuq il-komponent `gitb-ui` kif ġej:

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

Aktar informazzjoni dwar il-varjabbli tal-ambjent disponibbli hija disponibbli fil-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
