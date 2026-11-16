As comunicações da interface do utilizador **estão atrasadas**. Isto significa que o componente `gitb-ui` consegue abrir uma ligação de eventos enviados pelo servidor com a sua frontend (em execução no navegador do utilizador), mas os eventos que envia não são entregues imediatamente.

#### Qual é o impacto?

As atualizações das sessões de teste em curso (por exemplo, o progresso dos passos de teste ou os pedidos de entrada do utilizador) chegarão à interface do utilizador com atraso ou em rajadas. Quando os testes são executados interativamente através da interface, podem parecer bloqueados ou progredir com longos atrasos. Note que continua a ser possível executar testes sem depender desta comunicação:
* Através da interface do utilizador, selecionando a opção de executar os testes em **segundo plano**.
* Através da **API REST** (se ativada).

#### Como resolver?

Isto deve-se normalmente a um **proxy inverso** (ou outro componente de rede) situado entre os utilizadores e o componente `gitb-ui`, que armazena em memória intermédia as respostas. Deve desativar a armazenagem em memória intermédia das respostas para os caminhos da Test Bed, por exemplo:
* Para o **nginx**, defina `proxy_buffering off;` (a Test Bed também envia um cabeçalho de resposta `X-Accel-Buffering: no`, que desativa por predefinição a armazenagem em memória intermédia no nginx, a não ser que o proxy esteja configurado para o ignorar através de `proxy_ignore_headers`).
* Para o **Apache HTTP Server**, utilize `flushpackets=on` na definição de `ProxyPass`.
* Para o **HAProxy**, não utilize `option http-buffer-request` e certifique-se de que não é aplicada qualquer compressão às respostas `text/event-stream`.
* Para os **controladores de entrada do Kubernetes**, aplique as anotações equivalentes para desativar a armazenagem em memória intermédia do proxy.

Certifique-se também de que qualquer compressão (por exemplo, gzip) aplicada pelo proxy não está ativada para as respostas `text/event-stream`.

Para mais informações, pode consultar o [guia de instalação em produção](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), em especial a secção sobre a
[configuração de um proxy inverso](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
