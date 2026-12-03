# ms-agendamentos — Agenda e ciclo do atendimento

Microsserviço responsável exclusivamente pelos agendamentos. O serviço **não possui entidade `Paciente`, relacionamento JPA, `@ManyToOne`, `@JoinColumn` ou FK para a tabela de pacientes**. Cada agendamento persiste somente `idPaciente` e `nomePaciente` (snapshot consultado no `ms-recepcao` no momento da marcação).

## Tecnologia e execução

- Spring Boot 4.2.0; Spring Cloud 2026.0.0.
- Java 25 (`maven.compiler.release=25`).
- PostgreSQL, schema próprio `agendamentos`.
- Eureka Client; nome `ms-agendamentos`; porta padrão `8083`.
- JWT HS256 como Resource Server.

Configure `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `EUREKA_URL`, `RECEPCAO_URL` e `PROFISSIONAIS_URL`. O schema é criado por `schema.sql`; tabelas são atualizadas pelo Hibernate.

Execute no Linux/macOS:

```bash
./mvnw spring-boot:run
./mvnw test
```

No Windows:

```bat
mvnw.cmd spring-boot:run
mvnw.cmd test
```

No IntelliJ, importe como projeto Maven, selecione JDK 25 em Project SDK e Maven Runner e use **Reload All Maven Projects** depois de abrir o ZIP.

## Rotas públicas

| Método | Caminho | Acesso | Função |
|---|---|---|---|
| POST | `/api/agendamentos` | ADMINISTRADOR, ATENDENTE | Criar agendamento |
| GET | `/api/agendamentos?dia=AAAA-MM-DD` | ADMINISTRADOR, ATENDENTE, COLABORADOR/MEDICO | Listar; médico vê somente a própria agenda |
| GET | `/api/agendamentos/{id}` | ADMINISTRADOR, ATENDENTE, COLABORADOR/MEDICO | Consultar; médico somente o próprio |
| PUT | `/api/agendamentos/{id}` | ADMINISTRADOR, ATENDENTE | Reagendar |
| PATCH | `/api/agendamentos/{id}/cancelar?motivo=...` | ADMINISTRADOR, ATENDENTE | Cancelar |
| PATCH | `/api/agendamentos/{id}/falta` | ADMINISTRADOR, ATENDENTE | Registrar não comparecimento |
| GET | `/api/agendamentos/profissionais` | ADMINISTRADOR, ATENDENTE | Listar profissionais ativos de saúde |
| GET | `/api/agendamentos/profissionais/{id}/disponibilidade?dia=AAAA-MM-DD` | ADMINISTRADOR, ATENDENTE, profissional dono | Escala e horários ocupados |
| GET | `/api/agendamentos/horarios-ocupados?idColaborador=...&dia=...` | ADMINISTRADOR, ATENDENTE, profissional dono | Horários reservados |
| PATCH | `/api/agendamentos/{id}/iniciar-atendimento` | ADMINISTRADOR, COLABORADOR/MEDICO dono | Mudar para EM_ATENDIMENTO |
| PATCH | `/api/agendamentos/{id}/em-atendimento` | Alias da rota acima | Compatibilidade de integração |
| PATCH | `/api/agendamentos/{id}/finalizar` | ADMINISTRADOR, COLABORADOR/MEDICO dono | Mudar para FINALIZADO |

## Integrações internas

- `ms-recepcao` chama `PATCH /internal/agendamentos/{id}/check-in` e `GET /internal/agendamentos/fila`.
- `ms-recepcao` é consultado em `GET /api/pacientes/{id}/referencia-agendamento`; a resposta fornece nome, ID e situação ativa. Esse nome é copiado para a linha do agendamento.
- `ms-profissionais` é consultado para validar existência, atividade e vínculo com a saúde e para listar profissionais / obter escala.

As chamadas usam `RestClient` com `@LoadBalanced`, portanto os nomes `ms-recepcao`, `ms-profissionais` e `ms-auditoria` dependem do registro Eureka estar ativo.

## Estados e check-in

Fluxo implementado:

- `AGENDADO` → check-in: permanece `AGENDADO`; apenas `chegada` recebe data/hora.
- `AGENDADO` → `EM_ATENDIMENTO`: profissional chama o paciente.
- `EM_ATENDIMENTO` → `FINALIZADO`: atendimento encerrado.
- `AGENDADO` → `CANCELADO` ou `NAO_COMPARECEU` conforme operação.

A fila usa `chegada` como informação independente de status. Assim, o frontend e o serviço clínico continuam encontrando o valor `AGENDADO` até a chamada do profissional.

## Segurança e contrato do JWT

O serviço respeita o formato do monólito: claim `perfis`, com strings já prefixadas, por exemplo `ROLE_ADMINISTRADOR`, `ROLE_ATENDENTE` e `ROLE_COLABORADOR`. A chave HS256 deve ser igual à do serviço Identidade e Acesso.

O JWT emitido pelo monólito anexado contém `sub` e `perfis`, mas não inclui o ID do colaborador. Para que o médico seja limitado à sua própria agenda, o emissor precisa adicionar `idColaborador` (ou `idUsuario`) à claim do token. O serviço falha fechado quando essa claim não existe.

## Contratos de serviços externos a alinhar

O monólito fornecido não contém a implementação independente dos serviços de Daniel/Pedro. As rotas abaixo são configuráveis por propriedades de ambiente:

- Profissionais: `PROFISSIONAIS_DETAIL_PATH`, `PROFISSIONAIS_LIST_PATH`, `PROFISSIONAIS_SCALE_PATH`. Padrões alinhados ao monólito fornecido: `/api/admin/usuarios/{id}`, `/api/admin/usuarios?ativo=true&perfil=COLABORADOR` e `/api/admin/colaboradores/{id}/escala`. Se o serviço de Daniel publicar `/api/profissionais`, sobrescreva as propriedades de ambiente.
- O detalhe de profissional deve retornar ID, nome, situação ativa e dados que permitam confirmar que é profissional de saúde (por exemplo, `tipoProfissional=SAUDE` ou campos `especialidade` + `tipoConselho`). A escala deve retornar `horarios` com `diaSemana`, `horarioInicio` e `horarioFim`.

Confirme os paths e os nomes dos campos com Daniel antes de integrar. O projeto não inventa tabelas de profissionais ou escalas locais.

## Concorrência e persistência

A entidade usa `@Version` e leitura com bloqueio pessimista nas transições concorrentes. Conflitos de versão e reservas únicas são devolvidos como HTTP 409, não HTTP 500. As reservas são únicas por profissional/horário e paciente/horário; cancelamento e falta liberam essas chaves. `idPaciente` é apenas um ID externo e `nomePaciente` é a cópia do nome feita na criação/reagendamento.

## Integração com o API Gateway

Configure o gateway para encaminhar `/api/agendamentos/**` para `lb://MS-AGENDAMENTOS`. O gateway é um projeto separado e não está dentro deste ZIP.

## Migração do monólito

Agendamentos existentes precisam ser copiados para `agendamentos.agendamentos` com `idPaciente` e `nomePaciente` preenchidos a partir do antigo relacionamento com paciente, além de `idColaborador` e `nomeColaborador` obtidos a partir do colaborador. Preserve os IDs dos agendamentos e normalize os estados antigos antes de liberar tráfego. Este ZIP não executa migração destrutiva automática do banco do monólito.
