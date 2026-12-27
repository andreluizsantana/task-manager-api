# Decisões de arquitetura

## 1. Um processo e um banco

**Contexto.** Oito operações HTTP compartilham usuários, tarefas e séries. O processamento periódico depende das mesmas regras de calendário.

**Decisão.** Manter o monólito em camadas. Controllers cuidam de HTTP. `AuthService` normaliza o cadastro e delega a autenticação. `TaskService` delimita transações. Repositórios fazem consultas e MapStruct converte DTOs. Os testes atravessam essas fronteiras.

**Alternativas.** Reorganizar todos os pacotes por domínio geraria uma migração sem eliminar dependências relevantes. Um serviço separado de agenda exigiria coordenação de falhas.

**Consequências.** A implantação é única. A API e o job concorrem pelo mesmo pool. Monitorar o tempo do UPDATE antes de dividir o trabalho.

## 2. Identidade e isolamento

**Contexto.** Um token pode continuar válido após a desativação de uma conta. Identificadores sequenciais não garantem privacidade.

**Decisão.** Verificar assinatura, emissor, validade e identidade. Consultar a combinação id, e-mail e conta ativa antes de aceitar o principal. Resolver tarefas com `findByIdAndOwnerId`. O cliente não escolhe o dono nem fornece um grupo para vinculação.

**Alternativas.** Confiar apenas no token pouparia uma consulta e manteria contas desativadas com acesso até a expiração. Buscar a tarefa só por id exigiria verificações repetidas.

**Consequências.** Há uma consulta adicional por Bearer válido. A API usa 404 para recurso ausente ou alheio. A rotação da chave exige novo login.

## 3. Séries finitas e concorrência

**Contexto.** Cada ocorrência precisa de estado próprio. O mês pode terminar antes do dia âncora. Usuários e job podem escrever simultaneamente.

**Decisão.** Materializar no máximo 36 linhas em uma transação. Calcular cada mês da data original. Usar `(task_group_id, ocorrencia)` único. Bloquear o grupo durante exclusão para serializar a limpeza da última ocorrência. O job usa UPDATE condicional e incrementa `version`, pois operações em massa não passam pelo ciclo de vida normal do JPA. A edição faz flush antes de mapear os timestamps.

**Alternativas.** Calcular a partir da ocorrência anterior deslocaria março para dia 28 ou 29. Carregar pendências em Java ampliaria memória e a janela de corrida. Um lock distribuído adicionaria infraestrutura a uma mudança condicional idempotente.

**Consequências.** As ocorrências podem ser editadas isoladamente. A quantidade original não muda. Duas requisições POST independentes criam dois grupos. `@Version` detecta uma escrita concorrente dentro da transação. Sem ETag/If-Match, um formulário antigo submetido após outra transação já concluída ainda pode sobrescrever dados.

## 4. Esquema e testes

**Contexto.** O SQL de sequências e constraints depende do PostgreSQL. O teste H2 usa criação automática e não executa Flyway.

**Decisão.** Preservar V1 e V2, aplicar V4 e usar `ddl-auto=validate`. O salto de versão é intencional. Em banco vazio o Flyway aceita versões não consecutivas. H2 permanece como teste rápido de contexto. A integração usa PostgreSQL 16 descartável, sem transação externa de teste, para observar commits e rollback reais.

**Alternativas.** Alterar migrations aplicadas quebraria checksums. Um baseline automático poderia marcar como pronto um esquema desconhecido.

**Consequências.** Antes de atualizar uma instalação existente, conferir `flyway_schema_history`, duplicidades de grupo e ocorrência, tarefas sem dono, datas ausentes em séries e colunas legadas como `titulo`. Se já houver outra migration aplicada, inclusive V3, recuperar o original correspondente e validar em cópia antes de avançar. Nunca usar repair para esconder divergências. Fazer backup e ensaio de restauração. Não executar sobre banco compartilhado sem revisão.

As constraints `NOT VALID` preservam linhas antigas e verificam novas escritas. Uma linha legada inconsistente pode bloquear alterações. Corrigir com o responsável pelos dados antes de validar as constraints. O índice único falha se já houver duplicatas. Não há exclusão ou atribuição automática de dono.

O índice por dono e id atende à página padrão. O índice por status e data atende ao job. `EntityGraph` carrega o grupo na consulta de tarefas. O batch JDBC é 50, mas a sequência de tarefas ainda aloca um identificador por chamada. Não há benchmark de produção. Para investigar, use EXPLAIN (ANALYZE, BUFFERS) em cópia representativa, começando pelo SELECT equivalente ao predicado do job.
