El. pašto (SMTP) paslauga įjungta, bet neveikia tinkamai. Paslaugos patikra pranešė apie šią klaidą:
```
%s
```

#### Kokia įtaka?

Test Bed operacijos toliau veiks nepaisant to, ar nepavyksta išsiųsti susijusių el. laiškų. Vis dėlto yra
atvejų, kai tai gali sukelti problemų:

* Nebus siunčiami administratoriams skirti el. laiškai, pvz., pranešimai apie savarankišką registraciją ir priminimai dėl testavimo sesijų įvesties.
* Jei susisiekimas su pagalba įjungtas (šiuo metu **%s**), naudotojai gaus klaidas pateikdami kontaktinę formą.   

#### Kaip tai ištaisyti?

Eikite į [sistemos administravimo ekraną](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) ir pataisykite dabartinius el. pašto nustatymus. El. laiškus taip pat galima
išjungti kaip laikiną sprendimą. Tokiu atveju pranešimai nebus siunčiami, o naudotojai nebematys 
nuorodos **susisiekti su pagalba**.