Kommunikationen med användargränssnittet fungerar **inte korrekt**. Detta innebär att komponenten `gitb-ui` inte kan upprätta anslutningar för server-sända händelser (server-sent events) med sitt användargränssnitt (som körs i användarens webbläsare).

#### Vad är konsekvensen?

När sådana anslutningar inte kan upprättas kan testsessioner inte startas när de körs interaktivt via användargränssnittet (tester verkar hänga sig och fortskrider aldrig). Observera att även om testsessioner inte kan startas interaktivt, är det fortfarande möjligt att göra det:

* Via användargränssnittet, genom att välja att starta tester i **bakgrunden**.
* Via **REST-API:et** (om det är aktiverat).

#### Hur åtgärdas detta?

Kommunikationsproblem beror vanligtvis på antingen:
* Felkonfigurerade **miljövariabler** i Test Bed-uppsättningen avseende dess exponering på offentlig sökväg.
* En felkonfigurerad **omvänd proxy** eller **brandvägg** mellan användarna som kommer åt Test Bed och komponenten `gitb-ui`.

Börja med **miljövariablerna** och kontrollera att komponenten `gitb-ui` definierar följande korrekt:
* Variabeln `TESTBED_HOME_LINK` som definierar den fullständiga offentliga sökvägen som användarna kommer åt Test Bed via. Den är för närvarande satt till `%s`.
* Variabeln `AUTHENTICATION_COOKIE_PATH` som definierar sökvägen som användarnas sessionscookie mappas till. Den är för närvarande satt till `%s`.
* (Valfritt) variabeln `WEB_CONTEXT_ROOT` som definierar den interna webbkontextroten för komponenten `gitb-ui`. Den är för närvarande satt till `%s`.

Kontrollera följande för dessa variabler:
1. Alla variabler är satta till de värden som förväntas.
2. Variabeln `TESTBED_HOME_LINK` slutar med `AUTHENTICATION_COOKIE_PATH`.
3. Om en `WEB_CONTEXT_ROOT` har definierats och en [omvänd proxy används](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), säkerställ att proxyn korrekt mappar mellan den offentliga och den interna sökvägen.
4. Det finns inga extra avslutande snedstreck i någon av dessa egenskaper som gör dem inkonsekventa.

Om dessa variabler är korrekt konfigurerade är den återstående orsaken en felkonfigurerad **omvänd proxy eller brandvägg**. Server-sända händelser är vanliga långlivade HTTP-svar (av typen `text/event-stream`), så säkerställ att:
* Ingen proxy eller brandvägg blockerar eller avslutar långlivade HTTP-svar (kontrollera eventuella läs- eller inaktivitetstidsgränser för proxyn, som bör vara satta till minst några minuter).
* Ingen proxy buffrar eller komprimerar Test Bed-svaren (se rekommendationerna för att inaktivera proxybuffring).
* Proxyn skickar vidare användarnas sessionscookie till komponenten `gitb-ui`.

Observera att när användare öppnar många webbläsarflikar för Test Bed över vanlig HTTP/1.1 begränsar webbläsare antalet anslutningar per webbplats (vanligtvis till 6), vilket kan orsaka fördröjningar. Användning av **HTTP/2** i den omvända proxyn undviker denna begränsning. Beroende på konfigurationen kan relevanta fel också hittas i webbläsarens nätverksövervakning.

Mer information finns i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), särskilt avsnitten om [fastställande av åtkomst-URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), [grundkonfiguration](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), [konfiguration av en omvänd proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) och [konfiguration av brandväggen](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
