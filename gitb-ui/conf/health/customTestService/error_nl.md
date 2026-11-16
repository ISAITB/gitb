De aangepaste %s-service met identifier `%s` **werkt niet correct**. De servicecontrole meldde de volgende fout:
```
%s
```

#### Wat is de impact?

Als deze testservice actief in testgevallen wordt gebruikt als afhandelaar van de betreffende teststappen, zullen deze stappen mislukken. Om te bepalen waar deze service wordt gebruikt, zoekt u naar %s-stappen die `$DOMAIN{%s}` definiëren als het attribuut `handler`.

#### Hoe lost u dit op?

Om dit probleem op te lossen:
1. Controleer of de service bereikbaar is op `%s`.
2. Controleer of de bewerking `getModuleDefinition()` van de service is geïmplementeerd.

Als deze service niet in tests wordt gebruikt of naar verwachting offline is, kunt u deze instellen als **niet bewaakt**. Dit kan worden gedaan bij [het bewerken van de gegevens van de service](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Voor meer informatie over de bewerking `getModuleDefinition()` die voor de statuscontrole wordt gebruikt, raadpleegt u de
[documentatie van de GITB-testservices](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
