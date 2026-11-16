Le service d'analyse antivirus est actuellement **désactivé**. Étant donné que vous êtes en **mode production**,
il s'agit d'une vulnérabilité importante à corriger. 

#### Quel est l'impact ?

Un service d'analyse antivirus désactivé ne génère pas d'erreurs, mais signifie que les fichiers importés par les utilisateurs ne sont actuellement pas
analysés. Ces importations comprennent :

* Les **suites de tests** importées par les administrateurs de la communauté.
* Les **propriétés de configuration** de tous les niveaux (domaine, organisation, système, déclaration) de type `binary`.
* Les **fichiers importés par les administrateurs**, tels que les ressources de la communauté et du système, les badges et les archives de données.
* Les **saisies de session de test** pour les étapes `interact` qui consistent à importer des fichiers. 

Comme vous êtes en **mode production**, on suppose que des utilisateurs finaux accèdent à votre instance du Test Bed.
Selon la configuration de vos tests, vous pourriez être exposé à des fichiers malveillants importés par des utilisateurs non administrateurs
et qui passeraient inaperçus.

#### Comment activer le service ?

Le service antivirus se gère au moyen de variables d'environnement. Pour l'activer, vous devez adapter la configuration
du composant `gitb-ui` comme suit (en supposant l'utilisation de Docker Compose) :

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Définir sur true pour activer le service.
     - ANTIVIRUS_SERVER_ENABLED = true
     # L'adresse de l'hôte à laquelle gitb-ui peut joindre le service antivirus.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Le port sur lequel le service antivirus est à l'écoute.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Des informations complémentaires sont disponibles dans la [section consacrée à l'antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
