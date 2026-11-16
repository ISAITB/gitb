Sono stati riscontrati problemi nelle traduzioni della **lingua predefinita** e delle **lingue disponibili** (le lingue utilizzate dagli utenti):

%s
#### Qual è l'impatto?

Test Bed continua sempre a funzionare, poiché i problemi vengono gestiti ricorrendo ad altri testi:

- **Testi con errori** (ad esempio segnaposto o markup non validi) non vengono utilizzati. Viene usato invece il testo integrato oppure, per una lingua aggiunta da un amministratore, il testo della lingua predefinita.
- **Testi mancanti** di una lingua aggiunta da un amministratore sono ripresi dalla lingua predefinita.
- **Testi sostituiti con un testo predefinito modificato** potrebbero non essere più adatti al nuovo testo predefinito e devono essere verificati.
- **Testi per chiavi sconosciute** non sono utilizzati da Test Bed e possono essere rimossi.

#### Come risolvere il problema?

Per verificare le traduzioni di una lingua, vada alla sezione **Lingue** della [schermata di amministrazione del sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Selezioni la lingua per visualizzare i testi che richiedono attenzione, scarichi il file con i testi forniti, lo corregga e lo carichi di nuovo. Caricando il file rivisto viene eliminata anche l'indicazione che un testo predefinito è cambiato.
