Услугата за имейл (SMTP) в момента е **деактивирана**. Като се има предвид, че работите в **производствен режим**, би било
уместно да обмислите включването на имейлите. 

За инстанция на Test Bed, работеща в **производствен режим**, може да е желателно да включите имейлите, особено за да позволите на потребителите да използват
функцията **Връзка с поддръжката** на Test Bed.

#### Как да се активира услугата?

За да прегледате, управлявате и тествате настройките си за имейл, отидете на [екрана за системно администриране](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Като алтернатива можете да зададете настройките за имейл и чрез променливи на средата на компонента `gitb-ui`, както следва:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Повече информация относно наличните променливи на средата е налична в [раздела за имейла](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
на [ръководството за инсталиране в производствена среда](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
