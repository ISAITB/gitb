Tjenesten til e-mail (SMTP) er aktiveret, men fungerer ikke korrekt. Tjenestekontrollen rapporterede følgende fejl:
```
%s
```

#### Hvad er konsekvensen?

Test Bed fortsætter med at fungere, uanset om relateret e-mailafsendelse mislykkes. Der er dog tilfælde, hvor dette kan give problemer:

* Administratorers e-mails, såsom underretninger om selvregistrering og påmindelser om input til testsessioner, sendes ikke.
* Hvis kontakt til support er aktiveret (aktuelt **%s**), vil brugere få fejl, når kontaktformularen indsendes.

#### Hvordan løses dette?

Gå til [skærmen for systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) og ret de aktuelle e-mailindstillinger. E-mails kan også deaktiveres som en midlertidig løsning. Ved at gøre dette sendes underretninger ikke, og brugerne vil ikke længere se linket **Kontakt support**.
