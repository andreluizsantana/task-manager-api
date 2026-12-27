# Auditoria de engenharia — 27/12/2026

Referência inicial `68d9891`. Revisão local de código, histórico, oito operações HTTP, configuração, build e banco descartável. Prioridade combina gravidade e evidência. Nenhum P0 confirmado. A presença de literais antigos não demonstra que uma credencial continua válida.

## Diagnóstico e intervenção

| Prioridade e arquivo | Evidência, causa e impacto | Intervenção e verificação |
|---|---|---|
| P1 · security/TokenConfiguration, SecurityFilter | A validação aceitava claims ausentes e não reavaliava a conta. Um token emitido antes da inativação continuava útil | Exigir identidade, emissor, expiração, iat e conta ativa. Testar token inválido, expirado e usuário desativado |
| P1 · application.properties e histórico de autenticação | Histórico contém senhas e chaves literais. Se reutilizadas, podem permitir acesso indevido | Sem defaults secretos. Rejeitar configuração fraca. Rotacionar qualquer valor ainda em uso. Busca local por padrões sem reescrever histórico |
| P1 · pom.xml | Boot 3.4.4 fora de suporte aberto. OSV sinalizou 17 componentes entre 67 consultados no JAR inicial | Boot 4.2.1, starters MVC, Security e Flyway compatíveis. Recompilar, rodar suíte e consultar OSV novamente |
| P1 · TaskRepository, Task | UPDATE em massa não invalidava leitura anterior. Uma gravação antiga podia desfazer mudança do job | Versão na entidade e incremento no UPDATE. Testar dois jobs e gravação obsoleta |
| P1 · db/migration, TaskhubApplicationTests | H2 com Flyway desligado não comprovava migração. V2 permitia novos registros sem dono e repetição de ocorrência | V4 restringe novas escritas e adiciona índice único. PostgreSQL 16 vazio e falha forçada na segunda ocorrência |
| P1 · GlobalExceptionHandler, User | Exceções completas e toString incluíam informações pessoais ou valores do banco | Logar categoria, suprimir detalhes SQL e remover representação com dados. Conferir logs do rollback e respostas sem trace |
| P2 · AuthenticatorController, DTOs | Controller coordenava persistência e autenticação. Limite de caracteres não cobre bytes BCrypt | AuthService e verificação UTF-8. Login com 37 caracteres de dois bytes retorna 400 |
| P2 · TaskController, TaskUpdateDTO | Sort arbitrário, título em branco e exposição de PageImpl causavam erros ou contrato instável | Lista permitida, DTO de página, filtro de status e validação. Testar ordenação por campo privado, size=101 e PUT em branco |
| P2 · TaskService, AuditJPA | PUT mapeava antes do flush. PostgreSQL arredondava nanossegundos. Mudança manual permitia simular atraso | Clock de microssegundos, flush e status reservado. PUT e GET com timestamp idêntico. Transição indevida retorna 409 |
| P2 · TaskGroupRepository | Excluir todas as ocorrências deixava grupo órfão | Serializar limpeza com lock do grupo. Conferir remoção após a última e isolamento por usuário |
| P2 · TaskService, TaskRepository | Uma execução diária perdida atrasava recuperação. Faltava índice para data e status | Execução horária com predicado cumulativo. Teste de repetição sem alterações, sem alegar ganho de latência |
| P2 · GlobalExceptionHandler, SecurityConfig | Tratamento amplo convertia erros MVC em 500. Bearer ausente não tinha corpo uniforme | ProblemDetail, desafio Bearer e limite de corpo. Testar 400, 401, 404, 409, 413 e 415 |
| P2 · raiz e .github | Sem build de imagem, probes ou workflow versionado. Execução dependia de ambiente manual | Compose, Dockerfile, Actuator, Actions e Dependabot. Validar readiness, OpenAPI e chamadas reais |
| P3 · README, User e Task | Quatro blocos de conflito, entidades novas comparadas pelo id nulo e hash inconsistente | Reescrever documentação, exigir id não nulo para igualdade entre objetos distintos e estabilizar hash. Revisar diff e executar exemplos |

## Evidências por etapa

