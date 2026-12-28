package io.fpk.manager;
import org.junit.Test;
import static org.junit.Assert.*;
public class CoreTest {
    @Test public void missingPathReturnsUnavailable(){assertEquals("No disponible",Core.read("/path/that/does/not/exist"));}
    @Test public void parsesAggregateCpuStatRow(){long[] c=Core.parseCpuCounters("cpu 100 20 30 40 5 6 7 8");assertNotNull(c);assertEquals(216L,c[0]);assertEquals(45L,c[1]);assertNull(Core.parseCpuCounters("cpu0 1 2 3 4 5"));}
    @Test public void rejectsMalformedCounters(){assertNull(Core.parseCpuCounters("cpu 1 2 nope 4 5"));assertNull(Core.parseCpuCounters(null));}
    @Test public void detectsKernelCapabilities(){String caps="api=2\ncpu_profiles=Galaxy S Mode,Gaming Mode,Balanced Mode,Interactive Mode,PowerSave Mode,Undervolt Mode\nundervolt=unsupported_no_validated_voltage_control\n";assertTrue(Core.supportsProfile(caps,"Galaxy S Mode"));assertTrue(Core.supportsProfile(caps,"Undervolt Mode"));assertFalse(Core.supportsProfile(caps,"Unknown"));assertFalse(Core.isUndervoltSupported(caps));}
    @Test public void writeAllowlistExcludesUnsupportedUndervolt(){assertTrue(RootAccess.isKnownProfile("Galaxy S Mode"));assertTrue(RootAccess.isKnownProfile("PowerSave Mode"));assertFalse(RootAccess.isKnownProfile("Undervolt Mode"));assertFalse(RootAccess.isKnownProfile("x' ; reboot"));}
    @Test public void descriptionsDoNotOverpromise(){assertTrue(Core.profileDescription("Undervolt Mode","undervolt=unsupported").contains("No disponible"));assertTrue(Core.profileDescription("Gaming Mode","").contains("Samsung Game Booster"));}
}
