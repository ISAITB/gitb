Callback-endpoints til testmotoren er **localhost-adresser**. Det betyder, at testkomponenter og testede systemer, der kalder testmotoren `gitb-srv`, kun kan gøre det, hvis de befinder sig på samme vært. Dette vil typisk resultere i fejl, hvis sådanne kald forventes. Hvis der ikke forventes direkte kald til testmotoren, forårsager dette ingen problemer.

Callbacks til testmotoren anvendes i to tilfælde:
* Når testcases **modtager meddelelser** fra testede systemer.
* Når [tilpassede udvidelsestjenester](https://www.itb.ec.europa.eu/docs/services/latest/) anvendes og leverer input til **logs for testsessioner**.

Testmotorens endpoints, der varetager dette, lytter under en `CALLBACK_ROOT_URL`, som er defineret som en variabel for komponenten `gitb-srv` (under forudsætning af brug af Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Rod-URL'en for alle callback-endpoints til testmotoren.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Den aktuelt konfigurerede `CALLBACK_ROOT_URL` er `%s`.

Hvis der forventes kald til testmotoren som beskrevet ovenfor, skal denne URL være korrekt konfigureret. Bemærk, at det afhænger af testcases, og af hvordan testmotoren tilgås af eventuelle understøttende testtjenester, om testmotoren skal være offentligt eller lokalt tilgængelig. Yderligere oplysninger findes i [afsnittet om adgangs-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
i [installationsvejledningen til produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