1. **Baseline.** Java Temurin 17.0.11, wrapper Maven 3.9.14, Boot 3.4.4. `bash mvnw -B verify` passou com 27 testes. Sem CI versionada.
2. **Segurança.** Após a troca de plataforma e autenticação, os 27 testes passaram. A busca no histórico usou padrões locais. Gitleaks não estava instalado.
3. **Regras.** A assinatura de listagem mudou e o mock antigo falhou. A correção manteve o teste do conteúdo da página.
4. **Persistência.** Flyway aplicou V1, V2 e V4 em PostgreSQL 16 limpo, Hibernate validou. Não foi feito ensaio com dados de produção.
5. **HTTP.** Conferência do JSON revelou respostas 200 ausentes após documentar erros. Status explícitos restauraram as oito operações e o esquema Bearer.
6. **Regressão.** A primeira integração revelou diferença de precisão no PUT e uma expectativa incorreta de 31 de fevereiro no teste. Corrigidos relógio e cenários esperados. A suíte final tem 15 testes de serviço, 3 de mapper, 8 de controller, 1 de contexto e 9 execuções PostgreSQL.
7. **Operação.** Liveness e readiness configuradas, readiness UP. O job usa um comando por execução. Não houve benchmark, teste de carga ou comparação de planos em produção.
8. **Entrega.** Imagem multi-stage com UID 10001 e Compose saudável. GitHub Actions configura Spotless, verify, artefato de cobertura, imagem e Trivy. A definição do workflow por si só não comprova execução remota.
9. **Documentação.** Comandos curl do README executados com JAR e Compose. Série de 2028 retornou 31/01, 29/02, 31/03. Após conclusão, três pendentes.
10. **Entrevista.** O guia usa os mesmos fluxos, explica concorrência e diferencia transação de edição de longa duração.
11. **Revisão final.** Nova cópia sem arquivos locais alheios. `bash mvnw -o -B clean verify` passou com 36 testes, zero falhas, erros ou pulos. JaCoCo 435/479 linhas e 88/148 ramos, incluindo mapeadores gerados. Serviços 100% das linhas e 89,5% dos ramos. Segurança 96,6% e 61,8%. Revisão pelo mesmo agente em execução isolada, sem parecer externo.
12. **Dependências.** Consulta em lote ao [OSV](https://osv.dev/) por coordenadas Maven dos JARs empacotados. A primeira consulta não incluiu jarmode-tools. A última incluiu 102 componentes e não retornou avisos. Resultado pontual, sem garantia de ausência de vulnerabilidades. [Fim do suporte aberto 3.4](https://spring.io/blog/2025/12/18/spring-boot-3-4-13-available-now/) e [versões publicadas](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-starter-parent/).

## Maturidade estimada

Notas de engenharia de 0 a 10 para um projeto de portfólio. Representam julgamento técnico e não uma certificação.

| Dimensão | Antes | Depois | Base e lacuna |
|---|---:|---:|---|
| Arquitetura | 6 | 8 | Camadas já existiam. AuthService separa persistência e HTTP. Job ainda compartilha o serviço |
| Código | 6 | 8 | Spotless e MapStruct existentes. Menos código morto e melhor validação. Regras de DTO ainda repetidas |
| Segurança | 5 | 8 | Consultas por dono já existiam. Conta ativa e testes cruzados agora cobertos. Limites de login externos |
| Banco | 5 | 8 | Flyway existente agora testado. Constraints e versionamento. Legado depende de saneamento |
| REST | 5 | 8 | Contratos de erro e paginação explícitos. PUT parcial legado |
| Testabilidade | 6 | 9 | Relógio injetado e PostgreSQL descartável. Integração requer Docker |
| Cobertura relevante | 4 | 8 | Baseline sem medição JaCoCo e sem integração de segurança. Agora 90,8% das linhas e 59,5% dos ramos |
| Desempenho | 6 | 7 | Batch e EntityGraph preservados. Índices direcionados. Sem teste de carga |
| Observabilidade | 3 | 6 | Probes e contagem de alterações. Sem alertas ou tracing distribuído |
| Docker | 0 | 8 | Ausente antes. Imagem não root testada. Tags móveis |
| CI/CD | 0 | 7 | Workflow e Dependabot versionados. Sem deploy automático ou garantia de proteção da branch |
| Documentação | 3 | 9 | Conflitos removidos, exemplos executados, decisões e limites registrados |
| Manutenibilidade | 6 | 8 | Responsabilidades e regressões mais claras. Manter compatibilidade HTTP exige cuidado |
| Apresentação | 3 | 9 | Fluxo demonstrável com evidências, sem alegações de escala real |

**Descrição sugerida para o GitHub** — API REST Java 17 e Spring Boot para tarefas pessoais e recorrências mensais, com JWT, controle de concorrência, PostgreSQL, Flyway e testes com Testcontainers.
