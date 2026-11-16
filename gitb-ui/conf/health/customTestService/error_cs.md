Vlastní služba %s s identifikátorem `%s` **nefunguje správně**. Kontrola služby ohlásila následující chybu:
```
%s
```

#### Jaký je dopad?

Pokud je tato testovací služba aktivně používána v testovacích případech jako obsluha příslušných kroků testu, tyto kroky
skončí selháním. Chcete-li zjistit, kde se služba používá, vyhledejte kroky %s, které definují `$DOMAIN{%s}` jako
atribut `handler`.

#### Jak to opravit?

Pro vyřešení problému:
1. Ujistěte se, že je služba dostupná na adrese `%s`.
2. Ověřte, že je implementována operace `getModuleDefinition()` služby.

Pokud se tato služba v testech nepoužívá nebo se očekává, že bude offline, nastavte ji jako **nesledovanou**. To lze
provést při [úpravě informací o službě](https://www.itb.ec.europa.eu/docs/itb-ta/latest/domainDashboard/index.html#test-services).
Další informace o operaci `getModuleDefinition()`, která se používá pro kontrolu stavu, najdete v
[dokumentaci testovacích služeb GITB](https://www.itb.ec.europa.eu/docs/services/latest/index.html).
