Les communications du moteur de test **ne fonctionnent pas correctement**. Cela signifie que les composants `gitb-ui` et `gitb-srv` ne parviennent pas
à communiquer entre eux. Les tests effectués et les erreurs signalées sont listés ci-dessous.

**Test 1 :** Accès de `gitb-ui` à `gitb-srv` - **%s**
```
%s
```

**Test 2 :** Accès de `gitb-srv` à `gitb-ui` (mises à jour du statut des sessions) - **%s**
```
%s
```

**Test 3 :** Accès de `gitb-srv` à `gitb-ui` (recherche de ressources) - **%s**
```
%s
```

#### Quel est l'impact ?

Si la communication entre `gitb-ui` et `gitb-srv` est interrompue :
* Les utilisateurs ne pourront pas **lancer de sessions de test**.
* Les administrateurs ne pourront pas **consulter les définitions des cas de test**.

#### Comment corriger ce problème ?

Pour résoudre ce problème, suivez dans l'ordre les étapes suivantes :
1. Assurez-vous que `gitb-srv` est en cours d'exécution.
2. Si vous avez défini une [racine de contexte personnalisée](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   pour `gitb-ui` au moyen de la variable `WEB_CONTEXT_ROOT`, assurez-vous que la variable `REPOSITORY_ROOT_URL` de `gitb-srv` est
   définie en conséquence. Elles sont actuellement définies respectivement à `%s` et `%s`.
3. Assurez-vous que les variables `HMAC_KEY` de `gitb-ui` et de `gitb-srv` correspondent. Actuellement, elles %s.
4. Vérifiez votre configuration réseau interne pour vous assurer que rien ne bloque l'accès entre `gitb-ui` et `gitb-srv`.

Pour plus d'informations, vous pouvez consulter le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
