package io.github.offlinestt

import org.junit.Assert.*
import org.junit.Test

class ModelCatalogTest {
    @Test fun idsAreUnique() {
        val ids = ModelCatalog.models.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun defaultIsRecommendedParakeetV3() {
        assertSame(ModelCatalog.models[0], ModelCatalog.DEFAULT)
        assertEquals("sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8", ModelCatalog.DEFAULT.id)
        assertEquals(Kind.PARAKEET, ModelCatalog.DEFAULT.kind)
    }

    @Test fun urlsPointToSherpaGithubReleases() {
        for (m in ModelCatalog.models) {
            assertEquals(
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/${m.id}.tar.bz2",
                m.url,
            )
        }
    }

    @Test fun idsAreSafeFileNames() {
        for (m in ModelCatalog.models) assertTrue(m.id, m.id.matches(Regex("[A-Za-z0-9._-]+")))
    }

    @Test fun byIdFindsKnownAndFallsBackToDefault() {
        val moon = ModelCatalog.models.first { it.kind == Kind.MOONSHINE }
        assertSame(moon, ModelCatalog.byId(moon.id))
        assertSame(ModelCatalog.DEFAULT, ModelCatalog.byId("does-not-exist"))
        assertSame(ModelCatalog.DEFAULT, ModelCatalog.byId(""))
    }

    @Test fun sizesAndMetadataArePopulated() {
        for (m in ModelCatalog.models) {
            assertTrue(m.sizeMb > 0)
            assertTrue(m.title.isNotBlank())
            assertTrue(m.description.isNotBlank())
        }
    }
}
