package com.iekcorbar.steamworks;

import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Chunk-PDC text storage that cannot hit Paper's NBT string limit.
 *
 * <p>NBT encodes a STRING with {@code DataOutputStream.writeUTF}, which rejects anything over
 * 65535 encoded bytes. Storing every prop/part of a chunk in ONE string therefore silently
 * fails to save as soon as that chunk gets busy (Paper logs "Failed to write NBT String"), and
 * after a restart the barrier blocks are still there but the plugin no longer knows the props.
 * This splits the text into small numbered parts and keeps the old single string readable, so
 * existing worlds migrate the next time the chunk is saved.</p>
 */
final class PdcText {
    // Way below 65535: even modified UTF-8 (up to 6 bytes per code point) stays far from the cap.
    private static final int MAX_BYTES = 16000;

    private PdcText() { }

    private static NamespacedKey countKey(NamespacedKey key) {
        return new NamespacedKey(key.getNamespace(), key.getKey() + "_parts");
    }

    private static NamespacedKey partKey(NamespacedKey key, int i) {
        return new NamespacedKey(key.getNamespace(), key.getKey() + "_part" + i);
    }

    /** Reads either the new parts or the legacy single string from an older chunk. */
    static String read(Chunk chunk, NamespacedKey key) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        Integer n = pdc.get(countKey(key), PersistentDataType.INTEGER);
        if (n == null || n < 1) return pdc.get(key, PersistentDataType.STRING);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            String part = pdc.get(partKey(key, i), PersistentDataType.STRING);
            if (part == null) return pdc.get(key, PersistentDataType.STRING); // incomplete: fall back
            sb.append(part);
        }
        return sb.toString();
    }

    /** Writes the text in safe pieces; an empty text clears both new parts and the legacy key. */
    static void write(Chunk chunk, NamespacedKey key, String data) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        Integer previous = pdc.get(countKey(key), PersistentDataType.INTEGER);
        if (data == null || data.isEmpty()) {
            for (int i = 0; i < (previous == null ? 0 : previous); i++) pdc.remove(partKey(key, i));
            pdc.remove(countKey(key));
            pdc.remove(key);
            return;
        }
        int from = 0, part = 0;
        while (from < data.length()) {
            int to = pieceEnd(data, from);
            pdc.set(partKey(key, part), PersistentDataType.STRING, data.substring(from, to));
            from = to;
            part++;
        }
        if (previous != null) for (int i = part; i < previous; i++) pdc.remove(partKey(key, i));
        pdc.set(countKey(key), PersistentDataType.INTEGER, part);
        pdc.remove(key); // migrate a legacy single string away
    }

    /** End of the next piece, never splitting a code point, with a conservative UTF-8 bound. */
    private static int pieceEnd(String s, int from) {
        int bytes = 0, i = from;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            int width = cp <= 0x7FF ? 2 : cp <= 0xFFFF ? 3 : 6;
            if (bytes + width > MAX_BYTES && i > from) break;
            bytes += width;
            i += Character.charCount(cp);
        }
        return i;
    }
}
