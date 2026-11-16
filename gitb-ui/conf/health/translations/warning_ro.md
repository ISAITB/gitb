Au fost identificate probleme în traducerile **limbii implicite** și ale **limbilor disponibile** (limbile utilizate de utilizatori):

%s
#### Care este impactul?

Test Bed continuă să funcționeze întotdeauna, deoarece problemele sunt gestionate prin utilizarea altor texte:

- **Texte cu erori** (de exemplu, elemente de substituție sau marcaj nevalide) nu sunt folosite. În locul lor se folosește textul integrat sau, pentru o limbă adăugată de un administrator, textul din limba implicită.
- **Texte lipsă** ale unei limbi adăugate de un administrator sunt preluate din limba implicită.
- **Texte înlocuite cu un text implicit modificat** pot să nu mai corespundă noului text implicit și trebuie revizuite.
- **Texte pentru chei necunoscute** nu sunt folosite de Test Bed și pot fi eliminate.

#### Cum se remediază?

Pentru a revizui traducerile unei limbi, accesați secțiunea **Limbi** din [ecranul de administrare a sistemului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Selectați limba pentru a vedea textele care necesită atenție, descărcați fișierul cu textele furnizate, corectați-l și încărcați-l din nou. Încărcarea fișierului revizuit șterge, de asemenea, indicația că un text implicit s-a modificat.
