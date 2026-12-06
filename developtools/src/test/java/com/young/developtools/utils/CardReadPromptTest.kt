package com.young.developtools.utils

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The prompts carry the card-OCR skill's acting rules. These assertions are
 * about the contract, not the wording: they fail if a rule the model depends on
 * is dropped, or if the text grows past the point where a 2–4 B model's prefill
 * starts to dominate a read.
 */
class CardReadPromptTest {

    @Test
    fun `bank prompt carries the skill contract`() {
        val prompt = CardReadPrompt.BANK
        assertTrue(prompt.contains("never invent"))
        assertTrue(prompt.contains("unreadable"))
        assertTrue(prompt.contains("never apply a checksum"))
        assertTrue(prompt.contains("one JSON object"))
    }

    @Test
    fun `id prompt carries the same contract without the card schema`() {
        val prompt = CardReadPrompt.ID
        assertTrue(prompt.contains("never invent"))
        assertTrue(prompt.contains("居民身份证"))
        assertTrue(!prompt.contains("card_number"))
    }

    /**
     * The engine window is 4000 tokens (`GemmaOnDeviceReader.MAX_NUM_TOKENS`),
     * a photo costs ~280 and the reply is capped at 256. Holding the prompt to
     * 600 leaves ~2800 for the model's chat template, so a prompt edit cannot
     * quietly start squeezing out the image.
     */
    @Test
    fun `both prompts stay inside their share of the engine window`() {
        assertTrue(
            "bank prompt ~${estimatedTokens(CardReadPrompt.BANK)} tokens",
            estimatedTokens(CardReadPrompt.BANK) <= PROMPT_TOKEN_BUDGET,
        )
        assertTrue(
            "id prompt ~${estimatedTokens(CardReadPrompt.ID)} tokens",
            estimatedTokens(CardReadPrompt.ID) <= PROMPT_TOKEN_BUDGET,
        )
    }

    /**
     * Deliberately pessimistic: English runs ~4 characters per token but this
     * counts 3, and every CJK character counts as a whole token.
     */
    private fun estimatedTokens(text: String): Int {
        var ascii = 0
        var wide = 0
        for (character in text) {
            if (character.code < 128) ascii++ else wide++
        }
        return ascii / 3 + wide
    }

    private companion object {
        const val PROMPT_TOKEN_BUDGET = 600
    }

    @Test
    fun `version is set for the redacted trace`() {
        assertTrue(CardReadPrompt.VERSION >= 2)
    }
}
