Foram detetados problemas nas traduções do **idioma predefinido** e dos **idiomas disponíveis** (os idiomas utilizados pelos utilizadores):

%s
#### Qual é o impacto?

O Test Bed continua sempre a funcionar, uma vez que os problemas são tratados recorrendo a outros textos:

- **Textos com erros** (por exemplo, marcadores de posição ou marcação inválidos) não são utilizados. É utilizado em alternativa o texto incorporado ou, no caso de um idioma adicionado por um administrador, o texto do idioma predefinido.
- **Textos em falta** de um idioma adicionado por um administrador são obtidos do idioma predefinido.
- **Textos substituídos com um texto predefinido alterado** podem já não corresponder ao novo texto predefinido e devem ser revistos.
- **Textos para chaves desconhecidas** não são utilizados pelo Test Bed e podem ser removidos.

#### Como resolver?

Para rever as traduções de um idioma, aceda à secção **Idiomas** do [ecrã de administração do sistema](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings). Selecione o idioma para ver os textos que requerem atenção, transfira o ficheiro com os textos que forneceu, corrija-o e carregue-o novamente. Ao carregar o ficheiro revisto, também é removida a indicação de que um texto predefinido foi alterado.
