Pasirinktinė %s paslauga, kurios identifikatorius `%s`, **neveikia tinkamai**. Paslaugos patikra pranešė apie šią klaidą:
```
%s
```

#### Kokia įtaka?

Jei ši testavimo paslauga aktyviai naudojama testavimo atvejuose kaip atitinkamų testavimo žingsnių tvarkyklė, šie žingsniai
baigsis nesėkme. Norėdami nustatyti, kur ši paslauga naudojama, ieškokite %s žingsnių, kurių atributas `handler` apibrėžtas kaip `$DOMAIN{%s}`.

#### Kaip tai ištaisyti?

Šiai problemai išspręsti:
1. Įsitikinkite, kad paslauga pasiekiama adresu `%s`.
2. Įsitikinkite, kad paslaugos operacija `getModuleDefinition()` įgyvendinta. 

Jei ši paslauga testuose nenaudojama arba tikimasi, kad ji neprisijungusi, turėtumėte nustatyti, kad ji yra **nestebima**. Tai
galima padaryti [redaguojant paslaugos informaciją](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Daugiau informacijos apie operaciją `getModuleDefinition()`, naudojamą būsenos patikrai, rasite
[GITB testavimo paslaugų dokumentacijoje](https://www.itb.ec.europa.eu/docs/services/latest/index.html).