package simulator.fs.cpu;

public class ThreadControlBlock {
    private final String threadId;
    private final int parentPid;
    private ProcessState state;

    public ThreadControlBlock(String threadId, int parentPid) {
        this.threadId = threadId;
        this.parentPid = parentPid;
        this.state = ProcessState.PRONTO;
    }

    public String getThreadId() { return threadId; }
    public int getParentPid() { return parentPid; }
    public ProcessState getState() { return state; }
    public void setState(ProcessState state) { this.state = state; }
}