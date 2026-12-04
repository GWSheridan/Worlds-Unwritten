package com.gwsheridan.worldsunwritten.config;

import com.gwsheridan.worldsunwritten.api.CellLayout;
import com.gwsheridan.worldsunwritten.api.CellLayout.Cell;
import com.gwsheridan.worldsunwritten.cells.*;
import com.gwsheridan.worldsunwritten.worldgen.CellGenerator.Key;
import java.nio.file.*;
import java.util.*;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CellProgressionTest {
    @TempDir Path directory;

    @Test void branchChoicesPayOnceAndLeaveTheOtherRewardCellReserved() throws Exception {
        var east = new Cell(1, 0);
        var west = new Cell(-1, 0);
        var pledge = new GrowthRules.Goal("pledge", "Sign up", GrowthRules.Trigger.SIGNAL,
                Identifier.parse("pack:pledge"), List.of(), false, List.of(), 3);
        var ridge = new GrowthRules.Goal("ridge", "Ridge", GrowthRules.Trigger.BRANCH_CHOICE,
                Identifier.parse("worldsunwritten:route/ridge"), List.of("pledge"), false, List.of(east), 1);
        var grove = new GrowthRules.Goal("grove", "Grove", GrowthRules.Trigger.BRANCH_CHOICE,
                Identifier.parse("worldsunwritten:route/grove"), List.of("pledge"), false, List.of(west), 1);
        var rules = new GrowthRules(GrowthRules.Scope.SHARED, 4, 4, 4096, true, List.of(pledge, ridge, grove));
        var file = directory.resolve("branches.json");
        var ledger = new CellLedger(file, layout, rules, "branches", true);
        assertThrows(IllegalArgumentException.class, () -> ledger.chooseBranch(0, "ridge"));
        ledger.observe(0, pledge.trigger(), pledge.source().toString());
        assertThrows(IllegalArgumentException.class, () -> ledger.choose(0, east));
        assertThrows(IllegalArgumentException.class, () -> ledger.observe(0, ridge.trigger(), ridge.source().toString()));
        ledger.chooseBranch(0, "ridge");
        assertEquals(4, ledger.credits(0));
        assertEquals(CellLedger.Status.QUEUED, ledger.status(new Key(0, east)));
        var reopened = new CellLedger(file, layout, rules, "branches", false);
        assertTrue(reopened.completed(0).contains("ridge"));
        assertThrows(IllegalArgumentException.class, () -> reopened.chooseBranch(0, "grove"));
        assertFalse(reopened.frontier(0).contains(west));
        assertNull(reopened.status(new Key(0, west)));
    }
    private final CellLayout layout=new CellLayout(CellLayout.Shape.SQUARE,16,0,0);
    private GrowthRules.Goal goal(String id,String source,List<String> requires,boolean any,int credits){return new GrowthRules.Goal(id,id,GrowthRules.Trigger.SIGNAL,Identifier.parse("pack:"+source),requires,any,List.of(),credits);}
    private GrowthRules rules(List<GrowthRules.Goal> goals,boolean choice){return new GrowthRules(GrowthRules.Scope.PLAYER,4,8,4096,choice,goals);}
    @Test void rewardsWaitForPrerequisitesAndPayOnceAcrossRestarts()throws Exception{
        var rules=rules(List.of(goal("start","start",List.of(),false,1),goal("tools","tools",List.of("start"),false,2)),false);assertTrue(rules.validate().isSuccess());
        var path=directory.resolve("progress.json");var ledger=new CellLedger(path,layout,rules,"pin",true);int slot=ledger.claim("player:one");
        assertEquals(List.of(),ledger.observe(slot,GrowthRules.Trigger.SIGNAL,"pack:tools"));assertEquals(2,ledger.cells().size());
        assertEquals(List.of("start","tools"),ledger.observe(slot,GrowthRules.Trigger.SIGNAL,"pack:start"));assertEquals(0,ledger.credits(slot));assertEquals(5,ledger.cells().size());
        var reopened=new CellLedger(path,layout,rules,"pin",false);assertEquals(slot,reopened.claim("player:one"));assertEquals(List.of(),reopened.observe(slot,GrowthRules.Trigger.SIGNAL,"pack:start"));assertEquals(5,reopened.cells().size());assertEquals(Set.of("start","tools"),reopened.completed(slot));
    }
    @Test void independentOwnersDoNotShareRewardsAndChoiceSpendsOneCredit()throws Exception{
        var rules=rules(List.of(goal("start","start",List.of(),false,2)),true);var ledger=new CellLedger(directory.resolve("progress.json"),layout,rules,"pin",true);int a=ledger.claim("team:red"),b=ledger.claim("team:blue");assertNotEquals(a,b);
        ledger.observe(a,GrowthRules.Trigger.SIGNAL,"pack:start");assertEquals(2,ledger.credits(a));assertEquals(0,ledger.credits(b));var cell=new Cell(1,0);ledger.choose(a,cell);assertEquals(1,ledger.credits(a));assertEquals(CellLedger.Status.QUEUED,ledger.status(new Key(a,cell)));assertNull(ledger.status(new Key(b,cell)));assertThrows(IllegalArgumentException.class,()->ledger.choose(a,cell));assertEquals(1,ledger.credits(a));
    }
    @Test void interruptedTransitionsAndConflictsSurviveAndCannotBeResetAsNew()throws Exception{
        var rules=rules(List.of(),false);var path=directory.resolve("progress.json");var ledger=new CellLedger(path,layout,rules,"pin",true);var key=new Key(0,new Cell(1,0));ledger.queue(key);ledger.transition(key,CellLedger.Status.QUEUED,CellLedger.Status.APPLYING);
        ledger=new CellLedger(path,layout,rules,"pin",false);assertEquals(CellLedger.Status.APPLYING,ledger.status(key));ledger.transition(key,CellLedger.Status.APPLYING,CellLedger.Status.CONFLICT);ledger.retry(key);assertEquals(CellLedger.Status.APPLYING,ledger.status(key));assertThrows(java.io.IOException.class,()->new CellLedger(path,layout,rules,"other pin",true));Files.delete(path);assertThrows(java.io.IOException.class,()->new CellLedger(path,layout,rules,"pin",false));
    }
    @Test void objectiveGraphRejectsCyclesAndMissingPrerequisites(){assertTrue(rules(List.of(goal("a","a",List.of("b"),false,1),goal("b","b",List.of("a"),false,1)),false).validate().error().isPresent());assertTrue(rules(List.of(goal("a","a",List.of("absent"),false,1)),false).validate().error().isPresent());assertTrue(goal("a","a",List.of("b","c"),true,1).prerequisites(Set.of("c")));assertFalse(goal("a","a",List.of("b","c"),false,1).prerequisites(Set.of("c")));}
    @Test void reassignmentPreservesOldTerritoriesInsteadOfRecyclingThem()throws Exception{
        var rules=rules(List.of(),false);var path=directory.resolve("progress.json");var ledger=new CellLedger(path,layout,rules,"pin",true);assertEquals(1,ledger.claim("player:first"));ledger.reassign("player:first",3);assertEquals(2,ledger.claim("player:second"));assertEquals(4,ledger.claim("player:third"));assertNotNull(ledger.status(new Key(1,Cell.ORIGIN)));assertThrows(IllegalArgumentException.class,()->ledger.reassign("player:second",3));
        var reopened=new CellLedger(path,layout,rules,"pin",false);assertEquals(3,reopened.assigned("player:first"));assertEquals(5,reopened.claim("player:fourth"));
    }
    @Test void pendingOrderAndReadOnlyViewsSurviveReopening()throws Exception{
        var rules=rules(List.of(),false);var path=directory.resolve("progress.json");var ledger=new CellLedger(path,layout,rules,"pin",true);var first=new Key(0,new Cell(2,0));var second=new Key(0,new Cell(-1,0));ledger.queue(first);ledger.queue(second);var bytes=Files.readAllBytes(path);assertEquals(List.of(first,second),ledger.pending());assertTrue(ledger.completed(7).isEmpty());assertEquals(0,ledger.credits(7));assertArrayEquals(bytes,Files.readAllBytes(path));assertThrows(UnsupportedOperationException.class,()->ledger.cells().clear());
        var reopened=new CellLedger(path,layout,rules,"pin",false);assertEquals(List.of(first,second),reopened.pending());assertEquals(3,reopened.territoryCells(0).size());reopened.transition(first,CellLedger.Status.QUEUED,CellLedger.Status.APPLYING);reopened.transition(first,CellLedger.Status.APPLYING,CellLedger.Status.READY);assertEquals(List.of(second),reopened.pending());assertTrue(reopened.ready().contains(first));
    }

    @Test void rehearsalCheckpointsRecognizeVisitObjectivesAndRejectUnknownIds() {
        var visit = new GrowthRules.Goal("nether", "Visit the Nether", GrowthRules.Trigger.DIMENSION_VISIT,
                Identifier.parse("minecraft:the_nether"), List.of("start"), false, List.of(new Cell(1, 0)), 2);
        var progression = rules(List.of(goal("start", "start", List.of(), false, 1), visit), true);
        assertEquals(List.of("nether", "start"), CampaignRehearsal.checkpoint(progression, " start nether start "));
        assertThrows(IllegalArgumentException.class, () -> CampaignRehearsal.checkpoint(progression, "nether missing"));
    }
}
