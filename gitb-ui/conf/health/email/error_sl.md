Storitev e-pošte (SMTP) je omogočena, vendar ne deluje pravilno. Preverjanje storitve je javilo naslednjo napako:
```
%s
```

#### Kakšen je vpliv?

Delovanje orodja Test Bed se nadaljuje, tudi če pošiljanje e-pošte spodleti. Kljub temu lahko to v nekaterih primerih povzroči
težave:

* E-poštna sporočila skrbnikom, kot so obvestila o samoregistraciji in opomniki o vnosu v testni seji, ne bodo poslana.
* Če je stik s podporo omogočen (trenutno **%s**), bodo uporabniki ob oddaji kontaktnega obrazca prejeli napake.   

#### Kako to odpraviti?

Odprite [zaslon sistemske administracije](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) in popravite trenutne nastavitve e-pošte. E-pošto je mogoče
kot začasno rešitev tudi onemogočiti. Tako obvestila ne bodo poslana, uporabniki pa ne bodo več videli povezave 
**stik s podporo**.
