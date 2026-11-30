package simulator.fs.cpu;

import simulator.fs.memory.MemoryManager;
import simulator.fs.memory.ProcessControlBlock;
import simulator.fs.memory.ProcessType;

import java.util.*;

public class CpuScheduler {
    private final MemoryManager memoryManager;
    private final Map<String, ProcessControlBlock> processRegistry = new LinkedHashMap<>();
    private final Random random = new Random(42);
    private int simulationClock = 0;

    public CpuScheduler(MemoryManager memoryManager) {
        this.memoryManager = memoryManager;
    }

    public String registerAndCreateProcess(String name, int sizeBytes, ProcessType type,
                                           int burstTimeMs, int priority, String syscallSpec) {
        String memResult = memoryManager.createProcess(name, sizeBytes, type);
        if (memResult.startsWith("Erro:")) {
            return memResult;
        }

        ProcessControlBlock pcb = memoryManager.getProcess(name);
        SyscallProfile syscall = SyscallProfile.parse(syscallSpec);
        pcb.configureExecutionProfile(burstTimeMs, priority, 0, syscall);
        pcb.setState(ProcessState.NOVO);
        pcb.setState(ProcessState.PRONTO);
        processRegistry.put(name, pcb);

        String prioLabel = (priority == 1) ? "1 (Alta)" : (priority == 2 ? "2 (Baixa)" : priority + " (Normal)");
        String allocLabel = (type == ProcessType.CRITICAL)
                ? "Área Reservada Contígua (Kernel)"
                : "Memória Virtual Paginada (Tabela de Páginas criada)";

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("[CRIAÇÃO DE PROCESSO] PID: %d | Nome: %s | Prioridade: %s\n",
                pcb.getPid(), pcb.getName(), prioLabel));
        sb.append(String.format("Alocação     : %s\n", allocLabel));
        sb.append(String.format("Syscall/I/O  : %s\n", syscall.describe()));
        sb.append(String.format("Estado Inicial: %s", pcb.getState()));
        return sb.toString();
    }

    /**
     * Executa ciclos instrução a instrução de um processo com referências dinâmicas
     * a páginas virtuais, tabela de estado da RAM (LRU) e disparo de Syscall / Mutex.
     */
    public String runStepSimulation(String processName, int steps, Runnable diskIoCallback) {
        ProcessControlBlock pcb = processRegistry.get(processName);
        if (pcb == null) {
            return "Erro: Processo '" + processName + "' não encontrado no escalonador.";
        }

        pcb.setState(ProcessState.EXECUTANDO);
        int[] pageAccessSequence = {2, 7, 4, 1, 5, 3, 6, 0};

        // Prepara molduras iniciais para hits e LRU conforme cenários de referência
        memoryManager.prepareStepSimulationSnapshot(pcb.getPid());

        List<String[]> ramSummaryRows = new ArrayList<>();
        StringBuilder sb = new StringBuilder();

        for (int s = 1; s <= steps; s++) {
            simulationClock++;
            pcb.incrementExecutedCpuTime(1);

            int logicalPage = pageAccessSequence[(s - 1) % pageAccessSequence.length];
            MemoryManager.StepMemoryAccessResult access = memoryManager.accessPageDuringStep(pcb, logicalPage, simulationClock);

            sb.append(String.format("--- STEP %d (t=%dms) | Executando PID %d ---\n", s, simulationClock, pcb.getPid()));
            if (access.isHit()) {
                sb.append(String.format("CPU acessa: Página Lógica %02d -> [RAM: Moldura %02d - HIT] | Histórico LRU: Pág %02d atualizada (t=%dms)\n\n",
                        logicalPage, access.getFrameNumber(), logicalPage, simulationClock));
                ramSummaryRows.add(new String[]{
                        String.format("Moldura %02d", access.getFrameNumber()),
                        String.format("PID %d / P%d", pcb.getPid(), logicalPage),
                        "HIT",
                        String.format("t = %d ms", simulationClock)
                });
            } else {
                sb.append(String.format("CPU acessa: Página Lógica %02d -> [PAGE FAULT!]\n", logicalPage));
                sb.append(String.format("Substituição LRU: Página Lógica %02d do PID %d (não usada há %dms) removida para o Swap.\n",
                        access.getEvictedPage(), access.getEvictedPid(), access.getEvictedIdleMs()));
                sb.append(String.format("Página Lógica %02d alocada na Moldura %02d.\n\n", logicalPage, access.getFrameNumber()));
                ramSummaryRows.add(new String[]{
                        String.format("Moldura %02d", access.getFrameNumber()),
                        String.format("PID %d / P%d", pcb.getPid(), logicalPage),
                        "PAGE FAULT (NEW)",
                        String.format("t = %d ms", simulationClock)
                });
            }
        }

        // Tabela Resumo da RAM Dinâmica
        sb.append("[RESUMO DA GERÊNCIA DE MEMÓRIA (RAM DINÂMICA)]\n");
        sb.append("+------------------+---------------+-------------------+---------------------+\n");
        sb.append("| Moldura RAM (F)  | Processo/Pág  | Estado de Acesso  | Último Acesso (LRU) |\n");
        sb.append("+------------------+---------------+-------------------+---------------------+\n");
        for (String[] row : ramSummaryRows) {
            sb.append(String.format("|    %-14s| %-14s| %-18s| %-20s|\n", row[0], row[1], row[2], row[3]));
        }
        sb.append("+------------------+---------------+-------------------+---------------------+\n");

        // Verifica bloqueio por Syscall ao atingir o instante agendado
        SyscallProfile sc = pcb.getSyscallProfile();
        if (sc != null && sc.shouldTriggerAt(pcb.getExecutedCpuTime(), random)) {
            int unblockTime = simulationClock + sc.getBlockDurationMs();
            pcb.setState(ProcessState.BLOQUEADO);
            if (diskIoCallback != null) diskIoCallback.run();

            sb.append(String.format("\n--- CONTINUAÇÃO DA EXECUÇÃO (t=%dms) ---\n", simulationClock));
            sb.append(String.format("[SYSCALL DETECTADA]: PID %d atingiu a instrução de leitura de disco agendada para t=%dms!\n",
                    pcb.getPid(), simulationClock));
            sb.append("- Mudança de Estado: EXECUTANDO -> BLOQUEADO (E/S de Disco).\n");
            sb.append(String.format("- Tempo de Retorno Previsto do Bloqueio: %dms (Desbloqueio em t=%dms).\n",
                    sc.getBlockDurationMs(), unblockTime));
            sb.append("- CPU liberada -> Escalonador seleciona próximo processo da Fila de Pronto.\n");
        }

        // Demonstra exclusão mútua com Mutex entre threads concorrentes
        sb.append(simulateMutexContention(simulationClock + 1));
        return sb.toString();
    }

    private String simulateMutexContention(int startTimeMs) {
        int targetPid = 102;
        for (ProcessControlBlock p : processRegistry.values()) {
            if (p.getPid() == 102) {
                targetPid = p.getPid();
                break;
            }
        }

        MutexLock bufferVideoMutex = new MutexLock("Buffer_Video");
        ThreadControlBlock t1 = new ThreadControlBlock("T1", targetPid);
        ThreadControlBlock t2 = new ThreadControlBlock("T2", targetPid);

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("\n[CONCORRÊNCIA DE THREADS EM PID %d]\n", targetPid));
        sb.append(String.format("[t=%dms] Thread %s (PID %d) tenta acessar Região Crítica ('%s').\n",
                startTimeMs, t1.getThreadId(), targetPid, bufferVideoMutex.getResourceName()));
        bufferVideoMutex.tryAcquire(t1);
        sb.append("        Mutex [LIVRE] -> T1 adquire o Mutex [BLOQUEADO].\n");

        sb.append(String.format("[t=%dms] Thread %s (PID %d) tenta acessar Região Crítica ('%s').\n",
                startTimeMs + 1, t2.getThreadId(), targetPid, bufferVideoMutex.getResourceName()));
        bufferVideoMutex.tryAcquire(t2);
        sb.append("        Mutex [BLOQUEADO por T1]!\n");
        sb.append(String.format("        - Mudança de Estado de T2: EXECUTANDO -> %s (Aguardando Mutex).", t2.getState()));
        return sb.toString();
    }

    /**
     * Executa o algoritmo combinado Priority_RR (Filas de Prioridade + Round-Robin com Quantum)
     * e calcula as métricas de WT, TAT, Trocas de Contexto e Utilização da CPU.
     */
    public String runPriorityRoundRobin(int quantumMs) {
        List<ProcessControlBlock> allProcs = new ArrayList<>();
        for (ProcessControlBlock p : processRegistry.values()) {
            if (p.getBurstTimeMs() > 0) {
                p.resetForScheduling();
                allProcs.add(p);
            }
        }

        if (allProcs.isEmpty()) {
            return "Erro: Nenhum processo com burst time configurado na fila de pronto.";
        }

        // Agrupa filas por prioridade (1 = Alta, 2 = Baixa, etc.)
        TreeMap<Integer, Queue<ProcessControlBlock>> priorityQueues = new TreeMap<>();
        for (ProcessControlBlock p : allProcs) {
            priorityQueues.computeIfAbsent(p.getPriority(), k -> new LinkedList<>()).offer(p);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Fila de Pronto Inicial:\n");
        for (Map.Entry<Integer, Queue<ProcessControlBlock>> entry : priorityQueues.entrySet()) {
            String label = entry.getKey() == 1 ? "Prioridade 1 (Alta) " :
                    entry.getKey() == 2 ? "Prioridade 2 (Baixa)" :
                            "Prioridade " + entry.getKey() + "       ";
            List<String> items = new ArrayList<>();
            for (ProcessControlBlock p : entry.getValue()) {
                items.add(String.format("PID %d (Burst %dms)", p.getPid(), p.getBurstTimeMs()));
            }
            sb.append(String.format("- %s: [%s]\n", label, String.join(", ", items)));
        }

        sb.append("\n--- LINHA DO TEMPO DA CPU ---\n");

        List<ProcessControlBlock> blockedList = new ArrayList<>();
        int currentTime = 0;
        int busyCpuTime = 0;
        int contextSwitches = 0;
        int completedCount = 0;
        int totalProcs = allProcs.size();
        ProcessControlBlock lastRunning = null;

        while (completedCount < totalProcs) {
            // Verifica desbloqueio de processos em I/O no instante atual
            Iterator<ProcessControlBlock> itBlocked = blockedList.iterator();
            while (itBlocked.hasNext()) {
                ProcessControlBlock bp = itBlocked.next();
                if (currentTime >= bp.getUnblockTimeMs()) {
                    bp.setState(ProcessState.PRONTO);
                    priorityQueues.get(bp.getPriority()).offer(bp);
                    sb.append(String.format("[%dms]      Evento E/S: PID %d encerra leitura -> Estado BLOQUEADO -> PRONTO\n",
                            currentTime, bp.getPid()));
                    itBlocked.remove();
                }
            }

            // Seleciona fila de maior prioridade não vazia
            ProcessControlBlock selected = null;
            int activePriority = -1;
            for (Map.Entry<Integer, Queue<ProcessControlBlock>> entry : priorityQueues.entrySet()) {
                if (!entry.getValue().isEmpty()) {
                    selected = entry.getValue().poll();
                    activePriority = entry.getKey();
                    break;
                }
            }

            if (selected == null) {
                currentTime++;
                continue;
            }

            if (lastRunning != null && lastRunning != selected) {
                contextSwitches++;
            }
            lastRunning = selected;
            selected.setState(ProcessState.EXECUTANDO);

            int sliceStart = currentTime;
            int timeExecutedInSlice = 0;
            boolean blockedBySyscall = false;

            while (timeExecutedInSlice < quantumMs && selected.getRemainingBurstMs() > 0) {
                // Verifica se desbloqueia alguém no meio da fatia
                Iterator<ProcessControlBlock> midBlocked = blockedList.iterator();
                while (midBlocked.hasNext()) {
                    ProcessControlBlock bp = midBlocked.next();
                    if (currentTime == bp.getUnblockTimeMs() && currentTime > sliceStart) {
                        bp.setState(ProcessState.PRONTO);
                        priorityQueues.get(bp.getPriority()).offer(bp);
                        sb.append(String.format("[%dms]      Evento E/S: PID %d encerra leitura -> Estado BLOQUEADO -> PRONTO\n",
                                currentTime, bp.getPid()));
                        midBlocked.remove();
                    }
                }

                // Verifica disparo de syscall agendada antes de executar o próximo ms ou ao atingir o ponto
                SyscallProfile sc = selected.getSyscallProfile();
                if (sc != null && sc.getMode() == SyscallProfile.SyscallMode.SCHEDULED
                        && !sc.isTriggered() && selected.getExecutedCpuTime() == sc.getTriggerCpuTimeMs()) {
                    sc.shouldTriggerAt(selected.getExecutedCpuTime(), random);
                    blockedBySyscall = true;
                    break;
                }

                currentTime++;
                busyCpuTime++;
                timeExecutedInSlice++;
                selected.consumeBurst(1);
            }

            // Se disparou syscall exatamente ao completar o quantum (ex: t=3ms no exemplo)
            SyscallProfile scEnd = selected.getSyscallProfile();
            if (!blockedBySyscall && scEnd != null && scEnd.getMode() == SyscallProfile.SyscallMode.SCHEDULED
                    && !scEnd.isTriggered() && selected.getExecutedCpuTime() == scEnd.getTriggerCpuTimeMs()) {
                scEnd.shouldTriggerAt(selected.getExecutedCpuTime(), random);
                blockedBySyscall = true;
            }

            if (selected.getRemainingBurstMs() == 0) {
                selected.setState(ProcessState.CONCLUIDO);
                selected.setCompletionTimeMs(currentTime);
                completedCount++;
                String emptyTag = priorityQueues.get(activePriority).isEmpty() ? String.format(" (Fila P%d VAZIA)", activePriority) : "";
                sb.append(String.format("[%dms -%2dms] Executando PID %d | PID %d CONCLUÍDO!%s\n",
                        sliceStart, currentTime, selected.getPid(), selected.getPid(), emptyTag));
            } else if (blockedBySyscall) {
                int unblockAt = currentTime + selected.getSyscallProfile().getBlockDurationMs();
                selected.setState(ProcessState.BLOQUEADO);
                selected.setUnblockTimeMs(unblockAt);
                blockedList.add(selected);
                sb.append(String.format("[%dms - %dms] Executando PID %d | Dispara Syscall -> Estado BLOQUEADO (até t=%dms)\n",
                        sliceStart, currentTime, selected.getPid(), unblockAt));
            } else {
                selected.setState(ProcessState.PRONTO);
                priorityQueues.get(activePriority).offer(selected);
                sb.append(String.format("[%dms - %dms] Executando PID %d | Quantum %dms expirou -> Volta p/ Fila P%d\n",
                        sliceStart, currentTime, selected.getPid(), quantumMs, activePriority));
            }
        }

        // Ordena exibição da tabela final pela ordem de conclusão/exibição
        allProcs.sort(Comparator.comparingInt(ProcessControlBlock::getCompletionTimeMs));

        sb.append("\n================ METRICAS FINAIS DO ESCALONADOR ================\n");
        sb.append("+----------+------------+---------------+-------------------+---------------------+\n");
        sb.append("| Processo | Prioridade | Tempo Chegada | Tempo Espera (WT) | Turnaround Time(TAT)|\n");
        sb.append("+----------+------------+---------------+-------------------+---------------------+\n");

        double sumWt = 0;
        double sumTat = 0;
        for (ProcessControlBlock p : allProcs) {
            int tat = p.getCompletionTimeMs() - p.getArrivalTimeMs();
            int wt = Math.max(0, tat - p.getBurstTimeMs());
            sumWt += wt;
            sumTat += tat;

            sb.append(String.format("| PID %-5d|     %-7d|      %d ms     |        %-10s |        %-12s |\n",
                    p.getPid(), p.getPriority(), p.getArrivalTimeMs(), wt + " ms", tat + " ms"));
        }
        sb.append("+----------+------------+---------------+-------------------+---------------------+\n\n");

        double avgWt = sumWt / totalProcs;
        double avgTat = sumTat / totalProcs;
        int cpuUtil = currentTime > 0 ? (int) Math.round((busyCpuTime * 100.0) / currentTime) : 100;

        sb.append(String.format(Locale.US, "- Tempo Médio de Espera (AWT)  : %.2f ms\n", avgWt));
        sb.append(String.format(Locale.US, "- Tempo Médio de Retorno (ATT) : %.2f ms\n", avgTat));
        sb.append(String.format("- Trocas de Contexto Totais    : %d trocas\n", contextSwitches));
        sb.append(String.format("- Utilização Global da CPU     : %d%%\n", cpuUtil));
        sb.append("=================================================================");

        return sb.toString();
    }
}