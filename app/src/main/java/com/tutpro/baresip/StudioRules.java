package com.tutpro.baresip;

import java.util.Collection;
import java.util.Random;
import java.util.TreeSet;

final class StudioRules {
    private StudioRules() {}

    static String nextIdentity(Collection<String> registered, Collection<String> allowed, String last) {
        TreeSet<String> eligible = new TreeSet<>(registered);
        eligible.retainAll(allowed);
        if (eligible.isEmpty()) return null;
        String next = last == null ? null : eligible.higher(last);
        return next == null ? eligible.first() : next;
    }

    static String offlineNumber(Random random, String previous) {
        String candidate;
        do {
            StringBuilder number = new StringBuilder("000");
            for (int i = 0; i < 9; i++) number.append(random.nextInt(10));
            candidate = number.toString();
        } while (candidate.equals(previous));
        return candidate;
    }
}
