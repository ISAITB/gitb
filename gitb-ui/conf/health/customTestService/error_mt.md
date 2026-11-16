Is-servizz personalizzat %s bl-identifikatur `%s` **mhuwiex qed jaħdem sew**. Iċ-ċekk tas-servizz irrapporta l-iżball li ġej:
```
%s
```

#### X'inhu l-impatt?

Jekk dan is-servizz tat-test jintuża b'mod attiv fil-każijiet tat-test bħala l-handler tal-passi rilevanti tat-test, dawn il-passi se jirriżultaw
f'fallimenti. Biex tiddetermina fejn jintuża dan is-servizz fittex passi %s, li jiddefinixxu `$DOMAIN{%s}` bħala l-attribut
`handler`.

#### Kif jissolva dan?

Biex tindirizza din il-problema:
1. Ara li s-servizz jista' jintlaħaq f'`%s`.
2. Ara li l-operazzjoni `getModuleDefinition()` tas-servizz hija implimentata.

Jekk dan is-servizz ma jintużax fit-testijiet jew huwa mistenni jkun offline, għandek tistabbilih bħala **mhux immonitorjat**. Dan
jista' jsir meta [teditja l-informazzjoni tas-servizz](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Għal aktar informazzjoni dwar l-operazzjoni `getModuleDefinition()` użata għaċ-ċekk tal-istatus, irreferi għad-
[dokumentazzjoni tas-servizzi tat-test GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).