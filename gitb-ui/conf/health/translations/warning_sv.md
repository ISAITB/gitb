Problem har upptäckts i översättningarna för **standardspråket** och de **tillgängliga språken** (de språk som användarna använder):

%s
#### Vad är konsekvensen?

Test Bed fortsätter alltid att fungera eftersom problemen hanteras genom att falla tillbaka på andra texter:

- **Texter med fel** (t.ex. ogiltiga platshållare eller markup) används inte. I stället används den inbyggda texten eller, för ett språk som lagts till av en administratör, texten på standardspråket.
- **Saknade texter** för ett språk som lagts till av en administratör hämtas från standardspråket.
- **Ersatta texter med ändrad standardtext** passar kanske inte längre till den nya standardtexten och bör granskas.
- **Texter för okända nycklar** används inte av Test Bed och kan tas bort.

#### Hur åtgärdas detta?

För att granska översättningarna för ett språk, gå till avsnittet **Språk** i [systemadministrationsskärmen](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Välj språket för att se de texter som behöver uppmärksamhet, ladda ned filen med de angivna texterna, rätta den och ladda upp den igen. När den granskade filen laddas upp tas även markeringen bort om att en standardtext har ändrats.
