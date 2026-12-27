# Como explicar o TaskHub em entrevista

## Em 30 segundos

“Construí uma API Java para tarefas pessoais e séries mensais. O ponto mais interessante é manter a intenção do usuário quando o mês é curto ou quando o processamento de atrasos concorre com uma edição. Uso uma data âncora, transações no PostgreSQL e controle de versão. Testo também com duas contas para verificar se alguém consegue ler ou alterar tarefas alheias.”

## Em três minutos

**Primeiro minuto — acompanhe uma requisição.** Mostre o cadastro e o login no README. O controller recebe DTOs validados. O AuthService normaliza o e-mail, grava o hash BCrypt e usa o AuthenticationManager no login. O JWT contém identidade e validade. Na próxima requisição, o SecurityFilter confere o token e a conta ativa. Explique o custo dessa consulta. Depois abra TaskRepository e mostre que a identidade restringe a consulta. Mesmo um cliente que conheça o id de outra pessoa recebe 404.

**Segundo minuto — desenhe o calendário.** Escreva 31/01, 29/02 e 31/03 de 2028. Avançar mês a mês a partir de fevereiro perderia a âncora. O TaskService calcula as datas a partir de janeiro, cria um grupo e salva a série inteira. Como há um limite de 36, materializar as ocorrências simplifica filtros e edições individuais. Mostre o teste rollback de ApiIntegrationTest. Uma constraint exclusiva do banco descartável rejeita a segunda ocorrência. A consulta seguinte confirma que nem o grupo nem as tarefas ficaram gravados.

**Terceiro minuto — explique a corrida.** Uma tarefa pendente de ontem está aberta para edição. Se o usuário concluir primeiro, o predicado do job deixa de coincidir. Se o job atualizar primeiro após a leitura, incrementa a versão. A escrita antiga falha e a API pode responder 409. Mostre o teste overdueAndStaleWrite. Ele dispara duas execuções e tenta salvar a entidade antiga. Aponte a limitação de formulários antigos enviados depois da concorrência. Termine mostrando o relatório JaCoCo e um cenário que cobertura de linhas sozinha não comprova, como desempenho sob carga.

## Perguntas para praticar

**Por que não microserviços?** Uma série é uma operação atômica no mesmo banco. Separar agenda, grupos e tarefas exigiria tratar falhas distribuídas sem uma necessidade de escala independente.

**Um JWT válido basta?** A assinatura protege a integridade. A conta ainda deve estar ativa e a consulta precisa restringir o dono. O e-mail no payload é legível. Em outra versão eu avaliaria usar apenas um identificador opaco.

**Por que validar e-mail duplicado duas vezes?** A consulta antecipa o conflito. Duas requisições podem passar por ela juntas. O índice único do PostgreSQL é a garantia final.

**O que acontece se o job parar um dia?** O predicado usa todas as datas anteriores a hoje. Ao voltar, a próxima execução horária alcança o atraso acumulado. O relógio de negócio usa São Paulo, inclusive quando o container está em UTC.

**O que garante idempotência?** Depois do UPDATE, a linha deixa de ser pendente. Repetir o DELETE mantém o recurso ausente mesmo com 404. Repetir POST pode criar outra série. Uma chave de idempotência seria útil para clientes que repetem envios após timeout.

**Como evitar N+1?** O DTO acessa o grupo de cada tarefa. EntityGraph inclui essa associação nas consultas de leitura. Uma página pode fazer também uma consulta de contagem. Para comprovar o custo, capture SQL em teste e compare o número de consultas com páginas de tamanhos diferentes.

**Por que manter PUT parcial?** É o contrato legado. Uma evolução negociada seria oferecer PATCH, documentar a diferença entre campo ausente e nulo e depois migrar os consumidores. Hoje nulo não limpa a data.

**Como excluir a série inteira?** Hoje cada DELETE atua sobre uma ocorrência. A última exclusão limpa o grupo sob lock. Uma futura operação em massa exigiria escopo explícito, validação de dono e testes de concorrência.

**Por que H2 e PostgreSQL?** H2 verifica o contexto. O PostgreSQL real testa Flyway, sequências, rollback, constraints e atualização concorrente. Os testes Mockito isolam decisões do serviço e o MockMvc exercita o contrato HTTP.

**O que priorizar depois?** Para uso público, limitação de tentativas e gestão de segredos. Para vários clientes editando ao mesmo tempo, ETag e If-Match. Para grandes listas, medir planos e latência antes de trocar offset por cursor.

## Demonstração

Execute os comandos do README. Mostre o grupo criado em janeiro, conclua uma ocorrência e repita a listagem com filtro. Abra `ApiIntegrationTest` e explique qual regressão cada assert detecta. Se perguntarem sobre produção, diferencie as evidências do ambiente descartável de um teste de carga ou operação real.
