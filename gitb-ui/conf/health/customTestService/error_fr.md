Le service %s personnalisé ayant l'identifiant `%s` **ne fonctionne pas correctement**. La vérification du service a signalé l'erreur suivante :
```
%s
```

#### Quel est l'impact ?

Si ce service de test est activement utilisé dans des cas de test comme gestionnaire des étapes concernées, ces étapes
échoueront. Pour savoir où ce service est utilisé, recherchez les étapes %s qui définissent `$DOMAIN{%s}` comme valeur de l'attribut
`handler`.

#### Comment corriger ce problème ?

Pour résoudre ce problème :
1. Assurez-vous que le service est joignable à l'adresse `%s`.
2. Vérifiez que l'opération `getModuleDefinition()` du service est implémentée. 

Si ce service n'est pas utilisé dans les tests ou doit être hors ligne, vous devez le définir comme **non surveillé**. Cela
peut se faire lors de la [modification des informations du service](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Pour plus d'informations sur l'opération `getModuleDefinition()` utilisée pour la vérification du statut, consultez la
[documentation des services de test GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
