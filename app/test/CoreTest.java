package io.fpk.manager;

import org.junit.Test;
import static org.junit.Assert.*;

public class CoreTest {
    @Test
    public void missingPathReturnsUnavailable() {
        assertEquals("No disponible", Core.read("/path/that/does/not/exist"));
    }

    @Test
    public void parsesOnlyAggregateCpuStatRow() {
        long[] counters = Core.parseCpuCounters("cpu 100 20 30 40 5 6 7 8");
        assertNotNull(counters);
        assertEquals(216L, counters[0]);
        assertEquals(45L, counters[1]);
        assertNull(Core.parseCpuCounters("cpu0 100 20 30 40 5 6"));
    }

    @Test
    public void rejectsMalformedCpuCounters() {
        assertNull(Core.parseCpuCounters("cpu 10 20 invalid 40 5"));
        assertNull(Core.parseCpuCounters(null));
    }

    @Test
    public void inventoryStatesReadOnlyBehavior() {
        Core.Snapshot snapshot = new Core.Snapshot(
            "5.15.153", "1800 MHz promedio", "No disponible",
            "35.0 °C", "No disponible", "No disponible",
            "No se encontró una interfaz GPU legible",
            false, false, 25, 8
        );
        String report = Core.inventory(snapshot);
        assertTrue(report.contains("Lecturas de solo lectura"));
        assertTrue(report.contains("Interfaz FPK: no detectada"));
    }
}
