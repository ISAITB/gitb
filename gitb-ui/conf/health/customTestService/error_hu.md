A(z) %s egyedi szolgáltatás `%s` azonosítóval **nem működik megfelelően**. A szolgáltatás ellenőrzése a következő hibát jelentette:
```
%s
```

#### Mi a hatása?

Ha ezt a tesztszolgáltatást a tesztesetek aktívan használják az érintett tesztlépések kezelőjeként, ezek a lépések hibával
járnak. A szolgáltatás használati helyének megállapításához keresse a(z) %s lépéseket, amelyek `handler`
attribútumként a `$DOMAIN{%s}` értéket adják meg.

#### Hogyan javítható?

A probléma megoldásához:
1. Győződjön meg arról, hogy a szolgáltatás elérhető a(z) `%s` címen.
2. Győződjön meg arról, hogy a szolgáltatás `getModuleDefinition()` művelete meg van valósítva.

Ha a szolgáltatást a tesztek nem használják, vagy várhatóan offline van, állítsa **nem figyeltre**. Ez
a [szolgáltatás adatainak szerkesztésekor](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services) tehető meg.
Az állapotellenőrzéshez használt `getModuleDefinition()` műveletről további információt a
[GITB tesztszolgáltatások dokumentációjában](https://www.itb.ec.europa.eu/docs/services/latest/index.html) talál.
