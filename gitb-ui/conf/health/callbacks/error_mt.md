Is-sejħiet lura tal-magna tat-test **mhumiex qed jaħdmu sew**. Iċ-ċekk tal-magna tat-test `gitb-srv` irrapporta l-iżball li ġej:
```
%s
```

#### X'inhu l-impatt?

Waqt li l-komponent `gitb-srv` ma jkunx qed jaħdem:
* L-utenti mhux se jkunu jistgħu **jibdew sessjonijiet tat-test**.
* L-amministraturi mhux se jkunu jistgħu **jaraw id-definizzjonijiet tal-każijiet tat-test**.

#### Kif jissolva dan?

Biex issolvi din il-problema segwi l-passi li ġejjin f'sekwenza:
1. Ara li `gitb-srv` qed jaħdem.
2. Iċċekkja s-setup tan-netwerking intern tiegħek biex tiżgura li xejn ma jimblokka l-aċċess bejn `gitb-ui` u `gitb-srv`.

Għal aktar informazzjoni tista' tirreferi għall-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).