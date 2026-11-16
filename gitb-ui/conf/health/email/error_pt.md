O serviço de correio eletrónico (SMTP) está ativado, mas não está a funcionar corretamente. A verificação do serviço comunicou o seguinte erro:
```
%s
```

#### Qual é o impacto?

As operações da Test Bed continuarão a funcionar, independentemente de o envio de mensagens de correio eletrónico falhar. Contudo, há casos em que isto pode causar problemas:

* As mensagens de correio eletrónico de administração, como as notificações de autorregisto e os lembretes de entrada para sessões de teste, não serão enviadas.
* Se o contacto com o suporte estiver ativado (atualmente **%s**), os utilizadores receberão erros ao submeter o formulário de contacto.

#### Como resolver?

Aceda ao [ecrã de administração do sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) e corrija as definições de correio eletrónico atuais. Como solução temporária, o envio de mensagens de correio eletrónico também pode ser desativado. Ao fazê-lo, as notificações deixarão de ser enviadas e os utilizadores deixarão de ver a ligação **contactar o suporte**.
