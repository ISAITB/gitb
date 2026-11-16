Prilagođena usluga (%s) s identifikatorom `%s` **ne radi ispravno**. Provjera usluge prijavila je sljedeću pogrešku:
```
%s
```

#### Kakav je utjecaj?

Ako se ova testna usluga aktivno koristi u testnim slučajevima kao obrađivač relevantnih koraka testa, ti će koraci
završiti neuspjehom. Da biste utvrdili gdje se usluga koristi, potražite korake (%s) koji kao atribut `handler`
definiraju `$DOMAIN{%s}`.

#### Kako to riješiti?

Za rješavanje ovog problema:
1. Provjerite da je usluga dostupna na adresi `%s`.
2. Provjerite da je implementirana operacija usluge `getModuleDefinition()`. 

Ako se ova usluga ne koristi u testovima ili se očekuje da je izvan mreže, postavite je kao **nenadziranu**. To se
može učiniti [uređivanjem informacija o usluzi](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Više informacija o operaciji `getModuleDefinition()` koja se koristi za provjeru statusa potražite u
[dokumentaciji GITB testnih usluga](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
