Problémák merültek fel az **alapértelmezett nyelv** és az **elérhető nyelvek** (a felhasználók által használt nyelvek) fordításaiban:

%s
#### Mi a hatása?

A Test Bed továbbra is működik, mert a problémákat más szövegekre való visszalépéssel kezeli:

- **Hibás szövegek** (pl. érvénytelen paraméterek vagy jelölés) nem kerülnek felhasználásra. Helyettük a beépített szöveg, adminisztrátor által hozzáadott nyelv esetén pedig az alapértelmezett nyelv szövege kerül felhasználásra.
- Egy adminisztrátor által hozzáadott nyelv **hiányzó szövegeit** az alapértelmezett nyelvből vesszük.
- Az **alapértelmezett szöveg megváltozása miatt felülírt szövegek** már nem feltétlenül illeszkednek az új alapértelmezett szöveghez, ezeket felül kell vizsgálni.
- Az **ismeretlen kulcsokhoz tartozó szövegeket** a Test Bed nem használja, eltávolíthatók.

#### Hogyan lehet ezt megoldani?

A nyelv fordításainak felülvizsgálatához lépjen a [rendszeradminisztrációs felület](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) **Nyelvek** részére. Válassza ki a nyelvet, hogy megtekinthesse a figyelmet igénylő szövegeket, töltse le a megadott szövegeket tartalmazó fájlt, javítsa ki, majd töltse fel újra. A felülvizsgált fájl feltöltése egyúttal törli azt a jelzést is, hogy az alapértelmezett szöveg megváltozott.
