Patikima laiko žymų paslauga šiuo metu **išjungta**. Tai nėra problema, nes patikimos laiko žymos yra visiškai neprivalomos.

Įjungus paslaugą, patikimos laiko žymos bus įtraukiamos į visas sugeneruotas PDF ataskaitas, įskaitant:
* Atitikties ataskaitas ir sertifikatus.
* Testavimo atvejų ir testo žingsnių ataskaitas.

Veikiant **gamybos režimu**, patikimų laiko žymų įtraukimas į (neprivalomus) parašus būtų gera praktika. Atkreipkite dėmesį, kad laiko žymos ir skaitmeniniai parašai apskritai yra visiškai neprivalomi, o jų praleidimas jokiu būdu nepaveiks Test Bed veikimo.

#### Kaip įjungti paslaugą?

Patikima laiko žymų paslauga valdoma aplinkos kintamaisiais. Norėdami ją įjungti, pakeiskite `gitb-ui` komponento konfigūraciją taip (darant prielaidą, kad naudojamas Docker Compose):

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     # Nustatykite true, kad paslauga būtų įjungta.
     - TSA_SERVER_ENABLED = true
     # Pagrindinio kompiuterio adresas, kuriuo gitb-ui gali pasiekti laiko žymų paslaugą.
     - TSA_SERVER_URL = https://freetsa.org/tsr
     # Neprivaloma: maksimalus laikas (sekundėmis) laukti laiko žymų paslaugos (numatytasis 30).
     - TSA_SERVER_TIMEOUT = 30
     # Neprivaloma: nustatykite true, jei laiko žymų paslauga reikalauja autentifikacijos (HTTP basic autentifikacija).
     - TSA_SERVER_AUTH_ENABLED = true
     - TSA_SERVER_USERNAME = username
     - TSA_SERVER_PASSWORD = password
     # Neprivaloma: prašomos laiko žymos politikos objekto identifikatorius, jei paslauga reikalauja konkrečios.
     - TSA_SERVER_POLICY_OID = 1.2.3.4
  ...
```

Tik `TSA_SERVER_ENABLED` ir `TSA_SERVER_URL` yra privalomi. Likę nustatymai neprivalomi ir reikalingi tik tuo atveju, jei jūsų laiko žymų paslauga jų reikalauja.

Daugiau informacijos rasite [laiko žymoms skirtame skyriuje](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [gamybinio diegimo vadove](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
