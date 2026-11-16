Le service de courriel (SMTP) est activé mais ne fonctionne pas correctement. La vérification du service a signalé l'erreur suivante :
```
%s
```

#### Quel est l'impact ?

Les opérations du Test Bed continueront de fonctionner même si l'envoi des courriels correspondants échoue. Il existe néanmoins des 
cas où cela peut poser problème :

* Les courriels destinés aux administrateurs, tels que les notifications d'auto-inscription et les rappels de saisie dans une session de test, ne seront pas envoyés.
* Si le contact avec le support est activé (état actuel : **%s**), les utilisateurs obtiendront des erreurs lors de l'envoi du formulaire de contact.   

#### Comment corriger ce problème ?

Accédez à l'[écran d'administration du système](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) et corrigez les paramètres de courriel actuels. Les courriels peuvent aussi
être désactivés à titre de correction temporaire. Dans ce cas, les notifications ne seront pas envoyées et les utilisateurs ne verront plus le lien
**Contacter le support**.
