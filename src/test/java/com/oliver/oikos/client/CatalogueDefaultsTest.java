package com.oliver.oikos.client;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CatalogueDefaultsTest {
    private static class Legacy {
        static final String MINECRAFT_VERSION = "1.20.1";
        static byte[] read(byte[] data) { return data; }
    }

    private static class Current {
        static final String MINECRAFT_VERSION = "1.21.1";
        static byte[] read(byte[] data) { return data; }
    }

    @Test void adaptsOnlyTheLegacyInterchangeHeaderAndPreservesAllSearchTerms() throws Exception {
        try (var in = getClass().getResourceAsStream("/assets/oikos/lithotheca.json")) {
            assertNotNull(in);
            byte[] original = in.readAllBytes();
            byte[] adapted = (byte[]) CatalogueDefaults.read(Legacy.class, original);
            var source = JsonParser.parseString(new String(original, StandardCharsets.UTF_8)).getAsJsonObject();
            var legacy = JsonParser.parseString(new String(adapted, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(386, source.getAsJsonArray("entries").size());
            assertEquals("1.21.1", source.get("minecraftVersion").getAsString());
            source.addProperty("minecraftVersion", "1.20.1");
            assertEquals(source, legacy);
            assertSame(original, CatalogueDefaults.read(Current.class, original));
        }
    }
}
