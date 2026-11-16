Zpětná volání z [vlastních testovacích služeb](https://www.itb.ec.europa.eu/docs/services/latest/) jsou **povolena**, ale nevyžadují zadání platných **klíčů API**. Taková zpětná volání se během testovacích relací provádějí za účelem:

- Upozornit testovací engine na dokončení čekajících kroků `receive` (nebo kroků `interact` s obslužnou rutinou).
- Odeslat zprávy, které se přidají do **protokolu testovací relace**.

Aktuální konfigurace znamená, že:

- Zpětná volání REST jsou %s.
- Zpětná volání SOAP jsou %s.
- Testovací služby nemusí pro provedení zpětných volání zadávat platný klíč API.

Vzhledem k tomu, že běžíte v **produkčním režimu**, je to považováno za možnou zranitelnost, kterou je třeba odstranit.

#### Jaký je dopad?

Pokud jsou API pro zpětná volání testovacích služeb povolena, ale klíče API nejsou vyžadovány, může externí služba odeslat oznámení pro libovolnou aktivní testovací relaci, pokud zná její identifikátor. Navíc i když konkrétní testovací relace nejsou ovlivněny, testovací engine zpracuje příchozí požadavky na svých API pro zpětná volání, než je odmítne, což vede k zbytečnému využití zdrojů.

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
