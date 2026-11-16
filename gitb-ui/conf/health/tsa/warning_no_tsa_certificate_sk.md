Dôveryhodná služba časových pečiatok je **povolená** a **funguje**, ale pečiatky, ktoré poskytuje, **neobsahujú certifikát služby**. Zároveň je Test Bed nakonfigurovaný tak, aby do podpisov PDF zahrnul údaje na dlhodobú validáciu (premenná prostredia `SIGNATURE_LT_ENABLED` je nastavená na `true`).

#### Aký je dopad?

Údaje na dlhodobú validáciu (certifikáty a informácie o zrušení, výsledkom sú podpisy na úrovni PAdES **B-LT**) sa zbierajú aj pre certifikát služby, ktorá vydala dôveryhodnú časovú pečiatku. Keďže služba svoj certifikát neposkytuje, **pre časovú pečiatku nie je možné pridať žiadne údaje na validáciu**. Správy vo formáte PDF nakonfigurované s digitálnymi podpismi budú stále vygenerované a podpísané, s dôveryhodnou časovou pečiatkou a s údajmi na validáciu podpisového certifikátu. Validátory, ktoré inak nedokážu získať certifikát služby časových pečiatok, však nemusia byť schopné pečiatku overiť. Digitálne podpisy sú voliteľné, takže to nijako neovplyvní prevádzku služby Test Bed.

#### Ako to opraviť?

Žiadosti o časové pečiatky vždy žiadajú službu, aby zahrnula svoj certifikát, takže ide o voľbu služby, ktorú používate. Buď použite službu, ktorá vo vydávaných časových pečiatkach zahrnie svoj certifikát, alebo ak údaje na dlhodobú validáciu nie sú potrebné, nastavte `SIGNATURE_LT_ENABLED` na `false`. Služba je aktuálne nakonfigurovaná takto (všetky nastavenia sú premenné prostredia komponentu `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekúnd
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Ďalšie informácie o nastavení nájdete v [sekcii o časových pečiatkach](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
v [príručke produkčnej inštalácie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
