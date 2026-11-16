Is-servizz tal-iskennjar kontra l-viruses huwa attivat iżda mhuwiex qed jaħdem sew. Iċ-ċekk tas-servizz irrapporta l-iżball li ġej:
```
%s
```

#### X'inhu l-impatt?

Servizz kontra l-viruses attivat iżda li ma jiffunzjonax se jikkawża li kwalunkwe tlugħ ta' fajls mill-utenti **jfalli**. Tlugħ bħal dan jinkludi:
* **Settijiet ta' testijiet** mill-amministraturi tal-komunità.
* **Proprjetajiet tal-konfigurazzjoni** fil-livelli kollha (dominju, organizzazzjoni, sistema, dikjarazzjoni) li huma tat-tip `binary`.
* **Tlugħ mill-amministraturi** bħal riżorsi tal-komunità u tas-sistema, emblemi, u arkivji tad-dejta.
* **Inputs tas-sessjonijiet tat-test** għall-passi `interact` li huma tlugħ ta' fajls.

L-azzjonijiet li ma jinvolvux tlugħ ta' fajls se jkomplu jaħdmu. Innota wkoll li l-eżekuzzjoni tas-sessjonijiet tat-test li
ma jitolbux tlugħ mill-utent se taħdem ukoll.

#### Kif jissolva dan?

Is-servizz kontra l-viruses huwa attivat minħabba li l-varjabbli tal-ambjent `ANTIVIRUS_SERVER_ENABLED` hija stabbilita fuq `true`.
Soluzzjoni rapida hija li tistabbilixxi din fuq `false` biex tiddiżattiva temporanjament l-iskennjar kontra l-viruses.

Biex dan jissolva b'mod sħiħ, madankollu, għandek tinvestiga għaliex is-servizz ikkonfigurat mhuwiex online jew mhuwiex aċċessibbli
mill-komponent `gitb-ui`. Il-konfigurazzjoni attwali (definita permezz ta' varjabbli tal-ambjent) hija din li ġejja:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Ara li s-servizz kontra l-viruses tiegħek qed jaħdem u huwa aċċessibbli għal `gitb-ui` abbażi tal-varjabbli tal-ambjent
provduti. Tista' tirreferi wkoll għat-[taqsima relatata mal-antivirus](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
