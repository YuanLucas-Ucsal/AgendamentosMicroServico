# ms-agendamentos — Agenda e ciclo do atendimento

Microsserviço responsável pelos agendamentos. **Não possui entidade Paciente, relacionamento JPA nem FK para o banco de Recepção.** Cada registro armazena apenas `idPaciente` e `nomePaciente` (snapshot obtido no `ms-recepcao` durante criação/reagendamento).

## Tecnologia e execução

- Spring Boot 4.2.0; Spring Cloud 2026.0.0.
- Java 21 (`maven.compiler.release=21`).
- PostgreSQL, schema próprio `agendamentos`.
- Eureka Client; nome padrão `ms-agendamentos`; porta padrão **8084**.
- JWT HS256 como Resource Server.

Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `EUREKA_URL`, `RECEPCAO_URL` e `PROFISSIONAIS_URL`. Não existe chave JWT padrão. A aplicação falha ao iniciar sem `JWT_SECRET` ou se a chave tiver menos de 32 bytes; use a mesma chave do serviço de Identidade e Acesso. O Spring Boot não carrega `.env` automaticamente: configure as variáveis no IntelliJ ou no ambiente do processo.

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

O serviço registra-se no Eureka como `ms-agendamentos` por padrão e usa a porta 8084. O `ms-recepcao` e o serviço de Atendimento do Daniel devem apontar para esse mesmo service ID. Se o grupo padronizar outro nome, configure `EUREKA_SERVICE_NAME` e o mesmo nome nos consumidores.

`ms-recepcao` chama `PATCH /internal/agendamentos/{id}/check-in` e `GET /internal/agendamentos/fila`. O check-in registra `chegada` e mantém o status `AGENDADO`. Quando o profissional chama, Atendimento pode chamar `PATCH /api/agendamentos/{id}/em-atendimento` (ou `/iniciar-atendimento`); ao finalizar, chama `PATCH /api/agendamentos/{id}/finalizar`. Essas duas rotas aceitam `ROLE_COLABORADOR` e validam que o agendamento pertence ao colaborador do token.

## Integração com `ms-recepcao`

Ao criar ou reagendar, o serviço chama `GET /api/pacientes/{id}/referencia-agendamento`, valida existência/atividade e grava no próprio banco o `idPaciente` e o nome retornado. Os dados do paciente são um snapshot e não dependem de FK entre schemas.

## Integração com `ms-profissionais`

O serviço consulta o nome, a existência, a situação ativa e a natureza de saúde do colaborador; também carrega os horários da escala e lista profissionais para o frontend. O monólito anexado usa rotas `/api/admin/usuarios` e `/api/admin/colaboradores`, mas essas **não são mais usadas como padrão**.

Como o ZIP do microsserviço real `ms-profissionais` não foi fornecido nesta conversa, os padrões abaixo seguem um contrato REST presumido e ficam configuráveis:

- `GET /api/profissionais/{id}` — detalhe/validação.
- `GET /api/profissionais?ativo=true` — lista.
- `GET /api/profissionais/{id}/escala` — escala; resposta esperada contém `horarios`, com `diaSemana`, `horarioInicio` e `horarioFim`.

Configure `PROFISSIONAIS_DETAIL_PATH`, `PROFISSIONAIS_LIST_PATH` e `PROFISSIONAIS_SCALE_PATH` conforme as rotas exatas do serviço do seu colega. O DTO de detalhe/lista precisa devolver ID, nome, situação ativa e dados que permitam distinguir profissionais da saúde. Não existe tabela local de profissionais.

## Segurança e claim do usuário

O JWT usa a claim `perfis` com autoridades como `ROLE_ADMINISTRADOR`, `ROLE_ATENDENTE` e `ROLE_COLABORADOR`. O identificador do colaborador é lido primeiro da claim `idUsuario`; `idColaborador` é aceito apenas como compatibilidade temporária. Sem uma dessas claims, a aplicação recusa acesso à agenda/fila de profissional.

O token do monólito anexado contém `sub` e `perfis`, mas não tem `idUsuario`. A claim `nome` não é um identificador único seguro. O serviço de Identidade e Acesso precisa incluir `idUsuario` no JWT de `ROLE_COLABORADOR`; essa mudança fica no projeto do responsável pela identidade e não pode ser feita dentro destes dois microsserviços. Os serviços não emitem nem alteram tokens.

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
