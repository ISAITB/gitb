Byly zjištěny problémy s překlady **výchozího jazyka** a **dostupných jazyků** (jazyků používaných uživateli):

%s
#### Jaký je dopad?

Test Bed stále funguje, protože problémy se řeší přechodem na jiné texty:

- **Texty s chybami** (např. neplatné zástupné symboly nebo značky) se nepoužívají. Místo nich se použije vestavěný text nebo, u jazyka přidaného správcem, text výchozího jazyka.
- **Chybějící texty** jazyka přidaného správcem se převezmou z výchozího jazyka.
- **Nahrazené texty se změněným výchozím textem** nemusí odpovídat novému výchozímu textu a je vhodné je zkontrolovat.
- **Texty pro neznámé klíče** Test Bed nepoužívá a lze je odstranit.

#### Jak to opravit?

Chcete-li překlady jazyka zkontrolovat, přejděte do sekce **Jazyky** [obrazovky správy systému](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Vyberte jazyk a zobrazí se texty, které vyžadují pozornost. Stáhněte soubor se zadanými texty, opravte jej a znovu nahrajte. Nahráním zkontrolovaného souboru zmizí i upozornění, že se výchozí text změnil.
