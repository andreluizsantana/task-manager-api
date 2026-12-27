# Segurança e dados pessoais

Escopo de revisão defensiva baseado no [OWASP API Security Top 10](https://owasp.org/API-Security/editions/2023/en/0x11-t10/). O cenário é uma API pessoal com clientes HTTP e navegador. O Compose é local.

| Risco | Controle e limite |
|---|---|
| API1 e API5, autorização | Todas as rotas de tarefas exigem identidade. Consultas incluem o dono. Não há rota de administração de grupos. Saúde é pública sem detalhes |
| API2, autenticação | BCrypt, senha de cadastro de 8 a 72 caracteres limitada a 72 bytes UTF-8. JWT HS256, emissor taskhub, exp, iat, sub e userId. Conta ativa verificada. Sem refresh ou revogação por dispositivo |
| API3, propriedades | DTOs não expõem hash nem aceitam dono, grupo ou versão. O PUT não altera a recorrência |
| API4 e API6, consumo e automação | JSON até 16 KiB, 100 registros por página, 36 ocorrências. Sem quota global. Aplicar limites de conexão, tempo, cadastro e tentativas de login no gateway antes de acesso público |
| API7 e API10, integrações | Não há busca de URLs fornecidas pelo cliente nem integração HTTP de negócio. Consultas parametrizadas e ordenação restrita |
| API8, configuração | Sem autenticação automática por cookie. CSRF desabilitado para Bearer stateless. Reavaliar se houver cookies. CORS para origem explícita. Manter TLS e headers de segurança no proxy |
| API9, inventário | OpenAPI apenas em desenvolvimento por padrão. Revisar Dependabot, Trivy e dependências transitivas |

## Operação

Gere uma chave por ambiente com `openssl rand -hex 32`. O teste de tamanho e variedade rejeita entradas triviais e não mede entropia. Nunca reutilize exemplos ou valores do histórico. Se alguma credencial histórica foi usada, revogue-a, substitua-a no serviço de origem e atualize todas as instâncias. Trocar JWT_SECRET invalida os tokens. Não registrar Authorization, corpo, senha ou chave no gateway. O cadastro devolve 409 para duplicidade e permite inferir existência do e-mail. O login usa mensagem genérica. O token é assinado, não cifrado.

O usuário criado pelo PostgreSQL oficial no Compose administra a instância local. Em ambiente compartilhado, separar usuário de migrations e execução, com privilégios limitados ao esquema necessário. Nunca publicar o Compose local diretamente.

## Mapa de dados

| Atividade | Entrada, armazenamento e leitura |
|---|---|
| Conta | Nome, e-mail normalizado e hash BCrypt em users. Senha em claro somente durante a requisição. Id e e-mail também estão no JWT do cliente |
| Organização pessoal | Título, texto livre, datas, estado e owner em tasks. Grupo guarda frequência e total. O vínculo com a conta é indireto via tasks |
| Operação | Horários de auditoria, contagem de vencimentos e categoria de erro. Sem pixels, analytics externo ou cookie de sessão de negócio |

Evitar dados sensíveis no texto livre. Não há fluxo específico para menores. A aplicação não define prazo de retenção de contas ou backups. DELETE remove a ocorrência do banco ativo. Antes de operar com dados reais, o controlador precisa definir finalidade, base legal, operadores de hospedagem, retenção, atendimento a titulares e descarte em backups. Esta revisão não certifica conformidade com a LGPD.
