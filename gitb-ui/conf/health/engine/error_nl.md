Communicatie met de testengine **werkt niet correct**. Dit betekent dat de onderdelen `gitb-ui` en `gitb-srv` niet met elkaar kunnen communiceren. De uitgevoerde tests en gemelde fouten worden hieronder vermeld.

**Test 1:** Toegang vanuit `gitb-ui` tot `gitb-srv` - **%s**
```
%s
```

**Test 2:** Toegang vanuit `gitb-srv` tot `gitb-ui` (updates van de sessiestatus) - **%s**
```
%s
```

**Test 3:** Toegang vanuit `gitb-srv` tot `gitb-ui` (opzoeken van bronnen) - **%s**
```
%s
```

#### Wat is de impact?

Als de communicatie tussen `gitb-ui` en `gitb-srv` is verbroken, betekent dit dat:
* Gebruikers geen **testsessies kunnen starten**.
* Beheerders geen **testgevaldefinities kunnen bekijken**.

#### Hoe lost u dit op?

Volg de onderstaande stappen in de aangegeven volgorde om dit probleem op te lossen:
1. Controleer of `gitb-srv` draait.
2. Als u voor `gitb-ui` via de variabele `WEB_CONTEXT_ROOT` een [aangepaste context-root](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui) heeft ingesteld, controleer dan of de `REPOSITORY_ROOT_URL` van `gitb-srv` dienovereenkomstig is ingesteld. Deze zijn momenteel respectievelijk ingesteld als `%s` en `%s`.
3. Controleer of de variabelen `HMAC_KEY` van `gitb-ui` en `gitb-srv` overeenkomen. Deze zijn momenteel %s.
4. Controleer uw interne netwerkinstellingen om er zeker van te zijn dat niets de toegang tussen `gitb-ui` en `gitb-srv` blokkeert.

Voor meer informatie kunt u de [installatiehandleiding voor productie](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/) raadplegen.
