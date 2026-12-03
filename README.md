# ms-agendamentos — Agenda e ciclo do atendimento

Microsserviço responsável pelos agendamentos. **Não possui entidade Paciente, relacionamento JPA nem FK para o banco de Recepção.** Cada registro armazena apenas `idPaciente` e `nomePaciente` (snapshot obtido no `ms-recepcao` durante criação/reagendamento).

## Tecnologia e execução

- Spring Boot 4.2.0; Spring Cloud 2026.0.0.
- Java 21 (`maven.compiler.release=21`).
- PostgreSQL, schema próprio `agendamentos`.
- Eureka Client; nome padrão `agendamento`; porta padrão **8084**.
- JWT HS256 como Resource Server.

Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `EUREKA_URL`, `RECEPCAO_URL` e `PROFISSIONAIS_URL`, `AUDITORIA_URL` e `INTERNAL_API_KEY`. Não existe chave JWT padrão. A aplicação falha ao iniciar sem `JWT_SECRET` ou se a chave tiver menos de 32 bytes; use a mesma chave do serviço de Identidade e Acesso. O Spring Boot não carrega `.env` automaticamente: configure as variáveis no IntelliJ ou no ambiente do processo.

Windows:

```bat
mvnw.cmd clean test
mvnw.cmd spring-boot:run
```

## Rotas consumidas pelo frontend

| Método | Caminho | Acesso | Função |
|---|---|---|---|
| POST | `/api/agendamentos` | ADMINISTRADOR, ATENDENTE | Criar agendamento |
| GET | `/api/agendamentos?dia=AAAA-MM-DD` | ADMINISTRADOR, ATENDENTE, COLABORADOR | Listar; colaborador vê só a própria agenda |
| GET | `/api/agendamentos/{id}` | ADMINISTRADOR, ATENDENTE, COLABORADOR | Consultar; colaborador somente o próprio |
| PUT | `/api/agendamentos/{id}` | ADMINISTRADOR, ATENDENTE | Reagendar |
| PATCH | `/api/agendamentos/{id}/cancelar?motivo=...` | ADMINISTRADOR, ATENDENTE | Cancelar |
| PATCH | `/api/agendamentos/{id}/falta` | ADMINISTRADOR, ATENDENTE | Registrar falta |
| GET | `/api/agendamentos/profissionais` | ADMINISTRADOR, ATENDENTE | Listar profissionais de saúde ativos |
| GET | `/api/agendamentos/profissionais/{id}/disponibilidade?dia=AAAA-MM-DD` | ADMINISTRADOR, ATENDENTE, colaborador dono | Escala e horários ocupados |
| GET | `/api/agendamentos/horarios-ocupados?idColaborador=...&dia=...` | ADMINISTRADOR, ATENDENTE, colaborador dono | Horários reservados |
| PATCH | `/api/agendamentos/{id}/iniciar-atendimento` | ADMINISTRADOR, COLABORADOR dono | Mudar para EM_ATENDIMENTO |
| PATCH | `/api/agendamentos/{id}/em-atendimento` | ADMINISTRADOR, COLABORADOR dono | Alias compatível |
| PATCH | `/api/agendamentos/{id}/finalizar` | ADMINISTRADOR, COLABORADOR dono | Mudar para FINALIZADO |

## Integração Recepção e Atendimento

O serviço registra-se no Eureka como `agendamento` por padrão (porta 8084), conforme o Client do Daniel. Recepção se registra como `paciente`. Atualize as rotas do Gateway para `lb://agendamento` e `lb://paciente`; remova valores antigos das variáveis de ambiente. As pastas e os artefatos Maven continuam com os nomes anteriores.

`ms-recepcao` chama `PATCH /internal/agendamentos/{id}/check-in` e `GET /internal/agendamentos/fila`. O check-in registra `chegada` e mantém o status `AGENDADO`. Quando o profissional chama, Atendimento pode chamar `PATCH /api/agendamentos/{id}/em-atendimento` (ou `/iniciar-atendimento`); ao finalizar, chama `PATCH /api/agendamentos/{id}/finalizar`. Essas duas rotas aceitam `ROLE_COLABORADOR` e validam que o agendamento pertence ao colaborador do token.

## Integração com `ms-recepcao`

Ao criar ou reagendar, o serviço chama `GET /api/pacientes/{id}/referencia-agendamento`, valida existência/atividade e grava no próprio banco o `idPaciente` e o nome retornado. Os dados do paciente são um snapshot e não dependem de FK entre schemas.

## Integração com `ms-profissionais`

Contrato confirmado nos Controllers e DTOs enviados pelo Daniel:

- Eureka: `profissionais`.
- `GET /api/colaboradores/{id}` — detalhe e validação de `statusColaborador`.
- `GET /api/colaboradores?ativo=true` — lista de colaboradores ativos; preserva `idUsuario` e `nomeUsuario` na resposta ao frontend, mapeados do ID e nome do colaborador.
- `GET /api/colaboradores/{id}/disponibilidade?dia=AAAA-MM-DD` — horários do dia, `possuiEscala` e `atendeNoDia`. A agenda acrescenta as reservas locais. Se não há escala, mantém a regra de permitir a marcação; se há escala mas não há expediente, recusa.

