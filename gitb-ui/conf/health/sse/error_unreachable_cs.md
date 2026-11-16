Komunikace uživatelského rozhraní nefunguje správně. To znamená, že komponenta `gitb-ui` není schopna
navázat spojení server-sent events se svým frontendem (běžícím v prohlížeči uživatele).

#### Jaký je dopad?

Pokud nelze taková spojení navázat, testovací relace se nebudou moci spustit při interaktivním provádění v
uživatelském rozhraní (testy se budou jevit jako zaseknuté a nikdy nepokročí). Upozorňujeme, že i když testovací relace
nelze spustit interaktivně, stále je možné je spustit:

* Prostřednictvím uživatelského rozhraní, výběrem spuštění testů na **pozadí**.
* Prostřednictvím **REST API** (je-li povoleno).

#### Jak to opravit?

Problémy s komunikací jsou obvykle způsobeny buď:
* Chybně nastavenými **proměnnými prostředí** v konfiguraci Test Bed týkajícími se jeho veřejné cesty.
* Chybně nakonfigurovaným **reverzním proxy serverem** nebo **firewallem** mezi uživateli, kteří přistupují k Test Bed, a komponentou `gitb-ui`.

Začněte u **proměnných prostředí** a ujistěte se, že komponenta `gitb-ui` správně definuje:
* Proměnnou `TESTBED_HOME_LINK`, která definuje úplnou veřejnou cestu, na které uživatelé přistupují k Test Bed. Aktuálně je nastavena
  na `%s`.
* Proměnnou `AUTHENTICATION_COOKIE_PATH`, která definuje cestu, na kterou je mapován cookie relace uživatelů. Aktuálně je nastavena
  na `%s`.
* (Volitelná) proměnnou `WEB_CONTEXT_ROOT`, která definuje interní kořenový kontext webu komponenty `gitb-ui`. Aktuálně je
  nastavena na `%s`.

U těchto proměnných ověřte, že:
1. Všechny proměnné jsou nastaveny na hodnoty, které očekáváte.
2. Proměnná `TESTBED_HOME_LINK` končí hodnotou `AUTHENTICATION_COOKIE_PATH`.
3. Pokud definujete `WEB_CONTEXT_ROOT` a [používáte reverzní proxy server](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   ověřte, že proxy správně mapuje mezi veřejnou a interní cestou.
4. Žádná z těchto vlastností nemá nadbytečná koncová lomítka, která by je činila nekonzistentními.

Pokud jste si jisti, že jsou tyto proměnné správně nastaveny, zbývající příčinou je **chybně nakonfigurovaný reverzní
proxy server nebo firewall**. Server-sent events jsou obyčejné dlouhodobé odpovědi HTTP (typu `text/event-stream`), proto
musíte zajistit, aby:
* Žádný proxy server ani firewall nebrání nebo neukončuje dlouhodobé odpovědi HTTP (zkontrolujte časové limity čtení
  a nečinnosti proxy, které by měly být nastaveny alespoň na několik minut).
* Žádný proxy server neukládá odpovědi Test Bed do vyrovnávací paměti ani je nekomprimuje (viz doporučení pro vypnutí
  ukládání proxy do vyrovnávací paměti).
* Proxy server předává cookie relace uživatelů komponentě `gitb-ui`.

Upozorňujeme, že když uživatelé otevřou mnoho záložek Test Bed přes prostý protokol HTTP/1.1, prohlížeče omezují počet
spojení na jeden web (obvykle na 6), což může vést ke zpožděním. Použití **HTTP/2** na reverzním proxy serveru
tomuto omezení předejde. V závislosti na konfiguraci můžete relevantní chyby najít také na kartě sledování sítě ve vašem prohlížeči.

Další informace najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), zejména v částech o
[určení přístupové URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[přípravě základní konfigurace](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[konfiguraci reverzního proxy serveru](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) a
[konfiguraci firewallu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
