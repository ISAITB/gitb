Den anpassade tjänsten %s med identifieraren `%s` fungerar **inte korrekt**. Tjänstekontrollen rapporterade följande fel:
```
%s
```

#### Vad är konsekvensen?

Om denna testtjänst aktivt används i testfall som hanterare för relevanta teststeg kommer dessa steg att resultera i fel. För att identifiera var tjänsten används, sök efter %s-steg som definierar `$DOMAIN{%s}` som attributet `handler`.

#### Hur åtgärdas detta?

För att åtgärda problemet:
1. Kontrollera att tjänsten kan nås på `%s`.
2. Säkerställ att tjänstens operation `getModuleDefinition()` är implementerad.

Om denna tjänst inte används i tester eller förväntas vara offline bör den ställas in som **inte övervakad**. Detta kan göras vid [redigering av tjänstens information](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
För mer information om operationen `getModuleDefinition()` som används för statuskontrollen, se [dokumentationen för GITB-testtjänster](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
