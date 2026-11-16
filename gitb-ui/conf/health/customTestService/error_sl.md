Storitev %s po meri z identifikatorjem `%s` **ne deluje pravilno**. Preverjanje storitve je javilo naslednjo napako:
```
%s
```

#### Kakšen je vpliv?

Če se ta testna storitev aktivno uporablja v testnih primerih kot obdelovalnik ustreznih korakov testa, bodo ti koraki
spodleteli. Če želite ugotoviti, kje se storitev uporablja, poiščite korake %s, ki imajo `$DOMAIN{%s}` določen kot atribut
`handler`.

#### Kako to odpraviti?

Za odpravo težave:
1. Prepričajte se, da je storitev dosegljiva na naslovu `%s`.
2. Zagotovite, da je operacija `getModuleDefinition()` storitve izvedena. 

Če se storitev v testih ne uporablja ali naj bi bila nedosegljiva, jo nastavite kot **ni nadzorovana**. To je mogoče
storiti ob [urejanju informacij o storitvi](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Več informacij o operaciji `getModuleDefinition()`, uporabljeni za preverjanje stanja, najdete v
[dokumentaciji testnih storitev GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
