A teszt-motor visszahívásai **megfelelően működnek**. Ez azt jelenti, hogy a külső tesztösszetevők és tesztelt rendszerek
hívhatják a `gitb-srv` teszt-motort.

A teszt-motor felé irányuló visszahívásokat két esetben használják:
* Amikor a tesztesetek **üzeneteket fogadnak** a tesztelt rendszerektől.
* Amikor [egyedi bővítményszolgáltatásokat](https://www.itb.ec.europa.eu/docs/services/latest/) használnak, és azok bemenetet adnak a
  **tesztmunkamenet-naplókhoz**.

A teszt-motor ezért felelős végpontjai a `gitb-srv` összetevő változójaként meghatározott `CALLBACK_ROOT_URL` alatt figyelnek
(Docker Compose használatát feltételezve):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # A teszt-motor összes visszahívási végpontjának gyökér-URL-je.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

A jelenleg beállított `CALLBACK_ROOT_URL` értéke `%s`.

Ha a fent leírt módon teszt-motorhívások várhatók, győződjön meg arról, hogy ez az URL helyesen van beállítva. Vegye figyelembe, hogy
a teszt-motornak nyilvánosan vagy csak helyileg kell-e elérhetőnek lennie, az a tesztesetektől, és attól függ, hogyan éri el
a teszt-motort az esetleges támogató tesztszolgáltatás. További információért tekintse meg az [elérési URL szakaszt](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
az [éles telepítési útmutatóban](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
