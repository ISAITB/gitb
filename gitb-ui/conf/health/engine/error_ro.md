Comunicațiile motorului de testare **nu funcționează corect**. Aceasta înseamnă că componentele `gitb-ui` și `gitb-srv` nu pot comunica între ele. Testele efectuate și erorile raportate sunt listate mai jos.

**Testul 1:** Accesul de la `gitb-ui` la `gitb-srv` - **%s**
```
%s
```

**Testul 2:** Accesul de la `gitb-srv` la `gitb-ui` (actualizările stării sesiunilor) - **%s**
```
%s
```

**Testul 3:** Accesul de la `gitb-srv` la `gitb-ui` (căutarea resurselor) - **%s**
```
%s
```

#### Care este impactul?

Dacă comunicarea dintre `gitb-ui` și `gitb-srv` este întreruptă, aceasta înseamnă că:
* Utilizatorii nu vor putea **porni sesiuni de testare**.
* Administratorii nu vor putea **vizualiza definițiile cazurilor de testare**.

#### Cum se remediază?

Pentru a rezolva această problemă, parcurgeți în ordine următorii pași:
1. Asigurați-vă că `gitb-srv` rulează.
2. Dacă ați setat o [rădăcină de context personalizată](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#using-a-custom-context-root-for-itb-ui)
   pentru `gitb-ui` prin variabila `WEB_CONTEXT_ROOT`, asigurați-vă că `REPOSITORY_ROOT_URL` din `gitb-srv` este setat corespunzător. Acestea sunt setate în prezent, respectiv, ca `%s` și `%s`.
3. Asigurați-vă că variabilele `HMAC_KEY` pentru `gitb-ui` și `gitb-srv` corespund. Acestea sunt setate în prezent %s.
4. Verificați configurarea rețelei interne, pentru a vă asigura că nimic nu blochează accesul dintre `gitb-ui` și `gitb-srv`.

Pentru mai multe informații, consultați [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
