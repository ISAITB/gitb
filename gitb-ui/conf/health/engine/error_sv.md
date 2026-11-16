Kommunikationen med testmotorn fungerar **inte korrekt**. Detta innebär att komponenterna `gitb-ui` och `gitb-srv` inte kan kommunicera med varandra. De utförda testerna och rapporterade felen visas nedan.

**Test 1:** Åtkomst från `gitb-ui` till `gitb-srv` - **%s**
```
%s
```

**Test 2:** Åtkomst från `gitb-srv` till `gitb-ui` (uppdateringar av sessionsstatus) - **%s**
```
%s
```

**Test 3:** Åtkomst från `gitb-srv` till `gitb-ui` (resursuppslag) - **%s**
```
%s
```

#### Vad är konsekvensen?

Om kommunikationen mellan `gitb-ui` och `gitb-srv` är nedbruten innebär detta att:
* Användare inte kan **starta testsessioner**.
* Administratörer inte kan **visa testfallsdefinitioner**.

#### Hur åtgärdas detta?

För att lösa problemet, gå igenom följande steg i tur och ordning:
1. Kontrollera att `gitb-srv` körs.
2. Om en [anpassad kontextrot](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui) har angetts för `gitb-ui` via variabeln `WEB_CONTEXT_ROOT`, kontrollera att `REPOSITORY_ROOT_URL` för `gitb-srv` är angiven i enlighet med detta. Dessa är för närvarande satta till `%s` respektive `%s`.
3. Kontrollera att variablerna `HMAC_KEY` för `gitb-ui` och `gitb-srv` överensstämmer. Dessa är för närvarande %s.
4. Kontrollera nätverksuppsättningen internt för att säkerställa att ingenting blockerar åtkomst mellan `gitb-ui` och `gitb-srv`.

Mer information finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
