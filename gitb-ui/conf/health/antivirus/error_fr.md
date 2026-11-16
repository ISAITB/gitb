Le service d'analyse antivirus est activé mais ne fonctionne pas correctement. La vérification du service a signalé l'erreur suivante :
```
%s
```

#### Quel est l'impact ?

Un service antivirus activé mais non fonctionnel **fera échouer** toute importation de fichiers par les utilisateurs. Ces importations comprennent :
* Les **suites de tests** importées par les administrateurs de la communauté.
* Les **propriétés de configuration** de tous les niveaux (domaine, organisation, système, déclaration) de type `binary`.
* Les **fichiers importés par les administrateurs**, tels que les ressources de la communauté et du système, les badges et les archives de données.
* Les **saisies de session de test** pour les étapes `interact` qui consistent à importer des fichiers. 

Les actions qui n'impliquent aucune importation de fichier continueront de fonctionner. Notez également que l'exécution des sessions de test qui ne demandent pas
d'importation de fichier à l'utilisateur fonctionnera aussi.

#### Comment corriger ce problème ?

Le service antivirus est activé parce que la variable d'environnement `ANTIVIRUS_SERVER_ENABLED` est définie à `true`.
Une solution de contournement rapide consiste à la définir à `false` pour désactiver temporairement les analyses antivirus.

Pour résoudre le problème définitivement, vous devez cependant déterminer pourquoi le service configuré est hors ligne ou inaccessible 
pour le composant `gitb-ui`. La configuration actuelle (définie par des variables d'environnement) est la suivante :
* `ANTIVIRUS_SERVER_HOST` : `%s`
* `ANTIVIRUS_SERVER_PORT` : `%s`
* `ANTIVIRUS_SERVER_TIMEOUT` : `%s`

Assurez-vous que votre service antivirus est en cours d'exécution et accessible à `gitb-ui` d'après les variables d'environnement
indiquées. Vous pouvez aussi consulter la [section consacrée à l'antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
