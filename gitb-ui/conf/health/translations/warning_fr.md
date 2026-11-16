Des problèmes ont été détectés dans les traductions de la **langue par défaut** et des **langues disponibles** (les langues utilisées par les utilisateurs) :

%s
#### Quelles sont les conséquences ?

Test Bed continue de fonctionner dans tous les cas, car les problèmes sont gérés en revenant à d'autres textes :

- **Textes comportant des erreurs** (par exemple des éléments de substitution ou un balisage non valides) ne sont pas utilisés. Le texte intégré est utilisé à la place ou, pour une langue ajoutée par un administrateur, le texte de la langue par défaut.
- **Textes manquants** d'une langue ajoutée par un administrateur sont repris de la langue par défaut.
- **Textes remplacés dont le texte par défaut a changé** risquent de ne plus correspondre au nouveau texte par défaut et doivent être vérifiés.
- **Textes pour des clés inconnues** ne sont pas utilisés par Test Bed et peuvent être supprimés.

#### Comment corriger le problème ?

Pour vérifier les traductions d'une langue, accédez à la section **Langues** de l'[écran d'administration du système](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Sélectionnez la langue pour afficher les textes qui nécessitent une attention, téléchargez le fichier contenant les textes que vous avez fournis, corrigez-le puis importez-le à nouveau. L'importation du fichier vérifié efface également l'indication selon laquelle un texte par défaut a changé.
