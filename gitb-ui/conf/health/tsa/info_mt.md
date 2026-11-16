Is-servizz tat-timestamp fdat bħalissa huwa **diżattivat**. Din mhijiex problema peress li t-timestamps fdati huma għal kollox
fakultattivi.

L-attivazzjoni tas-servizz se tinkludi timestamps fdati fir-rapporti PDF kollha ġġenerati, inklużi:
* Ir-rapporti u ċ-ċertifikati tal-konformità.
* Ir-rapporti tal-każijiet tat-test u tal-passi tat-test.

Meta taħdmu fil-**modalità tal-produzzjoni**, l-inklużjoni ta' timestamps fdati bħala parti mill-firem tagħkom (fakultattivi) tkun prattika tajba.
Innotaw li t-timestamps, u l-firem diġitali b'mod ġenerali, huma għal kollox fakultattivi u li tħallihom barra ma jaffettwa bl-ebda mod
l-operazzjonijiet tat-Test Bed.

#### Kif jiġi attivat is-servizz?

Is-servizz tat-timestamp fdat jiġi ġestit permezz ta' varjabbli tal-ambjent. Biex tattivaw is-servizz għandkom tadattaw il-
konfigurazzjoni tal-komponent `gitb-ui` kif ġej (b'assunzjoni li qed jintuża Docker Compose):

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
