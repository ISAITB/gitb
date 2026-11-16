Den tilpassede %s-tjeneste med identifikatoren `%s` fungerer **ikke korrekt**. Tjenestekontrollen rapporterede følgende fejl:
```
%s
```

#### Hvad er konsekvensen?

Hvis denne testtjeneste aktivt anvendes i testcases som håndterer for relevante testtrin, vil disse trin resultere i fejl. For at finde ud af, hvor tjenesten anvendes, skal der søges efter %s-trin, der definerer `$DOMAIN{%s}` som attributten `handler`.

#### Hvordan løses dette?

For at løse problemet:
1. Sørg for, at tjenesten kan nås på `%s`.
2. Sørg for, at tjenestens operation `getModuleDefinition()` er implementeret.

Hvis denne tjeneste ikke anvendes i tests, eller hvis den forventes at være offline, bør den indstilles til **ikke overvåget**. Dette kan gøres, når [oplysningerne om tjenesten redigeres](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Yderligere oplysninger om operationen `getModuleDefinition()`, der anvendes til statuskontrollen, findes i [dokumentationen for GITB-testtjenester](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
