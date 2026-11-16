Az e-mail- (SMTP-) szolgáltatás engedélyezve van, de nem működik megfelelően. A szolgáltatás ellenőrzése a következő hibát jelentette:
```
%s
```

#### Mi a hatása?

A Test Bed működése folytatódik attól függetlenül, hogy a kapcsolódó e-mail-küldés sikertelen. Mindazonáltal vannak
esetek, amikor ez problémát okozhat:

* Az adminisztrátori e-mailek, például az önregisztrációs értesítések és a tesztmunkamenet-bemenetekre vonatkozó emlékeztetők nem lesznek elküldve.
* Ha az ügyfélszolgálat elérése engedélyezett (jelenleg: **%s**), a felhasználók hibát kapnak a kapcsolatfelvételi űrlap beküldésekor.

#### Hogyan javítható?

Lépjen a [rendszeradminisztrációs képernyőre](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings), és javítsa a jelenlegi e-mail-beállításokat. Az e-mailek ideiglenes megoldásként le is
tilthatók. Ekkor az értesítések nem lesznek elküldve, és a felhasználók többé nem látják az
**ügyfélszolgálat kapcsolatfelvétel** hivatkozást.
