Il-komunikazzjonijiet tal-interfaċja tal-utent mhumiex qed jaħdmu sew. Dan ifisser li l-komponent `gitb-ui` ma jistax
jistabbilixxi konnessjonijiet ta' avvenimenti mibgħuta mis-server (server-sent events) mal-frontend tiegħu (li jaħdem fil-browser tal-utent).

#### X'inhu l-impatt?

Meta konnessjonijiet bħal dawn ma jistgħux jiġu stabbiliti, is-sessjonijiet tat-test mhux se jkunu jistgħu jibdew meta jitwettqu b'mod interattiv permezz tal-
interfaċja tal-utent (it-testijiet se jidhru li waqfu u qatt ma jipproċedu). Innota li għalkemm is-sessjonijiet tat-test ma jistgħux jinbdew
b'mod interattiv, xorta huwa possibbli li jinbdew:

* Permezz tal-interfaċja tal-utent, billi tagħżel li tibda t-testijiet fl-**isfond**.
* Permezz tal-**API REST** (jekk attivata).

#### Kif jissolva dan?

Il-problemi tal-komunikazzjoni normalment huma dovuti jew għal:
* **Varjabbli tal-ambjent** ikkonfigurati ħażin fis-setup tat-Test Bed rigward l-espożizzjoni tal-path pubbliku tiegħu.
* **Reverse proxy** jew **firewall** ikkonfigurat ħażin li jinsab bejn l-utenti li jaċċessaw it-Test Bed u l-komponent `gitb-ui`.

Billi nibdew mill-**varjabbli tal-ambjent**, trid tiżgura li l-komponent `gitb-ui` jiddefinixxi sew:
* Il-varjabbli `TESTBED_HOME_LINK` li tiddefinixxi l-path pubbliku sħiħ li permezz tiegħu l-utenti jaċċessaw it-Test Bed. Bħalissa din hija stabbilita
  fuq `%s`.
* Il-varjabbli `AUTHENTICATION_COOKIE_PATH` li tiddefinixxi l-path li miegħu hija mmappjata l-cookie tas-sessjoni tal-utenti. Bħalissa din hija
  stabbilita fuq `%s`.
* (Fakultattiv) il-varjabbli `WEB_CONTEXT_ROOT` li tiddefinixxi l-għerq tal-kuntest web intern tal-komponent `gitb-ui`. Bħalissa din hija
  stabbilita fuq `%s`.

Rigward dawn il-varjabbli ara li:
1. Il-varjabbli kollha huma stabbiliti fuq il-valuri li tistenna.
2. Il-varjabbli `TESTBED_HOME_LINK` tintemm bl-`AUTHENTICATION_COOKIE_PATH`.
3. Jekk tiddefinixxi `WEB_CONTEXT_ROOT` u [tuża reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   ara li l-proxy jimmappja sew bejn il-path pubbliku u dak intern.
4. M'hemm ebda slashes żejda fl-aħħar ta' dawn il-proprjetajiet li jagħmluhom inkonsistenti.

Jekk int ċert li dawn il-varjabbli huma stabbiliti sew, il-kawża li tifdal tkun **reverse proxy
jew firewall ikkonfigurat ħażin**. L-avvenimenti mibgħuta mis-server huma sempliċement tweġibiet HTTP fit-tul (tat-tip `text/event-stream`), għalhekk trid tiżgura
li:
* Ebda proxy jew firewall fis-seħħ ma jimblokka jew ma jwaqqaf tweġibiet HTTP fit-tul (iċċekkja kwalunkwe skadenza tal-qari jew tal-idle tal-proxy,
  li għandha tkun stabbilita għal mill-inqas ftit minuti).
* Ebda proxy ma jaħżen fil-buffer jew jikkompressa t-tweġibiet tat-Test Bed (ara r-rakkomandazzjonijiet biex jiġi diżattivat il-buffering tal-proxy).
* Il-proxy jgħaddi l-cookie tas-sessjoni tal-utenti lill-komponent `gitb-ui`.

Innota li meta l-utenti jiftħu ħafna tabs tal-browser tat-Test Bed permezz ta' HTTP/1.1 sempliċi, il-browsers jillimitaw l-għadd ta' konnessjonijiet
għal kull sit (tipikament għal 6), li jista' jwassal għal dewmien. L-użu ta' **HTTP/2** fir-reverse proxy tiegħek jevita din il-limitazzjoni.
Skont il-konfigurazzjoni jista' jkun li tkun tista' ssib żbalji rilevanti wkoll fit-tab tal-monitoraġġ tan-netwerk tal-browser tiegħek.

Għal aktar informazzjoni tista' tirreferi għall-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), u speċifikament għat-taqsimiet dwar
[id-determinazzjoni tal-URL tal-aċċess](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[it-tħejjija tal-konfigurazzjoni bażika](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[il-konfigurazzjoni ta' reverse proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy), u 
[il-konfigurazzjoni tal-firewall tiegħek](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
