package simulator.fs.cpu;

import java.util.Random;

public class SyscallProfile {
    public enum SyscallMode {
        NONE,
        SCHEDULED,
        RANDOM
    }

    private final SyscallMode mode;
    private final String operation;
    private final int triggerCpuTimeMs;
    private final int blockDurationMs;
    private boolean triggered = false;

    public SyscallProfile(SyscallMode mode, String operation, int triggerCpuTimeMs, int blockDurationMs) {
        this.mode = mode;
        this.operation = operation;
        this.triggerCpuTimeMs = triggerCpuTimeMs;
        this.blockDurationMs = blockDurationMs;
    }

    public static SyscallProfile none() {
        return new SyscallProfile(SyscallMode.NONE, "none", -1, 0);
    }

    public static SyscallProfile parse(String spec) {
        if (spec == null || spec.trim().isEmpty() || spec.equalsIgnoreCase("none")) {
            return none();
        }
        String clean = spec.replace("\"", "").trim();
        if (clean.equalsIgnoreCase("random")) {
            return new SyscallProfile(SyscallMode.RANDOM, "random_io", -1, 3);
        }

        // Formato esperado: "read_disk at 3ms (duration: 4ms)"
        String op = clean.split("\\s+")[0];
        int atMs = extractNumberAfter(clean, "at");
        int durMs = extractNumberAfter(clean, "duration:");
        if (durMs <= 0) durMs = 4;

        return new SyscallProfile(SyscallMode.SCHEDULED, op, atMs, durMs);
    }

    private static int extractNumberAfter(String text, String keyword) {
        int idx = text.toLowerCase().indexOf(keyword.toLowerCase());
        if (idx == -1) return -1;
        String sub = text.substring(idx + keyword.length()).replaceAll("[^0-9]", " ").trim();
        if (sub.isEmpty()) return -1;
        return Integer.parseInt(sub.split("\\s+")[0]);
    }

    public boolean shouldTriggerAt(int executedCpuMs, Random rng) {
        if (triggered || mode == SyscallMode.NONE) return false;
        if (mode == SyscallMode.SCHEDULED && executedCpuMs == triggerCpuTimeMs) {
            triggered = true;
            return true;
        }
        if (mode == SyscallMode.RANDOM && executedCpuMs > 0 && rng.nextInt(100) < 30) {
            triggered = true;
            return true;
        }
        return false;
    }

    public SyscallMode getMode() { return mode; }
    public String getOperation() { return operation; }
    public int getTriggerCpuTimeMs() { return triggerCpuTimeMs; }
    public int getBlockDurationMs() { return blockDurationMs; }
    public boolean isTriggered() { return triggered; }
    public void reset() { this.triggered = false; }

    public String describe() {
        if (mode == SyscallMode.SCHEDULED) {
            return String.format("Agendada para t=%dms (Duração do Bloqueio: %dms)", triggerCpuTimeMs, blockDurationMs);
        }
        if (mode == SyscallMode.RANDOM) {
            return "Evento Aleatório Habilitado";
        }
        return "Nenhuma Syscall agendada";
    }
}