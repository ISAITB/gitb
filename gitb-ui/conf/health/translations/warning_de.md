Bei den Übersetzungen der **Standardsprache** und der **verfügbaren Sprachen** (der von Benutzern verwendeten Sprachen) wurden Probleme festgestellt:

%s
#### Welche Auswirkungen hat das?

Der Test Bed funktioniert weiterhin, da Probleme durch Rückgriff auf andere Texte behandelt werden:

- **Texte mit Fehlern** (z. B. ungültige Platzhalter oder Markup) werden nicht verwendet. Stattdessen wird der eingebaute Text verwendet oder bei einer vom Administrator hinzugefügten Sprache der Text der Standardsprache.
- **Fehlende Texte** einer vom Administrator hinzugefügten Sprache werden aus der Standardsprache übernommen.
- **Ersetzte Texte mit geändertem Standardtext** passen unter Umständen nicht mehr zum neuen Standardtext und sollten überprüft werden.
- **Texte für unbekannte Schlüssel** werden vom Test Bed nicht verwendet und können entfernt werden.

#### Wie kann das behoben werden?

Um die Übersetzungen einer Sprache zu überprüfen, gehen Sie zum Bereich **Sprachen** des [Systemadministrationsbildschirms](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Wählen Sie die Sprache aus, um die Texte mit Handlungsbedarf anzuzeigen, laden Sie die Datei mit den von Ihnen bereitgestellten Texten herunter, korrigieren Sie sie und laden Sie sie erneut hoch. Das Hochladen der überprüften Datei entfernt außerdem den Hinweis, dass sich ein Standardtext geändert hat.
