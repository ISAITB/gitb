Les communications de l'interface utilisateur sont **retardées**. Cela signifie que le composant `gitb-ui` parvient à ouvrir une
connexion d'événements envoyés par le serveur (server-sent events) avec son frontend (exécuté dans le navigateur de l'utilisateur), mais que les événements qu'il envoie ne sont pas
livrés immédiatement.

#### Quel est l'impact ?

Les mises à jour des sessions de test en cours (par exemple la progression des étapes de test ou les demandes de saisie utilisateur) parviendront à l'interface utilisateur
avec retard, ou par à-coups. Lorsque les tests sont exécutés de manière interactive via l'interface utilisateur, ils peuvent sembler bloqués ou
progresser avec de longs délais. Notez qu'il reste possible d'exécuter des tests sans dépendre de cette communication :
* Via l'interface utilisateur, en choisissant de lancer les tests en **arrière-plan**.
* Via l'**API REST** (si elle est activée).

#### Comment corriger ce problème ?

Cela est généralement dû à un **proxy inverse** (ou à un autre composant réseau) situé entre les utilisateurs et le composant `gitb-ui`
et qui met les réponses en mémoire tampon. Vous devez désactiver cette mise en mémoire tampon pour les chemins du Test Bed, par exemple :
* Pour **nginx**, définissez `proxy_buffering off;` (le Test Bed envoie aussi un en-tête de réponse `X-Accel-Buffering: no` qui
  désactive par défaut la mise en mémoire tampon pour nginx, sauf si le proxy est configuré pour l'ignorer via `proxy_ignore_headers`).
* Pour **Apache HTTP Server**, utilisez `flushpackets=on` dans la définition de `ProxyPass`.
* Pour **HAProxy**, n'utilisez pas `option http-buffer-request` et assurez-vous qu'aucune compression n'est appliquée aux réponses `text/event-stream`.
* Pour les **contrôleurs Ingress de Kubernetes**, appliquez les annotations équivalentes pour désactiver la mise en mémoire tampon du proxy.

Assurez-vous également qu'aucune compression (par exemple gzip) appliquée par le proxy n'est activée pour les réponses `text/event-stream`.

Pour plus d'informations, vous pouvez consulter le [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), et en particulier la section sur la
[configuration d'un proxy inverse](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
