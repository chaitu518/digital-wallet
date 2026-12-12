package com.naga.wallet.util;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RequestHasherTest {

    @Test
    void sameBodySameHash_differentBodyDifferentHash() {
        String a = RequestHasher.sha256("{\"amount\":50000}");
        String b = RequestHasher.sha256("{\"amount\":50000}");
        String c = RequestHasher.sha256("{\"amount\":50001}");

        assertEquals(64, a.length());
        assertEquals(a, b);
        assertNotEquals(a, c);
    }
}