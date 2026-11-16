Le service d'horodatage de confiance est **activé** et **fonctionne**, mais les horodatages qu'il fournit **ne contiennent pas le certificat du service**. Le Test Bed est par ailleurs configuré pour inclure des données de validation à long terme dans les signatures PDF (la variable d'environnement `SIGNATURE_LT_ENABLED` est définie à `true`).

#### Quel est l'impact ?

Les données de validation à long terme (certificats et informations de révocation, produisant des signatures du niveau **B-LT** de la PAdES baseline) sont également collectées pour le certificat du service qui a émis l'horodatage de confiance. Comme le service ne fournit pas son certificat, **aucune donnée de validation ne peut être ajoutée pour l'horodatage**. Les rapports PDF configurés pour inclure des signatures numériques seront tout de même générés et signés, avec un horodatage de confiance et les données de validation du certificat de signature. Toutefois, les validateurs qui ne peuvent pas récupérer par ailleurs le certificat du service d'horodatage risquent de ne pas pouvoir vérifier l'horodatage. Les signatures numériques étant facultatives, cela n'a aucun impact sur le fonctionnement du Test Bed.

#### Comment corriger ce problème ?

Les demandes d'horodatage demandent toujours au service d'inclure son certificat : il s'agit donc d'un choix du service que vous utilisez. Vous devez soit utiliser un service qui inclut son certificat dans les horodatages qu'il délivre, soit, si les données de validation à long terme ne sont pas nécessaires, définir `SIGNATURE_LT_ENABLED` à `false`. Le service est actuellement configuré comme suit (tous les paramètres sont des variables d'environnement du composant `gitb-ui`) :

* `TSA_SERVER_URL` : `%1$s`
* `TSA_SERVER_TIMEOUT` : %2$s secondes
* `TSA_SERVER_AUTH_ENABLED` : %3$s
* `TSA_SERVER_POLICY_OID` : %4$s

Pour plus d'informations sur la configuration, vous pouvez aussi consulter la [section consacrée à l'horodatage](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
du [guide d'installation en production](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
