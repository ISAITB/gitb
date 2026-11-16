Is-servizz tal-email (SMTP) bħalissa huwa **diżattivat**. Peress li qed taħdem fil-**modalità tal-produzzjoni**, ikun
tajjeb li tikkunsidra li tattiva l-emails.

Għal istanza tat-Test Bed li taħdem fil-**modalità tal-produzzjoni**, jista' jkun mixtieq li tattiva l-emails speċjalment biex tippermetti lill-utenti jużaw
il-funzjoni **ikkuntattja l-appoġġ** tat-Test Bed.

#### Kif jiġi attivat is-servizz?

Biex tara, tiġġestixxi u tittestja l-impostazzjonijiet tal-email tiegħek mur fl-[iskrin tal-amministrazzjoni tas-sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Alternattivament tista' wkoll tistabbilixxi l-impostazzjonijiet tal-email permezz ta' varjabbli tal-ambjent stabbiliti fuq il-komponent `gitb-ui` kif ġej:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Aktar informazzjoni dwar il-varjabbli tal-ambjent disponibbli hija disponibbli fit-[taqsima relatata mal-email](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
tal-[gwida tal-installazzjoni tal-produzzjoni](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).