package org.ptilo.mediaai.runtime.onnx

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MangaOcrAndOpusMtTest {

    @Test
    fun mangaOcrDecodeStripsClsAndSpecialTokens() {
        val vocab = listOf("[PAD]", "[UNK]", "[CLS]", "[SEP]", "こん", "##にちは", "▁世界", "！")
        val decoded = MangaOcrRunner.decodeTokenIds(
            tokenIds = listOf(2, 4, 5, 6, 7, 3, 0),
            vocab = vocab,
            bosTokenId = 2,
            eosTokenId = 3,
            padTokenId = 0
        )
        assertEquals("こんにちは世界!", decoded)
        assertFalse(decoded.contains("[CLS]"))
        assertFalse(decoded.contains("[SEP]"))
    }

    @Test
    fun mangaOcrDecodeFiltersStrayClsEvenWithDifferentBosId() {
        val vocab = listOf("[PAD]", "[CLS]", "<s>", "</s>", "国王", "の", "顔")
        val decoded = MangaOcrRunner.decodeTokenIds(
            tokenIds = listOf(1, 4, 5, 6),
            vocab = vocab,
            bosTokenId = 2,
            eosTokenId = 3,
            padTokenId = 0
        )
        assertEquals("国王の顔", decoded)
    }

    @Test
    fun opusMtDecodeJoinsSentencePieceAndStripsControlTokens() {
        val targetVocab = listOf("</s>", "<unk>", "<pad>", ">>cmn<<", "▁你好", "，", "▁世界")
        val config = OpusMtConfig(padTokenId = 2, eosTokenId = 0, unkTokenId = 1, decoderStartTokenId = 2)
        val decoded = OpusMtRunner.decodeTargetIds(
            tokenIds = listOf(2, 3, 4, 5, 6, 0),
            targetIdToToken = targetVocab,
            config = config
        )
        assertEquals("你好， 世界", decoded)
    }
}
