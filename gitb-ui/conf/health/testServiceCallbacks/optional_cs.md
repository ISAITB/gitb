Zpětná volání z [vlastních testovacích služeb](https://www.itb.ec.europa.eu/docs/services/latest/) jsou **povolena**, přičemž **klíče API** jsou **volitelné**. Tato zpětná volání se provádějí během testovacích relací, aby:

- Upozornila testovací engine na dokončení čekajících kroků `receive` (nebo kroků `interact` obsluhovaných handlerem).
- Odeslala zprávy, které se přidají do **logu testovací relace**.

Aktuální konfigurace znamená, že:

- REST zpětná volání jsou %s.
- SOAP zpětná volání jsou %s.
- Testovací služby mohou v HTTP hlavičce `ITB-API-KEY` poslat svůj klíč API při provádění zpětných volání. Pokud je klíč API poskytnut, je ověřen a zpětné volání je odmítnuto, pokud je neplatný. Pokud klíč API poskytnut není, zpětné volání je stále přijato.

Jde o **přechodnou fázi**, která umožní postupně aktualizovat stávající testovací služby, aby poskytovaly svůj klíč API.

#### Jaký je dopad?

Dokud jsou klíče API volitelné, může externí služba odeslat upozornění pro libovolnou aktivní testovací relaci, pokud zná její identifikátor. Proto je třeba toto nastavení považovat za dočasné.

Zpětná volání přijatá bez klíče API jsou hlášena jako varování v **logu testovacího enginu** (jednou pro každou testovací relaci a volající službu), což umožňuje určit služby, které je třeba ještě aktualizovat. Nejsou zahrnuta do logů testovacích relací.

#### Jak dokončit přechod?

Jakmile všechny testovací služby poskytnou svůj klíč API, vypněte možnost **Klíče API jsou volitelné**, aby byly klíče API vyžadovány u všech zpětných volání. Zpětná volání testovacích služeb si můžete prohlédnout a spravovat na [obrazovce správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Případně můžete zpětná volání spravovat prostřednictvím proměnných prostředí nastavených na komponentě `gitb-ui` takto:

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

Více informací o dostupných proměnných prostředí najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
