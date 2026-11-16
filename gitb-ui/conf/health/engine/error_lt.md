Ryšys su testavimo varikliu **neveikia tinkamai**. Tai reiškia, kad `gitb-ui` ir `gitb-srv` komponentai negali
tarpusavyje susisiekti. Atlikti testai ir pranešta apie klaidas išvardyti toliau.

**1 testas:** `gitb-ui` prieiga prie `gitb-srv` – **%s**
```
%s
```

**2 testas:** `gitb-srv` prieiga prie `gitb-ui` (sesijos būsenos naujiniai) – **%s**
```
%s
```

**3 testas:** `gitb-srv` prieiga prie `gitb-ui` (išteklių paieška) – **%s**
```
%s
```

#### Kokia įtaka?

Jei ryšys tarp `gitb-ui` ir `gitb-srv` nutrūkęs, tai reiškia, kad:
* Naudotojai negalės **paleisti testavimo sesijų**.
* Administratoriai negalės **peržiūrėti testavimo atvejų apibrėžčių**.

#### Kaip tai ištaisyti?

Šiai problemai išspręsti atlikite šiuos veiksmus nuosekliai:
1. Įsitikinkite, kad `gitb-srv` veikia.
2. Jei `gitb-ui` per kintamąjį `WEB_CONTEXT_ROOT` nustatėte [pasirinktinę konteksto šaknį](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui),
   įsitikinkite, kad `gitb-srv` kintamasis `REPOSITORY_ROOT_URL` nustatytas atitinkamai. Šiuo metu jie nustatyti atitinkamai kaip `%s` ir `%s`.
3. Įsitikinkite, kad `gitb-ui` ir `gitb-srv` kintamieji `HMAC_KEY` sutampa. Šiuo metu jie %s.
4. Patikrinkite vidinę tinklo sąranką ir įsitikinkite, kad niekas neblokuoja prieigos tarp `gitb-ui` ir `gitb-srv`.

Daugiau informacijos rasite [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).