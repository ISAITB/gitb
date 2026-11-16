Återanrop till testmotorn fungerar **inte korrekt**. Kontrollen av testmotorn `gitb-srv` rapporterade följande fel:
```
%s
```

#### Vad är konsekvensen?

Medan komponenten `gitb-srv` är nere:
* Användare kan inte **starta testsessioner**.
* Administratörer kan inte **visa testfallsdefinitioner**.

#### Hur åtgärdas detta?

För att lösa problemet, gå igenom följande steg i tur och ordning:
1. Kontrollera att `gitb-srv` körs.
2. Kontrollera nätverksuppsättningen internt för att säkerställa att ingenting blockerar åtkomst mellan `gitb-ui` och `gitb-srv`.

Mer information finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
