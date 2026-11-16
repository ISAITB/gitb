Serviciul de marcaj temporal de încredere este **activat** și **funcționează**, dar marcajele temporale pe care le furnizează **nu includ certificatul serviciului**. În același timp, Test Bed este configurată să includă date de validare pe termen lung în semnăturile PDF (variabila de mediu `SIGNATURE_LT_ENABLED` este setată la `true`).

#### Care este impactul?

Datele de validare pe termen lung (certificate și informații de revocare, care produc semnături de nivel **B-LT** al PAdES baseline) sunt colectate și pentru certificatul serviciului care a emis marcajul temporal de încredere. Deoarece serviciul nu își furnizează certificatul, **nu pot fi adăugate date de validare pentru marcajul temporal**. Rapoartele PDF configurate să includă semnături digitale vor fi totuși generate și semnate, cu un marcaj temporal de încredere și cu datele de validare ale certificatului de semnare. Totuși, validatorii care nu pot obține altfel certificatul serviciului de marcaj temporal ar putea să nu poată verifica marcajul temporal. Semnăturile digitale sunt opționale, deci acest lucru nu afectează în niciun fel operațiunile Test Bed.

#### Cum se remediază?

Cererile de marcaj temporal cer întotdeauna serviciului să includă certificatul său, deci aceasta este o alegere a serviciului pe care îl utilizați. Trebuie fie să utilizați un serviciu care include certificatul său în marcajele temporale pe care le emite, fie, dacă datele de validare pe termen lung nu sunt necesare, să setați `SIGNATURE_LT_ENABLED` la `false`. Serviciul este configurat în prezent după cum urmează (toate setările sunt variabile de mediu ale componentei `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s secunde
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Pentru mai multe informații despre configurare, puteți consulta și [secțiunea privind marcajele temporale](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
