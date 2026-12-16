Le service d'horodatage de confiance est activé mais ne fonctionne pas correctement. La vérification du service a signalé l'erreur suivante :
```
%1$s
```

#### Quel est l'impact ?

Un service d'horodatage de confiance activé mais non fonctionnel signifie que les rapports PDF configurés pour inclure des signatures numériques seront générés **sans horodatage de confiance** dans leurs signatures. Cela signifie également que les données de validation à long terme (si `SIGNATURE_LT_ENABLED` est défini) ne pourront pas être ajoutées à ces signatures. Cela concerne :

* Les rapports et certificats de conformité.
* Les rapports de cas de test et d'étape de test.

Tant que ce problème persiste, l'exécution des tests, les autres actions d'administration et la génération des rapports PDF ne sont pas affectées. Chaque demande d'horodatage échouée est journalisée comme avertissement par le composant `gitb-ui`.

#### Comment corriger ce problème ?

Le service d'horodatage de confiance est activé parce que la variable d'environnement `TSA_SERVER_ENABLED` est définie à `true`.
Une solution de contournement rapide consiste à la définir à `false` pour désactiver temporairement les demandes d'horodatage (les rapports seront alors aussi signés sans horodatage).

Pour résoudre le problème définitivement, vous devez cependant déterminer pourquoi le service configuré n'est pas accessible par le composant `gitb-ui` ou n'accepte pas ses demandes. Le service est actuellement configuré comme suit (tous les paramètres sont des variables d'environnement du composant `gitb-ui`) :

* `TSA_SERVER_URL` : `%2$s`. Vérifiez que cette adresse est correcte et accessible par `gitb-ui` (en tenant compte d'un éventuel proxy).
* `TSA_SERVER_TIMEOUT` : %3$s secondes. Il s'agit du délai maximal d'attente du service (pour la connexion et pour la réponse). Augmentez-le si le service répond lentement.
* `TSA_SERVER_AUTH_ENABLED` : %4$s. Si le service requiert une authentification, définissez cette variable à `true` et renseignez les identifiants (authentification HTTP basic) dans `TSA_SERVER_USERNAME` et `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID` : %5$s. Si le service requiert une politique d'horodatage spécifique, indiquez ici son identifiant d'objet (par exemple `1.2.3.4`). Sinon, laissez ce champ vide.

Pour plus d'informations sur la configuration, vous pouvez aussi consulter la [section consacrée à l'horodatage](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
