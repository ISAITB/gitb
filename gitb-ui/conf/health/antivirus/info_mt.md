Is-servizz tal-iskennjar kontra l-viruses bħalissa huwa **diżattivat**. Dan mhuwiex ikkunsidrat bħala problema peress li bħalissa
qed taħdem fil-**modalità tal-iżvilupp**. Meta jiġi attivat, is-servizz se jiskennja t-tlugħ kollu ta' fajls bħal:

* **Settijiet ta' testijiet** mill-amministraturi tal-komunità.
* **Proprjetajiet tal-konfigurazzjoni** fil-livelli kollha (dominju, organizzazzjoni, sistema, dikjarazzjoni) li huma tat-tip `binary`.
* **Tlugħ mill-amministraturi** bħal riżorsi tal-komunità u tas-sistema, emblemi, u arkivji tad-dejta.
* **Inputs tas-sessjonijiet tat-test** għall-passi `interact` li huma tlugħ ta' fajls.

Istanza tat-Test Bed li hija esposta għall-utenti finali għandha taħdem fil-**modalità tal-produzzjoni**. Għal istanza tal-produzzjoni
huwa rakkomandat bil-qawwa, għalkemm mhuwiex obbligatorju, li tattiva s-servizz tal-iskennjar kontra l-viruses.

#### Kif jiġi attivat is-servizz?

Is-servizz kontra l-viruses jiġi ġestit permezz ta' varjabbli tal-ambjent. Biex tattiva s-servizz għandek tadatta l-konfigurazzjoni
tal-komponent `gitb-ui` kif ġej (b'assunzjoni li qed jintuża Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Issettja għal true biex tattiva s-servizz.
     - ANTIVIRUS_SERVER_ENABLED = true
     # L-indirizz tal-host li fih is-servizz tal-iskennjar kontra l-viruses jista' jintlaħaq minn gitb-ui.
     - ANTIVIRUS_SERVER_HOST = gitb-antivirus
     # Il-port li fih is-servizz tal-iskennjar kontra l-viruses qed jisma'.
     - ANTIVIRUS_SERVER_PORT = 3310
  ...
```

Aktar informazzjoni hija disponibbli fit-[taqsima relatata mal-antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
