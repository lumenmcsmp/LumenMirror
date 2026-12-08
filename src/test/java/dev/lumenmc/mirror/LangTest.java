package dev.lumenmc.mirror;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class LangTest {
    @Test
    void spanishVariantsGetSpanishAndEverythingElseEnglish() {
        assertEquals("es_ar", Lang.fileFor("es_ar"));
        assertEquals("es_ar", Lang.fileFor("ES_MX"));
        assertEquals("en_us", Lang.fileFor("en_gb"));
        assertEquals("en_us", Lang.fileFor(null));
    }

    @Test
    void bothLangFilesHaveTheSameKeysAndPlaceholders() {
        var en = Lang.load("en_us");
        var es = Lang.load("es_ar");
        assertFalse(en.isEmpty());
        assertEquals(en.keySet(), es.keySet());
        for (String k : en.keySet()) {
            assertEquals(en.get(k).contains("%1$s"), es.get(k).contains("%1$s"), "placeholder in " + k);
        }
    }

    @Test
    void everyDenialHasAMessageInBothLanguages() {
        for (Gate.Result r : Gate.Result.values()) {
            if (r == Gate.Result.OK) continue;
            assertNotEquals(r.langKey(), Lang.tr("en_us", r.langKey(), 1), r.name());
            assertNotEquals(r.langKey(), Lang.tr("es_ar", r.langKey(), 1), r.name());
        }
        assertEquals("The mirror is recharging: 5 s", Lang.tr("en_us", "lumenmirror.denied.cooldown", 5));
        assertEquals("El espejo se está recargando: 5 s", Lang.tr("es_ar", "lumenmirror.denied.cooldown", 5));
    }

    @Test
    void englishFallbacksOfTheVanillaItemsMatchTheLangFile() {
        // clients without the mod have no lang file, so the item name and lore carry their own English text
        var en = Lang.load("en_us");
        assertEquals(en.get("item.lumenmirror.magic_mirror"), MirrorItems.MIRROR_NAME);
        assertEquals(en.get("item.lumenmirror.place_marker"), MirrorItems.MARKER_NAME);
        assertEquals(en.get("lumenmirror.tooltip.use"), MirrorItems.MIRROR_LORE);
        assertEquals(en.get("lumenmirror.tooltip.marker"), MirrorItems.MARKER_LORE);
    }

    @Test
    void chatFallbackMessagesExist() {
        for (String k : new String[]{"lumenmirror.chat.header", "lumenmirror.chat.click", "lumenmirror.chat.more"}) {
            assertNotEquals(k, Lang.tr("en_us", k, 1));
            assertNotEquals(k, Lang.tr("es_ar", k, 1));
        }
    }
}
