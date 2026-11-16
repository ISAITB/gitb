Apelurile inverse ale motorului de testare **nu funcționează corect**. Verificarea componentei `gitb-srv` (motorul de testare) a raportat următoarea eroare:
```
%s
```

#### Care este impactul?

Atât timp cât componenta `gitb-srv` este oprită:
* Utilizatorii nu vor putea **porni sesiuni de testare**.
* Administratorii nu vor putea **vizualiza definițiile cazurilor de testare**.

#### Cum se remediază?

Pentru a rezolva această problemă, parcurgeți în ordine următorii pași:
1. Asigurați-vă că `gitb-srv` rulează.
2. Verificați configurarea rețelei interne, pentru a vă asigura că nimic nu blochează accesul dintre `gitb-ui` și `gitb-srv`.

Pentru mai multe informații, consultați [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
