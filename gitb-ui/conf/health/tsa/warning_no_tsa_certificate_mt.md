Is-servizz tat-timestamp fdat huwa **attivat** u **qed jaħdem**, iżda t-timestamps li jipprovdi **ma jinkludux iċ-ċertifikat tas-servizz**. Fl-istess ħin, it-Test Bed hija kkonfigurata biex tinkludi data ta' validazzjoni fuq perjodu twil fil-firem PDF (il-varjabbli tal-ambjent `SIGNATURE_LT_ENABLED` hija stabbilita fuq `true`).

#### X'inhu l-impatt?

Data ta' validazzjoni fuq perjodu twil (ċertifikati u informazzjoni dwar ir-revoka, li jirriżultaw f'firem tal-livell **B-LT** tal-PAdES baseline) tinġabar ukoll għaċ-ċertifikat tas-servizz li ħareġ it-timestamp fdat. Peress li s-servizz ma jipprovdix iċ-ċertifikat tiegħu, **ma tistax tiżdied data ta' validazzjoni għat-timestamp**. Ir-rapporti PDF ikkonfigurati biex jinkludu firem diġitali xorta se jinħolqu u jiġu ffirmati, bi timestamp fdat u bid-data ta' validazzjoni taċ-ċertifikat tal-iffirmar. Madankollu, il-validaturi li ma jkunux jistgħu jiksbu b'mod ieħor iċ-ċertifikat tas-servizz tat-timestamp jistgħu ma jkunux jistgħu jivverifikaw it-timestamp. Il-firem diġitali huma fakultattivi, għalhekk dan ma jaffettwa bl-ebda mod l-operazzjonijiet tat-Test Bed.

#### Kif jissolva dan?

It-talbiet tat-timestamp dejjem jitolbu lis-servizz biex jinkludi ċ-ċertifikat tiegħu, għalhekk din hija għażla tas-servizz li qed tuża. Għandkom jew tużaw servizz li jinkludi ċ-ċertifikat tiegħu fit-timestamps li joħroġ, jew, jekk data ta' validazzjoni fuq perjodu twil mhix meħtieġa, tistabbilixxu `SIGNATURE_LT_ENABLED` għal `false`. Is-servizz huwa kkonfigurat bħalissa kif ġej (is-settings kollha huma varjabbli tal-ambjent tal-komponent `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekondi
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Għal aktar informazzjoni dwar is-setup tistgħu tirreferu wkoll għat-[taqsima relatata mat-timestamps](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
