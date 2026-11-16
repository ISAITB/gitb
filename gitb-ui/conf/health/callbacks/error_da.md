Callbacks til testmotoren fungerer **ikke korrekt**. Kontrollen af testmotoren `gitb-srv` rapporterede følgende fejl:
```
%s
```

#### Hvad er konsekvensen?

Mens komponenten `gitb-srv` er nede:
* Brugere kan ikke **starte testsessioner**.
* Administratorer kan ikke **se testcasedefinitioner**.

#### Hvordan løses dette?

For at løse problemet gennemføres følgende trin i rækkefølge:
1. Sørg for, at `gitb-srv` kører.
2. Kontrollér opsætningen af det interne netværk for at sikre, at intet blokerer adgangen mellem `gitb-ui` og `gitb-srv`.

Yderligere oplysninger findes i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
