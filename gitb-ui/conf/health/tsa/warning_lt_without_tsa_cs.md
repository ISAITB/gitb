Služba důvěryhodných časových razítek je aktuálně **zakázána**, ale Test Bed je nakonfigurován tak, aby do PDF podpisů zahrnoval data pro dlouhodobé ověřování (proměnná prostředí `SIGNATURE_LT_ENABLED` je nastavena na `true`).

#### Jaký je dopad?

Data pro dlouhodobé ověřování (certifikáty a informace o odvolání, výsledkem jsou podpisy na úrovni PAdES **B-LT**) lze přidat pouze k podpisům, které obsahují důvěryhodné časové razítko. Protože není povolena žádná služba časových razítek, nelze nakonfigurovanou úroveň B-LT **dosáhnout**. PDF sestavy nakonfigurované s digitálními podpisy budou i nadále generovány a podepisovány, ale pouze na základní úrovni **B-B** a bez jakýchkoli dat pro ověřování. Digitální podpisy jsou volitelné, takže to nemá žádný vliv na provoz Test Bed.

#### Jak to opravit?

Měli byste buď povolit službu důvěryhodných časových razítek, nebo, pokud data pro dlouhodobé ověřování nejsou potřeba, nastavit `SIGNATURE_LT_ENABLED` na `false`. Služba důvěryhodných časových razítek se spravuje pomocí proměnných prostředí. Pro její povolení upravte konfiguraci komponenty `gitb-ui` takto (za předpokladu použití Docker Compose):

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
