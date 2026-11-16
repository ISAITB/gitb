Komunikacija korisničkog sučelja ne radi ispravno. To znači da komponenta `gitb-ui` ne može
uspostaviti veze događaja koje šalje poslužitelj (server-sent events) sa svojim frontendom (koji radi u korisnikovu pregledniku).

#### Kakav je utjecaj?

Kada se takve veze ne mogu uspostaviti, testne sesije neće se moći pokrenuti kada se izvršavaju interaktivno putem
korisničkog sučelja (testovi će izgledati kao da zastoje i nikada ne napreduju). Napominjemo da, iako se testne sesije ne mogu pokrenuti
interaktivno, to je i dalje moguće:

* Putem korisničkog sučelja, odabirom pokretanja testova u **pozadini**.
* Putem **REST API-ja** (ako je omogućen).

#### Kako to riješiti?

Problemi s komunikacijom obično su posljedica jednog od sljedećeg:
* Pogrešno konfiguriranih **varijabli okruženja** u postavkama sustava Test Bed u vezi s njegovim javnim putem.
* Pogrešno konfiguriranog **obrnutog proxyja** ili **vatrozida** između korisnika koji pristupaju sustavu Test Bed i komponente `gitb-ui`.

Počevši od **varijabli okruženja**, provjerite da komponenta `gitb-ui` ispravno definira:
* Varijablu `TESTBED_HOME_LINK` koja definira puni javni put na kojem korisnici pristupaju sustavu Test Bed. Trenutačno je postavljena 
  na `%s`.
* Varijablu `AUTHENTICATION_COOKIE_PATH` koja definira put na koji je preslikan korisnikov kolačić sesije. Trenutačno je 
  postavljena na `%s`.
* (Neobavezno) varijablu `WEB_CONTEXT_ROOT` koja definira interni korijen web-konteksta komponente `gitb-ui`. Trenutačno je
  postavljena na `%s`.

U vezi s tim varijablama provjerite da:
1. Sve varijable imaju vrijednosti koje očekujete.
2. Varijabla `TESTBED_HOME_LINK` završava s `AUTHENTICATION_COOKIE_PATH`.
3. Ako definirate `WEB_CONTEXT_ROOT` i [koristite obrnuti proxy](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   proxy ispravno preslikava javni put u interni.
4. Nema suvišnih kosih crta na kraju u nijednom od ovih svojstava zbog kojih bi bila nedosljedna.

Ako ste sigurni da su ove varijable ispravno postavljene, preostali uzrok je **pogrešno konfiguriran obrnuti proxy
ili vatrozid**. Događaji koje šalje poslužitelj obični su dugotrajni HTTP odgovori (tipa `text/event-stream`), stoga treba osigurati
da:
* Nijedan proxy ili vatrozid ne blokira niti prekida dugotrajne HTTP odgovore (provjerite vremenska ograničenja čitanja ili mirovanja proxyja,
  koja trebaju biti postavljena na barem nekoliko minuta).
* Nijedan proxy ne sprema u međuspremnik niti komprimira odgovore sustava Test Bed (pogledajte preporuke za onemogućavanje međuspremanja proxyja).
* Proxy prosljeđuje korisnikov kolačić sesije komponenti `gitb-ui`.

Napominjemo da, kada korisnici otvore mnogo kartica preglednika sa sustavom Test Bed preko običnog HTTP/1.1, preglednici ograničavaju broj veza
po web-mjestu (obično na 6), što može uzrokovati kašnjenja. Korištenje **HTTP/2** na obrnutom proxyju izbjegava to ograničenje.
Ovisno o konfiguraciji, relevantne pogreške možete pronaći i na kartici za nadzor mreže u svom pregledniku.

Više informacija potražite u [vodiču za produkcijsku instalaciju](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), a posebno u odjeljcima o
[određivanju pristupnog URL-a](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url), 
[pripremi osnovne konfiguracije](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration), 
[konfiguriranju obrnutog proxyja](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) i 
[konfiguriranju vatrozida](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
