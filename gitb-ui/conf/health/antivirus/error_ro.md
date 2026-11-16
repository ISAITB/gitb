Serviciul de scanare antivirus este activat, dar nu funcționează corect. Verificarea serviciului a raportat următoarea eroare:
```
%s
```

#### Care este impactul?

Un serviciu antivirus activat, dar care nu funcționează, va face ca orice încărcare de fișiere de către utilizatori **să eșueze**. Astfel de încărcări includ:
* **Seturile de teste** încărcate de administratorii comunității.
* **Proprietățile de configurare** de la toate nivelurile (domeniu, organizație, sistem, declarație) care sunt de tip `binary`.
* **Încărcările administratorilor**, cum ar fi resursele comunității și ale sistemului, insignele și arhivele de date.
* **Intrările sesiunilor de testare** pentru pașii `interact` care sunt încărcări de fișiere.

Acțiunile care nu implică încărcări de fișiere vor continua să funcționeze. Rețineți, de asemenea, că executarea sesiunilor de testare care nu solicită încărcări din partea utilizatorilor va funcționa în continuare.

#### Cum se remediază?

Serviciul antivirus este activat deoarece variabila de mediu `ANTIVIRUS_SERVER_ENABLED` este setată la `true`.
O soluție rapidă este setarea acesteia la `false`, pentru a dezactiva temporar scanările antivirus.

Pentru o rezolvare completă, investigați de ce serviciul configurat este indisponibil sau nu este accesibil de componenta `gitb-ui`. Configurarea actuală (definită prin variabilele de mediu) este următoarea:
* `ANTIVIRUS_SERVER_HOST`: `%s`
* `ANTIVIRUS_SERVER_PORT`: `%s`
* `ANTIVIRUS_SERVER_TIMEOUT`: `%s`

Asigurați-vă că serviciul antivirus rulează și este accesibil de `gitb-ui`, pe baza variabilelor de mediu furnizate. Puteți consulta, de asemenea, [secțiunea privind antivirusul](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#antivirus-scanning)
din [ghidul de instalare în producție](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
