Le service de courriel (SMTP) est actuellement **désactivé**. Comme vous êtes en **mode production**, il serait
judicieux d'envisager d'activer les courriels. 

Pour une instance du Test Bed en **mode production**, il peut être souhaitable d'activer les courriels, notamment pour permettre aux utilisateurs d'utiliser
la fonction **Contacter le support** du Test Bed.

#### Comment activer le service ?

Pour consulter, gérer et tester vos paramètres de courriel, accédez à l'[écran d'administration du système](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Vous pouvez aussi définir les paramètres de courriel au moyen de variables d'environnement du composant `gitb-ui`, comme suit :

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

Des informations complémentaires sur les variables d'environnement disponibles figurent dans la [section consacrée aux courriels](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
