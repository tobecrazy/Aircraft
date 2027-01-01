package com.young.gomoku.ai

import android.content.Context
import com.young.ondeviceai.data.ChatAccelerator
import com.young.ondeviceai.data.ChatConfig
import com.young.ondeviceai.utils.GemmaOnDeviceReader
import com.young.ondeviceai.utils.OnDeviceAiChat
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone

/**
 * [GomokuModelAdvisor] backed by the installed on-device LiteRT-LM chat model.
 * Every move starts a fresh conversation (the full board is in the prompt), so
 * the model's earlier answers cannot leak into the next position.
 */
class OnDeviceGomokuAdvisor(
    private val chat: OnDeviceAiChat,
) : GomokuModelAdvisor {

    constructor(context: Context) : this(GemmaOnDeviceReader(context.applicationContext))

    override val isSupported: Boolean get() = chat.isSupported

    override fun installedModelName(): String? =
        if (chat.isSupported) chat.installedModelName() else null

    override suspend fun suggestMove(
        board: Board,
        side: Stone,
        ruleProfile: RuleProfile,
        modelName: String,
    ): Point? {
        val prompt = buildGomokuPrompt(board, side, ruleProfile)
        val reply = chat.chat(
            prompt = prompt,
            image = null,
            config = ChatConfig(
                maxTokens = MAX_OUTPUT_TOKENS,
                topK = 1,
                topP = 1f,
                temperature = 0f,
                accelerator = ChatAccelerator.GPU,
                systemPrompt = SYSTEM_PROMPT,
            ),
            history = emptyList(),
            resetContext = true,
            onDelta = {},
        )
        return parseModelMove(reply, board, side)
    }

    override fun close() {
        chat.close()
    }

    private companion object {
        const val MAX_OUTPUT_TOKENS = 64
        const val SYSTEM_PROMPT = "You are a precise Gomoku engine. Answer with a single board coordinate."
    }
}
