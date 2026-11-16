A felhasználói felület kommunikációja nem működik megfelelően. Ez azt jelenti, hogy a `gitb-ui` összetevő nem tud
kiszolgálóoldali eseménykapcsolatot (server-sent events) létesíteni a frontendjével (amely a felhasználó böngészőjében fut).

#### Mi a hatása?

Ha ilyen kapcsolatok nem hozhatók létre, a tesztmunkamenetek nem tudnak elindulni, ha azokat interaktívan, a
felhasználói felületen keresztül hajtják végre (a tesztek megakadnak, és nem haladnak tovább). Megjegyzendő, hogy bár a tesztmunkamenetek nem indíthatók
interaktívan, továbbra is lehetséges az indításuk:

* A felhasználói felületen keresztül, a tesztek **háttérben** való indításának kiválasztásával.
* A **REST API-n** keresztül (ha engedélyezett).

#### Hogyan javítható?

A kommunikációs problémák jellemzően a következők valamelyikére vezethetők vissza:
* A Test Bed beállításában a nyilvános útvonalon való elérhetőségre vonatkozó, hibásan beállított **környezeti változók**.
* A Test Beddel kapcsolatba lépő felhasználók és a `gitb-ui` összetevő között elhelyezkedő, hibásan beállított **fordított proxy** vagy **tűzfal**.

A **környezeti változókkal** kezdve győződjön meg arról, hogy a `gitb-ui` összetevő helyesen határozza meg a következőket:
* A `TESTBED_HOME_LINK` változó, amely azt a teljes nyilvános útvonalat határozza meg, amelyen a felhasználók a Test Bedet elérik. Ez jelenleg
  a következőre van állítva: `%s`.
* Az `AUTHENTICATION_COOKIE_PATH` változó, amely azt az útvonalat határozza meg, amelyhez a felhasználók munkamenet-sütije hozzá van rendelve. Ez
  jelenleg a következőre van állítva: `%s`.
* (Opcionális) a `WEB_CONTEXT_ROOT` változó, amely a `gitb-ui` összetevő belső webes környezeti gyökerét határozza meg. Ez
  jelenleg a következőre van állítva: `%s`.

E változókkal kapcsolatban győződjön meg arról, hogy:
1. Minden változó a várt értékre van állítva.
2. A `TESTBED_HOME_LINK` változó az `AUTHENTICATION_COOKIE_PATH` értékkel végződik.
3. Ha meghatároz egy `WEB_CONTEXT_ROOT` értéket, és [fordított proxyt használ](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   a proxy helyesen képezi le a nyilvános és a belső útvonalat egymásra.
4. Egyik tulajdonságban sincsenek felesleges záró perjelek, amelyek inkonzisztenssé tennék őket.

Ha biztos benne, hogy ezek a változók helyesen vannak beállítva, a megmaradó ok a **hibásan beállított fordított proxy
vagy tűzfal** lehet. A kiszolgálóoldali események egyszerű, hosszú életű HTTP-válaszok (`text/event-stream` típusúak), ezért biztosítania kell,
hogy:
* Egyetlen használatban lévő proxy vagy tűzfal sem blokkolja vagy szakítja meg a hosszú életű HTTP-válaszokat (ellenőrizze a proxy olvasási vagy üresjárati időkorlátait,
  amelyeket legalább néhány percre kell állítani).
* Egyetlen proxy sem puffereli vagy tömöríti a Test Bed válaszait (lásd a proxy-pufferelés kikapcsolására vonatkozó ajánlásokat).
* A proxy átadja a felhasználók munkamenet-sütijét a `gitb-ui` összetevőnek.

Megjegyzendő, hogy ha a felhasználók egyszerű HTTP/1.1 kapcsolaton sok böngészőlapon nyitják meg a Test Bedet, a böngészők korlátozzák a webhelyenkénti
kapcsolatok számát (jellemzően 6-ra), ami késésekhez vezethet. A **HTTP/2** használata a fordított proxynál elkerüli ezt a korlátozást.
A konfigurációtól függően a böngésző hálózatfigyelő lapján is találhat vonatkozó hibákat.

További információért tekintse meg az [éles telepítési útmutatót](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), azon belül különösen
az alábbi szakaszokat: [az elérési URL meghatározása](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[az alapkonfiguráció előkészítése](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[a fordított proxy beállítása](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) és
[a tűzfal beállítása](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
