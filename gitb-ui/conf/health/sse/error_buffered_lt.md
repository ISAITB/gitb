Naudotojo sąsajos ryšys **vėluoja**. Tai reiškia, kad `gitb-ui` komponentas gali atidaryti
serverio siunčiamų įvykių (server-sent events) ryšį su savo sąsaja (veikiančia naudotojo naršyklėje), tačiau siunčiami įvykiai
pristatomi ne iš karto.

#### Kokia įtaka?

Vykdomų testavimo sesijų naujiniai (pvz., testo žingsnio eiga ar naudotojo įvesties užklausos) naudotojo sąsają pasieks
vėluodami arba pliūpsniais. Kai testai vykdomi interaktyviai per naudotojo sąsają, gali atrodyti, kad jie užstrigo arba 
vyksta labai lėtai. Atkreipkite dėmesį, kad testus vis tiek galima vykdyti nesiremiant šiuo ryšiu:
* Per naudotojo sąsają pasirinkus paleisti testus **fone**.
* Per **REST API** (jei įjungtas).

#### Kaip tai ištaisyti?

Dažniausiai tai lemia **atvirkštinis tarpinis serveris** (arba kitas tinklo komponentas), esantis tarp naudotojų ir `gitb-ui`
komponento, kuris buferizuoja atsakus. Turite išjungti atsakų buferizavimą Test Bed keliams, pavyzdžiui:
* **nginx** atveju nustatykite `proxy_buffering off;` (Test Bed taip pat siunčia atsako antraštę `X-Accel-Buffering: no`, kuri
  pagal numatytuosius nustatymus išjungia nginx buferizavimą, nebent tarpinis serveris sukonfigūruotas ją ignoruoti per `proxy_ignore_headers`).
* **Apache HTTP Server** atveju `ProxyPass` apibrėžtyje naudokite `flushpackets=on`.
* **HAProxy** atveju nenaudokite `option http-buffer-request` ir užtikrinkite, kad `text/event-stream` atsakams netaikomas
  suspaudimas.
* **Kubernetes ingress valdiklių** atveju taikykite lygiavertes anotacijas tarpinio serverio buferizavimui išjungti.

Taip pat užtikrinkite, kad tarpinio serverio taikomas suspaudimas (pvz., gzip) neįjungtas `text/event-stream` atsakams.

Daugiau informacijos rasite [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), ypač skyriuje apie
[atvirkštinio tarpinio serverio konfigūravimą](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).