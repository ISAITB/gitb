A felhasználói felület kommunikációja **késik**. Ez azt jelenti, hogy a `gitb-ui` összetevő képes kiszolgálóoldali eseménykapcsolatot
(server-sent events) nyitni a frontendjével (amely a felhasználó böngészőjében fut), de az általa küldött események nem
azonnal érkeznek meg.

#### Mi a hatása?

A futó tesztmunkamenetek frissítései (pl. a tesztlépések előrehaladása vagy a felhasználói bevitel kérései) késve vagy
csomagokban érik el a felhasználói felületet. Ha a teszteket interaktívan, a felhasználói felületen keresztül hajtják végre, úgy tűnhet, hogy megakadnak, vagy
nagy késéssel haladnak. Megjegyzendő, hogy a tesztek e kommunikáció nélkül is végrehajthatók:
* A felhasználói felületen keresztül, a tesztek **háttérben** való indításának kiválasztásával.
* A **REST API-n** keresztül (ha engedélyezett).

#### Hogyan javítható?

Ez jellemzően egy **fordított proxynak** (vagy más hálózati összetevőnek) köszönhető, amely a felhasználók és a `gitb-ui`
összetevő között helyezkedik el, és pufferezi a válaszokat. A Test Bed útvonalaihoz ki kell kapcsolni a válaszok pufferelését, például:
* **nginx** esetén állítsa be a `proxy_buffering off;` értéket (a Test Bed `X-Accel-Buffering: no` válaszfejlécet is küld, amely
  alapértelmezés szerint kikapcsolja a pufferelést nginx esetén, kivéve, ha a proxy úgy van beállítva, hogy figyelmen kívül hagyja a `proxy_ignore_headers` segítségével).
* **Apache HTTP Server** esetén használja a `flushpackets=on` beállítást a `ProxyPass` definícióban.
* **HAProxy** esetén ne használja az `option http-buffer-request` beállítást, és győződjön meg arról, hogy a `text/event-stream`
  válaszokra nincs tömörítés alkalmazva.
* **Kubernetes ingress-vezérlők** esetén alkalmazza a proxy-pufferelés kikapcsolására szolgáló megfelelő annotációkat.

Győződjön meg arról is, hogy a proxy által alkalmazott tömörítés (pl. gzip) nincs engedélyezve a `text/event-stream` válaszokra.

További információért tekintse meg az [éles telepítési útmutatót](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), azon belül különösen
a [fordított proxy beállításáról](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) szóló szakaszt.
