Les rappels du moteur de test **ne fonctionnent pas correctement**. La vérification du moteur de test `gitb-srv` a signalé l'erreur suivante :
```
%s
```

#### Quel est l'impact ?

Tant que le composant `gitb-srv` est hors service :
* Les utilisateurs ne pourront pas **lancer de sessions de test**.
* Les administrateurs ne pourront pas **consulter les définitions des cas de test**.

#### Comment corriger ce problème ?

Pour résoudre ce problème, suivez dans l'ordre les étapes suivantes :
1. Assurez-vous que `gitb-srv` est en cours d'exécution.
2. Vérifiez votre configuration réseau interne pour vous assurer que rien ne bloque l'accès entre `gitb-ui` et `gitb-srv`.

Pour plus d'informations, vous pouvez consulter le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
