Les points d'accès de rappel du moteur de test sont des **adresses localhost**. Cela signifie que les composants de test et les systèmes testés
qui appellent le moteur de test `gitb-srv` ne peuvent le faire que s'ils se trouvent sur le même hôte, ce qui provoquera généralement des erreurs si
de tels appels sont attendus. Si aucun appel direct au moteur de test n'est attendu, cela ne pose aucun problème.

Les rappels vers le moteur de test sont utilisés dans deux cas :
* Lorsque des cas de test **reçoivent des messages** de systèmes testés.
* Lorsque des [services d'extension personnalisés](https://www.itb.ec.europa.eu/docs/services/latest/) sont utilisés et fournissent des données aux 
  **journaux de session de test**.

Les points d'accès du moteur de test chargés de cela écoutent sous une `CALLBACK_ROOT_URL` définie comme variable
du composant `gitb-srv` (en supposant l'utilisation de Docker Compose) :
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # L'URL racine de tous les points d'accès de rappel vers le moteur de test.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

La `CALLBACK_ROOT_URL` actuellement configurée est `%s`.

Si vous attendez des appels vers le moteur de test, comme décrit précédemment, assurez-vous que cette URL est correctement configurée. Notez que
le fait que le moteur de test doive être accessible publiquement ou localement dépend de vos cas de test et de la manière dont les services de test
associés accèdent au moteur de test. Pour plus d'informations, consultez la [section sur l'URL d'accès](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
