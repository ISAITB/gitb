Komunikace uživatelského rozhraní je **zpožděna**. To znamená, že komponenta `gitb-ui` může otevřít spojení server-sent
events se svým frontendem (běžícím v prohlížeči uživatele), ale odesílané události nejsou doručovány okamžitě.

#### Jaký je dopad?

Aktualizace z běžících testovacích relací (například průběh kroků testu nebo požadavky na vstup uživatele) se do
uživatelského rozhraní dostanou pozdě nebo v dávkách. Při interaktivním provádění testů v uživatelském rozhraní se může
zdát, že se testy zasekly nebo postupují s dlouhými prodlevami. Upozorňujeme, že testy lze spouštět i bez spoléhání
na tuto komunikaci:
* Prostřednictvím uživatelského rozhraní, výběrem spuštění testů na **pozadí**.
* Prostřednictvím **REST API** (je-li povoleno).

#### Jak to opravit?

Obvykle je to způsobeno **reverzním proxy serverem** (nebo jinou síťovou komponentou) mezi uživateli a komponentou
`gitb-ui`, která odpovědi ukládá do vyrovnávací paměti. Je nutné vypnout ukládání odpovědí do vyrovnávací paměti pro
cesty Test Bed, například:
* Pro **nginx** nastavte `proxy_buffering off;` (Test Bed také odesílá hlavičku odpovědi `X-Accel-Buffering: no`, která
  ukládání do vyrovnávací paměti pro nginx ve výchozím stavu vypne, pokud proxy server není nakonfigurován tak, aby ji
  ignoroval pomocí `proxy_ignore_headers`).
* Pro **Apache HTTP Server** použijte `flushpackets=on` v definici `ProxyPass`.
* Pro **HAProxy** nepoužívejte `option http-buffer-request` a zajistěte, aby se na odpovědi `text/event-stream`
  neuplatňovala žádná komprese.
* Pro **ingress controllery Kubernetes** použijte ekvivalentní anotace pro vypnutí ukládání proxy do vyrovnávací paměti.

Také zajistěte, aby komprese (např. gzip) použitá proxy serverem nebyla zapnuta pro odpovědi `text/event-stream`.

Další informace najdete v [průvodci instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), zejména v části o
[konfiguraci reverzního proxy serveru](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
