Kommunikationen med testmotoren fungerer **ikke korrekt**. Det betyder, at komponenterne `gitb-ui` og `gitb-srv` ikke kan kommunikere med hinanden. De udførte tests og de rapporterede fejl er angivet nedenfor.

**Test 1:** Adgang fra `gitb-ui` til `gitb-srv` - **%s**
```
%s
```

**Test 2:** Adgang fra `gitb-srv` til `gitb-ui` (opdateringer af sessionsstatus) - **%s**
```
%s
```

**Test 3:** Adgang fra `gitb-srv` til `gitb-ui` (opslag af ressource) - **%s**
```
%s
```

#### Hvad er konsekvensen?

Hvis kommunikationen mellem `gitb-ui` og `gitb-srv` er nede, betyder det, at:
* Brugere ikke kan **starte testsessioner**.
* Administratorer ikke kan **se testcasedefinitioner**.

#### Hvordan løses dette?

For at løse problemet gennemføres følgende trin i rækkefølge:
1. Sørg for, at `gitb-srv` kører.
2. Hvis der er angivet en [brugerdefineret kontekstrod](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   for `gitb-ui` via variablen `WEB_CONTEXT_ROOT`, skal det sikres, at `REPOSITORY_ROOT_URL` for `gitb-srv` er sat tilsvarende. Disse er aktuelt sat til henholdsvis `%s` og `%s`.
3. Sørg for, at variablerne `HMAC_KEY` for `gitb-ui` og `gitb-srv` stemmer overens. Status: %s.
4. Kontrollér opsætningen af det interne netværk for at sikre, at intet blokerer adgangen mellem `gitb-ui` og `gitb-srv`.

Yderligere oplysninger findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
