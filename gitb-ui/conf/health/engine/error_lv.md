Saziņa ar testa dzinēju **nedarbojas pareizi**. Tas nozīmē, ka komponenti `gitb-ui` un `gitb-srv` nespēj
sazināties savā starpā. Veiktie testi un ziņotās kļūdas ir uzskaitītas tālāk.

**1. tests:** Piekļuve no `gitb-ui` uz `gitb-srv` — **%s**
```
%s
```

**2. tests:** Piekļuve no `gitb-srv` uz `gitb-ui` (sesijas statusa atjauninājumi) — **%s**
```
%s
```

**3. tests:** Piekļuve no `gitb-srv` uz `gitb-ui` (resursu meklēšana) — **%s**
```
%s
```

#### Kāda ir ietekme?

Ja saziņa starp `gitb-ui` un `gitb-srv` nedarbojas, tas nozīmē, ka:
* Lietotāji nevarēs **palaist testa sesijas**.
* Administratori nevarēs **skatīt testa gadījumu definīcijas**.

#### Kā to novērst?

Lai novērstu šo problēmu, veiciet šādus soļus secīgi:
1. Pārliecinieties, ka `gitb-srv` darbojas.
2. Ja esat iestatījis [pielāgotu konteksta sakni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   komponentam `gitb-ui`, izmantojot mainīgo `WEB_CONTEXT_ROOT`, pārliecinieties, ka komponenta `gitb-srv` `REPOSITORY_ROOT_URL` ir
   iestatīts atbilstoši. Pašlaik tie ir attiecīgi iestatīti uz `%s` un `%s`.
3. Pārliecinieties, ka komponentu `gitb-ui` un `gitb-srv` mainīgie `HMAC_KEY` sakrīt. Pašlaik tie %s.
4. Pārbaudiet iekšējā tīkla uzstādījumus, lai pārliecinātos, ka nekas nebloķē piekļuvi starp `gitb-ui` un `gitb-srv`.

Plašāku informāciju skatiet [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
