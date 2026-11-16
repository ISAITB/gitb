Der er konstateret problemer med oversættelserne af **standardsproget** og de **tilgængelige sprog** (de sprog, som brugerne anvender):

%s
#### Hvad er konsekvensen?

Test Bed fungerer altid videre, idet problemer håndteres ved at falde tilbage til andre tekster:

- **Tekster med fejl** (f.eks. ugyldige pladsholdere eller markup) bruges ikke. I stedet bruges den indbyggede tekst, eller for et sprog tilføjet af en administrator teksten på standardsproget.
- **Manglende tekster** i et sprog, som en administrator har tilføjet, hentes fra standardsproget.
- **Erstattede tekster med ændret standardtekst** passer muligvis ikke længere til den nye standardtekst og bør gennemgås.
- **Tekster til ukendte nøgler** bruges ikke af Test Bed og kan fjernes.

#### Hvordan løser De dette?

For at gennemgå oversættelserne for et sprog skal De gå til afsnittet **Sprog** i [systemadministrationsskærmen](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Vælg sproget for at se de tekster, der kræver opmærksomhed, download filen med de tekster, De har angivet, ret den og upload den igen. Upload af den gennemgåede fil fjerner også angivelsen af, at en standardtekst er ændret.
