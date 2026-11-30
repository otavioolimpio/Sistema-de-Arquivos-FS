package simulator.fs.memory;

import simulator.fs.cpu.ProcessState;
import simulator.fs.cpu.SyscallProfile;

import java.util.ArrayList;
import java.util.List;

public class ProcessControlBlock {
    private final int pid;
    private final String name;
    private final ProcessType type;
    private final int sizeBytes;
    private final List<PageTableEntry> pageTable = new ArrayList<>();

    // Atributos de CPU e Escalonamento (Etapa 5)
    private ProcessState state = ProcessState.PRONTO;
    private int burstTimeMs = 0;
    private int remainingBurstMs = 0;
    private int executedCpuTime = 0;
    private int priority = 2;
    private int arrivalTimeMs = 0;
    private int completionTimeMs = 0;
    private int unblockTimeMs = 0;
    private SyscallProfile syscallProfile = SyscallProfile.none();

    public ProcessControlBlock(int pid, String name, ProcessType type, int sizeBytes) {
        this.pid = pid;
        this.name = name;
        this.type = type;
        this.sizeBytes = sizeBytes;
    }

    public void configureExecutionProfile(int burstTimeMs, int priority, int arrivalTimeMs, SyscallProfile syscall) {
        this.burstTimeMs = burstTimeMs;
        this.remainingBurstMs = burstTimeMs;
        this.executedCpuTime = 0;
        this.priority = priority;
        this.arrivalTimeMs = arrivalTimeMs;
        this.syscallProfile = syscall != null ? syscall : SyscallProfile.none();
    }

    public void resetForScheduling() {
        this.remainingBurstMs = this.burstTimeMs;
        this.executedCpuTime = 0;
        this.completionTimeMs = 0;
        this.unblockTimeMs = 0;
        this.state = ProcessState.PRONTO;
        if (this.syscallProfile != null) {
            this.syscallProfile.reset();
        }
    }

    public void incrementExecutedCpuTime(int ms) {
        this.executedCpuTime += ms;
    }

    public void consumeBurst(int ms) {
        this.remainingBurstMs = Math.max(0, this.remainingBurstMs - ms);
        this.executedCpuTime += ms;
    }

    public int getPid() { return pid; }
    public String getName() { return name; }
    public ProcessType getType() { return type; }
    public int getSizeBytes() { return sizeBytes; }
    public List<PageTableEntry> getPageTable() { return pageTable; }

    public ProcessState getState() { return state; }
    public void setState(ProcessState state) { this.state = state; }
    public int getBurstTimeMs() { return burstTimeMs; }
    public int getRemainingBurstMs() { return remainingBurstMs; }
    public int getExecutedCpuTime() { return executedCpuTime; }
    public int getPriority() { return priority; }
    public int getArrivalTimeMs() { return arrivalTimeMs; }
    public int getCompletionTimeMs() { return completionTimeMs; }
    public void setCompletionTimeMs(int completionTimeMs) { this.completionTimeMs = completionTimeMs; }
    public int getUnblockTimeMs() { return unblockTimeMs; }
    public void setUnblockTimeMs(int unblockTimeMs) { this.unblockTimeMs = unblockTimeMs; }
    public SyscallProfile getSyscallProfile() { return syscallProfile; }
}