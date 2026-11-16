As comunicações da interface do utilizador não estão a funcionar corretamente. Isto significa que o componente `gitb-ui` não consegue estabelecer ligações de eventos enviados pelo servidor com a sua frontend (em execução no navegador do utilizador).

#### Qual é o impacto?

Quando estas ligações não podem ser estabelecidas, as sessões de teste não conseguirão iniciar quando executadas interativamente através da interface do utilizador (os testes parecerão bloqueados e nunca avançarão). Note que, embora as sessões de teste não possam ser iniciadas interativamente, continua a ser possível fazê-lo:

* Através da interface do utilizador, selecionando a opção de executar os testes em **segundo plano**.
* Através da **API REST** (se ativada).

#### Como resolver?

Os problemas de comunicação devem-se normalmente a uma destas causas:
* **Variáveis de ambiente** mal configuradas na configuração da Test Bed, relativas à sua exposição pública.
* Um **proxy inverso** ou uma **firewall** mal configurados, situados entre os utilizadores que acedem à Test Bed e o componente `gitb-ui`.

Começando pelas **variáveis de ambiente**, deve certificar-se de que o componente `gitb-ui` define corretamente:
* A variável `TESTBED_HOME_LINK`, que define o caminho público completo através do qual os utilizadores acedem à Test Bed. Está atualmente definida como `%s`.
* A variável `AUTHENTICATION_COOKIE_PATH`, que define o caminho ao qual o cookie de sessão dos utilizadores é associado. Está atualmente definida como `%s`.
* (Opcional) a variável `WEB_CONTEXT_ROOT`, que define o contexto web interno do componente `gitb-ui`. Está atualmente definida como `%s`.

Relativamente a estas variáveis, certifique-se de que:
1. Todas as variáveis estão definidas com os valores que espera.
2. A variável `TESTBED_HOME_LINK` termina com o `AUTHENTICATION_COOKIE_PATH`.
3. Se definir um `WEB_CONTEXT_ROOT` e [utilizar um proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy),
   certifique-se de que o proxy mapeia corretamente entre o caminho público e o interno.
4. Não existem barras finais em excesso em nenhuma destas propriedades que as tornem inconsistentes.

Se tiver a certeza de que estas variáveis estão corretamente configuradas, a causa restante será um **proxy inverso ou uma firewall mal configurados**. Os eventos enviados pelo servidor são respostas HTTP simples e de longa duração (do tipo `text/event-stream`), pelo que deve certificar-se de que:
* Nenhum proxy ou firewall existente bloqueia ou termina respostas HTTP de longa duração (verifique os tempos limite de leitura ou de inatividade do proxy, que devem ser de pelo menos alguns minutos).
* Nenhum proxy armazena em memória intermédia ou comprime as respostas da Test Bed (veja as recomendações para desativar a armazenagem em memória intermédia do proxy).
* O proxy transmite o cookie de sessão dos utilizadores ao componente `gitb-ui`.

Note que, quando os utilizadores abrem muitos separadores do navegador com a Test Bed através de HTTP/1.1 simples, os navegadores limitam o número de ligações por site (normalmente a 6), o que pode originar atrasos. A utilização de **HTTP/2** no seu proxy inverso evita esta limitação. Dependendo da configuração, poderá também encontrar erros relevantes no separador de monitorização de rede do seu navegador.

Para mais informações, pode consultar o [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), em especial as secções sobre
[determinar o URL de acesso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-2-determine-the-access-url),
[preparar a configuração básica](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-3-prepare-basic-configuration),
[configurar um proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy) e
[configurar a firewall](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-8-firewall-configuration).
