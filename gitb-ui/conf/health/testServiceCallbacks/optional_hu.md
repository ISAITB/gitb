A [egyéni tesztszolgáltatások](https://www.itb.ec.europa.eu/docs/services/latest/) visszahívásai **engedélyezettek**, az **API-kulcsok** pedig **opcionálisak**. Az ilyen visszahívások tesztmunkamenetek során történnek, hogy:

- Értesítsék a tesztmotort a függőben lévő `receive` lépések (vagy kezelővel rendelkező `interact` lépések) befejezéséről.
- Üzeneteket küldjenek a **tesztmunkamenet naplójába** való felvételhez.

A jelenlegi konfiguráció azt jelenti, hogy:

- A REST-visszahívások: %s.
- A SOAP-visszahívások: %s.
- A tesztszolgáltatások az `ITB-API-KEY` HTTP-fejlécben elküldhetik API-kulcsukat a visszahívások végrehajtásakor. Ha megadják, az API-kulcs ellenőrzésre kerül, és a visszahívás érvénytelen kulcs esetén elutasításra kerül. Ha nincs API-kulcs megadva, a visszahívás továbbra is elfogadásra kerül.

Ez egy **átmeneti szakasz**, amelynek célja, hogy a meglévő tesztszolgáltatások fokozatosan frissíthetők legyenek, és biztosítsák az API-kulcsukat.

#### Mit jelent ez a gyakorlatban?

Amíg az API-kulcsok opcionálisak, bármely külső szolgáltatás küldhet értesítést bármely aktív tesztmunkamenethez, amint ismeri annak tesztmunkamenet-azonosítóját. Emiatt ez a beállítás csak ideiglenesnek tekintendő.

API-kulcs nélkül elfogadott visszahívások figyelmeztetésként jelennek meg a tesztmotor naplójában (tesztmunkamenetenként és hívónként egyszer), így azonosíthatók azok a szolgáltatások, amelyeket még frissíteni kell. Ezek nem szerepelnek a tesztmunkamenetek naplóiban.

#### Hogyan fejezhető be az átmenet?

Amint minden tesztszolgáltatás biztosítja az API-kulcsát, kapcsolja ki az **Az API-kulcsok opcionálisak** beállítást, hogy minden visszahíváshoz API-kulcs legyen előírva. A tesztszolgáltatások visszahívási beállításait a [rendszeradminisztrációs képernyőn](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) tekintheti meg és kezelheti.

Alternatívaként a visszahívásokat a `gitb-ui` komponensen beállított környezeti változókon keresztül is kezelheti az alábbiak szerint:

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

A rendelkezésre álló környezeti változókkal kapcsolatos további információk a [éles telepítési útmutatóban](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties) találhatók.
