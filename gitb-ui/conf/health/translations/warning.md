Issues were found with the translations of the **default language** and the **available languages** (the languages in use by users):

%s
#### What is the impact?

The Test Bed always continues to work as problems are handled by falling back to other texts:

- **Texts with errors** (e.g. invalid placeholders or markup) are not used. The built-in text is used instead or, for a language added by an administrator, the text of the default language.
- **Missing texts** of a language added by an administrator are taken from the default language.
- **Replaced texts with a changed default text** may no longer fit the new default text and should be reviewed.
- **Texts for unknown keys** are not used by the Test Bed and can be removed.

#### How to fix this?

To review the translations of a language go to the **Languages** section of the [system administration screen](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Select the language to see the texts that need attention, download the file with the texts you provided, correct it and upload it again. Uploading the reviewed file also clears the indication that a default text changed.
