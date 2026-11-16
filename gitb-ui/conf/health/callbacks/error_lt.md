Testavimo variklio atgaliniai iškvietimai **neveikia tinkamai**. `gitb-srv` testavimo variklio patikra pranešė apie šią klaidą:
```
%s
```

#### Kokia įtaka?

Kol `gitb-srv` komponentas neveikia:
* Naudotojai negalės **paleisti testavimo sesijų**.
* Administratoriai negalės **peržiūrėti testavimo atvejų apibrėžčių**.

#### Kaip tai ištaisyti?

Šiai problemai išspręsti atlikite šiuos veiksmus nuosekliai:
1. Įsitikinkite, kad `gitb-srv` veikia.
2. Patikrinkite vidinę tinklo sąranką ir įsitikinkite, kad niekas neblokuoja prieigos tarp `gitb-ui` ir `gitb-srv`.

Daugiau informacijos rasite [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).