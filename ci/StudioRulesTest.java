package com.tutpro.baresip;

import java.util.List;
import java.util.Random;

public class StudioRulesTest {
    public static void main(String[] args) {
        var registered = List.of("b", "c", "a", "b", "foreign");
        var pool = List.of("a", "b", "c", "offline");
        assert "a".equals(StudioRules.nextIdentity(registered, pool, null));
        assert "b".equals(StudioRules.nextIdentity(registered, pool, "a"));
        assert "c".equals(StudioRules.nextIdentity(registered, pool, "b"));
        assert "a".equals(StudioRules.nextIdentity(registered, pool, "c"));
        assert "c".equals(StudioRules.nextIdentity(List.of("a","c"), pool, "b"));
        assert StudioRules.nextIdentity(List.of("foreign"), pool, "a") == null;
        assert "a".equals(StudioRules.nextIdentity(List.of("a"), pool, "a"));
        String last = "";
        Random rng = new Random(7);
        for (int i = 0; i < 1000; i++) {
            String number = StudioRules.offlineNumber(rng, last);
            assert number.matches("000[0-9]{9}") && !number.equals(last);
            last = number;
        }
        var same = new Random(7);
        var first = StudioRules.offlineNumber(same, "");
        assert !first.equals(StudioRules.offlineNumber(new Random(7), first));
        System.out.println("Pool rotation, eligibility, disconnects, empty and single pools, simulated numbers and retry OK");
    }
}
