Is-servizz tat-timestamp fdat bħalissa huwa **diżattivat**, iżda t-Test Bed hija kkonfigurata biex tinkludi data ta' validazzjoni fuq perjodu twil fil-firem PDF (il-varjabbli tal-ambjent `SIGNATURE_LT_ENABLED` hija stabbilita fuq `true`).

#### X'inhu l-impatt?

Data ta' validazzjoni fuq perjodu twil (ċertifikati u informazzjoni dwar ir-revoka, li jirriżultaw f'firem tal-livell **B-LT** tal-PAdES baseline) tista' tiġi miżjuda biss ma' firem li jinkludu timestamp fdat. Peress li ma hemm ebda servizz tat-timestamp attivat, il-livell B-LT ikkonfigurat **ma jintlaħaqx**. Ir-rapporti PDF ikkonfigurati biex jinkludu firem diġitali xorta se jinħolqu u jiġu ffirmati, iżda biss bil-livell bażiku **B-B** u mingħajr data ta' validazzjoni. Il-firem diġitali huma fakultattivi, għalhekk dan ma jaffettwa bl-ebda mod l-operazzjonijiet tat-Test Bed.

#### Kif jissolva dan?

Għandkom jew tattivaw is-servizz tat-timestamp fdat jew, jekk data ta' validazzjoni fuq perjodu twil mhix meħtieġa, tistabbilixxu `SIGNATURE_LT_ENABLED` għal `false`. Is-servizz tat-timestamp fdat jiġi ġestit permezz ta' varjabbli tal-ambjent. Biex tattivaw, adattaw il-konfigurazzjoni tal-komponent `gitb-ui` kif ġej (b'assunzjoni li qed jintuża Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Issettjaw għal true biex tattivaw is-servizz.
     - TSA_SERVER_ENABLED = true
     # L-indirizz tal-host li fih is-servizz tat-timestamp jista' jintlaħaq minn gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Fakultattiv: il-ħin massimu (f'sekondi) ta' stennija għas-servizz tat-timestamp (default 30).
     - TSA_SERVER_TIMEOUT = 30
     # Fakultattiv: issettjaw għal true jekk is-servizz tat-timestamp jeħtieġ awtentikazzjoni (HTTP basic authentication).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Fakultattiv: l-identifikatur tal-oġġett tal-politika tat-timestamp mitluba, jekk is-servizz jeħtieġ waħda speċifika.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Biss `TSA_SERVER_ENABLED` u `TSA_SERVER_URL` huma meħtieġa. L-oħrajn huma fakultattivi u meħtieġa biss jekk is-servizz tat-timestamp tagħkom jeħtieġhom.

Aktar informazzjoni hija disponibbli fit-[taqsima relatata mat-timestamps](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
