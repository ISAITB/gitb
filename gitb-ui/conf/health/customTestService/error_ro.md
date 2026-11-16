Serviciul personalizat %s cu identificatorul `%s` **nu funcționează corect**. Verificarea serviciului a raportat următoarea eroare:
```
%s
```

#### Care este impactul?

Dacă acest serviciu de testare este utilizat activ în cazurile de testare ca gestionar al pașilor relevanți, acești pași vor duce la eșecuri. Pentru a determina unde este utilizat acest serviciu, căutați pașii %s care definesc `$DOMAIN{%s}` ca atribut `handler`.

#### Cum se remediază?

Pentru a rezolva această problemă:
1. Asigurați-vă că serviciul este accesibil la `%s`.
2. Asigurați-vă că operațiunea `getModuleDefinition()` a serviciului este implementată.

Dacă acest serviciu nu este utilizat în teste sau este așteptat să fie offline, ar trebui să îl setați ca **nemonitorizat**. Acest lucru se poate face la [editarea informațiilor serviciului](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Pentru mai multe informații despre operațiunea `getModuleDefinition()`, utilizată pentru verificarea stării, consultați [documentația serviciilor de testare GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
