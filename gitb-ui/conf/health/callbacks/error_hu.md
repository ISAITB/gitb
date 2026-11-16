A teszt-motor visszahívásai **nem működnek megfelelően**. A `gitb-srv` teszt-motor ellenőrzése a következő hibát jelentette:
```
%s
```

#### Mi a hatása?

Amíg a `gitb-srv` összetevő nem működik:
* A felhasználók nem tudnak **tesztmunkameneteket indítani**.
* Az adminisztrátorok nem tudják **megtekinteni a tesztesetek definícióit**.

#### Hogyan javítható?

A probléma megoldásához kövesse sorrendben a következő lépéseket:
1. Győződjön meg arról, hogy a `gitb-srv` fut.
2. Ellenőrizze a belső hálózati beállításokat, hogy semmi ne blokkolja a `gitb-ui` és a `gitb-srv` közötti hozzáférést.

További információért tekintse meg az [éles telepítési útmutatót](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
