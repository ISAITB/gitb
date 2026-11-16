Il-komunikazzjonijiet tal-magna tat-test **mhumiex qed jaħdmu sew**. Dan ifisser li l-komponenti `gitb-ui` u `gitb-srv` ma jistgħux
jikkomunikaw ma' xulxin. It-testijiet imwettqa u l-iżbalji rrappurtati huma elenkati hawn taħt.

**Test 1:** Aċċess minn `gitb-ui` għal `gitb-srv` - **%s**
```
%s
```

**Test 2:** Aċċess minn `gitb-srv` għal `gitb-ui` (aġġornamenti tal-istatus tas-sessjoni) - **%s**
```
%s
```

**Test 3:** Aċċess minn `gitb-srv` għal `gitb-ui` (tfittxija tar-riżorsi) - **%s**
```
%s
```

#### X'inhu l-impatt?

Jekk il-komunikazzjoni bejn `gitb-ui` u `gitb-srv` mhijiex qed taħdem, dan ifisser li:
* L-utenti mhux se jkunu jistgħu **jibdew sessjonijiet tat-test**.
* L-amministraturi mhux se jkunu jistgħu **jaraw id-definizzjonijiet tal-każijiet tat-test**.

#### Kif jissolva dan?

Biex issolvi din il-problema segwi l-passi li ġejjin f'sekwenza:
1. Ara li `gitb-srv` qed jaħdem.
2. F'każ li stabbilixxejt [għerq tal-kuntest personalizzat](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   għal `gitb-ui` permezz tal-varjabbli `WEB_CONTEXT_ROOT`, ara li `REPOSITORY_ROOT_URL` ta' `gitb-srv` hija
   stabbilita skont dan. Bħalissa dawn huma stabbiliti rispettivament bħala `%s` u `%s`.
3. Ara li l-varjabbli `HMAC_KEY` ta' `gitb-ui` u `gitb-srv` jaqblu. Bħalissa dawn %s.
4. Iċċekkja s-setup tan-netwerking intern tiegħek biex tiżgura li xejn ma jimblokka l-aċċess bejn `gitb-ui` u `gitb-srv`.

Għal aktar informazzjoni tista' tirreferi għall-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).