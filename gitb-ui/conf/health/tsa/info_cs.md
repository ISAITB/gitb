Služba důvěryhodných časových razítek je aktuálně **zakázána**. To není problém, protože důvěryhodná časová razítka jsou zcela volitelná.

Po povolení služby budou důvěryhodná časová razítka zahrnuta do všech generovaných PDF sestav, včetně:
* Sestav a certifikátů shody.
* Sestav testovacích případů a kroků testů.

Při provozu v **produkčním režimu** je vhodné zahrnout důvěryhodná časová razítka do vašich (volitelných) podpisů. Časová razítka i digitální podpisy jako celek jsou však zcela volitelné a jejich vynechání nemá žádný vliv na provoz Test Bed.

#### Jak službu povolit?

Služba důvěryhodných časových razítek se spravuje pomocí proměnných prostředí. Chcete-li službu povolit, upravte konfiguraci komponenty `gitb-ui` takto (za předpokladu použití Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nastavte na true pro povolení služby.
     - TSA_SERVER_ENABLED = true
     # Adresa hostitele, na které je služba časových razítek dostupná pro gitb-ui.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Volitelné: maximální doba (v sekundách) čekání na službu časových razítek (výchozí 30).
     - TSA_SERVER_TIMEOUT = 30
     # Volitelné: nastavte na true, pokud služba vyžaduje ověření (HTTP basic autentizace).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Volitelné: identifikátor objektu politiky časových razítek, pokud služba vyžaduje konkrétní politiku.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Pouze `TSA_SERVER_ENABLED` a `TSA_SERVER_URL` jsou vyžadovány. Ostatní nastavení jsou volitelná a potřebná pouze tehdy, pokud je vaše služba časových razítek vyžaduje.

Další informace naleznete v [části o časových razítkách](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
