Les rappels des [services de test personnalisés](https://www.itb.ec.europa.eu/docs/services/latest/) sont **activés**, mais sans exiger la présentation de **clés API** valides. Ces rappels sont effectués pendant les sessions de test pour :

- Notifier le moteur de test afin de terminer les étapes `receive` en attente (ou les étapes `interact` gérées par un gestionnaire).
- Envoyer des messages à ajouter au **journal de la session de test**.

La configuration actuelle signifie que :

- Rappels REST : %s.
- Rappels SOAP : %s.
- Les services de test ne sont pas tenus de fournir une clé API valide pour effectuer des rappels.

L'absence de clés API est un paramétrage attendu, car vous êtes actuellement en **mode développement**. Pour une instance de production, il est fortement conseillé, bien que non obligatoire, de désactiver les API de rappel inutilisées et d'exiger des clés API si des rappels sont attendus.

#### Comment gérer les paramètres de rappel ?

Pour consulter et gérer les paramètres de rappel des services de test, accédez à l'[écran d'administration du système](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Vous pouvez aussi gérer les rappels au moyen de variables d'environnement du composant `gitb-ui`, comme suit :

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

Des informations complémentaires sur les variables d'environnement disponibles figurent dans le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).

