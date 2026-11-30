package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SkuIdentityTest {

    @Test
    void canonicalIdentityIsSortedByStableAttributeIdAndChangesWithSelectedValues() {
        var material = new SkuIdentity.AttributeValue(30L, 301L);
        var color = new SkuIdentity.AttributeValue(10L, 101L);
        var size = new SkuIdentity.AttributeValue(20L, 201L);

        String inUiOrder = SkuIdentity.canonical(7L, List.of(material, color, size));
        String reverseOrder = SkuIdentity.canonical(7L, List.of(size, material, color));
        String otherMaterial = SkuIdentity.canonical(7L, List.of(color, size,
                new SkuIdentity.AttributeValue(30L, 302L)));

        assertEquals("P:7|A:10=V:101|A:20=V:201|A:30=V:301", inUiOrder);
        assertEquals(inUiOrder, reverseOrder);
        assertNotEquals(inUiOrder, otherMaterial);
        String withoutOptional = SkuIdentity.canonical(7L, List.of(color, size));
        assertNotEquals(inUiOrder, withoutOptional);
        assertEquals(withoutOptional, SkuIdentity.canonical(7L, List.of(size, color)));
    }

    @Test
    void generatedSkuIsCompactDeterministicAndExtendsHashForARealCodeCollision() {
        String identity = SkuIdentity.sha256(SkuIdentity.canonical(7L,
                List.of(new SkuIdentity.AttributeValue(10L, 101L))));
        String first = SkuIdentity.generatedSku("SP-ÁO-01", identity, ignored -> true);
        String repeated = SkuIdentity.generatedSku("SP-ÁO-01", identity, ignored -> true);
        AtomicInteger checks = new AtomicInteger();
        String extended = SkuIdentity.generatedSku("SP-ÁO-01", identity, ignored -> checks.incrementAndGet() > 1);

        assertEquals(first, repeated);
        assertTrue(first.startsWith("SPAO01-"));
        assertEquals(17, first.length());
        assertTrue(extended.length() <= 100);
        assertEquals(19, extended.length());
        assertTrue(extended.endsWith(identity.substring(0, 12).toUpperCase()));
        assertEquals(2, checks.get());
    }

    @Test
    void rejectsAmbiguousAttributePairsAndMissingStableIds() {
        assertThrows(IllegalArgumentException.class, () -> SkuIdentity.canonical(1L, List.of(
                new SkuIdentity.AttributeValue(10L, 100L),
                new SkuIdentity.AttributeValue(10L, 101L))));
        assertThrows(IllegalArgumentException.class, () -> SkuIdentity.canonical(1L,
                List.of(new SkuIdentity.AttributeValue(10L, 0L))));
    }
}
