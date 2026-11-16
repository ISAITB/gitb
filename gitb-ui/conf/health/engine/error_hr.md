Komunikacija testnog mehanizma **ne radi ispravno**. To znači da komponente `gitb-ui` i `gitb-srv` ne mogu
međusobno komunicirati. Provedeni testovi i prijavljene pogreške navedeni su u nastavku.

**Test 1:** Pristup iz `gitb-ui` u `gitb-srv` - **%s**
```
%s
```

**Test 2:** Pristup iz `gitb-srv` u `gitb-ui` (ažuriranja statusa sesije) - **%s**
```
%s
```

**Test 3:** Pristup iz `gitb-srv` u `gitb-ui` (dohvat resursa) - **%s**
```
%s
```

#### Kakav je utjecaj?

Ako komunikacija između `gitb-ui` i `gitb-srv` ne radi, to znači da:
* Korisnici neće moći **pokretati testne sesije**.
* Administratori neće moći **pregledavati definicije testnih slučajeva**.

#### Kako to riješiti?

Za rješavanje ovog problema slijedite sljedeće korake redom:
1. Provjerite da je `gitb-srv` pokrenut.
2. Ako ste za `gitb-ui` putem varijable `WEB_CONTEXT_ROOT` postavili [prilagođeni korijen konteksta](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui),
   provjerite je li `REPOSITORY_ROOT_URL` komponente `gitb-srv` postavljen u skladu s tim. Trenutačno su postavljeni
   na `%s`, odnosno `%s`.
3. Provjerite da se varijable `HMAC_KEY` za `gitb-ui` i `gitb-srv` podudaraju. Trenutačno: %s.
4. Provjerite svoje postavke internog umrežavanja kako biste osigurali da ništa ne blokira pristup između `gitb-ui` i `gitb-srv`.

Više informacija potražite u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
