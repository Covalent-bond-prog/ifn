package com.covalent.ifn.sequence;

final class SequenceBatch {
    static int firstMultiplier(long requested, int perRecipe, int selected, int machineLimit) {
        long copies = selected == 0 ? Math.max(1L, requested / perRecipe) : selected;
        return (int) Math.min(copies, machineLimit);
    }

    static int accepted(int offered, long requested, int space, boolean scripted) {
        if (scripted && requested > space) throw new IllegalArgumentException("E_SEQUENCE_BATCH");
        return Math.min(offered, space);
    }

    private SequenceBatch() {}
}
