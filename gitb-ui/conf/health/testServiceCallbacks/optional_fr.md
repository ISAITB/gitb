Les rappels des [services de test personnalisés](https://www.itb.ec.europa.eu/docs/services/latest/) sont **activés**, avec des **clés API** définies comme **facultatives**. Ces rappels sont effectués pendant les sessions de test pour :

- Notifier le moteur de test afin de terminer les étapes `receive` en attente (ou les étapes `interact` gérées par un gestionnaire).
- Envoyer des messages à ajouter au **journal de la session de test**.

La configuration actuelle signifie que :

- Les rappels REST sont %s.
- Les rappels SOAP sont %s.
- Les services de test peuvent inclure l'en-tête HTTP `ITB-API-KEY` avec leur clé API pour effectuer des rappels. Si une clé API est fournie, elle est vérifiée et le rappel est rejeté si elle est invalide. Si aucune clé API n'est fournie, le rappel est tout de même accepté.

Cette situation correspond à une **phase transitoire** destinée à permettre la mise à jour progressive des services de test existants afin qu'ils fournissent leur clé API.

#### Quel est l'impact ?

Tant que les clés API sont facultatives, un service externe pourrait envoyer une notification pour n'importe quelle session de test active, dès lors qu'il en connaît l'identifiant. Pour cette raison, ce paramètre doit être considéré comme temporaire.

Les rappels acceptés sans clé API sont signalés comme avertissements dans le **journal du moteur de test** (une fois par session de test et par appelant), ce qui permet d'identifier les services qui doivent encore être mis à jour. Ils ne sont pas inclus dans les journaux des sessions de test.

#### Comment achever la transition ?

Une fois que tous les services de test fournissent leur clé API, désactivez l'option **Les clés API sont facultatives** afin que les clés API soient exigées pour tous les rappels. Vous pouvez consulter et gérer les paramètres de rappel des services de test dans l'[écran d'administration du système](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Vous pouvez aussi gérer les rappels au moyen de variables d'environnement définies sur le composant `gitb-ui`, comme suit :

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

Des informations complémentaires sur les variables d'environnement disponibles figurent dans le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
