package pl.twojserwer.dcgate;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Storage {
    private static final char GLYPH_START = '\uE000';
    private static final char GLYPH_END = '\uF8FF';

    private final File file;
    private final Map<UUID, String> discordIds = new ConcurrentHashMap<>();
    private final Map<UUID, String> avatarUrls = new ConcurrentHashMap<>();
    private final Map<UUID, Character> glyphs = new ConcurrentHashMap<>();
    private char nextGlyph = GLYPH_START;

    public Storage(File dataFolder) {
        if (!dataFolder.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dataFolder.mkdirs();
        }
        this.file = new File(dataFolder, "links.properties");
        load();
    }

    public boolean isLinked(UUID uuid) {
        return discordIds.containsKey(uuid);
    }

    public Character getGlyph(UUID uuid) {
        return glyphs.get(uuid);
    }

    public String getAvatarUrl(UUID uuid) {
        return avatarUrls.get(uuid);
    }

    public Map<UUID, Character> getAllGlyphs() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(glyphs));
    }

    public synchronized void saveLink(UUID uuid, String discordId, String avatarUrl) {
        discordIds.put(uuid, discordId);
        avatarUrls.put(uuid, avatarUrl);
        glyphs.computeIfAbsent(uuid, k -> allocateGlyph());
        save();
    }

    private char allocateGlyph() {
        while (nextGlyph <= GLYPH_END) {
            char candidate = nextGlyph++;
            if (!glyphs.containsValue(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Brak wolnych znaków PUA dla awatarów");
    }

    private synchronized void load() {
        if (!file.exists()) return;
        Properties props = new Properties();
        try (InputStreamReader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            props.load(reader);
            for (String key : props.stringPropertyNames()) {
                if (!key.endsWith(".discord")) continue;
                String uuidStr = key.substring(0, key.length() - ".discord".length());
                UUID uuid = UUID.fromString(uuidStr);
                String discordId = props.getProperty(key, "");
                String avatarUrl = props.getProperty(uuidStr + ".avatar", "");
                String glyphStr = props.getProperty(uuidStr + ".glyph", "");

                discordIds.put(uuid, discordId);
                if (!avatarUrl.isBlank()) {
                    avatarUrls.put(uuid, avatarUrl);
                }
                if (!glyphStr.isEmpty()) {
                    char g = (char) Integer.parseInt(glyphStr);
                    glyphs.put(uuid, g);
                    if (g >= nextGlyph) {
                        nextGlyph = (char) (g + 1);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private synchronized void save() {
        Properties props = new Properties();
        for (UUID uuid : discordIds.keySet()) {
            String prefix = uuid.toString();
            props.setProperty(prefix + ".discord", discordIds.getOrDefault(uuid, ""));
            props.setProperty(prefix + ".avatar", avatarUrls.getOrDefault(uuid, ""));
            Character glyph = glyphs.get(uuid);
            if (glyph != null) {
                props.setProperty(prefix + ".glyph", Integer.toString(glyph));
            }
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
            props.store(writer, "DiscordAvatarGate links");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}