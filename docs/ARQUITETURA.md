# Arquitetura do Civic Renatin (camadas)

Objetivo: o **núcleo automotivo** (OBD, viagem, alertas, diagnóstico) servir ao Civic e ao Fit (e a outros carros) sem depender da tela, e cada camada poder mudar sem quebrar as outras.

## Camadas e onde cada coisa mora hoje
| Camada | O que faz | Arquivos (pacote `br.com.civic.launcher`) |
|---|---|---|
| **UI** | Telas Compose, layouts, temas | `ui/*` |
| **Núcleo automotivo** | Regras do carro: alertas, viagem, caixa-preta, segurança, geofence, SOS, saúde, bateria, manutenção, assistente | `obd/AlertasMotor`, `obd/MapaSaude`, `obd/SaudeBateria`, `obd/Assistente`, `ComputadorBordo`, `CaixaPreta`, `Seguranca`, `Geofence`, `Sos`, `Veiculo`, `AbastecimentoAuto`, `LocalEstacionamento` |
| **Perfil do veículo** | O que é específico do carro (sinais CAN, mensagens lentas) | `obd/PerfilVeiculo` (Civic G9 e OBD-II genérico), `obd/SinaisCan` (regras do G9) |
| **Serviço OBD** | Conexão (BLE/clássico), protocolo ELM327, leitura, qualidade dos dados | `obd/ObdMonitor`, `obd/QualidadeDados`, `obd/AprendizadoCan`, `obd/AnaliseAdaptador` |
| **Localização e sensores** | GPS, acelerômetro, rede, clima | `Sensores`, `VigiaService`, `obd/QualidadeMovimento` |
| **Dados locais** | Filas e históricos no aparelho | `BancoLocal` (SQLite), `FilaRelatorios`, SharedPreferences para configurações pequenas, arquivos da caixa-preta |
| **Nuvem** | Supabase, Telegram, e-mail, sincronização | `Nuvem`, `Sincronizacao`, `Telemetria`, `EstadoCarro`, `supabase/functions/*` |

## Regras de dependência (valem para código novo)
1. **UI → núcleo → serviço OBD/sensores → dados locais/nuvem.** Nunca no sentido contrário: o núcleo não importa nada de `ui/`.
2. **O que é do carro vai no perfil** (`PerfilVeiculo`); o leitor OBD e as telas só perguntam ao perfil. Carro novo = perfil novo, sem mexer no leitor.
3. **Dado com origem:** toda leitura nova nasce com fonte, hora e validade (`QualidadeDados` / `QualidadeMovimento`).
4. **Persistência:** filas e históricos no `BancoLocal`; configurações pequenas no SharedPreferences.
5. **IA só explica:** o assistente recebe dados do carro (sem posição nem nome), responde sem prescrever e nunca comanda sistemas.

## Estado da separação
Feita a **fronteira lógica** (perfil, banco local, qualidade dos dados, assistente). Os arquivos ainda estão no pacote raiz e em `obd/`/`ui/`: a divisão física em módulos Gradle (`:nucleo`, `:obd`, `:dados`, `:app`) fica para uma entrega própria, porque mexe em quase todos os imports e só dá para validar com o carro e o CI juntos.
