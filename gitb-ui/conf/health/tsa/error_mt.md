Is-servizz tat-timestamp fdat huwa attivat iżda mhuwiex qed jaħdem sew. Iċ-ċekk tas-servizz irrapporta l-iżball li ġej:
```
%1$s
```

#### X'inhu l-impatt?

Servizz tat-timestamp fdat attivat iżda li ma jiffunzjonax ifisser li r-rapporti PDF ikkonfigurati biex jinkludu firem diġitali se jinħolqu **mingħajr timestamp fdat** fil-firem tagħhom. Dan ifisser ukoll li d-data ta' validazzjoni fuq perjodu twil (jekk `SIGNATURE_LT_ENABLED` hija stabbilita) ma tistax tiżdied ma' dawn il-firem. Dan jaffettwa:

* Ir-rapporti u ċ-ċertifikati tal-konformità.
* Ir-rapporti tal-każijiet tat-test u tal-passi tat-test.

Sakemm tippersisti din il-problema ma jkun hemm ebda impatt fuq it-twettiq tat-testijiet, fuq azzjonijiet amministrattivi oħra jew fuq il-ġenerazzjoni tar-rapporti PDF. Kull talba tat-timestamp li tfalli tiġi rreġistrata bħala twissija mill-komponent `gitb-ui`.

#### Kif jissolva dan?

Is-servizz tat-timestamp fdat huwa attivat minħabba li l-varjabbli tal-ambjent `TSA_SERVER_ENABLED` hija stabbilita fuq `true`.
Soluzzjoni rapida hija li tistabbilixxu din fuq `false` biex tiddiżattiva temporanjament it-talbiet tat-timestamp (ir-rapporti se jiġu ffirmati wkoll mingħajr timestamp).

Biex dan jissolva b'mod sħiħ, madankollu, għandkom tinvestigaw għaliex is-servizz ikkonfigurat mhuwiex aċċessibbli mill-komponent `gitb-ui` jew ma jaċċettax it-talbiet tiegħu. Is-servizz huwa kkonfigurat bħalissa kif ġej (is-settings kollha huma varjabbli tal-ambjent tal-komponent `gitb-ui`):

* `TSA_SERVER_URL`: `%2$s`. Iċċekkjaw li dan l-indirizz huwa korrett u aċċessibbli minn `gitb-ui` (filwaqt li titqies kwalunkwe proxy kkonfigurat).
* `TSA_SERVER_TIMEOUT`: %3$s sekondi. Dan huwa l-ħin massimu ta' stennija għas-servizz (biex jikkonnettja u biex iwieġeb). Żidu dan jekk is-servizz iwieġeb bil-mod.
* `TSA_SERVER_AUTH_ENABLED`: %4$s. Jekk is-servizz jeħtieġ awtentikazzjoni, stabbilixxu dan għal `true` u ipprovdu l-kredenzjali (HTTP basic authentication) permezz ta' `TSA_SERVER_USERNAME` u `TSA_SERVER_PASSWORD`.
* `TSA_SERVER_POLICY_OID`: %5$s. Jekk is-servizz jeħtieġ politika speċifika tat-timestamp, indikaw hawn l-identifikatur tal-oġġett tagħha (eż. `1.2.3.4`). Inkella ħalluha vojta.

Għal aktar informazzjoni dwar is-setup tistgħu tirreferu wkoll għat-[taqsima relatata mat-timestamps](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
