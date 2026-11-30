# Simulador de Sistema Operacional Integrado (VFS, E/S, RAID, Segurança, Memória e CPU)

Simulador de Sistema Operacional desenvolvido em Java para fins educacionais e de análise arquitetural. O projeto integra de ponta a ponta os cinco subsistemas essenciais de um SO moderno: Sistema de Arquivos Virtual (VFS) com alocação indexada por i-node, subsistema de Entrada e Saída (E/S) com escalonamento de braço de disco, tolerância a falhas via RAID 5, camada completa de segurança e integridade, gerenciamento híbrido de memória principal (área reservada contígua + paginação sob demanda com LRU) e escalonamento de CPU por prioridades com Round-Robin, Syscalls e exclusão mútua (Mutex).

---

## Arquitetura e Etapas Implementadas

### Etapa 1: Sistema de Arquivos Virtual (VFS) e Diagnóstico de Disco
* **Estrutura Hierárquica e Navegação:** Criação e gerenciamento de diretórios e arquivos com suporte a caminhos absolutos (`/sistema/logs`) e relativos (`.`, `..`).
* **Operações CRUD:** `mkdir`, `create`, `read_file`, `write_file` e `delete` com liberação imediata de blocos físicos.
* **Alocação Física Indexada (i-node):** Disco dividido em blocos de tamanho fixo (4 KB), utilizando blocos dedicados de metadados (i-node) com ponteiros diretos para os blocos de dados.
* **Diagnóstico de Fragmentação:** Cálculo automático de fragmentação interna (desperdício no último bloco ocupado de cada arquivo), análise de fragmentação externa e verificação da necessidade de compactação.

### Etapa 2: Subsistema de E/S e Redundância (RAID 5)
* **Tradução de Operações de E/S:** Mapeamento de gravações lógicas em requisições físicas de trilhas e blocos no controlador de disco.
* **Escalonamento do Braço de Disco (HDD):** Otimização do deslocamento da cabeça de leitura/escrita por meio do algoritmo **SSTF (Shortest Seek Time First)**, exibindo a sequência de atendimento e o total de trilhas percorridas.
* **Tolerância a Falhas (RAID 5):** Distribuição de blocos de dados (*striping*) entre múltiplos discos físicos, cálculo e rotação de paridade *bitwise* XOR, simulação de falha de unidade física e reconstrução dinâmica dos dados perdidos.

### Etapa 3: Segurança, Controle de Acesso e Integridade
* **Modos de Execução e Privilégios:** Separação entre `MODO_USUARIO` (operações restritas) e `MODO_KERNEL` (`root`, exigido para operações críticas e alocação na área reservada da RAM).
* **Identidade e Autenticação:** Cadastro de múltiplos usuários e grupos (`useradd`, `login`) com armazenamento seguro de senhas via **SHA-256 + salt** aleatório.
* **Controle de Acesso (ACL / Matriz de Permissões):** Permissões octais (`rwx`) para Proprietário, Grupo e Outros em cada nó da árvore (`chmod`, `chown`), com auditoria de tentativas não autorizadas (`logs`).
* **Criptografia em Repouso:** Cifragem de arquivos via **AES-128** (`encrypt_file`) antes da gravação nos blocos físicos do disco.
* **Auditoria de Integridade (Antivírus Simulado):** Varredura recursiva (`antivirus_scan`) que verifica assinaturas maliciosas e valida o hash SHA-256 dos blocos físicos contra o registro oficial do sistema, detectando alterações diretas indevidas (`tamper_disk`).

### Etapa 4: Gerenciamento de Memória Híbrida e Virtual
* **Modelo de Alocação Híbrida:**
  * **Área Estática/Reservada (4 MB):** Espaço contíguo exclusivo para o Núcleo Base do SO e processos críticos (`--type critical`), sem paginação.
  * **Área Dinâmica (Memória Virtual):** Gerenciada por paginação sob demanda em molduras físicas de 4 KB para processos comuns (`--type normal`).
* **Tradução de Endereços:** Conversão de Páginas Lógicas em Molduras Físicas na RAM (`translate_address`).
* **Page Faults, LRU e Swapping:** Substituição de páginas pelo algoritmo **LRU (Least Recently Used)** quando a RAM está cheia, integrando a transferência de páginas removidas ao arquivo `/sistema/swap/pagefile.sys` no disco virtual.
* **Fragmentação e Compactação:** Relatório de fragmentação interna (páginas subutilizadas) e externa (lacunas não contíguas na Área Reservada) com rotina de compactação (`memory_compact --reserved`).