Os caminhos são configuráveis em `PROFISSIONAIS_DETAIL_PATH`, `PROFISSIONAIS_LIST_PATH` e `PROFISSIONAIS_AVAILABILITY_PATH`. Remova a antiga variável `PROFISSIONAIS_SCALE_PATH`. O endpoint administrativo de escala não é consumido. A lista usa o cadastro de colaboradores como fonte oficial, sem excluir registros por especialidade ou conselho ausentes (campos opcionais do DTO remoto). O JWT original continua sendo encaminhado.

## Auditoria — contrato do Pedro

Eventos de criação, reagendamento, cancelamento, check-in, início, finalização e falta são enviados após commit para `POST http://auditoria-relatorios/api/internal/logs`, com `X-Internal-Key` e corpo `servicoOrigem`, `acao`, `entidade`, `idEntidade`, `descricao`, `idUsuario`, `nomeUsuario`, `cpfUsuario` (sem `dataHora`). A entidade é `AGENDAMENTO` e a origem segue `spring.application.name`. A chave `INTERNAL_API_KEY` deve ser igual à do Pedro. As ações usadas são `CRIACAO` e `ATUALIZACAO`, seguindo o enum do cliente administrativo do Pedro. Reagendamento, cancelamento, check-in, início, finalização e falta usam `ATUALIZACAO`, com descrição específica para cada evento. O contrato do receptor de auditoria ainda precisa ser confirmado. Falhas são registradas em log e não revertem a transação; não há reenvio persistente.

## Segurança e claim do usuário

O JWT usa a claim `perfis` com autoridades como `ROLE_ADMINISTRADOR`, `ROLE_ATENDENTE` e `ROLE_COLABORADOR`. O identificador do colaborador é lido primeiro da claim `idUsuario`; `idColaborador` é aceito apenas como compatibilidade temporária. Sem uma dessas claims, a aplicação recusa acesso à agenda/fila de profissional.

O ID da claim deve corresponder ao `idColaborador` retornado por profissionais. O token do monólito anexado contém `sub` e `perfis`, mas não tem `idUsuario`. A claim `nome` não é um identificador único seguro. O serviço de Identidade e Acesso precisa incluir `idUsuario` no JWT de `ROLE_COLABORADOR`; essa mudança fica no projeto do responsável pela identidade e não pode ser feita dentro destes dois microsserviços. Os serviços não emitem nem alteram tokens.

## Estados e fila

- `AGENDADO` → check-in: status continua `AGENDADO`, apenas `chegada` é preenchido.
- `AGENDADO` → `EM_ATENDIMENTO`: quando o profissional chama o paciente.
- `EM_ATENDIMENTO` → `FINALIZADO`: ao encerrar.
- `AGENDADO` → `CANCELADO` ou `NAO_COMPARECEU` conforme operação.

A fila usa `chegada` sem substituir o status. A lista do frontend mantém os campos `idPaciente`, `nomePaciente`, `idColaborador` e `nomeColaborador`.

## Erros HTTP

As respostas seguem o contrato do frontend: `timestamp`, `status`, `mensagem` e `campos`. Validações incluem mapa de campos; conflito de versão ou reserva retorna HTTP 409 em vez de 500.

## Banco e migração

As tabelas ficam em `agendamentos` (schema PostgreSQL). Migre os agendamentos existentes preservando IDs, status e horários, preenchendo `idPaciente`, `nomePaciente`, `idColaborador` e `nomeColaborador`. Não há migração destrutiva automática.

## Revisão adicional de integração

Os clientes HTTP recebem explicitamente o builder `@LoadBalanced` para descoberta via Eureka. IDs inválidos no JWT são rejeitados com HTTP 403. As variáveis de ambiente antigas podem sobrescrever os novos padrões: revise as configurações do IntelliJ/Gateway.

## Padronização de auditoria com Estrutura Administrativa

- Configure `INTERNAL_API_KEY` com a chave real fornecida pelo Pedro, igual à do receptor `auditoria-relatorios`. `AUDITORIA_INTERNAL_KEY` continua como alternativa quando a variável principal não estiver definida. Não existe chave interna padrão.
- Os campos de autoria são extraídos do JWT autenticado no momento da operação: `idUsuario` (prioritário), com `usuarioId` como alternativa **apenas para a auditoria**; `nome`/`nomeUsuario`; `cpfUsuario`/`cpf` ou `sub` quando contém CPF no formato esperado. Campos indisponíveis são enviados como nulos; não se inventa CPF ou ID.
- A autorização de agenda e fila continua exigindo a identificação do colaborador pelo contrato anterior (`idUsuario`, ou `idColaborador` legado). Não se assume que `usuarioId` do administrativo pertença ao mesmo espaço de IDs dos colaboradores. O Marco precisa confirmar essa correspondência e emitir `idUsuario` corretamente.
- O autor é capturado antes do commit, e o evento é enviado depois da confirmação da transação. O check-in é registrado apenas pelo serviço que persiste a operação.
- O ZIP do Pedro contém o cliente de Estrutura Administrativa, não o receptor `auditoria-relatorios`. Não é possível confirmar obrigatoriedade dos campos, enum do receptor ou entrega efetiva sem esse código e teste integrado. Falhas de envio são registradas; não há fila persistente de reenvio.
