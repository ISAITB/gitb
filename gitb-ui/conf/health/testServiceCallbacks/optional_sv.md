Återanrop från [anpassade testtjänster](https://www.itb.ec.europa.eu/docs/services/latest/) är **aktiverade**, och **API-nycklar** är **valfria**. Sådana återanrop görs under testsessioner för att:

- meddela testmotorn att väntande `receive`-steg (eller `interact`-steg med hanterare) kan slutföras.
- skicka meddelanden som läggs till i **testsessionens logg**.

Den aktuella konfigurationen innebär att:

- REST-återanrop är %s.
- SOAP-återanrop är %s.
- Testtjänster kan skicka HTTP-huvudet `ITB-API-KEY` med sin API-nyckel när de gör återanrop. Om en API-nyckel anges verifieras den, och återanropet avvisas om den är ogiltig. Om ingen API-nyckel anges accepteras återanropet ändå.

Detta är en **övergångsperiod** som gör det möjligt att gradvis uppdatera befintliga testtjänster så att de skickar sin API-nyckel.

#### Vad innebär det?

Så länge API-nycklar är valfria kan en extern tjänst skicka ett meddelande för alla aktiva testsessioner, så länge den känner till deras identifierare. Därför bör inställningen betraktas som tillfällig.

Återanrop som accepteras utan API-nyckel rapporteras som varningar i **testmotorns logg** (en gång per testsession och anropare). De tas inte med i testsessionernas loggar. Det gör det möjligt att identifiera de tjänster som fortfarande behöver uppdateras.

#### Hur slutför man övergången?

När alla testtjänster skickar sin API-nyckel inaktiverar du alternativet **API-nycklar är valfria**, så att API-nycklar krävs för alla återanrop. Du kan visa och hantera inställningarna för återanrop från testtjänster på [systemadministrationens skärm](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Du kan också hantera återanrop via miljövariabler som anges för komponenten `gitb-ui`, så här:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_OPTIONAL=true
  ...
```

Mer information om de tillgängliga miljövariablerna finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
