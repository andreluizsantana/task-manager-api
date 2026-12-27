# TaskHub API

API REST para organizar tarefas pessoais e compromissos mensais. Cada pessoa vê apenas suas tarefas e pode concluir, reagendar ou excluir uma ocorrência sem alterar as outras.

**Exemplo** — Uma série que começa em 31 de janeiro de 2028 gera vencimentos em 29 de fevereiro e 31 de março. Se o usuário concluir a primeira tarefa, o processamento de atrasos preserva essa conclusão.

## Execução com Docker

Requer Docker com Compose v2 e OpenSSL. Na raiz, gere o arquivo local uma única vez. O comando preserva um `.env` existente. Nesse caso, confira as duas variáveis em [.env.example](.env.example).

```bash
umask 077
test -e .env || printf 'DB_PASSWORD=%s\nJWT_SECRET=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 32)" > .env
docker compose up --build --wait
curl -fsS http://localhost:8080/actuator/health/readiness
```

Abra o [Swagger UI](http://localhost:8080/swagger-ui.html) ou consulte o [OpenAPI JSON](http://localhost:8080/v3/api-docs). A API escuta em loopback no host. O PostgreSQL 16 fica na rede interna. `docker compose down` preserva o volume. Alterar a senha no arquivo não altera o usuário de um volume inicializado.

## Experimente o fluxo

Com Bash, curl, OpenSSL e jq, no mesmo terminal. O exemplo gera credenciais descartáveis para o banco local.

```bash
api=http://localhost:8080/api
email="demo-$(openssl rand -hex 6)@example.org"
password=$(openssl rand -hex 16)
login=$(jq -nc --arg email "$email" --arg password "$password" '{$email,$password}')
curl -fsS "$api/auth/register" --json "$(jq '. + {name:"Demo"}' <<< "$login")"
token=$(curl -fsS "$api/auth/login" --json "$login" | jq -er .token)
auth="Authorization: Bearer $token"
id=$(curl -fsS -H "$auth" "$api/tasks" --json '{"title":"Revisão","description":"Conferir testes","recurrenceType":"UNICA"}' | jq -er .id)
curl -fsS -H "$auth" "$api/tasks/recurrent" --json '{"title":"Fechamento","description":"Conferir relatório","recurrenceType":"MENSAL","executionDate":"2028-01-31","totalRecurrences":3}' | jq 'map(.executionDate)'
curl -fsS -H "$auth" -X PUT "$api/tasks/$id" --json '{"status":"CONCLUIDO"}'
curl -fsS -H "$auth" "$api/tasks/$id"
curl -fsS -H "$auth" "$api/tasks?page=0&size=10&status=PENDENTE&sort=executionDate,asc" | jq .totalElements
curl -fsS -H "$auth" -X DELETE "$api/tasks/$id"
```

## Contrato HTTP

| Método e rota | Resultado |
|---|---|
| POST /api/auth/register | 201 com id, nome e e-mail. Duplicidade retorna 409 |
| POST /api/auth/login | 200 com `token` ou 401 |
| GET /api/tasks | 200 com `content`, `number`, `size`, `totalElements`, `totalPages`, `first`, `last`, `empty` e `numberOfElements` |
| GET /api/tasks/{id} | 200 ou 404 inclusive para tarefa de outra pessoa |
| POST /api/tasks | 201 com `Location`. UNICA aceita data opcional |
| POST /api/tasks/recurrent | 201 com a série ordenada por ocorrência |
| PUT /api/tasks/{id} | 200. Atualização parcial legada de título, descrição, data ou status. Nulos são ignorados |
| DELETE /api/tasks/{id} | 204. Repetir retorna 404 e mantém a ausência do recurso |

Todas as rotas de tarefas exigem `Authorization: Bearer <token>`. Use JSON até 16 KiB, título até 120 caracteres e descrição até 1.000. Página inicial 0, tamanho padrão e máximo 100. Filtre por `status` e ordene por `id`, `title`, `status`, `executionDate`, `createdAt` ou `updatedAt`. Padrão `id,desc`. O identificador desempata resultados.

Erros de aplicação usam `application/problem+json`. Campos legados `message`, `timestamp` e `errors` complementam o ProblemDetail. Entradas inválidas retornam 400, autenticação 401, acesso negado 403, recurso ausente 404, conflito 409, corpo excessivo 413, mídia incompatível 415 e falha interna 500.

## Regras de negócio

- `UNICA` aceita quantidade omitida ou 1. `MENSAL` exige data inicial ISO e 1 a 36 ocorrências. Anos de 0001 a 9999. Datas passadas continuam válidas.
- Cada data é `inicio.plusMonths(i)`. A série inteira e o grupo são gravados em uma transação. Excluir a última ocorrência remove o grupo. O total do grupo representa a quantidade original.
- A tarefa nasce `PENDENTE`. O dono pode escolher `PENDENTE`, `EM_ANDAMENTO`, `CONCLUIDO` ou `CANCELADO` a partir de qualquer estado, inclusive para reabrir. Repetir o estado é permitido.
- Só o job inicia `NAO_EXECUTADA`, para pendentes com data anterior a hoje em `America/Sao_Paulo`. Roda no segundo 1 de cada hora e recupera atrasos após indisponibilidade. Não muda tarefas sem data, em andamento, concluídas ou canceladas.

## Arquitetura e dados

Java 17, Spring Boot 4.2.1, Spring MVC, Security, Data JPA, Hibernate, Bean Validation, MapStruct, Flyway e PostgreSQL. Um processo e um banco bastam para criação transacional e processamento periódico.

```mermaid
flowchart LR
  Cliente --> Security --> Controllers --> Services --> Repositories --> PostgreSQL
  Scheduler --> TaskService --> Repositories
  Flyway --> PostgreSQL
```

```mermaid
erDiagram
  USERS ||--o{ TASKS : possui
  TASK_GROUP o|--o{ TASKS : agrupa
  USERS {
    bigint id PK
    varchar email UK
    varchar password
    boolean inativo
  }
  TASKS {
    bigint id PK
    bigint user_id FK
    bigint task_group_id FK
    int ocorrencia
    date data_execucao
    varchar status
    bigint version
  }
  TASK_GROUP {
    bigint id PK
    varchar frequency
    int total_recorrencia
  }
```

## Execução com JDK 17

Use um banco PostgreSQL 16 **vazio e dedicado**, com usuário autorizado a criar o esquema. Defina `DB_PASSWORD` para esse usuário. Docker é necessário para os testes de integração. A partir da raiz do projeto, sem a API do Compose ocupando a porta 8080, execute

```bash
export DB_URL='jdbc:postgresql://localhost:5432/tasks?reWriteBatchedInserts=true'
export DB_USERNAME=taskhub
read -rs -p 'Senha do PostgreSQL: ' DB_PASSWORD
export DB_PASSWORD
export JWT_SECRET=$(openssl rand -hex 32)
cd taskhub
bash mvnw -B clean verify
java -jar target/taskhub-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

| Variável | Uso |
|---|---|
| DB_URL, DB_USERNAME | JDBC local no banco tasks e usuário postgres por padrão. Compose configura ambos |
| DB_PASSWORD | Obrigatória, sem valor padrão |
| JWT_SECRET | Obrigatória. Gere 32 bytes aleatórios em hexadecimal e mantenha a chave estável entre instâncias |
| JWT_EXPIRATION | Validade em segundos, de 1 a 86400. Padrão 86400 |
| CORS_ALLOWED_ORIGIN | Origem explícita, por padrão `http://localhost:3000` |
| SPRING_PROFILES_ACTIVE | `local` habilita documentação. Desabilitada no perfil padrão |
| API_PORT | Porta do host no Compose, padrão 8080 |

Flyway aplica as migrations de [db/migration](taskhub/src/main/resources/db/migration) e o Hibernate valida o resultado. Para bancos legados consulte [as decisões de persistência](docs/architecture.md) antes de atualizar.

## Qualidade e operação

`bash mvnw clean verify` em `taskhub/` executa Spotless, testes de serviços e mapeadores, contratos MockMvc, contexto H2 e integração com PostgreSQL via Testcontainers. Veja `target/site/jacoco/index.html`. O [workflow](.github/workflows/verify.yml) também constrói a imagem, verifica readiness e OpenAPI e executa Trivy.

`/actuator/health/liveness` verifica o processo. `/actuator/health/readiness` inclui o banco. Apenas saúde fica exposta pelo Actuator. O log `overdue updated=...` mostra o número de registros afetados pelo comando do job.

**Compatibilidade e limites** — Tokens anteriores ao emissor obrigatório exigem novo login. A página deixa de expor os objetos internos `pageable` e `sort`. O status automático agora é reservado ao job. A API não oferece exclusão em massa, refresh token nem deduplicação de POST repetido. Antes de expor à internet configure TLS e limitação de tentativas no gateway.

[Arquitetura](docs/architecture.md) · [Segurança](docs/security.md) · [Auditoria e maturidade](docs/audit.md) · [Guia técnico](docs/interview-guide.md)

## Autor

[André Luiz Santana](https://github.com/andreluizsantana) · [LinkedIn](https://www.linkedin.com/in/andrelssr/) · [Portfólio](https://andreluiz.vercel.app)

Licença MIT.
