Обратните извиквания от [персонализирани тестови услуги](https://www.itb.ec.europa.eu/docs/services/latest/) са **деактивирани**. Такива обратни извиквания биха се правили по време на тестови сесии, за да:

- Уведомят тестовия механизъм да завърши изчакващи стъпки `receive` (или стъпки `interact` с обработващ компонент).
- Изпратят съобщения за добавяне към **дневника на тестовата сесия**.

#### Как да се управляват настройките за обратни извиквания?

За да прегледате и управлявате настройките за обратни извиквания на тестови услуги, отидете на [екрана за системно администриране](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Като алтернатива можете да управлявате обратните извиквания и чрез променливи на средата на компонента `gitb-ui`, както следва:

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

Повече информация относно наличните променливи на средата е налична в [ръководството за инсталиране в производствена среда](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

