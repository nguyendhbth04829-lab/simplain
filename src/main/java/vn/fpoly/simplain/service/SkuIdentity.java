package vn.fpoly.simplain.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/** Canonical product-variant identity and its deterministic, human-readable SKU representation. */
public final class SkuIdentity {

    private static final int INITIAL_HASH_LENGTH = 10;
    private static final int MAX_SKU_LENGTH = 100;

    private SkuIdentity() {}

    public record AttributeValue(long attributeId, long valueId) {}

    public static String canonical(Long productId, Collection<AttributeValue> selections) {
        if (productId == null || productId <= 0) {
            throw new IllegalArgumentException("A product ID is required to identify a SKU.");
        }
        List<AttributeValue> sorted = new ArrayList<>(selections == null ? List.of() : selections);
        if (sorted.stream().anyMatch(selection -> selection == null
                || selection.attributeId() <= 0 || selection.valueId() <= 0)) {
            throw new IllegalArgumentException("Every selected SKU attribute needs stable catalog IDs.");
        }
        sorted.sort(Comparator.comparingLong(AttributeValue::attributeId)
                .thenComparingLong(AttributeValue::valueId));

        Set<Long> seenAttributes = new HashSet<>();
        StringBuilder key = new StringBuilder("P:").append(productId);
        for (AttributeValue selection : sorted) {
            if (!seenAttributes.add(selection.attributeId())) {
                throw new IllegalArgumentException("A SKU can have only one value per attribute.");
            }
            key.append("|A:").append(selection.attributeId()).append("=V:").append(selection.valueId());
        }
        return key.toString();
    }

    public static String sha256(String canonicalIdentity) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalIdentity.getBytes(StandardCharsets.US_ASCII));
            StringBuilder hex = new StringBuilder(64);
            for (byte value : digest) hex.append(String.format(Locale.ROOT, "%02x", value));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is not available.", impossible);
        }
    }

    public static String generatedSku(String productCode, String identityKey, Predicate<String> available) {
        if (identityKey == null || !identityKey.matches("(?i)[0-9a-f]{64}")) {
            throw new IllegalArgumentException("A full SHA-256 SKU identity key is required.");
        }
        String prefix = slug(productCode);
        if (prefix.isBlank()) prefix = "SKU";
        String hash = identityKey.toUpperCase(Locale.ROOT);
        for (int length = INITIAL_HASH_LENGTH; length <= hash.length(); length += 2) {
            int prefixLength = Math.min(prefix.length(), Math.min(35, MAX_SKU_LENGTH - length - 1));
            String candidate = prefix.substring(0, prefixLength) + "-" + hash.substring(0, length);
            if (available.test(candidate)) return candidate;
        }
        throw new IllegalStateException("Could not generate a unique SKU from its full identity.");
    }

    private static String slug(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace("đ", "d").replace("Đ", "D")
                .toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]+", "");
    }
}