### Etapa 5: Gerenciamento de Processos, Threads, Mutex e Escalonamento de CPU
* **Criação com Perfil de I/O (Syscalls Embutidas):** Definição de nome, *burst time*, prioridade e disparo de Syscalls agendadas (ex.: `read_disk at 3ms (duration: 4ms)`) ou aleatórias (`random`).
* **Ciclo de Vida Completo:** Transições explícitas entre os estados `NOVO -> PRONTO -> EXECUTANDO -> BLOQUEADO -> CONCLUIDO`.
* **Execução Ciclo a Ciclo (`run_simulation`):** Referências dinâmicas a páginas virtuais durante o ciclo de instrução com atualização do histórico LRU e tabela resumida das molduras da RAM.
* **Bloqueio Automático e Concorrência:** Bloqueio automático do processo ao atingir uma Syscall de disco e disputa de regiões críticas por threads concorrentes protegidas por **Mutex** (`Buffer_Video`).
* **Escalonamento Combinado (`Priority_RR`):** Filas de prioridade com preempção por **Round-Robin** (quantum configurável) e relatório final de métricas: Tempo de Espera (WT/AWT), Turnaround Time (TAT/ATT), Trocas de Contexto e Utilização Global da CPU.

---

## Estrutura do Projeto

```text
src/
└── simulator/
    └── fs/
        ├── Main.java                       # CLI interativo integrado e cenários de demonstração
        ├── core/
        │   └── VirtualFileSystem.java      # Motor central (VFS, E/S, RAID, Segurança, Memória e CPU)
        ├── cpu/
        │   ├── CpuScheduler.java           # Escalonador Priority_RR, execução por steps e métricas
        │   ├── MutexLock.java              # Mecanismo de exclusão mútua entre threads
        │   ├── ProcessState.java           # Estados: NOVO, PRONTO, EXECUTANDO, BLOQUEADO, CONCLUIDO
        │   ├── SyscallProfile.java         # Perfil de chamadas de sistema (agendada ou aleatória)
        │   └── ThreadControlBlock.java     # Bloco de controle de thread (TCB)
        ├── disk/
        │   ├── AllocationResult.java       # Resultado da alocação física por i-node
        │   ├── BlockType.java              # Tipos de bloco (LIVRE, INODE, DADO)
        │   ├── DiskBlock.java              # Bloco físico e armazenamento de bytes brutos
        │   └── DiskManager.java            # Gerenciador de blocos e fragmentação de disco
        ├── io/
        │   ├── DiskRequest.java            # Requisição física de trilha no disco
        │   ├── DiskScheduler.java          # Escalonamento de braço de disco (SSTF)
        │   └── SchedulingAlgorithm.java    # Algoritmos de escalonamento de disco
        ├── memory/
        │   ├── FrameEntry.java             # Moldura física na RAM dinâmica (histórico LRU)
        │   ├── MemoryBlock.java          # Partição contígua na Área Reservada (4 MB)
        │   ├── MemoryManager.java          # Alocação híbrida, LRU, swapping e compactação
        │   ├── PageTableEntry.java         # Entrada da Tabela de Páginas do processo
        │   ├── ProcessControlBlock.java    # PCB integrado (Memória + CPU/Escalonamento)
        │   └── ProcessType.java            # Tipos de processo (CRITICAL vs NORMAL)
        ├── raid/
        │   ├── PhysicalDisk.java           # Unidade física de disco no arranjo
        │   ├── RaidController.java         # Controlador RAID 5 com paridade XOR e reconstrução
        │   └── RaidType.java               # Níveis RAID suportados (RAID0, RAID1, RAID5)
        ├── security/
        │   ├── AccessControl.java          # Matriz de permissões rwx (octal) e auditoria
        │   ├── ExecutionMode.java          # Modos MODO_USUARIO e MODO_KERNEL
        │   ├── SecurityManager.java        # Autenticação SHA-256+salt, AES-128 e Antivírus
        │   └── User.java                   # Identidade de usuário e grupo
        └── tree/
            └── FSNode.java                 # Nó da árvore de diretórios com metadados completos