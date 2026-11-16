Le service d'horodatage de confiance est actuellement **désactivé**. Ce n'est pas un problème, car les horodatages de confiance sont entièrement facultatifs.

L'activation du service ajoutera des horodatages de confiance à tous les rapports PDF générés, notamment :
* Les rapports et certificats de conformité.
* Les rapports de cas de test et d'étape de test.

En **mode production**, inclure des horodatages de confiance dans vos signatures (facultatives) constituerait une bonne pratique. Notez que les horodatages, et les signatures numériques dans leur ensemble, sont entièrement facultatifs : s'en passer n'a aucun impact sur le fonctionnement du Test Bed.

#### Comment activer le service ?

Le service d'horodatage de confiance se gère au moyen de variables d'environnement. Pour l'activer, vous devez adapter la configuration du composant `gitb-ui` comme suit (en supposant l'utilisation de Docker Compose) :

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Définir sur true pour activer le service.
     - TSA_SERVER_ENABLED = true
     # L'adresse de l'hôte à laquelle gitb-ui peut joindre le service d'horodatage.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Facultatif : le délai maximal (en secondes) d'attente du service d'horodatage (30 par défaut).
     - TSA_SERVER_TIMEOUT = 30
     # Facultatif : définir sur true si le service d'horodatage requiert une authentification (authentification HTTP basic).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Facultatif : l'identifiant d'objet de la politique d'horodatage à demander, si le service en requiert une spécifique.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Seuls `TSA_SERVER_ENABLED` et `TSA_SERVER_URL` sont obligatoires. Les autres paramètres sont facultatifs et ne sont nécessaires que si votre service d'horodatage les requiert.

Des informations complémentaires sont disponibles dans la [section consacrée à l'horodatage](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
