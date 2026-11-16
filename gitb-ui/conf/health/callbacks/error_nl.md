Callbacks van de testengine **werken niet correct**. De controle van de testengine `gitb-srv` meldde de volgende fout:
```
%s
```

#### Wat is de impact?

Zolang het onderdeel `gitb-srv` niet beschikbaar is:
* Kunnen gebruikers geen **testsessies starten**.
* Kunnen beheerders geen **testgevaldefinities bekijken**.

#### Hoe lost u dit op?

Volg de onderstaande stappen in de aangegeven volgorde om dit probleem op te lossen:
1. Controleer of `gitb-srv` draait.
2. Controleer uw interne netwerkinstellingen om er zeker van te zijn dat niets de toegang tussen `gitb-ui` en `gitb-srv` blokkeert.

Voor meer informatie kunt u de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen.
