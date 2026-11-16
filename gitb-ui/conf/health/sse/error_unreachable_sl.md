Komunikacija uporabniškega vmesnika ne deluje pravilno. To pomeni, da komponenta `gitb-ui` ne more
vzpostaviti povezav strežniško poslanih dogodkov (server-sent events) s svojim čelnim delom (ki se izvaja v uporabnikovem brskalniku).

#### Kakšen je vpliv?

Če takih povezav ni mogoče vzpostaviti, testne seje, ki se izvajajo interaktivno prek uporabniškega vmesnika, ne bodo mogle začeti
(zdelo se bo, da se testi ustavijo in ne napredujejo). Čeprav testnih sej ni mogoče zagnati
interaktivno, je to še vedno mogoče:

* Prek uporabniškega vmesnika z izbiro zagona testov **v ozadju**.
* Prek vmesnika **REST API** (če je omogočen).

#### Kako to odpraviti?

Težave s komunikacijo so običajno posledica enega od naslednjega:
* Napačno konfiguriranih **spremenljivk okolja** v nastavitvi orodja Test Bed glede njegove javne izpostavljenosti poti.
* Napačno konfiguriranega **povratnega posrednika** ali **požarnega zidu** med uporabniki, ki dostopajo do orodja Test Bed, in komponento `gitb-ui`.

Najprej preverite **spremenljivke okolja** in zagotovite, da komponenta `gitb-ui` pravilno določa:
* Spremenljivko `TESTBED_HOME_LINK`, ki določa celotno javno pot, na kateri uporabniki dostopajo do orodja Test Bed. Trenutno je nastavljena 
  na `%s`.
* Spremenljivko `AUTHENTICATION_COOKIE_PATH`, ki določa pot, na katero je preslikan uporabnikov piškotek seje. Trenutno je 
  nastavljena na `%s`.
* (Neobvezno) spremenljivko `WEB_CONTEXT_ROOT`, ki določa notranji spletni koren konteksta komponente `gitb-ui`. Trenutno je
  nastavljena na `%s`.

Glede teh spremenljivk zagotovite, da:
1. So vse spremenljivke nastavljene na pričakovane vrednosti.
2. Se spremenljivka `TESTBED_HOME_LINK` konča z `AUTHENTICATION_COOKIE_PATH`.
3. Če določite `WEB_CONTEXT_ROOT` in [uporabljate povratni posrednik](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   posrednik pravilno preslikava med javno in notranjo potjo.
4. V nobeni od teh lastnosti ni odvečnih končnih poševnic, ki bi povzročile neskladnost.

Če ste prepričani, da so te spremenljivke pravilno nastavljene, je preostali vzrok **napačno konfiguriran povratni posrednik
ali požarni zid**. Strežniško poslani dogodki so navadni dolgotrajni odgovori HTTP (vrste `text/event-stream`), zato zagotovite, da:
* noben posrednik ali požarni zid ne blokira ali prekinja dolgotrajnih odgovorov HTTP (preverite časovne omejitve branja ali mirovanja posrednika,
  ki naj bodo nastavljene na vsaj nekaj minut);
* noben posrednik ne medpomni ali stiska odgovorov orodja Test Bed (glejte priporočila za onemogočitev medpomnjenja posrednika);
* posrednik uporabnikov piškotek seje posreduje komponenti `gitb-ui`.

Upoštevajte, da brskalniki, ko uporabniki odprejo veliko zavihkov orodja Test Bed prek navadnega HTTP/1.1, omejijo število povezav
na spletno mesto (običajno na 6), kar lahko povzroči zamude. Uporaba **HTTP/2** pri povratnem posredniku to omejitev odpravi.
Glede na konfiguracijo lahko ustrezne napake najdete tudi na zavihku za spremljanje omrežja v brskalniku.

Več informacij najdete v [priročniku za produkcijsko namestitev](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), zlasti v razdelkih o
[določitvi dostopnega naslova](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[pripravi osnovne konfiguracije](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[konfiguraciji povratnega posrednika](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) in 
[konfiguraciji požarnega zidu](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
