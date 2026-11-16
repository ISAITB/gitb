Zistili sa problémy s prekladmi **predvoleného jazyka** a **dostupných jazykov** (jazykov používaných užívateľmi):

%s
#### Aký je dopad?

Test Bed stále funguje, pretože problémy sa riešia prechodom na iné texty:

- **Texty s chybami** (napr. neplatné zástupné symboly alebo značky) sa nepoužívajú. Namiesto nich sa použije vstavaný text alebo, pri jazyku pridanom správcom, text predvoleného jazyka.
- **Chýbajúce texty** jazyka pridaného správcom sa prevezmú z predvoleného jazyka.
- **Nahradené texty so zmeneným predvoleným textom** nemusia zodpovedať novému predvolenému textu a je vhodné ich skontrolovať.
- **Texty pre neznáme kľúče** Test Bed nepoužíva a možno ich odstrániť.

#### Ako to opraviť?

Ak chcete skontrolovať preklady jazyka, prejdite do sekcie **Jazyky** [obrazovky správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Vyberte jazyk, zobrazia sa texty, ktoré vyžadujú pozornosť. Stiahnite súbor so zadanými textami, opravte ho a znovu nahrajte. Nahraním skontrolovaného súboru zmizne aj upozornenie, že sa predvolený text zmenil.
