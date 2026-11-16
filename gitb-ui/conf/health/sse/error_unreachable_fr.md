Les communications de l'interface utilisateur ne fonctionnent pas correctement. Cela signifie que le composant `gitb-ui` ne parvient pas à
établir de connexions d'événements envoyés par le serveur (server-sent events) avec son frontend (exécuté dans le navigateur de l'utilisateur).

#### Quel est l'impact ?

Lorsque ces connexions ne peuvent pas être établies, les sessions de test ne pourront pas démarrer si elles sont exécutées de manière interactive via
l'interface utilisateur (les tests sembleront bloqués et ne progresseront jamais). Notez que, bien que les sessions de test ne puissent pas être lancées
de manière interactive, il reste possible de les lancer :

* Via l'interface utilisateur, en choisissant de lancer les tests en **arrière-plan**.
* Via l'**API REST** (si elle est activée).

#### Comment corriger ce problème ?

Les problèmes de communication sont généralement dus à l'une des causes suivantes :
* Des **variables d'environnement** mal configurées dans l'installation du Test Bed, concernant son chemin d'exposition public.
* Un **proxy inverse** ou un **pare-feu** mal configuré, situé entre les utilisateurs qui accèdent au Test Bed et le composant `gitb-ui`.

En commençant par les **variables d'environnement**, vous devez vous assurer que le composant `gitb-ui` définit correctement :
* La variable `TESTBED_HOME_LINK`, qui définit le chemin public complet par lequel les utilisateurs accèdent au Test Bed. Elle est actuellement définie 
  à `%s`.
* La variable `AUTHENTICATION_COOKIE_PATH`, qui définit le chemin auquel le cookie de session des utilisateurs est associé. Elle est 
  actuellement définie à `%s`.
* (Facultatif) La variable `WEB_CONTEXT_ROOT`, qui définit la racine de contexte web interne du composant `gitb-ui`. Elle est
  actuellement définie à `%s`.

Concernant ces variables, assurez-vous que :
1. Toutes les variables sont définies aux valeurs attendues.
2. La variable `TESTBED_HOME_LINK` se termine par la valeur de `AUTHENTICATION_COOKIE_PATH`.
3. Si vous définissez une variable `WEB_CONTEXT_ROOT` et [utilisez un proxy inverse](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   le proxy établit correctement la correspondance entre le chemin public et le chemin interne.
4. Aucune barre oblique finale superflue ne figure dans ces propriétés, ce qui les rendrait incohérentes.

Si vous êtes certain que ces variables sont correctement configurées, la cause restante serait un **proxy inverse
ou un pare-feu mal configuré**. Les événements envoyés par le serveur sont de simples réponses HTTP de longue durée (de type `text/event-stream`) ; vous devez donc vous assurer
que :
* Aucun proxy ni pare-feu en place ne bloque ou ne met fin aux réponses HTTP de longue durée (vérifiez les délais de lecture ou d'inactivité des proxys,
  qui doivent être d'au moins quelques minutes).
* Aucun proxy ne met en mémoire tampon ni ne compresse les réponses du Test Bed (voir les recommandations pour désactiver la mise en mémoire tampon des proxys).
* Le proxy transmet le cookie de session des utilisateurs au composant `gitb-ui`.

Notez que lorsque les utilisateurs ouvrent de nombreux onglets du Test Bed en HTTP/1.1 simple, les navigateurs limitent le nombre de connexions
par site (généralement à 6), ce qui peut provoquer des retards. L'utilisation de **HTTP/2** sur votre proxy inverse évite cette limitation.
Selon la configuration, vous pourrez aussi trouver des erreurs pertinentes dans l'onglet de surveillance réseau de votre navigateur.

Pour plus d'informations, vous pouvez consulter le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), et en particulier les sections sur
[la détermination de l'URL d'accès](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[la préparation de la configuration de base](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[la configuration d'un proxy inverse](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) et 
[la configuration de votre pare-feu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
