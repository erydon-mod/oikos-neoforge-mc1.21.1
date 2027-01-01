package com.oliver.oikos.client;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;

/** Adapt only our bundled default. Lithotheca owns all file imports and their validation. */
public final class CatalogueDefaults {
    private CatalogueDefaults() {}

    public static Object read(Class<?> profile, byte[] bytes) throws ReflectiveOperationException {
        var reader = profile.getDeclaredMethod("read", byte[].class);
        reader.setAccessible(true);

        // Lithotheca 1.0.2 for 1.21.1 still uses the 1.20.1 schema marker.
        // A corrected reader must receive the 1.21.1 resource unchanged.
        if ("1.20.1".equals(versionMarker(profile))) {
            var data = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (data.get("schemaVersion").getAsInt() == 1 && "oikos".equals(data.get("modId").getAsString())
                    && "1.21.1".equals(data.get("minecraftVersion").getAsString())) {
                data.addProperty("minecraftVersion", "1.20.1");
                bytes = data.toString().getBytes(StandardCharsets.UTF_8);
            }
        }
        return reader.invoke(null, bytes);
    }

    private static Object versionMarker(Class<?> profile) throws IllegalAccessException {
        try {
            var field = profile.getDeclaredField("MINECRAFT_VERSION");
            field.setAccessible(true);
            return field.get(null);
        } catch (NoSuchFieldException absent) {
            // Readers that drop the constant still get the unmodified resource.
            return null;
        }
    }
}
