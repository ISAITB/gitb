O serviço de correio eletrónico (SMTP) está atualmente **desativado**. Dado que está a funcionar em **modo de produção**, vale a pena considerar a ativação das mensagens de correio eletrónico.

Numa instância da Test Bed em **modo de produção**, a ativação das mensagens de correio eletrónico pode ser desejável, sobretudo para permitir aos utilizadores utilizar a funcionalidade **contactar o suporte** da Test Bed.

#### Como ativar o serviço?

Para consultar, gerir e testar as suas definições de correio eletrónico, aceda ao [ecrã de administração do sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Em alternativa, pode também definir as definições de correio eletrónico através de variáveis de ambiente, configuradas no componente `gitb-ui` da seguinte forma:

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

Mais informações sobre as variáveis de ambiente disponíveis estão na [secção sobre o correio eletrónico](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
do [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
