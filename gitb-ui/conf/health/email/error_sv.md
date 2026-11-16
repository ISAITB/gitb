E-posttjänsten (SMTP) är aktiverad men fungerar inte korrekt. Tjänstekontrollen rapporterade följande fel:
```
%s
```

#### Vad är konsekvensen?

Test Bed-åtgärderna fortsätter att fungera oavsett om e-postutskick misslyckas. Det finns dock fall där detta kan orsaka problem:

* Administratörsmeddelanden, till exempel notiser om självregistrering och påminnelser om testsessionsindata, skickas inte.
* Om kontakt med support är aktiverad (för närvarande **%s**) får användare fel när de skickar kontaktformuläret.

#### Hur åtgärdas detta?

Gå till [skärmen för systemadministration](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) och korrigera de aktuella e-postinställningarna. E-post kan även inaktiveras som en tillfällig lösning. Då skickas inga notiser, och användare kommer inte längre att se länken **kontakta support**.
