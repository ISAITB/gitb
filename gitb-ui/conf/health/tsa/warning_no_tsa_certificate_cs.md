Služba důvěryhodných časových razítek je **povolena** a **funguje**, ale časová razítka, která poskytuje, **neobsahují certifikát služby**. Zároveň je Test Bed nakonfigurován tak, aby do PDF podpisů zahrnoval data pro dlouhodobé ověřování (proměnná prostředí `SIGNATURE_LT_ENABLED` je nastavena na `true`).

#### Jaký je dopad?

Data pro dlouhodobé ověřování (certifikáty a informace o odvolání, výsledkem jsou podpisy na úrovni PAdES **B-LT**) se shromažďují také pro certifikát služby, která vydala důvěryhodné časové razítko. Protože služba svůj certifikát neposkytuje, **pro časové razítko nelze přidat žádná data pro ověřování**. PDF sestavy nakonfigurované s digitálními podpisy budou i nadále generovány a podepisovány, s důvěryhodným časovým razítkem a s daty pro ověřování podpisového certifikátu. Validátory, které jinak nedokážou získat certifikát služby časových razítek, však nemusí být schopny časové razítko ověřit. Digitální podpisy jsou volitelné, takže to nemá žádný vliv na provoz Test Bed.

#### Jak to opravit?

Žádosti o časová razítka vždy žádají službu, aby zahrnula svůj certifikát, takže je to volba služby, kterou používáte. Měli byste buď použít službu, která do vydávaných časových razítek zahrnuje svůj certifikát, nebo, pokud data pro dlouhodobé ověřování nejsou potřeba, nastavit `SIGNATURE_LT_ENABLED` na `false`. Služba je aktuálně nakonfigurována takto (všechna nastavení jsou proměnné prostředí komponenty `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekund
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Další informace o nastavení naleznete v [části o časových razítkách](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
