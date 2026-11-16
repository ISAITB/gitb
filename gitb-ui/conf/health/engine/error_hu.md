A teszt-motor kommunikációja **nem működik megfelelően**. Ez azt jelenti, hogy a `gitb-ui` és a `gitb-srv` összetevők nem tudnak
egymással kommunikálni. Az elvégzett tesztek és a jelentett hibák alább láthatók.

**1. teszt:** Hozzáférés a `gitb-ui` összetevőtől a `gitb-srv` felé - **%s**
```
%s
```

**2. teszt:** Hozzáférés a `gitb-srv` összetevőtől a `gitb-ui` felé (munkamenet-állapotfrissítések) - **%s**
```
%s
```

**3. teszt:** Hozzáférés a `gitb-srv` összetevőtől a `gitb-ui` felé (erőforrás-lekérdezés) - **%s**
```
%s
```

#### Mi a hatása?

Ha a `gitb-ui` és a `gitb-srv` közötti kommunikáció nem működik, az azt jelenti, hogy:
* A felhasználók nem tudnak **tesztmunkameneteket indítani**.
* Az adminisztrátorok nem tudják **megtekinteni a tesztesetek definícióit**.

#### Hogyan javítható?

A probléma megoldásához kövesse sorrendben a következő lépéseket:
1. Győződjön meg arról, hogy a `gitb-srv` fut.
2. Ha a `gitb-ui` számára a `WEB_CONTEXT_ROOT` változón keresztül [egyedi környezeti gyökeret](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   állított be, győződjön meg arról, hogy a `gitb-srv` `REPOSITORY_ROOT_URL` változója ennek megfelelően
   van beállítva. Ezek jelenleg rendre `%s` és `%s`.
3. Győződjön meg arról, hogy a `gitb-ui` és a `gitb-srv` `HMAC_KEY` változói megegyeznek. Ezek jelenleg %s.
4. Ellenőrizze a belső hálózati beállításokat, hogy semmi ne blokkolja a `gitb-ui` és a `gitb-srv` közötti hozzáférést.

További információért tekintse meg az [éles telepítési útmutatót](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
