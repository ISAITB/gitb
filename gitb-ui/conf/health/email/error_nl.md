De e-mailservice (SMTP) is ingeschakeld maar werkt niet correct. De servicecontrole meldde de volgende fout:
```
%s
```

#### Wat is de impact?

De werkzaamheden van het Test Bed blijven doorgaan, ongeacht of het verzenden van gerelateerde e-mails mislukt. Toch zijn er gevallen waarin dit problemen kan veroorzaken:

* Meldingen voor beheerders, zoals meldingen van zelfregistratie en herinneringen voor invoer van testsessies, worden niet verzonden.
* Als contact met ondersteuning is ingeschakeld (momenteel **%s**), krijgen gebruikers fouten wanneer zij het contactformulier verzenden.

#### Hoe lost u dit op?

Ga naar het [scherm voor systeembeheer](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) en corrigeer de huidige e-mailinstellingen. E-mails kunnen ook tijdelijk worden uitgeschakeld als tijdelijke oplossing. Hierdoor worden geen meldingen meer verzonden en zien gebruikers de link **contact opnemen met ondersteuning** niet meer.
