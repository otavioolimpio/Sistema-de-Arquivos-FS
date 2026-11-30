package simulator.fs.cpu;

import java.util.LinkedList;
import java.util.Queue;

public class MutexLock {
    private final String resourceName;
    private boolean locked = false;
    private ThreadControlBlock owner = null;
    private final Queue<ThreadControlBlock> waitQueue = new LinkedList<>();

    public MutexLock(String resourceName) {
        this.resourceName = resourceName;
    }

    public boolean tryAcquire(ThreadControlBlock thread) {
        if (!locked) {
            locked = true;
            owner = thread;
            thread.setState(ProcessState.EXECUTANDO);
            return true;
        } else {
            thread.setState(ProcessState.BLOQUEADO);
            waitQueue.offer(thread);
            return false;
        }
    }

    public ThreadControlBlock release() {
        if (!waitQueue.isEmpty()) {
            ThreadControlBlock next = waitQueue.poll();
            owner = next;
            next.setState(ProcessState.PRONTO);
            return next;
        }
        locked = false;
        owner = null;
        return null;
    }

    public String getResourceName() { return resourceName; }
    public boolean isLocked() { return locked; }
    public ThreadControlBlock getOwner() { return owner; }
}