Sähköpostipalvelu (SMTP) on käytössä mutta ei toimi oikein. Palvelun tarkistus ilmoitti seuraavan virheen:
```
%s
```

#### Mikä on vaikutus?

Test Bedin toiminnot jatkuvat riippumatta siitä, epäonnistuuko sähköpostin lähetys. On kuitenkin tilanteita,
joissa tämä voi aiheuttaa ongelmia:

* Ylläpitäjille tarkoitettuja sähköposteja, kuten itserekisteröitymisilmoituksia ja testi-istunnon syötteen muistutuksia, ei lähetetä.
* Jos tukeen yhteydenotto on käytössä (nyt **%s**), käyttäjät saavat virheitä yhteydenottolomaketta lähettäessään.

#### Miten tämä korjataan?

Siirry [järjestelmän ylläpitonäkymään](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) ja korjaa nykyiset sähköpostiasetukset. Sähköpostit voi myös
poistaa käytöstä väliaikaisena korjauksena. Tällöin ilmoituksia ei lähetetä, eikä käyttäjille enää näytetä
**Ota yhteyttä tukeen** -linkkiä.
