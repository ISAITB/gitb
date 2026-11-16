Le service d'horodatage de confiance est actuellement **désactivé**, mais le Test Bed est configuré pour inclure des données de validation à long terme dans les signatures PDF (la variable d'environnement `SIGNATURE_LT_ENABLED` est définie à `true`).

#### Quel est l'impact ?

Les données de validation à long terme (certificats et informations de révocation, produisant des signatures du niveau **B-LT** de la PAdES baseline) ne peuvent être ajoutées qu'aux signatures comportant un horodatage de confiance. Comme aucun service d'horodatage n'est activé, le niveau B-LT configuré **ne sera pas atteint**. Les rapports PDF configurés pour inclure des signatures numériques seront tout de même générés et signés, mais seulement au niveau de base **B-B**, sans données de validation. Les signatures numériques étant facultatives, cela n'a aucun impact sur le fonctionnement du Test Bed.

#### Comment corriger ce problème ?

Vous devez soit activer le service d'horodatage de confiance, soit, si les données de validation à long terme ne sont pas nécessaires, définir `SIGNATURE_LT_ENABLED` à `false`. Le service d'horodatage de confiance se gère au moyen de variables d'environnement. Pour l'activer, adaptez la configuration du composant `gitb-ui` comme suit (en supposant l'utilisation de Docker Compose) :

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
