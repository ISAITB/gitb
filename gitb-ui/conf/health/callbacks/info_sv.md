Slutpunkterna för återanrop till testmotorn är **localhost-adresser**. Detta innebär att testkomponenter och system under test som anropar testmotorn `gitb-srv` endast kan göra det om de finns på samma värd, vilket normalt ger fel om sådana anrop förväntas. Om inga direkta anrop till testmotorn förväntas orsakar detta inga problem.

Återanrop till testmotorn används i två fall:
* När testfall **tar emot meddelanden** från system under test.
* När [anpassade tilläggstjänster](https://www.itb.ec.europa.eu/docs/services/latest/) används och bidrar med indata till **testsessionernas loggar**.

Testmotorns slutpunkter som ansvarar för detta lyssnar under en `CALLBACK_ROOT_URL` som definieras som en variabel för komponenten `gitb-srv` (förutsatt användning av Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Rot-URL för alla callback-slutpunkter till testmotorn.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Den för närvarande konfigurerade `CALLBACK_ROOT_URL` är `%s`.

Om anrop till testmotorn enligt beskrivningen förväntas, kontrollera att denna URL är korrekt konfigurerad. Observera att huruvida testmotorn ska vara offentligt eller lokalt åtkomlig beror på testfallen och på hur testmotorn nås av eventuella stödjande testtjänster. Mer information finns i avsnittet om åtkomst-URL i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url).
