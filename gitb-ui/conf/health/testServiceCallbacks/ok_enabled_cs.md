Zpětná volání z [vlastních testovacích služeb](https://www.itb.ec.europa.eu/docs/services/latest/) jsou **povolena** a vyžadují předložení platných **klíčů API**. Taková zpětná volání se během testovacích relací provádějí za účelem:

- Upozornit testovací engine na dokončení čekajících kroků `receive` (nebo kroků `interact` s obslužnou rutinou).
- Odeslat zprávy, které se přidají do **protokolu testovací relace**.

Aktuální konfigurace znamená, že:

- Zpětná volání REST jsou %s.
- Zpětná volání SOAP jsou %s.
- Testovací služby musí pro provedení zpětného volání zahrnout hlavičku HTTP `ITB-API-KEY` s platným klíčem API.

#### Jak spravovat nastavení zpětných volání?

Nastavení zpětných volání testovacích služeb zobrazíte a spravujete na [obrazovce správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Zpětná volání můžete také spravovat prostřednictvím proměnných prostředí komponenty `gitb-ui` takto:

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

Další informace o dostupných proměnných prostředí najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
