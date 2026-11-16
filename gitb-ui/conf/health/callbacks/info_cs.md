Koncové body zpětných volání testovacího enginu jsou **adresy localhost**. To znamená, že testovací komponenty a systémy
pod testem, které volají testovací engine `gitb-srv`, to mohou dělat pouze tehdy, pokud se nacházejí na stejném hostiteli,
což obvykle vede k chybám, pokud se takové volání očekává. Pokud se žádná přímá volání testovacího enginu neočekávají,
nezpůsobí to žádné problémy.

Zpětná volání do testovacího enginu se používají ve dvou případech:
* Když testovací případy **přijímají zprávy** od systémů pod testem.
* Když jsou použity [vlastní rozšiřující služby](https://www.itb.ec.europa.eu/docs/services/latest/) a poskytují vstup do
  **protokolů testovacích relací**.

Koncové body testovacího enginu, které tyto volání obsluhují, naslouchají pod kořenovou URL `CALLBACK_ROOT_URL`, definovanou
jako proměnná komponenty `gitb-srv` (za předpokladu použití Docker Compose):
```
...
services:
  ...
  gitb-srv:
    ...
    environment:
     # Kořenová URL všech koncových bodů zpětných volání testovacího enginu.
     - CALLBACK_ROOT_URL = https://www.my.org/itbsrv
  ...
```

Aktuálně nakonfigurovaná hodnota `CALLBACK_ROOT_URL` je `%s`.

Pokud očekáváte volání testovacího enginu popsaná výše, ověřte, že je tato URL správně nakonfigurována. Upozorňujeme,
že to, zda má být testovací engine veřejně nebo pouze lokálně přístupný, závisí na vašich testovacích případech a na tom,
jak k testovacímu enginu přistupují podpůrné testovací služby. Další informace najdete v [části o přístupové URL](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url)
[průvodce instalací pro produkční prostředí](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
